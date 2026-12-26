package eg.seero.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import eg.seero.core.catalog.presentation.media.MediaViewerHost
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroSharedTransitions
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.reducedMotion
import eg.seero.core.localization.currentAppLanguage
import eg.seero.deeplink.AppDeepLinkInbox
import eg.seero.deeplink.BookingLinkResolver
import eg.seero.deeplink.BookingLinkTarget
import eg.seero.deeplink.DeepLinkDestinations
import eg.seero.deeplink.DeepLinkInbox
import eg.seero.deeplink.DeepLinkParser
import eg.seero.deeplink.PushPage
import eg.seero.deeplink.TripLinkPlacement
import eg.seero.deeplink.WebPageOpener
import eg.seero.deeplink.tripLinkPlacement
import eg.seero.di.AppLanguageState
import eg.seero.feature.auth.navigation.DeleteAccountSheetSlot
import eg.seero.feature.auth.navigation.MissingProfileAsk
import eg.seero.feature.auth.navigation.SignInButtonsSlot
import eg.seero.feature.auth.navigation.navigateToSignIn
import eg.seero.feature.auth.navigation.signInScreen
import eg.seero.feature.booking.navigation.ContinueBookingSlot
import eg.seero.feature.booking.navigation.bookingConfirmedScreen
import eg.seero.feature.booking.navigation.bookingScreen
import eg.seero.feature.booking.navigation.dateChoiceScreen
import eg.seero.feature.booking.navigation.hasBookingInProgress
import eg.seero.feature.booking.navigation.holdScreen
import eg.seero.feature.booking.navigation.navigateToBooking
import eg.seero.feature.booking.navigation.navigateToBookingByRef
import eg.seero.feature.booking.navigation.navigateToBookingDetails
import eg.seero.feature.booking.navigation.navigateToDateChoice
import eg.seero.feature.booking.navigation.navigateToHold
import eg.seero.feature.booking.navigation.navigateToHoldByRef
import eg.seero.feature.booking.navigation.navigateToPaidBooking
import eg.seero.feature.booking.navigation.openBookingFromChoice
import eg.seero.feature.booking.navigation.openHeldSeats
import eg.seero.feature.booking.navigation.openHoldScreen
import eg.seero.feature.booking.navigation.returnToDateSelection
import eg.seero.feature.guide.navigation.guideApplyScreen
import eg.seero.feature.guide.navigation.guideAssignmentsScreen
import eg.seero.feature.guide.navigation.guideDaysScreen
import eg.seero.feature.guide.navigation.guideDepartureScreen
import eg.seero.feature.guide.navigation.guideEarningsScreen
import eg.seero.feature.guide.navigation.guideFormScreen
import eg.seero.feature.guide.navigation.guideIdCheckScreen
import eg.seero.feature.guide.navigation.guidePayoutScreen
import eg.seero.feature.guide.navigation.guideScanScreen
import eg.seero.feature.guide.navigation.guideScreen
import eg.seero.feature.guide.navigation.leaveGuideMode
import eg.seero.feature.guide.navigation.navigateToGuide
import eg.seero.feature.guide.navigation.navigateToGuideApply
import eg.seero.feature.guide.navigation.navigateToGuideAssignments
import eg.seero.feature.guide.navigation.navigateToGuideDays
import eg.seero.feature.guide.navigation.navigateToGuideDeparture
import eg.seero.feature.guide.navigation.navigateToGuideEarnings
import eg.seero.feature.guide.navigation.navigateToGuideForm
import eg.seero.feature.guide.navigation.navigateToGuideIdCheck
import eg.seero.feature.guide.navigation.navigateToGuideIdCheckFromApply
import eg.seero.feature.guide.navigation.navigateToGuidePayout
import eg.seero.feature.guide.navigation.navigateToGuideScan
import eg.seero.feature.guide.navigation.popToGuide
import eg.seero.feature.home.navigation.HomeAction
import eg.seero.feature.home.navigation.TripListRoute
import eg.seero.feature.home.navigation.navigateToTripList
import eg.seero.feature.home.navigation.tripListScreen
import eg.seero.feature.host.navigation.HostProfileRoute
import eg.seero.feature.host.navigation.HostsTabRoute
import eg.seero.feature.host.navigation.hostProfileScreen
import eg.seero.feature.host.navigation.hostsScreen
import eg.seero.feature.host.navigation.navigateToHostProfile
import eg.seero.feature.host.navigation.navigateToHosts
import eg.seero.feature.hostworkspace.navigation.hostDepartureScreen
import eg.seero.feature.hostworkspace.navigation.hostGuidesScreen
import eg.seero.feature.hostworkspace.navigation.hostModeScreen
import eg.seero.feature.hostworkspace.navigation.hostScanScreen
import eg.seero.feature.hostworkspace.navigation.navigateToHostDate
import eg.seero.feature.hostworkspace.navigation.navigateToHostDeparture
import eg.seero.feature.hostworkspace.navigation.navigateToHostGuides
import eg.seero.feature.hostworkspace.navigation.navigateToHostMode
import eg.seero.feature.hostworkspace.navigation.navigateToHostScan
import eg.seero.feature.hostworkspace.navigation.popToHostMode
import eg.seero.feature.map.navigation.TripMapRoute
import eg.seero.feature.map.navigation.tripMapScreen
import eg.seero.feature.mytrips.navigation.MyTripsRoute
import eg.seero.feature.mytrips.navigation.UpcomingTrips
import eg.seero.feature.mytrips.navigation.myTripsScreen
import eg.seero.feature.notifications.navigation.PushPromptReason
import eg.seero.feature.notifications.navigation.PushPromptSlot
import eg.seero.feature.notifications.navigation.UnreadAlerts
import eg.seero.feature.notifications.navigation.navigateToNotifications
import eg.seero.feature.notifications.navigation.notificationsScreen
import eg.seero.feature.reviews.navigation.navigateToReviews
import eg.seero.feature.reviews.navigation.navigateToWriteReview
import eg.seero.feature.reviews.navigation.reviewsScreen
import eg.seero.feature.reviews.navigation.writeReviewScreen
import eg.seero.feature.search.navigation.SearchTripsRoute
import eg.seero.feature.search.navigation.navigateToSearchTrips
import eg.seero.feature.search.navigation.searchTripsScreen
import eg.seero.feature.settings.navigation.ProfileRoute
import eg.seero.feature.settings.navigation.editPersonalInfoScreen
import eg.seero.feature.settings.navigation.navigateToEditPersonalInfo
import eg.seero.feature.settings.navigation.navigateToPublicProfileSettings
import eg.seero.feature.settings.navigation.navigateToTravellerProfile
import eg.seero.feature.settings.navigation.profileScreen
import eg.seero.feature.settings.navigation.publicProfileSettingsScreen
import eg.seero.feature.settings.navigation.travellerProfileScreen
import eg.seero.feature.splash.navigation.SplashRoute
import eg.seero.feature.splash.navigation.splashScreen
import eg.seero.feature.tripdetails.navigation.TripDetailRoute
import eg.seero.feature.tripdetails.navigation.navigateToTripDetail
import eg.seero.feature.tripdetails.navigation.tripDetailScreen
import eg.seero.feature.triplisting.navigation.CollectionRoute
import eg.seero.feature.triplisting.navigation.categoryTripsScreen
import eg.seero.feature.triplisting.navigation.collectionScreen
import eg.seero.feature.triplisting.navigation.likedTripsScreen
import eg.seero.feature.triplisting.navigation.navigateToCategoryTrips
import eg.seero.feature.triplisting.navigation.navigateToCollection
import eg.seero.feature.triplisting.navigation.navigateToLikedTrips
import eg.seero.feature.triplisting.navigation.navigateToSectionTrips
import eg.seero.feature.triplisting.navigation.sectionTripsScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * One tab's NavHost (M4-M8): the whole graph, in one place, started at [tab]'s root.
 *
 * Each feature publishes its destinations (`xScreen`) and entry points (`navigateToX`) from its own
 * `navigation` package; this is where they are joined up, so a feature never has to know what comes
 * after it. Screens stay `internal` to their feature.
 *
 * Every tab has the same graph and its own NavController, so each keeps its own back stack: a trip
 * opened from the map stays in the Map tab while Home keeps its scroll. Only the start differs: Home
 * (after splash, once per process), the map, the hosts directory (MV-M1), My trips, Profile (M3-M0b; Alerts left
 * the bar in M3-M6a). Android composes the selected tab's NavHost under its Compose bar ([AppTabs]); iOS hosts
 * one per tab, each in its own Compose root under SwiftUI's `TabView`, fed by `IosTabs`. Search is no
 * tab since M3-M0b: it is pushed in the tab that opened it (Home's field, the Map header), bar hidden, and reopens on the last search.
 *
 * The NavHost reports to [tabs] whether its root is on top, which is what shows or hides the bar, and
 * takes re-taps of its tab from it: off the root, back to the root; on it, back to the top.
 *
 * Deep links (App Links, Universal Links) open in the Home tab's stack only (the inbox is one per
 * process, so a single tab must take them): they arrive in [AppDeepLinkInbox], the app switches to
 * Home, and this NavHost opens them once splash has handed over to Home.
 */
