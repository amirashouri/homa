//! Homa shared filtering core.
//!
//! Exposed to Kotlin and Swift through UniFFI proc-macros (no `.udl` file).
//! All filtering is local and deterministic: no network calls, no I/O beyond
//! reading and writing the JSON rules file.

pub mod normalizer;

use normalizer::{is_alphanumeric_sender, normalize_persian};
use regex::RegexSet;
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::fs;
use std::hash::{Hash, Hasher};
use std::path::Path;
use std::sync::{Arc, Mutex, OnceLock};

uniffi::setup_scaffolding!();

// ---------------------------------------------------------------------------
// Data models
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum FilterVerdict {
    Allow,
    Junk,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum SenderMatchType {
    Exact,
    Contains,
    StartsWith,
}

/// Which step of the priority chain decided a verdict. Used by the on-device
/// filter sandbox so the UI can explain *why* a message is allowed or blocked.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, uniffi::Enum)]
pub enum RuleMatchKind {
    WhitelistSender,
    WhitelistContent,
    BlockAllNamedSenders,
    BlacklistSender,
    BlacklistContent,
    Fallback,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct FilterExplanation {
    pub verdict: FilterVerdict,
    pub kind: RuleMatchKind,
    /// Id of the rule that matched; `None` for `BlockAllNamedSenders`/`Fallback`.
    pub rule_id: Option<String>,
    /// The user-facing pattern/template of the matched rule, if any.
    pub rule_text: Option<String>,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct SenderRule {
    pub id: String,
    pub pattern: String,
    pub match_type: SenderMatchType,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct ContentRule {
    pub id: String,
    pub template: String,
}

#[derive(Debug, Clone, PartialEq, Eq, uniffi::Record)]
pub struct SmsInput {
    pub sender: String,
    pub body: String,
}

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, uniffi::Record)]
pub struct FilterConfig {
    pub block_all_named_senders: bool,
    pub whitelist_senders: Vec<SenderRule>,
    pub whitelist_content: Vec<ContentRule>,
    pub blacklist_senders: Vec<SenderRule>,
    pub blacklist_content: Vec<ContentRule>,
}

impl Default for FilterConfig {
    fn default() -> Self {
        Self {
            block_all_named_senders: false,
            whitelist_senders: Vec::new(),
            whitelist_content: vec![
                ContentRule { id: "otp_symbol".into(), template: "رمز".into() },
                ContentRule { id: "verify_code".into(), template: "کد تایید".into() },
                ContentRule { id: "transaction".into(), template: "تراکنش".into() },
            ],
            blacklist_senders: Vec::new(),
            blacklist_content: vec![
                // Unsubscribe footers are the most reliable bulk-ad signal.
                ContentRule { id: "cancel".into(), template: "لغو".into() },
                ContentRule { id: "discount_percent".into(), template: "تخفیف * درصد".into() },
                ContentRule { id: "special_discount".into(), template: "تخفیف ویژه".into() },
                ContentRule { id: "discount_code".into(), template: "کد تخفیف".into() },
                ContentRule { id: "haraj".into(), template: "حراج".into() },
                ContentRule { id: "special_sale".into(), template: "فروش ویژه".into() },
            ],
        }
    }
}

#[derive(Debug, Clone, PartialEq, Eq, thiserror::Error, uniffi::Error)]
pub enum FilterError {
    #[error("file I/O error: {0}")]
    Io(String),
    #[error("config JSON error: {0}")]
    Json(String),
    #[error("rule regex error: {0}")]
    Regex(String),
}

// ---------------------------------------------------------------------------
// Rule compilation helpers
// ---------------------------------------------------------------------------

/// Turn a user template into an unanchored regex.
///
/// `*` is the wildcard; every literal segment is `regex::escape`d before being
/// joined with `.*`. The template is normalized first so Arabic/Persian
/// variants and digit forms match identically.
fn compile_template(template: &str) -> String {
    normalize_persian(template)
        .split('*')
        .map(regex::escape)
        .collect::<Vec<_>>()
        .join(".*")
}

/// Compile a list of content rules into a single `RegexSet` so every rule is
/// evaluated in one linear pass.
fn compile_content_set(rules: &[ContentRule]) -> Result<RegexSet, FilterError> {
    let patterns = rules
        .iter()
        .map(|rule| compile_template(&rule.template))
        .collect::<Vec<_>>();
    RegexSet::new(patterns).map_err(|e| FilterError::Regex(e.to_string()))
}

/// The first compiled content rule that matches, in declaration order.
fn first_compiled_match<'a>(
    set: &RegexSet,
    rules: &'a [ContentRule],
    normalized_text: &str,
) -> Option<&'a ContentRule> {
    set.matches(normalized_text)
        .into_iter()
        .next()
        .and_then(|index| rules.get(index))
}

