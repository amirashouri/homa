import SwiftUI

struct AddRuleSheet: Identifiable {
    let id = UUID()
    let isSender: Bool
    let whitelist: Bool
}

struct RuleManagementView: View {
    @EnvironmentObject private var store: RulesStore
    @State private var sheet: AddRuleSheet?

    var body: some View {
        Form {
            Section {
                Toggle(
                    "Block all named senders",
                    isOn: Binding(
                        get: { store.config.blockAllNamedSenders },
                        set: { store.setBlockAllNamed($0) }
                    )
                )
                Text("Blocks alphanumeric sender IDs such as Snapp or Digikala. Allowed keywords and saved contacts still pass.")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            } header: {
                Text("Protection")
            }

            senderSection(
                title: "Whitelisted senders",
                rules: store.config.whitelistSenders,
                whitelist: true
            )
            senderSection(
                title: "Blacklisted senders",
                rules: store.config.blacklistSenders,
                whitelist: false
            )
            contentSection(
                title: "Whitelisted keywords",
                rules: store.config.whitelistContent,
                whitelist: true
            )
            contentSection(
                title: "Blacklisted keywords / templates",
                rules: store.config.blacklistContent,
                whitelist: false
            )
        }
        .navigationTitle("Filter Rules")
        .sheet(item: $sheet) { target in
            AddRuleView(target: target)
                .environmentObject(store)
        }
    }

    private func senderSection(title: String, rules: [SenderRule], whitelist: Bool) -> some View {
        Section {
            ForEach(rules, id: \.id) { rule in
                HStack {
                    VStack(alignment: .leading) {
                        Text(rule.pattern)
                        Text(matchLabel(rule.matchType))
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                    Button(role: .destructive) {
                        store.removeSender(id: rule.id, whitelist: whitelist)
                    } label: {
                        Image(systemName: "trash")
                    }
                }
            }
            Button("Add sender") {
                sheet = AddRuleSheet(isSender: true, whitelist: whitelist)
            }
        } header: {
            Text(title)
        }
    }

    private func contentSection(title: String, rules: [ContentRule], whitelist: Bool) -> some View {
        Section {
            ForEach(rules, id: \.id) { rule in
                HStack {
                    Text(rule.template)
                    Spacer()
                    Button(role: .destructive) {
                        store.removeContent(id: rule.id, whitelist: whitelist)
                    } label: {
                        Image(systemName: "trash")
                    }
                }
            }
            Button("Add keyword or template") {
                sheet = AddRuleSheet(isSender: false, whitelist: whitelist)
            }
        } header: {
            Text(title)
        }
    }

    private func matchLabel(_ type: SenderMatchType) -> String {
        switch type {
        case .exact: return "Exact"
        case .contains: return "Contains"
        case .startsWith: return "Starts with"
        }
    }
}

struct AddRuleView: View {
    let target: AddRuleSheet

    @EnvironmentObject private var store: RulesStore
    @Environment(\.dismiss) private var dismiss
    @State private var text = ""
    @State private var matchType: SenderMatchType = .exact

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField(
                        target.isSender ? "Sender or pattern" : "Keyword or template (use * as wildcard)",
                        text: $text
                    )
                }
                if target.isSender {
                    Section {
                        Picker("Match type", selection: $matchType) {
                            Text("Exact").tag(SenderMatchType.exact)
                            Text("Contains").tag(SenderMatchType.contains)
                            Text("Starts with").tag(SenderMatchType.startsWith)
                        }
                    }
                }
            }
            .navigationTitle(target.isSender ? "Add sender" : "Add keyword")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Add") {
                        if target.isSender {
                            store.addSender(text, matchType: matchType, whitelist: target.whitelist)
                        } else {
                            store.addContent(text, whitelist: target.whitelist)
                        }
                        dismiss()
                    }
                    .disabled(text.trimmingCharacters(in: .whitespaces).isEmpty)
                }
            }
        }
    }
}
