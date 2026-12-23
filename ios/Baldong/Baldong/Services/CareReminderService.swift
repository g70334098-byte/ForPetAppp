import Foundation
import UserNotifications

/// ⏰ 투약·예방접종 실제 iPhone 로컬 푸시 알림 스케줄러 (Android CareReminderScheduler.kt 1:1)
enum CareReminderService {
    private static let medPrefix = "baldong_med_"
    private static let vacPrefix = "baldong_vac_"

    /// 한국어 시간 표기("오전 08:30", "오후 7시", "저녁 20:00", "09:15" 등)를 24시간 (시, 분)으로 파싱
    static func parseKoreanTime(_ timeText: String) -> (hour: Int, minute: Int) {
        let raw = timeText.trimmingCharacters(in: .whitespacesAndNewlines)
        let isPmHint = raw.contains("오후") || raw.contains("저녁") || raw.contains("밤")
        let isAmHint = raw.contains("오전") || raw.contains("아침") || raw.contains("새벽")

        if let regex = try? NSRegularExpression(pattern: #"(\d{1,2})\s*:\s*(\d{1,2})"#),
           let match = regex.firstMatch(in: raw, range: NSRange(raw.startIndex..., in: raw)),
           let r1 = Range(match.range(at: 1), in: raw),
           let r2 = Range(match.range(at: 2), in: raw) {
            var hour = Int(raw[r1]) ?? 9
            let minute = min(max(Int(raw[r2]) ?? 0, 0), 59)
            if isPmHint && (1...11).contains(hour) { hour += 12 }
            if isAmHint && hour == 12 { hour = 0 }
            return (min(max(hour, 0), 23), minute)
        }

        if let regex = try? NSRegularExpression(pattern: #"(\d{1,2})\s*시"#),
           let match = regex.firstMatch(in: raw, range: NSRange(raw.startIndex..., in: raw)),
           let r1 = Range(match.range(at: 1), in: raw) {
            var hour = Int(raw[r1]) ?? 9
            if isPmHint && (1...11).contains(hour) { hour += 12 }
            if isAmHint && hour == 12 { hour = 0 }
            return (min(max(hour, 0), 23), 0)
        }

        if raw.contains("아침") { return (8, 30) }
        if raw.contains("점심") { return (12, 30) }
        if raw.contains("저녁") { return (19, 30) }
        if raw.contains("취침") || raw.contains("밤") { return (21, 30) }
        return (9, 0)
    }

    static func requestAuthorization(completion: @escaping (Bool) -> Void = { _ in }) {
        let center = UNUserNotificationCenter.current()
        center.requestAuthorization(options: [.alert, .sound, .badge]) { granted, _ in
            DispatchQueue.main.async {
                completion(granted)
            }
        }
    }

    static func checkAuthorizationStatus(completion: @escaping (UNAuthorizationStatus) -> Void) {
        UNUserNotificationCenter.current().getNotificationSettings { settings in
            DispatchQueue.main.async {
                completion(settings.authorizationStatus)
            }
        }
    }

    /// 전체 투약·예방접종 일정을 iOS 로컬 알림으로 일괄 동기화
    static func syncAllReminders(
        petName: String,
        medications: [MedicationItem],
        vaccines: [VaccineScheduleItem]
    ) {
        let center = UNUserNotificationCenter.current()
        center.getNotificationSettings { settings in
            guard settings.authorizationStatus == .authorized || settings.authorizationStatus == .provisional else {
                return
            }

            center.getPendingNotificationRequests { requests in
                let oldIds = requests
                    .map(\.identifier)
                    .filter { $0.hasPrefix(medPrefix) || $0.hasPrefix(vacPrefix) }
                if !oldIds.isEmpty {
                    center.removePendingNotificationRequests(withIdentifiers: oldIds)
                }

                let safePet = petName.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty ? "우리 아이" : petName

                // 1. 매일 반복 투약 알림
                for med in medications {
                    let parsed = parseKoreanTime(med.time)
                    var dateComponents = DateComponents()
                    dateComponents.hour = parsed.hour
                    dateComponents.minute = parsed.minute

                    let content = UNMutableNotificationContent()
                    content.title = "💊 [\(safePet)] 투약 알림"
                    content.body = "\(med.name) 복용 시간입니다. (\(med.time))"
                    content.sound = .default

                    let trigger = UNCalendarNotificationTrigger(dateMatching: dateComponents, repeats: true)
                    let req = UNNotificationRequest(
                        identifier: "\(medPrefix)\(med.id)",
                        content: content,
                        trigger: trigger
                    )
                    center.add(req, withCompletionHandler: nil)
                }

                // 2. 예방접종 D-1 및 D-Day 오전 09:00 알림
                let df = DateFormatter()
                df.locale = Locale(identifier: "ko_KR")
                let formats = ["yyyy-MM-dd", "yyyy.MM.dd", "yyyy/MM/dd"]
                let calendar = Calendar.current
                let now = Date()

                for vac in vaccines where !vac.isCompleted {
                    let trimmedDate = vac.targetDate.trimmingCharacters(in: .whitespacesAndNewlines)
                    var parsedTarget: Date? = nil
                    for fmt in formats {
                        df.dateFormat = fmt
                        if let d = df.date(from: trimmedDate) {
                            parsedTarget = d
                            break
                        }
                    }
                    guard let targetDate = parsedTarget else {
                        continue
                    }

                    let offsets: [(days: Int, label: String)] = [(-1, "내일 예정"), (0, "오늘 예정")]
                    for item in offsets {
                        guard let fireDay = calendar.date(byAdding: .day, value: item.days, to: targetDate) else { continue }
                        var comps = calendar.dateComponents([.year, .month, .day], from: fireDay)
                        comps.hour = 9
                        comps.minute = 0
                        guard let fireDate = calendar.date(from: comps), fireDate > now else { continue }

                        let content = UNMutableNotificationContent()
                        content.title = "💉 [\(safePet)] 예방접종 \(item.label)"
                        content.body = "\(vac.vaccineName) 접종일(\(vac.targetDate))입니다. 병원 동행이 필요하면 발자국동행으로 예약해 주세요."
                        content.sound = .default

                        let trigger = UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
                        let req = UNNotificationRequest(
                            identifier: "\(vacPrefix)\(vac.id)_\(item.days)",
                            content: content,
                            trigger: trigger
                        )
                        center.add(req, withCompletionHandler: nil)
                    }
                }
            }
        }
    }

    /// 3초 뒤 즉시 테스트 알림 발송
    static func scheduleTestNotification(petName: String, completion: @escaping (Bool) -> Void) {
        requestAuthorization { granted in
            guard granted else {
                completion(false)
                return
            }
            let content = UNMutableNotificationContent()
            content.title = "🐾 발자국동행 케어 알림 테스트"
            content.body = "\(petName.isEmpty ? "우리 아이" : petName) 투약·예방접종 알림이 아이폰에 정상 연동되었습니다!"
            content.sound = .default
            let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 3, repeats: false)
            let req = UNNotificationRequest(identifier: "baldong_test_\(UUID().uuidString)", content: content, trigger: trigger)
            UNUserNotificationCenter.current().add(req) { err in
                DispatchQueue.main.async {
                    completion(err == nil)
                }
            }
        }
    }
}