// ---------------------------------------------------------------------------
// Compiled rules cache
// ---------------------------------------------------------------------------

/// One rules file, parsed and compiled. Content rules are compiled once per
/// file instead of once per evaluated message.
struct CompiledRules {
    config: FilterConfig,
    whitelist: RegexSet,
    blacklist: RegexSet,
    /// `config.whitelist_senders` patterns, already normalized, same order.
    whitelist_sender_patterns: Vec<String>,
    /// `config.blacklist_senders` patterns, already normalized, same order.
    blacklist_sender_patterns: Vec<String>,
}

fn normalized_patterns(rules: &[SenderRule]) -> Vec<String> {
    rules
        .iter()
        .map(|rule| normalize_persian(&rule.pattern))
        .collect()
}

/// Hash used for a missing rules file, so creating the file recompiles.
const MISSING_FILE_HASH: u64 = 0;

fn rules_cache() -> &'static Mutex<HashMap<String, (u64, Arc<CompiledRules>)>> {
    static CACHE: OnceLock<Mutex<HashMap<String, (u64, Arc<CompiledRules>)>>> = OnceLock::new();
    CACHE.get_or_init(|| Mutex::new(HashMap::new()))
}

/// Loads the rules and compiles their content rules, reusing the previous
/// result while the file contents are unchanged.
///
/// [`evaluate_sms`] runs once per message, including once per message of the
/// first provider import. Reading and parsing the JSON, then compiling both
/// `RegexSet`s on every call, made that import spend seconds inside the core.
/// Hashing the file contents keeps rule edits and a missing or repaired file
/// effective immediately.
fn load_compiled_rules(config_path: &str) -> Result<Arc<CompiledRules>, FilterError> {
    let path = Path::new(config_path);
    let contents_hash = match fs::metadata(path) {
        Ok(meta) => {
            let mut hasher = std::hash::DefaultHasher::new();
            meta.len().hash(&mut hasher);
            meta.modified().ok().hash(&mut hasher);
            hasher.finish()
        }
        Err(e) if e.kind() == std::io::ErrorKind::NotFound => MISSING_FILE_HASH,
        Err(e) => return Err(FilterError::Io(e.to_string())),
    };

    if let Some((cached_hash, rules)) = rules_cache()
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner())
        .get(config_path)
    {
        if *cached_hash == contents_hash {
            return Ok(Arc::clone(rules));
        }
    }

    let config = if path.exists() {
        let contents = fs::read_to_string(path).map_err(|e| FilterError::Io(e.to_string()))?;
        serde_json::from_str(&contents).map_err(|e| FilterError::Json(e.to_string()))?
    } else {
        FilterConfig::default()
    };
    let rules = Arc::new(CompiledRules {
        whitelist: compile_content_set(&config.whitelist_content)?,
        blacklist: compile_content_set(&config.blacklist_content)?,
        whitelist_sender_patterns: normalized_patterns(&config.whitelist_senders),
        blacklist_sender_patterns: normalized_patterns(&config.blacklist_senders),
        config,
    });

    let mut cache = rules_cache()
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner());
    // Only the app's own rules file is expected here; keep a test or a stray
    // caller from growing the map without bound.
    if cache.len() >= 16 {
        cache.clear();
    }
    cache.insert(config_path.to_string(), (contents_hash, Arc::clone(&rules)));
    Ok(rules)
}

fn sender_matches(rule: &SenderRule, pattern: &str, normalized_sender: &str) -> bool {
    match rule.match_type {
        SenderMatchType::Exact => normalized_sender == pattern,
        SenderMatchType::Contains => normalized_sender.contains(pattern),
        SenderMatchType::StartsWith => normalized_sender.starts_with(pattern),
    }
}

/// The first sender rule that matches, pairing each rule with its pattern.
///
/// Patterns are normalized once when the rules are compiled, so a batch or a
/// history rescore does not re-normalize every rule for every message.
fn first_sender_match<'a>(
    rules: &'a [SenderRule],
    normalized_patterns: &[String],
    normalized_sender: &str,
) -> Option<&'a SenderRule> {
    rules
        .iter()
        .zip(normalized_patterns)
        .find(|(rule, pattern)| sender_matches(rule, pattern, normalized_sender))
        .map(|(rule, _)| rule)
}

