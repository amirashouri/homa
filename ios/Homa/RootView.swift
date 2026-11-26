import SwiftUI

struct RootView: View {
    @StateObject private var store = RulesStore()

    var body: some View {
        TabView {
            NavigationStack {
                RuleManagementView()
                    .environmentObject(store)
            }
            .tabItem {
                Label("Rules", systemImage: "slider.horizontal.3")
            }

            TestFilterView()
                .tabItem {
                    Label("Test", systemImage: "flask")
                }

            OnboardingView()
                .tabItem {
                    Label("Guide", systemImage: "book")
                }
        }
    }
}
