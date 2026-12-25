import UserNotifications

protocol Notifying {
    func freeOpen(label: String, nth: Int, left: Int)
    func scheduleTimeUp(app: String, label: String, after seconds: TimeInterval)
    func cancelTimeUp(app: String)
}

/// iOS는 다른 앱 위에 화면을 띄울 수 없어서, 남은 횟수와 시간 끝을 알림으로 알려요.
final class Notifier: NSObject, Notifying, UNUserNotificationCenterDelegate {
    static let shared = Notifier()
    private static let appKey = "app"
    private var center: UNUserNotificationCenter { .current() }

    func requestPermission() async -> Bool { (try? await center.requestAuthorization(options: [.alert, .sound])) ?? false }
    func status() async -> UNAuthorizationStatus { await center.notificationSettings().authorizationStatus }

    func freeOpen(label: String, nth: Int, left: Int) {
        let content = UNMutableNotificationContent()
        content.title = "\(label) 오늘 \(nth)번째"
        content.body = left > 0 ? "그냥 열 수 있는 건 \(left)번 남았어" : "그냥 여는 건 이번이 마지막이야"
        center.add(UNNotificationRequest(identifier: "free-open", content: content, trigger: nil))
    }

    func scheduleTimeUp(app: String, label: String, after seconds: TimeInterval) {
        let content = UNMutableNotificationContent()
        content.title = "\(label), 여기까지 할까?"
        content.body = "약속한 시간이 다 됐어"
        content.sound = .default
        content.userInfo = [Self.appKey: app]
        center.add(UNNotificationRequest(identifier: "time-up-\(app)", content: content,
                                         trigger: UNTimeIntervalNotificationTrigger(timeInterval: max(1, seconds), repeats: false)))
    }

    func cancelTimeUp(app: String) { center.removePendingNotificationRequests(withIdentifiers: ["time-up-\(app)"]) }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification) async -> UNNotificationPresentationOptions { [.banner] }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse) async {
        guard let app = response.notification.request.content.userInfo[Self.appKey] as? String else { return }
        await MainActor.run { Engine.shared.timeUp(app) }
    }
}
