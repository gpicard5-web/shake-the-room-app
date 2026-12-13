import Foundation
import Observation

/// Loads shows and band info from the feed, keeps a copy on disk so the app
/// works offline, and keeps show reminders in step with the latest list.
@MainActor
@Observable
final class ShowStore {
    static let shared = ShowStore()

    private(set) var shows: [Show] = []
    private(set) var band: BandInfo = .fallback
    private(set) var songs: SongsFeed?
    private(set) var lastUpdated: Date?
    private(set) var isLoading = false
    private(set) var errorMessage: String?

    /// Shows that haven't finished yet (late shows count until 6am next day).
    var upcoming: [Show] {
        let cutoff = Date().addingTimeInterval(-8 * 3600)
        return shows.filter { $0.startsAt >= cutoff }.sorted { $0.startsAt < $1.startsAt }
    }

    private let decoder: JSONDecoder = {
        let d = JSONDecoder()
        d.dateDecodingStrategy = .custom { decoder in
            let s = try decoder.singleValueContainer().decode(String.self)
            let f = ISO8601DateFormatter()
            f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
            if let date = f.date(from: s) { return date }
            f.formatOptions = [.withInternetDateTime]
            if let date = f.date(from: s) { return date }
            throw DecodingError.dataCorruptedError(in: try decoder.singleValueContainer(),
                                                   debugDescription: "Bad date \(s)")
        }
        return d
    }()

    private var cacheDir: URL {
        FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
    }

    init() {
        loadCache()
    }

    /// Returns true if the list of shows changed.
    @discardableResult
    func refresh() async -> Bool {
        isLoading = true
        defer { isLoading = false }
        let before = shows.map(\.id)
        do {
            async let showsData = fetch(Config.showsURL)
            async let bandData = fetch(Config.bandURL)
            async let songsData = fetch(Config.songsURL)

            let data = try await showsData
            let feed = try decoder.decode(ShowsFeed.self, from: data)
            shows = feed.shows
            lastUpdated = feed.updatedAt
            errorMessage = nil
            try? data.write(to: cacheDir.appendingPathComponent("shows.json"))

            if let data = try? await bandData, let info = try? decoder.decode(BandInfo.self, from: data) {
                band = info
                try? data.write(to: cacheDir.appendingPathComponent("band.json"))
            }
            if let data = try? await songsData, let feed = try? decoder.decode(SongsFeed.self, from: data) {
                songs = feed
                try? data.write(to: cacheDir.appendingPathComponent("songs.json"))
            }
        } catch {
            errorMessage = shows.isEmpty
                ? "Couldn't load shows. Check your connection and pull to refresh."
                : "Showing saved shows. Couldn't reach the server."
        }
        await Reminders.shared.sync(with: upcoming)
        return before != shows.map(\.id)
    }

    private func fetch(_ url: URL) async throws -> Data {
        var request = URLRequest(url: url)
        request.cachePolicy = .reloadIgnoringLocalCacheData
        let (data, response) = try await URLSession.shared.data(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { throw URLError(.badServerResponse) }
        return data
    }

    private func loadCache() {
        if let data = try? Data(contentsOf: cacheDir.appendingPathComponent("shows.json")),
           let feed = try? decoder.decode(ShowsFeed.self, from: data) {
            shows = feed.shows
            lastUpdated = feed.updatedAt
        }
        if let data = try? Data(contentsOf: cacheDir.appendingPathComponent("band.json")),
           let info = try? decoder.decode(BandInfo.self, from: data) {
            band = info
        }
        if let data = try? Data(contentsOf: cacheDir.appendingPathComponent("songs.json")),
           let feed = try? decoder.decode(SongsFeed.self, from: data) {
            songs = feed
        }
    }

    /// The show taking requests right now, if any.
    var showTakingRequests: Show? {
        if UserDefaults.standard.bool(forKey: "requestsAlwaysOpen") { return upcoming.first }
        return shows.first { $0.requestsOpen() }
    }
}
