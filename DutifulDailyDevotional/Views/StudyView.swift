import SwiftData
import SwiftUI

struct StudyView: View {
    let devotional: Devotional

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 24) {
                VStack(alignment: .leading, spacing: 8) {
                    Text(devotional.theme).font(.title2.bold()).accessibilityAddTraits(.isHeader)
                    Text(devotional.reference).font(.subheadline).foregroundStyle(.secondary)
                }

                VStack(alignment: .leading, spacing: 12) {
                    Text("Questions for reflection").font(.headline).accessibilityAddTraits(.isHeader)
                    ForEach(Array(devotional.studyPrompts.enumerated()), id: \.offset) { index, prompt in
                        Text("\(index + 1). \(prompt)")
                    }
                }

                VStack(alignment: .leading, spacing: 8) {
                    Text("Private note").font(.headline).accessibilityAddTraits(.isHeader)
                    JournalEditor(devotionalID: devotional.id)
                    Text("Stored only on this device. Never shown in the widget.")
                        .font(.footnote).foregroundStyle(.secondary)
                }

                VStack(alignment: .leading, spacing: 8) {
                    Text("In context").font(.headline).accessibilityAddTraits(.isHeader)
                    PassageTextView(devotional: devotional)
                }
            }
            .padding()
            .frame(maxWidth: .infinity, alignment: .leading)
        }
        .navigationTitle("Study")
        .navigationBarTitleDisplayMode(.inline)
    }
}

struct JournalEditor: View {
    let devotionalID: String
    @Environment(\.modelContext) private var context
    @Query private var notes: [JournalNote]
    @State private var text = ""
    @State private var activeNote: JournalNote?
    @State private var loaded = false

    init(devotionalID: String) {
        self.devotionalID = devotionalID
        _notes = Query(filter: #Predicate<JournalNote> { $0.devotionalID == devotionalID })
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            TextEditor(text: $text)
                .frame(minHeight: 160)
                .padding(4)
                .overlay(RoundedRectangle(cornerRadius: 8).stroke(.secondary.opacity(0.4)))
                .accessibilityLabel("Private note")
                .onAppear { load() }
                .onChange(of: text) { save() }
                .onDisappear { try? context.save() }
            if ModelContainerFactory.isUsingInMemoryFallback {
                Text("Device storage is unavailable, so this note won't be saved after you quit the app.")
                    .font(.footnote).foregroundStyle(.secondary)
            }
        }
    }

    private func load() {
        guard !loaded else { return }
        loaded = true
        activeNote = notes.first
        text = activeNote?.text ?? ""
    }

    private func save() {
        guard loaded else { return }
        activeNote = JournalStore.save(text: text, for: devotionalID, existing: activeNote ?? notes.first, in: context)
    }
}
