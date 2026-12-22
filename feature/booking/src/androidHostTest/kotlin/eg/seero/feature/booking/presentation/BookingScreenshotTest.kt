package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.testing.captureFullScreen
import eg.seero.core.testing.captureScreenshot
import eg.seero.core.testing.reduceSystemMotion
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.BookingFixtures.SLUG
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.PickupFixtures
import eg.seero.feature.booking.model.BookingDepartureDto
import kotlinx.coroutines.awaitCancellation
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Date + party × {ar, en} × {loading, loaded, no seats, back from an expired hold}, driven through
 * the real view model with a fake repository. The held seats are in `HoldScreenshotTest`.
 *
 * - loading: the bar, title and button are drawn while the trip loads.
 * - loaded: the date picked on the trip page selected, a party of 2 and the guest filled in, so the
 *   coral button is live.
 * - hold expired: back from held seats that ran out, on a date with fewer seats than the policy allows.
 * - hold blocked (MB-M1): the hold came back `HOLD_BLOCKED` with 5 hours left; the bar says why, when and what
 *   still works, with no button; light and dark.
 * - no seats: the hold came back `NO_SEATS_AVAILABLE` and the re-read dates show every D3 reason
 *   (cancelled, sold out, booking closed) next to the open ones; the error sits above the button.
 *
 * The form screens are shot on a tall screen so the whole form is in one golden.
 *
 * Record: `./gradlew :feature:booking:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
class BookingScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var deviceLocale: Locale

    @Before
    fun setUp() {
        deviceLocale = Locale.getDefault()
        compose.mainClock.autoAdvance = false
    }

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    // MN-M1: the note to the host, written (two lines, Arabic and English), and over 500 characters (the error, no hold).
    @Test
    fun noteArabic() = snapNote(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن", NOTE_AR)

    @Test
    fun noteEnglish() = snapNote(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan", NOTE_EN)

    @Test
    fun noteDarkArabic() = snapNote(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن", NOTE_AR, SeeroThemeName.Dark)

    @Test
    fun noteDarkEnglish() = snapNote(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan", NOTE_EN, SeeroThemeName.Dark)

    @Test
    fun noteTooLongArabic() = snapNote(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن", "أ".repeat(NOTE_OVER))

    @Test
    fun noteTooLongEnglish() = snapNote(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan", "a".repeat(NOTE_OVER))

    @Config(qualifiers = "en-w360dp-h640dp-xhdpi")
    @Test
    fun loadingArabic() = snapLoading(AppLanguage.ARABIC)

    @Config(qualifiers = "en-w360dp-h640dp-xhdpi")
    @Test
    fun loadingEnglish() = snapLoading(AppLanguage.ENGLISH)

    @Test
    fun loadedArabic() = snapLoaded(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن")

    @Test
    fun loadedEnglish() = snapLoaded(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan")

    @Test
    fun noSeatsArabic() = snapNoSeats(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن")

    @Test
    fun noSeatsEnglish() = snapNoSeats(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan")

    @Test
    fun holdExpiredArabic() = snapHoldExpired(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن")

    @Test
    fun holdExpiredEnglish() = snapHoldExpired(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan")

    /** Multi-day (M4-B0b, M4-M1a review #7): each date row names the day it is back. */
    @Test
    fun multiDayArabic() =
        snapLoaded(AppLanguage.ARABIC, "ليلة في الصحرا البيضا", "ندى حسن", prefix = "booking_multi_day", overnight = true)

    @Test
    fun multiDayEnglish() =
        snapLoaded(AppLanguage.ENGLISH, "A night in the White Desert", "Nada Hassan", prefix = "booking_multi_day", overnight = true)

    @Test
    fun holdBlockedArabic() = snapHoldBlocked(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن")

    @Test
    fun holdBlockedEnglish() = snapHoldBlocked(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan")

    @Test
    fun holdBlockedDarkArabic() = snapHoldBlocked(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن", SeeroThemeName.Dark)

    @Test
    fun holdBlockedDarkEnglish() = snapHoldBlocked(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan", SeeroThemeName.Dark)

    /** The form's skeleton in dark mode (M3-M14). */
    @Test
    fun loadingDarkArabic() = snapLoading(AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test
    fun loadingDarkEnglish() = snapLoading(AppLanguage.ENGLISH, SeeroThemeName.Dark)

    /** M6-M4: the trip could not be read for want of a network: the traveller over "Try again", the Hold bar disabled. */
    @Test
    fun offlineArabic() = snapOffline(AppLanguage.ARABIC)

    @Test
    fun offlineEnglish() = snapOffline(AppLanguage.ENGLISH)

    /** MK-M1: a trip with two pickup points, Nasr City picked, each with its time on the date picked. */
    @Test
    fun pickupsArabic() = snapPickups(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن")

    @Test
    fun pickupsEnglish() = snapPickups(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan")

    /** MK-M1 edge: the server refused the pickup (taken off meanwhile); the trip read again, the bar asks for one anew. */
    @Test
    fun pickupChangedArabic() = snapPickups(AppLanguage.ARABIC, "الفجر على بحيرة البرلس", "ندى حسن", refused = true)

    @Test
    fun pickupChangedEnglish() = snapPickups(AppLanguage.ENGLISH, "Dawn on Lake Burullus", "Nada Hassan", refused = true)

    private fun snapPickups(
        language: AppLanguage,
        title: String,
        name: String,
        refused: Boolean = false,
    ) {
        val english = language == AppLanguage.ENGLISH
        val tahrir = PickupFixtures.TAHRIR.let { if (english) it.copy(placeName = "Tahrir Square", city = "Cairo") else it }
        val nasr = PickupFixtures.NASR_CITY.let { if (english) it.copy(placeName = "City Stars", city = "Nasr City") else it }
        val trip =
            PickupFixtures.twoPickups(BookingFixtures.trip(title = title)).copy(pickups = listOf(tahrir, nasr))
        val repo =
            FakeBookingRepository(
                tripBySlug = { AppResult.Success(trip) },
                departuresFor = { AppResult.Success(BookingFixtures.saturdays()) },
                placeHold = {
                    AppResult.Failure(AppError.Api(ApiErrorCodes.VALIDATION_FAILED, null, BAD_REQUEST, reason = "PICKUP_UNKNOWN"))
                },
            )
        val vm = BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore())
        show(language, vm)
        compose.runOnUiThread {
            vm.increaseParty()
            vm.setGuestName(name)
            vm.setGuestPhone("010 1234 5678")
            vm.selectPickup(nasr.id)
            if (refused) vm.placeHold()
        }
        capture(if (refused) "booking_pickup_changed" else "booking_pickups", language)
    }

    private fun snapOffline(language: AppLanguage) {
        reduceSystemMotion()
        val repo =
            FakeBookingRepository(
                tripBySlug = { AppResult.Failure(AppError.Network) },
                departuresFor = { AppResult.Failure(AppError.Network) },
            )
        show(language, BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore()))
        capture("booking_offline", language)
    }

    private fun snapLoading(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val repo = FakeBookingRepository(tripBySlug = { awaitCancellation() }, departuresFor = { awaitCancellation() })
        show(language, BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore()), theme)
        capture(if (theme == SeeroThemeName.Dark) "booking_loading_dark" else "booking_loading", language)
    }

    private fun snapLoaded(
        language: AppLanguage,
        title: String,
        name: String,
        prefix: String = "booking_loaded",
        overnight: Boolean = false,
    ) {
        // One night away: back the day after each departure.
        val dates = BookingFixtures.saturdays().map { if (overnight) it.copy(returnDate = it.date.plus(1, DateTimeUnit.DAY)) else it }
        val repo =
            FakeBookingRepository(
                tripBySlug = { AppResult.Success(BookingFixtures.trip(title = title, dates = dates)) },
                departuresFor = { AppResult.Success(dates) },
            )
        val vm = BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore())
        show(language, vm)
        compose.runOnUiThread {
            vm.increaseParty()
            vm.setGuestName(name)
            vm.setGuestPhone("010 1234 5678")
        }
        capture(prefix, language)
    }

    private fun snapNote(
        language: AppLanguage,
        title: String,
        name: String,
        note: String,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val repo =
            FakeBookingRepository(
                tripBySlug = { AppResult.Success(BookingFixtures.trip(title = title)) },
                departuresFor = { AppResult.Success(BookingFixtures.saturdays()) },
            )
        val vm = BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore())
        show(language, vm, theme)
        compose.runOnUiThread {
            vm.increaseParty()
            vm.setGuestName(name)
            vm.setGuestPhone("010 1234 5678")
            vm.setNote(note)
        }
        val prefix =
            when {
                note.length == NOTE_OVER -> "booking_note_too_long"
                theme == SeeroThemeName.Dark -> "booking_note_dark"
                else -> "booking_note"
            }
        capture(prefix, language)
    }

    private fun snapNoSeats(
        language: AppLanguage,
        title: String,
        name: String,
    ) {
        var dates = BookingFixtures.saturdays()
        val repo =
            FakeBookingRepository(
                tripBySlug = { AppResult.Success(BookingFixtures.trip(title = title)) },
                departuresFor = { AppResult.Success(dates) },
                placeHold = { AppResult.Failure(AppError.Api(ApiErrorCodes.NO_SEATS_AVAILABLE, null, CONFLICT)) },
            )
        val vm = BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore())
        show(language, vm)
        dates = everyReason(dates)
        compose.runOnUiThread {
            vm.setGuestName(name)
            vm.setGuestPhone("010 1234 5678")
            vm.placeHold()
        }
        // The refusal opens the error sheet (ERR-M1), a second window: the whole screen shows it over the re-read dates.
        capture("booking_no_seats", language, full = true)
    }

    /**
     * Back from a hold that ran out, on the date with only 2 seats left: the expiry notice above the
     * button, the stepper capped at 2 with the "only 2 seats" note.
     */
    private fun snapHoldExpired(
        language: AppLanguage,
        title: String,
        name: String,
    ) {
        val repo =
            FakeBookingRepository(
                tripBySlug = { AppResult.Success(BookingFixtures.trip(title = title)) },
                departuresFor = { AppResult.Success(BookingFixtures.saturdays()) },
            )
        val vm = BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore())
        show(language, vm)
        compose.runOnUiThread {
            repeat(3) { vm.increaseParty() }
            vm.setGuestName(name)
            vm.setGuestPhone("010 1234 5678")
            vm.onHoldEnded(expired = true)
        }
        capture("booking_hold_expired", language)
    }

    /** `HOLD_BLOCKED` with `retryAfter` 5 hours, on a clock that stands still so the golden always says "5 hours". */
    private fun snapHoldBlocked(
        language: AppLanguage,
        title: String,
        name: String,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val repo =
            FakeBookingRepository(
                tripBySlug = { AppResult.Success(BookingFixtures.trip(title = title)) },
                departuresFor = { AppResult.Success(BookingFixtures.saturdays()) },
                placeHold = {
                    AppResult.Failure(AppError.Api(ApiErrorCodes.HOLD_BLOCKED, null, FORBIDDEN, retryAfterSeconds = FIVE_HOURS_S))
                },
            )
        val stoppedClock =
            object : Clock {
                override fun now(): Instant = Instant.parse("2026-11-13T10:00:00Z")
            }
        val vm = BookingViewModel(SLUG, "dep-2", repo, FakeActiveHoldStore(), stoppedClock)
        show(language, vm, theme)
        compose.runOnUiThread {
            vm.increaseParty()
            vm.setGuestName(name)
            vm.setGuestPhone("010 1234 5678")
            vm.placeHold()
        }
        capture(if (theme == SeeroThemeName.Dark) "booking_hold_blocked_dark" else "booking_hold_blocked", language)
    }

    /** dep-1 cancelled (it was also full), dep-2 just sold out, dep-3 sold out, dep-4 booking closed. */
    private fun everyReason(dates: List<BookingDepartureDto>) =
        dates.map {
            when (it.id) {
                "dep-1" -> it.copy(seatsRemaining = 0, soldOut = true, bookable = false, unavailableReason = "CANCELLED")
                "dep-2" -> it.copy(seatsRemaining = 0, soldOut = true, bookable = false, unavailableReason = "SOLD_OUT")
                "dep-4" -> it.copy(bookable = false, unavailableReason = "CLOSED")
                else -> it
            }
        } + BookingFixtures.saturdays().first().copy(id = "dep-5", date = kotlinx.datetime.LocalDate(2026, 11, 7))

    private fun show(
        language: AppLanguage,
        viewModel: BookingViewModel,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) = setContent(language, theme) {
        BookingScreen(slug = SLUG, departureId = "dep-2", onBack = {}, onHeld = { _, _ -> }, viewModel = viewModel)
    }

    private fun setContent(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                    // The app's tab Scaffold sets onBackground as the content colour; a bare test root does not, so dark
                    // shots would draw uncoloured text black on the dark page (light goldens keep their recorded black).
                    CompositionLocalProvider(
                        LocalContentColor provides
                            if (theme == SeeroThemeName.Dark) MaterialTheme.colorScheme.onBackground else LocalContentColor.current,
                    ) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun capture(
        prefix: String,
        language: AppLanguage,
        full: Boolean = false,
    ) {
        compose.waitForIdle()
        // Let colour animations (the button's fill, a sheet sliding up) settle; the clock is paused.
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        if (full) {
            // The sheet's window opens on the frame after the refusal lands, then slides up: settle once more.
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(SETTLE_MS)
            compose.waitForIdle()
        }
        if (full) compose.captureFullScreen("${prefix}_${language.tag}") else compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private companion object {
        const val SETTLE_MS = 1_000L
        const val CONFLICT = 409
        const val BAD_REQUEST = 400
        const val FORBIDDEN = 403
        const val FIVE_HOURS_S = 5 * 3_600L
        const val NOTE_OVER = 501
        const val NOTE_AR = "معانا طفلين، واحد عنده ٤ سنين.\nوعايزين أكل نباتي لو ينفع."
        const val NOTE_EN = "Two kids, one is 4.\nVegetarian food if possible."
    }
}
