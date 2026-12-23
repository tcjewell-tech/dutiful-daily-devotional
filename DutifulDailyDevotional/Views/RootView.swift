import SwiftUI
import WidgetKit

struct RootView: View {
    // The one owner of the preferences; Settings edits this same instance, so Today follows at once.
    @State private var preferences = AppPreferences()
    @State private var selectedTab = AppTab.today
    @State private var orientationFrames = OrientationFrames()

    enum AppTab { case today, archive, favorites, settings }

    var body: some View {
        Group {
            if let tradition = preferences.selectedTradition {
                TabView(selection: $selectedTab) {
                    TodayView(tradition: tradition)
                        .tabItem { Label("Today", systemImage: "sun.max") }
                        .tag(AppTab.today)
                    ArchiveView(tradition: tradition)
                        .tabItem { Label("Archive", systemImage: "calendar") }
                        .tag(AppTab.archive)
                    FavoritesView()
                        .tabItem { Label("Favorites", systemImage: "heart") }
                        .tag(AppTab.favorites)
                    SettingsView(preferences: preferences)
                        .tabItem { Label("Settings", systemImage: "gearshape") }
                        .tag(AppTab.settings)
                }
                // A new identity when the walkthrough starts or ends: every tab goes back to its first screen,
                // scrolled to the top, so the spotlight lands on what is actually showing.
                .id(preferences.hasSeenOrientation)
                .environment(preferences)
                .environment(preferences.hasSeenOrientation ? nil : orientationFrames)
                .accessibilityHidden(!preferences.hasSeenOrientation)
                .overlay {
                    if !preferences.hasSeenOrientation {
                        OrientationOverlay(selectedTab: $selectedTab, frames: orientationFrames) {
                            preferences.hasSeenOrientation = true
                            selectedTab = .today
                        }
                    }
                }
            } else {
                OnboardingView { preferences.selectedTradition = $0 }
            }
        }
        .onOpenURL { url in
            if DeepLink(url: url) == .today, preferences.hasSeenOrientation {
                selectedTab = .today
            }
        }
        .onChange(of: preferences.hasSeenOrientation) { _, seen in
            orientationFrames.rects.removeAll()
            orientationFrames.activeTarget = nil
            if !seen { selectedTab = .today }
        }
        .onChange(of: preferences.selectedTradition) { WidgetCenter.shared.reloadAllTimelines() }
        .onChange(of: preferences.discreetLockScreen) { WidgetCenter.shared.reloadAllTimelines() }
    }
}
