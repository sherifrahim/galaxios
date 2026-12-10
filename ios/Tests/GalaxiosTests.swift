import HealthKit
import XCTest
@testable import Galaxios

private func bytes(_ hex: String) -> Data {
    var data = Data()
    var rest = Substring(hex)
    while !rest.isEmpty {
        data.append(UInt8(rest.prefix(2), radix: 16)!)
        rest = rest.dropFirst(2)
    }
    return data
}

/// The hex strings are shared with HealthProtocolTest.kt: change them on both sides only.
final class SyncProtocolTests: XCTestCase {
    private let first = "07000000" + "01" + "00b83869" + "2c01" + "0000ce43"
    private let second = "02010000" + "04" + "68b93869" + "0000" + "00008f42"
    private let records = [
        HealthRecord(id: 7, type: .steps, start: 1_765_324_800, duration: 300, value: 412),
        HealthRecord(id: 258, type: .heartRate, start: 1_765_325_160, duration: 0, value: 71.5)
    ]

    func testRecordsFrame() {
        let frame = bytes("0102" + first + second)
        XCTAssertEqual(SyncProtocol.parseFrame(frame), .records(records))
        XCTAssertEqual(SyncProtocol.encode(records), bytes(first + second))
        XCTAssertNil(SyncProtocol.parseFrame(frame.dropLast()))
        XCTAssertNil(SyncProtocol.parseFrame(Data()))
    }

    func testUnknownKindsAreSkipped() {
        let newer = "07000000" + "63" + "00b83869" + "2c01" + "0000ce43"
        XCTAssertEqual(SyncProtocol.parseFrame(bytes("0102" + newer + second)), .records([records[1]]))
    }

    func testStatus() {
        XCTAssertEqual(
            SyncProtocol.parseStatus(bytes("01" + "0807060504030201" + "02010000" + "07000000" + "55" + "17")),
            SyncProtocol.Status(
                storeId: 0x0102030405060708, newestId: 258, ackedId: 7, battery: 85, isCharging: true,
                isOnWrist: true, isBatterySaverOn: false, isRecording: true
            )
        )
        let unknown = SyncProtocol.parseStatus(bytes("01" + "0100000000000000" + "0000000000000000" + "ff00"))
        XCTAssertNotNil(unknown)
        XCTAssertNil(unknown?.battery)
        XCTAssertNil(unknown?.isOnWrist)
        XCTAssertNil(SyncProtocol.parseStatus(bytes("02" + String(repeating: "00", count: 18))))
    }

    func testEndAndCommands() {
        XCTAssertEqual(SyncProtocol.parseFrame(bytes("0202010000")), .end(258))
        XCTAssertEqual(SyncProtocol.readAfter(258), bytes("0102010000"))
        XCTAssertEqual(SyncProtocol.acknowledge(.max), bytes("02ffffffff"))
    }
}

final class HealthArchiveTests: XCTestCase {
    private let now = Date(timeIntervalSince1970: 1_765_330_000)
    private let file = FileManager.default.temporaryDirectory.appending(path: "\(UUID()).bin")

    override func tearDown() { try? FileManager.default.removeItem(at: file) }

    private func record(
        _ id: UInt32, _ type: HealthType = .steps, at offset: Double, duration: UInt16 = 60, value: Float = 10
    ) -> HealthRecord {
        HealthRecord(
            id: id, type: type, start: UInt32(now.timeIntervalSince1970 + offset), duration: duration, value: value
        )
    }

    func testSurvivesARestartWithoutDuplicates() {
        var archive = HealthArchive(file: file)
        archive.use(storeId: .max)
        XCTAssertTrue(archive.add([record(1, at: -600), record(2, at: -300)], upTo: 2, now: now))
        // The acknowledgement got lost: the watch sends the second one again
        XCTAssertTrue(archive.add([record(2, at: -300), record(3, at: -60)], upTo: 3, now: now))
        let restored = HealthArchive(file: file)
        XCTAssertEqual(restored.records.map(\.id), [1, 2, 3])
        XCTAssertEqual(restored.lastId, 3)
        XCTAssertEqual(restored.storeId, .max)
    }

