import SwiftUI

/// The whole chapter / surah / section with the day's verses highlighted.
/// Falls back to the passage alone when the reference can't be parsed or the full text isn't bundled.
struct PassageTextView: View {
    let devotional: Devotional
    @State private var loaded: (reference: SourceReference, division: TextDivision)?
    @State private var didLoad = false

    var body: some View {
        Group {
            if let loaded {
                LazyVStack(alignment: .leading, spacing: 8) {
                    ForEach(loaded.division.verses) { verse in
                        let highlighted = loaded.reference.contains(verse: verse.number)
                        (Text("\(verse.number) ").font(.caption).foregroundColor(.secondary) + Text(verse.text))
                            .frame(maxWidth: .infinity, alignment: .leading)
                            .padding(highlighted ? 6 : 0)
                            .background(highlighted ? Color.accentColor.opacity(0.15) : Color.clear,
                                        in: RoundedRectangle(cornerRadius: 6))
                            .accessibilityElement(children: .combine)
                            .accessibilityHint(highlighted ? Text("Today's passage") : Text(""))
                    }
                }
            } else if didLoad {
                VStack(alignment: .leading, spacing: 6) {
                    Text(devotional.passageText)
                    Text(devotional.reference).font(.subheadline).foregroundStyle(.secondary)
                }
            } else {
                ProgressView()
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
        }
        .task(id: devotional.id) {
            loaded = nil
            didLoad = false
            let current = devotional
            let result: (SourceReference, TextDivision)? = await Task.detached(priority: .userInitiated) {
                guard let reference = SourceReference.parse(current.reference, tradition: current.tradition),
                      let division = LocalTextStore().division(for: reference, tradition: current.tradition)
                else { return nil }
                return (reference, division)
            }.value
            guard !Task.isCancelled else { return }
            loaded = result
            didLoad = true
        }
    }
}
