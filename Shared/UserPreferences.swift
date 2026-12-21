import Foundation

/// The only two values shared with the widget (App Group defaults). Everything else stays app-private.
enum UserPreferences {
    static let selectedTraditionKey = "selectedTradition"
    static let discreetLockScreenKey = "discreetLockScreen"

    /// shortcut: Release builds fall back to standard defaults if the App Group is missing, so the app still works but
    /// the widget can't see the choice. Debug builds stop instead, so a signing or entitlement mistake shows up early.
    static let defaults: UserDefaults = {
        #if DEBUG
        // Unit tests run in an unsigned host app that may have no container; they use their own suites.
        if ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] == nil,
           FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: AppConstants.appGroupID) == nil {
            assertionFailure("App Group container unavailable: check the App Group entitlement and signing")
        }
        #endif
        if let suite = UserDefaults(suiteName: AppConstants.appGroupID) { return suite }
        assertionFailure("App Group suite unavailable")
        return .standard
    }()

    static var selectedTradition: Tradition? {
        defaults.string(forKey: selectedTraditionKey).flatMap(Tradition.init(rawValue:))
    }

    /// Discreet lock screen is on until the user turns it off.
    static var discreetLockScreen: Bool {
        defaults.object(forKey: discreetLockScreenKey) as? Bool ?? true
    }
}
