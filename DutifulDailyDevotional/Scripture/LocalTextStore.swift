import Foundation

/// Spec §4.3 shape: `Texts/<source>/<work>.json`.
struct TextWork: Decodable {
    let work: String
    let divisions: [TextDivision]
}

struct TextDivision: Decodable {
    let number: Int
    let verses: [TextVerse]
}

struct TextVerse: Decodable, Identifiable {
    let number: Int
    let text: String
    var id: Int { number }
}

struct LocalTextStore {
    var bundle: Bundle = .main

    private static let cache: NSCache<NSString, CachedWork> = {
        let cache = NSCache<NSString, CachedWork>()
        cache.countLimit = 8
        return cache
    }()

    func division(for reference: SourceReference, tradition: Tradition) -> TextDivision? {
        guard let work = loadWork(reference.work, tradition: tradition) else { return nil }
        return work.divisions.first { $0.number == reference.division }
    }

    /// The referenced verses joined with spaces, or nil if any of them is missing.
    func passageText(for reference: SourceReference, tradition: Tradition) -> String? {
        guard let division = division(for: reference, tradition: tradition) else { return nil }
        let verses = division.verses.filter { reference.contains(verse: $0.number) }
        guard !verses.isEmpty, reference.verses.map({ $0.count == verses.count }) ?? true else { return nil }
        return verses.map(\.text).joined(separator: " ")
    }

    private func loadWork(_ workName: String, tradition: Tradition) -> TextWork? {
        let key = "\(bundle.bundlePath)/\(tradition.textDirectory)/\(workName)" as NSString
        if let cached = Self.cache.object(forKey: key) { return cached.work }
        guard let url = bundle.url(forResource: workName, withExtension: "json",
                                   subdirectory: "Texts/\(tradition.textDirectory)"),
              let data = try? Data(contentsOf: url),
              let work = try? JSONDecoder().decode(TextWork.self, from: data)
        else { return nil }
        Self.cache.setObject(CachedWork(work), forKey: key)
        return work
    }
}

private final class CachedWork: NSObject {
    let work: TextWork
    init(_ work: TextWork) { self.work = work }
}
