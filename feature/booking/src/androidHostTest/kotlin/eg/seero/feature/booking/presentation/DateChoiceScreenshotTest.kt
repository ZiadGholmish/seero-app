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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.components.SEERO_LOTTIE_READY_TAG
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.DateChangeFixtures
import eg.seero.feature.booking.data.DateChoiceFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingTripSummaryDto
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * ML-M1 × {ar, en}: the choice when a date has too few bookings: open (light, dark, large text), nothing to move to, a
 * refusal's notice, offline, each way it ends, the cancel sheet, and the ticket while the answer is awaited.
 *
 * Record: `./gradlew :feature:booking:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1000dp-xhdpi")
class DateChoiceScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val open = DateChoicePage.Open(DateChoiceFixtures.choice())

    @Test
    fun openArabic() = shoot(AppLanguage.ARABIC, "date_choice_open", open, selected = DateChangeFixtures.OCT_17)

    @Test
    fun openEnglish() = shoot(AppLanguage.ENGLISH, "date_choice_open", open, selected = DateChangeFixtures.OCT_17)

    @Test
    fun openDarkArabic() = shoot(AppLanguage.ARABIC, "date_choice_open_dark", open, theme = SeeroThemeName.Dark)

    @Test
    fun openDarkEnglish() = shoot(AppLanguage.ENGLISH, "date_choice_open_dark", open, theme = SeeroThemeName.Dark)

    @Config(qualifiers = "en-w360dp-h1800dp-xhdpi")
    @Test
    fun openLargeTextArabic() = shoot(AppLanguage.ARABIC, "date_choice_open_large", open, fontScale = LARGE)

    @Config(qualifiers = "en-w360dp-h1800dp-xhdpi")
    @Test
    fun openLargeTextEnglish() = shoot(AppLanguage.ENGLISH, "date_choice_open_large", open, fontScale = LARGE)

    @Test
    fun priceDiffersArabic() = shoot(AppLanguage.ARABIC, "date_choice_price_differs", PRICE_DIFFERS)

    @Test
    fun priceDiffersEnglish() = shoot(AppLanguage.ENGLISH, "date_choice_price_differs", PRICE_DIFFERS)

    @Test
    fun noDatesArabic() = shoot(AppLanguage.ARABIC, "date_choice_no_dates", NO_DATES)

    @Test
    fun noDatesEnglish() = shoot(AppLanguage.ENGLISH, "date_choice_no_dates", NO_DATES)

    @Test
    fun fullArabic() = shoot(AppLanguage.ARABIC, "date_choice_full", open, notice = DateChoiceNotice.Date(DateProblem.Full))

    @Test
    fun fullEnglish() = shoot(AppLanguage.ENGLISH, "date_choice_full", open, notice = DateChoiceNotice.Date(DateProblem.Full))

    @Test
    fun offlineArabic() = shoot(AppLanguage.ARABIC, "date_choice_offline", open, offline = true)

    @Test
    fun offlineEnglish() = shoot(AppLanguage.ENGLISH, "date_choice_offline", open, offline = true)

    @Test
    fun movedArabic() = shootSettled(AppLanguage.ARABIC, "date_choice_moved", MOVED, DateChoiceFixtures.moved())

    @Test
    fun movedEnglish() = shootSettled(AppLanguage.ENGLISH, "date_choice_moved", MOVED, DateChoiceFixtures.moved())

    @Test
    fun alreadyAnsweredArabic() =
        shootSettled(
            AppLanguage.ARABIC,
            "date_choice_already_answered",
            MOVED.copy(byStaff = true),
            DateChoiceFixtures.moved(),
            DateChoiceNotice.AlreadyAnswered,
        )

    @Test
    fun alreadyAnsweredEnglish() =
        shootSettled(
            AppLanguage.ENGLISH,
            "date_choice_already_answered",
            MOVED.copy(byStaff = true),
            DateChoiceFixtures.moved(),
            DateChoiceNotice.AlreadyAnswered,
        )

    @Test
    fun cancelledArabic() = shootSettled(AppLanguage.ARABIC, "date_choice_cancelled", CANCELLED, DateChoiceFixtures.cancelled())

    @Test
    fun cancelledEnglish() = shootSettled(AppLanguage.ENGLISH, "date_choice_cancelled", CANCELLED, DateChoiceFixtures.cancelled())

    @Test
    fun closedArabic() = shootSettled(AppLanguage.ARABIC, "date_choice_closed", DateChoicePage.Closed(null), DateChangeFixtures.booked())

    @Test
    fun closedEnglish() = shootSettled(AppLanguage.ENGLISH, "date_choice_closed", DateChoicePage.Closed(null), DateChangeFixtures.booked())

    @Test
    fun closedCancelledArabic() =
        shootSettled(AppLanguage.ARABIC, "date_choice_closed_cancelled", CLOSED_CANCELLED, DateChoiceFixtures.cancelled())

    @Test
    fun closedCancelledEnglish() =
        shootSettled(AppLanguage.ENGLISH, "date_choice_closed_cancelled", CLOSED_CANCELLED, DateChoiceFixtures.cancelled())

    @Test
    fun unknownArabic() = shootSettled(AppLanguage.ARABIC, "date_choice_unknown", DateChoicePage.Unknown, DateChangeFixtures.booked())

    @Test
    fun unknownEnglish() = shootSettled(AppLanguage.ENGLISH, "date_choice_unknown", DateChoicePage.Unknown, DateChangeFixtures.booked())

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun cancelSheetArabic() = shootCancelSheet(AppLanguage.ARABIC)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun cancelSheetEnglish() = shootCancelSheet(AppLanguage.ENGLISH)

    /** The ordinary "Cancel booking" while an answer is awaited: neither "back on sale" nor "when to expect your money". */
    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun ticketCancelSheetArabic() = shootTicketCancelSheet(AppLanguage.ARABIC)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun ticketCancelSheetEnglish() = shootTicketCancelSheet(AppLanguage.ENGLISH)

    @Test
    fun signedOutArabic() = shootSignedOut(AppLanguage.ARABIC)

    @Test
    fun signedOutEnglish() = shootSignedOut(AppLanguage.ENGLISH)

    @Test
    fun `right after paying the page is the confirmation - the card is on the details only`() {
        showTicket(AppLanguage.ENGLISH, TicketEntry.Paid)
        compose.onNodeWithTag(TICKET_CHOICE_TAG).assertDoesNotExist()
    }

    @Config(qualifiers = "en-w360dp-h1600dp-xhdpi")
    @Test
    fun ticketArabic() = shootTicket(AppLanguage.ARABIC)

    @Config(qualifiers = "en-w360dp-h1600dp-xhdpi")
    @Test
    fun ticketEnglish() = shootTicket(AppLanguage.ENGLISH)

    @Test
    fun `continue waits for a picked date - cancelling does not`() {
        setThemed(AppLanguage.ENGLISH) {
            DateChoiceContent(DateChoiceUiState(isLoading = false, page = open), DateChoiceActions())
        }
        compose.onNodeWithTag(DATE_CHOICE_CONTINUE_TAG).performScrollTo().assertIsNotEnabled()
        compose.onNodeWithTag(DATE_CHOICE_CANCEL_TAG).performScrollTo().assertIsEnabled()
    }

    private fun shoot(
        language: AppLanguage,
        golden: String,
        page: DateChoicePage,
        selected: String? = null,
        notice: DateChoiceNotice? = null,
        offline: Boolean = false,
        booking: BookingDto = DateChoiceFixtures.asked(),
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        fontScale: Float = 1f,
    ) {
        val state =
            DateChoiceUiState(
                isLoading = false,
                page = page,
                booking = booking.titled(language),
                offline = offline,
                selectedId = selected,
                notice = notice,
            )
        setThemed(language, theme = theme, fontScale = fontScale) { DateChoiceContent(state, DateChoiceActions()) }
        compose.captureScreenshot("${golden}_${language.tag}")
    }

    private fun shootSettled(
        language: AppLanguage,
        golden: String,
        page: DateChoicePage,
        booking: BookingDto,
        notice: DateChoiceNotice? = null,
    ) = shoot(language, golden, page, notice = notice, booking = booking)

    private fun shootCancelSheet(language: AppLanguage) {
        setThemed(language, Alignment.BottomCenter) { ChoiceCancelContent(ChoiceCancelSheet(DateChoiceFixtures.REFUND)) }
        compose.captureScreenshot("date_choice_cancel_sheet_${language.tag}")
    }

    private fun shootTicketCancelSheet(language: AppLanguage) {
        setThemed(language, Alignment.BottomCenter) {
            CancelSheetContent(CancelSheet(BookingFixtures.quote(), checking = false), asked = true)
        }
        compose.captureScreenshot("ticket_date_choice_cancel_sheet_${language.tag}")
    }

    private fun shootSignedOut(language: AppLanguage) {
        var signIn = 0
        val error = AppError.Api(ApiErrorCodes.UNAUTHORIZED, message = null, httpStatus = 401)
        setThemed(language) {
            DateChoiceContent(DateChoiceUiState(isLoading = false, error = error), DateChoiceActions(onSignIn = { signIn++ }))
        }
        compose.captureScreenshot("date_choice_signed_out_${language.tag}")
        compose.onNodeWithText(if (language == AppLanguage.ARABIC) "سجّل دخولك" else "Sign in").performClick()
        assertEquals(1, signIn)
    }

    private fun shootTicket(language: AppLanguage) {
        var answered: String? = null
        showTicket(language, TicketEntry.Details) { answered = it }
        compose.onNodeWithTag(TICKET_CHOICE_TAG).assertIsDisplayed()
        compose.captureScreenshot("ticket_date_choice_${language.tag}")
        compose.onNodeWithTag(TICKET_CHOICE_OPEN_TAG).performClick()
        assertEquals(REF, answered)
    }

    private fun showTicket(
        language: AppLanguage,
        entry: TicketEntry,
        onAnswerChoice: (String) -> Unit = {},
    ) {
        val code = BookingFixtures.ticketCode().copy(validFrom = "2026-10-10T00:00:00+03:00", validUntil = "2026-10-11T00:00:00+03:00")
        val repository =
            FakeBookingRepository(
                bookingByRef = { AppResult.Success(DateChoiceFixtures.asked().titled(language)) },
                ticket = { AppResult.Success(code) },
                ticketClock = { DateChoiceFixtures.BEFORE_DEADLINE },
            )
        val viewModel = BookingConfirmedViewModel(REF, repository, connectivity = FakeConnectivity())
        setThemed(language) {
            BookingConfirmedScreen(
                ref = REF,
                actions = TicketCallbacks(onAnswerChoice = onAnswerChoice),
                entry = entry,
                viewModel = viewModel,
            )
        }
        compose.waitUntil(LOTTIE_LOAD_TIMEOUT_MS) { compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    private fun BookingDto.titled(language: AppLanguage) =
        if (language == AppLanguage.ARABIC) {
            this
        } else {
            copy(
                trip = BookingTripSummaryDto(slug = BookingFixtures.SLUG, title = "Dawn on Lake Burullus"),
                departure = departure?.copy(placeName = "Abdel Moneim Riad station", city = "Cairo"),
            )
        }

    private fun setThemed(
        language: AppLanguage,
        alignment: Alignment = Alignment.TopStart,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        fontScale: Float = 1f,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                ProvideAppLanguage(language) {
                    SeeroTheme(
                        locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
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
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
        const val LARGE = 2f
        const val LOTTIE_LOAD_TIMEOUT_MS = 10_000L
        val PRICE_DIFFERS =
            DateChoicePage.Open(DateChoiceFixtures.choice(move = DateChangeFixtures.blocked(ApiErrorReasons.PRICE_DIFFERS)))
        val NO_DATES = DateChoicePage.Open(DateChoiceFixtures.choice(move = DateChangeFixtures.open(ids = emptyList())))
        val MOVED = DateChoicePage.Moved(DateChoiceFixtures.moved().date)
        val CANCELLED = DateChoicePage.Cancelled(DateChoiceFixtures.REFUND)
        val CLOSED_CANCELLED = DateChoicePage.Closed(DateChoiceFixtures.REFUND)
    }
}
