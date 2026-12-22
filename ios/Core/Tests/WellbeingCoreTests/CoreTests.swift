import XCTest

@testable import WellbeingCore

final class CoreTests: XCTestCase {
    private func night(_ daysAgo: Int, bed: Int, wake: Int = 420) -> SleepNight {
        SleepNight(
            date: Day(year: 2026, month: 12, day: 22 - daysAgo), bedMinute: ClockTime.normalise(bed), wakeMinute: wake,
            sleepDuration: 7 * hourMs)
    }

    func testAverageBedtimeWorksAcrossMidnight() throws {
        let s = try XCTUnwrap(SleepStatistics([night(0, bed: -10), night(1, bed: 10), night(2, bed: 0)]))
        XCTAssertEqual(s.averageBedMinute, 0)
        XCTAssertEqual(s.bedVariation, 7)
        XCTAssertEqual(s.consistency, 100)
    }

    func testConsistencyNeedsThreeNights() {
        XCTAssertNil(SleepStatistics([night(0, bed: 0), night(1, bed: 0)])?.consistency)
        XCTAssertNil(SleepStatistics([]))
    }

    func testShiftIsSignedAcrossMidnight() {
        let earlier = (7...13).map { night($0, bed: -30) }
        let recent = (0...6).map { night($0, bed: 15) }
        XCTAssertEqual(SleepStatistics.bedtimeShift(earlier: earlier, recent: recent), 45)
    }

    func testMedoidIgnoresOneUnusualNight() {
        XCTAssertEqual(ClockTime.medoid([(1430, 1), (1425, 1), (10, 1), (700, 1)]), 1430)
    }

    func testMotionSamplesLastUntilTheNextOne() {
        let samples = [
            MotionSample(timestamp: 0, state: .walking), MotionSample(timestamp: 5 * minuteMs, state: .walking),
            MotionSample(timestamp: 10 * minuteMs, state: .stationary),
            MotionSample(timestamp: 60 * minuteMs, state: .unclassified),
            MotionSample(timestamp: 61 * minuteMs, state: .stationary),
        ]
        let periods = MotionAnalyzer.periods(samples, now: 100 * minuteMs)
        XCTAssertEqual(periods.map(\.state), [.walking, .stationary, .unclassified, .stationary])
        XCTAssertEqual(periods[0].range, TimeRange(0, 10 * minuteMs))
        XCTAssertEqual(periods[3].range.end, 100 * minuteMs)
        XCTAssertEqual(MotionAnalyzer.usage(periods).map(\.strong), [true, false])
    }

    func testStaleMovementDoesNotFillTheNight() {
        let periods = MotionAnalyzer.periods([MotionSample(timestamp: 0, state: .automotive)], now: 9 * hourMs)
        XCTAssertEqual(periods.map(\.range), [TimeRange(0, 3 * hourMs)])
    }

    func testHourlyUseIsPlacedWhereTheReportSaysItWas() {
        let hour = TimeRange(0, hourMs)
        let m = minuteMs
        let use = HourlyUsage.usage([
            HourlyUsage(hour: hour, total: 0, firstPickup: nil, longestSession: nil),
            HourlyUsage(hour: hour, total: 10 * m, firstPickup: 5 * m, longestSession: TimeRange(20 * m, 28 * m)),
            HourlyUsage(hour: hour, total: 30_000, firstPickup: nil, longestSession: nil),
        ])
        XCTAssertEqual(use.map(\.range), [TimeRange(5 * m, 28 * m), TimeRange(0, 30_000)])
        XCTAssertEqual(use.map(\.strong), [true, false])
    }
}
