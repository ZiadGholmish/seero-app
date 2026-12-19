package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import eg.seero.core.boarding.NotValidReason
import eg.seero.core.boarding.RefForm
import eg.seero.core.boarding.RefProblem
import eg.seero.core.boarding.ScanOutcome
import eg.seero.core.boarding.ScanPhase
import eg.seero.core.boarding.ScanProblem
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.platform.CameraAccess
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.guide.data.GuideRefusal
import eg.seero.feature.guide.data.SIDI_GABER
import eg.seero.feature.guide.data.SMOUHA
import eg.seero.feature.guide.data.egp
import eg.seero.feature.guide.data.sampleAssignment
import eg.seero.feature.guide.data.sampleBoardedBooking
import eg.seero.feature.guide.data.sampleDeparture
import eg.seero.feature.guide.data.sampleDepartureWithPickups
import eg.seero.feature.guide.data.sampleTraveller
import eg.seero.feature.guide.model.BoardedByDto
import eg.seero.feature.guide.model.GuideAssignmentHostDto
import eg.seero.feature.guide.model.GuideDepartureTripDto
import eg.seero.feature.guide.model.GuideMeetingPointDto
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * MG-M2 guide mode × {ar, en}: Assignments {loading, pending + upcoming + past with a lapsed request, empty, suspended}
 * (dark too), an accepted date {loaded with phones, phones not yet shown, no longer assigned, loading} (dark too), the
 * scanner {boarded, not on the trip any more, camera refused}, the decline sheet, and the taps the screens hand on.
 *
 * Record: `./gradlew :feature:guide:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class GuideModeScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    // ---------- Assignments ----------

    @Test
    fun assignmentsLoadingArabic() = assignments("guide_assignments_loading", AppLanguage.ARABIC, GuideAssignmentsUiState(now = NOW))

    @Test
    fun assignmentsLoadingEnglish() = assignments("guide_assignments_loading", AppLanguage.ENGLISH, GuideAssignmentsUiState(now = NOW))

    @Test
    fun assignmentsArabic() = assignments("guide_assignments", AppLanguage.ARABIC, listState(arabic = true))

    @Test
    fun assignmentsEnglish() = assignments("guide_assignments", AppLanguage.ENGLISH, listState(arabic = false))

    @Test
    fun assignmentsDarkArabic() = assignments("guide_assignments_dark", AppLanguage.ARABIC, listState(arabic = true), SeeroThemeName.Dark)

    @Test
    fun assignmentsEmptyArabic() =
        assignments("guide_assignments_empty", AppLanguage.ARABIC, GuideAssignmentsUiState(loading = false, now = NOW))

    @Test
    fun assignmentsEmptyEnglish() =
        assignments("guide_assignments_empty", AppLanguage.ENGLISH, GuideAssignmentsUiState(loading = false, now = NOW))

    @Test
    fun assignmentsSuspendedEnglish() =
        assignments(
            "guide_assignments_suspended",
            AppLanguage.ENGLISH,
            GuideAssignmentsUiState(loading = false, suspended = true, now = NOW),
        )

    @Test
    fun declineSheetArabic() = declineSheet(AppLanguage.ARABIC)

    @Test
    fun declineSheetEnglish() = declineSheet(AppLanguage.ENGLISH)

    private fun declineSheet(language: AppLanguage) {
        val confirm = AssignmentConfirm.Decline("a1")
        compose.setContent {
            Themed(
                language,
            ) { SeeroBottomSheetContent(confirmSheetProps(confirm, onConfirm = {}, onDismiss = {})) { ConfirmSheetBody(confirm) } }
        }
        compose.captureScreenshot("guide_decline_sheet_${language.tag}")
    }

    // ---------- An accepted date ----------

    @Test
    fun departureArabic() = departure("guide_departure", AppLanguage.ARABIC, departureState(arabic = true))

    @Test
    fun departureEnglish() = departure("guide_departure", AppLanguage.ENGLISH, departureState(arabic = false))

    @Test
    fun departureDarkEnglish() = departure("guide_departure_dark", AppLanguage.ENGLISH, departureState(arabic = false), SeeroThemeName.Dark)

    /** A week ahead: no phones yet, no group link, no meeting point set. */
    @Test
    fun departureEarlyArabic() =
        departure(
            "guide_departure_early",
            AppLanguage.ARABIC,
            departureState(arabic = true).let { state ->
                state.copy(
                    phonesHidden = true,
                    departure =
                        state.departure?.copy(
                            groupLink = null,
                            meetingPoint = null,
                            bookings = state.departure!!.bookings.map { it.copy(phone = null, boardedAt = null, boardedBy = null) },
                            seatsBoarded = 0,
                            bookingsBoarded = 0,
                        ),
                )
            },
        )

    @Test
    fun departureNotAssignedArabic() =
        departure(
            "guide_departure_not_assigned",
            AppLanguage.ARABIC,
            GuideDepartureUiState(loading = false, refusal = GuideRefusal.NotAssigned),
        )

    @Test
    fun departureNotAssignedEnglish() =
        departure(
            "guide_departure_not_assigned",
            AppLanguage.ENGLISH,
            GuideDepartureUiState(loading = false, refusal = GuideRefusal.NotAssigned),
        )

    @Test
    fun departureLoadingEnglish() = departure("guide_departure_loading", AppLanguage.ENGLISH, GuideDepartureUiState())

    @Test
    fun departureOfflineArabic() =
        departure("guide_departure_offline", AppLanguage.ARABIC, GuideDepartureUiState(loading = false, loadError = AppError.Network))

    // ---------- The scanner ----------

    @Test
    fun scanBoardedArabic() = scan("guide_scan_boarded", AppLanguage.ARABIC, boarded(arabic = true))

    @Test
    fun scanBoardedEnglish() = scan("guide_scan_boarded", AppLanguage.ENGLISH, boarded(arabic = false))

    @Test
    fun scanNotAssignedEnglish() =
        scan("guide_scan_not_assigned", AppLanguage.ENGLISH, GuideScanUiState(phase = ScanPhase.Failed(ScanProblem.NotAvailable)))

    @Test
    fun scanCameraDeniedArabic() = scan("guide_scan_camera_denied", AppLanguage.ARABIC, GuideScanUiState(), CameraAccess.Denied)

    @Test
    fun scanRefEnglish() {
        compose.setContent { Themed(AppLanguage.ENGLISH) { GuideRefSheet(RefForm("BRL-7K4M", RefProblem.Rejected), inSheet = false) } }
        compose.captureScreenshot("guide_scan_ref_en")
    }

    // ---------- MK-M1: pickup points ----------

    /** The manifest-lite grouped by pickup: each stop's time and counts over who boards there. */
    @Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
    @Test
    fun departurePickupsArabic() = departure("guide_departure_pickups", AppLanguage.ARABIC, pickupState(arabic = true))

    @Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
    @Test
    fun departurePickupsEnglish() = departure("guide_departure_pickups", AppLanguage.ENGLISH, pickupState(arabic = false))

    /** A scan answers where the party boards, so one at the wrong stop shows. */
    @Test
    fun scanBoardsAtArabic() = scan("guide_scan_boards_at", AppLanguage.ARABIC, boardedAt(arabic = true))

    @Test
    fun scanBoardsAtEnglish() = scan("guide_scan_boards_at", AppLanguage.ENGLISH, boardedAt(arabic = false))

    // ---------- MR-M1: a booking moved to another date ----------

    /** A code made before its booking moved says where it went. */
    @Test
    fun scanMovedArabic() = scan("guide_scan_moved", AppLanguage.ARABIC, moved)

    @Test
    fun scanMovedEnglish() = scan("guide_scan_moved", AppLanguage.ENGLISH, moved)

    private val moved =
        GuideScanUiState(phase = ScanPhase.Result(ScanOutcome.NotValid(NotValidReason.Revoked, LocalDate(2026, 12, 27))))

    private fun pickupState(arabic: Boolean): GuideDepartureUiState {
        val base = departureState(arabic).departure!!
        val grouped = sampleDepartureWithPickups()
        val bookings =
            base.bookings.map { traveller ->
                traveller.copy(pickupId = grouped.bookings.first { it.ref == traveller.ref }.pickupId)
            }
        val pickups =
            if (!arabic) {
                grouped.pickups
            } else {
                grouped.pickups.map {
                    val place = if (it.pickup.id == SIDI_GABER.id) "محطة سيدي جابر" to "الإسكندرية" else "جرين بلازا" to "سموحة"
                    it.copy(pickup = it.pickup.copy(placeName = place.first, city = place.second))
                }
            }
        return GuideDepartureUiState(loading = false, departure = base.copy(bookings = bookings, pickups = pickups))
    }

    private fun boardedAt(arabic: Boolean): GuideScanUiState {
        val pickup = if (arabic) SMOUHA.copy(placeName = "جرين بلازا", city = "سموحة") else SMOUHA
        val booking = sampleBoardedBooking(if (arabic) "منى سعيد" else "Mona Saeed").copy(pickup = pickup)
        return GuideScanUiState(phase = ScanPhase.Result(ScanOutcome.Boarded(booking, Instant.parse("2026-12-20T02:58:00Z"))))
    }

    // ---------- Taps ----------

    @Test
    fun `a pending request hands on accept and decline - an upcoming one open`() {
        val taps = mutableListOf<String>()
        compose.setContent {
            Themed(AppLanguage.ENGLISH) {
                GuideAssignmentsContent(
                    listState(arabic = false),
                    AssignmentsActions(
                        onAccept = { taps += "accept $it" },
                        onDecline = { taps += "decline $it" },
                        onOpen = { taps += "open $it" },
                    ),
                )
            }
        }
        compose.onNodeWithTag(acceptTag("ask")).performScrollTo().performClick()
        compose.onNodeWithTag(declineTag("ask")).performScrollTo().performClick()
        compose.onNodeWithTag(openTag("on")).performScrollTo().performClick()

        assertEquals(listOf("accept ask", "decline ask", "open d-on"), taps)
    }

    @Test
    fun `the date hands on scan and a call to the host`() {
        val taps = mutableListOf<String>()
        compose.setContent {
            Themed(AppLanguage.ENGLISH) {
                GuideDepartureContent(
                    departureState(arabic = false),
                    DepartureActions(onScan = { taps += "scan" }, onCall = { taps += "call $it" }),
                )
            }
        }
        compose.onNodeWithTag(SCAN_TAG).performClick()
        compose.onNodeWithTag(CALL_HOST_TAG).performScrollTo().performClick()

        assertEquals(listOf("scan", "call +201001234567"), taps)
    }

    // ---------- Plumbing ----------

    private fun listState(arabic: Boolean): GuideAssignmentsUiState {
        val title = if (arabic) "البرلس مع الفجر" else "Burullus at dawn"
        val other = if (arabic) "رشيد وقلعة قايتباي" else "Rashid and its old houses"
        return GuideAssignmentsUiState(
            loading = false,
            now = NOW,
            assignments =
                listOf(
                    sampleAssignment(
                        id = "old",
                        status = "ACCEPTED",
                        departureId = "d-old",
                        title = other,
                        date = "2026-11-28",
                        startsAt = "2026-11-28T06:00:00+02:00",
                        endsAt = "2026-11-28T21:00:00+02:00",
                    ),
                    sampleAssignment(
                        id = "removed",
                        status = "REMOVED",
                        departureId = "d-removed",
                        title = title,
                        date = "2026-12-06",
                        startsAt = "2026-12-06T05:00:00+02:00",
                        endsAt = "2026-12-06T22:00:00+02:00",
                    ),
                    sampleAssignment(
                        id = "late",
                        title = other,
                        departureId = "d-late",
                        expiresAt = "2026-12-10T09:00:00+02:00",
                        date = "2026-12-18",
                        startsAt = "2026-12-18T06:00:00+02:00",
                        endsAt = "2026-12-18T21:00:00+02:00",
                    ),
                    // MGP-M1: a Seero request (Seero pays the day rate) and an own host's fee settled with them.
                    sampleAssignment(id = "ask", title = title, departureId = "d-ask")
                        .copy(kind = "SEERO", fee = egp(1200), paidThroughSeero = true),
                    sampleAssignment(
                        id = "on",
                        status = "ACCEPTED",
                        departureId = "d-on",
                        title = title,
                        expiresAt = null,
                        date = "2026-12-27",
                        startsAt = "2026-12-27T05:00:00+02:00",
                        endsAt = "2026-12-27T22:00:00+02:00",
                        withdrawUntil = "2026-12-26T05:00:00+02:00",
                    ).copy(kind = "OWN", fee = egp(450, 45050)),
                ).map { if (arabic) it.copy(host = GuideAssignmentHostDto("أشرف البحر", it.host.phone)) else it },
        )
    }

    private fun departureState(arabic: Boolean): GuideDepartureUiState {
        val base = sampleDeparture()
        if (!arabic) return GuideDepartureUiState(loading = false, departure = base)
        return GuideDepartureUiState(
            loading = false,
            departure =
                base.copy(
                    dayLabel = "الأحد 20 ديسمبر",
                    trip = GuideDepartureTripDto("burullus-dawn", "البرلس مع الفجر", 0),
                    host = GuideAssignmentHostDto("أشرف البحر", "+201001234567"),
                    meetingPoint =
                        GuideMeetingPointDto(
                            placeName = "محطة سيدي جابر",
                            city = "الإسكندرية",
                            timeLocal = "05:00",
                            arriveBy = "04:45",
                            whereToStand = "عند البوابة الرئيسية تحت الساعة.",
                        ),
                    bookings =
                        listOf(
                            sampleTraveller(name = "منى سعيد"),
                            sampleTraveller(
                                ref = "BRL-3N8Q5W2R",
                                name = "كريم فوزي",
                                boardedAt = "2026-12-20T04:52:00+02:00",
                                boardedBy = BoardedByDto("GUIDE", "منة الله حسن"),
                                note = "معانا طفلين وعربية أطفال.",
                                partySize = 4,
                            ),
                            sampleTraveller(
                                ref = "BRL-9T2V6Y4K",
                                name = "هدى علي",
                                boardedAt = "2026-12-20T04:47:00+02:00",
                                boardedBy = BoardedByDto("HOST"),
                                partySize = 1,
                            ),
                        ),
                ),
        )
    }

    private fun boarded(arabic: Boolean) =
        GuideScanUiState(
            phase =
                ScanPhase.Result(
                    ScanOutcome.Boarded(
                        sampleBoardedBooking(if (arabic) "منى سعيد" else "Mona Saeed"),
                        Instant.parse("2026-12-20T02:58:00Z"),
                    ),
                ),
        )

    private fun assignments(
        prefix: String,
        language: AppLanguage,
        state: GuideAssignmentsUiState,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        compose.setContent { Themed(language, theme) { GuideAssignmentsContent(state, AssignmentsActions()) } }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun departure(
        prefix: String,
        language: AppLanguage,
        state: GuideDepartureUiState,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        compose.setContent { Themed(language, theme) { GuideDepartureContent(state, DepartureActions()) } }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun scan(
        prefix: String,
        language: AppLanguage,
        state: GuideScanUiState,
        access: CameraAccess = CameraAccess.Granted,
    ) {
        compose.setContent {
            Themed(language) {
                GuideScanContent(state, access) { modifier ->
                    // Robolectric has no camera: the media ground stands in for it.
                    Box(modifier.background(SeeroTheme.colors.mediaGround))
                }
            }
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    @Composable
    private fun Themed(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        content: @Composable () -> Unit,
    ) {
        ProvideAppLanguage(language) {
            SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                CompositionLocalProvider(
                    LocalContentColor provides
                        if (theme == SeeroThemeName.Dark) MaterialTheme.colorScheme.onBackground else LocalContentColor.current,
                ) { content() }
            }
        }
    }

    private companion object {
        /** 2026-12-10 12:00 Cairo: "late" lapsed at 09:00, "ask" is open until the 12th. */
        val NOW: Instant = Instant.parse("2026-12-10T10:00:00Z")
    }
}
