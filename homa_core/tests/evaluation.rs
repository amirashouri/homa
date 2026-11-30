//! Verdict parity: batch vs. single evaluation, and `explain_sms` vs.
//! `evaluate_sms`.

mod common;

use common::TempRulesFile;
use homa_core::{
    evaluate_sms, evaluate_sms_batch, explain_sms, save_config, ContentRule, FilterConfig,
    FilterExplanation, FilterVerdict, RuleMatchKind, SenderMatchType, SenderRule, SmsInput,
};

/// Rules that exercise every branch of the priority chain.
fn chain_config(block_all_named_senders: bool) -> FilterConfig {
    FilterConfig {
        block_all_named_senders,
        whitelist_senders: vec![SenderRule {
            id: "bank".into(),
            pattern: "بانک".into(),
            match_type: SenderMatchType::Contains,
        }],
        whitelist_content: vec![ContentRule {
            id: "otp".into(),
            template: "رمز".into(),
        }],
        blacklist_senders: vec![SenderRule {
            id: "shortcode".into(),
            pattern: "982".into(),
            match_type: SenderMatchType::StartsWith,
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

fn message(sender: &str, body: &str) -> SmsInput {
    SmsInput {
        sender: sender.into(),
        body: body.into(),
    }
}

#[test]
fn batch_matches_single_verdicts_in_order() {
    let file = TempRulesFile::new("batch_parity");
    save_config(file.string(), chain_config(false)).unwrap();

    // Covers every branch plus Persian/Arabic digit and letter variants, empty
    // bodies and mixed Latin senders. Order matters: verdicts are positional.
    let messages = vec![
        message("Melli Bank", "برداشت 100000 ریال"), // whitelist sender
        message("بانك ملت", "برداشت 100000 ریال"),   // Arabic Kaf in sender
        message("Snapp", "رمز یکبار مصرف: ۱۲۳۴"),    // whitelist content
        message("Snapp", "کد تایید شما 482913 است"), // whitelist content
        message("09120000001", "تـخـفـیـف ۲۰ درصد"), // blacklist content
        message("09120000002", "برای لغو پیامک 11 را ارسال کنید"), // blacklist content
        message("9820001234", "سلام"),                // blacklist sender
        message("09120000003", "سلام، فردا می‌بینمت"), // fallback
        message("09120000004", ""),                  // fallback, empty body
        message(" PromoX ", ""),                     // fallback, Latin sender
    ];
    let expected = vec![
        FilterVerdict::Allow,
        FilterVerdict::Allow,
        FilterVerdict::Allow,
        FilterVerdict::Allow,
        FilterVerdict::Junk,
        FilterVerdict::Junk,
        FilterVerdict::Junk,
        FilterVerdict::Allow,
        FilterVerdict::Allow,
        FilterVerdict::Allow,
    ];

    let batch = evaluate_sms_batch(file.string(), messages.clone()).unwrap();
    let singles: Vec<_> = messages
        .into_iter()
        .map(|message| evaluate_sms(file.string(), message.sender, message.body).unwrap())
        .collect();

    assert_eq!(batch, singles, "batch and single verdicts must agree");
    assert_eq!(batch, expected);
}

#[test]
fn empty_batches_are_allowed_and_return_no_verdicts() {
    let file = TempRulesFile::new("empty_batch");
    save_config(file.string(), chain_config(false)).unwrap();

    assert!(evaluate_sms_batch(file.string(), Vec::new())
        .unwrap()
        .is_empty());
}

#[test]
fn batch_matches_single_after_named_sender_blocking_is_enabled() {
    let file = TempRulesFile::new("batch_named");
    save_config(file.string(), chain_config(true)).unwrap();

    let messages = vec![
        message("Snapp", "رمز یکبار مصرف: ۱۲۳۴"), // whitelist content still wins
        message("دیجی کالا", "سلام"),               // named sender blocked
        message("09120000001", "سلام"),            // numeric sender survives
        message("21211", "سلام"),                  // numeric sender survives
    ];

    let batch = evaluate_sms_batch(file.string(), messages.clone()).unwrap();
    let singles: Vec<_> = messages
        .into_iter()
        .map(|message| evaluate_sms(file.string(), message.sender, message.body).unwrap())
        .collect();

    assert_eq!(batch, singles);
    assert_eq!(
        batch,
        vec![
            FilterVerdict::Allow,
            FilterVerdict::Junk,
            FilterVerdict::Allow,
            FilterVerdict::Allow,
        ]
    );
}

#[test]
fn explain_matches_evaluate_and_names_the_deciding_step() {
    let file = TempRulesFile::new("explain_parity");
    save_config(file.string(), chain_config(true)).unwrap();

    struct Case {
        sender: &'static str,
        body: &'static str,
        verdict: FilterVerdict,
        kind: RuleMatchKind,
        rule_id: Option<&'static str>,
        rule_text: Option<&'static str>,
    }

    let cases = vec![
        Case {
            // Arabic Kaf in the sender matches the normalized whitelist pattern.
            sender: "بانك ملت",
            body: "برداشت 100000 ریال",
            verdict: FilterVerdict::Allow,
            kind: RuleMatchKind::WhitelistSender,
            rule_id: Some("bank"),
            rule_text: Some("بانک"),
        },
        Case {
            sender: "Snapp",
            body: "رمز: ۱۲۳۴",
            verdict: FilterVerdict::Allow,
            kind: RuleMatchKind::WhitelistContent,
            rule_id: Some("otp"),
            rule_text: Some("رمز"),
        },
        Case {
            sender: "دیجی کالا",
            body: "سلام",
            verdict: FilterVerdict::Junk,
            kind: RuleMatchKind::BlockAllNamedSenders,
            rule_id: None,
            rule_text: None,
        },
        Case {
            sender: "9820001234",
            body: "سلام",
            verdict: FilterVerdict::Junk,
            kind: RuleMatchKind::BlacklistSender,
            rule_id: Some("shortcode"),
            rule_text: Some("982"),
        },
        Case {
            // Tatweel + Persian digits are normalized before matching.
            sender: "09120000001",
            body: "تـخـفـیـف ۲۰ درصد",
            verdict: FilterVerdict::Junk,
            kind: RuleMatchKind::BlacklistContent,
            rule_id: Some("discount"),
            rule_text: Some("تخفیف * درصد"),
        },
        Case {
            sender: "09120000002",
            body: "سلام، فردا می‌بینمت",
            verdict: FilterVerdict::Allow,
            kind: RuleMatchKind::Fallback,
            rule_id: None,
            rule_text: None,
        },
    ];

    for case in cases {
        let explained = explain_sms(file.string(), case.sender.into(), case.body.into()).unwrap();
        let verdict = evaluate_sms(file.string(), case.sender.into(), case.body.into()).unwrap();

        assert_eq!(
            explained.verdict, verdict,
            "explain/evaluate disagree for {:?}: {:?}",
            case.body, explained
        );
        assert_eq!(
            explained.verdict, case.verdict,
            "verdict for {:?}",
            case.body
        );
        assert_eq!(explained.kind, case.kind, "kind for {:?}", case.body);
        assert_eq!(
            explained.rule_id.as_deref(),
            case.rule_id,
            "rule id for {:?}",
            case.body
        );
        assert_eq!(
            explained.rule_text.as_deref(),
            case.rule_text,
            "rule text for {:?}",
            case.body
        );
    }
}

#[test]
fn explain_rule_is_the_first_match_in_declaration_order() {
    let file = TempRulesFile::new("explain_first_match");
    save_config(
        file.string(),
        FilterConfig {
            block_all_named_senders: false,
            whitelist_senders: vec![],
            whitelist_content: vec![
                ContentRule {
                    id: "first".into(),
                    template: "تخفیف".into(),
                },
                ContentRule {
                    id: "second".into(),
                    template: "تخفیف * درصد".into(),
                },
            ],
            blacklist_senders: vec![],
            blacklist_content: vec![],
        },
    )
    .unwrap();

    let explained: FilterExplanation =
        explain_sms(file.string(), "09120000001".into(), "تخفیف 20 درصد".into()).unwrap();

    assert_eq!(explained.kind, RuleMatchKind::WhitelistContent);
    assert_eq!(explained.rule_id.as_deref(), Some("first"));
}
