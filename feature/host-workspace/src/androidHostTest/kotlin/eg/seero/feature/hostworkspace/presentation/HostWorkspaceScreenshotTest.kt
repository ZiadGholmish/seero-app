package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.captureFullScreen
import eg.seero.core.testing.captureScreenshot
import eg.seero.core.testing.reduceSystemMotion
import eg.seero.feature.hostworkspace.data.sampleDeparture
import eg.seero.feature.hostworkspace.data.sampleDepartures
import eg.seero.feature.hostworkspace.data.sampleLowBookings
import eg.seero.feature.hostworkspace.data.sampleMe
import eg.seero.feature.hostworkspace.data.sampleTravellers
import eg.seero.feature.hostworkspace.model.HostBroadcastDto
import eg.seero.feature.hostworkspace.model.HostDepartureStatus
import eg.seero.feature.hostworkspace.model.HostDepartureSummaryDto
import eg.seero.feature.hostworkspace.presentation.components.LowBookingsCard
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * M5-M1, host mode × {ar, en} (× dark for the main screens): the sign-in (and refused), the forced password change, the
 * departure picker, the host's profile, the manifest (stat tiles, seat bar with held seats, who's on the bus, the
 * sticky broadcast; a "check the list" notice; a called-off date), the broadcast sheet (write, then confirm refused as
 * too soon), the manual booking form (filled, then the key reused), mark paid, suspended and not available. Drawn from
 * the stateless content, the sheets without their window.
 *
 * Record: `./gradlew :feature:host-workspace:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class HostWorkspaceScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val signedIn = SessionState.SignedIn(accountName = null, profileComplete = true, providers = emptySet())

    // ---------- sign-in ----------

    private val refused = HostSignInUiState(email = "ashraf@example.com", problem = HostSignInProblem.Refused)
    private val changing =
        HostSignInUiState(
            step = HostSignInStep.ChangePassword,
            email = "ashraf@example.com",
            newPassword = "short",
            confirmPassword = "short",
            checked = true,
        )

    @Test fun signInAr() = shoot("host_sign_in", AppLanguage.ARABIC) { HostSignInContent(HostSignInUiState(), HostSignInActions()) }

    @Test fun signInEn() = shoot("host_sign_in", AppLanguage.ENGLISH) { HostSignInContent(HostSignInUiState(), HostSignInActions()) }

    @Test fun signInDarkAr() =
        shoot(
            "host_sign_in_dark",
            AppLanguage.ARABIC,
            dark = true,
            full = true,
        ) { HostSignInContent(refused, HostSignInActions()) }

    @Test fun signInDarkEn() =
        shoot(
            "host_sign_in_dark",
            AppLanguage.ENGLISH,
            dark = true,
            full = true,
        ) { HostSignInContent(refused, HostSignInActions()) }

    @Test fun signInRefusedAr() =
        shoot("host_sign_in_refused", AppLanguage.ARABIC, full = true) {
            HostSignInContent(refused, HostSignInActions())
        }

    @Test fun signInRefusedEn() =
        shoot("host_sign_in_refused", AppLanguage.ENGLISH, full = true) {
            HostSignInContent(refused, HostSignInActions())
        }

    @Test fun changeAr() = shoot("host_change_password", AppLanguage.ARABIC) { HostSignInContent(changing, HostSignInActions()) }

    @Test fun changeEn() = shoot("host_change_password", AppLanguage.ENGLISH) { HostSignInContent(changing, HostSignInActions()) }

    @Test fun changeDarkAr() =
        shoot("host_change_password_dark", AppLanguage.ARABIC, dark = true) {
            HostSignInContent(changing, HostSignInActions())
        }

    @Test fun changeDarkEn() =
        shoot("host_change_password_dark", AppLanguage.ENGLISH, dark = true) {
            HostSignInContent(changing, HostSignInActions())
        }

    // ---------- the shell ----------

    private fun home(
        access: HostAccess = HostAccess.Ready(sampleMe()),
        departures: HostDepartures = HostDepartures.Loaded(sampleDepartures()),
    ) = HostHomeUiState(session = signedIn, access = access, departures = departures)

    /** M6-M4: who the host is could not be read for want of a network: the bar, then the traveller (still). */
    @Test fun accessOfflineAr() {
        reduceSystemMotion()
        shoot("host_access_offline", AppLanguage.ARABIC) { Home(home(access = HostAccess.Failed(AppError.Network)), HostTab.Departures) }
    }

    @Test fun accessOfflineEn() {
        reduceSystemMotion()
        shoot("host_access_offline", AppLanguage.ENGLISH) { Home(home(access = HostAccess.Failed(AppError.Network)), HostTab.Departures) }
    }

    @Test fun departuresAr() = shoot("host_departures", AppLanguage.ARABIC) { Home(home(), HostTab.Departures) }

    @Test fun departuresEn() = shoot("host_departures", AppLanguage.ENGLISH) { Home(home(), HostTab.Departures) }

    @Test fun departuresDarkAr() = shoot("host_departures_dark", AppLanguage.ARABIC, dark = true) { Home(home(), HostTab.Departures) }

    @Test fun departuresDarkEn() = shoot("host_departures_dark", AppLanguage.ENGLISH, dark = true) { Home(home(), HostTab.Departures) }

    /**
     * M6-M6, each date's seat bar at its edges: a sold-out date (one solid bar), a 60-seat bus with held seats (the
     * compact bar never draws per-seat cells), a called-off date that had bookings (muted), and a completed one. The
     * day and title are the server's, in the request's language.
     */
    private fun fill(arabic: Boolean): List<HostDepartureSummaryDto> {
        fun row(
            id: String,
            date: String,
            day: String,
            dayEn: String,
            status: String,
            booked: Int,
            held: Int,
            capacity: Int,
        ) = HostDepartureSummaryDto(
            id = id,
            date = date,
            dayLabel = if (arabic) day else dayEn,
            departTime = "05:00",
            status = status,
            tripSlug = "burullus-dawn-boat",
            tripTitle = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
            seatsBooked = booked,
            seatsHeld = held,
            capacity = capacity,
        )
        return listOf(
            row("full", "2026-11-21", "السبت 21 نوفمبر", "Sat 21 Nov", HostDepartureStatus.OPEN, booked = 18, held = 0, capacity = 18),
            row("bus", "2026-11-22", "الأحد 22 نوفمبر", "Sun 22 Nov", HostDepartureStatus.OPEN, booked = 37, held = 5, capacity = 60),
            row("off", "2026-11-28", "السبت 28 نوفمبر", "Sat 28 Nov", HostDepartureStatus.CANCELLED, booked = 9, held = 0, capacity = 18),
            row(
                "done",
                "2026-11-20",
                "الجمعة 20 نوفمبر",
                "Fri 20 Nov",
                HostDepartureStatus.COMPLETED,
                booked = 12,
                held = 0,
                capacity = 18,
            ),
        )
    }

    @Test fun departuresFillAr() =
        shoot("host_departures_fill", AppLanguage.ARABIC) {
            Home(home(departures = HostDepartures.Loaded(fill(arabic = true))), HostTab.Departures)
        }

    @Test fun departuresFillEn() =
        shoot("host_departures_fill", AppLanguage.ENGLISH) {
            Home(home(departures = HostDepartures.Loaded(fill(arabic = false))), HostTab.Departures)
        }

    @Test fun departuresFillDarkAr() =
        shoot("host_departures_fill_dark", AppLanguage.ARABIC, dark = true) {
            Home(home(departures = HostDepartures.Loaded(fill(arabic = true))), HostTab.Departures)
        }

    @Test fun departuresFillDarkEn() =
        shoot("host_departures_fill_dark", AppLanguage.ENGLISH, dark = true) {
            Home(home(departures = HostDepartures.Loaded(fill(arabic = false))), HostTab.Departures)
        }

    /** M6-M6: the seat bar adds nothing to a screen reader; the card reads its counts once, from the text. */
    @Test
    fun dateCardReadsItsSeatsOnce() {
        val departure = sampleDepartures().first()
        show(AppLanguage.ENGLISH) { Home(home(), HostTab.Departures) }
        val card = compose.onNodeWithTag(departureRowTag(departure.id)).fetchSemanticsNode()
        val described = card.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        assertTrue(described.isEmpty(), "the card's bar must not add a description: $described")
        val seats =
            card.config
                .getOrNull(SemanticsProperties.Text)
                .orEmpty()
                .map { it.text }
                .filter { "of 18 booked" in it }
        assertEquals(listOf("14 of 18 booked · 2 held, not paid yet"), seats)
    }

    @Test fun departuresLoadingAr() =
        shoot("host_departures_loading", AppLanguage.ARABIC) {
            Home(home(departures = HostDepartures.Loading), HostTab.Departures)
        }

    @Test fun departuresEmptyEn() =
        shoot("host_departures_empty", AppLanguage.ENGLISH) {
            Home(home(departures = HostDepartures.Loaded(emptyList())), HostTab.Departures)
        }

    @Test fun profileAr() = shoot("host_profile", AppLanguage.ARABIC) { Home(home(), HostTab.Profile) }

    @Test fun profileEn() =
        shoot("host_profile", AppLanguage.ENGLISH) {
            Home(home(access = HostAccess.Ready(sampleMe(name = "Ashraf El Bahr"))), HostTab.Profile)
        }

    /** MGH-M1: host mode on the account's own sign-in (a guide who runs a host): no "Sign out of host mode". */
    @Test fun profileOnAccountAr() =
        shoot("host_profile_on_account", AppLanguage.ARABIC) { Home(home().copy(onAccountSignIn = true), HostTab.Profile) }

    @Test fun profileOnAccountEn() =
        shoot("host_profile_on_account", AppLanguage.ENGLISH) {
            Home(home(access = HostAccess.Ready(sampleMe(name = "Ashraf El Bahr"))).copy(onAccountSignIn = true), HostTab.Profile)
        }

    @Test fun suspendedAr() = shoot("host_suspended", AppLanguage.ARABIC) { Home(home(access = HostAccess.Suspended), HostTab.Departures) }

    @Test fun suspendedEn() = shoot("host_suspended", AppLanguage.ENGLISH) { Home(home(access = HostAccess.Suspended), HostTab.Departures) }

    @Test fun suspendedDarkAr() =
        shoot("host_suspended_dark", AppLanguage.ARABIC, dark = true) {
            Home(home(access = HostAccess.Suspended), HostTab.Departures)
        }

    @Test fun suspendedDarkEn() =
        shoot("host_suspended_dark", AppLanguage.ENGLISH, dark = true) {
            Home(home(access = HostAccess.Suspended), HostTab.Departures)
        }

    // ---------- the manifest ----------

    private val lastBroadcast =
        HostBroadcastDto(lastSentAt = "2026-11-19T19:12:00+02:00", recipients = 9, nextAllowedAt = "2026-11-19T19:42:00+02:00")
    private val loaded = HostDepartureUiState(load = ManifestLoad.Loaded(sampleDeparture(broadcast = lastBroadcast)))
    private val checkList = loaded.copy(notice = ManifestNotice.CheckList)
    private val cancelled =
        HostDepartureUiState(load = ManifestLoad.Loaded(sampleDeparture(status = HostDepartureStatus.CANCELLED, seatsHeld = 0)))

    // ---------- too few bookings (ML-M1) ----------

    private fun low(
        state: String,
        asked: Boolean = false,
        open: Boolean = asked,
    ) = HostDepartureUiState(
        load = ManifestLoad.Loaded(sampleDeparture(lowBookings = sampleLowBookings(state, asked))),
        answersUntil = Instant.parse("2026-11-20T18:00:00Z").takeIf { open },
    )

    @Test fun lowBelowAr() =
        shoot(
            "host_low_below",
            AppLanguage.ARABIC,
        ) { HostDepartureContent(low("BELOW_MINIMUM"), HostDepartureActions()) }

    @Test fun lowBelowEn() =
        shoot(
            "host_low_below",
            AppLanguage.ENGLISH,
        ) { HostDepartureContent(low("BELOW_MINIMUM"), HostDepartureActions()) }

    @Test fun lowSentAr() =
        shoot("host_low_sent", AppLanguage.ARABIC) { HostDepartureContent(low("CHOICE_SENT", asked = true), HostDepartureActions()) }

    @Test fun lowSentEn() =
        shoot("host_low_sent", AppLanguage.ENGLISH) { HostDepartureContent(low("CHOICE_SENT", asked = true), HostDepartureActions()) }

    @Test fun lowSentDarkAr() =
        shoot("host_low_sent_dark", AppLanguage.ARABIC, dark = true) {
            HostDepartureContent(low("CHOICE_SENT", asked = true), HostDepartureActions())
        }

    @Test fun lowSentDarkEn() =
        shoot("host_low_sent_dark", AppLanguage.ENGLISH, dark = true) {
            HostDepartureContent(low("CHOICE_SENT", asked = true), HostDepartureActions())
        }

    /** The card alone at 2× text: in the page the sticky foot covers most of it. */
    @Config(fontScale = 2f, qualifiers = "en-w360dp-h1100dp-xhdpi")
    @Test
    fun lowSentLargeAr() =
        shoot("host_low_sent_large", AppLanguage.ARABIC) {
            LowBookingsCard(sampleLowBookings("CHOICE_SENT", asked = true), Instant.parse("2026-11-20T18:00:00Z"))
        }

    @Config(fontScale = 2f, qualifiers = "en-w360dp-h1100dp-xhdpi")
    @Test
    fun lowSentLargeEn() =
        shoot("host_low_sent_large", AppLanguage.ENGLISH) {
            LowBookingsCard(sampleLowBookings("CHOICE_SENT", asked = true), Instant.parse("2026-11-20T18:00:00Z"))
        }

    /** Past `answerBy`, while staff reach those left: no "until". */
    @Test fun lowSentOverAr() =
        shoot("host_low_sent_over", AppLanguage.ARABIC) {
            HostDepartureContent(low("CHOICE_SENT", asked = true, open = false), HostDepartureActions())
        }

    @Test fun lowSentOverEn() =
        shoot("host_low_sent_over", AppLanguage.ENGLISH) {
            HostDepartureContent(low("CHOICE_SENT", asked = true, open = false), HostDepartureActions())
        }

    @Test fun lowHandAr() =
        shoot("host_low_hand", AppLanguage.ARABIC) { HostDepartureContent(low("HAND_BOOKED_LEFT", asked = true), HostDepartureActions()) }

    @Test fun lowHandEn() =
        shoot("host_low_hand", AppLanguage.ENGLISH) { HostDepartureContent(low("HAND_BOOKED_LEFT", asked = true), HostDepartureActions()) }

    /** The list: each state on its date, the last one a state this build does not know. */
    private val lowList =
        HostDepartures.Loaded(
            listOf("BELOW_MINIMUM", "KEPT_RUNNING", "HAND_BOOKED_LEFT", "A_STATE_FROM_LATER").mapIndexed { index, state ->
                sampleDepartures().first().copy(id = "low-$index", lowBookings = sampleLowBookings(state))
            },
        )

    @Test fun departuresLowAr() = shoot("host_departures_low", AppLanguage.ARABIC) { Home(home(departures = lowList), HostTab.Departures) }

    @Test fun departuresLowEn() = shoot("host_departures_low", AppLanguage.ENGLISH) { Home(home(departures = lowList), HostTab.Departures) }

    @Test fun manifestAr() = shoot("host_manifest", AppLanguage.ARABIC) { HostDepartureContent(loaded, HostDepartureActions()) }

    @Test fun manifestEn() = shoot("host_manifest", AppLanguage.ENGLISH) { HostDepartureContent(loaded, HostDepartureActions()) }

    @Test fun manifestDarkAr() =
        shoot("host_manifest_dark", AppLanguage.ARABIC, dark = true) {
            HostDepartureContent(loaded, HostDepartureActions())
        }

    @Test fun manifestDarkEn() =
        shoot("host_manifest_dark", AppLanguage.ENGLISH, dark = true) {
            HostDepartureContent(loaded, HostDepartureActions())
        }

    @Test fun manifestCheckListAr() =
        shoot("host_manifest_check_list", AppLanguage.ARABIC) {
            HostDepartureContent(checkList, HostDepartureActions())
        }

    @Test fun manifestCheckListEn() =
        shoot("host_manifest_check_list", AppLanguage.ENGLISH) {
            HostDepartureContent(checkList, HostDepartureActions())
        }

    @Test fun manifestCancelledAr() =
        shoot("host_manifest_cancelled", AppLanguage.ARABIC) {
            HostDepartureContent(cancelled, HostDepartureActions())
        }

    @Test fun manifestCancelledEn() =
        shoot("host_manifest_cancelled", AppLanguage.ENGLISH) {
            HostDepartureContent(cancelled, HostDepartureActions())
        }

    @Test
    fun manifestLockedAr() =
        shoot("host_manifest_locked", AppLanguage.ARABIC) {
            HostDepartureContent(loaded.copy(broadcastLockedUntil = Instant.parse("2026-11-19T17:42:00Z")), HostDepartureActions())
        }

    @Test fun manifestLoadingEn() =
        shoot("host_manifest_loading", AppLanguage.ENGLISH) {
            HostDepartureContent(HostDepartureUiState(), HostDepartureActions())
        }

    @Test
    fun manifestFailedAr() {
        // M6-M4: a network failure shows the traveller; its still frame, as reduced motion draws it.
        reduceSystemMotion()
        shoot("host_manifest_failed", AppLanguage.ARABIC) {
            HostDepartureContent(HostDepartureUiState(load = ManifestLoad.Failed(AppError.Network)), HostDepartureActions())
        }
    }

    @Test fun notAvailableAr() =
        shoot("host_not_available", AppLanguage.ARABIC) {
            HostDepartureContent(HostDepartureUiState(load = ManifestLoad.NotAvailable), HostDepartureActions())
        }

    @Test fun notAvailableEn() =
        shoot("host_not_available", AppLanguage.ENGLISH) {
            HostDepartureContent(HostDepartureUiState(load = ManifestLoad.NotAvailable), HostDepartureActions())
        }

    // ---------- the sheets ----------

    private val writing = BroadcastForm(message = "صباح الخير! الأتوبيس هيتحرك 5 الصبح بالظبط من عبد المنعم رياض. متتأخروش.")
    private val tooSoon =
        writing.copy(step = BroadcastStep.Confirm, problem = BroadcastProblem.TooSoon(Instant.parse("2026-11-19T17:42:00Z")))

    @Test fun broadcastAr() =
        shoot("host_broadcast", AppLanguage.ARABIC) {
            BroadcastSheet(writing, "السبت 21 نوفمبر", 4, BroadcastActions(), inSheet = false)
        }

    @Test fun broadcastEn() =
        shoot("host_broadcast", AppLanguage.ENGLISH) {
            BroadcastSheet(
                writing.copy(message = "Morning! The bus leaves at 05:00 sharp."),
                "Sat 21 Nov",
                4,
                BroadcastActions(),
                inSheet = false,
            )
        }

    @Test fun broadcastDarkAr() =
        shoot("host_broadcast_dark", AppLanguage.ARABIC, dark = true) {
            BroadcastSheet(writing, "السبت 21 نوفمبر", 4, BroadcastActions(), inSheet = false)
        }

    @Test fun broadcastDarkEn() =
        shoot("host_broadcast_dark", AppLanguage.ENGLISH, dark = true) {
            BroadcastSheet(writing, "Sat 21 Nov", 4, BroadcastActions(), inSheet = false)
        }

    @Test fun broadcastTooSoonAr() =
        shoot("host_broadcast_too_soon", AppLanguage.ARABIC) {
            BroadcastSheet(tooSoon, "السبت 21 نوفمبر", 4, BroadcastActions(), inSheet = false)
        }

    @Test fun broadcastTooSoonEn() =
        shoot("host_broadcast_too_soon", AppLanguage.ENGLISH) {
            BroadcastSheet(
                tooSoon.copy(message = "Morning! The bus leaves at 05:00 sharp."),
                "Sat 21 Nov",
                4,
                BroadcastActions(),
                inSheet = false,
            )
        }

    private val filled = ManualForm(name = "كريم السيد", phone = "٠١٠ ٤٤١٢ ٧٧٣٩", partySize = 3, paid = true, locale = "ar")
    private val reused = filled.copy(step = ManualStep.Review, checked = true, problem = ManualProblem.KeyReused, uncertain = true)
    private val badFields = ManualForm(name = "", phone = "12", locale = "en", checked = true)

    @Test fun manualAr() =
        shoot("host_manual_booking", AppLanguage.ARABIC) {
            ManualBookingSheet(filled, "السبت 21 نوفمبر", ManualActions(), inSheet = false)
        }

    @Test fun manualEn() =
        shoot("host_manual_booking", AppLanguage.ENGLISH) {
            ManualBookingSheet(filled.copy(name = "Karim El Sayed", locale = "en"), "Sat 21 Nov", ManualActions(), inSheet = false)
        }

    @Test fun manualDarkAr() =
        shoot("host_manual_booking_dark", AppLanguage.ARABIC, dark = true) {
            ManualBookingSheet(filled, "السبت 21 نوفمبر", ManualActions(), inSheet = false)
        }

    @Test fun manualDarkEn() =
        shoot("host_manual_booking_dark", AppLanguage.ENGLISH, dark = true) {
            ManualBookingSheet(filled.copy(name = "Karim El Sayed"), "Sat 21 Nov", ManualActions(), inSheet = false)
        }

    @Test fun manualErrorsEn() =
        shoot("host_manual_booking_errors", AppLanguage.ENGLISH) {
            ManualBookingSheet(badFields, "Sat 21 Nov", ManualActions(), inSheet = false)
        }

    @Test fun manualKeyReusedAr() =
        shoot("host_manual_booking_key_reused", AppLanguage.ARABIC) {
            ManualBookingSheet(reused, "السبت 21 نوفمبر", ManualActions(), inSheet = false)
        }

    @Test fun manualKeyReusedEn() =
        shoot("host_manual_booking_key_reused", AppLanguage.ENGLISH) {
            ManualBookingSheet(reused.copy(name = "Karim El Sayed"), "Sat 21 Nov", ManualActions(), inSheet = false)
        }

    @Test
    fun manualRetrySafeEn() =
        shoot("host_manual_booking_retry_safe", AppLanguage.ENGLISH) {
            ManualBookingSheet(
                filled.copy(name = "Karim El Sayed", step = ManualStep.Review, problem = ManualProblem.RetrySafe),
                "Sat 21 Nov",
                ManualActions(),
                inSheet = false,
            )
        }

    private val markPaid = sampleTravellers()[1].let { MarkPaidForm(bookingId = it.id!!, name = it.name, ref = it.ref) }

    @Test fun markPaidAr() = shoot("host_mark_paid", AppLanguage.ARABIC) { MarkPaidSheet(markPaid, MarkPaidActions(), inSheet = false) }

    @Test
    fun markPaidEn() =
        shoot("host_mark_paid", AppLanguage.ENGLISH) {
            MarkPaidSheet(
                markPaid.copy(name = "Mostafa Ragab", error = AppError.Api(ApiErrorCodes.CONFLICT, "x", 409)),
                MarkPaidActions(),
                inSheet = false,
            )
        }

    // ---------- the other language (and dark) of each edge state ----------

    @Test fun departuresLoadingEn() =
        shoot("host_departures_loading", AppLanguage.ENGLISH) {
            Home(home(departures = HostDepartures.Loading), HostTab.Departures)
        }

    @Test fun departuresEmptyAr() =
        shoot("host_departures_empty", AppLanguage.ARABIC) {
            Home(home(departures = HostDepartures.Loaded(emptyList())), HostTab.Departures)
        }

    @Test fun manifestLoadingAr() =
        shoot("host_manifest_loading", AppLanguage.ARABIC) {
            HostDepartureContent(HostDepartureUiState(), HostDepartureActions())
        }

    @Test
    fun manifestFailedEn() {
        // M6-M4: a network failure shows the traveller; its still frame, as reduced motion draws it.
        reduceSystemMotion()
        shoot("host_manifest_failed", AppLanguage.ENGLISH) {
            HostDepartureContent(HostDepartureUiState(load = ManifestLoad.Failed(AppError.Network)), HostDepartureActions())
        }
    }

    @Test
    fun manifestLockedEn() =
        shoot("host_manifest_locked", AppLanguage.ENGLISH) {
            HostDepartureContent(loaded.copy(broadcastLockedUntil = Instant.parse("2026-11-19T17:42:00Z")), HostDepartureActions())
        }

    @Test
    fun notAvailableDarkAr() =
        shoot("host_not_available_dark", AppLanguage.ARABIC, dark = true) {
            HostDepartureContent(HostDepartureUiState(load = ManifestLoad.NotAvailable), HostDepartureActions())
        }

    @Test
    fun notAvailableDarkEn() =
        shoot("host_not_available_dark", AppLanguage.ENGLISH, dark = true) {
            HostDepartureContent(HostDepartureUiState(load = ManifestLoad.NotAvailable), HostDepartureActions())
        }

    @Test fun manualErrorsAr() =
        shoot("host_manual_booking_errors", AppLanguage.ARABIC) {
            ManualBookingSheet(badFields.copy(locale = "ar"), "السبت 21 نوفمبر", ManualActions(), inSheet = false)
        }

    @Test
    fun manualRetrySafeAr() =
        shoot("host_manual_booking_retry_safe", AppLanguage.ARABIC) {
            ManualBookingSheet(
                filled.copy(step = ManualStep.Review, problem = ManualProblem.RetrySafe),
                "السبت 21 نوفمبر",
                ManualActions(),
                inSheet = false,
            )
        }

    @Composable
    private fun Home(
        state: HostHomeUiState,
        tab: HostTab,
    ) = HostHomeContent(state, tab, HostHomeActions(), windowInsets = false)

    private fun shoot(
        prefix: String,
        language: AppLanguage,
        dark: Boolean = false,
        // The shot holds the error sheet (ERR-M1): a second window, which only the whole screen shows.
        full: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        show(language, dark, content)
        if (full) compose.captureFullScreen("${prefix}_${language.tag}") else compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun show(
        language: AppLanguage,
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = if (dark) SeeroThemeName.Dark else SeeroThemeName.LakeBurullus,
                ) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
    }
}
