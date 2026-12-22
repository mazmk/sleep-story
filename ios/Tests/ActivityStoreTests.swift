import CoreData
import WellbeingCore
import XCTest

@testable import OfflineWellbeing

final class ActivityStoreTests: XCTestCase {
    private let day = Day(year: 2026, month: 12, day: 22)

    func testOverlappingSyncsAreStoredOnce() async throws {
        let store = try await ActivityStore.open(inMemory: true)
        let samples = [MotionSample(timestamp: 10, state: .walking), MotionSample(timestamp: 20, state: .stationary)]
        try await store.add(samples, covering: TimeRange(10, 30))
        try await store.add(samples, covering: TimeRange(30, 50))
        let snapshot = try await store.snapshot()
        XCTAssertEqual(snapshot.samples, samples)
        XCTAssertEqual(snapshot.coverage, [TimeRange(10, 50)])
    }

    func testGapBetweenSyncsStaysAGap() async throws {
        let store = try await ActivityStore.open(inMemory: true)
        try await store.add([], covering: TimeRange(0, 10))
        try await store.add([], covering: TimeRange(100, 110))
        let coverage = try await store.coverage()
        XCTAssertEqual(coverage, [TimeRange(0, 10), TimeRange(100, 110)])
    }

    func testCorrectionCanBeReplacedAndRemoved() async throws {
        let store = try await ActivityStore.open(inMemory: true)
        try await store.saveCorrection(TimeRange(1, 2), for: day)
        try await store.saveCorrection(TimeRange(3, 4), for: day)
        var snapshot = try await store.snapshot()
        XCTAssertEqual(snapshot.corrections, [day: TimeRange(3, 4)])
        try await store.saveCorrection(nil, for: day)
        snapshot = try await store.snapshot()
        XCTAssertTrue(snapshot.corrections.isEmpty)
    }

    func testMovementBecomesANightAndACorrectionWins() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/London")!
        let evening = day.adding(-1, calendar: calendar)
        func at(_ day: Day, _ hour: Int, _ minute: Int = 0) -> Millis { day.at(hour: hour, minute: minute, calendar: calendar).millis }
        let samples = [
            MotionSample(timestamp: at(evening, 18), state: .walking),
            MotionSample(timestamp: at(evening, 19), state: .stationary),
            MotionSample(timestamp: at(evening, 22, 50), state: .walking),
            MotionSample(timestamp: at(evening, 23), state: .stationary),
            MotionSample(timestamp: at(day, 7), state: .walking),
            MotionSample(timestamp: at(day, 7, 40), state: .stationary),
        ]
        let coverage = [TimeRange(at(evening, 12), at(day, 9))]
        let now = Date(millis: at(day, 9))
        let correction = TimeRange(at(evening, 23, 30), at(day, 6, 45))

        let plain = NightBuilder.records(.init(samples: samples, coverage: coverage, corrections: [:]), calendar: calendar, now: now)
        XCTAssertEqual(plain.first?.day, day)
        XCTAssertEqual(plain.first?.times, TimeRange(at(evening, 23), at(day, 7)))
        XCTAssertEqual(plain.first?.estimate?.confidence, .medium)

        let corrected = NightBuilder.records(
            .init(samples: samples, coverage: coverage, corrections: [day: correction]), calendar: calendar, now: now)
        XCTAssertEqual(corrected.first?.times, correction)
    }

    func testDeleteRemovesEverything() async throws {
        let directory = NSPersistentContainer.defaultDirectoryURL().appendingPathComponent("Activity")
        let store = try await ActivityStore.open()
        try await store.add([MotionSample(timestamp: 1, state: .walking)], covering: TimeRange(1, 2))
        try await store.saveCorrection(TimeRange(1, 2), for: day)
        try await store.deleteEverything()
        let snapshot = try await store.snapshot()
        XCTAssertTrue(snapshot.samples.isEmpty && snapshot.coverage.isEmpty && snapshot.corrections.isEmpty)
        let values = try directory.resourceValues(forKeys: [.isExcludedFromBackupKey])
        XCTAssertEqual(values.isExcludedFromBackup, true)
    }
}