@Composable
internal fun AppNavHost(
    tab: AppTab,
    tabs: AppTabsState,
    appVersion: String,
    navController: NavHostController = rememberNavController(),
) {
    // Read by the screen transitions when they start, so a reduce-motion change applies at once (M4-M6).
    val reduced by rememberUpdatedState(SeeroTheme.reducedMotion)
    val reducedMotion = remember { { reduced } }

    // Whether a back swipe is driving the pop under way, and from which edge (M3-M12): the destinations'
    // dim asks (navigation 2.10 hands the NavHost's swipe transitions the edge itself, AppScreenTransitions).
    // Read from the dispatcher's state when a transition starts, never in composition.
    val navigationEvents = LocalNavigationEventDispatcherOwner.current?.navigationEventDispatcher
    val backSwipe = remember(navigationEvents) { { navigationEvents.backSwipe() } }
    val transitions = remember(backSwipe) { AppScreenTransitions(reducedMotion, backSwipe) }

    // The bell's count (M3-M6): one per app, which the notifications page keeps up with each change.
    val unreadAlerts: UnreadAlerts = koinInject()
    // My trips' badge (MV-M15): read again once a booking is paid.
    val upcomingTrips: UpcomingTrips = koinInject()
    // Checkout's ask for a signed-in account's missing name or phone (GAP-M4): feature:auth's sheet over feature:booking.
    val missingProfile: MissingProfileAsk = koinInject()

    // Splash runs once per process; a NavHost rebuilt later (a language switch) starts on Home itself.
    val start: Any = remember(tab) { tab.startRoute(splashDone = tabs.splashDone) }

    val entry by navController.currentBackStackEntryAsState()
    val languages: AppLanguageState = koinInject()
    // The language this NavHost is built in: ProvideAppLanguage keys its content on it, so a switch rebuilds the NavHost.
    val builtIn = currentAppLanguage
    // The bar shows on this tab's root only. No dialog destinations since M3-M0b (sheets instead of dialogs): the bar
    // follows the top entry. This NavHost is the only writer of its tab's flag, and it reports every change of its back
    // stack, in order (MV-M8: a flag written from outside as well, and reported here only when it changed, could be left
    // saying "root" under a trip page).
    LaunchedEffect(navController, tabs) { tabs.followBackStack(tab, navController.atRootOf(tab), builtIn) }

    // Re-taps of this tab reach the root's screen through a conflated channel, which holds a signal until
    // the screen collects it (a first visit).
    val scrollToTop = remember { Channel<Unit>(Channel.CONFLATED) }
    val scrollRequests = remember { scrollToTop.receiveAsFlow() }
    LaunchedEffect(navController, tabs) {
        tabs.reselected.filter { it == tab }.collect {
            when (AppTabsState.reselectAction(atRoot = navController.isAt(tab))) {
                AppTabsState.ReselectAction.PopToRoot -> navController.popBackStack(tab.rootRoute, inclusive = false)
                AppTabsState.ReselectAction.ScrollToTop -> scrollToTop.trySend(Unit)
            }
        }
    }

    // Opens the pending deep link (Home tab only). It waits while splash is showing, because splash
    // replaces itself with Home when it finishes and a linked trip must land on top of Home. A link
    // whose `?lang=` differs from the app's switches the language first and is opened by the NavHost
    // that switch rebuilds (DeepLinkInbox.dispatch). Inline rather than a helper composable: :composeApp
    // holds no composable besides the app roots, the tab host and the NavHost.
    if (tab == AppTab.Home) {
        val inbox: DeepLinkInbox = AppDeepLinkInbox
        val parser: DeepLinkParser = koinInject()
        val pendingLink by inbox.pending.collectAsStateWithLifecycle()
        val pastSplash = entry?.destination?.let { !it.hasRoute<SplashRoute>() } ?: false
        // A booking link's lookup (MDL-M2) runs in the NavHost's scope: it is dropped with the NavHost (a language switch).
        val linkScope = rememberCoroutineScope()
        val bookingLinks: BookingLinkResolver = koinInject()
        val webPages: WebPageOpener = koinInject()
        val destinations =
            remember(navController, languages, linkScope, bookingLinks, webPages) {
                NavControllerDeepLinkDestinations(navController, languages, linkScope, bookingLinks, webPages)
            }
        LaunchedEffect(pendingLink, pastSplash) {
            if (pastSplash) inbox.dispatch(parser, destinations)
        }
        // A tapped hold reminder (M3-M7): that hold's seats, on top of what is open (or back to them if they are).
        val pendingHold by inbox.pendingHold.collectAsStateWithLifecycle()
        LaunchedEffect(pendingHold, pastSplash) {
            if (pastSplash) inbox.takeHold()?.let(navController::navigateToHoldByRef)
        }
        // A tapped booking push (M6-M1: cancelled, changed, a host's message): its details, read again by reference.
        val pendingBooking by inbox.pendingBooking.collectAsStateWithLifecycle()
        LaunchedEffect(pendingBooking, pastSplash) {
            if (pastSplash) inbox.takeBooking()?.let(navController::navigateToBookingByRef)
        }
        // A tapped `guide_assignment` push (MG-M2): guide mode's Assignments, on that request.
        val pendingAssignment by inbox.pendingAssignment.collectAsStateWithLifecycle()
        LaunchedEffect(pendingAssignment, pastSplash) {
            if (pastSplash) inbox.takeAssignment()?.let { navController.navigateToGuideAssignments(it) }
        }
        // A tapped push about a date with too few bookings (ML-M1): the traveller's choice, the host's date, or the
        // guide's assignments.
        val pendingPage by inbox.pendingPage.collectAsStateWithLifecycle()
        LaunchedEffect(pendingPage, pastSplash) {
            if (pastSplash) inbox.takePage()?.let(navController::openPushPage)
        }
    }

    // Shared elements (M4-M6): a Home chip or row title morphs into the page it opens.
    SeeroSharedTransitions(backSwipe = backSwipe) {
        // The full-screen photo and video viewer (MV-M3) floats over every screen of this stack, inside the shared
        // transitions so a photo can fly between its thumbnail and the viewer. While it is open this tab shows no bar
        // (and, on iOS, no status bar or home indicator): the tab's own state, not one flag for every tab (MV-M8).
        MediaViewerHost(onOpenChange = { open -> tabs.reportViewerOpen(tab, open) }) {
            // One screen transition for every push and pop, in the platform's style (AppScreenTransitions).
            AppScreenNavHost(navController = navController, startDestination = start, transitions = transitions) {
                splashScreen(
                    onReady = {
                        tabs.markSplashDone()
                        navController.navigateToTripList {
                            // Splash must not be reachable with the back button.
                            popUpTo<SplashRoute> { inclusive = true }
                        }
                    },
                )

                tripListScreen(
                    onTripClick = navController::navigateToTripDetail,
                    // A live seat hold (survives a restart) sits at the top of Home; tap → the held seats.
                    header = { gap -> ContinueBookingSlot(onOpen = { navController.navigateToHold(it) }, modifier = gap) },
                    onHomeAction = { action ->
                        when (action) {
                            // A "leaving soon" card names its date (MH-M1): the trip page opens on it if still listed.
                            is HomeAction.OpenTrip -> navController.navigateToTripDetail(TripDetailRoute(action.slug, action.date))
                            // A category chip, a `category` banner, or a category row's "See all" (M4-M1b).
                            is HomeAction.OpenCategory -> navController.navigateToCategoryTrips(action.key, action.title, action.sharedKey)
                            // Any other row's "See all": that row's whole list.
                            is HomeAction.OpenSection ->
                                navController.navigateToSectionTrips(
                                    action.sectionId,
                                    action.title,
                                    action.sharedKey,
                                )
                            // A host card (MH-M1): the host's public page, its header drawn from the card at once.
                            is HomeAction.OpenHost -> navController.navigateToHostProfile(action.slug, action.name, action.avatar)
                            // A hosts row's "See all" (MV-M1): the hosts directory in Home's stack, top rated first.
                            HomeAction.OpenHosts -> navController.navigateToHosts()
                            // A review card's author name (MP-M2): their profile page in Home's stack (MP-M3: "private" without an id).
                            is HomeAction.OpenTraveller -> navController.navigateToTravellerProfile(action.publicId)
                            // A `collection` banner or a collection row's "See all" (MC-M1): the campaign's page.
                            is HomeAction.OpenCollection -> navController.navigateToCollection(action.slug, action.title, action.sharedKey)
                        }
                    },
                    // Search opens full screen in this tab (M3-M0b); the map is a tab (M4-M8), which the pill switches to.
                    onSearch = { navController.navigateToSearchTrips() },
                    onMap = { tabs.select(AppTab.Map) },
                    // The bell (M3-M6a; the Alerts tab before) pushes the notifications page over Home, bar
                    // hidden; Back comes back to Home. Its badge is the inbox's unread count (M3-M6).
                    onAlerts = navController::navigateToNotifications,
                    unreadAlerts = unreadAlerts.count,
                    scrollToTop = scrollRequests,
                    // A guest's tap on a heart (MP-M1): the sign-in sheet, in this tab.
                    onSignIn = { navController.navigateToSignIn() },
                )

                // The Map tab's root: no Back; its "List" is Home, its search button the full-screen search.
                tripMapScreen(
                    onBack = null,
                    onList = { tabs.select(AppTab.Home) },
                    onSearch = { navController.navigateToSearchTrips() },
                    onTripClick = navController::navigateToTripDetail,
                )

                // Search (M3-M0b: no longer a tab), pushed from Home's field or the Map header; the field takes
                // the focus as it opens.
                searchTripsScreen(
                    onBack = { navController.popBackStack() },
                    onTripClick = navController::navigateToTripDetail,
                    // MV-M1: a matching host opens their page; "See all hosts" the directory with the same text.
                    onHostClick = { host -> navController.navigateToHostProfile(host.slug, host.name, host.avatar) },
                    onSeeAllHosts = { q -> navController.navigateToHosts(q = q) },
                    onSignIn = { navController.navigateToSignIn() },
                )

                // The hosts directory (MV-M1): the Hosts tab's root, and pushed from Home's hosts "See all" and
                // search's "See all hosts". A host opens their page on top, so Back returns to the list with its filters.
                hostsScreen(
                    onBack = { navController.popBackStack() },
                    onHostClick = { slug, name, avatar -> navController.navigateToHostProfile(slug, name, avatar) },
                    scrollToTop = scrollRequests,
                )

                // The Profile tab's root (M3-M0b; Settings before): feature:auth's sign-in buttons when signed
                // out, and its delete-account dialog.
                profileScreen(
                    appVersion = appVersion,
                    signInButtons = { modifier -> SignInButtonsSlot(modifier) },
                    onEditPersonalInfo = navController::navigateToEditPersonalInfo,
                    deleteAccountSheet = { onDismiss -> DeleteAccountSheetSlot(onDismiss) },
                    scrollToTop = scrollRequests,
                    // Liked trips (MP-M1, feature:trip-listing's page), in this tab's stack, bar hidden.
                    onLikedTrips = navController::navigateToLikedTrips,
                    // Account → Public profile (MP-M2), in this tab's stack, bar hidden.
                    onPublicProfile = navController::navigateToPublicProfileSettings,
                    // Host mode (M5-M1): pushed in this tab's stack, so the traveller's bar hides under host mode's own.
                    onHostMode = navController::navigateToHostMode,
                    // Work as a trip guide (MG-M1): in this tab's stack, bar hidden.
                    onGuide = navController::navigateToGuide,
                )
                guideScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = navController::navigateToGuideForm,
                    onDays = navController::navigateToGuideDays,
                    onAssignments = { navController.navigateToGuideAssignments() },
                    onApply = navController::navigateToGuideApply,
                    onEarnings = navController::navigateToGuideEarnings,
                    onPayout = navController::navigateToGuidePayout,
                )
                // Guide mode (MG-M2): Assignments over the guide page (or over Home, from a tapped `guide_assignment`
                // push), an accepted date over it, and its scanner on top. A sign-out leaves all three.
                guideAssignmentsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenDeparture = navController::navigateToGuideDeparture,
                    onSignedOut = navController::leaveGuideMode,
                    // MGP-M1: accepting a request Seero pays needs payout details first; back here to accept again.
                    onPayoutDetails = navController::navigateToGuidePayout,
                )
                guideDepartureScreen(
                    onBack = { navController.popBackStack() },
                    onScan = navController::navigateToGuideScan,
                    onSignedOut = navController::leaveGuideMode,
                )
                guideScanScreen(
                    onBack = { navController.popBackStack() },
                    onSignedOut = navController::leaveGuideMode,
                )
                guideFormScreen(onBack = { navController.popBackStack() }, onDone = { navController.popToGuide() })
                guideDaysScreen(onBack = { navController.popBackStack() }, onDone = { navController.popToGuide() })
                // Seero guides (MGP-M1): the application, the payout details and the earnings, over the guide page.
                guideApplyScreen(
                    onBack = { navController.popBackStack() },
                    onDone = { navController.popToGuide() },
                    onPayout = navController::navigateToGuidePayout,
                    onSignedOut = navController::leaveGuideMode,
                    // MGV-M1: the ID photos, from the application's card or straight after a first send.
                    onIdCheck = navController::navigateToGuideIdCheck,
                    onDoneToIdCheck = navController::navigateToGuideIdCheckFromApply,
                )
                guideIdCheckScreen(
                    onBack = { navController.popBackStack() },
                    onDone = { navController.popBackStack() },
                    onSignedOut = navController::leaveGuideMode,
                )
                guidePayoutScreen(onBack = { navController.popBackStack() }, onSignedOut = navController::leaveGuideMode)
                guideEarningsScreen(onBack = { navController.popBackStack() }, onSignedOut = navController::leaveGuideMode)

                // Host mode (M5-M1): its sign-in or its shell (Departures · Profile), and a date's manifest on top. Its
                // session and client are its own (core:network's HostSession): the traveller stays signed in throughout.
                hostModeScreen(
                    onExit = { navController.popBackStack() },
                    onOpenDeparture = navController::navigateToHostDeparture,
                )
                hostDepartureScreen(
                    onBack = { navController.popBackStack() },
                    onSignedOut = navController::popToHostMode,
                    onScan = navController::navigateToHostScan,
                    onGuides = navController::navigateToHostGuides,
                )
                // M5-M5: scanning tickets on that date, over its manifest (read again on the way back).
                hostScanScreen(
                    onBack = { navController.popBackStack() },
                    onSignedOut = navController::popToHostMode,
                )
                // HG-M1: the date's guides, over its manifest.
                hostGuidesScreen(
                    onBack = { navController.popBackStack() },
                    onSignedOut = navController::popToHostMode,
                )

                // Account → Public profile (MP-M2): "View my public profile" opens the same page a reviewer's name opens.
                publicProfileSettingsScreen(
                    onBack = { navController.popBackStack() },
                    onViewProfile = navController::navigateToTravellerProfile,
                )

                // A traveller's public profile (MP-M2): from any reviewer's name (MP-M3: a private one shows "This account is
                // private" without a request), or from the account's own settings.
                travellerProfileScreen(
                    onBack = { navController.popBackStack() },
                    onTripClick = navController::navigateToTripDetail,
                )

                editPersonalInfoScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )

                // The notifications page (M3-M6; pushed from Home's bell since M3-M6a): a tap opens the item's page on top,
                // so Back returns to the list. My reviews (M3-M4) is not built yet: a review's item only reads.
                notificationsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenTrip = {
                        slug,
                        date,
                        placeOpened,
                        ->
                        navController.navigateToTripDetail(TripDetailRoute(slug, date, placeOpened))
                    },
                    onOpenBooking = navController::navigateToBookingByRef,
                    // ML-M1: a question to the traveller, and a host's notice about one of their dates.
                    onOpenDateChoice = navController::navigateToDateChoice,
                    onOpenHostDate = navController::navigateToHostDate,
                )

                // The My trips tab's root (M3-M0): signed out it offers the sign-in sheet; a booking row opens the booking's
                // details (MV-M6, feature:booking) on top, a waiting-list row its trip, a finished booking's "Rate your trip"
                // the review page (M3-M4, feature:reviews), all in this tab's stack, bar hidden.
                myTripsScreen(
                    onSignIn = navController::navigateToSignIn,
                    onTripClick = navController::navigateToTripDetail,
                    onBookingClick = navController::navigateToBookingDetails,
                    onRateTrip = { ref, title -> navController.navigateToWriteReview(ref, title) },
                    scrollToTop = scrollRequests,
                )

                // The review page (M3-M4): back returns to the page under it. "Done" (sent) returns to My trips, which
                // reads its bookings again and shows the review's status: also from a booking's details (MV-M6, the
                // user's choice), which read their booking again whenever they are back in front (MV-M13).
                writeReviewScreen(
                    onBack = { navController.popBackStack() },
                    onDone = navController::popToMyTripsOrBack,
                )

                // The sign-in sheet, pushed in whichever tab asked (bar hidden); closing or finishing goes back
                // there, which reads the new session itself.
                signInScreen(
                    onDone = { navController.popBackStack() },
                    onClose = { navController.popBackStack() },
                )

                categoryTripsScreen(
                    onBack = { navController.popBackStack() },
                    onTripClick = navController::navigateToTripDetail,
                    onSignIn = { navController.navigateToSignIn() },
                )

                sectionTripsScreen(
                    onBack = { navController.popBackStack() },
                    onTripClick = navController::navigateToTripDetail,
                    onSignIn = { navController.navigateToSignIn() },
                )

                // A campaign's page (MC-M1), in Home's stack: from a banner, a row's "See all" or the link /c/{slug}. Ended,
                // its "Back to Home" returns to this tab's root (Home: campaigns open nowhere else), unless a booking is under
                // way below it (leaveEndedCampaign).
                collectionScreen(
                    onBack = { navController.popBackStack() },
                    onHome = {
                        if (navController.leaveEndedCampaign(tab) && tab != AppTab.Home) tabs.select(AppTab.Home)
                    },
                    // MPC-M1: the campaign link's code rides to the trip page, and from there to the hold.
                    onTripClick = { slug, promoCode -> navController.navigateToTripDetail(TripDetailRoute(slug, promoCode = promoCode)) },
                    onSignIn = { navController.navigateToSignIn() },
                )

                // Account → Liked trips (MP-M1): a card opens its trip on top; signed out, the sign-in sheet.
                likedTripsScreen(
                    onBack = { navController.popBackStack() },
                    onTripClick = navController::navigateToTripDetail,
                    onSignIn = { navController.navigateToSignIn() },
                )

                tripDetailScreen(
                    onBack = { navController.popBackStack() },
                    onContinue = navController::navigateToBooking,
                    // The host card opens the host's page (M4-M10), in this tab's stack, bar hidden.
                    onHostClick = { host -> navController.navigateToHostProfile(host.slug, host.name, host.avatar) },
                    // "See all reviews" (M4-M11), in this tab's stack, bar hidden.
                    onSeeAllReviews = { slug, title -> navController.navigateToReviews(trip = slug, title = title) },
                    // Right after a waiting-list join (M3-M5): feature:notifications' push pre-prompt.
                    pushPrompt = { onDone -> PushPromptSlot(onDone) },
                    // A guest's tap on the heart (MP-M1).
                    onSignIn = { navController.navigateToSignIn() },
                    // A reviewer's name (MP-M2, only when their profile is public): their profile, in this tab's stack.
                    onTravellerClick = navController::navigateToTravellerProfile,
                )

                hostProfileScreen(
                    onBack = { navController.popBackStack() },
                    onTripClick = navController::navigateToTripDetail,
                    onSeeAllReviews = { host, name -> navController.navigateToReviews(host = host, title = name) },
                    onSignIn = { navController.navigateToSignIn() },
                    onTravellerClick = navController::navigateToTravellerProfile,
                )

                reviewsScreen(
                    onBack = { navController.popBackStack() },
                    onTravellerClick = navController::navigateToTravellerProfile,
                )

                bookingScreen(
                    onBack = { navController.popBackStack() },
                    onHeld = navController::navigateToHold,
                )

                // Released or run out: back to date + party under it, which re-reads its dates. A hold just placed offers
                // feature:notifications' pre-prompt (M3-M7): the "about to expire" reminder needs the permission. Paying
                // (M3-M1) asks feature:auth's sign-in sheet over it when signed out, and hands over to the booking once paid.
                holdScreen(
                    onEnded = navController::returnToDateSelection,
                    onPaid = { ref ->
                        // Paid means CONFIRMED (HoldViewModel): one more trip ahead for My trips' badge (MV-M15).
                        upcomingTrips.refresh()
                        navController.navigateToPaidBooking(ref)
                    },
                    // GAP-M1: the booking's contact goes with it, so a first sign-in's profile sheet does not ask again.
                    onSignIn = { name, phone -> navController.navigateToSignIn(contactName = name, contactPhone = phone) },
                    // GAP-M4: signed in without a name or phone, "One more step" over checkout, prefilled the same way.
                    onAskProfile = missingProfile::ask,
                    reminderPrompt = { onDone -> PushPromptSlot(onDone = onDone, reason = PushPromptReason.HoldReminder) },
                )

                // A tapped hold reminder (M3-M7): the hold read again, then its seats in its place; over → back, where the
                // app says the seats were released.
                openHoldScreen(
                    onOpen = navController::openHeldSeats,
                    onEnded = { navController.popBackStack() },
                    onBack = { navController.popBackStack() },
                )

                // The booking's ticket. After paying, "Trips" goes back to the root of the tab the booking was made in.
                // As a booking's details (MV-M6: a My trips row, a notification) it opens the trip's page and, when the
                // booking may be rated (its own `canReview`, MV-M13), the review page, on top; Back returns to where it
                // was opened.
                bookingConfirmedScreen(
                    // GAP-M2: "My trips" after paying leaves the booking flow (this tab back to its root) and shows the
                    // My trips tab, which reads its bookings again on coming forward, so the new one is there.
                    onDone = {
                        navController.popToRoot(tab)
                        tabs.select(AppTab.MyTrips)
                    },
                    onBack = { navController.popBackStack() },
                    onViewTrip = navController::navigateToTripDetail,
                    onRateTrip = { ref, title -> navController.navigateToWriteReview(ref, title) },
                    onAnswerChoice = navController::navigateToDateChoice,
                )

                // ML-M1: too few booked the date, so its traveller moves or cancels; settled, the booking as it is now.
                dateChoiceScreen(
                    onBack = { navController.popBackStack() },
                    onOpenBooking = navController::openBookingFromChoice,
                    onSignIn = { navController.navigateToSignIn() },
                )
            }
        }
    }
}

