import HealthKit
import XCTest
@testable import Galaxios

/// The JSON follows the Google Health API v4 discovery document.
final class GoogleHealthTests: XCTestCase {
    private var utc: Calendar {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "UTC")!
        return calendar
    }

    private func json(_ text: String) -> [String: Any] {
        try! JSONSerialization.jsonObject(with: Data(text.utf8)) as! [String: Any]
    }

    func testSleepStages() {
        let point = json("""
        {"name": "users/me/dataTypes/sleep/dataPoints/42",
         "sleep": {"interval": {"startTime": "2026-12-18T23:00:00Z", "endTime": "2026-12-19T07:00:00.500Z"},
                   "metadata": {"processed": true}, "updateTime": "2026-12-19T07:10:00Z", "type": "STAGES",
                   "stages": [{"type": "LIGHT", "startTime": "2026-12-18T23:00:00Z", "endTime": "2026-12-19T01:00:00Z"},
                              {"type": "DEEP", "startTime": "2026-12-19T01:00:00Z", "endTime": "2026-12-19T02:00:00Z"},
                              {"type": "REM", "startTime": "2026-12-19T02:00:00Z", "endTime": "2026-12-19T03:00:00Z"},
                              {"type": "RESTLESS", "startTime": "2026-12-19T03:00:00Z", "endTime": "2026-12-19T03:05:00Z"},
                              {"type": "NEW_KIND", "startTime": "2026-12-19T03:05:00Z", "endTime": "2026-12-19T04:00:00Z"}]}}
        """)
        let samples = GoogleHealthMapper.samples(point)
        XCTAssertEqual(samples.map(\.kind), [.sleep(.inBed), .sleep(.asleepCore), .sleep(.asleepDeep), .sleep(.asleepREM), .sleep(.awake)])
        XCTAssertEqual(samples[0].syncId, "google-health-users/me/dataTypes/sleep/dataPoints/42-inbed")
        XCTAssertEqual(samples[1].syncId, "google-health-users/me/dataTypes/sleep/dataPoints/42-0")
        XCTAssertEqual(samples[0].end.timeIntervalSince(samples[0].start), 8 * 3600 + 0.5, accuracy: 0.001)
        XCTAssertEqual(samples[0].version, Int(GoogleTime.parse("2026-12-19T07:10:00Z")!.timeIntervalSince1970))
    }

    func testUnprocessedSleepWaits() {
        let point = json("""
        {"name": "n", "sleep": {"metadata": {"processed": false},
         "interval": {"startTime": "2026-12-18T23:00:00Z", "endTime": "2026-12-19T07:00:00Z"}}}
        """)
        XCTAssertEqual(GoogleHealthMapper.samples(point), [])
    }

    func testSamples() {
        let oxygen = GoogleHealthMapper.samples(json("""
        {"name": "o", "oxygenSaturation": {"percentage": 96.5, "sampleTime": {"physicalTime": "2026-12-19T03:00:00Z"}}}
        """))
        XCTAssertEqual(oxygen.first?.kind, .oxygen)
        XCTAssertEqual(oxygen.first?.value ?? 0, 0.965, accuracy: 0.0001)

        let hrv = GoogleHealthMapper.samples(json("""
        {"name": "h", "heartRateVariability": {"rootMeanSquareOfSuccessiveDifferencesMilliseconds": 41.2,
         "sampleTime": {"physicalTime": "2026-12-19T03:00:00Z"}}}
        """))
        XCTAssertEqual(hrv.first?.value, 41.2)

        // int64 comes as a string
        let resting = GoogleHealthMapper.samples(json("""
        {"name": "r", "dailyRestingHeartRate": {"beatsPerMinute": "58", "date": {"year": 2026, "month": 12, "day": 19}}}
        """), calendar: utc)
        XCTAssertEqual(resting.first?.value, 58)
        XCTAssertEqual(resting.first?.start, GoogleTime.parse("2026-12-19T00:00:00Z"))
        XCTAssertEqual(resting.first?.end, GoogleTime.parse("2026-12-20T00:00:00Z"))

        XCTAssertEqual(GoogleHealthMapper.samples(json(#"{"name": "s", "steps": {"count": "10"}}"#)), [])
    }

    func testFilters() {
        let since = GoogleTime.parse("2026-12-01T05:06:07Z")!
        XCTAssertEqual(GoogleDataType.sleep.filter(since: since), #"sleep.interval.end_time >= "2026-12-01T05:06:07Z""#)
        XCTAssertEqual(GoogleDataType.oxygenSaturation.filter(since: since),
                       #"oxygen_saturation.sample_time.physical_time >= "2026-12-01T05:06:07Z""#)
        XCTAssertEqual(GoogleDataType.dailyRestingHeartRate.filter(since: since, calendar: utc),
                       #"daily_resting_heart_rate.date >= "2026-12-01""#)
    }

    func testAuth() {
        XCTAssertEqual(GoogleAuth.redirectScheme(clientId: "123-abc.apps.googleusercontent.com"),
                       "com.googleusercontent.apps.123-abc")
        XCTAssertNil(GoogleAuth.redirectScheme(clientId: "123-abc"))
        // RFC 7636 appendix B
        XCTAssertEqual(GoogleAuth.challenge(for: "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
                       "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM")
    }

    func testHealthSample() {
        let sample = GoogleSample(kind: .restingHeartRate, start: Date(timeIntervalSince1970: 0),
                                  end: Date(timeIntervalSince1970: 86_400), value: 58, syncId: "x", version: 1)
        let health = GoogleHealthMapper.healthSample(sample, device: nil) as! HKQuantitySample
        XCTAssertEqual(health.quantity.doubleValue(for: HKUnit.count().unitDivided(by: .minute())), 58)
        XCTAssertEqual(health.metadata?[HKMetadataKeySyncIdentifier] as? String, "x")
    }
}
