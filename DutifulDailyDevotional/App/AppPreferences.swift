import Foundation
import Observation

/// The app's one live copy of preferences. Widget-shared settings write straight through to the
/// App Group defaults, while app-only state stays in app-private defaults (spec §7).
@Observable
final class AppPreferences {
    static let hasSeenOrientationKey = "hasSeenOrientation"

    private let sharedStore: UserDefaults
    private let privateStore: UserDefaults

    var selectedTradition: Tradition? {
        didSet { sharedStore.set(selectedTradition?.rawValue, forKey: UserPreferences.selectedTraditionKey) }
    }

    var discreetLockScreen: Bool {
        didSet { sharedStore.set(discreetLockScreen, forKey: UserPreferences.discreetLockScreenKey) }
    }

    /// App-only (never stored in the App Group). Setting it back to false replays the walkthrough.
    var hasSeenOrientation: Bool {
        didSet { privateStore.set(hasSeenOrientation, forKey: Self.hasSeenOrientationKey) }
    }

    init(store: UserDefaults = UserPreferences.defaults, privateStore: UserDefaults = .standard) {
        self.sharedStore = store
        self.privateStore = privateStore
        // One-time migration if an earlier build wrote hasSeenOrientation into the App Group suite.
        if privateStore.object(forKey: Self.hasSeenOrientationKey) == nil,
           store.bool(forKey: Self.hasSeenOrientationKey) {
            privateStore.set(true, forKey: Self.hasSeenOrientationKey)
            store.removeObject(forKey: Self.hasSeenOrientationKey)
        }
        hasSeenOrientation = privateStore.bool(forKey: Self.hasSeenOrientationKey)
        selectedTradition = store.string(forKey: UserPreferences.selectedTraditionKey).flatMap(Tradition.init(rawValue:))
        discreetLockScreen = store.object(forKey: UserPreferences.discreetLockScreenKey) as? Bool ?? true
    }
}
