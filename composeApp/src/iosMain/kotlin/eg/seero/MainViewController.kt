package eg.seero

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.ComposeUIViewController
import coil3.PlatformContext
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.network.Connectivity
import eg.seero.core.common.push.PushChannel
import eg.seero.core.database.di.SEERO_DATABASE_FILE
import eg.seero.core.datastore.APP_PREFERENCES_FILE
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.connectivity.IosConnectivity
import eg.seero.deeplink.AppDeepLinkInbox
import eg.seero.di.AppAppearanceState
import eg.seero.di.AppLanguageState
import eg.seero.di.AppLinkConfig
import eg.seero.di.IMAGE_CACHE_DIRECTORY
import eg.seero.di.initKoin
import eg.seero.di.onAppForeground
import eg.seero.di.seedStoredAppearance
import eg.seero.di.startInstallRegistration
import eg.seero.feature.auth.di.AuthConfig
import eg.seero.feature.auth.di.NativeSignIn
import eg.seero.feature.booking.di.CheckoutConfig
import eg.seero.feature.booking.di.HoldReminder
import eg.seero.feature.booking.di.HoldReminders
import eg.seero.feature.map.di.TripMapNativeViews
import eg.seero.feature.mytrips.navigation.UpcomingTrips
import eg.seero.feature.notifications.navigation.UnreadAlerts
import eg.seero.feature.settings.navigation.AppUpdates
import eg.seero.navigation.AppTab
import eg.seero.navigation.AppTabsState
import eg.seero.push.AppPushChannel
import eg.seero.push.assignmentToOpen
import eg.seero.push.departureToOpen
import eg.seero.push.openPush
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSDocumentDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIColor
import platform.UIKit.UITraitEnvironmentLayoutDirectionLeftToRight
import platform.UIKit.UITraitEnvironmentLayoutDirectionRightToLeft
import platform.UIKit.UIViewController
import platform.UIKit.traitOverrides

/**
 * The SwiftUI `TabView` in `iosApp` (M4-M8; kept by the user's decision of 2026-10-14 over M3-M0b's
 * Compose bar, with the new tabs and badge support; four tabs since M3-M6a moved Alerts to Home's bell, five since MV-M1 added Hosts), as
 * the shared code drives it. Swift implements it
 * (`iosApp/iosApp/AppTabs.swift`); the shared code calls it on the main thread.
 *
 * Swift draws the bar natively (Liquid Glass on iOS 26) but makes no decision of its own beyond
 * remembering the selected tab: the labels, badges, language and tab colours come from here, and so does when the bar
 * hides (a pushed screen) and which tab to show (Home's Map pill, a deep link).
 * Taps go back through [onTabTapped].
 *
 * Here, in the app module, rather than in a feature's `di/` (the M4-M2 pattern for feature:map's
 * `TripMapNativeViews`): the tabs belong to the app's wiring, not to a feature, so no module edge.
 */
interface AppTabBar {
    /**
     * The app's language ([languageTag] `ar`/`en`, [rightToLeft] for the bar's direction); in [AppTab]
     * order the tab labels in it, what VoiceOver should say for each ([spokenLabels]: the unread count
     * inside, handoff §1) and each tab's badge ([badges]: "3", "9+", or "" for none, M3-M0b); the
     * selected tabs' colour ([selectedTint]) and the muted colour of the others ([unselectedTint]). Sent
     * by every tab's root, again on each language switch and badge change.
     */
    fun showContent(
        languageTag: String,
        rightToLeft: Boolean,
        titles: List<String>,
        spokenLabels: List<String>,
        badges: List<String>,
        selectedTint: UIColor,
        unselectedTint: UIColor,
    )

    /**
     * Profile → Appearance (M3-M0b): `light`, `dark` or `system`. Called once at launch with the stored
     * value, before any tab draws, and again on each pick.
     */
    fun applyAppearance(appearance: String)

    /** Show [tab]. Not a tap: Swift must not report it back. */
    fun selectTab(tab: AppTab)

    /**
     * Hide the bar while [tab] shows a pushed screen or its open viewer; show it on the tab's root. Sent for every tab;
     * Swift applies the selected tab's value (MV-M8: SwiftUI let a tab not on screen show the bar over the selected one).
     */
    fun setBarHidden(
        tab: AppTab,
        hidden: Boolean,
    )

    /**
     * The selected tab's full-screen photo and video viewer (MV-M3) opened ([fullScreen] true) or closed: hide the status
     * bar and the home indicator while it is open; the status bar is the SwiftUI app's, which the Compose roots cannot
     * hide. Not the tab bar: [setBarHidden] already says it for that tab. Also lets the iPhone turn sideways meanwhile,
     * and back upright when it closes (M6-M5: the app delegate's orientations; Android does it in `core:catalog`).
     */
    fun setFullScreen(fullScreen: Boolean)
}

