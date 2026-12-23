import Foundation
import SwiftData

/// App-private (not in the App Group); the widget never sees these.
@Model
final class FavoriteMark {
    @Attribute(.unique) var devotionalID: String
    var createdAt: Date

    init(devotionalID: String, createdAt: Date = .now) {
        self.devotionalID = devotionalID
        self.createdAt = createdAt
    }
}

@Model
final class JournalNote {
    @Attribute(.unique) var devotionalID: String
    var text: String
    var updatedAt: Date

    init(devotionalID: String, text: String, updatedAt: Date = .now) {
        self.devotionalID = devotionalID
        self.text = text
        self.updatedAt = updatedAt
    }
}

/// Persists journal notes cleanly: updates in place, removes empty notes (matching Android), and saves.
enum JournalStore {
    @discardableResult
    static func save(
        text: String,
        for devotionalID: String,
        existing: JournalNote? = nil,
        in context: ModelContext
    ) -> JournalNote? {
        let current: JournalNote?
        if let existing {
            current = existing
        } else {
            let descriptor = FetchDescriptor<JournalNote>(
                predicate: #Predicate<JournalNote> { $0.devotionalID == devotionalID }
            )
            current = (try? context.fetch(descriptor))?.first
        }

        if text.isEmpty {
            if let current {
                context.delete(current)
                try? context.save()
            }
            return nil
        }

        if let current {
            if current.text != text {
                current.text = text
                current.updatedAt = .now
                try? context.save()
            }
            return current
        }

        let created = JournalNote(devotionalID: devotionalID, text: text)
        context.insert(created)
        try? context.save()
        return created
    }
}