// ---------------------------------------------------------------------------
// Exported API
// ---------------------------------------------------------------------------

/// Load rules from `file_path`; a missing file yields [`FilterConfig::default`].
#[uniffi::export]
pub fn load_config(file_path: String) -> Result<FilterConfig, FilterError> {
    let path = Path::new(&file_path);
    if !path.exists() {
        return Ok(FilterConfig::default());
    }
    let contents = fs::read_to_string(path).map_err(|e| FilterError::Io(e.to_string()))?;
    serde_json::from_str(&contents).map_err(|e| FilterError::Json(e.to_string()))
}

/// Persist rules as pretty JSON, creating parent directories when needed.
#[uniffi::export]
pub fn save_config(file_path: String, config: FilterConfig) -> Result<(), FilterError> {
    let path = Path::new(&file_path);
    if let Some(parent) = path.parent() {
        if !parent.as_os_str().is_empty() {
            fs::create_dir_all(parent).map_err(|e| FilterError::Io(e.to_string()))?;
        }
    }
    let json = serde_json::to_string_pretty(&config).map_err(|e| FilterError::Json(e.to_string()))?;
    fs::write(path, json).map_err(|e| FilterError::Io(e.to_string()))?;
    // The compiled cache follows the file signature; drop the entry so a save
    // through the app is effective immediately even on coarse timestamps.
    rules_cache()
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner())
        .remove(&file_path);
    Ok(())
}

// ---------------------------------------------------------------------------
// Rule import / export (7.6.6)
// ---------------------------------------------------------------------------

/// Version of the import/export envelope. Bump when the bundle shape changes
/// so an older app can refuse a newer file instead of misreading it.
const RULES_BUNDLE_VERSION: u32 = 1;

#[derive(Debug, Serialize, Deserialize)]
struct RulesBundle {
    version: u32,
    #[serde(default, skip_serializing_if = "Option::is_none")]
    exported_at: Option<u64>,
    config: FilterConfig,
}

/// Wraps a config in a versioned, pretty-printed JSON envelope.
#[uniffi::export]
pub fn export_rules_json(config: FilterConfig) -> Result<String, FilterError> {
    let exported_at = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .ok()
        .map(|d| d.as_millis() as u64);
    let bundle = RulesBundle {
        version: RULES_BUNDLE_VERSION,
        exported_at,
        config,
    };
    serde_json::to_string_pretty(&bundle).map_err(|e| FilterError::Json(e.to_string()))
}

/// Reads either an export envelope or a bare `homa_rules.json` file, so users
/// can import a raw rules backup too.
#[uniffi::export]
pub fn import_rules_json(json: String) -> Result<FilterConfig, FilterError> {
    let value: serde_json::Value =
        serde_json::from_str(&json).map_err(|e| FilterError::Json(e.to_string()))?;

    if value.get("config").is_some() {
        let bundle: RulesBundle =
            serde_json::from_value(value).map_err(|e| FilterError::Json(e.to_string()))?;
        if bundle.version > RULES_BUNDLE_VERSION {
            return Err(FilterError::Json(format!(
                "rules file version {} is newer than supported version {}",
                bundle.version, RULES_BUNDLE_VERSION
            )));
        }
        validate_imported(&bundle.config)?;
        return Ok(bundle.config);
    }

    let config: FilterConfig =
        serde_json::from_value(value).map_err(|e| FilterError::Json(e.to_string()))?;
    validate_imported(&config)?;
    Ok(config)
}

/// True when a template still has at least one word or number to match.
///
/// A template made only of wildcards (`*`, `**`) matches every message, which
/// would turn an imported "block" rule into "block everything".
fn has_literal(text: &str) -> bool {
    normalize_persian(text).chars().any(|c| c.is_alphanumeric())
}

/// Rejects imported rules that are structurally unsafe to apply. Editing aims
/// for the same bar in the UI; this guards files that never went through it.
fn validate_imported(config: &FilterConfig) -> Result<(), FilterError> {
    for rule in config
        .whitelist_content
        .iter()
        .chain(config.blacklist_content.iter())
    {
        if !has_literal(&rule.template) {
            return Err(FilterError::Json(format!(
                "content rule \"{}\" has no words or numbers and would match every message",
                rule.template
            )));
        }
    }
    let empty_sender = config
        .whitelist_senders
        .iter()
        .chain(config.blacklist_senders.iter())
        .find(|rule| rule.pattern.trim().is_empty());
    if empty_sender.is_some() {
        return Err(FilterError::Json(
            "sender rule with an empty pattern".to_string(),
        ));
    }
    Ok(())
}

