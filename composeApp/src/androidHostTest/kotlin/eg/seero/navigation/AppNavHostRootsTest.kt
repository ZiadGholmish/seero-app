package eg.seero.navigation

import android.app.Application
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavGraph
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.testing.TestNavHostController
import androidx.navigation.toRoute
import eg.seero.core.common.locale.AppLanguage
import eg.seero.deeplink.BookingLinkResolver
import eg.seero.di.AppLanguageState
import eg.seero.feature.booking.navigation.BookingConfirmedRoute
import eg.seero.feature.booking.navigation.BookingRoute
import eg.seero.feature.booking.navigation.DateChoiceRoute
import eg.seero.feature.booking.navigation.HoldRoute
import eg.seero.feature.booking.navigation.navigateToBooking
import eg.seero.feature.booking.navigation.navigateToBookingByRef
import eg.seero.feature.booking.navigation.navigateToBookingConfirmed
import eg.seero.feature.booking.navigation.navigateToBookingDetails
import eg.seero.feature.booking.navigation.navigateToDateChoice
import eg.seero.feature.booking.navigation.navigateToHold
import eg.seero.feature.booking.navigation.openBookingFromChoice
import eg.seero.feature.guide.navigation.GuideDaysRoute
import eg.seero.feature.guide.navigation.GuideFormRoute
import eg.seero.feature.guide.navigation.GuideRoute
import eg.seero.feature.guide.navigation.navigateToGuide
import eg.seero.feature.guide.navigation.navigateToGuideDays
import eg.seero.feature.guide.navigation.navigateToGuideForm
import eg.seero.feature.guide.navigation.popToGuide
import eg.seero.feature.home.navigation.TripListRoute
import eg.seero.feature.host.navigation.HostProfileRoute
import eg.seero.feature.host.navigation.HostsRoute
import eg.seero.feature.host.navigation.HostsTabRoute
import eg.seero.feature.host.navigation.navigateToHostProfile
import eg.seero.feature.host.navigation.navigateToHosts
import eg.seero.feature.hostworkspace.navigation.HostDepartureRoute
import eg.seero.feature.hostworkspace.navigation.HostModeRoute
import eg.seero.feature.hostworkspace.navigation.navigateToHostDate
import eg.seero.feature.hostworkspace.navigation.popToHostMode
import eg.seero.feature.map.navigation.TripMapRoute
import eg.seero.feature.mytrips.navigation.MyTripsRoute
import eg.seero.feature.notifications.navigation.NotificationsRoute
import eg.seero.feature.notifications.navigation.navigateToNotifications
import eg.seero.feature.reviews.navigation.ReviewsRoute
import eg.seero.feature.reviews.navigation.WriteReviewRoute
import eg.seero.feature.reviews.navigation.navigateToReviews
import eg.seero.feature.reviews.navigation.navigateToWriteReview
import eg.seero.feature.search.navigation.SearchTripsRoute
import eg.seero.feature.search.navigation.navigateToSearchTrips
import eg.seero.feature.settings.navigation.EditPersonalInfoRoute
import eg.seero.feature.settings.navigation.ProfileRoute
import eg.seero.feature.settings.navigation.PublicProfileSettingsRoute
import eg.seero.feature.settings.navigation.TravellerProfileRoute
import eg.seero.feature.settings.navigation.navigateToEditPersonalInfo
import eg.seero.feature.settings.navigation.navigateToPublicProfileSettings
import eg.seero.feature.settings.navigation.navigateToTravellerProfile
import eg.seero.feature.splash.navigation.SplashRoute
import eg.seero.feature.tripdetails.navigation.TripDetailRoute
import eg.seero.feature.tripdetails.navigation.navigateToTripDetail
import eg.seero.feature.triplisting.navigation.CollectionRoute
import eg.seero.feature.triplisting.navigation.navigateToCollection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * [AppNavHost]'s real root mapping (M4-M8 review #6): [rootRoute], [isRoot], [isAt] and [popToRoot],
 * on a [TestNavHostController] over the features' real routes and their real `navigateToX` calls.
 * The destinations are empty stand-ins: the screens need the network and Koin, and their own tests
 * cover them. [AppTabsTest] covers what the host does with "at root" (the bar) and re-taps.
 */
