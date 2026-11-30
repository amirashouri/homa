//! The compiled-rules cache must follow the rules file, never lag behind it.

mod common;

use common::TempRulesFile;
use homa_core::{
    evaluate_sms, evaluate_sms_batch, explain_sms, save_config, ContentRule, FilterConfig,
    FilterVerdict, RuleMatchKind, SmsInput,
};
use std::fs::{self, FileTimes, OpenOptions};
use std::path::Path;
use std::time::SystemTime;

/// A config whose only blacklist rule blocks messages containing `template`.
fn block_only(id: &str, template: &str) -> FilterConfig {
    FilterConfig {
        block_all_named_senders: false,
        whitelist_senders: vec![],
        whitelist_content: vec![],
        blacklist_senders: vec![],
        blacklist_content: vec![ContentRule {
            id: id.into(),
            template: template.into(),
        }],
    }
}

/// The cache signature: size plus modification time.
fn file_signature(path: &Path) -> (u64, SystemTime) {
    let meta = fs::metadata(path).unwrap();
    (meta.len(), meta.modified().unwrap())
}

#[test]
fn save_config_invalidates_cache_even_when_the_file_signature_is_unchanged() {
    let file = TempRulesFile::new("cache_same_signature");

    // "سلام" and "حراج" are both four Persian letters, and the ids match, so
    // the two serialized files have the same byte length.
    let before = block_only("probe", "سلام");
    let after = block_only("probe", "حراج");

    save_config(file.string(), before).unwrap();
    assert_eq!(
        evaluate_sms(file.string(), "09120000001".into(), "سلام".into()).unwrap(),
        FilterVerdict::Junk
    );
    assert_eq!(
        evaluate_sms(file.string(), "09120000001".into(), "حراج".into()).unwrap(),
        FilterVerdict::Allow
    );

    let original_signature = file_signature(file.path());
    save_config(file.string(), after).unwrap();

    // Force the cache signature to look unchanged, as it would on a filesystem
    // with coarse timestamps. Only the explicit cache drop in `save_config`
    // can make the new rules effective here.
    OpenOptions::new()
        .write(true)
        .open(file.path())
        .unwrap()
        .set_times(FileTimes::new().set_modified(original_signature.1))
        .unwrap();
    assert_eq!(file_signature(file.path()), original_signature);

    // Both the single-message and batch paths must see the edit immediately.
    assert_eq!(
        evaluate_sms(file.string(), "09120000001".into(), "سلام".into()).unwrap(),
        FilterVerdict::Allow
    );
    assert_eq!(
        evaluate_sms(file.string(), "09120000001".into(), "حراج".into()).unwrap(),
        FilterVerdict::Junk
    );
    assert_eq!(
        evaluate_sms_batch(
            file.string(),
            vec![SmsInput {
                sender: "09120000001".into(),
                body: "حراج".into(),
            }],
        )
        .unwrap(),
        vec![FilterVerdict::Junk]
    );

    let explained = explain_sms(file.string(), "09120000001".into(), "حراج".into()).unwrap();
    assert_eq!(explained.kind, RuleMatchKind::BlacklistContent);
    assert_eq!(explained.rule_id.as_deref(), Some("probe"));
}

#[test]
fn saving_rules_makes_the_sandbox_and_filter_agree_again() {
    let file = TempRulesFile::new("cache_explain_after_save");
    save_config(file.string(), block_only("one", "سلام")).unwrap();

    // Prime the cache through the explanatory path.
    assert_eq!(
        explain_sms(file.string(), "09120000001".into(), "حراج".into())
            .unwrap()
            .verdict,
        FilterVerdict::Allow
    );

    save_config(file.string(), block_only("two", "حراج")).unwrap();

    for body in ["سلام", "حراج"] {
        let explained = explain_sms(file.string(), "09120000001".into(), body.into()).unwrap();
        let verdict = evaluate_sms(file.string(), "09120000001".into(), body.into()).unwrap();
        assert_eq!(explained.verdict, verdict);
    }
    assert_eq!(
        explain_sms(file.string(), "09120000001".into(), "حراج".into())
            .unwrap()
            .rule_id
            .as_deref(),
        Some("two")
    );
}

#[test]
fn rules_file_created_after_a_missing_config_is_used_immediately() {
    let file = TempRulesFile::new("cache_created");

    // Missing file -> built-in defaults, where "سلام" is an ordinary message.
    assert!(!file.path().exists());
    assert_eq!(
        evaluate_sms(file.string(), "09120000001".into(), "سلام".into()).unwrap(),
        FilterVerdict::Allow
    );

    save_config(file.string(), block_only("salam", "سلام")).unwrap();
    assert_eq!(
        evaluate_sms(file.string(), "09120000001".into(), "سلام".into()).unwrap(),
        FilterVerdict::Junk
    );
}

#[test]
fn rules_file_removed_after_use_falls_back_to_defaults() {
    let file = TempRulesFile::new("cache_removed");
    save_config(file.string(), block_only("salam", "سلام")).unwrap();
    assert_eq!(
        evaluate_sms(file.string(), "09120000001".into(), "سلام".into()).unwrap(),
        FilterVerdict::Junk
    );

    fs::remove_file(file.path()).unwrap();

    // Back to built-in defaults; the previous compiled rules must not linger.
    assert_eq!(
        evaluate_sms(file.string(), "09120000001".into(), "سلام".into()).unwrap(),
        FilterVerdict::Allow
    );
}

#[test]
fn separate_rules_files_do_not_share_cache_entries() {
    let first = TempRulesFile::new("cache_first_file");
    let second = TempRulesFile::new("cache_second_file");
    save_config(first.string(), block_only("salam", "سلام")).unwrap();
    save_config(second.string(), block_only("haraj", "حراج")).unwrap();

    assert_eq!(
        evaluate_sms(first.string(), "09120000001".into(), "سلام".into()).unwrap(),
        FilterVerdict::Junk
    );
    assert_eq!(
        evaluate_sms(second.string(), "09120000001".into(), "سلام".into()).unwrap(),
        FilterVerdict::Allow
    );
    assert_eq!(
        evaluate_sms(first.string(), "09120000001".into(), "حراج".into()).unwrap(),
        FilterVerdict::Allow
    );
    assert_eq!(
        evaluate_sms(second.string(), "09120000001".into(), "حراج".into()).unwrap(),
        FilterVerdict::Junk
    );
}