/// Union of two configs used by the import "merge" option. Rules are compared
/// after normalization, so Persian/Arabic variants of the same pattern are not
/// imported twice.
#[uniffi::export]
pub fn merge_configs(base: FilterConfig, incoming: FilterConfig) -> FilterConfig {
    let mut merged = base;
    merged.block_all_named_senders |= incoming.block_all_named_senders;

    for rule in incoming.whitelist_senders {
        let key = (normalize_persian(&rule.pattern), rule.match_type);
        if !merged
            .whitelist_senders
            .iter()
            .any(|existing| (normalize_persian(&existing.pattern), existing.match_type) == key)
        {
            merged.whitelist_senders.push(rule);
        }
    }
    for rule in incoming.blacklist_senders {
        let key = (normalize_persian(&rule.pattern), rule.match_type);
        if !merged
            .blacklist_senders
            .iter()
            .any(|existing| (normalize_persian(&existing.pattern), existing.match_type) == key)
        {
            merged.blacklist_senders.push(rule);
        }
    }
    for rule in incoming.whitelist_content {
        let key = normalize_persian(&rule.template);
        if !merged
            .whitelist_content
            .iter()
            .any(|existing| normalize_persian(&existing.template) == key)
        {
            merged.whitelist_content.push(rule);
        }
    }
    for rule in incoming.blacklist_content {
        let key = normalize_persian(&rule.template);
        if !merged
            .blacklist_content
            .iter()
            .any(|existing| normalize_persian(&existing.template) == key)
        {
            merged.blacklist_content.push(rule);
        }
    }
    merged
}

/// Evaluate one SMS with strict priority ordering.
///
/// 1. Whitelist senders (Exact / Contains / StartsWith) -> Allow
/// 2. Whitelist content (RegexSet) -> Allow
/// 3. Block all named senders, then blacklist senders -> Junk
/// 4. Blacklist content (RegexSet) -> Junk
/// 5. Fallback -> Allow
#[uniffi::export]
pub fn evaluate_sms(
    config_path: String,
    sender: String,
    body: String,
) -> Result<FilterVerdict, FilterError> {
    let rules = load_compiled_rules(&config_path)?;
    Ok(evaluate_verdict(&rules, &sender, &body))
}

/// Classify many messages with one rules load and one FFI call.
///
/// The provider import evaluates thousands of messages in a row, and the
/// Kotlin binding goes through JNA, so one call per message costs more than the
/// filtering itself. Verdicts match [`evaluate_sms`] one for one, in order.
#[uniffi::export]
pub fn evaluate_sms_batch(
    config_path: String,
    messages: Vec<SmsInput>,
) -> Result<Vec<FilterVerdict>, FilterError> {
    let rules = load_compiled_rules(&config_path)?;
    Ok(messages
        .iter()
        .map(|message| evaluate_verdict(&rules, &message.sender, &message.body))
        .collect())
}

/// Like [`evaluate_sms`] but also reports which step and rule decided it.
///
/// The verdict is produced by the exact same priority chain, so the sandbox can
/// never show a different result from the real receive path.
#[uniffi::export]
pub fn explain_sms(
    config_path: String,
    sender: String,
    body: String,
) -> Result<FilterExplanation, FilterError> {
    let rules = load_compiled_rules(&config_path)?;
    Ok(evaluate_compiled(&rules, &sender, &body))
}

