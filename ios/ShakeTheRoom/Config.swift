import Foundation

/// Where the app reads its data. The show-checker job keeps these files in
/// sync with shaketheroomband.com, so the app never needs an update when
/// shows or the bio change.
enum Config {
    /// The GitHub repository that runs the show checker.
    static let feedBase = URL(string: "https://raw.githubusercontent.com/gpicard5-web/shake-the-room-app/main/feed/")!
    static let showsURL = feedBase.appendingPathComponent("shows.json")
    static let bandURL = feedBase.appendingPathComponent("band.json")
    static let songsURL = feedBase.appendingPathComponent("songs.json")

    /// The website's own request relay, which forwards to the band's Discord.
    static let requestURL = URL(string: "https://www.shaketheroomband.com/scripts/request-song.php")!
    /// Requests open this long before a show starts (same as the website).
    static let requestsOpenBefore: TimeInterval = 3600

    static let websiteURL = URL(string: "https://www.shaketheroomband.com")!
    static let showsPageURL = URL(string: "https://www.shaketheroomband.com/shows.html")!

    /// Firebase topic every install subscribes to for "new show" pushes.
    static let newShowsTopic = "new-shows"
    static let refreshTaskID = "com.shaketheroomband.app.refresh"
}