/** Home starts on splash until splash has run once in this process. */
internal fun AppTab.startRoute(splashDone: Boolean): Any = if (this == AppTab.Home && !splashDone) SplashRoute else rootRoute

/**
 * The route at the bottom of [this] tab's stack once splash is over. Internal, with [isRoot],
 * [isAt] and [popToRoot], for AppNavHostRootsTest (M4-M8 review #6).
 */
internal val AppTab.rootRoute: Any
    get() =
        when (this) {
            AppTab.Home -> TripListRoute
            AppTab.Map -> TripMapRoute
            AppTab.Hosts -> HostsTabRoute
            AppTab.MyTrips -> MyTripsRoute
            AppTab.Profile -> ProfileRoute
        }

/** Whether [destination] is [this] tab's root: the bar shows there only. */
internal fun AppTab.isRoot(destination: NavDestination): Boolean =
    when (this) {
        AppTab.Home -> destination.hasRoute<TripListRoute>()
        AppTab.Map -> destination.hasRoute<TripMapRoute>()
        AppTab.Hosts -> destination.hasRoute<HostsTabRoute>()
        AppTab.MyTrips -> destination.hasRoute<MyTripsRoute>()
        AppTab.Profile -> destination.hasRoute<ProfileRoute>()
    }

/** Whether [tab]'s root is on top of this NavController's stack, at each change of the top entry (MV-M8). */
internal fun NavController.atRootOf(tab: AppTab): Flow<Boolean> = currentBackStackEntryFlow.map { tab.isRoot(it.destination) }

