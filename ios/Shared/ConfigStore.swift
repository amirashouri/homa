import Foundation

/// Shared on-device rules file. Both the host app and the filter extension
/// resolve the exact same path inside the App Group container.
enum ConfigStore {
    static let groupIdentifier = "group.com.homa.sms"
    static let fileName = "homa_rules.json"

    static var configURL: URL {
        let container = FileManager.default.containerURL(
            forSecurityApplicationGroupIdentifier: groupIdentifier
        ) ?? FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        return container.appendingPathComponent(fileName)
    }

    static var configPath: String { configURL.path }

    static func load() -> FilterConfig {
        do {
            return try loadConfig(filePath: configPath)
        } catch {
            return defaultConfig()
        }
    }

    static func save(_ config: FilterConfig) {
        try? saveConfig(filePath: configPath, config: config)
    }

    /// Mirrors `FilterConfig::default()` in the Rust core for offline fallback.
    static func defaultConfig() -> FilterConfig {
        FilterConfig(
            blockAllNamedSenders: false,
            whitelistSenders: [],
            whitelistContent: [
                ContentRule(id: "otp", template: "رمز"),
                ContentRule(id: "verify", template: "کد تایید"),
                ContentRule(id: "transaction", template: "تراکنش"),
            ],
            blacklistSenders: [],
            blacklistContent: [
                ContentRule(id: "cancel", template: "لغو"),
                ContentRule(id: "discount_percent", template: "تخفیف * درصد"),
                ContentRule(id: "special_discount", template: "تخفیف ویژه"),
                ContentRule(id: "discount_code", template: "کد تخفیف"),
                ContentRule(id: "haraj", template: "حراج"),
                ContentRule(id: "special_sale", template: "فروش ویژه"),
            ]
        )
    }
}
