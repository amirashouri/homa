import SwiftUI

struct OnboardingView: View {
    private let steps: [(String, String)] = [
        ("1", "Open the Settings app on your iPhone."),
        ("2", "Go to Messages, then Unknown & Spam."),
        ("3", "Enable Homa under SMS Filtering."),
        ("4", "Return here and use Test SMS Filter to confirm a message is classified as you expect."),
    ]

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Text("Homa filters spam locally. Your messages and rules never leave the device.")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }

                Section("Enable the filter") {
                    ForEach(steps, id: \.0) { number, text in
                        HStack(alignment: .top, spacing: 12) {
                            Text(number)
                                .fontWeight(.bold)
                                .foregroundStyle(.white)
                                .frame(width: 26, height: 26)
                                .background(Color.accentColor, in: Circle())
                            Text(text)
                        }
                        .padding(.vertical, 4)
                    }
                }

                Section("Tips") {
                    Text("Use * as a wildcard in keyword templates, for example: تخفیف * درصد")
                    Text("OTP and transaction keywords are always allowed first, even if a sender matches a blacklist rule.")
                }
            }
            .navigationTitle("Setup Guide")
        }
    }
}
