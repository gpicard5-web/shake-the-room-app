import SwiftUI

struct RootView: View {
    /// Launch with `-startTab band` (or `alerts`) to open on another tab;
    /// used for taking screenshots.
    @State private var tab = UserDefaults.standard.string(forKey: "startTab") ?? "shows"

    var body: some View {
        TabView(selection: $tab) {
            ShowsView()
                .tabItem { Label("Shows", systemImage: "music.mic") }
                .tag("shows")
            AboutView()
                .tabItem { Label("The Band", systemImage: "person.3.fill") }
                .tag("band")
            NotificationSettingsView()
                .tabItem { Label("Alerts", systemImage: "bell.badge.fill") }
                .tag("alerts")
        }
    }
}

/// The band logo from the asset catalog, or a text wordmark until one is added.
struct BandLogo: View {
    var height: CGFloat = 80

    var body: some View {
        if UIImage(named: "Logo") != nil {
            Image("Logo")
                .resizable()
                .scaledToFit()
                .frame(height: height)
        } else {
            Text("SHAKE THE ROOM")
                .font(.system(size: height * 0.32, weight: .black))
                .italic()
                .foregroundStyle(Color.accentColor)
                .frame(height: height)
        }
    }
}
