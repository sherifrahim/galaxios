import Foundation

/// The last 30 days from the watch, kept in the app: its screens work without Apple Health, and
/// nothing is lost if Health is only turned on later. One small file, always written whole.
struct HealthArchive {
    static let retention: TimeInterval = 30 * 86_400

    /// Identifies the watch's database; ids start over when the watch app is reinstalled.
    private(set) var storeId: UInt64 = 0
    /// Everything up to this id has been received.
    private(set) var lastId: UInt32 = 0
    private(set) var records: [HealthRecord] = []

    private let file: URL?

    /// Nil keeps it in memory only.
    init(file: URL?) {
        self.file = file
        guard let file, let data = try? Data(contentsOf: file), data.count >= 12 else { return }
        var reader = SyncProtocol.Reader(data)
        storeId = reader.next(UInt64.self)
        lastId = reader.next(UInt32.self)
        records = SyncProtocol.parseRecords(data.dropFirst(12))
    }

    static var defaultFile: URL { .applicationSupportDirectory.appending(path: "health.bin") }

    /// A different database on the watch: its ids have nothing to do with the old ones.
    mutating func use(storeId: UInt64) {
        guard storeId != self.storeId else { return }
        self.storeId = storeId
        lastId = 0
        records = []
    }

    /// False if it couldn't be saved; the watch then keeps the records and sends them again.
    mutating func add(_ new: [HealthRecord], upTo id: UInt32, now: Date = .now) -> Bool {
        let before = self
        let oldest = now.addingTimeInterval(-Self.retention)
        records = (records + new.filter { $0.id > lastId }).filter { $0.endDate > oldest }
        lastId = max(lastId, id)
        guard save() else {
            self = before
            return false
        }
        return true
    }

    private func save() -> Bool {
        guard let file else { return true }
        var data = Data()
        data.append(little: storeId)
        data.append(little: lastId)
        data.append(SyncProtocol.encode(records))
        do {
            try FileManager.default.createDirectory(
                at: file.deletingLastPathComponent(), withIntermediateDirectories: true
            )
            // Also writable while the phone is locked, when most syncs happen
            try data.write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            return true
        } catch {
            return false
        }
    }
}
