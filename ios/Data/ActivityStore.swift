import CoreData
import Foundation
import WellbeingCore

struct StoreSnapshot {
    let samples: [MotionSample]
    let coverage: [TimeRange]
    let corrections: [Day: TimeRange]
}

/// Core Data rather than SwiftData, which needs iOS 17. The file is encrypted by iOS whenever the
/// device is locked, and is left out of backups so that nothing reaches iCloud.
final class ActivityStore {
    private let container: NSPersistentContainer
    private let context: NSManagedObjectContext

    static func open(inMemory: Bool = false) async throws -> ActivityStore {
        let container = NSPersistentContainer(name: "Wellbeing", managedObjectModel: model)
        let directory = NSPersistentContainer.defaultDirectoryURL().appendingPathComponent("Activity", isDirectory: true)
        let description: NSPersistentStoreDescription
        if inMemory {
            description = NSPersistentStoreDescription(url: URL(fileURLWithPath: "/dev/null"))
        } else {
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
            var values = URLResourceValues()
            values.isExcludedFromBackup = true
            var excluded = directory
            try excluded.setResourceValues(values)
            description = NSPersistentStoreDescription(url: directory.appendingPathComponent("Wellbeing.sqlite"))
            description.setOption(FileProtectionType.complete as NSObject, forKey: NSPersistentStoreFileProtectionKey)
        }
        container.persistentStoreDescriptions = [description]
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
            container.loadPersistentStores { _, error in
                if let error { continuation.resume(throwing: error) } else { continuation.resume() }
            }
        }
        return ActivityStore(container)
    }

    private init(_ container: NSPersistentContainer) {
        self.container = container
        context = container.newBackgroundContext()
        context.mergePolicy = NSMergePolicy.mergeByPropertyObjectTrump
    }

    /// Adds samples and records that `range` was monitored. Repeats are ignored.
    func add(_ samples: [MotionSample], covering range: TimeRange) async throws {
        try await context.perform { [context] in
            for sample in samples {
                let row = NSEntityDescription.insertNewObject(forEntityName: "Sample", into: context)
                row.setValue(sample.timestamp, forKey: "timestamp")
                row.setValue(sample.state.rawValue, forKey: "state")
            }
            let request = NSFetchRequest<NSManagedObject>(entityName: "Coverage")
            let existing = try context.fetch(request)
            let joined = (existing.map(Self.range) + [range]).merged()
            existing.forEach(context.delete)
            for item in joined {
                let row = NSEntityDescription.insertNewObject(forEntityName: "Coverage", into: context)
                row.setValue(item.start, forKey: "start")
                row.setValue(item.end, forKey: "end")
            }
            try Self.save(context)
        }
    }

    func saveCorrection(_ range: TimeRange?, for day: Day) async throws {
        try await context.perform { [context] in
            let request = NSFetchRequest<NSManagedObject>(entityName: "Correction")
            request.predicate = NSPredicate(format: "day == %@", day.description)
            try context.fetch(request).forEach(context.delete)
            // Saved first, so the unique day is free again for the new row.
            try Self.save(context)
            guard let range else { return }
            let row = NSEntityDescription.insertNewObject(forEntityName: "Correction", into: context)
            row.setValue(day.description, forKey: "day")
            row.setValue(range.start, forKey: "start")
            row.setValue(range.end, forKey: "end")
            try Self.save(context)
        }
    }

    func coverage() async throws -> [TimeRange] {
        try await context.perform { [context] in try Self.coverage(context) }
    }

    func snapshot(in range: TimeRange? = nil) async throws -> StoreSnapshot {
        try await context.perform { [context] in
            let request = NSFetchRequest<NSManagedObject>(entityName: "Sample")
            request.sortDescriptors = [NSSortDescriptor(key: "timestamp", ascending: true)]
            if let range {
                // Reaches back so that a state that began before the range is not lost.
                request.predicate = NSPredicate(
                    format: "timestamp >= %lld AND timestamp < %lld", range.start - 24 * hourMs, range.end)
            }
            let samples = try context.fetch(request).compactMap { row -> MotionSample? in
                guard let state = MotionSample.State(rawValue: row.value(forKey: "state") as? Int16 ?? -1) else { return nil }
                return MotionSample(timestamp: row.value(forKey: "timestamp") as? Int64 ?? 0, state: state)
            }
            let corrections = try context.fetch(NSFetchRequest<NSManagedObject>(entityName: "Correction"))
                .compactMap { row in Day(row.value(forKey: "day") as? String ?? "").map { ($0, Self.range(row)) } }
            return StoreSnapshot(
                samples: samples, coverage: try Self.coverage(context),
                corrections: Dictionary(corrections, uniquingKeysWith: { $1 }))
        }
    }

    func deleteEverything() async throws {
        try await context.perform { [context] in
            for name in ["Sample", "Coverage", "Correction"] {
                try context.execute(NSBatchDeleteRequest(fetchRequest: NSFetchRequest(entityName: name)))
            }
            context.reset()
        }
    }

    func exportData(records: [SleepRecord]) async throws -> Data {
        struct Export: Encodable {
            struct Night: Encodable {
                let date: String
                let estimate: SleepEstimate?
                let correction: TimeRange?
            }
            let format = "offline-wellbeing-ios"
            let version = 1
            let timesAre = "milliseconds since 1970-01-01T00:00:00Z"
            let movement: [MotionSample]
            let monitored: [TimeRange]
            let nights: [Night]
        }
        let all = try await snapshot()
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        return try encoder.encode(
            Export(
                movement: all.samples, monitored: all.coverage,
                nights: records.map { .init(date: $0.day.description, estimate: $0.estimate, correction: $0.correction) }))
    }

    private static func range(_ row: NSManagedObject) -> TimeRange {
        let start = row.value(forKey: "start") as? Int64 ?? 0
        return TimeRange(start, max(start, row.value(forKey: "end") as? Int64 ?? 0))
    }

    private static func coverage(_ context: NSManagedObjectContext) throws -> [TimeRange] {
        try context.fetch(NSFetchRequest<NSManagedObject>(entityName: "Coverage")).map(range).merged()
    }

    private static func save(_ context: NSManagedObjectContext) throws {
        guard context.hasChanges else { return }
        do {
            try context.save()
        } catch {
            context.rollback()
            throw error
        }
    }

    /// Built once: Core Data warns when two models describe the same entities.
    private static let model: NSManagedObjectModel = {
        func entity(_ name: String, unique: String, _ attributes: [(String, NSAttributeType)]) -> NSEntityDescription {
            let entity = NSEntityDescription()
            entity.name = name
            entity.managedObjectClassName = NSStringFromClass(NSManagedObject.self)
            entity.properties = attributes.map { name, type in
                let attribute = NSAttributeDescription()
                attribute.name = name
                attribute.attributeType = type
                attribute.isOptional = false
                return attribute
            }
            entity.uniquenessConstraints = [[unique]]
            return entity
        }
        let model = NSManagedObjectModel()
        model.entities = [
            entity("Sample", unique: "timestamp", [("timestamp", .integer64AttributeType), ("state", .integer16AttributeType)]),
            entity("Coverage", unique: "end", [("start", .integer64AttributeType), ("end", .integer64AttributeType)]),
            entity(
                "Correction", unique: "day",
                [("day", .stringAttributeType), ("start", .integer64AttributeType), ("end", .integer64AttributeType)]),
        ]
        return model
    }()
}
