import SwiftUI

struct RootView: View {
    @EnvironmentObject private var companion: Companion

    var body: some View {
        TabView {
            HomeView()
                .tabItem { Label("Summary", systemImage: "heart.text.square.fill") }
            WorkoutsView()
                .tabItem { Label("Workouts", systemImage: "figure.run") }
            ControlsView()
                .tabItem { Label("Watch", systemImage: "applewatch") }
        }
        .fullScreenCover(isPresented: $companion.showsCamera) {
            RemoteCameraView(camera: companion.camera) { companion.showsCamera = false }
        }
        .overlay(alignment: .top) { FindingBanner(finder: companion.finder) }
    }
}

/// On top of everything while the iPhone rings for the watch.
private struct FindingBanner: View {
    @ObservedObject var finder: PhoneFinder

    var body: some View {
        if finder.isRinging {
            HStack(spacing: 12) {
                Image(systemName: "iphone.radiowaves.left.and.right").font(.title2)
                Text("Found Your iPhone?").font(.headline)
                Spacer()
                Button("Stop") { finder.stop() }.buttonStyle(.borderedProminent).buttonBorderShape(.capsule)
            }
            .padding(14)
            .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 22, style: .continuous))
            .padding(.horizontal)
            .shadow(color: .black.opacity(0.15), radius: 12, y: 4)
        }
    }
}

/// What the iPhone does for the watch, and the other way round.
struct ControlsView: View {
    @EnvironmentObject private var companion: Companion
    @EnvironmentObject private var link: WatchLink
    @State private var alertsAllowed = true

    var body: some View {
        NavigationStack {
            List {
                Section {
                    Button {
                        companion.findWatch(!companion.isWatchRinging)
                    } label: {
                        IconLabel(
                            companion.isWatchRinging ? "Stop Sound" : "Find My Watch",
                            symbol: "applewatch.radiowaves.left.and.right", color: .green
                        )
                    }
                    Toggle(isOn: doNotDisturb) {
                        IconLabel("Do Not Disturb on Watch", symbol: "moon.fill", color: .indigo)
                    }
                    .disabled(!companion.canSetDoNotDisturb)
                    Button { companion.showsCamera = true } label: {
                        IconLabel("Camera for Watch", symbol: "camera.fill", color: .gray)
                    }
                } footer: { Text(controlsNote) }
                .disabled(!link.canTalk)

                Section {
                    WeatherRow(weather: companion.weather)
                    AgendaRow(agenda: companion.agenda)
                } header: {
                    Text("Show on Watch")
                } footer: {
                    Text("Weather sends your approximate location to Open-Meteo.com. Calendar and Reminders only go to your watch.")
                }

                Section {
                    Stepper(value: $companion.stepGoal, in: 1000...50_000, step: 500) {
                        LabeledContent("Daily Steps", value: companion.stepGoal.formatted())
                    }
                } header: {
                    Text("Goal")
                }

                Section {
                    Toggle(isOn: $companion.batteryAlerts) {
                        IconLabel("Watch Battery", symbol: "battery.25percent", color: .green)
                    }
                    Toggle(isOn: $companion.goalAlerts) {
                        IconLabel("Step Goal", symbol: "figure.walk", color: .pink)
                    }
                    if !alertsAllowed {
                        Button("Allow Notifications") {
                            Task {
                                if await !Alerts.ask(), let url = URL(string: UIApplication.openNotificationSettingsURLString) {
                                    await UIApplication.shared.open(url)
                                }
                                alertsAllowed = await Alerts.areAllowed()
                            }
                        }
                    }
                } header: {
                    Text("Alerts")
                } footer: {
                    Text(alertsAllowed
                        ? "When the watch's battery is low or full, and when you reach your goal."
                        : "Notifications are off for Galaxios. Find iPhone and the camera need them too.")
                }

                Section {
                    Stepper(value: $companion.maxHeartRate, in: 140...220) {
                        LabeledContent("Maximum Heart Rate", value: "\(companion.maxHeartRate) BPM")
                    }
                } header: {
                    Text("Heart Rate Zones")
                } footer: {
                    Text("A common estimate is 220 minus your age.")
                }

                Section {
                    NavigationLink { WatchDetailsView() } label: {
                        IconLabel("About \(link.watch?.name ?? "Your Watch")", symbol: "info", color: .blue)
                    }
                    ExportRow()
                } footer: {
                    Text("Workouts as GPX files, and the last 30 days of health data as a table.")
                }
            }
            .navigationTitle("Watch")
            .task { alertsAllowed = await Alerts.areAllowed() }
        }
    }

    private var doNotDisturb: Binding<Bool> {
        Binding(get: { companion.watchDoNotDisturb ?? false }, set: { companion.setDoNotDisturb($0) })
    }

    private var controlsNote: String {
        if link.link != .connected { return "Your watch isn't connected right now." }
        if !link.canTalk { return "Update Galaxios on your watch to use these." }
        if !companion.canSetDoNotDisturb {
            return "For Do Not Disturb, run install-watch.ps1 again, or allow Galaxios under Do Not Disturb access on the watch."
        }
        return "To silence the watch with your iPhone, add the Galaxy Watch filter to a Focus in Settings."
    }
}

/// A row with a symbol on a colored square, as in Settings.
struct IconLabel: View {
    let title: String, symbol: String, color: Color

    init(_ title: String, symbol: String, color: Color) {
        (self.title, self.symbol, self.color) = (title, symbol, color)
    }

    var body: some View {
        Label {
            Text(title).foregroundStyle(Color.primary)
        } icon: {
            Image(systemName: symbol)
                .font(.system(size: 14, weight: .semibold))
                .foregroundStyle(.white)
                .frame(width: 29, height: 29)
                .background(color.gradient, in: RoundedRectangle(cornerRadius: 7, style: .continuous))
        }
    }
}

private struct WeatherRow: View {
    @EnvironmentObject private var companion: Companion
    @ObservedObject var weather: WeatherService

    var body: some View {
        Toggle(isOn: Binding(get: { weather.isOn }, set: { companion.setWeather($0) })) {
            IconLabel("Weather", symbol: "cloud.sun.fill", color: .blue)
            if let note { Text(note).font(.footnote).foregroundStyle(.secondary) }
        }
    }

    private var note: String? {
        switch weather.problem {
        case .notAllowed: "Allow location for Galaxios in Settings."
        case .noLocation: "Your location isn't known yet."
        case .noConnection: "The forecast couldn't be loaded."
        case nil: nil
        }
    }
}

private struct AgendaRow: View {
    @EnvironmentObject private var companion: Companion
    @ObservedObject var agenda: AgendaService

    var body: some View {
        Toggle(isOn: Binding(get: { agenda.isOn }, set: { on in Task { await companion.setAgenda(on) } })) {
            IconLabel("Calendar and Reminders", symbol: "calendar", color: .red)
            if agenda.isDenied {
                Text("Allow calendars for Galaxios in Settings.").font(.footnote).foregroundStyle(.secondary)
            }
        }
    }
}