/**
 * Swift entry point, called once at launch: `MainViewControllerKt.startApp(...)`, before any tab's
 * [TabViewController]. Starts the one Koin graph every tab shares (Koin cannot be started twice).
 *
 * [appLinkHost] is the Universal Links host (`APP_LINK_HOST` in the xcconfig, the same value as the
 * Associated Domains entitlement). Universal Links are https only, so http is never accepted here.
 *
 * [mapViews] is the Swift bridge to the Google Maps SDK for iOS (M4-M2), or null when the build has
 * no Maps key: the map screen then draws its pins on a plain ground. Naming the feature's interface
 * here is what puts it in the framework header for Swift, without exporting the feature module.
 *
 * [selectedTab] is the tab Swift restored (it keeps the last one across launches); [tabBar] is Swift's
 * bar, which the shared tab state drives from here on.
 *
 * [nativeSignIn] is the Swift bridge to Sign in with Apple and Google Sign-In (M3-M0), named here for
 * the framework header as [mapViews] is. Swift leaves it out when [allowFakeSignIn] (a Debug build of
 * the Local configuration with no Google client id): the local backend's fake verifier only takes
 * made-up tokens, which the app then signs in with instead. Honoured only with [isDebug].
 *
 * [pushAvailable] (M3-M5): Swift configured Firebase, which it does only when the build carries a
 * `GoogleService-Info.plist` (M3-M19a); without it push is off and the install registers without a token.
 */
@Suppress("unused")
fun startApp(
    baseUrl: String,
    isDebug: Boolean,
    appLinkHost: String,
    mapViews: TripMapNativeViews?,
    nativeSignIn: NativeSignIn?,
    allowFakeSignIn: Boolean,
    tabBar: AppTabBar,
    selectedTab: AppTab,
    pushAvailable: Boolean,
) {
    if (IosTabs.started) return
    val push = iosPushChannel(pushAvailable, IosPushState.scope).also { IosPushState.channel = it }
    initKoin(
        // The App Store version (MU-M1: `X-App-Version`), read here so Swift's call stays as it is.
        api = ApiConfig(baseUrl = baseUrl, isDebug = isDebug, appVersion = appVersion()),
        appLinks = AppLinkConfig(host = appLinkHost, allowsHttp = false),
        // iOS's Google client id lives in Info.plist (Google Sign-In reads it), so none is passed here.
        // Fake sign-in is a debug-build feature whatever the xcconfig says (M3-M0 review #8): a Release build
        // never makes made-up tokens, even if a private xcconfig asked for them.
        auth = AuthConfig(googleServerClientId = "", allowFakeSignIn = allowFakeSignIn && isDebug),
        preferencesPath = { documentsPath(APP_PREFERENCES_FILE) },
        // Next to the preferences, in the app's own Documents directory.
        databasePath = { documentsPath(SEERO_DATABASE_FILE) },
        // The Caches directory: never backed up, emptied by the system only when space runs low.
        imageCachePath = { cachesPath(IMAGE_CACHE_DIRECTORY) },
    ) {
        mapViews?.let { views -> modules(module { single<TripMapNativeViews> { views } }) }
        nativeSignIn?.let { bridge -> modules(module { single<NativeSignIn> { bridge } }) }
        // The platform's push (M3-M5): core:network registers the install with its token.
        modules(module { single<PushChannel> { push } })
        // Whether the phone is online (MO-M3), and Coil's context for the photos loaded ahead (one instance on iOS).
        modules(module { single<Connectivity> { IosConnectivity() } })
        modules(module { single<PlatformContext> { PlatformContext.INSTANCE } })
        // The hold reminder (M3-M7), scheduled on the phone: feature:booking decides when.
        modules(module { single<HoldReminders> { IosHoldReminders } })
        // Checkout (M3-M1): where the hosted checkout returns (Info.plist's PAYMENT_RETURN_URL, from the xcconfig).
        modules(module { single { CheckoutConfig(returnUrl = infoString(PAYMENT_RETURN_URL_KEY)) } })
    }
    KoinPlatform.getKoin().startInstallRegistration(IosPushState.scope)
    // The stored appearance before any Compose root or the bar draws (M3-M0b review R4-1).
    KoinPlatform.getKoin().seedStoredAppearance()
    IosTabs.start(tabBar, selectedTab)
}

/** A non-blank Info.plist string, or null: the xcconfigs leave a setting empty when an environment has none. */
private fun infoString(key: String): String? = (NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String)?.takeIf { it.isNotBlank() }

