import XCTest

@testable import WellbeingCore

/// Runs the same cases as the Kotlin engine; see shared/sleep-fixtures.
final class SleepFixturesTests: XCTestCase {
    private struct Case: Decodable {
        struct Expectation: Decodable {
            let status: String
            let reason: String?
            let bedtime: String?
            let wake: String?
            let confidence: String?
            let sleepMinutes: Millis?
            let interruptions: Int?
            let score: Int?
            let has: [String]?
        }
        let name, zone, night, now, source: String
        let screenEvents: Bool
        let coverage: [[String?]]
        let usage, history, deviceOff: [[String]]
        let clockChanges, charging: [String]
        let expect: Expectation
    }

    func testEveryFixture() throws {
        let url = URL(fileURLWithPath: #filePath).appendingPathComponent("../../../../../shared/sleep-fixtures/nights.json")
        let cases = try JSONDecoder().decode([Case].self, from: Data(contentsOf: url.standardizedFileURL))
        XCTAssertGreaterThan(cases.count, 20)
        for c in cases { check(c) }
    }

    private func check(_ c: Case) {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: c.zone)!
        func millis(_ text: String) -> Millis {
            let parts = text.split(separator: "T")
            let clock = parts[1].split(separator: ":").map { Int($0)! }
            let base = Day(String(parts[0]))!.at(hour: clock[0], minute: clock[1], calendar: calendar).millis
            return base + (clock.count > 2 ? Millis(clock[2]) * 1000 : 0)
        }
        func minute(_ text: String) -> Int {
            let p = text.split(separator: ":").map { Int($0)! }
            return p[0] * 60 + p[1]
        }
        let now = millis(c.now)
        let result = SleepEstimator.estimate(
            SleepInput(
                night: Day(c.night)!, calendar: calendar, now: now, source: SignalSource(rawValue: c.source)!,
                hasScreenEvents: c.screenEvents,
                coverage: c.coverage.map { TimeRange(millis($0[0]!), $0[1].map(millis) ?? now) },
                usage: c.usage.map { UsagePeriod(TimeRange(millis($0[0]), millis($0[1])), strong: $0[2] == "strong") },
                deviceOff: c.deviceOff.map { TimeRange(millis($0[0]), millis($0[1])) },
                clockChanges: c.clockChanges.map(millis), chargingSamples: c.charging.map(millis),
                history: c.history.map { HistoryNight(bedMinute: minute($0[0]), wakeMinute: minute($0[1])) }
            )
        )
        switch result {
        case .insufficient(let reason):
            XCTAssertEqual(c.expect.status, "INSUFFICIENT", c.name)
            XCTAssertEqual(reason.rawValue, c.expect.reason, c.name)
        case .estimated(let e):
            XCTAssertEqual(c.expect.status, "ESTIMATED", c.name)
            XCTAssertEqual(e.bedtime, c.expect.bedtime.map(millis), c.name)
            XCTAssertEqual(e.wakeTime, c.expect.wake.map(millis), c.name)
            XCTAssertEqual(e.sleepDuration / minuteMs, c.expect.sleepMinutes, c.name)
            XCTAssertEqual(e.interruptions.count, c.expect.interruptions, c.name)
            XCTAssertEqual(e.score, c.expect.score, c.name)
            XCTAssertEqual(e.confidence.rawValue, c.expect.confidence, c.name)
            let codes = Set(e.factors.map(\.code.rawValue))
            XCTAssertTrue(codes.isSuperset(of: c.expect.has ?? []), "\(c.name): \(codes)")
        }
    }
}
