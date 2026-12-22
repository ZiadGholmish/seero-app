package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.captureFullScreen
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.di.CheckoutConfig
import eg.seero.feature.booking.model.AppliedPromoDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.PaymentStartedDto
import eg.seero.feature.booking.model.PromoPreviewDto
import eg.seero.feature.booking.navigation.HoldRoute
import eg.seero.feature.booking.presentation.components.METHOD_CARD_TAG
import eg.seero.feature.booking.presentation.components.METHOD_TEST_CASH_TAG
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The checkout (M3-M1) × {ar, en} × {Vodafone Cash (the default), card, waiting on the payment page, declined, under a
 * minute left, the time ran out with the payment unconfirmed}, through the real view model on a fake repository and a
 * clock that only moves when the test moves it. A tall window, so the method rows, the fields and the pay bar are all
 * in one shot. M3-M3 adds the full matrix (dark, the leave-while-paying sheet, …).
 *
 * Record: `./gradlew :feature:booking:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1180dp-xhdpi")
class CheckoutScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private var now = Instant.parse("2026-10-09T19:27:30Z")
    private val clock =
        object : Clock {
            override fun now(): Instant = this@CheckoutScreenshotTest.now
        }

    private val hold =
        HoldRoute(
            ref = "BRL-7K4M2X9P",
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
            serverNow = "2026-10-09T22:27:30+03:00",
            totalAmount = 900,
            totalCurrency = "EGP",
            guestPhone = "+201012345678",
            // A hold placed on this install (MPC-M1): a promo code can be priced, so "Have a promo code?" shows.
            departureId = DEPARTURE,
            partySize = 2,
        )

    /** What the server says the booking is now. */
    private var status = "HELD"

    /** The server's `paymentAttemptsLeft`; none (an older server) unless a shot sets it. */
    private var attemptsLeft: Int? = null

    @Before
    fun setUp() {
        compose.mainClock.autoAdvance = false
    }

    @Test fun vodafoneCashArabic() = snapVodafoneCash(AppLanguage.ARABIC)

    @Test fun vodafoneCashEnglish() = snapVodafoneCash(AppLanguage.ENGLISH)

    @Test fun cardArabic() = snapCard(AppLanguage.ARABIC)

    @Test fun cardEnglish() = snapCard(AppLanguage.ENGLISH)

    @Test fun awaitingArabic() = snapAwaiting(AppLanguage.ARABIC)

    @Test fun awaitingEnglish() = snapAwaiting(AppLanguage.ENGLISH)

    @Test fun declinedArabic() = snapDeclined(AppLanguage.ARABIC)

    @Test fun declinedEnglish() = snapDeclined(AppLanguage.ENGLISH)

    @Test fun expiringArabic() = snapExpiring(AppLanguage.ARABIC)

    @Test fun expiringEnglish() = snapExpiring(AppLanguage.ENGLISH)

    @Test fun lateArabic() = snapLate(AppLanguage.ARABIC)

    @Test fun lateEnglish() = snapLate(AppLanguage.ENGLISH)

    @Test fun tooLateArabic() = snapTooLate(AppLanguage.ARABIC)

    @Test fun testCashArabic() = snapTestCash(AppLanguage.ARABIC)

    @Test fun testCashEnglish() = snapTestCash(AppLanguage.ENGLISH)

    @Test fun tooLateEnglish() = snapTooLate(AppLanguage.ENGLISH)

    @Test fun changeMethodArabic() = snapChangeMethod(AppLanguage.ARABIC)

    @Test fun changeMethodEnglish() = snapChangeMethod(AppLanguage.ENGLISH)

    @Test fun changeMethodTooLateArabic() = snapChangeMethodTooLate(AppLanguage.ARABIC)

    @Test fun changeMethodTooLateEnglish() = snapChangeMethodTooLate(AppLanguage.ENGLISH)

    @Test fun attemptsExhaustedArabic() = snapAttemptsExhausted(AppLanguage.ARABIC)

    @Test fun attemptsExhaustedEnglish() = snapAttemptsExhausted(AppLanguage.ENGLISH)

    @Test fun changeMethodLastArabic() = snapChangeMethodLast(AppLanguage.ARABIC)

    @Test fun changeMethodLastEnglish() = snapChangeMethodLast(AppLanguage.ENGLISH)

    @Test fun awaitingWalletArabic() = snapAwaitingWallet(AppLanguage.ARABIC)

    @Test fun awaitingWalletEnglish() = snapAwaitingWallet(AppLanguage.ENGLISH)

    @Test fun promoPreviewArabic() = snapPromoPreview(AppLanguage.ARABIC)

    @Test fun promoPreviewEnglish() = snapPromoPreview(AppLanguage.ENGLISH)

    @Test fun promoHeldArabic() = snapPromoHeld(AppLanguage.ARABIC)

    @Test fun promoHeldEnglish() = snapPromoHeld(AppLanguage.ENGLISH)

    @Test fun promoRefusedArabic() = snapPromoRefused(AppLanguage.ARABIC)

    @Test fun promoRefusedEnglish() = snapPromoRefused(AppLanguage.ENGLISH)

    @Test fun promoNotHereArabic() = snapPromoNotHere(AppLanguage.ARABIC)

    @Test fun promoNotHereEnglish() = snapPromoNotHere(AppLanguage.ENGLISH)

    @Test fun promoUncheckedArabic() = snapPromoUnchecked(AppLanguage.ARABIC)

    @Test fun promoUncheckedEnglish() = snapPromoUnchecked(AppLanguage.ENGLISH)

    @Test fun promoHeldNoListTotalArabic() = snapPromoHeldNoListTotal(AppLanguage.ARABIC)

    @Test fun promoHeldNoListTotalEnglish() = snapPromoHeldNoListTotal(AppLanguage.ENGLISH)

    private fun snapVodafoneCash(language: AppLanguage) {
        show(language, viewModel(language))
        capture("checkout_vf", language)
    }

    private fun snapCard(language: AppLanguage) {
        show(language, viewModel(language))
        compose.onNodeWithTag(METHOD_CARD_TAG).performClick()
        capture("checkout_card", language)
    }

    /** Paid on the hosted checkout, its answer not in yet: "finish paying on the secure page", reopen offered. */
    private fun snapAwaiting(language: AppLanguage) {
        val vm = viewModel(language)
        show(language, vm)
        status = "PAYMENT_PENDING"
        compose.runOnUiThread { vm.pay() }
        capture("checkout_awaiting", language)
    }

    /** Vodafone Cash asked on the phone: no page to open, so the bar is "Pay another way" alone. */
    private fun snapAwaitingWallet(language: AppLanguage) {
        val vm = viewModel(language, payment = AppResult.Success(BookingFixtures.paymentStarted(walletPending = true)))
        show(language, vm)
        status = "PAYMENT_PENDING"
        compose.runOnUiThread { vm.pay() }
        capture("checkout_awaiting_wallet", language)
    }

    /** The provider refused to start it: the form stays, saying why. */
    private fun snapDeclined(language: AppLanguage) {
        val declined = AppError.Api(code = ApiErrorCodes.PAYMENT_DECLINED, message = null, httpStatus = 402)
        val vm = viewModel(language, payment = AppResult.Failure(declined))
        show(language, vm)
        compose.runOnUiThread { vm.pay() }
        capture("checkout_declined", language, full = true)
    }

    /** 00:42 left: the pay button still works, the countdown in its last-minute colour. */
    private fun snapExpiring(language: AppLanguage) {
        val vm = viewModel(language)
        now += 14.minutes + 18.seconds
        show(language, vm)
        capture("checkout_expiring", language)
    }

    /** The deadline passed with the payment unconfirmed: still waiting, late money can confirm it or is refunded. */
    private fun snapLate(language: AppLanguage) {
        val vm = viewModel(language)
        show(language, vm)
        status = "EXPIRED"
        compose.runOnUiThread { vm.pay() }
        compose.waitForIdle()
        now += 16.minutes
        compose.runOnUiThread { vm.onCheckoutClosed() }
        capture("checkout_late", language)
    }

    /** Under the server's last minute (`HOLD_EXPIRED` from the start): the form stays, saying it is too late to pay. */
    private fun snapTooLate(language: AppLanguage) {
        val tooLate = AppError.Api(code = ApiErrorCodes.HOLD_EXPIRED, message = null, httpStatus = 410)
        val vm = viewModel(language, payment = AppResult.Failure(tooLate))
        now += 14.minutes + 30.seconds
        show(language, vm)
        compose.runOnUiThread { vm.pay() }
        capture("checkout_too_late", language, full = true)
    }

    /**
     * "Pay another way?" (abandonPayment, 2026-11-19) over the page waiting on the hosted checkout. The sheet's own window
     * does not reach Robolectric's capture: the shot draws its inside over the dimmed page, as the leave sheet's does.
     */
    private fun snapChangeMethod(language: AppLanguage) {
        val vm = viewModel(language)
        show(language, vm)
        status = "PAYMENT_PENDING"
        compose.runOnUiThread { vm.pay() }
        compose.waitForIdle()
        compose.runOnUiThread { vm.requestChangeMethod() }
        compose.waitForIdle()
        val state = vm.uiState.value
        compose.runOnUiThread { vm.dismissChangeMethod() }
        sheetShot.value = { ChangeMethodSheetContent(state) }
        capture("checkout_change_method", language)
    }

    /**
     * "Pay another way?" on the hold's last attempt (`paymentAttemptsLeft` 0 while it waits): it only stops the waiting;
     * the seats are then released and held again to pay.
     */
    private fun snapChangeMethodLast(language: AppLanguage) {
        val vm = viewModel(language)
        show(language, vm)
        // The hold's fifth payment: started, it leaves none.
        status = "PAYMENT_PENDING"
        attemptsLeft = 0
        compose.runOnUiThread { vm.pay() }
        compose.waitForIdle()
        compose.runOnUiThread { vm.onCheckoutClosed() }
        compose.waitForIdle()
        compose.runOnUiThread { vm.requestChangeMethod() }
        compose.waitForIdle()
        val state = vm.uiState.value
        check(state.attemptsExhausted && state.isChangeMethodConfirmVisible)
        compose.runOnUiThread { vm.dismissChangeMethod() }
        sheetShot.value = { ChangeMethodSheetContent(state) }
        capture("checkout_change_method_last", language)
    }

    /** The server refused to give the payment up (`HOLD_EXPIRED`): still waiting, "too late to pay another way". */
    private fun snapChangeMethodTooLate(language: AppLanguage) {
        val tooLate = AppError.Api(code = ApiErrorCodes.HOLD_EXPIRED, message = null, httpStatus = 410)
        val vm = viewModel(language, abandon = AppResult.Failure(tooLate))
        show(language, vm)
        status = "PAYMENT_PENDING"
        compose.runOnUiThread { vm.pay() }
        compose.waitForIdle()
        compose.runOnUiThread {
            vm.requestChangeMethod()
            vm.confirmChangeMethod()
        }
        capture("checkout_change_method_too_late", language)
    }

    /** The hold has started its five payments (`PAYMENT_ATTEMPTS_EXHAUSTED`): said, the form off, "hold again" offered. */
    private fun snapAttemptsExhausted(language: AppLanguage) {
        val exhausted =
            AppError.Api(
                code = ApiErrorCodes.CONFLICT,
                message = null,
                httpStatus = 409,
                reason = ApiErrorReasons.PAYMENT_ATTEMPTS_EXHAUSTED,
            )
        val vm = viewModel(language, payment = AppResult.Failure(exhausted))
        show(language, vm)
        compose.runOnUiThread { vm.pay() }
        capture("checkout_attempts_exhausted", language)
    }

    /**
     * A server that takes test cash (MV-M4): its row last, with the "Test" badge, picked; the fields are the full name and
     * a mobile number, and the pay button says the total.
     */
    private fun snapTestCash(language: AppLanguage) {
        val route = hold.copy(paymentMethods = BookingFixtures.WITH_TEST_CASH)
        show(language, viewModel(language, route = route, paymentMethods = BookingFixtures.WITH_TEST_CASH), route)
        compose.onNodeWithTag(METHOD_TEST_CASH_TAG).performClick()
        capture("checkout_test_cash", language)
    }

    /** MPC-M1: a code typed and previewed: its discount line, the old total struck through, the pay button's new total. */
    private fun snapPromoPreview(language: AppLanguage) {
        val vm = viewModel(language)
        show(language, vm)
        compose.runOnUiThread {
            vm.openPromo()
            vm.onPromoTextChange("eid10")
            vm.applyPromo()
        }
        capture("checkout_promo_preview", language)
    }

    /** MPC-M1: the hold placed with a link's code: "SUMMER25 applied" with Remove, no field. */
    private fun snapPromoHeld(language: AppLanguage) {
        val route =
            hold.copy(
                totalAmount = 700,
                listTotalAmount = 900,
                promoCode = "SUMMER25",
                promoDiscountAmount = 200,
            )
        show(language, viewModel(language, route = route, heldPromo = AppliedPromoDto("SUMMER25", MoneyDto(200, "EGP"))), route)
        capture("checkout_promo_held", language)
    }

    /** MPC-M1: a link's code the hold refused (expired): in the field with the reason, the full price. */
    private fun snapPromoRefused(language: AppLanguage) {
        val route = hold.copy(offeredPromoCode = "OLD10", offeredPromoRefusal = ApiErrorReasons.PROMO_EXPIRED)
        show(language, viewModel(language, route = route), route)
        capture("checkout_promo_refused", language)
    }

    /**
     * MPC-M1 review #8 (MPC-M2), off contract: the hold's code with no price before it. "SUMMER25 applied" without Remove,
     * which would have shown the discounted total while the full one was charged.
     */
    private fun snapPromoHeldNoListTotal(language: AppLanguage) {
        val route = hold.copy(totalAmount = 700, promoCode = "SUMMER25", promoDiscountAmount = 200)
        val vm = viewModel(language, route = route, heldPromo = AppliedPromoDto("SUMMER25", MoneyDto(200, "EGP")), listTotal = null)
        show(language, vm, route)
        capture("checkout_promo_held_no_list_total", language)
    }

    /** MPC-M1 review #1: a hold reopened with no departure known (an older server's read) offers no new code, and says so. */
    private fun snapPromoNotHere(language: AppLanguage) {
        val route = hold.copy(departureId = null)
        show(language, viewModel(language, route = route), route)
        capture("checkout_promo_not_here", language)
    }

    /** MPC-M1 review #4: a code that could not be checked (too many tries): the reason, and how to pay without it. */
    private fun snapPromoUnchecked(language: AppLanguage) {
        val limited = AppResult.Failure(AppError.Api(ApiErrorCodes.RATE_LIMITED, "slow down", 429))
        val vm = viewModel(language, preview = limited)
        show(language, vm)
        compose.runOnUiThread {
            vm.openPromo()
            vm.onPromoTextChange("eid10")
            vm.applyPromo()
        }
        capture("checkout_promo_unchecked", language)
    }

    private fun viewModel(
        language: AppLanguage,
        payment: AppResult<PaymentStartedDto> = AppResult.Success(BookingFixtures.paymentStarted()),
        route: HoldRoute = hold,
        paymentMethods: List<String>? = null,
        abandon: AppResult<BookingDto>? = null,
        heldPromo: AppliedPromoDto? = null,
        preview: AppResult<PromoPreviewDto>? = null,
        listTotal: MoneyDto? = MoneyDto(900, "EGP"),
    ): HoldViewModel {
        val arabic = language == AppLanguage.ARABIC
        val repository =
            FakeBookingRepository(
                heldBooking = { _, _ ->
                    AppResult.Success(
                        BookingFixtures.heldBooking(
                            status = status,
                            serverNow = (Instant.parse("2026-10-09T19:27:30Z") + (now - START)).toString(),
                            title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                            dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
                            city = if (arabic) "القاهرة" else "Cairo",
                            placeName = if (arabic) "عبد المنعم رياض" else "Abdel Moneim Riad",
                            paymentMethods = paymentMethods,
                            paymentAttemptsLeft = attemptsLeft,
                            total = MoneyDto(if (heldPromo != null) 700 else 900, "EGP"),
                            listTotal = listTotal,
                            promo = heldPromo,
                        ),
                    )
                },
                startPayment = { _, _ -> payment },
                previewPromo = { request ->
                    preview ?: AppResult.Success(
                        PromoPreviewDto(
                            code = request.code,
                            applies = true,
                            listTotal = MoneyDto(900, "EGP"),
                            discount = MoneyDto(90, "EGP"),
                            total = MoneyDto(810, "EGP"),
                        ),
                    )
                },
            ).apply {
                abandon?.let { answer -> abandonPayment = { answer } }
                session.value =
                    SessionState.SignedIn(
                        accountName = if (arabic) "ندى حسن" else "Nada Hassan",
                        profileComplete = true,
                        providers = setOf("google"),
                    )
            }
        return HoldViewModel(route, repository, FakeActiveHoldStore(), clock, checkout = CheckoutConfig("eg.seero.app://checkout"))
    }

    /** A sheet's inside drawn over the page, for the shots ([snapChangeMethod]). */
    private val sheetShot = mutableStateOf<(@Composable () -> Unit)?>(null)

    private fun show(
        language: AppLanguage,
        viewModel: HoldViewModel,
        route: HoldRoute = hold,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        // The hosted checkout never opens in a test: the browser hands straight back.
                        HoldScreen(hold = route, onEnded = {}, viewModel = viewModel, browser = { _, _ -> })
                        sheetShot.value?.let { sheet ->
                            Box(Modifier.fillMaxSize().background(SeeroTheme.colors.scrim), contentAlignment = Alignment.BottomCenter) {
                                Box(
                                    Modifier
                                        .clip(SeeroTheme.shapes.sheet)
                                        .background(MaterialTheme.colorScheme.surface)
                                        .padding(top = SeeroSpacing.xl),
                                ) { sheet() }
                            }
                        }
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
        // A payment that did not start opens the error sheet (ERR-M1): a second window, which only the whole screen shows.
        full: Boolean = false,
    ) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        if (full) {
            // The sheet opens on the frame after the refusal lands, then slides up: settle once more.
            compose.mainClock.advanceTimeBy(SETTLE_MS)
            compose.waitForIdle()
            compose.captureFullScreen("${prefix}_${language.tag}")
        } else {
            compose.captureScreenshot("${prefix}_${language.tag}")
        }
    }

    private companion object {
        const val SETTLE_MS = 1_000L
        val START: Instant = Instant.parse("2026-10-09T19:27:30Z")
        const val DEPARTURE = "0199c3a0-5eed-7000-8000-000000000601"
    }
}