/// Verdict-only priority chain.
///
/// [`evaluate_sms`] and [`evaluate_sms_batch`] never need the deciding rule, so
/// they skip the [`FilterExplanation`] the sandbox uses. That avoids cloning a
/// rule id/text per message, and `RegexSet::is_match` stops at the first hit
/// instead of allocating a `Box<[bool]>` over every content rule. The order is
/// kept identical to [`evaluate_compiled`], so live verdicts and the sandbox
/// can never disagree.
fn evaluate_verdict(rules: &CompiledRules, sender: &str, body: &str) -> FilterVerdict {
    let config = &rules.config;
    let normalized_sender = normalize_persian(sender);

    // 1. Whitelist senders
    if first_sender_match(
        &config.whitelist_senders,
        &rules.whitelist_sender_patterns,
        &normalized_sender,
    )
    .is_some()
    {
        return FilterVerdict::Allow;
    }

    let normalized_body = normalize_persian(body);

    // 2. Whitelist content (OTP / verification / transaction codes win)
    if rules.whitelist.is_match(&normalized_body) {
        return FilterVerdict::Allow;
    }

    // 3. Named senders and explicit sender blacklist
    if config.block_all_named_senders && is_alphanumeric_sender(&normalized_sender) {
        return FilterVerdict::Junk;
    }
    if first_sender_match(
        &config.blacklist_senders,
        &rules.blacklist_sender_patterns,
        &normalized_sender,
    )
    .is_some()
    {
        return FilterVerdict::Junk;
    }

    // 4. Blacklist content
    if rules.blacklist.is_match(&normalized_body) {
        return FilterVerdict::Junk;
    }

    // 5. Fallback
    FilterVerdict::Allow
}

/// The shared priority chain over already-loaded, compiled rules.
fn evaluate_compiled(rules: &CompiledRules, sender: &str, body: &str) -> FilterExplanation {
    let config = &rules.config;
    let normalized_sender = normalize_persian(sender);
    let normalized_body = normalize_persian(body);

    // 1. Whitelist senders
    if let Some(rule) = first_sender_match(
        &config.whitelist_senders,
        &rules.whitelist_sender_patterns,
        &normalized_sender,
    ) {
        return FilterExplanation {
            verdict: FilterVerdict::Allow,
            kind: RuleMatchKind::WhitelistSender,
            rule_id: Some(rule.id.clone()),
            rule_text: Some(rule.pattern.clone()),
        };
    }

    // 2. Whitelist content (OTP / verification / transaction codes win)
    if let Some(rule) = first_compiled_match(&rules.whitelist, &config.whitelist_content, &normalized_body) {
        return FilterExplanation {
            verdict: FilterVerdict::Allow,
            kind: RuleMatchKind::WhitelistContent,
            rule_id: Some(rule.id.clone()),
            rule_text: Some(rule.template.clone()),
        };
    }

    // 3. Named senders and explicit sender blacklist
    if config.block_all_named_senders && is_alphanumeric_sender(&normalized_sender) {
        return FilterExplanation {
            verdict: FilterVerdict::Junk,
            kind: RuleMatchKind::BlockAllNamedSenders,
            rule_id: None,
            rule_text: None,
        };
    }
    if let Some(rule) = first_sender_match(
        &config.blacklist_senders,
        &rules.blacklist_sender_patterns,
        &normalized_sender,
    ) {
        return FilterExplanation {
            verdict: FilterVerdict::Junk,
            kind: RuleMatchKind::BlacklistSender,
            rule_id: Some(rule.id.clone()),
            rule_text: Some(rule.pattern.clone()),
        };
    }

    // 4. Blacklist content
    if let Some(rule) = first_compiled_match(&rules.blacklist, &config.blacklist_content, &normalized_body) {
        return FilterExplanation {
            verdict: FilterVerdict::Junk,
            kind: RuleMatchKind::BlacklistContent,
            rule_id: Some(rule.id.clone()),
            rule_text: Some(rule.template.clone()),
        };
    }

    // 5. Fallback
    FilterExplanation {
        verdict: FilterVerdict::Allow,
        kind: RuleMatchKind::Fallback,
        rule_id: None,
        rule_text: None,
    }
}

// ---------------------------------------------------------------------------
// Tests
// ---------------------------------------------------------------------------

#[cfg(test)]
mod tests {
    use super::*;
    use std::env::temp_dir;
    use std::time::{SystemTime, UNIX_EPOCH};

    fn unique_path(tag: &str) -> String {
        let nanos = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        temp_dir()
            .join(format!("homa_core_{}_{}_{}.json", tag, std::process::id(), nanos))
            .to_string_lossy()
            .into_owned()
    }

    fn config(
        block_named: bool,
        whitelist_senders: Vec<SenderRule>,
        whitelist_content: Vec<ContentRule>,
        blacklist_senders: Vec<SenderRule>,
        blacklist_content: Vec<ContentRule>,
    ) -> FilterConfig {
        FilterConfig {
            block_all_named_senders: block_named,
            whitelist_senders,
            whitelist_content,
            blacklist_senders,
            blacklist_content,
        }
    }

