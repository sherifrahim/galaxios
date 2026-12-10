import SwiftUI

struct HomeView: View {
    @EnvironmentObject private var link: WatchLink

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    WatchCard()
                    if link.link == .bluetoothOff || link.link == .notAllowed || link.watch == nil {
                        ConnectCard()
                    }
                    Text("Today")
                        .font(.title2.bold())
                        .padding(.top, 8)
                    LazyVGrid(columns: [GridItem(.flexible(), spacing: 12), GridItem(.flexible())], spacing: 12) {
                        ForEach(Metric.allCases) { metric in
                            NavigationLink(value: metric) { MetricCard(metric: metric) }
                                .buttonStyle(.plain)
                        }
                    }
                    HealthCard(health: link.health)
                }
                .padding(.horizontal)
                .padding(.bottom, 24)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Summary")
            .navigationDestination(for: Metric.self) { MetricView(metric: $0) }
            .refreshable { link.refresh() }
        }
    }
}

extension View {
    /// The rounded card used throughout.
    func card() -> some View {
        padding(16)
            .frame(maxWidth: .infinity, alignment: .leading)
            .background(
                Color(.secondarySystemGroupedBackground),
                in: RoundedRectangle(cornerRadius: 20, style: .continuous)
            )
    }
}

/// The watch at a glance: battery ring, name and what it's doing. Opens its details.
private struct WatchCard: View {
    @EnvironmentObject private var link: WatchLink

    var body: some View {
        NavigationLink { WatchDetailsView() } label: {
            HStack(spacing: 18) {
                BatteryRing(battery: link.watch?.battery, isCharging: link.watch?.isCharging ?? false)
                    .frame(width: 84, height: 84)
                VStack(alignment: .leading, spacing: 3) {
                    Text(link.watch?.name ?? "Galaxy Watch")
                        .font(.headline)
                    Text(link.watch?.battery.map { "\($0)%" } ?? "--")
                        .font(.system(.largeTitle, design: .rounded, weight: .semibold))
                        .contentTransition(.numericText())
                    Text(caption)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                }
                Spacer(minLength: 0)
                Image(systemName: "chevron.right")
                    .font(.footnote.weight(.semibold))
                    .foregroundStyle(.tertiary)
            }
            .card()
        }
        .buttonStyle(.plain)
    }

    private var caption: String {
        guard let watch = link.watch else { return link.link.text }
        guard link.link == .connected else {
            return "Last seen \(watch.updatedAt.formatted(.relative(presentation: .named)))"
        }
        if link.isSyncing { return "Updating…" }
        if watch.isCharging { return "Charging" }
        switch watch.isOnWrist {
        case true?: return "On your wrist"
        case false?: return "Not being worn"
        case nil: return "Connected"
        }
    }
}

extension WatchLink.Link {
    var text: String {
        switch self {
        case .bluetoothOff: "Bluetooth is off"
        case .notAllowed: "Bluetooth isn't allowed"
        case .searching: "Looking for your watch…"
        case .connecting: "Connecting…"
        case .connected: "Connected"
        }
    }
}

/// What to do when there's no watch to show.
private struct ConnectCard: View {
    @EnvironmentObject private var link: WatchLink

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(.headline)
            Text(message).font(.subheadline).foregroundStyle(.secondary)
            if link.link == .notAllowed, let settings = URL(string: UIApplication.openSettingsURLString) {
                Link("Open Settings", destination: settings)
                    .font(.headline)
                    .padding(.top, 4)
            }
        }
        .card()
    }

    private var title: String {
        switch link.link {
        case .bluetoothOff: "Turn On Bluetooth"
        case .notAllowed: "Allow Bluetooth"
        default: "Connect Your Watch"
        }
    }

    private var message: String {
        switch link.link {
        case .bluetoothOff: "Galaxios uses Bluetooth to reach your watch."
        case .notAllowed: "Galaxios needs Bluetooth to read your watch's battery and health data."
        default: "Open Galaxios on your watch and pair it with this iPhone. It then shows up here by itself."
        }
    }
}

private struct MetricCard: View {
    @EnvironmentObject private var link: WatchLink
    let metric: Metric

    var body: some View {
        let value = link.archive.today(metric)
        VStack(alignment: .leading, spacing: 6) {
            Label(metric.title, systemImage: metric.symbol)
                .font(.subheadline.weight(.semibold))
                .foregroundStyle(metric.color)
                .lineLimit(1)
                .minimumScaleFactor(0.8)
            Spacer(minLength: 10)
            HStack(alignment: .firstTextBaseline, spacing: 3) {
                Text(value.map(metric.text) ?? "--")
                    .font(.system(.title, design: .rounded, weight: .semibold))
                    .contentTransition(.numericText())
                Text(metric.unit)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(.secondary)
            }
            .lineLimit(1)
            .minimumScaleFactor(0.7)
            Text(caption)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(1)
        }
        .frame(minHeight: 92)
        .card()
        .accessibilityElement(children: .combine)
    }

    private var caption: String {
        guard let latest = link.archive.latest(metric) else { return "No data yet" }
        return switch metric {
        case .heartRate: latest.startDate.formatted(.relative(presentation: .named))
        case .sleep: "Last night"
        default: "Today"
        }
    }
}

/// Turns on saving to Apple Health, or says why it can't.
private struct HealthCard: View {
    @EnvironmentObject private var link: WatchLink
    @ObservedObject var health: HealthExporter

    var body: some View {
        HStack(spacing: 12) {
            Image(systemName: "heart.fill")
                .font(.title3)
                .foregroundStyle(.pink)
                .frame(width: 40, height: 40)
                .background(Color(.tertiarySystemFill), in: RoundedRectangle(cornerRadius: 10, style: .continuous))
            VStack(alignment: .leading, spacing: 2) {
                Text("Apple Health").font(.headline)
                Text(message).font(.subheadline).foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
            if health.state != .unavailable {
                Toggle("Apple Health", isOn: isOn).labelsHidden()
            }
        }
        .card()
        .padding(.top, 8)
    }

    private var isOn: Binding<Bool> {
        Binding(
            get: { health.state != .off },
            set: { on in
                if on {
                    Task { await link.turnOnHealth() }
                } else {
                    health.turnOff()
                }
            }
        )
    }

    private var message: String {
        switch health.state {
        case .off: "Save your watch's data to Health"
        case .on: "Saving steps, heart rate and sleep"
        case .unavailable: "This install of Galaxios can't use Health. Your data stays in this app."
        case .failed(let reason): reason
        }
    }
}
