import SwiftUI
import UIKit

struct TodayView: View {
    let tradition: Tradition
    @State private var now = Date.now

    var body: some View {
        NavigationStack {
            Group {
                if let devotional = DevotionalProvider.today(for: tradition, date: now) {
                    DevotionalDetailView(devotional: devotional, trackOrientationTargets: true)
                } else {
                    ContentUnavailableView("Content unavailable", systemImage: "book.closed")
                }
            }
            .navigationTitle("Today")
            .toolbar { SupportToolbar(trackTargets: true) }
        }
        // Posted at local midnight (queued while suspended), so Today moves on without a relaunch.
        .onReceive(NotificationCenter.default.publisher(for: UIApplication.significantTimeChangeNotification)) { _ in
            now = .now
        }
    }
}

/// One reading with its actions. Reused by Today, Archive and Favorites.
struct DevotionalDetailView: View {
    let devotional: Devotional
    var trackOrientationTargets = false
    @Environment(OrientationFrames.self) private var orientationFrames: OrientationFrames?

    var body: some View {
        ScrollViewReader { scrollProxy in
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    DevotionalCardView(devotional: devotional)
                        .id(OrientationTarget.reading)
                        .orientationTarget(.reading, enabled: trackOrientationTargets)
                    NavigationLink { StudyView(devotional: devotional) } label: {
                        Label("Study this", systemImage: "book")
                    }
                    .buttonStyle(.borderedProminent)
                    .id(OrientationTarget.study)
                    .orientationTarget(.study, enabled: trackOrientationTargets)
                    HStack {
                        FavoriteButton(devotionalID: devotional.id)
                        ShareLink(item: devotional.shareText) {
                            Label("Share", systemImage: "square.and.arrow.up")
                        }
                        .buttonStyle(.bordered)
                    }
                    .id(OrientationTarget.actions)
                    .orientationTarget(.actions, enabled: trackOrientationTargets)
                }
                .padding()
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .onChange(of: orientationFrames?.activeTarget) { _, target in
                guard trackOrientationTargets, let target else { return }
                switch target {
                case .study, .actions:
                    scrollProxy.scrollTo(target, anchor: .center)
                case .reading, .sos, .help:
                    scrollProxy.scrollTo(OrientationTarget.reading, anchor: .top)
                case .tabBar:
                    break
                }
            }
        }
    }
}