    #[test]
    fn missing_config_uses_persian_defaults() {
        let loaded = load_config(unique_path("missing")).unwrap();
        assert!(loaded.whitelist_content.iter().any(|r| r.template == "رمز"));
        assert!(loaded
            .blacklist_content
            .iter()
            .any(|r| r.template == "تخفیف * درصد"));
        assert!(!loaded.block_all_named_senders);
    }

    #[test]
    fn defaults_catch_typical_ads_without_hitting_bank_alerts() {
        let path = unique_path("defaults_ads");
        save_config(path.clone(), FilterConfig::default()).unwrap();

        // Advertising SMS.
        for body in [
            "تا ۹۰% تخفیف ویژه بلک‌فرایدی دیجی‌کالا",
            "بزرگترین حراج سال شروع شد",
            "فروش ویژه میوه و سبزیجات",
            "کد تخفیف اختصاصی شما: ABC123",
            "برای لغو پیامک 11 را ارسال کنید",
        ] {
            assert_eq!(
                evaluate_sms(path.clone(), "9820001500".into(), body.into()).unwrap(),
                FilterVerdict::Junk,
                "expected junk: {body}"
            );
        }

        // Legitimate messages: a bank transaction, an OTP, a utility bill that
        // merely contains the word "تخفیف" as a line item, and a personal SMS.
        for body in [
            "*بانك پاسارگاد* کارت برداشت از: 271.8000.10541941.1 مبلغ: 140,000 ريال",
            "کد تایید شما: 482913",
            "افزایش گاز بها: 0 تخفیف گاز بها: 0 مبلغ قابل پرداخت: 107000 ریال",
            "سلام، فردا ساعت ۵ می‌بینمت",
        ] {
            assert_eq!(
                evaluate_sms(path.clone(), "09123456789".into(), body.into()).unwrap(),
                FilterVerdict::Allow,
                "expected allow: {body}"
            );
        }
    }

    #[test]
    fn save_and_load_roundtrip() {
        let path = unique_path("roundtrip");
        let original = config(true, vec![], vec![], vec![], vec![]);
        save_config(path.clone(), original.clone()).unwrap();
        assert_eq!(load_config(path).unwrap(), original);
    }

    #[test]
    fn wildcard_template_matches_normalized_variants() {
        let path = unique_path("wildcard");
        save_config(
            path.clone(),
            config(
                false,
                vec![],
                vec![],
                vec![],
                vec![ContentRule {
                    id: "discount".into(),
                    template: "تخفیف * درصد".into(),
                }],
            ),
        )
        .unwrap();

        assert_eq!(
            evaluate_sms(path.clone(), "0912".into(), "تخفیف 20 درصد".into()).unwrap(),
            FilterVerdict::Junk
        );
        // Arabic-Indic digits + Tatweel are normalized before matching.
        assert_eq!(
            evaluate_sms(path, "0912".into(), "تـخـفـیـف ۲۰ درصد".into()).unwrap(),
            FilterVerdict::Junk
        );
    }

    #[test]
    fn named_senders_are_blocked_only_when_enabled() {
        let path = unique_path("named");
        save_config(
            path.clone(),
            config(true, vec![], vec![], vec![], vec![]),
        )
        .unwrap();

        assert_eq!(
            evaluate_sms(path.clone(), "Snapp".into(), "hello".into()).unwrap(),
            FilterVerdict::Junk
        );
        assert_eq!(
            evaluate_sms(path.clone(), "دیجی کالا".into(), "hello".into()).unwrap(),
            FilterVerdict::Junk
        );
        // A numeric sender has no letters, so contact lookup remains safe.
        assert_eq!(
            evaluate_sms(path, "09123456789".into(), "hello".into()).unwrap(),
            FilterVerdict::Allow
        );
    }

    #[test]
    fn sender_match_types_are_enforced() {
        let path = unique_path("sender_types");
        save_config(
            path.clone(),
            config(
                false,
                vec![],
                vec![],
                vec![
                    SenderRule {
                        id: "exact".into(),
                        pattern: "Bad".into(),
                        match_type: SenderMatchType::Exact,
                    },
                    SenderRule {
                        id: "starts".into(),
                        pattern: "Promo".into(),
                        match_type: SenderMatchType::StartsWith,
                    },
                    SenderRule {
                        id: "contains".into(),
                        pattern: "ad".into(),
                        match_type: SenderMatchType::Contains,
                    },
                ],
                vec![],
            ),
        )
        .unwrap();

        assert_eq!(
            evaluate_sms(path.clone(), "Bad".into(), "hi".into()).unwrap(),
            FilterVerdict::Junk
        );
        assert_eq!(
            evaluate_sms(path.clone(), "PromoX".into(), "hi".into()).unwrap(),
            FilterVerdict::Junk
        );
        assert_eq!(
            evaluate_sms(path.clone(), "XadX".into(), "hi".into()).unwrap(),
            FilterVerdict::Junk
        );
        assert_eq!(
            evaluate_sms(path, "Good".into(), "hi".into()).unwrap(),
            FilterVerdict::Allow
        );
    }

