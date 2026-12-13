import SwiftUI

/// The band's songlist, with a Request button on each song while a show is
/// on. Requests go through the website's own request script, which forwards
/// them to the band's private Discord channel, exactly like the website.
struct RequestsView: View {
    @Environment(ShowStore.self) private var store
    @AppStorage("requesterName") private var name = ""
    @State private var filter = "all"
    @State private var search = ""
    @State private var sent: Set<String> = []
    @State private var sending: String?
    @State private var status: (text: String, ok: Bool)?

    var body: some View {
        NavigationStack {
            // Re-check the request window every 30 seconds.
            TimelineView(.periodic(from: .now, by: 30)) { _ in
                let liveShow = store.showTakingRequests
                List {
                    Section { banner(liveShow) }

                    if liveShow != nil {
                        Section {
                            TextField("Your name (optional)", text: $name)
                                .textInputAutocapitalization(.words)
                                .autocorrectionDisabled()
                                .onChange(of: name) { _, v in if v.count > 40 { name = String(v.prefix(40)) } }
                        } footer: {
                            if let status {
                                Text(status.text).foregroundStyle(status.ok ? Color.accentColor : .red)
                            }
                        }
                    }

                    Section {
                        filterChips
                            .listRowInsets(EdgeInsets())
                            .listRowBackground(Color.clear)
                    }

                    Section {
                        if filtered.isEmpty {
                            Text(store.songs == nil ? "Loading the songlist…" : "No songs match.")
                                .foregroundStyle(.secondary)
                        }
                        ForEach(filtered) { song in
                            row(song, open: liveShow != nil)
                        }
                    } header: {
                        Text("\(filtered.count) \(filtered.count == 1 ? "song" : "songs")")
                    } footer: {
                        if filter == "additional" {
                            Text("Not played regularly, but these have all been in our setlist over the years and occasionally make an appearance!")
                        }
                    }
                }
            }
            .navigationTitle("Song Requests")
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $search, placement: .navigationBarDrawer(displayMode: .automatic), prompt: "Search songs or artists")
            .refreshable { await store.refresh() }
        }
    }

    // MARK: Pieces

    @ViewBuilder private func banner(_ live: Show?) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            if let live {
                Label("Requests are open!", systemImage: "music.mic")
                    .font(.headline).foregroundStyle(Color.accentColor)
                Text("We're playing \(live.displayVenue) tonight. Hear something you want to hear? Tap Request and it goes straight to the band. No promises, but we'll do our best!")
                    .font(.subheadline)
            } else {
                Label("Requests open at showtime", systemImage: "clock")
                    .font(.headline)
                if let next = store.upcoming.first(where: { $0.startTime != nil }) {
                    Text("Request buttons appear an hour before each show. Next up: \(next.displayVenue), \(next.longDate) at \(Show.prettyTime(next.startTime ?? "")).")
                        .font(.subheadline).foregroundStyle(.secondary)
                } else {
                    Text("Request buttons appear an hour before each show. Until then, browse the songlist.")
                        .font(.subheadline).foregroundStyle(.secondary)
                }
            }
        }
        .padding(.vertical, 4)
    }

    private var filterChips: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(store.songs?.filters ?? [SongFilter(id: "all", label: "All")]) { f in
                    Button(f.label) { filter = f.id }
                        .font(.subheadline.weight(.semibold))
                        .padding(.horizontal, 14).padding(.vertical, 8)
                        .background(filter == f.id ? Color.accentColor : Color.white.opacity(0.08), in: Capsule())
                        .foregroundStyle(.white)
                        .buttonStyle(.plain)
                }
            }
            .padding(.horizontal, 4)
        }
    }

    private func row(_ song: Song, open: Bool) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(song.title).font(.body.weight(.semibold))
                if !song.artist.isEmpty {
                    Text(song.artist).font(.subheadline).foregroundStyle(.secondary)
                }
            }
            Spacer()
            if open {
                if sent.contains(song.display) {
                    Text("Sent ✓").font(.subheadline.bold()).foregroundStyle(.secondary)
                } else if sending == song.display {
                    ProgressView()
                } else {
                    Button("Request") { Task { await request(song) } }
                        .buttonStyle(.borderedProminent)
                        .controlSize(.small)
                        .disabled(sending != nil)
                }
            }
        }
    }

    private var filtered: [Song] {
        let all = store.songs?.songs ?? []
        let byFilter: [Song]
        switch filter {
        case "all": byFilter = all.filter { !$0.categories.contains("additional") }
        default: byFilter = all.filter { $0.categories.contains(filter) }
        }
        let q = search.trimmingCharacters(in: .whitespaces).lowercased()
        guard !q.isEmpty else { return byFilter }
        // Searching looks through every song, including the additional list.
        return all.filter { $0.display.lowercased().contains(q) }
    }

    // MARK: Sending

    private func request(_ song: Song) async {
        sending = song.display
        defer { sending = nil }
        do {
            let result = try await SongRequest.send(song: song.display, name: name)
            if result.ok {
                sent.insert(song.display)
                status = ("✓ \(result.message) Thanks!", true)
            } else {
                status = (result.message.isEmpty ? "That did not go through." : result.message, false)
            }
        } catch {
            status = ("No connection. Please try again.", false)
        }
    }
}

/// Posts a request the same way the website's songlist page does.
enum SongRequest {
    struct Result { let ok: Bool; let message: String }

    static func send(song: String, name: String) async throws -> Result {
        let boundary = "STR-\(UUID().uuidString)"
        var body = Data()
        for (key, value) in [("name", String(name.prefix(40))), ("website", ""), ("song", song)] {
            body.append("--\(boundary)\r\nContent-Disposition: form-data; name=\"\(key)\"\r\n\r\n\(value)\r\n".data(using: .utf8)!)
        }
        body.append("--\(boundary)--\r\n".data(using: .utf8)!)

        var request = URLRequest(url: Config.requestURL)
        request.httpMethod = "POST"
        request.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")
        request.setValue("ShakeTheRoomApp/iOS", forHTTPHeaderField: "X-Requested-With")
        request.httpBody = body
        request.timeoutInterval = 20

        let (data, _) = try await URLSession.shared.data(for: request)
        guard let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return Result(ok: false, message: "Something went wrong.")
        }
        return Result(ok: json["ok"] as? Bool ?? false, message: json["message"] as? String ?? "")
    }
}
