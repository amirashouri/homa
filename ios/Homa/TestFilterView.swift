import SwiftUI

struct TestFilterView: View {
    @State private var sender = ""
    @State private var messageBody = ""
    @State private var verdict: FilterVerdict?
    @State private var errorMessage = ""

    var body: some View {
        NavigationStack {
            Form {
                Section("Test SMS Filter") {
                    TextField("Sender ID or name", text: $sender)
                        .textInputAutocapitalization(.never)
                    TextEditor(text: $messageBody)
                        .frame(minHeight: 110)
                    Button("Evaluate") {
                        evaluate()
                    }
                    .buttonStyle(.borderedProminent)
                }

                if let verdict {
                    Section("Result") {
                        HStack {
                            Image(systemName: verdictLabel(verdict).icon)
                                .foregroundStyle(verdictLabel(verdict).color)
                            VStack(alignment: .leading) {
                                Text(verdictLabel(verdict).title)
                                    .fontWeight(.semibold)
                                Text("Evaluated on-device with your current rules.")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                    }
                }

                if !errorMessage.isEmpty {
                    Section {
                        Text(errorMessage).foregroundStyle(.red)
                    }
                }
            }
            .navigationTitle("Test SMS Filter")
        }
    }

    private func evaluate() {
        do {
            verdict = try evaluateSms(
                configPath: ConfigStore.configPath,
                sender: sender,
                body: messageBody
            )
            errorMessage = ""
        } catch {
            verdict = nil
            errorMessage = "Could not evaluate: \(error.localizedDescription)"
        }
    }

    private func verdictLabel(_ verdict: FilterVerdict) -> (title: String, icon: String, color: Color) {
        switch verdict {
        case .junk:
            return ("Junk — would be blocked", "xmark.shield.fill", .red)
        default:
            return ("Allowed", "checkmark.shield.fill", .green)
        }
    }
}