    #[test]
    fn whitelisted_sender_overrides_named_sender_block() {
        let path = unique_path("whitelist_sender");
        save_config(
            path.clone(),
            config(
                true,
                vec![SenderRule {
                    id: "snapp".into(),
                    pattern: "Snapp".into(),
                    match_type: SenderMatchType::Exact,
                }],
                vec![],
                vec![],
                vec![],
            ),
        )
        .unwrap();

        assert_eq!(
            evaluate_sms(path, "Snapp".into(), "hello".into()).unwrap(),
            FilterVerdict::Allow
        );
    }

    #[test]
    fn otp_whitelist_overrides_blacklist_and_named_block() {
        let path = unique_path("otp_override");
        save_config(
            path.clone(),
            config(
                true,
                vec![],
                vec![ContentRule {
                    id: "otp".into(),
                    template: "رمز".into(),
                }],
                vec![],
                vec![ContentRule {
                    id: "discount".into(),
                    template: "تخفیف * درصد".into(),
                }],
            ),
        )
        .unwrap();

        // Body matches both whitelist ("رمز") and blacklist ("تخفیف * درصد");
        // whitelist has strict priority, and named sender blocking comes later.
        assert_eq!(
            evaluate_sms(
                path,
                "Snapp".into(),
                "تخفیف 20 درصد رمز تایید 1234".into()
            )
            .unwrap(),
            FilterVerdict::Allow
        );
    }

    #[test]
    fn explanation_reports_the_rule_that_decided() {
        let path = unique_path("explain");
        save_config(
            path.clone(),
            config(
                false,
                vec![SenderRule {
                    id: "bank".into(),
                    pattern: "Bank".into(),
                    match_type: SenderMatchType::Contains,
                }],
                vec![],
                vec![],
                vec![ContentRule {
                    id: "discount".into(),
                    template: "تخفیف * درصد".into(),
                }],
            ),
        )
        .unwrap();

        let blocked =
            explain_sms(path.clone(), "0912".into(), "تـخـفـیـف ۲۰ درصد".into()).unwrap();
        assert_eq!(blocked.verdict, FilterVerdict::Junk);
        assert_eq!(blocked.kind, RuleMatchKind::BlacklistContent);
        assert_eq!(blocked.rule_id.as_deref(), Some("discount"));

        let allowed = explain_sms(path.clone(), "Melli Bank".into(), "hello".into()).unwrap();
        assert_eq!(allowed.verdict, FilterVerdict::Allow);
        assert_eq!(allowed.kind, RuleMatchKind::WhitelistSender);
        assert_eq!(allowed.rule_id.as_deref(), Some("bank"));

        let fallback = explain_sms(path, "0912".into(), "سلام".into()).unwrap();
        assert_eq!(fallback.verdict, FilterVerdict::Allow);
        assert_eq!(fallback.kind, RuleMatchKind::Fallback);
        assert!(fallback.rule_id.is_none());
    }

