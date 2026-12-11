import SwiftUI
import UserNotifications

struct NotificationSettingsView: View {
    @Environment(ShowStore.self) private var store
    @State private var status: UNAuthorizationStatus = .notDetermined
    @State private var newShowAlerts = Reminders.shared.newShowAlerts
    @State private var dayBefore = Reminders.shared.dayBefore
    @State private var dayOf = Reminders.shared.dayOf

    var body: some View {
        NavigationStack {
            Form {
                if status == .denied {
                    Section {
                        Text("Notifications are off for this app.")
                        Button("Open Settings") {
                            if let url = URL(string: UIApplication.openSettingsURLString) {
                                UIApplication.shared.open(url)
                            }
                        }
                    }
                } else if status == .notDetermined {
                    Section {
                        EnableAlertsCard { Task { await enable() } }
                    }
                }

                Section {
                    Toggle("New shows are announced", isOn: $newShowAlerts)
                } header: {
                    Text("Alert me when")
                } footer: {
                    Text("Sent as soon as a show is added to shaketheroomband.com.")
                }

                Section("Remind me about every show") {
                    Toggle("The day before (6pm)", isOn: $dayBefore)
                    Toggle("On show day (noon)", isOn: $dayOf)
                }
            }
            .disabled(status == .denied)
            .navigationTitle("Alerts")
            .navigationBarTitleDisplayMode(.inline)
            .task { await refreshStatus() }
            .onChange(of: newShowAlerts) { _, v in Reminders.shared.newShowAlerts = v }
            .onChange(of: dayBefore) { _, v in Reminders.shared.dayBefore = v; resync() }
            .onChange(of: dayOf) { _, v in Reminders.shared.dayOf = v; resync() }
        }
    }

    private func enable() async {
        await Reminders.shared.requestPermission()
        await refreshStatus()
        resync()
    }

    private func refreshStatus() async {
        status = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus
    }

    private func resync() {
        Task { await Reminders.shared.sync(with: store.upcoming) }
    }
}
