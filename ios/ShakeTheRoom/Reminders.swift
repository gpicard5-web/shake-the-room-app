import Foundation
import UserNotifications
import FirebaseCore
import FirebaseMessaging

/// Notification settings and on-device show reminders.
///
/// Two kinds of notifications:
///  - "New show" alerts are pushes sent by the show checker through Firebase
///    when a show appears on the website. Toggled by subscribing to a topic.
///  - Show reminders are scheduled on the phone itself for every upcoming show
///    (the day before and/or the day of), and rescheduled whenever the list
///    of shows changes.
@MainActor
final class Reminders {
    static let shared = Reminders()

    private let defaults = UserDefaults.standard
    private let center = UNUserNotificationCenter.current()
    private let idPrefix = "show-reminder-"

    var newShowAlerts: Bool {
        get { defaults.object(forKey: "newShowAlerts") as? Bool ?? true }
        set { defaults.set(newValue, forKey: "newShowAlerts"); updateTopicSubscription() }
    }
    var dayBefore: Bool {
        get { defaults.object(forKey: "dayBefore") as? Bool ?? false }
        set { defaults.set(newValue, forKey: "dayBefore") }
    }
    var dayOf: Bool {
        get { defaults.object(forKey: "dayOf") as? Bool ?? true }
        set { defaults.set(newValue, forKey: "dayOf") }
    }

    /// Asks for permission once; returns whether notifications are allowed.
    @discardableResult
    func requestPermission() async -> Bool {
        let granted = (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        if granted { updateTopicSubscription() }
        return granted
    }

    func updateTopicSubscription() {
        guard FirebaseApp.app() != nil else { return }
        let messaging = Messaging.messaging()
        if newShowAlerts {
            messaging.subscribe(toTopic: Config.newShowsTopic)
        } else {
            messaging.unsubscribe(fromTopic: Config.newShowsTopic)
        }
    }

    /// Replaces all scheduled reminders with ones for the given shows.
    func sync(with shows: [Show]) async {
        let pending = await center.pendingNotificationRequests()
        center.removePendingNotificationRequests(
            withIdentifiers: pending.map(\.identifier).filter { $0.hasPrefix(idPrefix) })

        let settings = await center.notificationSettings()
        guard settings.authorizationStatus == .authorized else { return }

        var requests: [UNNotificationRequest] = []
        for show in shows {
            if dayBefore, let r = request(for: show, daysBefore: 1, hour: 18,
                                          title: "Tomorrow: Shake The Room",
                                          body: "\(show.displayVenue), \(show.location) · \(show.timeText)") {
                requests.append(r)
            }
            if dayOf, let r = request(for: show, daysBefore: 0, hour: 12,
                                      title: "Shake The Room plays tonight!",
                                      body: "\(show.displayVenue), \(show.location) · \(show.timeText)") {
                requests.append(r)
            }
        }
        // iOS keeps at most 64 pending local notifications per app.
        for r in requests.prefix(60) {
            try? await center.add(r)
        }
    }

    private func request(for show: Show, daysBefore: Int, hour: Int,
                         title: String, body: String) -> UNNotificationRequest? {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = show.zone
        let parts = show.date.split(separator: "-").compactMap { Int($0) }
        guard parts.count == 3,
              let showDay = cal.date(from: DateComponents(year: parts[0], month: parts[1], day: parts[2])),
              let day = cal.date(byAdding: .day, value: -daysBefore, to: showDay),
              let fireDate = cal.date(bySettingHour: hour, minute: 0, second: 0, of: day),
              fireDate > Date()
        else { return nil }

        let content = UNMutableNotificationContent()
        content.title = title
        content.body = body
        content.sound = .default
        content.userInfo = ["showId": show.id]

        var comps = cal.dateComponents([.year, .month, .day, .hour, .minute], from: fireDate)
        comps.timeZone = show.zone
        let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
        return UNNotificationRequest(identifier: "\(idPrefix)\(daysBefore)-\(show.id)",
                                     content: content, trigger: trigger)
    }
}
