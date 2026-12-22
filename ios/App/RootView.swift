import SwiftUI

struct RootView: View {
    var body: some View {
        TabView {
            tab("Overview", "sun.max", OverviewView())
            tab("Sleep", "bed.double", SleepView())
            tab("Apps", "square.grid.2x2", AppsView())
            tab("Timeline", "list.bullet.below.rectangle", TimelineView())
            tab("Insights", "chart.bar", InsightsView())
        }
    }

    private func tab<Content: View>(_ title: LocalizedStringKey, _ symbol: String, _ content: Content) -> some View {
        AdaptiveNavigation { content.navigationTitle(title) }
            .tabItem { Label(title, systemImage: symbol) }
    }
}

/// `NavigationStack` where it exists, and its predecessor on iOS 15.
struct AdaptiveNavigation<Content: View>: View {
    @ViewBuilder let content: () -> Content

    var body: some View {
        if #available(iOS 16, *) {
            NavigationStack(root: content)
        } else {
            NavigationView(content: content).navigationViewStyle(.stack)
        }
    }
}
