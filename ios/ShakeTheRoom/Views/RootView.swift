import SwiftUI

struct RootView: View {
    /// Launch with `-startTab band` (or `requests`, `alerts`) to open on another tab;
    /// used for taking screenshots.
    @State private var tab = UserDefaults.standard.string(forKey: "startTab") ?? "shows"

    var body: some View {
        TabView(selection: $tab) {
            ShowsView()
                .tabItem { Label("Shows", systemImage: "music.mic") }
                .tag("shows")
            RequestsView()
                .tabItem { Label("Requests", systemImage: "music.note.list") }
                .tag("requests")
            AboutView()
                .tabItem { Label("The Band", systemImage: "person.3.fill") }
                .tag("band")
            NotificationSettingsView()
                .tabItem { Label("Alerts", systemImage: "bell.badge.fill") }
                .tag("alerts")
        }
    }
}

/// The band logo, as wide as the screen allows, or a text wordmark if the
/// image is missing.
struct BandLogo: View {
    var body: some View {
        if UIImage(named: "Logo") != nil {
            Image("Logo")
                .resizable()
                .scaledToFit()
                .frame(maxWidth: .infinity)
                .accessibilityLabel("Shake The Room")
        } else {
            Text("SHAKE THE ROOM")
                .font(.system(size: 40, weight: .black))
                .italic()
                .foregroundStyle(Color.accentColor)
                .frame(maxWidth: .infinity)
        }
    }
}
