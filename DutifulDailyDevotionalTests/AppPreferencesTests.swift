import Observation
import XCTest
@testable import DutifulDailyDevotional

/// Replaces the slow UI test: Settings and Today share one `AppPreferences`, so a change must notify readers and persist.
final class AppPreferencesTests: XCTestCase {
    private var sharedSuiteName = ""
    private var privateSuiteName = ""
    private var store = UserDefaults.standard
    private var privateStore = UserDefaults.standard

    override func setUpWithError() throws {
        sharedSuiteName = "AppPreferencesTests-shared-\(UUID().uuidString)"
        privateSuiteName = "AppPreferencesTests-private-\(UUID().uuidString)"
        store = try XCTUnwrap(UserDefaults(suiteName: sharedSuiteName))
        privateStore = try XCTUnwrap(UserDefaults(suiteName: privateSuiteName))
    }

    override func tearDown() {
        store.removePersistentDomain(forName: sharedSuiteName)
        privateStore.removePersistentDomain(forName: privateSuiteName)
    }

    func testFreshStoreHasNoTraditionAndDiscreetOn() {
        let preferences = AppPreferences(store: store, privateStore: privateStore)
        XCTAssertNil(preferences.selectedTradition)
        XCTAssertTrue(preferences.discreetLockScreen)
    }

    func testChangingTraditionNotifiesReadersAndPersists() {
        let preferences = AppPreferences(store: store, privateStore: privateStore)
        preferences.selectedTradition = .christian

        // What a view's body does: read the value inside observation tracking.
        let notified = expectation(description: "views reading the tradition re-render")
        withObservationTracking { _ = preferences.selectedTradition } onChange: { notified.fulfill() }

        preferences.selectedTradition = .jewish

        wait(for: [notified], timeout: 1)
        XCTAssertEqual(preferences.selectedTradition, .jewish)
        XCTAssertEqual(store.string(forKey: UserPreferences.selectedTraditionKey), "jewish")
        XCTAssertEqual(AppPreferences(store: store, privateStore: privateStore).selectedTradition, .jewish, "a relaunch would lose the choice")
    }

    func testDiscreetLockScreenPersists() {
        let preferences = AppPreferences(store: store, privateStore: privateStore)
        preferences.discreetLockScreen = false
        XCTAssertEqual(store.object(forKey: UserPreferences.discreetLockScreenKey) as? Bool, false)
        XCTAssertFalse(AppPreferences(store: store, privateStore: privateStore).discreetLockScreen)
    }

    func testOrientationShowsOnceStaysDismissedAndStaysOutOfAppGroup() {
        let preferences = AppPreferences(store: store, privateStore: privateStore)
        XCTAssertFalse(preferences.hasSeenOrientation, "a new user must get the walkthrough")
        preferences.hasSeenOrientation = true
        XCTAssertTrue(AppPreferences(store: store, privateStore: privateStore).hasSeenOrientation, "a relaunch would show it again")
        XCTAssertNil(store.object(forKey: AppPreferences.hasSeenOrientationKey), "app-only state must not write to App Group defaults")
    }

    func testOrientationMigratesOutOfSharedStoreOnce() {
        store.set(true, forKey: AppPreferences.hasSeenOrientationKey)
        let preferences = AppPreferences(store: store, privateStore: privateStore)
        XCTAssertTrue(preferences.hasSeenOrientation)
        XCTAssertNil(store.object(forKey: AppPreferences.hasSeenOrientationKey))
        XCTAssertTrue(privateStore.bool(forKey: AppPreferences.hasSeenOrientationKey))
    }

    func testUnknownStoredTraditionReadsAsNone() {
        store.set("unknown", forKey: UserPreferences.selectedTraditionKey)
        XCTAssertNil(AppPreferences(store: store, privateStore: privateStore).selectedTradition)
    }
}
