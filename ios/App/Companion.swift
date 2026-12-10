import Combine
import SwiftUI

/// Everything the two apps do together beyond health records: answers the watch's messages and
/// keeps it supplied. See PhoneLink.kt for the other side.
@MainActor
final class Companion: ObservableObject {
    static let shared = Companion()

    let link = WatchLink.shared
    let library: WorkoutLibrary
    let weather = WeatherService()
    let agenda = AgendaService()
    let finder = PhoneFinder()
    let camera = RemoteCamera()

    @Published private(set) var isWatchRinging = false
    /// Nil until the watch has said so.
    @Published private(set) var watchDoNotDisturb: Bool?
    @Published private(set) var canSetDoNotDisturb = false
    @Published var showsCamera = false
    @Published var maxHeartRate = UserDefaults.standard.object(forKey: "maxHeartRate") as? Int ?? 190 {
        didSet {
            UserDefaults.standard.set(maxHeartRate, forKey: "maxHeartRate")
            if maxHeartRate != oldValue { hello() }
        }
    }

    /// Asked for while the watch was away: told to it when it's back.
    private var waitingDoNotDisturb: Bool?
    private var wantsCamera = false
    private var watchRinging: Task<Void, Never>?
    private var wokenAt = Date.distantPast
    private var subscriptions: Set<AnyCancellable> = []

    private init() {
        #if DEBUG
        if Demo.isOn {
            library = WorkoutLibrary(folder: nil, workouts: Demo.workouts)
            watchDoNotDisturb = false
            canSetDoNotDisturb = true
            return
        }
        #endif
        library = WorkoutLibrary(folder: WorkoutLibrary.defaultFolder)
        link.onReady = { [weak self] in self?.hello(); self?.supply() }
        link.onMessage = { [weak self] in self?.receive($0) }
        link.onStatus = { [weak self] in self?.wakeUp() }
        weather.onUpdate = { [weak self] in self?.link.send($0) }
        agenda.onUpdate = { [weak self] in self?.link.send($0) }
        finder.onChange = { [weak self] on in self?.link.send(Message.json("ringing", ["on": on])) }
        camera.canSendPreview = { [weak self] in self?.link.isIdle == true }
        camera.onPreview = { [weak self] in self?.link.send(Message.preview(jpeg: $0), fast: true) }
        camera.$state.removeDuplicates().sink { [weak self] in self?.tellCamera($0) }.store(in: &subscriptions)
        WatchActions.findWatch = { [weak self] on in await self?.findWatchWhenNear(on) ?? false }
        WatchActions.setDoNotDisturb = { [weak self] on in self?.setDoNotDisturb(on) }
    }

    // MARK: Talking to the watch

    private func hello() {
        link.send(Message.json("hello", ["maxHR": maxHeartRate, "fresh": library.isNew]))
    }

    private func supply() {
        if let message = weather.message { link.send(message) }
        if let message = agenda.message { link.send(message) }
        if let on = waitingDoNotDisturb { setDoNotDisturb(on) }
        Task {
            await agenda.refresh()
            weather.refresh(olderThan: 1800)
            await sendMaps()
        }
    }

    /// The app came to the front.
    func becameActive() {
        link.refresh()
        weather.refresh(olderThan: 1800)
        if wantsCamera {
            wantsCamera = false
            Alerts.remove(Alerts.camera)
            showsCamera = true
        }
        Task {
            if link.health.shouldAskAgain { await link.turnOnHealth() }
            await agenda.refresh()
            await saveToHealth()
            await sendMaps()
        }
    }

    /// The watch woke the app: a chance to bring the weather and calendar up to date.
    /// The watch reports every few minutes; not each of those is worth the iPhone's battery.
    private func wakeUp() {
        guard -wokenAt.timeIntervalSinceNow > 15 * 60 else { return }
        wokenAt = .now
        let background = UIApplication.shared.beginBackgroundTask()
        weather.refresh(olderThan: 3600)
        Task {
            await agenda.refresh()
            // Enough for the forecast to arrive
            try? await Task.sleep(for: .seconds(5))
            UIApplication.shared.endBackgroundTask(background)
        }
    }

