import Foundation

/// Where the app reads its data. The show-checker job keeps these files in
/// sync with shaketheroomband.com, so the app never needs an update when
/// shows or the bio change.
enum Config {
    /// Replace OWNER/REPO with the GitHub repository that runs the show checker.
    static let feedBase = URL(string: "https://raw.githubusercontent.com/OWNER/REPO/main/feed/")!
    static let showsURL = feedBase.appendingPathComponent("shows.json")
    static let bandURL = feedBase.appendingPathComponent("band.json")

    static let websiteURL = URL(string: "https://www.shaketheroomband.com")!
    static let showsPageURL = URL(string: "https://www.shaketheroomband.com/shows.html")!

    /// Firebase topic every install subscribes to for "new show" pushes.
    static let newShowsTopic = "new-shows"
    static let refreshTaskID = "com.shaketheroomband.app.refresh"
}
