import SwiftUI

struct RootView: View {
    var body: some View {
        TabView {
            ShowsView()
                .tabItem { Label("Shows", systemImage: "music.mic") }
            AboutView()
                .tabItem { Label("The Band", systemImage: "person.3.fill") }
            NotificationSettingsView()
                .tabItem { Label("Alerts", systemImage: "bell.badge.fill") }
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
