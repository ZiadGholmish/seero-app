package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.components.LAST_UPDATED_TAG
import eg.seero.core.designsystem.components.OFFLINE_BANNER_TAG
import eg.seero.core.designsystem.components.SEERO_LOTTIE_READY_TAG
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.MoneyDto
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.captureScreenshot
import eg.seero.core.testing.reduceSystemMotion
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.KeptBooking
import eg.seero.feature.booking.data.PickupFixtures
import eg.seero.feature.booking.model.AppliedPromoDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingReviewDto
import eg.seero.feature.booking.model.TicketCodeDto
import kotlinx.coroutines.awaitCancellation
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * The booking's ticket (MV-M5) × {ar, en} × {light, dark}: confirmed (the celebration over the reference, every row,
 * where to stand, WhatsApp), paid with test cash (MV-M4's badge on the money row), and a cancelled booking opened by
 * its reference (no celebration, no "Booked"); and loading, in ar and en. Since MV-M6 also as a booking's details from My
 * trips, in ar and en: upcoming, past with "Rate your trip", cancelled, loading and not found. Since MV-M13 a confirmed
 * ticket carries "Add … to calendar" (the server's `calendar`) and "Rate your trip" follows the booking's `canReview`. The celebration (SeeroLottie, played once) is shot still: reduced motion
 * shows the frame it rests on. Tall enough to show the whole ticket, as a screenshot of it would be scrolled.
 *
 * Record: `./gradlew :feature:booking:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
// 1400dp since M5-M4: the boarding QR under the header made the confirmed ticket longer than the 1100dp before.
@Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
class BookingConfirmedScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun confirmedArabic() = shoot(AppLanguage.ARABIC, Case.Confirmed)

    @Test
    fun confirmedEnglish() = shoot(AppLanguage.ENGLISH, Case.Confirmed)

    @Test
    fun confirmedDarkArabic() = shoot(AppLanguage.ARABIC, Case.Confirmed, SeeroThemeName.Dark)

    @Test
    fun confirmedDarkEnglish() = shoot(AppLanguage.ENGLISH, Case.Confirmed, SeeroThemeName.Dark)

    @Test
    fun testCashArabic() = shoot(AppLanguage.ARABIC, Case.TestCash)

    @Test
    fun testCashEnglish() = shoot(AppLanguage.ENGLISH, Case.TestCash)

    @Test
    fun testCashDarkArabic() = shoot(AppLanguage.ARABIC, Case.TestCash, SeeroThemeName.Dark)

    @Test
    fun testCashDarkEnglish() = shoot(AppLanguage.ENGLISH, Case.TestCash, SeeroThemeName.Dark)

    @Test
    fun cancelledArabic() = shoot(AppLanguage.ARABIC, Case.Cancelled)

    @Test
    fun cancelledEnglish() = shoot(AppLanguage.ENGLISH, Case.Cancelled)

    @Test
    fun cancelledDarkArabic() = shoot(AppLanguage.ARABIC, Case.Cancelled, SeeroThemeName.Dark)

    @Test
    fun cancelledDarkEnglish() = shoot(AppLanguage.ENGLISH, Case.Cancelled, SeeroThemeName.Dark)

    /**
     * Paid, then cancelled, with a host in the payload (MV-M5 review #3). The server sends `host` only on CONFIRMED and
     * COMPLETED, so this pins what the ticket does if one arrives anyway: still "Cancelled", no celebration, no "show this
     * screen", no where to stand; the money row says how it was paid, and the host row and WhatsApp show what was sent.
     */
    @Test
    fun cancelledWithHostArabic() = shoot(AppLanguage.ARABIC, Case.CancelledWithHost)

    @Test
    fun cancelledWithHostEnglish() = shoot(AppLanguage.ENGLISH, Case.CancelledWithHost)

    // ---------- From My trips (MV-M6): "Booking details" with a back button, the trip's page instead of "My trips" ----------

    /** An upcoming booking: the ticket, then WhatsApp and "View trip"; no "My trips" (Back is the way there). */
    @Test
    fun detailsUpcomingArabic() = shoot(AppLanguage.ARABIC, Case.DetailsUpcoming)

    @Test
    fun detailsUpcomingEnglish() = shoot(AppLanguage.ENGLISH, Case.DetailsUpcoming)

    /**
     * 2026-12-18: the way back is pinned. Scrolled, the header has gone up under the bar, which shows its surface,
     * hairline and the page's name beside Back. At rest the page looks as before (the bar is clear over the header).
     * A phone-sized screen: the ticket is longer than it, so the header can scroll away under the bar.
     */
    @Config(qualifiers = "en-w360dp-h760dp-xhdpi")
    @Test
    fun detailsScrolledArabic() = scrolled(AppLanguage.ARABIC)

    // A phone-sized screen: the ticket is longer than it, so the header can scroll away under the bar.
    @Config(qualifiers = "en-w360dp-h760dp-xhdpi")
    @Test
    fun detailsScrolledEnglish() = scrolled(AppLanguage.ENGLISH)

    // A phone-sized screen: the ticket is longer than it, so the header can scroll away under the bar.
    @Config(qualifiers = "en-w360dp-h760dp-xhdpi")
    @Test
    fun detailsScrolledDarkArabic() = scrolled(AppLanguage.ARABIC, SeeroThemeName.Dark)

    // A phone-sized screen: the ticket is longer than it, so the header can scroll away under the bar.
    @Config(qualifiers = "en-w360dp-h760dp-xhdpi")
    @Test
    fun detailsScrolledDarkEnglish() = scrolled(AppLanguage.ENGLISH, SeeroThemeName.Dark)

    private fun scrolled(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) = shoot(language, Case.DetailsUpcoming, theme, act = ::scrollTicket, variant = "_scrolled")

    /** A finished trip My trips says may be rated: "Rate your trip" over "View trip". */
    @Test
    fun detailsPastRateArabic() = shoot(AppLanguage.ARABIC, Case.DetailsPastRate)

    @Test
    fun detailsPastRateEnglish() = shoot(AppLanguage.ENGLISH, Case.DetailsPastRate)

    /** Cancelled after paying, as Past lists it: no celebration, no rating, still a way to the trip. */
    @Test
    fun detailsCancelledArabic() = shoot(AppLanguage.ARABIC, Case.DetailsCancelled)

    @Test
    fun detailsCancelledEnglish() = shoot(AppLanguage.ENGLISH, Case.DetailsCancelled)

    /** Read while the details open: the bar (back button, "Booking details") is there from the first frame. */
    @Test
    fun detailsLoadingArabic() = shootLoading(AppLanguage.ARABIC, TicketEntry.Details)

    @Test
    fun detailsLoadingEnglish() = shootLoading(AppLanguage.ENGLISH, TicketEntry.Details)

    /** While the booking is read the bar's back button stays a button for screen readers (outside the skeleton's region). */
    @Test
    fun `details loading - Back is reachable by screen readers`() {
        var backs = 0
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { awaitCancellation() }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(
                    ref = REF,
                    actions = TicketCallbacks(onBack = { backs++ }),
                    entry = TicketEntry.Details,
                    viewModel = viewModel,
                )
            }
        }
        compose.onNodeWithText("Booking details").assertExists()
        compose.onNodeWithContentDescription("Back").assertHasClickAction().performClick()
        assertEquals(1, backs)
    }

    /** Not found (a 404, not worth retrying): the bar on the page's ground over the message, so Back is never lost. */
    @Test
    fun detailsNotFoundArabic() = shootNotFound(AppLanguage.ARABIC)

    @Test
    fun detailsNotFoundEnglish() = shootNotFound(AppLanguage.ENGLISH)

    /** MV-M6: the details' buttons hand over the booking's trip and reference; no "My trips" there, which Back repeats. */
    @Test
    fun `details - View trip and Rate call back with the booking's trip and reference - Back too`() {
        val trips = mutableListOf<String>()
        val rated = mutableListOf<Pair<String, String?>>()
        var backs = 0
        val booking = BookingFixtures.heldBooking(status = "COMPLETED", title = "Dawn on Lake Burullus", canReview = true)
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(
                    ref = REF,
                    actions =
                        TicketCallbacks(
                            onBack = { backs++ },
                            onViewTrip = { trips += it },
                            onRateTrip = { ref, title -> rated += ref to title },
                        ),
                    entry = TicketEntry.Details,
                    viewModel = viewModel,
                )
            }
        }
        compose.onNodeWithText("Booking details").assertExists()
        compose.onNodeWithText("My trips").assertDoesNotExist()
        compose.onNodeWithTag(TICKET_VIEW_TRIP_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TICKET_RATE_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(TICKET_BACK_TAG).performClick() // pinned over the page: no scrolling to it
        assertEquals(listOf(BookingFixtures.SLUG), trips)
        assertEquals(listOf<Pair<String, String?>>(booking.ref to "Dawn on Lake Burullus"), rated)
        assertEquals(1, backs)
    }

    /** After paying: "Booking confirmation" and "My trips" (GAP-M2), no trip page or rating offered. */
    @Test
    fun `after paying - Trips and no View trip or Rate`() {
        var done = 0
        val booking = BookingFixtures.heldBooking(status = "CONFIRMED", canReview = true)
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(onDone = { done++ }), viewModel = viewModel)
            }
        }
        compose.onNodeWithText("Booking confirmation").assertExists()
        compose.onNodeWithTag(TICKET_VIEW_TRIP_TAG).assertDoesNotExist()
        compose.onNodeWithTag(TICKET_RATE_TAG).assertDoesNotExist()
        compose.onNodeWithText("My trips").performScrollTo().performClick()
        assertEquals(1, done)
    }

    /**
     * GAP-M2: "Where to stand" names the booking's own pickup (not the trip's first departure point), with the host's
     * instructions under it; without a pickup the departure point; without instructions the place alone.
     */
    @Test
    fun `where to stand - the booking's pickup heads the panel - the instructions under it`() {
        val booking =
            BookingFixtures
                .heldBooking(status = "CONFIRMED", city = "Cairo", placeName = "Tahrir Square", whereToStand = "By the gate")
                .copy(pickup = PickupFixtures.NASR_CITY.copy(placeName = "City Stars", city = "Nasr City"))
        showTicket(booking)
        compose.onNodeWithTag(TICKET_WHERE_TO_STAND_PLACE_TAG, useUnmergedTree = true).assertTextEquals("Nasr City, City Stars")
        compose.onNodeWithText("By the gate", useUnmergedTree = true).assertExists()
    }

    @Test
    fun `where to stand - no pickup and no instructions - the departure point alone`() {
        showTicket(BookingFixtures.heldBooking(status = "CONFIRMED", city = "Cairo", placeName = "Tahrir Square"))
        compose.onNodeWithTag(TICKET_WHERE_TO_STAND_PLACE_TAG, useUnmergedTree = true).assertTextEquals("Cairo, Tahrir Square")
    }

    @Test
    fun `where to stand - not on a cancelled booking`() {
        showTicket(BookingFixtures.heldBooking(status = "CANCELLED", whereToStand = "By the gate"))
        compose.onNodeWithTag(TICKET_WHERE_TO_STAND_TAG).assertDoesNotExist()
    }

    private fun showTicket(booking: BookingDto) {
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), viewModel = viewModel)
            }
        }
        compose.waitForIdle()
    }

    /**
     * MV-M13: "Rate your trip" follows the booking's own `canReview` (getBooking since MV-B3): not without it, not once
     * the booking has a review.
     */
    @Test
    fun `details - no Rate without canReview`() = noRate(BookingFixtures.heldBooking(status = "COMPLETED"))

    @Test
    fun `details - no Rate once reviewed`() =
        noRate(BookingFixtures.heldBooking(status = "COMPLETED", canReview = false, review = BookingReviewDto("r1", "pending")))

    private fun noRate(booking: BookingDto) {
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = TicketEntry.Details, viewModel = viewModel)
            }
        }
        compose.onNodeWithTag(TICKET_VIEW_TRIP_TAG).assertExists()
        compose.onNodeWithTag(TICKET_RATE_TAG).assertDoesNotExist()
    }

    /**
     * MV-M13, the stale Rate after Back: the details are left for the review page, the review is sent, and the details
     * come back to the front. They read the booking again (no skeleton), and "Rate your trip" is gone.
     */
    @Test
    fun `details - back in front after a review is sent - Rate is gone`() {
        var booking = BookingFixtures.heldBooking(status = "COMPLETED", canReview = true)
        val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(booking) })
        val viewModel = BookingConfirmedViewModel(REF, repository)
        val lifecycle = TestLifecycleOwner()
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycle) {
                SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                    BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = TicketEntry.Details, viewModel = viewModel)
                }
            }
        }
        compose.onNodeWithTag(TICKET_RATE_TAG).assertExists()

        // The review page covers the details; the review is sent there.
        compose.runOnIdle { lifecycle.registry.currentState = Lifecycle.State.STARTED }
        booking = booking.copy(canReview = false, review = BookingReviewDto("r1", "pending"))
        compose.runOnIdle { lifecycle.registry.currentState = Lifecycle.State.RESUMED }

        compose.onNodeWithTag(TICKET_RATE_TAG).assertDoesNotExist()
        compose.onNodeWithTag(TICKET_VIEW_TRIP_TAG).assertExists()
    }

    /**
     * MV-M13: "Add Sat 10 Oct to calendar" on a confirmed ticket hands the server's event to the platform: its title and
     * place, from the bus leaving to the return, as instants.
     */
    @Test
    fun `confirmed - Add to calendar hands the server's event over`() {
        val events = mutableListOf<CalendarEvent>()
        val booking = BookingFixtures.heldBooking(status = "CONFIRMED", title = "Dawn on Lake Burullus", dayLabel = "Sat 10 Oct")
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(
                    ref = REF,
                    actions = TicketCallbacks(),
                    calendar = { events += it },
                    viewModel = viewModel,
                )
            }
        }
        compose.onNodeWithText("Add Sat 10\u00A0Oct to calendar").performScrollTo().performClick()
        assertEquals(
            listOf(
                CalendarEvent(
                    title = "Dawn on Lake Burullus",
                    start = Instant.parse("2026-10-10T02:00:00Z"),
                    end = Instant.parse("2026-10-10T19:00:00Z"),
                    location = "موقف عبد المنعم رياض، القاهرة",
                ),
            ),
            events,
        )
    }

    /** MV-M13: no event from the server (not confirmed, or a date called off), no button. */
    @Test
    fun `completed - no Add to calendar`() = noCalendar(BookingFixtures.heldBooking(status = "COMPLETED", method = "card"))

    @Test
    fun `date called off - no Add to calendar`() =
        noCalendar(BookingFixtures.heldBooking(status = "CONFIRMED", method = "card", dateCalledOff = true))

    private fun noCalendar(booking: BookingDto) {
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), viewModel = viewModel)
            }
        }
        compose.onNodeWithTag(TICKET_MONEY_TAG).assertExists()
        compose.onNodeWithTag(TICKET_CALENDAR_TAG).assertDoesNotExist()
    }

    /** MV-M13: the "Paid" row says what was paid (`Booking.paid`), which the server may one day set apart from the total. */
    @Test
    fun `paid row - the amount paid, not the total`() {
        val booking =
            BookingFixtures
                .heldBooking(status = "CONFIRMED", method = "card")
                .copy(paid = MoneyDto(amount = 850, currencyCode = "EGP"))
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), viewModel = viewModel)
            }
        }
        compose.onNodeWithTag(TICKET_MONEY_TAG).assert(hasText("850", substring = true)).assert(hasText("Card", substring = true))
    }

    // ---------- The trip's WhatsApp group (MW2-M1) ----------

    /** A confirmed booking with the host's group link: "Join the trip group", not coral, under the host's WhatsApp. */
    @Test
    fun detailsGroupArabic() = shoot(AppLanguage.ARABIC, Case.DetailsGroup)

    @Test
    fun detailsGroupEnglish() = shoot(AppLanguage.ENGLISH, Case.DetailsGroup)

    @Test
    fun detailsGroupDarkArabic() = shoot(AppLanguage.ARABIC, Case.DetailsGroup, SeeroThemeName.Dark)

    @Test
    fun detailsGroupDarkEnglish() = shoot(AppLanguage.ENGLISH, Case.DetailsGroup, SeeroThemeName.Dark)

    // ---------- The note to the host (MN-M1) ----------

    @Test
    fun detailsNoteArabic() = shoot(AppLanguage.ARABIC, Case.DetailsNote)

    @Test
    fun detailsNoteEnglish() = shoot(AppLanguage.ENGLISH, Case.DetailsNote)

    @Test
    fun detailsNoteDarkArabic() = shoot(AppLanguage.ARABIC, Case.DetailsNote, SeeroThemeName.Dark)

    @Test
    fun detailsNoteDarkEnglish() = shoot(AppLanguage.ENGLISH, Case.DetailsNote, SeeroThemeName.Dark)

    // ---------- A promo code (MPC-M1) ----------

    @Test
    fun detailsPromoArabic() = shoot(AppLanguage.ARABIC, Case.DetailsPromo)

    @Test
    fun detailsPromoEnglish() = shoot(AppLanguage.ENGLISH, Case.DetailsPromo)

    /** The tap hands the https link to the platform, which opens WhatsApp where it is installed, else the browser. */
    @Test
    fun `Join the trip group opens the group's link`() {
        val opened = mutableListOf<String>()
        val handler =
            object : UriHandler {
                override fun openUri(uri: String) {
                    opened += uri
                }
            }
        val booking = BookingFixtures.heldBooking(status = "CONFIRMED", method = "card").copy(groupLink = GROUP_LINK)
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                CompositionLocalProvider(LocalUriHandler provides handler) {
                    BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = TicketEntry.Details, viewModel = viewModel)
                }
            }
        }
        compose.onNodeWithTag(TICKET_JOIN_GROUP_TAG).performScrollTo().performClick()
        assertEquals(listOf(GROUP_LINK), opened)
    }

    /** Only a confirmed booking offers it: a link kept on a booking that has since run (or was cancelled) is not offered. */
    @Test
    fun `completed - no Join the trip group`() = noJoinGroup("COMPLETED")

    @Test
    fun `cancelled - no Join the trip group`() = noJoinGroup("CANCELLED")

    private fun noJoinGroup(status: String) {
        val booking = BookingFixtures.heldBooking(status = status, method = "card").copy(groupLink = GROUP_LINK)
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = TicketEntry.Details, viewModel = viewModel)
            }
        }
        compose.onNodeWithTag(TICKET_MONEY_TAG).assertExists()
        compose.onNodeWithTag(TICKET_JOIN_GROUP_TAG).assertDoesNotExist()
    }

    // ---------- The boarding code (M5-M4) ----------
    // A confirmed ticket's QR is in the confirmed, test cash and details-upcoming shots above; the cancelled and past ones
    // carry the line saying why there is none.

    /** No signal: the booking cannot be read, but its code was kept on the phone. The bar, the code, the offline line. */
    @Test
    fun offlineArabic() = shootOffline(AppLanguage.ARABIC)

    @Test
    fun offlineEnglish() = shootOffline(AppLanguage.ENGLISH)

    @Test
    fun offlineDarkArabic() = shootOffline(AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun offlineDarkEnglish() = shootOffline(AppLanguage.ENGLISH, SeeroThemeName.Dark)

    /**
     * MU-M1: the app below the server's minimum, online. Every read answers 426; the ticket kept on the phone shows, and its
     * saved code says to update Seero, never "you're offline".
     */
    @Test
    fun updateRequiredArabic() = shootUpdateRequired(AppLanguage.ARABIC)

    @Test
    fun updateRequiredEnglish() = shootUpdateRequired(AppLanguage.ENGLISH)

    private fun shootUpdateRequired(language: AppLanguage) {
        val refused = AppError.Api(code = ApiErrorCodes.UPGRADE_REQUIRED, message = null, httpStatus = 426)
        val repository =
            FakeBookingRepository(
                bookingByRef = { AppResult.Failure(refused) },
                ticket = { AppResult.Failure(refused) },
                savedTicket = { BookingFixtures.ticketCode() },
                keptBooking = { KeptBooking(BookingFixtures.heldBooking(status = "CONFIRMED", method = "card"), UPDATE_KEPT_AT) },
            )
        setScreen(language, SeeroThemeName.LakeBurullus, BookingConfirmedViewModel(REF, repository), TicketEntry.Details)
        compose.onNodeWithTag(TICKET_QR_SAVED_TAG).assertExists()
        compose.captureScreenshot("ticket_qr_update_required_${language.tag}")
    }

    /** The booking read, its code not, and none kept: a line and "Try again" where the code goes. */
    @Test
    fun codeFailedArabic() = shootCode(AppLanguage.ARABIC, "ticket_qr_failed") { AppResult.Failure(AppError.Network) }

    @Test
    fun codeFailedEnglish() = shootCode(AppLanguage.ENGLISH, "ticket_qr_failed") { AppResult.Failure(AppError.Network) }

    @Test
    fun codeFailedDarkArabic() =
        shootCode(AppLanguage.ARABIC, "ticket_qr_failed", SeeroThemeName.Dark) { AppResult.Failure(AppError.Network) }

    @Test
    fun codeFailedDarkEnglish() =
        shootCode(AppLanguage.ENGLISH, "ticket_qr_failed", SeeroThemeName.Dark) { AppResult.Failure(AppError.Network) }

    /** Confirmed, but the server has no code for it (its date has passed before the trip was marked done). */
    @Test
    fun codeUnavailableArabic() = shootCode(AppLanguage.ARABIC, "ticket_qr_unavailable") { NOT_AVAILABLE }

    @Test
    fun codeUnavailableEnglish() = shootCode(AppLanguage.ENGLISH, "ticket_qr_unavailable") { NOT_AVAILABLE }

    @Test
    fun codeUnavailableDarkArabic() = shootCode(AppLanguage.ARABIC, "ticket_qr_unavailable", SeeroThemeName.Dark) { NOT_AVAILABLE }

    @Test
    fun codeUnavailableDarkEnglish() = shootCode(AppLanguage.ENGLISH, "ticket_qr_unavailable", SeeroThemeName.Dark) { NOT_AVAILABLE }

    /** A finished trip's why-line ("No boarding code: this trip has already run") in dark (M5-M4 review #3). */
    @Test
    fun detailsPastRateDarkArabic() = shoot(AppLanguage.ARABIC, Case.DetailsPastRate, SeeroThemeName.Dark)

    @Test
    fun detailsPastRateDarkEnglish() = shoot(AppLanguage.ENGLISH, Case.DetailsPastRate, SeeroThemeName.Dark)

    /**
     * What a host's camera reads: the drawn code, captured off the screen and decoded with ZXing, is the server's payload
     * exactly, in both languages (RTL must not mirror it) and both modes (dark must not invert it). The stand-in for a
     * real camera on every build.
     */
    @Test
    fun `the drawn code decodes to the server's payload - Arabic`() = decodesTo(SeeroLocale.Arabic, SeeroThemeName.LakeBurullus)

    @Test
    fun `the drawn code decodes to the server's payload - English dark`() = decodesTo(SeeroLocale.English, SeeroThemeName.Dark)

    private fun decodesTo(
        locale: SeeroLocale,
        theme: SeeroThemeName,
    ) {
        val booking = BookingFixtures.heldBooking(status = "CONFIRMED", method = "card")
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = locale, theme = theme, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), viewModel = viewModel)
            }
        }
        compose.onNodeWithTag(TICKET_QR_REF_TAG).assertTextEquals(REF)
        val bitmap = compose.onNodeWithTag(TICKET_QR_TAG).captureToImage().asAndroidBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)))
        // Not PURE_BARCODE: ZXing takes the hint's presence, whatever its value, and the capture has the card round it.
        val read = QRCodeReader().decode(image, mapOf(DecodeHintType.TRY_HARDER to true))
        assertEquals(BookingFixtures.QR_PAYLOAD, read.text)
    }

    /**
     * The WhatsApp button (user 2026-11-17): a short one-line label, and for screen readers a name that starts with that
     * label and adds the host's (review #9, WCAG 2.5.3 label in name: Voice Access finds it by what it shows).
     */
    @Test
    fun `WhatsApp - short label - its spoken name starts with it and names the host`() {
        val booking = BookingFixtures.heldBooking(status = "CONFIRMED", method = "card", host = BookingFixtures.host("Ashraf El Bahr"))
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), viewModel = viewModel)
            }
        }
        compose.onNodeWithContentDescription("Chat on WhatsApp with Ashraf El Bahr").assertExists()
        // The name starts with what the button shows (the label itself is not read twice).
        assertTrue("Chat on WhatsApp with Ashraf El Bahr".startsWith(SHOWN_WHATSAPP_LABEL))
    }

    /**
     * At twice the font size on the narrowest common phone (review #11): the WhatsApp label wraps and its button grows,
     * nothing is cut off, and the host's phone stays one whole number on its own line.
     */
    @Test
    @Config(qualifiers = "+w320dp")
    fun largeFontArabic() = shootLargeFont(AppLanguage.ARABIC)

    @Test
    @Config(qualifiers = "+w320dp")
    fun largeFontEnglish() = shootLargeFont(AppLanguage.ENGLISH)

    private fun shootLargeFont(language: AppLanguage) {
        val arabic = language == AppLanguage.ARABIC
        val booking =
            BookingFixtures.heldBooking(
                status = "COMPLETED",
                title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
                city = if (arabic) "القاهرة" else "Cairo",
                placeName = if (arabic) "عبد المنعم رياض" else "Abdel Moneim Riad",
                method = "card",
                host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
                canReview = true,
            )
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = LARGE_FONT_SCALE)) {
                ProvideAppLanguage(language) {
                    SeeroTheme(locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English, reducedMotion = true) {
                        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                                BookingConfirmedScreen(
                                    ref = REF,
                                    actions = TicketCallbacks(),
                                    entry = TicketEntry.Details,
                                    viewModel = viewModel,
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag(TICKET_WHATSAPP_TAG).performScrollTo()
        compose.captureScreenshot("ticket_large_font_${language.tag}")
    }

    /** The QR's node says what it is to a screen reader, with the reference. */
    @Test
    fun `the code is described for screen readers`() {
        val booking = BookingFixtures.heldBooking(status = "CONFIRMED", method = "card")
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), viewModel = viewModel)
            }
        }
        compose.onNodeWithContentDescription("Boarding QR code for booking $REF").assertExists()
    }

    /** PX-M1: the ticket spells the day as the date pickers do, whatever the server's `dayLabel` says. */
    @Test
    fun `a Monday is spelled as everywhere else in the app`() {
        val booking =
            BookingFixtures
                .heldBooking(status = "CONFIRMED", method = "card", dayLabel = "الاثنين 12 أكتوبر")
                .copy(date = LocalDate.parse("2026-10-12"))
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ARABIC) {
                SeeroTheme(locale = SeeroLocale.Arabic, reducedMotion = true) {
                    BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), viewModel = viewModel)
                }
            }
        }
        compose.waitForIdle()

        assertTrue(compose.onAllNodesWithText("الاتنين 12\u00A0أكتوبر", substring = true).fetchSemanticsNodes().isNotEmpty())
        compose.onAllNodesWithText("الاثنين", substring = true).assertCountEquals(0)
    }

    /** Cancelled: no code is asked for, and the line says why. */
    @Test
    fun `cancelled - no code and the line says why`() {
        val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = "CANCELLED")) })
        val viewModel = BookingConfirmedViewModel(REF, repository)
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), viewModel = viewModel)
            }
        }
        compose.onNodeWithTag(TICKET_QR_TAG).assertDoesNotExist()
        compose.onNodeWithTag(TICKET_QR_LINE_TAG).assertTextEquals("No boarding code: the booking was cancelled.")
    }

    /** Offline, "Try again" reads the whole ticket again: with the signal back, the full ticket shows. */
    @Test
    fun `offline - Try again with the signal back shows the ticket`() {
        var answer: AppResult<BookingDto> = AppResult.Failure(AppError.Network)
        val repository =
            FakeBookingRepository(
                bookingByRef = { answer },
                savedTicket = { BookingFixtures.ticketCode() },
            )
        val viewModel = BookingConfirmedViewModel(REF, repository)
        compose.setContent {
            SeeroTheme(locale = SeeroLocale.English, reducedMotion = true) {
                BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = TicketEntry.Details, viewModel = viewModel)
            }
        }
        compose.onNodeWithTag(TICKET_QR_SAVED_TAG).assertExists()
        compose.onNodeWithTag(TICKET_MONEY_TAG).assertDoesNotExist()

        answer = AppResult.Success(BookingFixtures.heldBooking(status = "CONFIRMED", method = "card"))
        compose.onNodeWithTag(TICKET_QR_RETRY_TAG).performClick()

        compose.onNodeWithTag(TICKET_MONEY_TAG).assertExists()
        compose.onNodeWithTag(TICKET_QR_SAVED_TAG).assertDoesNotExist()
        compose.onNodeWithTag(TICKET_QR_TAG).assertExists()
    }

    /** M6-M4: no signal and no code kept on the phone: the bar over the traveller and "Try again". */
    @Test
    fun offlineNoTicketArabic() = shootOfflineNoTicket(AppLanguage.ARABIC)

    @Test
    fun offlineNoTicketEnglish() = shootOfflineNoTicket(AppLanguage.ENGLISH)

    private fun shootOfflineNoTicket(language: AppLanguage) {
        reduceSystemMotion()
        val repository = FakeBookingRepository(bookingByRef = { AppResult.Failure(AppError.Network) })
        setScreen(language, SeeroThemeName.LakeBurullus, BookingConfirmedViewModel(REF, repository), TicketEntry.Details)
        compose.captureScreenshot("ticket_offline_no_code_${language.tag}")
    }

    private fun shootOffline(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val repository =
            FakeBookingRepository(
                bookingByRef = { AppResult.Failure(AppError.Network) },
                savedTicket = { BookingFixtures.ticketCode() },
            )
        setScreen(language, theme, BookingConfirmedViewModel(REF, repository), TicketEntry.Details)
        val dark = if (theme == SeeroThemeName.Dark) "_dark" else ""
        compose.captureScreenshot("ticket_qr_offline${dark}_${language.tag}")
    }

    /**
     * MO-M2: a code fetched ahead, two days before its day by the server's clock. It shows, saying the day it boards, never
     * as one to board with now; online (the booking read) and offline (only the code kept on the phone).
     */
    @Test
    fun validOnArabic() = shootValidOn(AppLanguage.ARABIC)

    @Test
    fun validOnEnglish() = shootValidOn(AppLanguage.ENGLISH)

    @Test
    fun validOnDarkArabic() = shootValidOn(AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun validOnDarkEnglish() = shootValidOn(AppLanguage.ENGLISH, SeeroThemeName.Dark)

    @Test
    fun offlineValidOnArabic() = shootValidOn(AppLanguage.ARABIC, offline = true)

    @Test
    fun offlineValidOnEnglish() = shootValidOn(AppLanguage.ENGLISH, offline = true)

    private fun shootValidOn(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        offline: Boolean = false,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val booking =
            BookingFixtures
                .heldBooking(
                    status = "CONFIRMED",
                    title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                    dayLabel = if (arabic) "السبت 21 نوفمبر" else "Sat 21 Nov",
                    city = if (arabic) "القاهرة" else "Cairo",
                    placeName = if (arabic) "عبد المنعم رياض" else "Abdel Moneim Riad",
                    method = "card",
                    host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
                ).copy(date = LocalDate.parse("2026-11-21"))
        val repository =
            if (offline) {
                FakeBookingRepository(
                    bookingByRef = { AppResult.Failure(AppError.Network) },
                    ticket = { AppResult.Failure(AppError.Network) },
                    savedTicket = { BookingFixtures.ticketCode() },
                    ticketClock = { BookingFixtures.BEFORE_TICKET_DAY },
                )
            } else {
                FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }, ticketClock = { BookingFixtures.BEFORE_TICKET_DAY })
            }
        setScreen(language, theme, BookingConfirmedViewModel(REF, repository), TicketEntry.Details)
        compose.onNodeWithTag(TICKET_QR_VALID_ON_TAG).assertExists()
        val dark = if (theme == SeeroThemeName.Dark) "_dark" else ""
        val where = if (offline) "offline_" else ""
        compose.captureScreenshot("ticket_qr_${where}valid_on${dark}_${language.tag}")
    }

    /**
     * MO-M1: no signal, the booking kept on the phone (its details, last current 18 Nov 10:42 Cairo) with the boarding
     * code kept for the bus, and "Last updated" under the code so it is never passed off as live.
     */
    @Test
    fun keptOfflineArabic() = shootKept(AppLanguage.ARABIC)

    @Test
    fun keptOfflineEnglish() = shootKept(AppLanguage.ENGLISH)

    /** MPC-M1: the kept booking brings its discount line back offline. */
    @Test
    fun keptOfflinePromoArabic() = shootKept(AppLanguage.ARABIC, promo = true)

    @Test
    fun keptOfflinePromoEnglish() = shootKept(AppLanguage.ENGLISH, promo = true)

    private fun shootKept(
        language: AppLanguage,
        promo: Boolean = false,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val booking =
            BookingFixtures.heldBooking(
                status = "CONFIRMED",
                title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
                city = if (arabic) "القاهرة" else "Cairo",
                placeName = if (arabic) "عبد المنعم رياض" else "Abdel Moneim Riad",
                method = "card",
                host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
                total = if (promo) PROMO_TOTAL else MoneyDto(amount = 900, currencyCode = "EGP"),
                listTotal = MoneyDto(amount = 900, currencyCode = "EGP"),
                promo = PROMO.takeIf { promo },
            )
        val repository =
            FakeBookingRepository(
                bookingByRef = { AppResult.Failure(AppError.Network) },
                ticket = { AppResult.Failure(AppError.Network) },
                savedTicket = { BookingFixtures.ticketCode() },
                keptBooking = { KeptBooking(booking, Instant.parse("2026-11-18T08:42:00Z")) },
            )
        withCairoClock {
            setScreen(language, SeeroThemeName.LakeBurullus, BookingConfirmedViewModel(REF, repository), TicketEntry.Details)
            compose.waitUntil(
                LOTTIE_LOAD_TIMEOUT_MS,
            ) { compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag(LAST_UPDATED_TAG).assertExists()
            if (promo) compose.onNodeWithTag(TICKET_PROMO_TAG).assertExists()
            compose.captureScreenshot("ticket_kept_offline${if (promo) "_promo" else ""}_${language.tag}")
        }
    }

    /**
     * MO-M3: the details read with the server, then the connection goes. The banner takes the "Last updated" line's place
     * and carries it; WhatsApp, the calendar and the new "Directions to the meeting point" stay; "Cancel booking" (and on
     * a finished trip "Rate your trip") is disabled with its reason, never queued. Shot tall enough for the actions and
     * the disabled cancel under the ticket.
     */
    @Config(qualifiers = "en-w360dp-h2200dp-xhdpi")
    @Test
    fun offlineDetailsArabic() = shootOfflineDetails(AppLanguage.ARABIC)

    @Config(qualifiers = "en-w360dp-h2200dp-xhdpi")
    @Test
    fun offlineDetailsEnglish() = shootOfflineDetails(AppLanguage.ENGLISH)

    @Config(qualifiers = "en-w360dp-h2200dp-xhdpi")
    @Test
    fun offlineRateArabic() = shootOfflineDetails(AppLanguage.ARABIC, completed = true)

    @Config(qualifiers = "en-w360dp-h2200dp-xhdpi")
    @Test
    fun offlineRateEnglish() = shootOfflineDetails(AppLanguage.ENGLISH, completed = true)

    private fun shootOfflineDetails(
        language: AppLanguage,
        completed: Boolean = false,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val booking =
            BookingFixtures
                .heldBooking(
                    status = if (completed) "COMPLETED" else "CONFIRMED",
                    title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                    dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
                    city = if (arabic) "القاهرة" else "Cairo",
                    placeName = if (arabic) "عبد المنعم رياض" else "Abdel Moneim Riad",
                    method = "card",
                    whereToStand = if (arabic) WHERE_AR else WHERE_EN,
                    host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
                    canReview = if (completed) true else null,
                ).let { it.copy(departure = it.departure?.copy(lat = MEETING_LAT, lng = MEETING_LNG)) }
        val connectivity = FakeConnectivity()
        val repository =
            FakeBookingRepository(
                bookingByRef = { AppResult.Success(booking) },
                cancellationQuote = { AppResult.Success(BookingFixtures.quote()) },
                keptBooking = { KeptBooking(booking, Instant.parse("2026-11-18T08:42:00Z")) },
            )
        withCairoClock {
            setScreen(
                language,
                SeeroThemeName.LakeBurullus,
                BookingConfirmedViewModel(REF, repository, connectivity = connectivity),
                TicketEntry.Details,
            )
            compose.waitForIdle()
            connectivity.goOffline()
            compose.waitForIdle()
            if (!completed) {
                compose.waitUntil(
                    LOTTIE_LOAD_TIMEOUT_MS,
                ) { compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty() }
            }
            compose.onNodeWithTag(OFFLINE_BANNER_TAG).assertExists()
            // The way to the bus only while there is one to catch.
            if (completed) {
                compose
                    .onNodeWithTag(
                        TICKET_DIRECTIONS_TAG,
                    ).assertDoesNotExist()
            } else {
                compose.onNodeWithTag(TICKET_DIRECTIONS_TAG).assertExists()
            }
            compose.onNodeWithTag(if (completed) TICKET_RATE_TAG else TICKET_CANCEL_TAG).assertIsNotEnabled()
            compose.captureScreenshot("ticket_details_offline${if (completed) "_rate" else ""}_${language.tag}")
        }
    }

    /** MO-M3 review #4: any maps app takes the `geo:` point, offline ones included, not only Google Maps' web link. */
    @Test
    fun `Directions hands the meeting point to a maps app as a geo intent`() {
        val booking =
            BookingFixtures
                .heldBooking(status = "CONFIRMED", method = "card")
                .let { it.copy(departure = it.departure?.copy(lat = MEETING_LAT, lng = MEETING_LNG)) }
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        setScreen(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, viewModel, TicketEntry.Details)

        compose.onNodeWithTag(TICKET_DIRECTIONS_TAG).performScrollTo().performClick()

        val started = Shadows.shadowOf(RuntimeEnvironment.getApplication()).nextStartedActivity
        assertEquals("geo:$MEETING_LAT,$MEETING_LNG?q=$MEETING_LAT,$MEETING_LNG", started.data.toString())
    }

    /** "Last updated" is the phone's local time: pinned to Cairo's so the goldens do not move with the machine. */
    private fun withCairoClock(block: () -> Unit) {
        val zone = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Africa/Cairo"))
        try {
            block()
        } finally {
            java.util.TimeZone.setDefault(zone)
        }
    }

    private fun shootCode(
        language: AppLanguage,
        golden: String,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        ticket: suspend (String) -> AppResult<TicketCodeDto>,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val booking =
            BookingFixtures.heldBooking(
                status = "CONFIRMED",
                title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
                city = if (arabic) "القاهرة" else "Cairo",
                placeName = if (arabic) "عبد المنعم رياض" else "Abdel Moneim Riad",
                method = "card",
                host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
            )
        val repository = FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }, ticket = ticket)
        setScreen(language, theme, BookingConfirmedViewModel(REF, repository), TicketEntry.Details)
        // A confirmed header: the celebration's file is read off the main thread, as in [shoot].
        compose.waitUntil(LOTTIE_LOAD_TIMEOUT_MS) { compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty() }
        val dark = if (theme == SeeroThemeName.Dark) "_dark" else ""
        compose.captureScreenshot("${golden}${dark}_${language.tag}")
    }

    /** While the booking is read: the header's ground with shimmering places, no status text yet (M3-M14). */
    @Test
    fun loadingArabic() = shootLoading(AppLanguage.ARABIC)

    @Test
    fun loadingEnglish() = shootLoading(AppLanguage.ENGLISH)

    private fun shootLoading(
        language: AppLanguage,
        entry: TicketEntry = TicketEntry.Paid,
    ) {
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { awaitCancellation() }))
        setScreen(language, SeeroThemeName.LakeBurullus, viewModel, entry)
        val prefix = if (entry == TicketEntry.Details) "ticket_details_loading" else "ticket_loading"
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun shootNotFound(language: AppLanguage) {
        val notFound = AppError.Api(code = ApiErrorCodes.NOT_FOUND, message = null, httpStatus = NOT_FOUND_STATUS)
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Failure(notFound) }))
        setScreen(language, SeeroThemeName.LakeBurullus, viewModel, TicketEntry.Details)
        compose.captureScreenshot("ticket_details_not_found_${language.tag}")
    }

    private enum class Case(
        val golden: String,
        val status: String,
        val method: String?,
        val entry: TicketEntry = TicketEntry.Paid,
        val canReview: Boolean? = null,
        val groupLink: String? = null,
        val note: Boolean = false,
        val promo: Boolean = false,
    ) {
        Confirmed("ticket_confirmed", "CONFIRMED", "vodafone_cash"),
        TestCash("ticket_test_cash", "CONFIRMED", "test_cash"),

        /** Released before paying, opened later by its reference (a notification). */
        Cancelled("ticket_cancelled", "CANCELLED", null),
        CancelledWithHost("ticket_cancelled_with_host", "CANCELLED", "card"),

        // MV-M6: opened from a My trips row.
        DetailsUpcoming("ticket_details_upcoming", "CONFIRMED", "card", TicketEntry.Details),
        DetailsPastRate("ticket_details_past_rate", "COMPLETED", "vodafone_cash", TicketEntry.Details, canReview = true),
        DetailsCancelled("ticket_details_cancelled", "CANCELLED", "card", TicketEntry.Details),

        // MW2-M1: the host's WhatsApp group of the date, "Join the trip group" under the host's WhatsApp.
        DetailsGroup("ticket_details_group", "CONFIRMED", "card", TicketEntry.Details, groupLink = GROUP_LINK),

        // MN-M1: "Your note to the host", two lines as written, after where to stand.
        DetailsNote("ticket_details_note", "CONFIRMED", "card", TicketEntry.Details, note = true),

        // MPC-M1: paid with a promo code: "Paid 810 EGP" and the receipt's discount line under it.
        DetailsPromo("ticket_details_promo", "CONFIRMED", "card", TicketEntry.Details, promo = true),
        ;

        val total: MoneyDto get() = if (promo) PROMO_TOTAL else MoneyDto(amount = 900, currencyCode = "EGP")
        val appliedPromo: AppliedPromoDto? get() = PROMO.takeIf { promo }
    }

    private fun shoot(
        language: AppLanguage,
        case: Case,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        // Run before the shot, and the golden's name part for it (the scrolled page).
        act: () -> Unit = {},
        variant: String = "",
    ) {
        val arabic = language == AppLanguage.ARABIC
        val booking =
            BookingFixtures
                .heldBooking(
                    status = case.status,
                    title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                    dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
                    city = if (arabic) "القاهرة" else "Cairo",
                    placeName = if (arabic) "عبد المنعم رياض" else "Abdel Moneim Riad",
                    method = case.method,
                    whereToStand = if (arabic) WHERE_AR else WHERE_EN,
                    host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
                    canReview = case.canReview,
                    total = case.total,
                    listTotal = MoneyDto(amount = 900, currencyCode = "EGP"),
                    promo = case.appliedPromo,
                ).let {
                    // The fixture drops the host off an unpaid status, as the server does; this case puts it back.
                    if (case ==
                        Case.CancelledWithHost
                    ) {
                        it.copy(host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"))
                    } else {
                        it
                    }
                }.copy(
                    groupLink = case.groupLink,
                    note =
                        if (!case.note) {
                            null
                        } else if (arabic) {
                            NOTE_AR
                        } else {
                            NOTE_EN
                        },
                )
        val viewModel = BookingConfirmedViewModel(REF, FakeBookingRepository(bookingByRef = { AppResult.Success(booking) }))
        setScreen(language, theme, viewModel, case.entry)
        if (case.status == "CONFIRMED") {
            // The celebration's file is read off the main thread: idle alone would shoot its empty box.
            compose.waitUntil(
                LOTTIE_LOAD_TIMEOUT_MS,
            ) { compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty() }
        }
        act()
        val dark = if (theme == SeeroThemeName.Dark) "_dark" else ""
        compose.captureScreenshot("${case.golden}$variant${dark}_${language.tag}")
    }

    private fun scrollTicket() {
        compose.onNode(hasScrollAction()).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, TICKET_SCROLL_PX) }
        compose.waitForIdle()
    }

    private fun setScreen(
        language: AppLanguage,
        theme: SeeroThemeName,
        viewModel: BookingConfirmedViewModel,
        entry: TicketEntry = TicketEntry.Paid,
    ) {
        val arabic = language == AppLanguage.ARABIC
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = theme,
                    reducedMotion = true,
                ) {
                    // The app's Scaffold sets onBackground as the content colour; a bare test root does not.
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            BookingConfirmedScreen(
                                ref = REF,
                                actions = TicketCallbacks(),
                                entry = entry,
                                viewModel = viewModel,
                            )
                        }
                    }
                }
            }
        }
    }

    /** A lifecycle the test moves by hand, starting resumed (the screen in front). */
    private class TestLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this).apply { currentState = Lifecycle.State.RESUMED }
        override val lifecycle: Lifecycle get() = registry
    }

    private companion object {
        /** Past the teal header (about 300dp at xhdpi), so the bar has turned solid over the rows. */
        const val TICKET_SCROLL_PX = 640f

        const val REF = "BRL-7K4M2X9P"

        // MPC-M1: 900 before the code, 90 off.
        val PROMO_TOTAL = MoneyDto(amount = 810, currencyCode = "EGP")
        val PROMO = AppliedPromoDto("SUMMER25", MoneyDto(amount = 90, currencyCode = "EGP"))

        // When the ticket under the update gate was last confirmed by the server (MU-M1).
        val UPDATE_KEPT_AT: Instant = Instant.parse("2026-11-19T08:42:00Z")
        const val LOTTIE_LOAD_TIMEOUT_MS = 10_000L
        const val GROUP_LINK = "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv"
        const val NOTE_EN = "Two kids, one is 4.\nVegetarian food if possible."
        const val NOTE_AR = "معانا طفلين، واحد عنده ٤ سنين.\nوعايزين أكل نباتي لو ينفع."

        /** The WhatsApp button's visible label (`ticket_whatsapp_short`, en). */
        const val SHOWN_WHATSAPP_LABEL = "Chat on WhatsApp"

        /** Android's largest font size step. */
        const val LARGE_FONT_SCALE = 2f
        const val NOT_FOUND_STATUS = 404

        /** Abdel Moneim Riad, Cairo: where the fixture's bus leaves (MO-M3's directions). */
        const val MEETING_LAT = 30.0478
        const val MEETING_LNG = 31.2336
        val NOT_AVAILABLE =
            AppResult.Failure(AppError.Api(ApiErrorCodes.CONFLICT, null, httpStatus = 409, reason = "TICKET_NOT_AVAILABLE"))
        const val WHERE_EN =
            "Abdel Moneim Riad terminal, the bus bay behind the Ramses Hilton. The bus is white with a red stripe and a " +
                "paper sign: البرلس."
        const val WHERE_AR = "موقف عبد المنعم رياض، رصيف الأتوبيسات خلف رمسيس هيلتون. الأتوبيس أبيض بخط أحمر وعليه ورقة مكتوب فيها: البرلس."
    }
}