    private func receive(_ message: Data) {
        if message.first == UInt8(ascii: "W") {
            receiveWorkout(message)
            return
        }
        guard let json = try? JSONSerialization.jsonObject(with: message) as? [String: Any] else { return }
        switch json["t"] as? String {
        case "find":
            if json["on"] as? Bool == true { finder.start() } else { finder.stop() }
        case "weather":
            weather.refresh(olderThan: 600)
        case "done":
            if let id = json["id"] as? String { agenda.complete(id) }
        case "state":
            watchDoNotDisturb = json["dnd"] as? Bool
            canSetDoNotDisturb = json["dndAllowed"] as? Bool ?? false
        case "cam":
            handleCamera(json["do"] as? String)
        default:
            break
        }
    }

    // MARK: Workouts

    private func receiveWorkout(_ data: Data) {
        let background = UIApplication.shared.beginBackgroundTask()
        guard let workout = library.add(data) else {
            UIApplication.shared.endBackgroundTask(background)
            return
        }
        link.send(Message.json("ack", ["id": Int(workout.id)]))
        Task {
            await saveToHealth()
            await sendMaps()
            UIApplication.shared.endBackgroundTask(background)
        }
    }

    func saveToHealth() async {
        for workout in library.workouts where library.notes[workout.id]?.isSavedToHealth != true {
            guard await link.health.save(workout, name: library.name(of: workout), watch: link.details?.model)
            else { return }
            library.update(workout.id) { $0.isSavedToHealth = true }
        }
    }

    /// The watch can't draw a map itself; it gets a picture of each recent route.
    private func sendMaps() async {
        for workout in library.workouts.prefix(10) where workout.hasRoute && library.notes[workout.id]?.isMapSent != true {
            guard link.canTalk,
                  let image = await RouteMap.picture(
                      of: workout, size: CGSize(width: 400, height: 308), scale: 1, dark: true
                  ), let jpeg = image.jpegData(compressionQuality: 0.6) else { return }
            if link.send(Message.map(workout: workout.id, jpeg: jpeg)) {
                library.update(workout.id) { $0.isMapSent = true }
            }
        }
    }

    // MARK: Watch controls

    func findWatch(_ on: Bool) {
        guard link.send(Message.json("find", ["on": on])) else { return }
        isWatchRinging = on
        watchRinging?.cancel()
        guard on else { return }
        // The watch stops by itself after a minute
        watchRinging = Task { [weak self] in
            try? await Task.sleep(for: .seconds(60))
            guard !Task.isCancelled else { return }
            self?.isWatchRinging = false
        }
    }

    /// For Siri and Control Centre, which may have started the app just now.
    private func findWatchWhenNear(_ on: Bool) async -> Bool {
        for _ in 0..<20 where !link.canTalk { try? await Task.sleep(for: .milliseconds(400)) }
        guard link.canTalk else { return false }
        findWatch(on)
        return true
    }

    func setDoNotDisturb(_ on: Bool) {
        if link.send(Message.json("dnd", ["on": on])) {
            waitingDoNotDisturb = nil
            watchDoNotDisturb = on
        } else {
            waitingDoNotDisturb = on
        }
    }

    func setWeather(_ on: Bool) {
        weather.set(on: on)
        if !on { link.send(Message.json("forget", ["what": "weather"])) }
    }

    func setAgenda(_ on: Bool) async {
        await agenda.set(on: on)
        if !on { link.send(Message.json("forget", ["what": "agenda"])) }
    }

    // MARK: Camera

    private func handleCamera(_ action: String?) {
        switch action {
        case "open":
            if UIApplication.shared.applicationState == .active {
                if showsCamera { tellCamera(camera.state) } else { showsCamera = true }
            } else {
                wantsCamera = true
                Alerts.show(Alerts.camera, title: "Camera", text: "Tap to open the camera for your watch.")
                link.send(Message.json("cam", ["s": "tap"]))
            }
        case "shot": camera.takePhoto()
        case "flip": camera.flip()
        case "close":
            wantsCamera = false
            showsCamera = false
            Alerts.remove(Alerts.camera)
        default: break
        }
    }

    private func tellCamera(_ state: RemoteCamera.State) {
        let word: String? = switch state {
        case .on: "on"
        case .notAllowed, .unavailable: "denied"
        case .off: "off"
        case .starting: nil
        }
        if let word { link.send(Message.json("cam", ["s": word])) }
    }
}
