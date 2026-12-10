import SwiftUI

/// One kind of health data as the app shows it, named and colored as in Apple Health.
enum Metric: String, CaseIterable, Identifiable {
    case steps, heartRate, distance, sleep, energy, floors

    var id: Self { self }

    var type: HealthType {
        switch self {
        case .steps: .steps
        case .heartRate: .heartRate
        case .distance: .distance
        case .sleep: .sleep
        case .energy: .calories
        case .floors: .floors
        }
    }

    var title: String {
        switch self {
        case .steps: "Steps"
        case .heartRate: "Heart Rate"
        case .distance: "Distance"
        case .sleep: "Sleep"
        case .energy: "Total Energy"
        case .floors: "Flights Climbed"
        }
    }

    var symbol: String {
        switch self {
        case .steps: "figure.walk"
        case .heartRate: "heart.fill"
        case .distance: "point.topleft.down.to.point.bottomright.curvepath"
        case .sleep: "bed.double.fill"
        case .energy: "flame.fill"
        case .floors: "figure.stairs"
        }
    }

    var color: Color {
        switch self {
        case .steps, .energy, .floors, .distance: .orange
        case .heartRate: .pink
        case .sleep: .teal
        }
    }

    /// In the unit shown: hours for sleep, kilometres or miles for distance.
    func converted(_ record: HealthRecord) -> Double {
        switch self {
        case .sleep: Double(record.duration) / 3600
        case .distance:
            Measurement(value: Double(record.value), unit: UnitLength.meters).converted(to: Self.lengthUnit).value
        default: Double(record.value)
        }
    }

    private static var usesMiles: Bool { Locale.current.measurementSystem != .metric }
    private static var lengthUnit: UnitLength { usesMiles ? .miles : .kilometers }

    var unit: String {
        switch self {
        case .steps: "steps"
        case .heartRate: "BPM"
        case .distance: Self.usesMiles ? "mi" : "km"
        case .sleep: "hr"
        case .energy: "kcal"
        case .floors: "floors"
        }
    }

    func text(_ value: Double) -> String {
        switch self {
        case .distance: value.formatted(.number.precision(.fractionLength(2)))
        case .sleep: value.formatted(.number.precision(.fractionLength(1)))
        default: value.formatted(.number.precision(.fractionLength(0)))
        }
    }
}

/// A bar in a chart. Heart rate has a range, the others only a total.
struct ChartValue: Identifiable, Equatable {
    var date: Date
    var low: Double
    var high: Double
    var id: Date { date }
}

extension HealthArchive {
    /// The day a record counts for. A night belongs to the day it ends on, so evenings count ahead.
    private func day(of record: HealthRecord, _ metric: Metric, _ calendar: Calendar) -> Date {
        calendar.startOfDay(for: metric == .sleep ? record.endDate.addingTimeInterval(6 * 3600) : record.startDate)
    }

    private func records(_ metric: Metric, on day: Date, _ calendar: Calendar) -> [HealthRecord] {
        records.filter { $0.type == metric.type && self.day(of: $0, metric, calendar) == day }
    }

    func latest(_ metric: Metric) -> HealthRecord? {
        records.last { $0.type == metric.type }
    }

    /// The number on the card: the latest heart rate, or today's total. Nil without data.
    func today(_ metric: Metric, now: Date = .now, calendar: Calendar = .current) -> Double? {
        if metric == .heartRate { return latest(metric).map(metric.converted) }
        let today = records(metric, on: calendar.startOfDay(for: now), calendar)
        return today.isEmpty ? nil : today.reduce(0) { $0 + metric.converted($1) }
    }

    func hourly(_ metric: Metric, on date: Date, calendar: Calendar = .current) -> [ChartValue] {
        chart(records(metric, on: calendar.startOfDay(for: date), calendar), metric) {
            calendar.dateInterval(of: .hour, for: $0.startDate)!.start
        }
    }

    func daily(_ metric: Metric, days: Int, now: Date = .now, calendar: Calendar = .current) -> [ChartValue] {
        let first = calendar.date(byAdding: .day, value: 1 - days, to: calendar.startOfDay(for: now))!
        let shown = records.filter { $0.type == metric.type && day(of: $0, metric, calendar) >= first }
        return chart(shown, metric) { day(of: $0, metric, calendar) }
    }

    private func chart(
        _ records: [HealthRecord], _ metric: Metric, by key: (HealthRecord) -> Date
    ) -> [ChartValue] {
        Dictionary(grouping: records, by: key).map { date, group in
            let values = group.map(metric.converted)
            return metric == .heartRate
                ? ChartValue(date: date, low: values.min()!, high: values.max()!)
                : ChartValue(date: date, low: 0, high: values.reduce(0, +))
        }
        .sorted { $0.date < $1.date }
    }
}
