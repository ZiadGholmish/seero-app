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
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.components.SEERO_LOTTIE_READY_TAG
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.model.BookingCancellationDto
import eg.seero.feature.booking.model.BookingCancellationQuoteDto
import eg.seero.feature.booking.model.BookingDto
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertNotNull

/**
 * The traveller's own cancel (M6-M1) on the booking's details × {ar, en} (× {light, dark} for the new states): the way
 * in ("Free cancellation until …" over "Cancel booking"), the line when the server says no, the confirm sheet (full
 * refund, no refund, couldn't tell), and a cancelled booking's refund (on its way by a date, waiting for staff, done,
 * none). Every amount and date is the fixture's server answer.
 *
 * Record: `./gradlew :feature:booking:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
class CancelBookingScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    // ---------- The way in, on a confirmed booking's details ----------

    @Test
    fun cancellableArabic() = shootDetails(AppLanguage.ARABIC, "cancel_offer", confirmed(), BookingFixtures.quote())

    @Test
    fun cancellableEnglish() = shootDetails(AppLanguage.ENGLISH, "cancel_offer", confirmed(), BookingFixtures.quote())

    @Test
    fun cancellableDarkArabic() =
        shootDetails(AppLanguage.ARABIC, "cancel_offer", confirmed(), BookingFixtures.quote(), SeeroThemeName.Dark)

    @Test
    fun cancellableDarkEnglish() =
        shootDetails(AppLanguage.ENGLISH, "cancel_offer", confirmed(), BookingFixtures.quote(), SeeroThemeName.Dark)

    /** MS-B1b: the way in on a booking sold with no free cancellation says so above "Cancel booking". */
    @Test
    fun noFreeArabic() = shootDetails(AppLanguage.ARABIC, "cancel_offer_no_free", confirmed(), NO_FREE)

    @Test
    fun noFreeEnglish() = shootDetails(AppLanguage.ENGLISH, "cancel_offer_no_free", confirmed(), NO_FREE)

    /** The trip has started: no button, the server's reason in one line. */
    @Test
    fun startedArabic() = shootDetails(AppLanguage.ARABIC, "cancel_started", confirmed(), STARTED)

    @Test
    fun startedEnglish() = shootDetails(AppLanguage.ENGLISH, "cancel_started", confirmed(), STARTED)

    @Test
    fun startedDarkArabic() = shootDetails(AppLanguage.ARABIC, "cancel_started", confirmed(), STARTED, SeeroThemeName.Dark)

    @Test
    fun startedDarkEnglish() = shootDetails(AppLanguage.ENGLISH, "cancel_started", confirmed(), STARTED, SeeroThemeName.Dark)

    // ---------- The confirm sheet ----------

    /**
     * M3-M15: a refund of piastres only (0.40 EGP, `amount` rounded to 0) is still money to expect: shown exact, with
     * the line saying when it comes. Under the rounded `amount` the line was hidden.
     */
    @Test
    fun `a piastres-only refund shows exact - with when to expect it - en`() =
        piastresOnlyRefund(AppLanguage.ENGLISH, "0.40 EGP", "Once it’s cancelled, this page shows when to expect your money.")

    @Test
    fun `a piastres-only refund shows exact - with when to expect it - ar`() =
        piastresOnlyRefund(AppLanguage.ARABIC, "0.40 ج.م", "بعد الإلغاء، الصفحة دي هتقولك الفلوس هتوصل إمتى.")

    private fun piastresOnlyRefund(
        language: AppLanguage,
        amount: String,
        how: String,
    ) {
        val quote = BookingFixtures.quote().copy(suggestedRefund = MoneyDto(amount = 0, currencyCode = "EGP", amountPiastres = 40))
        setThemed(
            language,
            SeeroThemeName.LakeBurullus,
            Alignment.BottomCenter,
        ) { CancelSheetContent(CancelSheet(quote, checking = false)) }
        compose.onNodeWithText(amount).assertExists()
        compose.onNodeWithText(how).assertExists()
    }

    @Test
    fun sheetFullArabic() = shootSheet(AppLanguage.ARABIC, "cancel_sheet_full", CancelSheet(BookingFixtures.quote(), checking = false))

    @Test
    fun sheetFullEnglish() = shootSheet(AppLanguage.ENGLISH, "cancel_sheet_full", CancelSheet(BookingFixtures.quote(), checking = false))

    @Test
    fun sheetFullDarkArabic() =
        shootSheet(AppLanguage.ARABIC, "cancel_sheet_full", CancelSheet(BookingFixtures.quote(), checking = false), SeeroThemeName.Dark)

    @Test
    fun sheetFullDarkEnglish() =
        shootSheet(AppLanguage.ENGLISH, "cancel_sheet_full", CancelSheet(BookingFixtures.quote(), checking = false), SeeroThemeName.Dark)

    /** Past the free-cancellation deadline: the server's 0 and the line that says so. */
    @Test
    fun sheetNoRefundArabic() = shootSheet(AppLanguage.ARABIC, "cancel_sheet_none", CancelSheet(NONE, checking = false))

    @Test
    fun sheetNoRefundEnglish() = shootSheet(AppLanguage.ENGLISH, "cancel_sheet_none", CancelSheet(NONE, checking = false))

    @Test
    fun sheetNoRefundDarkArabic() =
        shootSheet(AppLanguage.ARABIC, "cancel_sheet_none", CancelSheet(NONE, checking = false), SeeroThemeName.Dark)

    @Test
    fun sheetNoRefundDarkEnglish() =
        shootSheet(AppLanguage.ENGLISH, "cancel_sheet_none", CancelSheet(NONE, checking = false), SeeroThemeName.Dark)

    /** MS-B1b: sold with no free cancellation (a 0-day window): the server's 0 and "no free cancellation", no time. */
    @Test
    fun sheetNoFreeArabic() = shootSheet(AppLanguage.ARABIC, "cancel_sheet_no_free", CancelSheet(NO_FREE, checking = false))

    @Test
    fun sheetNoFreeEnglish() = shootSheet(AppLanguage.ENGLISH, "cancel_sheet_no_free", CancelSheet(NO_FREE, checking = false))

    @Test
    fun sheetNoFreeDarkArabic() =
        shootSheet(AppLanguage.ARABIC, "cancel_sheet_no_free", CancelSheet(NO_FREE, checking = false), SeeroThemeName.Dark)

    @Test
    fun sheetNoFreeDarkEnglish() =
        shootSheet(AppLanguage.ENGLISH, "cancel_sheet_no_free", CancelSheet(NO_FREE, checking = false), SeeroThemeName.Dark)

    /** No clear answer: it says so, and "Try again" sends the same cancel. */
    @Test
    fun sheetUnclearArabic() = shootSheet(AppLanguage.ARABIC, "cancel_sheet_unclear", UNCLEAR)

    @Test
    fun sheetUnclearEnglish() = shootSheet(AppLanguage.ENGLISH, "cancel_sheet_unclear", UNCLEAR)

    @Test
    fun sheetUnclearDarkArabic() = shootSheet(AppLanguage.ARABIC, "cancel_sheet_unclear", UNCLEAR, SeeroThemeName.Dark)

    @Test
    fun sheetUnclearDarkEnglish() = shootSheet(AppLanguage.ENGLISH, "cancel_sheet_unclear", UNCLEAR, SeeroThemeName.Dark)

    // ---------- Cancelled: the refund as the server tells it ----------

    /** Cancelled by its traveller, a card refund on its way by a date. */
    @Test
    fun refundOnWayArabic() = shootDetails(AppLanguage.ARABIC, "cancelled_refund_on_way", cancelledWith(BookingFixtures.cancellation()))

    @Test
    fun refundOnWayEnglish() = shootDetails(AppLanguage.ENGLISH, "cancelled_refund_on_way", cancelledWith(BookingFixtures.cancellation()))

    @Test
    fun refundOnWayDarkArabic() =
        shootDetails(
            AppLanguage.ARABIC,
            "cancelled_refund_on_way",
            cancelledWith(BookingFixtures.cancellation()),
            theme = SeeroThemeName.Dark,
        )

    @Test
    fun refundOnWayDarkEnglish() =
        shootDetails(
            AppLanguage.ENGLISH,
            "cancelled_refund_on_way",
            cancelledWith(BookingFixtures.cancellation()),
            theme = SeeroThemeName.Dark,
        )

    /** Paid with Vodafone Cash, cancelled by staff: they pay it back by hand, no date yet. */
    @Test
    fun refundStaffArabic() = shootDetails(AppLanguage.ARABIC, "cancelled_refund_staff", cancelledWith(STAFF))

    @Test
    fun refundStaffEnglish() = shootDetails(AppLanguage.ENGLISH, "cancelled_refund_staff", cancelledWith(STAFF))

    @Test
    fun refundDoneArabic() = shootDetails(AppLanguage.ARABIC, "cancelled_refund_done", cancelledWith(DONE))

    @Test
    fun refundDoneEnglish() = shootDetails(AppLanguage.ENGLISH, "cancelled_refund_done", cancelledWith(DONE))

    /** Cancelled after the free-cancellation deadline: nothing back. */
    @Test
    fun refundNoneArabic() = shootDetails(AppLanguage.ARABIC, "cancelled_refund_none", cancelledWith(NOTHING))

    @Test
    fun refundNoneEnglish() = shootDetails(AppLanguage.ENGLISH, "cancelled_refund_none", cancelledWith(NOTHING))

    // ---------- Behaviour ----------

    /** "Cancel booking" opens the sheet (the VM's state; the sheet's own window is not in the test's tree). */
    @Test
    fun `Cancel booking opens the confirm sheet`() {
        val vm = viewModel(confirmed(), BookingFixtures.quote())
        setDetails(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, vm)
        // The server's deadline (05:00 on 7 Oct, Cairo), its time left to right inside the line.
        compose
            .onNodeWithTag(TICKET_CANCEL_DEADLINE_TAG)
            .performScrollTo()
            .assert(hasText("Free cancellation until", substring = true))
            .assert(hasText("Oct", substring = true))
            .assert(hasText("05:00", substring = true))
        compose.onNodeWithTag(TICKET_CANCEL_TAG).performScrollTo().performClick()
        compose.waitForIdle()
        assertNotNull(vm.uiState.value.cancelSheet)
    }

    /** MS-B1b: no free cancellation is said in words; the payment time the server sends is never shown as a deadline. */
    @Test
    fun `no free cancellation - the details say so - no time`() {
        setDetails(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, viewModel(confirmed(), NO_FREE))
        compose
            .onNodeWithTag(TICKET_CANCEL_DEADLINE_TAG)
            .performScrollTo()
            .assertTextEquals("This booking has no free cancellation. Cancelling it gives no refund.")
    }

    @Test
    fun `no free cancellation - the sheet says so in Arabic - no time`() {
        setThemed(AppLanguage.ARABIC, SeeroThemeName.LakeBurullus, Alignment.BottomCenter) {
            CancelSheetContent(CancelSheet(NO_FREE, checking = false))
        }
        compose.onNodeWithText("الحجز ده مفيهوش إلغاء ببلاش. لو لغيته مش هيرجعلك فلوس.").assertExists()
        compose.onNodeWithText("09:30", substring = true).assertDoesNotExist()
    }

    /** Straight after paying the page is the confirmation: no cancel there, only on the details. */
    @Test
    fun `no cancel straight after paying`() {
        val vm = viewModel(confirmed(), BookingFixtures.quote())
        setDetails(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, vm, TicketEntry.Paid)
        compose.onNodeWithTag(TICKET_CANCEL_TAG).assertDoesNotExist()
    }

    @Test
    fun `a cancelled booking says who cancelled it and where the refund is`() {
        setDetails(AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, viewModel(cancelledWith(STAFF)))
        compose.onNodeWithTag(TICKET_NOTE_TAG).assertTextEquals("This booking was cancelled. It has no seat on the bus.")
        compose
            .onNodeWithTag(TICKET_REFUND_STATUS_TAG)
            .performScrollTo()
            .assertTextEquals("Our team will send it back and tell you when to expect it.")
    }

    private fun confirmed() = booking("CONFIRMED", "card")

    private fun cancelledWith(cancellation: BookingCancellationDto) =
        booking("CANCELLED", if (cancellation.initiator == "STAFF") "vodafone_cash" else "card").copy(cancellation = cancellation)

    /** The fixture's booking, in the language shot (as BookingConfirmedScreenshotTest's). */
    private var arabic = true

    private fun booking(
        status: String,
        method: String,
    ): BookingDto =
        BookingFixtures.heldBooking(
            status = status,
            title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
            dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
            city = if (arabic) "القاهرة" else "Cairo",
            placeName = if (arabic) "عبد المنعم رياض" else "Abdel Moneim Riad",
            method = method,
            host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
        )

    private fun viewModel(
        booking: BookingDto,
        quote: BookingCancellationQuoteDto? = null,
    ) = BookingConfirmedViewModel(
        REF,
        FakeBookingRepository(
            bookingByRef = { AppResult.Success(booking) },
            cancellationQuote = { quote?.let { AppResult.Success(it) } ?: AppResult.Failure(AppError.Network) },
        ),
    )

    private fun shootDetails(
        language: AppLanguage,
        golden: String,
        bookingFor: BookingDto,
        quote: BookingCancellationQuoteDto? = null,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        arabic = language == AppLanguage.ARABIC
        // Built again in the shot's language (the parameter was built before [arabic] was set).
        val booking = booking(bookingFor.status, bookingFor.method ?: "card").copy(cancellation = bookingFor.cancellation)
        setDetails(language, theme, viewModel(booking, quote))
        if (booking.status == "CONFIRMED") {
            // The celebration's file is read off the main thread: idle alone would shoot its empty box.
            compose.waitUntil(
                LOTTIE_LOAD_TIMEOUT_MS,
            ) { compose.onAllNodesWithTag(SEERO_LOTTIE_READY_TAG).fetchSemanticsNodes().isNotEmpty() }
        }
        val dark = if (theme == SeeroThemeName.Dark) "_dark" else ""
        compose.captureScreenshot("${golden}${dark}_${language.tag}")
    }

    private fun setDetails(
        language: AppLanguage,
        theme: SeeroThemeName,
        viewModel: BookingConfirmedViewModel,
        entry: TicketEntry = TicketEntry.Details,
    ) = setThemed(language, theme) {
        BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = entry, viewModel = viewModel)
    }

    /** The sheet's inside on its own (its window does not reach Robolectric's capture), at the screen's foot. */
    private fun shootSheet(
        language: AppLanguage,
        golden: String,
        sheet: CancelSheet,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        setThemed(language, theme, Alignment.BottomCenter) { CancelSheetContent(sheet) }
        val dark = if (theme == SeeroThemeName.Dark) "_dark" else ""
        compose.captureScreenshot("${golden}${dark}_${language.tag}")
    }

    private fun setThemed(
        language: AppLanguage,
        theme: SeeroThemeName,
        alignment: Alignment = Alignment.TopStart,
        content: @Composable () -> Unit,
    ) {
        val arabic = language == AppLanguage.ARABIC
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English, theme = theme, reducedMotion = true) {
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
        const val LOTTIE_LOAD_TIMEOUT_MS = 10_000L

        val STARTED =
            BookingFixtures.quote(cancellable = false, tier = "NONE", suggested = 0, reason = ApiErrorReasons.DEPARTURE_STARTED)
        val NONE = BookingFixtures.quote(tier = "NONE", suggested = 0)
        val NO_FREE = BookingFixtures.quote(tier = "NONE", suggested = 0, freeCancellation = false)
        val UNCLEAR = CancelSheet(BookingFixtures.quote(), checking = false, problem = CancelProblem.Unclear)
        val STAFF = BookingFixtures.cancellation(refundStatus = "REQUESTED", expectedBy = null, initiator = "STAFF")
        val DONE = BookingFixtures.cancellation(refundStatus = "SUCCEEDED", expectedBy = "2026-10-12T00:00:00+03:00")
        val NOTHING = BookingFixtures.cancellation(refund = 0, refundStatus = null, expectedBy = null)
    }
}
