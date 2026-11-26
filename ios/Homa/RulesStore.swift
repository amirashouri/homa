import Foundation
import SwiftUI

final class RulesStore: ObservableObject {
    @Published var config: FilterConfig

    init() {
        config = ConfigStore.load()
    }

    func setBlockAllNamed(_ enabled: Bool) {
        config.blockAllNamedSenders = enabled
        persist()
    }

    func addSender(_ pattern: String, matchType: SenderMatchType, whitelist: Bool) {
        let rule = SenderRule(id: UUID().uuidString, pattern: pattern, matchType: matchType)
        if whitelist {
            config.whitelistSenders.append(rule)
        } else {
            config.blacklistSenders.append(rule)
        }
        persist()
    }

    func addContent(_ template: String, whitelist: Bool) {
        let rule = ContentRule(id: UUID().uuidString, template: template)
        if whitelist {
            config.whitelistContent.append(rule)
        } else {
            config.blacklistContent.append(rule)
        }
        persist()
    }

    func removeSender(id: String, whitelist: Bool) {
        if whitelist {
            config.whitelistSenders.removeAll { $0.id == id }
        } else {
            config.blacklistSenders.removeAll { $0.id == id }
        }
        persist()
    }

    func removeContent(id: String, whitelist: Bool) {
        if whitelist {
            config.whitelistContent.removeAll { $0.id == id }
        } else {
            config.blacklistContent.removeAll { $0.id == id }
        }
        persist()
    }

    private func persist() {
        ConfigStore.save(config)
    }
}