internal fun NavController.isAt(tab: AppTab): Boolean = currentBackStackEntry?.destination?.let { tab.isRoot(it) } == true

/** Back to [tab]'s root; if it is not on the stack (it always is after splash), start the tab over at it. */
internal fun NavController.popToRoot(tab: AppTab) {
    if (!popBackStack(tab.rootRoute, inclusive = false) && !isAt(tab)) {
        navigate(tab.rootRoute) { popUpTo(graph.id) { inclusive = true } }
    }
}

/**
 * A sent review's "Done" (M3-M4, MV-M6): back to My trips when it is under the review page (it always is today: "Rate
 * your trip" is on My trips and on a booking's details opened from it), popping the details too; else one step back.
 * Internal for AppNavHostRootsTest.
 */
internal fun NavController.popToMyTripsOrBack() {
    if (!popBackStack(MyTripsRoute, inclusive = false)) popBackStack()
}

/**
 * The same trip link already on top (iOS may hand one over twice): it is not pushed again. Compared by the route's
 * arguments, not single-top: a push for another date of the trip on top must open on that date (M3-M5). Internal for
 * AppNavHostRootsTest (M3-M5 review #5).
 */
internal fun NavController.isShowing(route: TripDetailRoute): Boolean {
    val top = currentBackStackEntry ?: return false
    return top.destination.hasRoute<TripDetailRoute>() && top.toRoute<TripDetailRoute>() == route
}