/** Info.plist's payment return link (M3-M1), `<bundle id>://checkout`; the ASWebAuthenticationSession watches its scheme. */
private const val PAYMENT_RETURN_URL_KEY = "PAYMENT_RETURN_URL"

/**
 * Swift entry point, one per tab: `MainViewControllerKt.TabViewController(tab:)`. One Compose root
 * and NavHost per tab, over the graph [startApp] started.
 *
 * Its UIKit layout direction follows the app language (M3-M12; [IosTabs.followLanguage]).
 */
@Suppress("FunctionName", "unused")
fun TabViewController(tab: AppTab): UIViewController =
    ComposeUIViewController {
        App(tab = tab, tabs = IosTabs.state, appVersion = appVersion(), onBarContent = IosTabs::showContent)
    }.also(IosTabs::followLanguage)

/** Swift entry point for a tap on the bar, the selected tab included (a re-tap). */
@Suppress("unused")
fun onTabTapped(tab: AppTab) {
    IosTabs.state.onTabTapped(tab)
}

/**
 * Swift entry point for a Universal Link: `MainViewControllerKt.onDeepLink(url:)`, from SwiftUI's
 * `onOpenURL` / `onContinueUserActivity`. Safe to call before [startApp]: the link waits in the inbox
 * until the Home tab's NavHost opens it. A link delivered through both callbacks still ends on one trip
 * page: the NavHost opens a trip single-top.
 */
@Suppress("unused")
fun onDeepLink(url: String) {
    AppDeepLinkInbox.offer(url)
}

/**
 * Swift entry point (M3-M5): the FCM token from Firebase Messaging's delegate, at start and whenever it rotates; nil
 * when there is none. Never logged.
 */
@Suppress("unused")
fun onPushToken(token: String?) {
    IosPushState.pendingToken = token
    IosPushState.channel?.onFcmToken(token)
}

/**
 * Swift entry point (M3-M5): a tap on one of our notifications, with the push's `link`, `type` and (M3-M7, the hold
 * reminder) `ref` data. Safe before [startApp]: the link or hold waits in the inbox, as a Universal Link does.
 */
@Suppress("unused")
fun onPushOpened(
    link: String?,
    type: String?,
    ref: String?,
    assignmentId: String?,
    departureId: String?,
) {
    // A guide's `guide_assignment` push (MG-M2) carries `assignmentId` and no link or ref; a host's or a guide's push
    // about a date (ML-M1) its `departureId`.
    openPush(link, type, ref, assignmentToOpen(type, assignmentId), departureToOpen(type, departureId))
}

/**
 * Swift entry point (M3-M7): a server push is being shown in front (`willPresent`, remote only), with its `type` and
 * `ref`. A `hold_expiring` for a hold whose local reminder is still to come takes that reminder's place.
 */
@Suppress("unused")
fun onRemotePushPresented(
    type: String?,
    ref: String?,
) {
    if (type == HoldReminder.TYPE && !ref.isNullOrBlank()) IosHoldReminders.cancelPending(ref)
}

/**
 * Swift entry point (M3-M5): the app became active. The notification permission may have changed in Settings, a
 * registration that failed offline is tried again (M3-M5 review #2), and the bell's count is read again (M3-M6).
 */
@Suppress("unused")
fun onAppForeground() {
    if (!IosTabs.started) return
    KoinPlatform.getKoin().onAppForeground(IosPushState.scope)
}

/**
 * Swift entry point (M3-M6): one of our pushes arrived while the app is in front (`willPresent`). A new item is in the
 * inbox: the bell's count, and an open notifications page, are read again; and My trips' badge, as the push may be about a
 * booking (MV-M15).
 */
@Suppress("unused")
fun onPushReceived() {
    if (!IosTabs.started) return
    val koin = KoinPlatform.getKoin()
    koin.getOrNull<UnreadAlerts>()?.onPushReceived()
    koin.getOrNull<UpcomingTrips>()?.refresh()
}

/** The push channel [startApp] made, and a token Swift handed over before it. One per process, like Koin. */
private object IosPushState {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    var channel: AppPushChannel? = null
        set(value) {
            field = value
            pendingToken?.let { value?.onFcmToken(it) }
        }
    var pendingToken: String? = null
}

/**
 * The tab state every iOS root shares, mirrored to Swift's bar. One per process, like the Koin graph
 * it sits beside.
 */
internal object IosTabs {
    var state = AppTabsState()
        private set
    var started = false
        private set
    private var bar: AppTabBar? = null
    private var shownContent: IosBarContent? = null
    private val scope = MainScope()

