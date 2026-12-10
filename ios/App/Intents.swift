import AppIntents

struct SetWatchDoNotDisturbIntent: AppIntent {
    static let title: LocalizedStringResource = "Set Watch Do Not Disturb"
    static let description = IntentDescription("Turns Do Not Disturb on your Galaxy Watch on or off.")
    static var parameterSummary: some ParameterSummary { Summary("Turn Do Not Disturb on the watch \(\.$isOn)") }

    @Parameter(title: "On", default: true) var isOn: Bool

    @MainActor
    func perform() async throws -> some IntentResult {
        WatchActions.setDoNotDisturb?(isOn)
        return .result()
    }
}

/// Settings > Focus > a Focus > Add Filter: the watch goes quiet with the iPhone.
struct WatchFocusFilter: SetFocusFilterIntent {
    static let title: LocalizedStringResource = "Galaxy Watch"
    static let description = IntentDescription("Turns on Do Not Disturb on your watch during this Focus.")

    /// Off by default: iOS runs the filter with the defaults when the Focus ends.
    @Parameter(title: "Do Not Disturb on Watch", default: false) var isQuiet: Bool

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: "Do Not Disturb on Watch", subtitle: isQuiet ? "On" : "Off")
    }

    @MainActor
    func perform() async throws -> some IntentResult {
        WatchActions.setDoNotDisturb?(isQuiet)
        return .result()
    }
}

struct WatchBatteryIntent: AppIntent {
    static let title: LocalizedStringResource = "Get Watch Battery"
    static let description = IntentDescription("How much charge your Galaxy Watch has left, in percent.")

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<Int> & ProvidesDialog {
        guard let battery = WatchLink.shared.watch?.battery else { throw WatchNotNear() }
        return .result(value: battery, dialog: "Your watch has \(battery) percent left.")
    }
}

struct StepsIntent: AppIntent {
    static let title: LocalizedStringResource = "Get Today's Steps"
    static let description = IntentDescription("The steps your Galaxy Watch counted today.")

    @MainActor
    func perform() async throws -> some IntentResult & ReturnsValue<Int> & ProvidesDialog {
        let steps = Int(WatchLink.shared.archive.today(.steps) ?? 0)
        return .result(value: steps, dialog: "You've taken \(steps) steps today.")
    }
}

struct WatchShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: FindWatchIntent(),
            phrases: ["Find my watch with \(.applicationName)", "Ring my watch with \(.applicationName)"],
            shortTitle: "Find My Watch", systemImageName: "applewatch.radiowaves.left.and.right"
        )
        AppShortcut(
            intent: WatchBatteryIntent(),
            phrases: ["Watch battery in \(.applicationName)", "How much battery does my watch have in \(.applicationName)"],
            shortTitle: "Watch Battery", systemImageName: "battery.75percent"
        )
        AppShortcut(
            intent: StepsIntent(),
            phrases: ["My steps in \(.applicationName)", "How many steps today in \(.applicationName)"],
            shortTitle: "Today's Steps", systemImageName: "figure.walk"
        )
    }
}
