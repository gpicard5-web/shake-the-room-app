import SwiftUI
import BackgroundTasks
import FirebaseCore
import FirebaseMessaging
import UserNotifications

@main
struct ShakeTheRoomApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(ShowStore.shared)
                .tint(Color.accentColor)
                .preferredColorScheme(.dark)
        }
        .onChange(of: scenePhase) { _, phase in
            if phase == .active {
                Task { await ShowStore.shared.refresh() }
            } else if phase == .background {
                AppDelegate.scheduleBackgroundRefresh()
            }
        }
    }
}

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate, MessagingDelegate {
    func application(_ application: UIApplication,
                     didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        // Firebase needs GoogleService-Info.plist; without it (preview builds)
        // the app still runs, just without "new show" pushes.
        if Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil {
            FirebaseApp.configure()
            Messaging.messaging().delegate = self
        }
        UNUserNotificationCenter.current().delegate = self
        application.registerForRemoteNotifications()

        BGTaskScheduler.shared.register(forTaskWithIdentifier: Config.refreshTaskID, using: nil) { task in
            Self.handleBackgroundRefresh(task as! BGAppRefreshTask)
        }
        return true
    }

    // Hand the APNs device token to Firebase (method swizzling is turned off in Info.plist).
    func application(_ application: UIApplication,
                     didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        guard FirebaseApp.app() != nil else { return }
        Messaging.messaging().apnsToken = deviceToken
    }

    func messaging(_ messaging: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        guard fcmToken != nil else { return }
        Task { @MainActor in Reminders.shared.updateTopicSubscription() }
    }

    // Show banners even while the app is open.
    func userNotificationCenter(_ center: UNUserNotificationCenter,
                                willPresent notification: UNNotification) async -> UNNotificationPresentationOptions {
        Task { @MainActor in await ShowStore.shared.refresh() }
        return [.banner, .sound, .list]
    }

    // Tapping a notification opens the app; refresh so the new show is there.
    func userNotificationCenter(_ center: UNUserNotificationCenter,
                                didReceive response: UNNotificationResponse) async {
        await ShowStore.shared.refresh()
    }

    // MARK: Background refresh keeps reminders current even if the app isn't opened.

    static func scheduleBackgroundRefresh() {
        let request = BGAppRefreshTaskRequest(identifier: Config.refreshTaskID)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 6 * 3600)
        try? BGTaskScheduler.shared.submit(request)
    }

    private static func handleBackgroundRefresh(_ task: BGAppRefreshTask) {
        scheduleBackgroundRefresh()
        let work = Task { @MainActor in
            await ShowStore.shared.refresh()
            task.setTaskCompleted(success: true)
        }
        task.expirationHandler = { work.cancel() }
    }
}
