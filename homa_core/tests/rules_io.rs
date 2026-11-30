//! Import / export / merge round-trips for the rules bundle.

mod common;

use common::TempRulesFile;
use homa_core::{
    export_rules_json, import_rules_json, load_config, merge_configs, save_config, ContentRule,
    FilterConfig, FilterError, SenderMatchType, SenderRule,
};
use std::fs;

/// A config that uses every rule kind and match type, so a round-trip cannot
/// pass by silently dropping a field.
fn rich_config() -> FilterConfig {
    FilterConfig {
        block_all_named_senders: true,
        whitelist_senders: vec![
            SenderRule {
                id: "bank_exact".into(),
                pattern: "BANK".into(),
                match_type: SenderMatchType::Exact,
            },
            SenderRule {
                id: "snapp_contains".into(),
                pattern: "Snapp".into(),
                match_type: SenderMatchType::Contains,
            },
            SenderRule {
                id: "shortcode_prefix".into(),
                pattern: "983000".into(),
                match_type: SenderMatchType::StartsWith,
            },
        ],
        whitelist_content: vec![
            ContentRule {
                id: "otp".into(),
                template: "رمز".into(),
            },
            ContentRule {
                id: "verify".into(),
                template: "کد تایید *".into(),
            },
        ],
        blacklist_senders: vec![SenderRule {
            id: "spam_sender".into(),
            pattern: "98300012".into(),
            match_type: SenderMatchType::Exact,
        }],
        blacklist_content: vec![
            ContentRule {
                id: "discount".into(),
                template: "تخفیف * درصد".into(),
            },
            ContentRule {
                id: "unsubscribe".into(),
                template: "لغو".into(),
            },
        ],
    }
}

#[test]
fn export_import_roundtrip_keeps_every_rule_in_order() {
    let original = rich_config();

    let json = export_rules_json(original.clone()).unwrap();
    let imported = import_rules_json(json.clone()).unwrap();

    // Equality is order-sensitive, so a reordered or dropped rule fails here.
    assert_eq!(imported, original);
    assert!(
        json.contains("\"version\": 1"),
        "export is versioned: {json}"
    );
    assert!(
        json.contains("\"exported_at\""),
        "export is timestamped: {json}"
    );

    // Exporting the imported copy produces the same rules again.
    let second = import_rules_json(export_rules_json(imported).unwrap()).unwrap();
    assert_eq!(second, original);
}

#[test]
fn bare_rules_file_imports_like_an_export() {
    let original = rich_config();
    let json = export_rules_json(original.clone()).unwrap();
    let bare = serde_json::to_string_pretty(&original).unwrap();

    // The exported envelope and a raw `homa_rules.json` must read the same.
    assert_eq!(import_rules_json(bare).unwrap(), original);
    assert_eq!(import_rules_json(json).unwrap(), original);
}

#[test]
fn exported_bundle_survives_the_on_device_file_format() {
    // What the UI does: save to disk, read the file back, import it.
    let file = TempRulesFile::new("bundle_from_file");
    let original = rich_config();
    save_config(file.string(), original.clone()).unwrap();

    let from_disk = load_config(file.string()).unwrap();
    assert_eq!(from_disk, original);

    let imported = import_rules_json(fs::read_to_string(file.path()).unwrap()).unwrap();
    assert_eq!(imported, original);
}

