import SwiftData
import XCTest
@testable import DutifulDailyDevotional

@MainActor
final class UserDataPersistenceTests: XCTestCase {
    private func makeContainer() throws -> ModelContainer {
        let schema = Schema([FavoriteMark.self, JournalNote.self])
        let configuration = ModelConfiguration(schema: schema, isStoredInMemoryOnly: true, cloudKitDatabase: .none)
        return try ModelContainer(for: schema, configurations: configuration)
    }

    func testJournalStoreCreatesUpdatesWithoutDuplicatesAndDeletesWhenCleared() throws {
        let container = try makeContainer()
        let context = container.mainContext

        let created = JournalStore.save(text: "First thought", for: "christian-1", in: context)
        XCTAssertEqual(created?.text, "First thought")

        // Simulate rapid edits before @Query updates (existing == nil).
        let updated = JournalStore.save(text: "Updated thought", for: "christian-1", existing: nil, in: context)
        XCTAssertEqual(updated?.text, "Updated thought")

        let allNotes = try context.fetch(FetchDescriptor<JournalNote>())
        XCTAssertEqual(allNotes.count, 1)
        XCTAssertEqual(allNotes.first?.text, "Updated thought")

        // Clearing the note removes the SwiftData record rather than leaving an empty row behind.
        let cleared = JournalStore.save(text: "", for: "christian-1", existing: updated, in: context)
        XCTAssertNil(cleared)
        XCTAssertTrue(try context.fetch(FetchDescriptor<JournalNote>()).isEmpty)
    }

    func testFavoriteMarkInsertsAndDeletes() throws {
        let container = try makeContainer()
        let context = container.mainContext

        let mark = FavoriteMark(devotionalID: "jewish-2")
        context.insert(mark)
        try context.save()

        let fetched = try context.fetch(FetchDescriptor<FavoriteMark>())
        XCTAssertEqual(fetched.map(\.devotionalID), ["jewish-2"])

        context.delete(mark)
        try context.save()
        XCTAssertTrue(try context.fetch(FetchDescriptor<FavoriteMark>()).isEmpty)
    }
}