    func testForgetsAfterThirtyDaysAndWithANewDatabase() {
        var archive = HealthArchive(file: nil)
        archive.use(storeId: 1)
        XCTAssertTrue(archive.add([record(1, at: -31 * 86_400), record(2, at: -60)], upTo: 2, now: now))
        XCTAssertEqual(archive.records.map(\.id), [2])
        archive.use(storeId: 2)
        XCTAssertEqual(archive.lastId, 0)
        XCTAssertTrue(archive.records.isEmpty)
    }

    func testDaysAndNights() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        let midnight = calendar.startOfDay(for: now).timeIntervalSince(now)
        var archive = HealthArchive(file: nil)
        let records = [
            record(1, at: midnight - 60, value: 100),
            record(2, at: midnight + 60, value: 5),
            record(3, .sleep, at: midnight - 3600, duration: 7 * 3600, value: 1),
            record(4, .heartRate, at: midnight + 120, value: 60),
            record(5, .heartRate, at: midnight + 240, value: 90)
        ]
        XCTAssertTrue(archive.add(records, upTo: 5, now: now))
        XCTAssertEqual(archive.today(.steps, now: now, calendar: calendar), 5)
        XCTAssertEqual(archive.today(.sleep, now: now, calendar: calendar), 7)
        XCTAssertEqual(archive.today(.heartRate, now: now, calendar: calendar), 90)
        XCTAssertNil(archive.today(.floors, now: now, calendar: calendar))
        XCTAssertEqual(archive.daily(.steps, days: 7, now: now, calendar: calendar).map(\.high), [100, 5])
        let hours = archive.hourly(.heartRate, on: now, calendar: calendar)
        XCTAssertEqual(hours.map(\.low), [60])
        XCTAssertEqual(hours.map(\.high), [90])
    }
}

@MainActor
final class HealthExporterTests: XCTestCase {
    private func sample(_ type: HealthType, _ value: Float) -> HKSample? {
        HealthExporter.sample(
            HealthRecord(id: 9, type: type, start: 1_765_324_800, duration: 300, value: value),
            storeId: 4, device: nil
        )
    }

    func testSamples() throws {
        let steps = try XCTUnwrap(sample(.steps, 412) as? HKQuantitySample)
        XCTAssertEqual(steps.quantity.doubleValue(for: .count()), 412)
        XCTAssertEqual(steps.endDate.timeIntervalSince(steps.startDate), 300)
        XCTAssertEqual(steps.metadata?[HKMetadataKeySyncIdentifier] as? String, "watchbridge-4-9")
        let heart = try XCTUnwrap(sample(.heartRate, 72) as? HKQuantitySample)
        XCTAssertEqual(heart.quantity.doubleValue(for: HKUnit(from: "count/min")), 72)
        XCTAssertTrue(sample(.sleep, 1) is HKCategorySample)
        XCTAssertNil(sample(.calories, 100))
    }
}

final class SigningTests: XCTestCase {
    func testAppAndWidgetPickTheSameGroup() {
        let shared = "group.com.watchbridge.companion.TEAM"
        let app = ["group.com.watchbridge.companion.TEAM.TEAM", shared]
        let widget = ["group.com.watchbridge.companion.TEAM.widget.TEAM", shared]
        XCTAssertEqual(Signing.candidates(app).first, shared)
        XCTAssertEqual(Signing.candidates(widget).first, shared)
        XCTAssertEqual(Signing.candidates([]), [Signing.declaredGroup])
    }

    func testReadsEntitlementsFromAProfile() {
        let plist = """
        <?xml version="1.0" encoding="UTF-8"?><plist version="1.0"><dict><key>Entitlements</key><dict>
        <key>com.apple.security.application-groups</key><array><string>group.x</string></array></dict></dict></plist>
        """
        let profile = bytes("3082ff00") + Data(plist.utf8) + bytes("00ff")
        let entitlements = Signing.entitlements(inProfile: profile)
        XCTAssertEqual(entitlements?["com.apple.security.application-groups"] as? [String], ["group.x"])
        XCTAssertNil(Signing.entitlements(inProfile: bytes("3082ff00")))
    }
}
