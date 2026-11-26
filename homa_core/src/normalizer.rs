//! Persian / alphanumeric normalization for Homa.
//!
//! Every sender ID and SMS body is passed through [`normalize_persian`] before
//! any rule is evaluated, so visually identical text written with Arabic or
//! Persian code points compares equal.

/// Normalize Arabic/Persian text for rule matching.
///
/// Applied in this exact order:
/// 1. Arabic Kaf (`ك`, `ڪ`) -> Persian Kaf (`ک`)
/// 2. Arabic Yeh / Alef Maksura (`ي`, `ى`, `ی`) -> Persian Yeh (`ی`)
/// 3. Heh variants (`ہ`, `ۀ`, `ة`) -> Persian Heh (`ه`)
/// 4. Persian (`۰`–`۹`) and Arabic-Indic (`٠`–`٩`) digits -> ASCII digits
/// 5. Tatweel / Kashida (`ـ`) removed completely
/// 6. ZWNJ (`\u{200C}`), ZWJ (`\u{200D}`), tabs, newlines and repeated spaces
///    collapsed into a single ASCII space
/// 7. Latin characters lowercased and leading/trailing whitespace trimmed
pub fn normalize_persian(input: &str) -> String {
    let mut normalized = String::with_capacity(input.len());
    let mut pending_space = false;

    for ch in input.chars() {
        let mapped = match ch {
            '\u{0643}' | '\u{06AA}' => '\u{06A9}', // ك / ڪ -> ک
            '\u{064A}' | '\u{0649}' | '\u{06CC}' => '\u{06CC}', // ي / ى / ی -> ی
            '\u{06C1}' | '\u{06C0}' | '\u{0629}' => '\u{0647}', // ہ / ۀ / ة -> ه
            '\u{06F0}'..='\u{06F9}' => char::from_digit((ch as u32) - 0x06F0, 10).unwrap(),
            '\u{0660}'..='\u{0669}' => char::from_digit((ch as u32) - 0x0660, 10).unwrap(),
            '\u{0640}' => continue, // Tatweel: drop entirely
            '\u{200C}' | '\u{200D}' => ' ', // Nimeh-faseleh / ZWJ
            c if c.is_whitespace() => ' ',
            c => c,
        };

        for lower in mapped.to_lowercase() {
            if lower == ' ' {
                pending_space = true;
            } else {
                if pending_space && !normalized.is_empty() {
                    normalized.push(' ');
                }
                pending_space = false;
                normalized.push(lower);
            }
        }
    }

    normalized
}

/// True when a normalized sender contains at least one alphabetic character.
///
/// Used to detect provider-named senders (`Snapp`, `Digikala`, `Irancell`,
/// Persian brand headers) which have no dial-back phone number.
pub fn is_alphanumeric_sender(normalized_sender: &str) -> bool {
    normalized_sender.chars().any(char::is_alphabetic)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn maps_arabic_letter_variants_to_persian() {
        assert_eq!(normalize_persian("ك"), "ک");
        assert_eq!(normalize_persian("ڪ"), "ک");
        assert_eq!(normalize_persian("ي"), "ی");
        assert_eq!(normalize_persian("ى"), "ی");
        assert_eq!(normalize_persian("ہ"), "ه");
        assert_eq!(normalize_persian("ۀ"), "ه");
        assert_eq!(normalize_persian("ة"), "ه");
    }

    #[test]
    fn converts_persian_and_arabic_indic_digits() {
        assert_eq!(normalize_persian("۰۱۲۳۴۵۶۷۸۹"), "0123456789");
        assert_eq!(normalize_persian("٠١٢٣٤٥٦٧٨٩"), "0123456789");
    }

    #[test]
    fn strips_tatweel() {
        assert_eq!(normalize_persian("تـخـفـیـف"), "تخفیف");
    }

    #[test]
    fn collapses_separators_and_lowercases_latin() {
        assert_eq!(normalize_persian("  Hello   WORLD  "), "hello world");
        assert_eq!(normalize_persian("Snapp\u{200c}0912\t\n  test"), "snapp 0912 test");
        assert_eq!(normalize_persian("   "), "");
    }

    #[test]
    fn detects_named_senders() {
        assert!(is_alphanumeric_sender(&normalize_persian("Snapp")));
        assert!(is_alphanumeric_sender(&normalize_persian("دیجی کالا")));
        assert!(!is_alphanumeric_sender(&normalize_persian("09123456789")));
        assert!(!is_alphanumeric_sender(""));
    }
}