    #[test]
    fn rules_json_roundtrip_and_version_guard() {
        let original = FilterConfig::default();
        let json = export_rules_json(original.clone()).unwrap();
        assert!(json.contains("\"version\": 1"));
        assert_eq!(import_rules_json(json).unwrap(), original);

        // A bare config file (the on-device format) also imports.
        let bare = serde_json::to_string(&original).unwrap();
        assert_eq!(import_rules_json(bare).unwrap(), original);

        // Newer envelope versions are rejected instead of half-read.
        let newer = r#"{"version": 99, "config": {"block_all_named_senders": false,
            "whitelist_senders": [], "whitelist_content": [],
            "blacklist_senders": [], "blacklist_content": []}}"#;
        let err = import_rules_json(newer.into()).unwrap_err();
        assert!(matches!(err, FilterError::Json(message) if message.contains("newer")));
    }

    #[test]
    fn merge_skips_normalized_duplicates() {
        let base = config(
            false,
            vec![SenderRule {
                id: "a".into(),
                pattern: "Snapp".into(),
                match_type: SenderMatchType::Exact,
            }],
            vec![],
            vec![],
            vec![],
        );
        let incoming = config(
            true,
            vec![
                SenderRule {
                    id: "b".into(),
                    pattern: "snapp".into(),
                    match_type: SenderMatchType::Exact,
                },
                SenderRule {
                    id: "c".into(),
                    pattern: "Divar".into(),
                    match_type: SenderMatchType::Contains,
                },
            ],
            vec![ContentRule {
                id: "w".into(),
                template: " رمز ".into(),
            }],
            vec![],
            vec![ContentRule {
                id: "d".into(),
                template: "تـخـفـیـف ویژه".into(),
            }],
        );

        let merged = merge_configs(base, incoming);
        assert!(merged.block_all_named_senders);
        assert_eq!(merged.whitelist_senders.len(), 2);
        assert_eq!(merged.whitelist_content.len(), 1);
        assert_eq!(merged.blacklist_content.len(), 1);
    }

    #[test]
    fn import_rejects_catch_all_and_empty_rules() {
        // A wildcard-only content rule would block every message.
        let catch_all = r#"{"version": 1, "config": {"block_all_named_senders": false,
            "whitelist_senders": [], "whitelist_content": [],
            "blacklist_senders": [], "blacklist_content": [
                {"id": "x", "template": "*"}]}}"#;
        let err = import_rules_json(catch_all.into()).unwrap_err();
        assert!(matches!(err, FilterError::Json(message) if message.contains("every message")));

        // An empty sender pattern can never match and is a file error.
        let empty_sender = r#"{"block_all_named_senders": false,
            "whitelist_senders": [], "whitelist_content": [],
            "blacklist_senders": [{"id": "y", "pattern": "  ", "match_type": "Exact"}],
            "blacklist_content": []}"#;
        let err = import_rules_json(empty_sender.into()).unwrap_err();
        assert!(matches!(err, FilterError::Json(message) if message.contains("empty pattern")));

        // Wildcards mixed with a literal are still valid templates.
        let valid = r#"{"block_all_named_senders": false,
            "whitelist_senders": [], "whitelist_content": [],
            "blacklist_senders": [],
            "blacklist_content": [{"id": "z", "template": "لغو *"}]}"#;
        assert_eq!(
            import_rules_json(valid.into()).unwrap().blacklist_content.len(),
            1
        );
    }

    #[test]
    fn batch_verdicts_match_single_evaluations_in_order() {
        let path = unique_path("batch");
        save_config(path.clone(), FilterConfig::default()).unwrap();

        let messages = vec![
            SmsInput {
                sender: "+989120000001".into(),
                body: "کد تایید شما 1234 است".into(),
            },
            SmsInput {
                sender: "+989120000002".into(),
                body: "تخفیف ویژه فقط امروز".into(),
            },
            SmsInput {
                sender: "+989120000003".into(),
                body: "سلام، خانه هستی؟".into(),
            },
        ];

        let batch = evaluate_sms_batch(path.clone(), messages.clone()).unwrap();
        let single: Vec<_> = messages
            .into_iter()
            .map(|message| evaluate_sms(path.clone(), message.sender, message.body).unwrap())
            .collect();

        assert_eq!(batch, single);
        assert_eq!(
            batch,
            vec![
                FilterVerdict::Allow,
                FilterVerdict::Junk,
                FilterVerdict::Allow
            ]
        );
        let _ = fs::remove_file(path);
    }

    #[test]
    fn batch_uses_edited_rules_immediately() {
        let path = unique_path("batch_edit");
        save_config(path.clone(), FilterConfig::default()).unwrap();
        let message = SmsInput {
            sender: "+989120000004".into(),
            body: "سلام".into(),
        };
        assert_eq!(
            evaluate_sms_batch(path.clone(), vec![message.clone()]).unwrap(),
            vec![FilterVerdict::Allow]
        );

        let mut config = load_config(path.clone()).unwrap();
        config.blacklist_content.push(ContentRule {
            id: "block_salam".into(),
            template: "سلام".into(),
        });
        save_config(path.clone(), config).unwrap();

        assert_eq!(
            evaluate_sms_batch(path.clone(), vec![message]).unwrap(),
            vec![FilterVerdict::Junk]
        );
        let _ = fs::remove_file(path);
    }
}