@RunWith(RobolectricTestRunner::class)
// A plain Application: the app's own starts Koin, which these stand-in destinations do not need.
@Config(application = Application::class)
class AppNavHostRootsTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var nav: TestNavHostController

    @Test
    fun `each tab's root is its root - and no other tab's`() {
        AppTab.entries.forEach { tab ->
            show(start = tab.rootRoute)
            AppTab.entries.forEach { other ->
                assertEquals(other == tab, nav.isAt(other), "${tab.name}'s root seen from ${other.name}")
            }
        }
    }

    @Test
    fun `Home starts on splash once - which is not a root`() {
        assertEquals(SplashRoute, AppTab.Home.startRoute(splashDone = false))
        assertEquals(TripListRoute, AppTab.Home.startRoute(splashDone = true))
        AppTab.entries.filter { it != AppTab.Home }.forEach { assertEquals(it.rootRoute, it.startRoute(splashDone = false)) }

        show(start = SplashRoute)
        assertFalse(nav.isAt(AppTab.Home), "splash hides the bar")
    }

    @Test
    fun `a pushed trip page is not the root - Back to it is`() {
        show(start = TripMapRoute)

        onUi { nav.navigateToTripDetail(SLUG) }
        assertFalse(nav.isAt(AppTab.Map))

        onUi { nav.popBackStack() }
        assertTrue(nav.isAt(AppTab.Map))
    }

    /**
     * M3-M0b: search is no tab; Home's field and the Map header push it in their own tab, which hides
     * the bar (not a root), and Back comes back to the root with the bar. A trip opened from it keeps the
     * search under it.
     */
    @Test
    fun `search opens over Home and over the map - not a root - and Back returns`() {
        listOf(AppTab.Home, AppTab.Map).forEach { tab ->
            show(start = tab.rootRoute)

            onUi { nav.navigateToSearchTrips() }
            assertFalse(nav.isAt(tab), "${tab.name}: search hides the bar")
            onUi { nav.navigateToTripDetail(SLUG) }
            onUi { nav.popBackStack() }
            assertEquals(
                listOf(tab.rootRoute::class.simpleName, SearchTripsRoute::class.simpleName),
                screens(),
                "${tab.name}: search kept under the trip",
            )

            onUi { nav.popBackStack() }
            assertTrue(nav.isAt(tab), "${tab.name}: back on its root")
        }
    }

    /**
     * M3-M6a: Alerts is no tab. Home's bell pushes the notifications page over Home (bar hidden: not a
     * root of any tab), a second tap while it is on top adds no copy, and Back returns to Home's root.
     */
    @Test
    fun `the bell pushes the notifications page over Home - not a root - and Back returns`() {
        show(start = TripListRoute)

        onUi { nav.navigateToNotifications() }
        assertFalse(nav.isAt(AppTab.Home), "the page hides the bar")
        AppTab.entries.forEach { assertFalse(nav.isAt(it), "no tab's root: ${it.name}") }
        onUi { nav.navigateToNotifications() }
        assertEquals(listOf(TripListRoute::class.simpleName, NotificationsRoute::class.simpleName), screens())

        onUi { nav.popBackStack() }
        assertTrue(nav.isAt(AppTab.Home))
    }

    /**
     * MV-M1: the hosts directory is the Hosts tab's root, and the same list pushed from Home's hosts "See all",
     * search is no tab's root (bar hidden). A host opened from it keeps the list under it.
     */
    @Test
    fun `the hosts list pushed over Home is no root - the Hosts tab's root is`() {
        show(start = TripListRoute)
        onUi { nav.navigateToHosts() }
        AppTab.entries.forEach { assertFalse(nav.isAt(it), "pushed list is no tab's root: ${it.name}") }
        onUi { nav.navigateToHostProfile(SLUG) }
        onUi { nav.popBackStack() }
        assertEquals(listOf(TripListRoute::class.simpleName, HostsRoute::class.simpleName), screens())

        show(start = AppTab.Hosts.rootRoute)
        assertTrue(nav.isAt(AppTab.Hosts))
        onUi { nav.navigateToHostProfile(SLUG) }
        assertFalse(nav.isAt(AppTab.Hosts), "a host's page hides the bar")
        onUi { nav.popBackStack() }
        assertTrue(nav.isAt(AppTab.Hosts))
    }

    @Test
    fun `Edit personal info is pushed over Profile - not a root`() {
        show(start = ProfileRoute)

        onUi { nav.navigateToEditPersonalInfo() }
        assertFalse(nav.isAt(AppTab.Profile))

        onUi { nav.popBackStack() }
        assertTrue(nav.isAt(AppTab.Profile))
    }

    /**
     * MG-M1: Work as a trip guide is pushed over Profile, bar hidden; its form and its calendar go on top, and a save
     * pops back to the guide page (not to Profile).
     */
    @Test
    fun `the guide page is pushed over Profile - a save in its form or calendar returns to it`() {
        show(start = ProfileRoute)

        onUi { nav.navigateToGuide() }
        assertFalse(nav.isAt(AppTab.Profile))
        onUi { nav.navigateToGuideForm() }
        onUi { nav.popToGuide() }
        onUi { nav.navigateToGuideDays() }
        assertEquals(
            listOf(ProfileRoute::class.simpleName, GuideRoute::class.simpleName, GuideDaysRoute::class.simpleName),
            screens(),
        )
        onUi { nav.popToGuide() }
        assertEquals(listOf(ProfileRoute::class.simpleName, GuideRoute::class.simpleName), screens())

        onUi { nav.popBackStack() }
        assertTrue(nav.isAt(AppTab.Profile))
    }

    /**
     * MP-M2: Account → Public profile is pushed over Profile, and "View my public profile" opens the traveller page on
     * top of it by the account's public id; Back walks back through both.
     */
    @Test
    fun `Public profile is pushed over Profile - its View opens the profile on top - Back returns`() {
        show(start = ProfileRoute)

        onUi { nav.navigateToPublicProfileSettings() }
        assertFalse(nav.isAt(AppTab.Profile))
        onUi { nav.navigateToPublicProfileSettings() }
        onUi { nav.navigateToTravellerProfile(PUBLIC_ID) }
        assertEquals(TravellerProfileRoute(PUBLIC_ID), nav.currentBackStackEntry!!.toRoute<TravellerProfileRoute>())
        assertEquals(
            listOf(
                ProfileRoute::class.simpleName,
                PublicProfileSettingsRoute::class.simpleName,
                TravellerProfileRoute::class.simpleName,
            ),
            screens(),
            "a second tap on the row adds no copy",
        )

        onUi { nav.popBackStack() }
        onUi { nav.popBackStack() }
        assertTrue(nav.isAt(AppTab.Profile))
    }

    /**
     * MP-M2: a reviewer's name opens their profile over the page it is on (trip page, host page, all reviews, Home) in
     * that tab's stack, bar hidden; a trip opened from the profile goes on top, and Back returns through them.
     */
    @Test
    fun `a reviewer's name opens their profile over the page - a trip from it on top - Back returns`() {
        show(start = TripListRoute)

        onUi { nav.navigateToTripDetail(SLUG) }
        onUi { nav.navigateToReviews(trip = SLUG, title = TITLE) }
        onUi { nav.navigateToTravellerProfile(PUBLIC_ID) }
        assertFalse(nav.isAt(AppTab.Home))
        onUi { nav.navigateToTripDetail(OTHER_SLUG) }
        assertEquals(
            listOf(
                TripListRoute::class.simpleName,
                TripDetailRoute::class.simpleName,
                ReviewsRoute::class.simpleName,
                TravellerProfileRoute::class.simpleName,
                TripDetailRoute::class.simpleName,
            ),
            screens(),
        )

        onUi { nav.popBackStack() }
        assertEquals(TravellerProfileRoute(PUBLIC_ID), nav.currentBackStackEntry!!.toRoute<TravellerProfileRoute>())

        // From Home's review card straight away too.
        show(start = TripListRoute)
        onUi { nav.navigateToTravellerProfile(PUBLIC_ID) }
        onUi { nav.popBackStack() }
        assertTrue(nav.isAt(AppTab.Home))
    }

    /**
     * MP-M3: a private reviewer's name (no `authorPublicId`) opens the same page with a null id, over the page it is
     * on; the null survives the route, and a public reviewer opened after it is its own entry. Back returns.
     */
    @Test
    fun `a private reviewer's name opens the profile page with a null id - Back returns`() {
        show(start = TripListRoute)

        onUi { nav.navigateToTripDetail(SLUG) }
        onUi { nav.navigateToTravellerProfile(null) }
        assertEquals(TravellerProfileRoute(null), nav.currentBackStackEntry!!.toRoute<TravellerProfileRoute>())
        assertFalse(nav.isAt(AppTab.Home))
        onUi { nav.popBackStack() }
        onUi { nav.navigateToTravellerProfile(PUBLIC_ID) }
        assertEquals(TravellerProfileRoute(PUBLIC_ID), nav.currentBackStackEntry!!.toRoute<TravellerProfileRoute>())
        onUi { nav.popBackStack() }
        assertEquals(listOf(TripListRoute::class.simpleName, TripDetailRoute::class.simpleName), screens())

        // From Home's review card straight away too.
        show(start = TripListRoute)
        onUi { nav.navigateToTravellerProfile(null) }
        onUi { nav.popBackStack() }
        assertTrue(nav.isAt(AppTab.Home))
    }

    @Test
    fun `the confirmation's Done goes back to the root of the tab the booking was made in`() {
        AppTab.entries.forEach { tab ->
            show(start = tab.rootRoute)
            onUi {
                nav.navigateToTripDetail(SLUG)
                nav.navigateToBooking(SLUG, DEPARTURE)
                nav.navigateToHold(hold)
                nav.navigateToBookingConfirmed(REF)
            }
            assertFalse(nav.isAt(tab))

            onUi { nav.popToRoot(tab) }

            assertTrue(nav.isAt(tab), "${tab.name}: back on its root")
            assertEquals(listOf(tab.rootRoute::class.simpleName), screens(), "${tab.name}: nothing left above the root")
        }
    }

    /**
     * MC-M1 review #1: a campaign link that lands while seats are held opens on top of the hold; when that campaign has
     * ended, "Back to Home" takes only the campaign away, so the held seats (and their countdown) are back in front.
     * Without a booking it is Home's root.
     */
    @Test
    fun `an ended campaign's Back to Home keeps a booking under way`() {
        show(start = TripListRoute)
        onUi {
            nav.navigateToTripDetail(SLUG)
            nav.navigateToBooking(SLUG, DEPARTURE)
            nav.navigateToHold(hold)
        }
        val languageScope = CoroutineScope(Dispatchers.Unconfined)
        val destinations =
            NavControllerDeepLinkDestinations(
                nav,
                AppLanguageState(stored = MutableStateFlow(AppLanguage.ARABIC), store = {}, scope = languageScope),
                languageScope,
                BookingLinkResolver(isKept = { false }, heldRef = { null }),
                {},
            )
        onUi { destinations.openCollection(COLLECTION) }
        val withHold =
            listOf(
                TripListRoute::class.simpleName,
                TripDetailRoute::class.simpleName,
                BookingRoute::class.simpleName,
                HoldRoute::class.simpleName,
            )
        assertEquals(withHold + CollectionRoute::class.simpleName, screens(), "opened on top of the hold")

        var wentHome = true
        onUi { wentHome = nav.leaveEndedCampaign(AppTab.Home) }

        assertFalse(wentHome)
        assertEquals(withHold, screens(), "the held seats are still there, in front")

        // A second tap (or one during the exit transition) finds no campaign on top and leaves the hold alone (review #8).
        onUi { wentHome = nav.leaveEndedCampaign(AppTab.Home) }
        assertFalse(wentHome)
        assertEquals(withHold, screens(), "a second tap pops nothing")

        // No booking: back to Home's root.
        show(start = TripListRoute)
        onUi {
            nav.navigateToTripDetail(SLUG)
            nav.navigateToCollection(COLLECTION)
        }
        onUi { wentHome = nav.leaveEndedCampaign(AppTab.Home) }
        assertTrue(wentHome)
        assertEquals(listOf(TripListRoute::class.simpleName), screens())
        languageScope.cancel()
    }

    @Test
    fun `with the root not on the stack - Done starts the tab over at it`() {
        // A Home NavHost whose root was popped (a link opened with nothing under it).
        show(start = TripDetailRoute(SLUG))
        onUi { nav.navigateToBookingConfirmed(REF) }

        onUi { nav.popToRoot(AppTab.Home) }

        assertTrue(nav.isAt(AppTab.Home))
        assertEquals(listOf(TripListRoute::class.simpleName), screens())
    }

    /**
     * M3-M5 review #5: a trip link is not pushed again when the same route (slug, date and the push's claim) is on top,
     * but is when only the slug matches: another date of the trip on top must open on that date.
     */
    @Test
    fun `a link already on top is the same route only with the same arguments`() {
        show(start = TripListRoute)
        val linked = TripDetailRoute(SLUG, date = "2026-10-24", placeOpened = true)
        assertFalse(nav.isShowing(linked), "nothing linked on top yet")

        onUi { nav.navigateToTripDetail(linked) }
        assertTrue(nav.isShowing(linked))
        assertTrue(nav.isShowing(TripDetailRoute(SLUG, date = "2026-10-24", placeOpened = true)), "equal by value")
        assertFalse(nav.isShowing(TripDetailRoute(SLUG, date = "2026-10-31", placeOpened = true)), "another date")
        assertFalse(nav.isShowing(TripDetailRoute(SLUG, date = "2026-10-24")), "the same date without the push's claim")
        assertFalse(nav.isShowing(TripDetailRoute("another-trip", date = "2026-10-24", placeOpened = true)))

        onUi { nav.navigateToNotifications() }
        assertFalse(nav.isShowing(linked), "only the top entry counts")
    }

    /** M3-M6: a notification's booking opens over the notifications page, popping nothing; Back returns to the list. */
    @Test
    fun `a booking opened from the notifications page sits on top of it`() {
        show(start = TripListRoute)
        onUi { nav.navigateToNotifications() }

        onUi { nav.navigateToBookingByRef(REF) }
        assertEquals(
            listOf(TripListRoute::class.simpleName, NotificationsRoute::class.simpleName, BookingConfirmedRoute::class.simpleName),
            screens(),
        )

        onUi { nav.popBackStack() }
        assertEquals(listOf(TripListRoute::class.simpleName, NotificationsRoute::class.simpleName), screens())
    }

    /**
     * MV-M6: a My trips booking row opens the booking's details on top of the list; "View trip" the trip's page on top
     * of them; Back returns to the details, Back again to My trips (its root: the bar shows, its scroll kept).
     */
    @Test
    fun `a booking row opens its details - View trip the trip on top - and Back Back returns to My trips`() {
        show(start = MyTripsRoute)

        onUi { nav.navigateToBookingDetails(REF) }
        assertFalse(nav.isAt(AppTab.MyTrips), "the details hide the bar")
        assertEquals(listOf(MyTripsRoute::class.simpleName, BookingConfirmedRoute::class.simpleName), screens())
        val details = nav.currentBackStackEntry!!.toRoute<BookingConfirmedRoute>()
        assertEquals(BookingConfirmedRoute(REF, details = true), details, "opened as details")

        onUi { nav.navigateToTripDetail(SLUG) }
        assertEquals(
            listOf(MyTripsRoute::class.simpleName, BookingConfirmedRoute::class.simpleName, TripDetailRoute::class.simpleName),
            screens(),
        )

        onUi { nav.popBackStack() }
        assertEquals(listOf(MyTripsRoute::class.simpleName, BookingConfirmedRoute::class.simpleName), screens())

        onUi { nav.popBackStack() }
        assertTrue(nav.isAt(AppTab.MyTrips), "back on My trips")
        assertEquals(listOf(MyTripsRoute::class.simpleName), screens())
    }

    /** MV-M6: a double tap on a row does not stack the details twice. */
    @Test
    fun `a double tap on a booking row opens its details once`() {
        show(start = MyTripsRoute)

        onUi {
            nav.navigateToBookingDetails(REF)
            nav.navigateToBookingDetails(REF)
        }

        assertEquals(listOf(MyTripsRoute::class.simpleName, BookingConfirmedRoute::class.simpleName), screens())
    }

    /**
     * MV-M6: "Rate your trip" on a booking's details opens the review page on top; Back returns to the details, while
     * "Done" once sent returns to My trips (which re-reads and shows the review). (The details read the booking again
     * when they are back in front, MV-M13, so Back after sending no longer leaves a stale Rate there either.)
     */
    @Test
    fun `a review sent from a booking's details is Done back on My trips`() {
        show(start = MyTripsRoute)
        onUi {
            nav.navigateToBookingDetails(REF)
            nav.navigateToWriteReview(REF, TITLE)
        }

        onUi { nav.popBackStack() }
        assertEquals(listOf(MyTripsRoute::class.simpleName, BookingConfirmedRoute::class.simpleName), screens(), "Back: the details")

        onUi { nav.navigateToWriteReview(REF, TITLE) }
        onUi { nav.popToMyTripsOrBack() }
        assertTrue(nav.isAt(AppTab.MyTrips), "Done: My trips")

        // From the row's own "Rate your trip" too.
        onUi { nav.navigateToWriteReview(REF, TITLE) }
        onUi { nav.popToMyTripsOrBack() }
        assertTrue(nav.isAt(AppTab.MyTrips))
    }

    /** M3-M6, since MV-M6 as details: a notification's booking opens as the booking, not as a confirmation. */
    @Test
    fun `a notification's booking opens as its details`() {
        show(start = TripListRoute)
        onUi { nav.navigateToBookingByRef(REF) }

        assertEquals(BookingConfirmedRoute(REF, details = true), nav.currentBackStackEntry!!.toRoute<BookingConfirmedRoute>())
    }

    /**
     * ML-M1: answered, the booking opens afresh in the choice's place, so its ticket is the new one; its old details under
     * the choice go too, but another booking's stay.
     */
    @Test
    fun `an answered choice gives way to fresh details - another booking's under it stay`() {
        show(start = MyTripsRoute)
        onUi { nav.navigateToBookingDetails(REF) }
        val old = nav.currentBackStackEntry!!.id
        onUi { nav.navigateToDateChoice(REF) }
        onUi { nav.navigateToDateChoice(REF) }
        assertEquals(listOf(MY_TRIPS, DETAILS, CHOICE), screens(), "the same choice is not stacked twice")

        onUi { nav.openBookingFromChoice(REF) }
        assertEquals(listOf(MY_TRIPS, DETAILS), screens())
        assertNotEquals(old, nav.currentBackStackEntry!!.id)

        onUi { nav.navigateToDateChoice("BRL-OTHER001") }
        onUi { nav.openBookingFromChoice("BRL-OTHER001") }
        assertEquals(listOf(MY_TRIPS, DETAILS, DETAILS), screens())
        assertEquals("BRL-OTHER001", nav.currentBackStackEntry!!.toRoute<BookingConfirmedRoute>().ref)
    }

    /** ML-M1: signed out of host mode, the date gives way to host mode under it, which shows its sign-in. */
    @Test
    fun `a host's notice opens its date over host mode - each date its own page`() {
        show(start = TripListRoute)
        onUi { nav.navigateToHostDate("d-1") }
        onUi { nav.navigateToHostDate("d-1") }
        assertEquals(listOf(TripListRoute::class.simpleName, HOST_MODE, HOST_DATE), screens())

        onUi { nav.navigateToHostDate("d-2") }
        assertEquals(listOf(TripListRoute::class.simpleName, HOST_MODE, HOST_DATE, HOST_DATE), screens())
        assertEquals("d-2", nav.currentBackStackEntry!!.toRoute<HostDepartureRoute>().departureId)

        onUi { nav.popToHostMode() }
        assertEquals(listOf(TripListRoute::class.simpleName, HOST_MODE), screens())
    }

    // ---------- Plumbing ----------

    /** A fresh controller and NavHost started at [start]; a test may call it once per tab. */
    private fun show(start: Any) {
        val fresh = TestNavHostController(RuntimeEnvironment.getApplication())
        fresh.navigatorProvider.addNavigator(ComposeNavigator())
        nav = fresh
        if (host == null) {
            host = mutableStateOf(fresh to start)
            compose.setContent {
                val (controller, startRoute) = host!!.value
                // A new controller is a new NavHost: one compose rule takes one setContent.
                key(controller) {
                    NavHost(navController = controller, startDestination = startRoute) {
                        composable<SplashRoute> {}
                        composable<TripListRoute> {}
                        composable<SearchTripsRoute> {}
                        composable<TripMapRoute> {}
                        composable<HostsTabRoute> {}
                        composable<HostsRoute> {}
                        composable<HostProfileRoute> {}
                        composable<MyTripsRoute> {}
                        composable<NotificationsRoute> {}
                        composable<ProfileRoute> {}
                        composable<EditPersonalInfoRoute> {}
                        composable<PublicProfileSettingsRoute> {}
                        composable<GuideRoute> {}
                        composable<GuideFormRoute> {}
                        composable<GuideDaysRoute> {}
                        composable<TravellerProfileRoute> {}
                        composable<ReviewsRoute> {}
                        composable<TripDetailRoute> {}
                        composable<BookingRoute> {}
                        composable<HoldRoute> {}
                        composable<BookingConfirmedRoute> {}
                        composable<WriteReviewRoute> {}
                        composable<DateChoiceRoute> {}
                        composable<HostModeRoute> {}
                        composable<HostDepartureRoute> {}
                        composable<CollectionRoute> {}
                    }
                }
            }
        } else {
            compose.runOnUiThread { host!!.value = fresh to start }
        }
        compose.waitForIdle()
    }

    private var host: MutableState<Pair<TestNavHostController, Any>>? = null

    private fun onUi(block: () -> Unit) {
        compose.runOnUiThread(block)
        compose.waitForIdle()
    }

    /** The screens on the back stack, bottom first, by route class (the graph's own entry left out). */
    private fun screens(): List<String?> =
        nav.currentBackStack.value
            .map { it.destination }
            .filter { it !is NavGraph }
            .map {
                it.route
                    ?.substringBefore('/')
                    ?.substringBefore('?')
                    ?.substringAfterLast('.')
            }

    private val hold =
        HoldRoute(
            ref = REF,
            holdExpiresAt = "2026-10-11T10:15:00Z",
            serverNow = "2026-10-11T10:00:00Z",
            totalAmount = 90000,
            totalCurrency = "EGP",
            guestPhone = "+201012345678",
        )

    private companion object {
        val MY_TRIPS = MyTripsRoute::class.simpleName
        val DETAILS = BookingConfirmedRoute::class.simpleName
        val CHOICE = DateChoiceRoute::class.simpleName
        val HOST_MODE = HostModeRoute::class.simpleName
        val HOST_DATE = HostDepartureRoute::class.simpleName
        const val SLUG = "lake-burullus-birds"
        const val COLLECTION = "all-in-trips"
        const val OTHER_SLUG = "rosetta-day"
        const val PUBLIC_ID = "3f9c2a7e5b1d4c8e9a0f6b2d7c4e1a95"
        const val DEPARTURE = "dep-1"
        const val REF = "BRL-7K4M2X9P"
        const val TITLE = "Dawn on Lake Burullus"
    }
}