    fun start(
        tabBar: AppTabBar,
        selectedTab: AppTab,
    ) {
        started = true
        bar = tabBar
        state = AppTabsState(initial = selectedTab)
        val mirror = IosBarMirror(tabBar)
        scope.launch { state.state.collect(mirror::show) }
        // A language switch rebuilds every tab's NavHost at its root, a tab not on screen when it next draws: the tab
        // state hears of each language, so a stack reported in an earlier one counts as on its root (MV-M8).
        val languages: AppLanguageState = KoinPlatform.getKoin().get()
        scope.launch { languages.language.collect(state::onLanguage) }
        // Profile → Appearance (M3-M0b): the stored value at once (it was seeded), then each pick.
        val appearance: AppAppearanceState = KoinPlatform.getKoin().get()
        tabBar.applyAppearance(appearance.appearance.value.tag)
        scope.launch { appearance.appearance.drop(1).collect { tabBar.applyAppearance(it.tag) } }
        // Below the server's minimum version (MU-M1): the update screen covers the tabs, their bar hidden under it.
        val updates: AppUpdates = KoinPlatform.getKoin().get()
        scope.launch { updates.blocked.collect(state::onBlocked) }
        // A link from outside opens in the Home tab's stack: show Home so its NavHost can open it.
        scope.launch { AppDeepLinkInbox.pending.filterNotNull().collect { state.select(AppTab.Home) } }
        // As does a tapped hold reminder (M3-M7).
        scope.launch { AppDeepLinkInbox.pendingHold.filterNotNull().collect { state.select(AppTab.Home) } }
        // And a tapped booking push (M6-M1): its details open in Home's stack.
        scope.launch { AppDeepLinkInbox.pendingBooking.filterNotNull().collect { state.select(AppTab.Home) } }
        // And a tapped `guide_assignment` push (MG-M2): guide mode's Assignments open in Home's stack.
        scope.launch { AppDeepLinkInbox.pendingAssignment.filterNotNull().collect { state.select(AppTab.Home) } }
        // And a tapped push about a date with too few bookings (ML-M1).
        scope.launch { AppDeepLinkInbox.pendingPage.filterNotNull().collect { state.select(AppTab.Home) } }
    }

    /**
     * Gives [controller] the app language's layout direction as its UIKit trait (M3-M12), now and on each
     * switch. Compose Multiplatform puts its back swipe on the leading edge of the UIKit direction, not of
     * the app's: SwiftUI hosts every tab left to right (ContentView keeps it out of SwiftUI's mirroring),
     * so without this the Arabic app took Back from the left edge, while its pages leave to the left. The
     * trait changes no Compose layout: SeeroTheme sets the direction from the language.
     *
     * Compose Multiplatform 1.10 read the direction only when the tab appeared, so a switch reached the
     * tab it was made in the next time that tab was shown. Whether 1.12 follows the trait change at once
     * is not yet checked on a device (M3-M10); the trait is set either way.
     */
    fun followLanguage(controller: UIViewController) {
        val languages: AppLanguageState = KoinPlatform.getKoin().get()
        // At once, before the tab first appears (launching would land a run-loop pass later); then every
        // value, the first included: the stored language may land between the two, and a second set of
        // the same direction is harmless.
        controller.applyDirection(languages.language.value)
        scope.launch { languages.language.collect { controller.applyDirection(it) } }
    }

    private fun UIViewController.applyDirection(language: AppLanguage) {
        traitOverrides.setLayoutDirection(
            if (language.isRtl) UITraitEnvironmentLayoutDirectionRightToLeft else UITraitEnvironmentLayoutDirectionLeftToRight,
        )
    }

    fun showContent(content: IosBarContent) {
        if (shownContent == content) return
        shownContent = content
        bar?.showContent(
            languageTag = content.language.tag,
            rightToLeft = content.language.isRtl,
            titles = content.titles,
            spokenLabels = content.spokenLabels,
            badges = content.badges.map { it.orEmpty() },
            selectedTint = content.selectedTint.toUIColor(),
            unselectedTint = content.unselectedTint.toUIColor(),
        )
    }

    private fun Color.toUIColor(): UIColor =
        UIColor(red = red.toDouble(), green = green.toDouble(), blue = blue.toDouble(), alpha = alpha.toDouble())
}

/** The build's version name, as Profile's About shows it (Android's comes from BuildConfig). */
private fun appVersion(): String = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: ""

/** [name] in the app's Caches directory (MO-M3: the photos' disk cache). */
@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
private fun cachesPath(name: String): String {
    val caches: NSURL? =
        NSFileManager.defaultManager.URLForDirectory(
            directory = NSCachesDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
        )
    return requireNotNull(caches).path + "/" + name
}

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
private fun documentsPath(fileName: String): String {
    val documentDirectory: NSURL? =
        NSFileManager.defaultManager.URLForDirectory(
            directory = NSDocumentDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = false,
            error = null,
        )
    return requireNotNull(documentDirectory).path + "/" + fileName
}
