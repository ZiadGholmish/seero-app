package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.components.SEERO_LOTTIE_READY_TAG
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.DateChangeFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.model.BookingDateChangeOptionsDto
import eg.seero.feature.booking.model.BookingDto
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

/**
 * MR-M1 × {ar, en}: a booking's details offering "Change date"; the same when it cannot move (the reason in one line);
 * offline (disabled, saying why); just moved (the notice above the new code); and the "Change date" sheet: the picker (the
 * date step's rows), the confirm step (from → to, free cancellation after the move), after STALE_VERSION, and refused.
 *
 * Record: `./gradlew :feature:booking:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1600dp-xhdpi")
class ChangeDateScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun detailsArabic() = shootDetails(AppLanguage.ARABIC, "ticket_change_date")

    @Test
    fun detailsEnglish() = shootDetails(AppLanguage.ENGLISH, "ticket_change_date")

    @Test
    fun blockedArabic() = shootDetails(AppLanguage.ARABIC, "ticket_change_date_blocked", options = BLOCKED)

    @Test
    fun blockedEnglish() = shootDetails(AppLanguage.ENGLISH, "ticket_change_date_blocked", options = BLOCKED)

    @Test
    fun offlineArabic() = shootDetails(AppLanguage.ARABIC, "ticket_change_date_offline", online = false)

    @Test
    fun offlineEnglish() = shootDetails(AppLanguage.ENGLISH, "ticket_change_date_offline", online = false)

    @Test
    fun noDatesArabic() =
        shootDetails(AppLanguage.ARABIC, "ticket_change_date_no_dates", options = DateChangeFixtures.open(ids = emptyList()))

    @Test
    fun noDatesEnglish() =
        shootDetails(AppLanguage.ENGLISH, "ticket_change_date_no_dates", options = DateChangeFixtures.open(ids = emptyList()))

    @Test
    fun movedArabic() = shootDetails(AppLanguage.ARABIC, "ticket_change_date_moved", move = true)

    @Test
    fun movedEnglish() = shootDetails(AppLanguage.ENGLISH, "ticket_change_date_moved", move = true)

    @Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
    @Test
    fun pickArabic() = shootSheet(AppLanguage.ARABIC, "date_sheet_pick", DateSheet(DateChangeFixtures.open(), selectedId = OCT_17))

    @Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
    @Test
    fun pickEnglish() = shootSheet(AppLanguage.ENGLISH, "date_sheet_pick", DateSheet(DateChangeFixtures.open(), selectedId = OCT_17))

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun confirmArabic() = shootSheet(AppLanguage.ARABIC, "date_sheet_confirm", confirm)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun confirmEnglish() = shootSheet(AppLanguage.ENGLISH, "date_sheet_confirm", confirm)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun confirmEndedArabic() = shootSheet(AppLanguage.ARABIC, "date_sheet_confirm_ended", confirm.copy(deadlineEnded = true))

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun confirmEndedEnglish() = shootSheet(AppLanguage.ENGLISH, "date_sheet_confirm_ended", confirm.copy(deadlineEnded = true))

    /** MS-B1b: sold with no free cancellation: the confirm step says so on any date, never the payment time. */
    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun confirmNoFreeArabic() = shootSheet(AppLanguage.ARABIC, "date_sheet_confirm_no_free", confirmNoFree)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun confirmNoFreeEnglish() = shootSheet(AppLanguage.ENGLISH, "date_sheet_confirm_no_free", confirmNoFree)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun confirmNoFreeDarkArabic() = shootSheet(AppLanguage.ARABIC, "date_sheet_confirm_no_free", confirmNoFree, SeeroThemeName.Dark)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun confirmNoFreeDarkEnglish() = shootSheet(AppLanguage.ENGLISH, "date_sheet_confirm_no_free", confirmNoFree, SeeroThemeName.Dark)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun `no free cancellation - the confirm line says so - no time - even judged as ended`() {
        // review() judges the payment time as past; the flag still wins over "has already ended (…)".
        setThemed(AppLanguage.ENGLISH, Alignment.BottomCenter) {
            DateSheetContent(confirmNoFree.copy(deadlineEnded = true), booking(AppLanguage.ENGLISH))
        }
        compose
            .onNodeWithTag(DATE_SHEET_DEADLINE_TAG)
            .assertTextEquals("This booking has no free cancellation, before or after the move.")
        compose.onNodeWithText("09:30", substring = true).assertDoesNotExist()
    }

    @Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
    @Test
    fun staleArabic() = shootSheet(AppLanguage.ARABIC, "date_sheet_stale", stale)

    @Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
    @Test
    fun staleEnglish() = shootSheet(AppLanguage.ENGLISH, "date_sheet_stale", stale)

    /** Review #1: the date picked closed meanwhile; the booking can still move to the dates left. */
    @Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
    @Test
    fun unavailableArabic() = shootSheet(AppLanguage.ARABIC, "date_sheet_unavailable", unavailable)

    @Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
    @Test
    fun unavailableEnglish() = shootSheet(AppLanguage.ENGLISH, "date_sheet_unavailable", unavailable)

    /** Review #4: no answer, but the options show the old date: it did not move. */
    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun notMovedArabic() = shootSheet(AppLanguage.ARABIC, "date_sheet_not_moved", confirm.copy(problem = DateProblem.NotMoved))

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun notMovedEnglish() = shootSheet(AppLanguage.ENGLISH, "date_sheet_not_moved", confirm.copy(problem = DateProblem.NotMoved))

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun refusedArabic() = shootSheet(AppLanguage.ARABIC, "date_sheet_refused", refused)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun refusedEnglish() = shootSheet(AppLanguage.ENGLISH, "date_sheet_refused", refused)

    private val confirm = DateSheet(DateChangeFixtures.open(), selectedId = OCT_17, stage = DateSheetStage.Confirm)
    private val confirmNoFree =
        DateSheet(DateChangeFixtures.open(freeCancellation = false), selectedId = OCT_17, stage = DateSheetStage.Confirm)
    private val stale = DateSheet(DateChangeFixtures.open(), selectedId = OCT_17, problem = DateProblem.Stale)
    private val unavailable =
        DateSheet(DateChangeFixtures.open(ids = listOf(DateChangeFixtures.OCT_31)), problem = DateProblem.Unavailable)
    private val refused =
        DateSheet(DateChangeFixtures.open(), selectedId = OCT_17, problem = DateProblem.Refused(ApiErrorReasons.CHANGE_LIMIT_REACHED))

    private fun booking(language: AppLanguage): BookingDto {
        val arabic = language == AppLanguage.ARABIC
        return BookingFixtures.heldBooking(
            status = "CONFIRMED",
            title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
            dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
            city = if (arabic) "القاهرة" else "Cairo",
            placeName = if (arabic) "موقف عبد المنعم رياض" else "Abdel Moneim Riad station",
            method = "card",
            host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
        )
    }

    private fun shootDetails(
        language: AppLanguage,
        golden: String,
        options: BookingDateChangeOptionsDto = DateChangeFixtures.open(),
        online: Boolean = true,
        move: Boolean = false,
    ) {
        val before = booking(language)
        val after =
            before.copy(
                date = LocalDate(2026, 10, 17),
                dayLabel =
                    if (language ==
                        AppLanguage.ARABIC
                    ) {
                        "السبت 17 أكتوبر"
                    } else {
                        "Sat 17 Oct"
                    },
            )
        var current = before
        var offered = options
        val repository =
            FakeBookingRepository(
                bookingByRef = { AppResult.Success(current) },
                dateChangeOptions = { AppResult.Success(offered) },
                changeDate = { _, _, _ ->
                    current = after
                    // As the server then: on 17 Oct, one move left, 31 Oct still offered.
                    offered = DateChangeFixtures.open(changesLeft = 1, current = OCT_17, ids = listOf(DateChangeFixtures.OCT_31))
                    AppResult.Success(after)
                },
                // Each date's own code: the day it boards is the booking's.
                ticket = { AppResult.Success(codeFor(current.date)) },
            ).apply { ticketClock = { Instant.parse("2026-10-01T10:00:00Z") } }
        val viewModel = BookingConfirmedViewModel(REF, repository, connectivity = FakeConnectivity(online = online))
        setThemed(language) {
            BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = TicketEntry.Details, viewModel = viewModel)
        }
        compose.waitUntil(LOTTIE_LOAD_TIMEOUT_MS) { compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        if (move) {
            // The whole flow, as the traveller goes through it; the sheet closes on the answer.
            viewModel.openDateChange()
            viewModel.selectSheetDate(OCT_17)
            viewModel.reviewDateChange()
            compose.waitForIdle()
            viewModel.confirmDateChange()
            compose.waitForIdle()
            compose.onNodeWithTag(TICKET_MOVED_TAG).assertIsDisplayed()
        }
        if (!online) compose.onNodeWithTag(TICKET_CHANGE_DATE_TAG).assertIsNotEnabled()
        compose.captureScreenshot("${golden}_${language.tag}")
    }

    private fun codeFor(date: LocalDate) =
        BookingFixtures.ticketCode().copy(
            validFrom = "${date}T00:00:00+03:00",
            validUntil = "${date.plus(1, DateTimeUnit.DAY)}T00:00:00+03:00",
        )

    private fun shootSheet(
        language: AppLanguage,
        golden: String,
        sheet: DateSheet,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        setThemed(language, Alignment.BottomCenter, theme) { DateSheetContent(sheet, booking(language)) }
        // Light keeps its old golden names; only a dark shot says so.
        val dark = if (theme == SeeroThemeName.Dark) "_dark" else ""
        compose.captureScreenshot("${golden}${dark}_${language.tag}")
    }

    private fun setThemed(
        language: AppLanguage,
        alignment: Alignment = Alignment.TopStart,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        content: @Composable () -> Unit,
    ) {
        val arabic = language == AppLanguage.ARABIC
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = theme,
                    reducedMotion = true,
                ) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = alignment) {
                            content()
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
        const val OCT_17 = DateChangeFixtures.OCT_17
        const val LOTTIE_LOAD_TIMEOUT_MS = 10_000L
        val BLOCKED = DateChangeFixtures.blocked(ApiErrorReasons.CUTOFF_PASSED)
    }
}
