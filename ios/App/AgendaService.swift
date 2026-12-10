import EventKit
import UIKit

/// What's next in Calendar and Reminders, for the watch.
@MainActor
final class AgendaService: ObservableObject {
    @Published private(set) var isOn = UserDefaults.standard.bool(forKey: "agendaOn")
    @Published private(set) var isDenied = false
    private(set) var message: Data?
    var onUpdate: ((Data) -> Void)?

    private let store = EKEventStore()
    private var changes: NSObjectProtocol?
    private static let days = 3, mostEvents = 12, mostReminders = 12

    init() {
        changes = NotificationCenter.default.addObserver(
            forName: .EKEventStoreChanged, object: nil, queue: .main
        ) { [weak self] _ in
            Task { @MainActor in await self?.refresh() }
        }
    }

    func set(on: Bool) async {
        isOn = on
        UserDefaults.standard.set(on, forKey: "agendaOn")
        isDenied = false
        message = nil
        guard on else { return }
        let events = (try? await store.requestFullAccessToEvents()) ?? false
        let reminders = (try? await store.requestFullAccessToReminders()) ?? false
        isDenied = !events && !reminders
        await refresh()
    }

    /// Tells the watch only when something is different.
    func refresh() async {
        guard isOn else { return }
        let events = events(), reminders = await reminders()
        let new = Message.agenda(events, reminders)
        guard new != message else { return }
        message = new
        onUpdate?(new)
    }

    func complete(_ id: String) {
        guard let reminder = store.calendarItem(withIdentifier: id) as? EKReminder else { return }
        reminder.isCompleted = true
        try? store.save(reminder, commit: true)
    }

    private func events() -> [Message.Event] {
        guard EKEventStore.authorizationStatus(for: .event) == .fullAccess else { return [] }
        let end = Calendar.current.date(byAdding: .day, value: Self.days, to: .now)!
        return store.events(matching: store.predicateForEvents(withStart: .now, end: end, calendars: nil))
            .filter { event in
                // What was declined isn't coming up
                event.status != .canceled
                    && event.attendees?.contains { $0.isCurrentUser && $0.participantStatus == .declined } != true
            }
            .sorted { ($0.startDate, $0.isAllDay ? 0 : 1) < ($1.startDate, $1.isAllDay ? 0 : 1) }
            .prefix(Self.mostEvents)
            .map {
                Message.Event(
                    title: Self.short($0.title), place: Self.short($0.location),
                    start: Int($0.startDate.timeIntervalSince1970), end: Int($0.endDate.timeIntervalSince1970),
                    isAllDay: $0.isAllDay, color: Self.rgb($0.calendar?.cgColor)
                )
            }
    }

    private func reminders() async -> [Message.Reminder] {
        guard EKEventStore.authorizationStatus(for: .reminder) == .fullAccess else { return [] }
        // Until the end of tomorrow, and everything late
        let end = Calendar.current.date(byAdding: .day, value: 2, to: Calendar.current.startOfDay(for: .now))!
        let predicate = store.predicateForIncompleteReminders(withDueDateStarting: nil, ending: end, calendars: nil)
        return await withCheckedContinuation { continuation in
            store.fetchReminders(matching: predicate) { found in
                let rows = (found ?? []).map { reminder -> Message.Reminder in
                    let due = reminder.dueDateComponents.flatMap { Calendar.current.date(from: $0) }
                    return Message.Reminder(
                        id: reminder.calendarItemIdentifier, title: Self.short(reminder.title),
                        due: due.map { Int($0.timeIntervalSince1970) }, color: Self.rgb(reminder.calendar?.cgColor)
                    )
                }
                let sorted = rows.sorted { ($0.due ?? .max, $0.title) < ($1.due ?? .max, $1.title) }
                continuation.resume(returning: Array(sorted.prefix(Self.mostReminders)))
            }
        }
    }

    nonisolated private static func short(_ text: String?) -> String {
        let line = (text ?? "").split(whereSeparator: \.isNewline).first.map(String.init) ?? ""
        return line.count > 60 ? line.prefix(59) + "…" : line
    }

    nonisolated private static func rgb(_ color: CGColor?) -> Int {
        var (red, green, blue, alpha) = (CGFloat(0), CGFloat(0), CGFloat(0), CGFloat(0))
        guard let color, UIColor(cgColor: color).getRed(&red, green: &green, blue: &blue, alpha: &alpha) else { return 0x8E8E93 }
        func byte(_ value: CGFloat) -> Int { Int((min(max(value, 0), 1) * 255).rounded()) }
        return byte(red) << 16 | byte(green) << 8 | byte(blue)
    }
}
