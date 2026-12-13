import Foundation

struct Show: Codable, Identifiable, Hashable {
    let id: String
    let date: String          // "2026-12-18", the show's local date
    let startTime: String?    // "22:00", local to the venue
    let endTime: String?
    let startsAt: Date        // exact start, with the venue's time zone applied
    let timeZone: String
    let venue: String
    let location: String
    let tbd: Bool

    var zone: TimeZone { TimeZone(identifier: timeZone) ?? .current }

    var dayText: String { format("EEE") }
    var monthText: String { format("MMM").uppercased() }
    var dayNumber: String { format("d") }
    var longDate: String { format("EEEE, MMMM d") }

    var timeText: String {
        guard let startTime else { return "Time TBA" }
        let start = Self.prettyTime(startTime)
        guard let endTime else { return start }
        return "\(start) – \(Self.prettyTime(endTime))"
    }

    var displayVenue: String { venue == "TBD" ? "Venue to be announced" : venue }

    var mapsURL: URL? {
        guard venue != "TBD" else { return nil }
        var c = URLComponents(string: "https://maps.apple.com/")!
        c.queryItems = [URLQueryItem(name: "q", value: "\(venue), \(location)")]
        return c.url
    }

    private func format(_ pattern: String) -> String {
        let f = DateFormatter()
        f.locale = Locale(identifier: "en_US")
        f.timeZone = zone
        f.dateFormat = pattern
        return f.string(from: startsAt)
    }

    static func prettyTime(_ hhmm: String) -> String {
        let parts = hhmm.split(separator: ":").compactMap { Int($0) }
        guard parts.count == 2 else { return hhmm }
        let (h, m) = (parts[0], parts[1])
        let suffix = h >= 12 ? "pm" : "am"
        let h12 = h % 12 == 0 ? 12 : h % 12
        return m == 0 ? "\(h12)\(suffix)" : String(format: "%d:%02d%@", h12, m, suffix)
    }
}

struct ShowsFeed: Codable {
    let updatedAt: Date
    let shows: [Show]
}

struct BandInfo: Codable {
    struct Link: Codable, Hashable {
        let title: String
        let url: URL
    }
    let name: String
    let tagline: String?
    let bio: String
    let photoURL: URL?
    let links: [Link]

    static let fallback = BandInfo(
        name: "Shake The Room",
        tagline: "Shaking up your playlist! Any decade, any genre, we make it rock!",
        bio: "Shake The Room delivers a supercharged mix of iconic hits from the 90s and 00s along with a sampling of classic party tracks. Our deep catalog contains an extensive variety of songs from the rock, pop & country genres which are delivered with a rock edge. Every performance is customized to fit the venue and connect with the crowd and our dynamic stage presence makes every STR show a one-of-a-kind experience!",
        photoURL: URL(string: "https://www.shaketheroomband.com/images/bandpicnew.png"),
        links: [.init(title: "Website", url: Config.websiteURL)]
    )
}

struct Song: Codable, Hashable, Identifiable {
    let artist: String
    let title: String
    let display: String
    let categories: [String]
    let era: String?
    var id: String { display + categories.joined() }
}

struct SongFilter: Codable, Hashable, Identifiable {
    let id: String
    let label: String
}

struct SongsFeed: Codable {
    let filters: [SongFilter]
    let songs: [Song]
}

extension Show {
    /// When the show ends, allowing for sets that run past midnight.
    var endsAt: Date {
        guard let startTime, let endTime else { return startsAt.addingTimeInterval(4 * 3600) }
        func minutes(_ s: String) -> Int {
            let p = s.split(separator: ":").compactMap { Int($0) }
            return p.count == 2 ? p[0] * 60 + p[1] : 0
        }
        var length = minutes(endTime) - minutes(startTime)
        if length <= 0 { length += 24 * 60 }
        return startsAt.addingTimeInterval(TimeInterval(length * 60))
    }

    /// Requests are open from an hour before the show until it ends.
    func requestsOpen(at date: Date = Date()) -> Bool {
        startTime != nil && date >= startsAt.addingTimeInterval(-Config.requestsOpenBefore) && date < endsAt
    }
}