/**
 * An ended campaign's "Back to Home" (MC-M1 review #1). A booking under way (date + party, or held seats) stays: a
 * campaign link opened over it ([tripLinkPlacement] `OnTop`) must not drop the hold, so only the campaign goes and the
 * booking is back in front. Otherwise back to [tab]'s root. True when it went to the root; a call with the campaign no
 * longer on top does nothing. Internal for
 * AppNavHostRootsTest.
 */
internal fun NavController.leaveEndedCampaign(tab: AppTab): Boolean {
    // Only from the campaign itself: a second tap, or one during the exit transition, would otherwise pop whatever is
    // on top by then, the hold included (review #8).
    if (currentBackStackEntry?.destination?.hasRoute<CollectionRoute>() != true) return false
    if (hasBookingInProgress()) {
        popBackStack()
        return false
    }
    popToRoot(tab)
    return true
}

/** The same campaign link already on top (iOS may hand one over twice): not pushed again. Internal for AppNavHostRootsTest. */
internal fun NavController.isShowingCollection(
    slug: String,
    promoCode: String? = null,
): Boolean {
    val top = currentBackStackEntry ?: return false
    if (!top.destination.hasRoute<CollectionRoute>()) return false
    // MPC-M1: the same campaign with another code is a new link: its code must reach the trips opened from it.
    val shown = top.toRoute<CollectionRoute>()
    return shown.slug == slug && shown.promoCode == promoCode
}

