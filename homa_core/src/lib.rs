//! Homa shared filtering core.
//!
//! Exposed to Kotlin and Swift through UniFFI proc-macros (no `.udl` file).
//! All filtering is local and deterministic: no network calls, no I/O beyond
//! reading and writing the JSON rules file.

pub mod normalizer;

use normalizer::{is_alphanumeric_sender, normalize_persian};
use regex::RegexSet;
use serde::{Deserialize, Serialize};
use std::fs;
use std::path::Path;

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

fn sender_matches(rule: &SenderRule, normalized_sender: &str) -> bool {
    let pattern = normalize_persian(&rule.pattern);
    match rule.match_type {
        SenderMatchType::Exact => normalized_sender == pattern,
        SenderMatchType::Contains => normalized_sender.contains(&pattern),
        SenderMatchType::StartsWith => normalized_sender.starts_with(&pattern),
    }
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
    fs::write(path, json).map_err(|e| FilterError::Io(e.to_string()))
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
    let config = load_config(config_path)?;
    let normalized_sender = normalize_persian(&sender);
    let normalized_body = normalize_persian(&body);

    // 1. Whitelist senders
    if config
        .whitelist_senders
        .iter()
        .any(|rule| sender_matches(rule, &normalized_sender))
    {
        return Ok(FilterVerdict::Allow);
    }

    // 2. Whitelist content (OTP / verification / transaction codes win)
    if compile_content_set(&config.whitelist_content)?.is_match(&normalized_body) {
        return Ok(FilterVerdict::Allow);
    }

    // 3. Named senders and explicit sender blacklist
    if config.block_all_named_senders && is_alphanumeric_sender(&normalized_sender) {
        return Ok(FilterVerdict::Junk);
    }
    if config
        .blacklist_senders
        .iter()
        .any(|rule| sender_matches(rule, &normalized_sender))
    {
        return Ok(FilterVerdict::Junk);
    }

    // 4. Blacklist content
    if compile_content_set(&config.blacklist_content)?.is_match(&normalized_body) {
        return Ok(FilterVerdict::Junk);
    }

    // 5. Fallback
    Ok(FilterVerdict::Allow)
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
}