#[test]
fn import_rejects_newer_bundles_and_unsafe_rules() {
    let newer = r#"{"version": 99, "exported_at": 0, "config": {
        "block_all_named_senders": false,
        "whitelist_senders": [], "whitelist_content": [],
        "blacklist_senders": [], "blacklist_content": []}}"#;
    assert!(matches!(
        import_rules_json(newer.into()),
        Err(FilterError::Json(message)) if message.contains("newer")
    ));

    // Wildcard-only content templates would match every message.
    let catch_all = r#"{"block_all_named_senders": false,
        "whitelist_senders": [], "whitelist_content": [],
        "blacklist_senders": [],
        "blacklist_content": [{"id": "x", "template": " ** "}]}"#;
    assert!(matches!(
        import_rules_json(catch_all.into()),
        Err(FilterError::Json(message)) if message.contains("every message")
    ));

    // An empty sender pattern can never match and is a file error.
    let empty_sender = r#"{"block_all_named_senders": false,
        "whitelist_senders": [], "whitelist_content": [],
        "blacklist_senders": [{"id": "y", "pattern": "   ", "match_type": "Contains"}],
        "blacklist_content": []}"#;
    assert!(matches!(
        import_rules_json(empty_sender.into()),
        Err(FilterError::Json(message)) if message.contains("empty pattern")
    ));

    // A wildcard next to a literal is a valid template.
    let valid = r#"{"block_all_named_senders": false,
        "whitelist_senders": [], "whitelist_content": [],
        "blacklist_senders": [],
        "blacklist_content": [{"id": "z", "template": "لغو *"}]}"#;
    assert_eq!(
        import_rules_json(valid.into())
            .unwrap()
            .blacklist_content
            .len(),
        1
    );
}

#[test]
fn merge_is_a_normalized_union_and_idempotent() {
    let base = rich_config();
    let incoming = FilterConfig {
        block_all_named_senders: false, // merge is a logical OR
        whitelist_senders: vec![
            // Arabic Kaf + surrounding spaces: same normalized key as "BANK".
            SenderRule {
                id: "bank_dup".into(),
                pattern: "  BANK  ".into(),
                match_type: SenderMatchType::Exact,
            },
            // Same pattern, different match type: a genuinely different rule.
            SenderRule {
                id: "bank_contains".into(),
                pattern: "BANK".into(),
                match_type: SenderMatchType::Contains,
            },
            SenderRule {
                id: "divar_contains".into(),
                pattern: "Divar".into(),
                match_type: SenderMatchType::Contains,
            },
        ],
        whitelist_content: vec![
            ContentRule {
                id: "otp_dup".into(),
                template: " رمز ".into(),
            },
            ContentRule {
                id: "login".into(),
                template: "ورود".into(),
            },
        ],
        blacklist_senders: vec![SenderRule {
            id: "spam_sender_dup".into(),
            pattern: "98300012".into(),
            match_type: SenderMatchType::Exact,
        }],
        blacklist_content: vec![
            // Tatweel is stripped by normalization, so this duplicates "تخفیف * درصد".
            ContentRule {
                id: "discount_dup".into(),
                template: "تـخـفـیـف * درصد".into(),
            },
            ContentRule {
                id: "haraj".into(),
                template: "حراج".into(),
            },
        ],
    };

    let merged = merge_configs(base.clone(), incoming.clone());

    assert!(
        merged.block_all_named_senders,
        "base flag survives the union"
    );
    assert_eq!(merged.whitelist_senders.len(), 5);
    assert_eq!(merged.whitelist_content.len(), 3);
    assert_eq!(merged.blacklist_senders.len(), 1);
    assert_eq!(merged.blacklist_content.len(), 3);

    // Base rules keep their positions; only new rules are appended.
    assert_eq!(merged.whitelist_senders[4].id, "divar_contains");
    assert_eq!(merged.whitelist_content[2].id, "login");
    assert_eq!(merged.blacklist_content[2].id, "haraj");

    // Merging the same input again changes nothing.
    assert_eq!(merge_configs(merged.clone(), incoming), merged);
}

#[test]
fn merged_rules_can_be_saved_exported_and_imported() {
    let file = TempRulesFile::new("merged_roundtrip");
    let merged = merge_configs(rich_config(), rich_config());
    save_config(file.string(), merged.clone()).unwrap();

    assert_eq!(load_config(file.string()).unwrap(), merged);
    let imported = import_rules_json(export_rules_json(merged.clone()).unwrap()).unwrap();
    assert_eq!(imported, merged);
}