/** The page of a tapped push about a date with too few bookings (ML-M1), on top of what is open. */
internal fun NavController.openPushPage(page: PushPage) =
    when (page) {
        is PushPage.DateChoice -> navigateToDateChoice(page.ref)
        is PushPage.HostDate -> navigateToHostDate(page.departureId)
        PushPage.GuideAssignments -> navigateToGuideAssignments()
    }

/** The same host's page already on top (iOS may hand a link over twice): not pushed again (MDL-M2). */
internal fun NavController.isShowingHost(slug: String): Boolean {
    val top = currentBackStackEntry ?: return false
    return top.destination.hasRoute<HostProfileRoute>() && top.toRoute<HostProfileRoute>().slug == slug
}

/** The same search link's search already on top: not pushed again (MDL-M2). */
internal fun NavController.isShowingSearch(query: String): Boolean {
    val top = currentBackStackEntry ?: return false
    return top.destination.hasRoute<SearchTripsRoute>() && top.toRoute<SearchTripsRoute>().q == query
}

/** How a link or a tapped push opens in Home's stack. Internal for TabBarPathsTest (MV-M8). */
internal class NavControllerDeepLinkDestinations(
    private val navController: NavHostController,
    private val languages: AppLanguageState,
    private val scope: CoroutineScope,
    private val bookingLinks: BookingLinkResolver,
    private val webPages: WebPageOpener,
) : DeepLinkDestinations {
    override val language: AppLanguage get() = languages.language.value

    override val bookingInProgress: Boolean get() = navController.hasBookingInProgress()

    override fun switchLanguage(language: AppLanguage) = languages.switchTo(language)

    override fun openTrip(
        slug: String,
        date: String?,
        placeOpened: Boolean,
        promoCode: String?,
    ) {
        val route = TripDetailRoute(slug, date, placeOpened, promoCode)
        if (navController.isShowing(route)) return
        val placement = tripLinkPlacement(bookingInProgress = navController.hasBookingInProgress())
        navController.navigateToTripDetail(route) {
            // Otherwise whatever was open goes and Home stays: back from the linked trip is Home.
            if (placement == TripLinkPlacement.AboveList) popUpTo<TripListRoute>()
        }
    }

    override fun openCollection(
        slug: String,
        promoCode: String?,
    ) {
        if (navController.isShowingCollection(slug, promoCode)) return
        val placement = tripLinkPlacement(bookingInProgress = navController.hasBookingInProgress())
        navController.navigateToCollection(slug, promoCode = promoCode) {
            // As a trip link: whatever was open goes and Home stays, unless a booking is under way.
            if (placement == TripLinkPlacement.AboveList) popUpTo<TripListRoute>()
        }
    }

    override fun openHost(slug: String) {
        if (navController.isShowingHost(slug)) return
        val placement = tripLinkPlacement(bookingInProgress = navController.hasBookingInProgress())
        // No name or photo yet: the page's header waits for `getHost`.
        navController.navigateToHostProfile(slug) {
            if (placement == TripLinkPlacement.AboveList) popUpTo<TripListRoute>()
        }
    }

    override fun openSearch(
        query: String?,
        category: String?,
    ) {
        val placement = tripLinkPlacement(bookingInProgress = navController.hasBookingInProgress())
        val builder: NavOptionsBuilder.() -> Unit = { if (placement == TripLinkPlacement.AboveList) popUpTo<TripListRoute>() }
        when {
            // The search page draws no category chips: a category alone is that category's page, filters and all.
            query == null && category != null -> navController.navigateToCategoryTrips(category, builder = builder)
            // With a text, the text is the search; a category beside it is not shown, so it is not applied either.
            query != null -> if (!navController.isShowingSearch(query)) navController.navigateToSearchTrips(query, builder)
            // Neither: search as Home's field opens it, on the last search.
            else ->
                navController.navigateToSearchTrips {
                    builder()
                    launchSingleTop = true
                }
        }
    }

    override fun openBooking(
        ref: String,
        webUrl: String,
    ) {
        scope.launch {
            when (bookingLinks.targetOf(ref)) {
                // On top of what is open, as a tapped booking push opens it: Back returns there.
                BookingLinkTarget.Ticket -> navController.navigateToBookingByRef(ref)
                BookingLinkTarget.Hold -> navController.navigateToHoldByRef(ref)
                BookingLinkTarget.Web -> webPages.open(webUrl)
            }
        }
    }

    override fun openList() {
        if (!navController.popBackStack<TripListRoute>(inclusive = false)) {
            navController.navigateToTripList { launchSingleTop = true }
        }
    }
}
