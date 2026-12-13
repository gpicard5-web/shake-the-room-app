import SwiftUI
import UserNotifications

struct ShowsView: View {
    @Environment(ShowStore.self) private var store
    @State private var notificationsUndecided = false
    @State private var path: [Show] = []

    var body: some View {
        NavigationStack(path: $path) {
            List {
                Section {
                    BandLogo()
                        .padding(.horizontal, 4)
                        .listRowInsets(EdgeInsets())
                        .listRowBackground(Color.clear)
                }

                if let next = nextShow {
                    Section {
                        CountdownCard(show: next) { path = [next] }
                    }
                }

                if notificationsUndecided {
                    Section {
                        EnableAlertsCard {
                            Task {
                                await Reminders.shared.requestPermission()
                                await checkPermission()
                                await Reminders.shared.sync(with: store.upcoming)
                            }
                        }
                    }
                }

                Section {
                    if store.upcoming.isEmpty {
                        emptyState
                    } else {
                        ForEach(store.upcoming) { show in
                            NavigationLink(value: show) { ShowRow(show: show) }
                        }
                    }
                } header: {
                    Text("Upcoming Shows")
                } footer: {
                    footer
                }
            }
            .navigationTitle("Shows")
            .navigationBarTitleDisplayMode(.inline)
            .navigationDestination(for: Show.self) { ShowDetailView(show: $0) }
            .refreshable { await store.refresh() }
            .task {
                await checkPermission()
                // Screenshot mode: `-openFirstShow YES` opens the first show.
                if UserDefaults.standard.bool(forKey: "openFirstShow") {
                    if store.upcoming.isEmpty { await store.refresh() }
                    if let first = store.upcoming.first { path = [first] }
                }
            }
        }
    }

    /// The next show with a set start time, or still running (shows count
    /// as "on" for three hours after they start).
    private var nextShow: Show? {
        let cutoff = Date().addingTimeInterval(-3 * 3600)
        return store.upcoming.first { $0.startTime != nil && $0.startsAt > cutoff }
    }

    @ViewBuilder private var emptyState: some View {
        if store.isLoading {
            HStack { Spacer(); ProgressView(); Spacer() }
        } else {
            VStack(spacing: 8) {
                Image(systemName: "calendar.badge.clock").font(.largeTitle).foregroundStyle(.secondary)
                Text("No upcoming shows posted yet.").font(.headline)
                Text("Turn on alerts and we'll let you know the moment one is added.")
                    .font(.subheadline).foregroundStyle(.secondary).multilineTextAlignment(.center)
            }
            .frame(maxWidth: .infinity)
            .padding(.vertical, 24)
        }
    }

    @ViewBuilder private var footer: some View {
        VStack(alignment: .leading, spacing: 4) {
            if let message = store.errorMessage { Text(message) }
            if let updated = store.lastUpdated {
                Text("Synced with shaketheroomband.com \(updated.formatted(.relative(presentation: .named)))")
            }
        }
    }

    private func checkPermission() async {
        let status = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
        notificationsUndecided = status == .notDetermined
    }
}

struct ShowRow: View {
    let show: Show

    var body: some View {
        HStack(spacing: 14) {
            VStack(spacing: 0) {
                Text(show.monthText).font(.caption.bold()).foregroundStyle(Color.accentColor)
                Text(show.dayNumber).font(.title2.bold())
                Text(show.dayText.uppercased()).font(.caption2).foregroundStyle(.secondary)
            }
            .frame(width: 52)
            .padding(.vertical, 6)
            .background(.white.opacity(0.06), in: RoundedRectangle(cornerRadius: 10))

            VStack(alignment: .leading, spacing: 3) {
                Text(show.displayVenue).font(.headline)
                Text(show.location).font(.subheadline).foregroundStyle(.secondary)
                Text(show.timeText).font(.subheadline).foregroundStyle(.secondary)
            }
        }
        .padding(.vertical, 2)
    }
}

struct EnableAlertsCard: View {
    let enable: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Label("Never miss a show", systemImage: "bell.badge.fill").font(.headline)
            Text("Get an alert when a new show is announced, plus a reminder on show day.")
                .font(.subheadline).foregroundStyle(.secondary)
            Button(action: enable) {
                Text("Turn On Alerts").bold().frame(maxWidth: .infinity)
            }
            .buttonStyle(.borderedProminent)
        }
        .padding(.vertical, 6)
    }
}
