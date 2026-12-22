package eg.seero.feature.booking.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.network.Connectivity
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.datastore.ActiveHoldStore
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.booking.data.BookingRepository
import eg.seero.feature.booking.di.CheckoutConfig
import eg.seero.feature.booking.model.AppliedPromoDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.PayerRequest
import eg.seero.feature.booking.model.PaymentStartedDto
import eg.seero.feature.booking.model.PromoPreviewRequest
import eg.seero.feature.booking.model.StartPaymentRequest
import eg.seero.feature.booking.navigation.HoldRoute
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Where the hold stands, as far as this screen knows. */
internal enum class HoldPhase {
    /** Counting down against the server's deadline. */
    Holding,

    /** The countdown reached zero; the booking is being re-read, never assumed gone. */
    Checking,

    /** The server says the seats are no longer held (expired, or released elsewhere). */
    Expired,

    /** The user backed out and the server released the seats. */
    Released,

    /**
     * The user backed out but the release did not get through, or a payment was under way (M3-M1), which a release
     * cannot undo: the server frees the seats at the deadline, or the payment confirms the booking.
     */
    LeftUnreleased,

    /** The server says the booking is paid (CONFIRMED): the screen hands over to the confirmation (M3-M1). */
    Paid,
    ;

    /** Phases after which the screen leaves. */
    val isEnded: Boolean get() = this == Expired || this == Released || this == LeftUnreleased || this == Paid
}

internal data class HoldUiState(
    val ref: String,
    val totalAmount: Long,
    val totalCurrency: String,
    /** The total's exact piastres (M3-M15); null from an older server. */
    val totalPiastres: Long? = null,
    val phase: HoldPhase = HoldPhase.Holding,
    /** Seconds left, rounded up; drives `mm:ss`. */
    val secondsLeft: Int = 0,
    /** Minutes left, rounded up; only this is announced, so a screen reader speaks once a minute. */
    val minutesLeft: Int = 0,
    /** Share of the hold still left, 1 → 0, against the hold's length on the server's clock. */
    val progress: Float = 1f,
    /** The re-read booking: the trip summary. Null until `GET /bookings/{ref}` first answers. */
    val booking: BookingDto? = null,
    /** The last re-read at zero failed; shown under the countdown while it retries. */
    val checkError: AppError? = null,
    val isLeaveConfirmVisible: Boolean = false,
    val isReleasing: Boolean = false,
    /** The release failed; the dialog says so and offers to leave anyway. */
    val releaseError: AppError? = null,
    /** The screen has passed the end on ([HoldViewModel.onEndReported]); it must not pass it on twice. */
    val isEndReported: Boolean = false,
    /**
     * The methods offered, in order (MV-M4): the server's list ([HoldRoute.paymentMethods], then each HELD read), card
     * and Vodafone Cash when it sends none. Test cash only when the server lists it.
     */
    val methods: List<PaymentMethod> = PaymentMethod.DEFAULT_OFFERED,
    /** Checkout (M3-M1) from here on. Vodafone Cash by default (HANDOFF screen 5), always one of [methods]. */
    val method: PaymentMethod = PaymentMethod.VodafoneCash,
    val payer: PayerForm = PayerForm(),
    /** A pay tap found a field wrong: the fields say which from then on. */
    val showPayerErrors: Boolean = false,
    val payment: PaymentStep = PaymentStep.Choosing,
    /** Starting the payment failed (`PAYMENT_DECLINED`, no connection, …); the person may try again. */
    val paymentError: AppError? = null,
    /** The provider declined at its checkout: the booking read HELD again after a payment was started. */
    val declined: Boolean = false,
    /** The hosted checkout of the payment under way, to open again if its tab was closed before paying. */
    val checkoutUrl: String? = null,
    /** One-shot: the screen opens this in the browser, then calls [HoldViewModel.onCheckoutClosed]. */
    val checkoutToOpen: String? = null,
    /** The link the checkout returns to (this build's, under the booking's reference); the iOS session watches its scheme. */
    val checkoutReturnUrl: String? = null,
    /** One-shot: paying needs a sign-in; the screen opens the sign-in sheet, then [HoldViewModel.onSignInShown]. */
    val signInRequested: Boolean = false,
    /**
     * One-shot (GAP-M4): paying needs the account's missing name or phone; the screen opens "One more step" over itself
     * with the payer's fields, then [HoldViewModel.onProfileAskShown].
     */
    val profileRequested: Boolean = false,
    /** "Pay another way?" is asked: the payment under way would be given up (`abandonPayment`). */
    val isChangeMethodConfirmVisible: Boolean = false,
    /** `abandonPayment` is on its way; the sheet stays up and further taps are ignored. */
    val isChangingMethod: Boolean = false,
    /** Giving the payment up failed (no connection, …); said in the sheet, which offers to try again. */
    val changeMethodError: AppError? = null,
    /**
     * The server refused to give the payment up for lack of time (HOLD_EXPIRED): nothing changed, the screen keeps
     * waiting for this payment and no longer offers another way.
     */
    val changeMethodTooLate: Boolean = false,
    /**
     * This hold has had all its payment attempts: a read said `paymentAttemptsLeft` 0, or `startPayment` refused with
     * CONFLICT + `PAYMENT_ATTEMPTS_EXHAUSTED` (an older read, or a race). The booking is still HELD (or its last payment
     * waits) but takes no more starts: no picker, no "pay another way"; the pay bar offers to release and hold again.
     */
    val attemptsExhausted: Boolean = false,
    /**
     * The platform says the phone has no connection (MO-M3): pay, open the payment page again, pay another way and hold
     * again are disabled with their reason, never queued. The countdown keeps running from the server's deadline.
     */
    val offline: Boolean = false,
    /** MPC-M1: the seats before the hold's promo code (`HeldSeats` / `Booking.listTotal`); null without a code. */
    val holdListTotal: MoneyDto? = null,
    /** MPC-M1: the code the hold is priced with, as the server last said; null without one. */
    val holdPromo: AppliedPromoDto? = null,
    /** MPC-M1: "Have a promo code?": the field, its live preview and what paying sends. */
    val promo: CheckoutPromo = CheckoutPromo(),
) {
    /** MPC-M1: the price shown and paid, all the server's figures ([checkoutPrice]). */
    val price: CheckoutPrice
        get() = checkoutPrice(holdTotal, holdListTotal, holdPromo, promo)

    /** The hold's own total, as the server last said (before any new code's preview). */
    val holdTotal: MoneyDto get() = MoneyDto(totalAmount, totalCurrency, totalPiastres)

    /**
     * The hold's code may be taken off: it has one, and its price before it is known to show (MPC-M1 review #8; on contract
     * `listTotal` comes with every code). Without it, Remove is not offered rather than show a price the server won't charge.
     */
    val holdCodeRemovable: Boolean
        get() = holdPromo != null && holdListTotal != null

    /** MPC-M1: `StartPaymentRequest.promoCode` ([promoCodeToSend]). */
    val promoCodeToSend: String?
        get() = promoCodeToSend(holdPromo, promo)

    /** The pay button is live: seats still held with time left, and no payment started or starting. */
    val canPay: Boolean
        get() = phase == HoldPhase.Holding && secondsLeft > 0 && payment == PaymentStep.Choosing && !attemptsExhausted

    /**
     * "Pay another way" is offered: a payment waits for the provider ([PaymentStep.canChangeMethod]) with more than the
     * server's last minute left on the deadline the customer sees. Also on the hold's last attempt: giving it up is the
     * way back to HELD, from where the seats can be released and held again (a release is refused while it waits).
     */
    val canChangeMethod: Boolean
        get() = payment.canChangeMethod && phase == HoldPhase.Holding && !isChangeMethodTooLate

    /**
     * Too late to give the payment up: the server said so (HOLD_EXPIRED), or the deadline is within its last minute
     * (`booking.policy.payment.min-remaining`, mirrored as [HoldViewModel.MIN_REMAINING_TO_CHANGE]), where it always
     * refuses. The screen says so instead of offering it; the payment is still waited for.
     */
    val isChangeMethodTooLate: Boolean
        get() =
            payment.canChangeMethod &&
                (changeMethodTooLate || secondsLeft <= HoldViewModel.MIN_REMAINING_TO_CHANGE.inWholeSeconds)
}

/**
 * The held seats (HANDOFF screen 5, "Payment", step 2 of 3): the countdown, and since M3-M1 the checkout.
 *
 * The countdown is deadline-driven: each tick reads [clock] against a [HoldDeadline] built from the
 * server's `holdExpiresAt` and `serverNow`, never a counter decremented per tick, so a late tick or a
 * backgrounded app cannot make it drift. The deadline is re-built from a fresh `GET /bookings/{ref}`
 * every time the screen starts ([onStart]: first open, back from the background, back from a trip
 * opened over it by a link, restored after process death) and when it reaches zero.
 *
 * At zero nothing is assumed: the booking is re-read. Still held with time left (the device clock
 * ran fast) → keep counting; anything else → [HoldPhase.Expired]; no answer → retry with backoff.
 *
 * The device's stored hold ([activeHold], Home's "Continue your booking") is forgotten as soon as
 * the seats are released or the server says they are no longer held. Not when the user leaves after
 * a failed release ([leaveWithoutRelease]): the seats are still held then, and the Home card is the
 * way back to them.
 *
 * **Checkout (M3-M1).** [pay] checks the payer's fields, asks for a sign-in when nobody is signed in (paying needs a
 * customer's token; the sign-in sheet, no OTP), then `startPayment`s. Since GAP-M1 (user 2026-12-18) a sign-in asked for by
 * the pay button goes on to pay by itself once it is done and the profile is complete ([resumePayIfSignedIn]). Since GAP-M4
 * (user 2026-12-18) a signed-in account without a name or phone is asked for them first ("One more step", over this
 * screen), and Save goes on to pay the same way; "Later" pays nothing, and the next tap asks again. From then on the booking is PAYMENT_PENDING and
 * the answer comes from polling `getBooking` (every [POLL] while the screen shows, and at once when it comes back from
 * the browser), never assumed:
 * - CONFIRMED (or COMPLETED) → [HoldPhase.Paid]: the stored hold and its reminder are forgotten.
 * - PAYMENT_PENDING → still waiting, whatever the countdown says: the server's grace (invisible) keeps the seats
 *   while the payment completes, so a past deadline then is not "time is up".
 * - HELD again → the provider declined it; the person may pay again before the deadline ([HoldUiState.declined]).
 * - EXPIRED → [PaymentStep.Late]: late money can still confirm it, or is refunded automatically; polled more slowly.
 * While a payment is under way Back cannot release the seats (`releaseHold` would answer CONFLICT): it only leaves.
 * Until the deadline it may instead be given up for another method ([confirmChangeMethod], `abandonPayment`): back to
 * the methods with the same deadline, and polling as usual after the next start (either payment may confirm it).
 */
internal class HoldViewModel(
    private val hold: HoldRoute,
    private val repository: BookingRepository,
    private val activeHold: ActiveHoldStore,
    private val clock: Clock = Clock.System,
    /**
     * The "about to expire" reminder (M3-M7): moved to each fresh deadline, gone once the seats are released or no
     * longer held. Kept on [leaveWithoutRelease]: the seats are still held then.
     */
    private val reminders: HoldReminderSchedule = NoHoldReminderSchedule,
    /** Where the hosted checkout returns to (M3-M1); none by default. */
    private val checkout: CheckoutConfig = CheckoutConfig(),
    /** Whether the phone is online (MO-M3): what needs the server is disabled offline; back online the hold is re-read. */
    private val connectivity: Connectivity = Connectivity.AlwaysOnline,
) : ViewModel() {
    /** The hold's full length by the server's clock, from the answer that placed it; never re-derived. */
    private val holdLength: Duration? =
        hold.holdLengthSeconds?.seconds?.takeIf { it.isPositive() } ?: HoldDeadline.length(hold.holdExpiresAt, hold.serverNow)

    /**
     * Until the first re-read answers, the route's own answer stands in. It is fresh on a normal
     * open and on a reopen ([reopenedHold]: the caller has just read the booking); after process
     * death it is stale (too generous), which the re-read on start corrects.
     */
    private var deadline: HoldDeadline? = HoldDeadline.from(hold.holdExpiresAt, hold.serverNow, clock.now())

    private var ticker: Job? = null
    private var reread: Job? = null

    /** When to re-read next while [HoldPhase.Checking], and how many re-reads have come back empty. */
    private var nextCheckAt: Instant? = null
    private var emptyChecks = 0

    /** When to read the booking next while a payment is under way, and how many of those reads failed in a row. */
    private var nextPollAt: Instant? = null
    private var failedPolls = 0

    /**
     * Bumped as a payment starts and once it has started: a read launched before then may answer HELD from before the
     * start and would pass for a decline (M3-M1 review #1), so its answer is dropped.
     */
    private var paymentGeneration = 0

    /**
     * What `startPayment` sends as `pickupId` (MK-M1): the route's (set only for a hold handed over, which did not take
     * the pickup picked), until the server says it is not the trip's.
     */
    private var pickupToSend: String? = hold.pickupId

    /**
     * GAP-M1: the pay button asked for a sign-in, and the payment goes on by itself once it is done ([resumePayIfSignedIn]).
     * Dropped when the sheet is closed signed out, or when the person pays themselves.
     */
    private var payAfterSignIn = false

    /**
     * Seen signed out since [payAfterSignIn] was set. Resuming needs a new sign-in, not the token that was just refused:
     * resuming under that one would only be refused again, and again.
     */
    private var signedOutSinceAsked = false

    /**
     * GAP-M4: the pay button asked for the account's missing name or phone ("One more step" over this screen), and the
     * payment goes on by itself once the profile is complete ([resumePayIfSignedIn]). Unlike [payAfterSignIn] it needs no
     * new sign-in: the profile was incomplete when it was asked, so turning complete is the answer. Dropped when the screen
     * is hidden, on a sign-out, or when the person pays themselves; left up by "Later", where the profile stays
     * incomplete, so nothing pays until the next tap (which asks again).
     */
    private var payAfterProfile = false

    private val _uiState =
        MutableStateFlow(
            HoldUiState(
                ref = hold.ref,
                totalAmount = hold.totalAmount,
                totalCurrency = hold.totalCurrency,
                totalPiastres = hold.totalPiastres,
                payer = PayerForm.prefilled(hold.guestPhone, hold.guestName),
                checkoutReturnUrl = checkout.returnUrlFor(hold.ref),
                holdListTotal = hold.listTotalAmount?.let { MoneyDto(it, hold.totalCurrency, hold.listTotalPiastres) },
                holdPromo =
                    hold.promoCode?.let { code ->
                        hold.promoDiscountAmount?.let {
                            AppliedPromoDto(
                                code,
                                MoneyDto(it, hold.totalCurrency, hold.promoDiscountPiastres),
                            )
                        }
                    },
                promo = offeredPromo(hold),
            ).withMethods(PaymentMethod.offered(hold.paymentMethods)),
        )
    val uiState: StateFlow<HoldUiState> = _uiState.asStateFlow()

    /** The promo preview waiting out its debounce, or on its way (MPC-M1); a newer one replaces it. */
    private var previewJob: Job? = null

    init {
        refreshClock()
        // The payer's name from the account once someone is signed in (M3-M1), unless one was typed already.
        viewModelScope.launch {
            repository.session.collect { session ->
                if (session is SessionState.SignedOut) {
                    signedOutSinceAsked = true
                    // GAP-M4: the account asked for its details is gone; the next tap asks for a sign-in instead.
                    payAfterProfile = false
                }
                // The sheet's Save completes the profile while this screen shows under it: the payment goes on now.
                resumePayIfSignedIn()
                val name = (session as? SessionState.SignedIn)?.accountName?.takeIf { it.isNotBlank() } ?: return@collect
                _uiState.update { if (it.payer.name.isBlank()) it.copy(payer = it.payer.copy(name = name)) else it }
            }
        }
        viewModelScope.launch {
            connectivity.online.collect { online ->
                val wasOffline = _uiState.value.offline
                _uiState.update { it.copy(offline = !online) }
                // Back online while the screen is shown (it ticks): the hold as the server has it now, as on a return.
                val shown = ticker?.isActive == true && !_uiState.value.phase.isEnded
                if (online && wasOffline && shown) reread()
            }
        }
    }

    /** The screen is visible: re-sync from the server and tick. */
    fun onStart() {
        if (_uiState.value.phase.isEnded) return
        reread()
        if (ticker?.isActive != true) {
            ticker =
                viewModelScope.launch {
                    while (isActive) {
                        tick()
                        delay(TICK)
                    }
                }
        }
        // Back from the sign-in sheet: closed signed out, the person decides again; signed in, the payment goes on.
        if (payAfterSignIn && repository.session.value is SessionState.SignedOut) payAfterSignIn = false
        resumePayIfSignedIn()
    }

    /**
     * GAP-M1 (user 2026-12-18; M3-M1 had the person tap pay again): after a sign-in the pay button asked for, the payment
     * starts without a second tap, but only
     * - while this screen shows ([ticker]): not under the sign-in sheet, which is still up when the session flips;
     * - once the profile is complete: the hosted checkout must not open over "One more step" (after its Later, nothing
     *   pays; the next tap on pay asks again, GAP-M4);
     * - after a new sign-in ([signedOutSinceAsked]), or (GAP-M4) once the profile the pay button asked for is complete
     *   ([payAfterProfile]).
     * [pay] itself still checks the rest (offline, the phase, a promo code to price first).
     */
    private fun resumePayIfSignedIn() {
        val afterSignIn = payAfterSignIn && signedOutSinceAsked
        if (!afterSignIn && !payAfterProfile) return
        if (ticker?.isActive != true) return
        val session = repository.session.value as? SessionState.SignedIn ?: return
        if (!session.profileComplete) return
        payAfterSignIn = false
        payAfterProfile = false
        pay()
    }

    /** The pay button needs a sign-in: the sheet opens, and the payment goes on after it ([resumePayIfSignedIn]). */
    private fun askSignInToPay(state: HoldUiState): HoldUiState {
        payAfterSignIn = true
        signedOutSinceAsked = repository.session.value !is SessionState.SignedIn
        return state.copy(payment = PaymentStep.Choosing, signInRequested = true)
    }

    /**
     * GAP-M4: signed in, but the account has no name or phone: "One more step" opens over this screen, and the payment goes
     * on after its Save ([resumePayIfSignedIn]). This ask carries the pay tap from here, so a sign-in's is dropped.
     */
    private fun askProfileToPay(state: HoldUiState): HoldUiState {
        payAfterSignIn = false
        payAfterProfile = true
        return state.copy(payment = PaymentStep.Choosing, profileRequested = true)
    }

    /** The screen is hidden: stop ticking (the deadline does not move, so nothing is lost). */
    fun onStop() {
        ticker?.cancel()
        ticker = null
        // GAP-M1: hidden while signed in, the sign-in a payment waited for is over (the sheet pushed over this screen hides
        // it signed out). The person has moved on ("Later", then elsewhere): coming back must not start a payment untapped.
        if (payAfterSignIn && repository.session.value is SessionState.SignedIn) payAfterSignIn = false
        // GAP-M4: the same for the details the pay button asked for. The sheet is an overlay and does not hide this
        // screen; going to the background with it up drops the ask too, so Save after coming back needs a tap.
        payAfterProfile = false
    }

    /**
     * The reminder's pre-prompt was answered (M3-M7): read the hold again, so its reminder is scheduled afresh now that
     * notifications may be allowed (iOS may not keep a request added before the permission was granted).
     */
    fun onReminderPromptDone() {
        if (!_uiState.value.phase.isEnded) reread()
    }

    /** The screen has handed the end of the hold to navigation. */
    fun onEndReported() = _uiState.update { it.copy(isEndReported = true) }

    /** Back (top bar or system): confirm before the seats are given up. */
    fun requestLeave() {
        // While the payment starts there is nothing true to offer: releasing would race it (M3-M1 review #4). Its
        // answer comes in moments, and Back then offers what fits.
        // Nor while the payment is being given up: its answer decides what the screen is, in a moment.
        val state = _uiState.value
        if (state.phase.isEnded || state.payment == PaymentStep.Starting || state.isChangingMethod) return
        _uiState.update { it.copy(isLeaveConfirmVisible = true, releaseError = null) }
    }

    fun dismissLeave() {
        if (_uiState.value.isReleasing) return
        _uiState.update { it.copy(isLeaveConfirmVisible = false, releaseError = null) }
    }

    /**
     * Release the seats and leave. `releaseHold` is idempotent (204 also when already expired or
     * released), so a release racing the deadline is safe. If it fails, the dialog says so and
     * offers [leaveWithoutRelease].
     */
    fun confirmLeave() {
        val state = _uiState.value
        if (state.isReleasing || state.phase.isEnded) return
        if (state.payment.isUnderWay) {
            // Nothing to release (it would answer CONFLICT): the payment confirms the booking or the seats free
            // themselves. The stored hold stays, so Home's card leads back to it.
            leaveWithoutRelease()
            return
        }
        _uiState.update { it.copy(isReleasing = true, releaseError = null) }
        releaseSeats()
    }

    /**
     * `releaseHold`, for the leave sheet ([confirmLeave]) and for "Release seats and hold again" ([releaseAndHoldAgain]).
     * Released: the screen ends. A failure is said in the leave sheet (shown for it if it was not up), with "leave
     * anyway"; a CONFLICT (a payment started meanwhile) reads the booking instead.
     */
    private fun releaseSeats() {
        viewModelScope.launch {
            when (val result = repository.releaseHold(hold.ref, hold.guestPhone)) {
                is AppResult.Success -> {
                    stopAll()
                    activeHold.clear(hold.ref)
                    reminders.onEnded(hold.ref)
                    _uiState.update { it.copy(isReleasing = false, isLeaveConfirmVisible = false, phase = HoldPhase.Released) }
                }
                is AppResult.Failure ->
                    if (result.error.isCode(ApiErrorCodes.CONFLICT)) {
                        // A payment started meanwhile (another device, or a late answer): "leave anyway" would be
                        // wrong (M2-M2 carried note). Read the booking: it shows the payment under way or done.
                        _uiState.update { it.copy(isReleasing = false, isLeaveConfirmVisible = false) }
                        reread()
                    } else {
                        _uiState.update { it.copy(isReleasing = false, releaseError = result.error, isLeaveConfirmVisible = true) }
                    }
            }
        }
    }

    /**
     * Leave after a failed release. The server frees the seats at the deadline on its own (the
     * sweeper), so the only cost is that they stay off sale until then.
     */
    fun leaveWithoutRelease() {
        if (_uiState.value.isReleasing) return
        stopAll()
        _uiState.update { it.copy(isLeaveConfirmVisible = false, phase = HoldPhase.LeftUnreleased) }
    }

    private fun tick() {
        val now = clock.now()
        refreshClock(now)
        val state = _uiState.value
        when {
            // Being given up: a poll now could answer from either side of that and undo it; the answer decides.
            state.isChangingMethod -> Unit
            // A payment under way is polled on its own rhythm; zero on the countdown means nothing then.
            state.payment.isUnderWay -> if (reread?.isActive != true && now >= (nextPollAt ?: now)) reread()
            // Its answer decides; the countdown waits for it.
            state.payment == PaymentStep.Starting -> Unit
            state.phase == HoldPhase.Holding && state.secondsLeft == 0 -> {
                _uiState.update { it.copy(phase = HoldPhase.Checking) }
                nextCheckAt = now
                emptyChecks = 0
                reread()
            }
            state.phase == HoldPhase.Checking && reread?.isActive != true && now >= (nextCheckAt ?: now) -> reread()
        }
    }

    private fun refreshClock(now: Instant = clock.now()) {
        val left = deadline?.remaining(now) ?: Duration.ZERO
        val progress = holdLength?.let { (left / it).toFloat().coerceIn(0f, 1f) } ?: 0f
        _uiState.update { it.copy(secondsLeft = left.secondsLeftCeil(), minutesLeft = left.minutesLeftCeil(), progress = progress) }
    }

    /** `GET /bookings/{ref}`: the fresh deadline, or the news that the seats are gone. */
    private fun reread() {
        if (reread?.isActive == true) return
        val generation = paymentGeneration
        reread =
            viewModelScope.launch {
                val result = repository.heldBooking(hold.ref, hold.guestPhone)
                // Sent before the payment started (or while it was starting): its HELD says nothing about the payment.
                if (generation != paymentGeneration) return@launch
                when (result) {
                    is AppResult.Success -> onBookingRead(result.data)
                    is AppResult.Failure -> {
                        // While still counting, a failed re-read changes nothing: the deadline we
                        // have stands. At zero it is retried; the seats are never assumed gone.
                        if (_uiState.value.payment.isUnderWay) {
                            failedPolls++
                            nextPollAt = clock.now() + recheckBackoff(failedPolls)
                        } else if (_uiState.value.phase == HoldPhase.Checking) {
                            _uiState.update { it.copy(checkError = result.error) }
                            scheduleNextCheck()
                        }
                    }
                }
            }
    }

    private suspend fun onBookingRead(booking: BookingDto) {
        if (_uiState.value.phase.isEnded) return
        val receivedAt = clock.now()
        val fresh = booking.liveDeadline(receivedAt)
        val stillHeld = fresh != null
        val started = _uiState.value.payment.isUnderWay
        _uiState.update { it.copy(booking = booking, checkError = null) }
        // While the seats are held the read's price is the one to pay (MPC-M1: a payment started with another code
        // repriced the hold, and a decline brings it back priced so).
        if (booking.status in HELD_STATUSES) _uiState.update { it.withHoldPrice(booking) }
        // Only a HELD read carries the accepted methods (MV-B2): absent on PAYMENT_PENDING and later means "not sent
        // now", not "an older server", so test cash must not come and go with the polls.
        if (booking.status == HELD) _uiState.update { it.withMethods(PaymentMethod.offered(booking.paymentMethods)) }
        // The server's own count (2026-11-19): none left, so no picker and no "pay another way" (no new start could
        // follow it). Kept from then on: the count never goes up for this hold. Absent (an older server): no cap known.
        if (booking.paymentAttemptsLeft == 0) _uiState.update { it.copy(attemptsExhausted = true) }
        failedPolls = 0
        when {
            booking.status in PAID_STATUSES -> onPaid()
            booking.status == PAYMENT_PENDING -> onPaymentPending(booking, receivedAt)
            started && booking.status == EXPIRED -> {
                // The deadline passed with the payment unconfirmed. Late money still confirms it (or is refunded),
                // so the booking is read again, more slowly; nothing is assumed. The stored hold is kept while this
                // screen shows, but Home's card, date + party and a reminder tap read EXPIRED as over and forget it:
                // after leaving, the way back is My trips, where a late confirmation shows (M3-M1 review #9).
                reminders.onEnded(hold.ref)
                _uiState.update { it.copy(payment = PaymentStep.Late, phase = HoldPhase.Holding, isChangeMethodConfirmVisible = false) }
                refreshClock(receivedAt)
                nextPollAt = receivedAt + LATE_POLL
            }
            !stillHeld -> {
                // Cleared before the phase change: Expired ends the screen, which clears this view
                // model and its scope, and an unfinished clear would leave the phone stored.
                activeHold.clear(hold.ref)
                reminders.onEnded(hold.ref)
                stopAll()
                _uiState.update { it.copy(phase = HoldPhase.Expired, isLeaveConfirmVisible = false) }
            }
            fresh.remaining(receivedAt) > Duration.ZERO -> {
                deadline = fresh
                // Re-scheduled from the server's fresh deadline, never the device clock alone (M3-M7).
                reminders.onHeld(hold.ref, fresh, booking.trip?.title, booking.partySize)
                emptyChecks = 0
                _uiState.update { it.copy(phase = HoldPhase.Holding).afterHeldAgain(started) }
                refreshClock(receivedAt)
            }
            else -> {
                // Held, but with nothing left: the server is about to call it EXPIRED. Ask again
                // shortly rather than in a tight loop.
                deadline = fresh
                _uiState.update { it.afterHeldAgain(started) }
                refreshClock(receivedAt)
                if (_uiState.value.phase == HoldPhase.Holding) _uiState.update { it.copy(phase = HoldPhase.Checking) }
                scheduleNextCheck()
            }
        }
    }

    /**
     * PAYMENT_PENDING: the countdown keeps the deadline the customer was given (it may be past while the server's
     * grace runs) and the booking is read again every [POLL]. Found on a read rather than started here, it is
     * [PaymentStep.Confirming]. No reminder now (M3-M1): "pay before the seats are released" no longer applies.
     */
    private fun onPaymentPending(
        booking: BookingDto,
        receivedAt: Instant,
    ) {
        HoldDeadline.from(booking.holdExpiresAt, booking.serverNow, receivedAt)?.let { deadline = it }
        reminders.onEnded(hold.ref)
        _uiState.update {
            it.copy(
                phase = HoldPhase.Holding,
                payment = if (it.payment.isUnderWay && it.payment != PaymentStep.Late) it.payment else PaymentStep.Confirming,
            )
        }
        refreshClock(receivedAt)
        nextPollAt = receivedAt + POLL
    }

    /**
     * Bought: by a read that says so, or at once by test cash (MV-M4). The stored hold and its reminder are cleared
     * before the phase change, so the view model's end cannot cut them short.
     */
    private suspend fun onPaid() {
        activeHold.clear(hold.ref)
        reminders.onEnded(hold.ref)
        stopAll()
        _uiState.update { it.copy(phase = HoldPhase.Paid, isLeaveConfirmVisible = false, isChangeMethodConfirmVisible = false) }
    }

    /** HELD after a payment was started here: the provider declined it, so the form is back, saying so. */
    private fun HoldUiState.afterHeldAgain(started: Boolean): HoldUiState =
        if (started) {
            copy(
                payment = PaymentStep.Choosing,
                declined = true,
                checkoutUrl = null,
                checkoutToOpen = null,
                isChangeMethodConfirmVisible = false,
            )
        } else {
            this
        }

    // ---- Checkout (M3-M1) ----

    /** The error sheet for a payment that did not start was closed (ERR-M1); the form stays to pay again. */
    fun dismissPaymentError() = _uiState.update { it.copy(paymentError = null) }

    fun selectMethod(method: PaymentMethod) {
        if (_uiState.value.payment != PaymentStep.Choosing || method !in _uiState.value.methods) return
        _uiState.update { it.copy(method = method, paymentError = null) }
    }

    fun onPayerNameChange(name: String) = _uiState.update { it.copy(payer = it.payer.copy(name = name)) }

    fun onPayerPhoneChange(phone: String) = _uiState.update { it.copy(payer = it.payer.copy(phone = phone)) }

    /**
     * The pay button. Fields first, then the sign-in (asked here, only when paying: the sign-in sheet, no OTP), then
     * `startPayment`. Since GAP-M1 (user 2026-12-18) the payment goes on by itself after that sign-in
     * ([resumePayIfSignedIn]): the pay tap made before it is the decision, and the payer's fields are the ones it checked.
     */
    fun pay() {
        val state = _uiState.value
        // Offline (MO-M3) the button is disabled; the keyboard's Done must not start a payment either.
        if (!state.canPay || state.offline) return
        if (!state.payer.isValid) {
            _uiState.update { it.copy(showPayerErrors = true) }
            return
        }
        // MPC-M1: a new code not priced yet (typed a moment ago) is priced first; the next tap pays what it shows.
        if (state.promo.awaitsPreview(state.holdPromo?.code)) {
            if (!state.promo.checking) applyPromo()
            return
        }
        // A read sent before this payment would answer HELD after it starts and pass for a decline: it is dropped,
        // and the first poll after the start reads afresh.
        paymentGeneration++
        reread?.cancel()
        _uiState.update {
            it.copy(
                payment = PaymentStep.Starting,
                paymentError = null,
                declined = false,
                isLeaveConfirmVisible = false,
                // A new payment: "too late to switch" was about the one given up.
                changeMethodTooLate = false,
            )
        }
        viewModelScope.launch {
            val session = repository.currentSession()
            if (session !is SessionState.SignedIn) {
                _uiState.update(::askSignInToPay)
                return@launch
            }
            // GAP-M4 (user 2026-12-18): the account's missing name or phone first, then the payment by itself. The
            // server does not gate on it, so this is the only place it is asked before paying.
            if (!session.profileComplete) {
                _uiState.update(::askProfileToPay)
                return@launch
            }
            // Paying now: a sign-in or profile asked for earlier has nothing left to resume.
            payAfterSignIn = false
            payAfterProfile = false
            val request =
                StartPaymentRequest(
                    method = state.method.wire,
                    payer = PayerRequest(name = state.payer.cleanName, phone = state.payer.cleanPhone),
                    returnUrl = state.checkoutReturnUrl,
                    // Always sent: the hold may not be on the account yet (made signed out, or on another install).
                    guestPhone = hold.guestPhone,
                    // MN-M1: the note typed before this hold was handed over; null keeps the hold's own.
                    note = hold.note,
                    // MK-M1: the pickup picked before this hold was handed over, until the server refuses it.
                    pickupId = pickupToSend,
                    // MPC-M1: a new code, a blank one to take the hold's off, or none to keep it.
                    promoCode = state.promoCodeToSend,
                )
            when (val result = repository.startPayment(hold.ref, request)) {
                is AppResult.Success -> onPaymentStarted(result.data)
                is AppResult.Failure -> onPaymentNotStarted(result.error, sentPromo = request.promoCode)
            }
        }
    }

    private suspend fun onPaymentStarted(started: PaymentStartedDto) {
        // A read sent while it was starting (the screen came back to the front) is dropped, and frees the slot.
        paymentGeneration++
        reread?.cancel()
        // Test cash (MV-B2): already CONFIRMED when the call returns. Nothing to open, nothing to poll: straight to the
        // confirmation, which reads the booking for the ticket.
        if (started.action.type == ACTION_CONFIRMED) {
            onPaid()
            return
        }
        // Nothing to remind about while the payment completes (M3-M1 decision); a decline brings it back.
        reminders.onEnded(hold.ref)
        val url = started.action.url?.takeIf { started.action.type == ACTION_REDIRECT && it.isNotBlank() }
        _uiState.update {
            it.copy(
                payment = if (url != null) PaymentStep.AwaitingCheckout else PaymentStep.AwaitingWallet,
                checkoutUrl = url,
                checkoutToOpen = url,
                isLeaveConfirmVisible = false,
            )
        }
        failedPolls = 0
        nextPollAt = clock.now() + POLL
    }

    /** Branches on the code only; every failure leaves the form, and the booking HELD on the server's side. */
    private fun onPaymentNotStarted(
        error: AppError,
        sentPromo: String? = null,
    ) {
        if (onPromoNotTaken(error, sentPromo)) return
        val code = (error as? AppError.Api)?.code
        // This hold has had all its payment attempts (code first, then the reason): still HELD, but only releasing it
        // and holding again goes on.
        if (code == ApiErrorCodes.CONFLICT && (error as AppError.Api).reason == ApiErrorReasons.PAYMENT_ATTEMPTS_EXHAUSTED) {
            _uiState.update { it.copy(payment = PaymentStep.Choosing, paymentError = error, attemptsExhausted = true) }
            return
        }
        // MK-M1: the pickup picked is not the trip's any more. The hold keeps its own (staff move anyone on a pickup they
        // take off), so the next tap sends none; the problem line says the pickup can be changed in My trips.
        if (code == ApiErrorCodes.VALIDATION_FAILED && (error as AppError.Api).reason == ApiErrorReasons.PICKUP_UNKNOWN) {
            pickupToSend = null
            _uiState.update { it.copy(payment = PaymentStep.Choosing, paymentError = error) }
            return
        }
        when (code) {
            // The token was refused or is not a customer's: sign in (again), then pay (by itself after a new sign-in).
            ApiErrorCodes.UNAUTHORIZED, ApiErrorCodes.IDENTITY_REQUIRED -> _uiState.update(::askSignInToPay)
            // Already started (another tap, another device) or paid: the booking says which.
            ApiErrorCodes.CONFLICT -> {
                _uiState.update { it.copy(payment = PaymentStep.Choosing) }
                reread()
            }
            // Too little time left, or the date was called off: said, and the booking read for what it is now. So is a
            // refused request (MV-M4): test cash switched off since the list was read drops out with the read.
            ApiErrorCodes.HOLD_EXPIRED, ApiErrorCodes.DEPARTURE_NOT_OPEN, ApiErrorCodes.VALIDATION_FAILED -> {
                _uiState.update { it.copy(payment = PaymentStep.Choosing, paymentError = error) }
                reread()
            }
            else -> _uiState.update { it.copy(payment = PaymentStep.Choosing, paymentError = error) }
        }
    }

    /**
     * MPC-M1, before the code's other CONFLICTs: a `PROMO_*` refusal is said under the code it was about (the new one sent,
     * else the hold's own, which the paying account may have used up), and the price falls back to what was shown before
     * it. `PRICE_CHANGED` (nothing charged): said, and the hold read again for its price; a new code is priced afresh.
     * True when it was one of those.
     */
    private fun onPromoNotTaken(
        error: AppError,
        sentPromo: String?,
    ): Boolean {
        val refusal = error.promoRefusal()
        when {
            refusal != null && !sentPromo.isNullOrEmpty() ->
                _uiState.update { it.copy(payment = PaymentStep.Choosing, promo = it.promo.copy(refusal = refusal, preview = null)) }
            refusal != null -> _uiState.update { it.copy(payment = PaymentStep.Choosing, promo = it.promo.copy(holdCodeRefusal = refusal)) }
            error.isPriceChanged() -> {
                _uiState.update { it.copy(payment = PaymentStep.Choosing, paymentError = error, promo = it.promo.copy(preview = null)) }
                reread()
                previewPromo(wait = Duration.ZERO, explicit = false)
            }
            else -> return false
        }
        return true
    }

    // ---- Promo code (MPC-M1) ----

    /** "Have a promo code?": the field opens. */
    fun openPromo() = _uiState.update { it.copy(promo = it.promo.copy(open = true)) }

    /**
     * A link's code opened while these seats were already held (MPC-M1 review #6: the link comes back to this hold instead
     * of placing another): in the field and priced at once. Not on a hold that cannot be previewed (its section says a new
     * code can't be added), nor the hold's own code, nor one already in the field.
     */
    fun offerPromo(code: String) {
        val state = _uiState.value
        val offered = code.trim().uppercase()
        val skip =
            !state.promo.canPreview ||
                offered.isEmpty() ||
                offered.equals(state.holdPromo?.code, ignoreCase = true) ||
                offered == state.promo.code
        if (skip || state.payment.isUnderWay) return
        _uiState.update {
            it.copy(promo = it.promo.copy(open = true, text = offered, preview = null, refusal = null, error = null, invalidShape = false))
        }
        previewPromo(wait = Duration.ZERO, explicit = false)
    }

    /**
     * A key in the code field. Priced once typing pauses ([PROMO_DEBOUNCE]) and only for a code's shape: the preview is
     * rate-limited per device (`promo-preview`, 20 in 10 minutes), so never on every key.
     */
    fun onPromoTextChange(text: String) {
        _uiState.update {
            it.copy(
                promo =
                    it.promo.copy(
                        text = text.take(PROMO_FIELD_MAX_LENGTH),
                        refusal = null,
                        error = null,
                        invalidShape = false,
                        checking = false,
                    ),
            )
        }
        previewPromo(wait = PROMO_DEBOUNCE, explicit = false)
    }

    /** "Apply" (or the keyboard's Done): priced now; a code that is not a code's shape says so. */
    fun applyPromo() = previewPromo(wait = Duration.ZERO, explicit = true)

    /** The field emptied: the price goes back to the hold's (or to its price before its code, if that was taken off). */
    fun clearPromo() {
        previewJob?.cancel()
        _uiState.update {
            it.copy(promo = it.promo.copy(text = "", preview = null, refusal = null, error = null, invalidShape = false, checking = false))
        }
    }

    /** "Remove" on the hold's own code: paying sends a blank code, and the field opens for another. */
    fun removeHoldPromo() {
        if (!_uiState.value.holdCodeRemovable) return
        _uiState.update { it.copy(promo = it.promo.copy(holdCodeRemoved = true, holdCodeRefusal = null, open = true)) }
    }

    /**
     * What [previewPromo] would ask, or null when there is nothing to ask: settles the field on the way (a shape that is
     * not a code's said when [explicit]; the hold's own code gives way to the hold's row).
     */
    private fun promoToPreview(explicit: Boolean): PromoPreviewRequest? {
        val state = _uiState.value
        val promo = state.promo
        val code = promo.code
        val departureId = hold.departureId
        val partySize = hold.partySize
        when {
            code.isEmpty() || !promo.looksLikeCode ->
                _uiState.update { it.copy(promo = it.promo.copy(checking = false, invalidShape = explicit && code.isNotEmpty())) }
            code.equals(state.holdPromo?.code, ignoreCase = true) ->
                _uiState.update { it.copy(promo = it.promo.copy(text = "", preview = null, holdCodeRemoved = false, open = false)) }
            promo.canPreview && !promo.hasPreviewFor(code) && departureId != null && partySize != null ->
                return PromoPreviewRequest(code = code, departureId = departureId, partySize = partySize)
        }
        return null
    }

    /**
     * `previewPromoCode` for the code in the field, after [wait]. Nothing is asked for an empty field, a code that is not
     * a code's shape (said only when [explicit]), the hold's own code (it is already priced: the field gives way to it),
     * a hold that cannot be previewed, or a code already answered for.
     */
    private fun previewPromo(
        wait: Duration,
        explicit: Boolean,
    ) {
        previewJob?.cancel()
        val request = promoToPreview(explicit) ?: return
        val code = request.code
        previewJob =
            viewModelScope.launch {
                delay(wait)
                _uiState.update { it.copy(promo = it.promo.copy(checking = true, error = null)) }
                val result = repository.previewPromo(request)
                // Typed on meanwhile: this answer is for another code (the job is cancelled too, but not mid-request).
                if (_uiState.value.promo.code != code) return@launch
                _uiState.update { state ->
                    val now = state.promo.copy(checking = false)
                    when (result) {
                        is AppResult.Success -> {
                            val preview = result.data
                            val refusal =
                                when {
                                    !preview.applies -> preview.refusal ?: PROMO_REFUSAL_UNNAMED
                                    // Review #2: priced on today's price, while paying prices the hold's; not shown as applied.
                                    preview.pricesOtherThan(state.holdListTotal ?: state.holdTotal) -> ApiErrorReasons.PRICE_CHANGED
                                    else -> null
                                }
                            state.copy(promo = now.copy(preview = preview, refusal = refusal))
                        }
                        // No connection, RATE_LIMITED, …: said under the field; Apply asks again.
                        is AppResult.Failure -> state.copy(promo = now.copy(preview = null, error = result.error))
                    }
                }
            }
    }

    /**
     * The browser handed [HoldUiState.checkoutToOpen] back: closed, or come back through the return link (at once on
     * Android, whose Custom Tab reports nothing). The booking is read now rather than at the next poll.
     */
    fun onCheckoutClosed() {
        _uiState.update { it.copy(checkoutToOpen = null) }
        if (_uiState.value.payment.isUnderWay) {
            nextPollAt = clock.now()
            reread()
        }
    }

    /** "Open the payment page again": its tab was closed before paying. */
    fun reopenCheckout() {
        val state = _uiState.value
        val url = state.checkoutUrl ?: return
        if (state.offline) return
        if (state.payment == PaymentStep.AwaitingCheckout) _uiState.update { it.copy(checkoutToOpen = url) }
    }

    // ---- Pay another way (abandonPayment, 2026-11-19) ----

    /** "Pay another way": asks first, since the payment under way is given up. */
    fun requestChangeMethod() {
        if (!_uiState.value.canChangeMethod || _uiState.value.offline) return
        _uiState.update { it.copy(isChangeMethodConfirmVisible = true, changeMethodError = null) }
    }

    fun dismissChangeMethod() {
        if (_uiState.value.isChangingMethod) return
        _uiState.update { it.copy(isChangeMethodConfirmVisible = false, changeMethodError = null) }
    }

    /**
     * Gives the payment under way up (`abandonPayment`): the booking is HELD again with the same deadline, and the
     * methods are back. Not a decline: the provider said nothing, the person chose. A second tap while it is on its way
     * does nothing. The polls are held off meanwhile and any read already out is dropped, before and after, as for
     * [pay]: a PAYMENT_PENDING from before the switch must not bring the waiting back, nor a HELD from after it pass for
     * a decline. If the first payment completes after all, the server confirms the booking by it and refunds a second.
     */
    fun confirmChangeMethod() {
        val state = _uiState.value
        if (state.isChangingMethod || !state.canChangeMethod || state.offline) return
        paymentGeneration++
        reread?.cancel()
        _uiState.update { it.copy(isChangingMethod = true, changeMethodError = null) }
        viewModelScope.launch {
            val result = repository.abandonPayment(hold.ref)
            // A read sent while it was on its way (the screen came back to the front) says nothing about its answer.
            paymentGeneration++
            reread?.cancel()
            when (result) {
                is AppResult.Success -> onPaymentAbandoned(result.data)
                is AppResult.Failure -> onPaymentNotAbandoned(result.error)
            }
        }
    }

    /**
     * Back to the methods, when the 200 says HELD. It may say CONFIRMED instead (the abandoned attempt's money landed
     * first): then, as any other status, the read decides (the confirmation, not the method picker).
     */
    private suspend fun onPaymentAbandoned(booking: BookingDto) {
        if (booking.status != HELD) {
            _uiState.update { it.copy(isChangingMethod = false, isChangeMethodConfirmVisible = false) }
            onBookingRead(booking)
            return
        }
        backToMethods(booking)
    }

    /**
     * The state leaves the payment first, so the read below is a plain HELD read (fresh deadline,
     * the server's methods, the reminder scheduled again) and not "HELD after paying", which would say it was declined.
     */
    private suspend fun backToMethods(booking: BookingDto) {
        _uiState.update {
            it.copy(
                payment = PaymentStep.Choosing,
                isChangingMethod = false,
                isChangeMethodConfirmVisible = false,
                declined = false,
                paymentError = null,
                checkoutUrl = null,
                checkoutToOpen = null,
            )
        }
        onBookingRead(booking)
    }

    /** Branches on the code only; the payment under way stays, and so does its polling. */
    private fun onPaymentNotAbandoned(error: AppError) {
        when ((error as? AppError.Api)?.code) {
            // Paid a moment before (CONFIRMED): the booking says so, and the screen hands over to the confirmation.
            ApiErrorCodes.CONFLICT -> {
                _uiState.update { it.copy(isChangingMethod = false, isChangeMethodConfirmVisible = false) }
                reread()
            }
            // Under a minute left, or lapsed: nothing changed and no new payment could start in time. Keep waiting for
            // this one (read at once), saying another way is no longer possible.
            ApiErrorCodes.HOLD_EXPIRED -> {
                _uiState.update { it.copy(isChangingMethod = false, isChangeMethodConfirmVisible = false, changeMethodTooLate = true) }
                nextPollAt = clock.now()
            }
            // The token was refused or is not a customer's: sign in (again), then ask again.
            ApiErrorCodes.UNAUTHORIZED, ApiErrorCodes.IDENTITY_REQUIRED ->
                _uiState.update { it.copy(isChangingMethod = false, isChangeMethodConfirmVisible = false, signInRequested = true) }
            // No connection, a server error, …: said in the sheet, which stays for another try; the waiting goes on.
            else -> _uiState.update { it.copy(isChangingMethod = false, changeMethodError = error) }
        }
    }

    /**
     * "Release seats and hold again", once this hold takes no more payment attempts. The tap is the decision: released
     * at once, the pay bar spinning meanwhile (no "release your seats?" asked again). Released, the screen ends and
     * navigation returns to the date + party step, where the seats can be held afresh; a failure brings up the leave
     * sheet saying so, with "leave anyway".
     */
    fun releaseAndHoldAgain() {
        val state = _uiState.value
        val offered = state.attemptsExhausted && state.payment == PaymentStep.Choosing
        if (!offered || state.isReleasing || state.phase.isEnded) return
        if (state.offline) return
        _uiState.update { it.copy(isReleasing = true, releaseError = null) }
        releaseSeats()
    }

    /** The screen has opened the sign-in sheet. */
    fun onSignInShown() = _uiState.update { it.copy(signInRequested = false) }

    /** The screen has opened "One more step" (GAP-M4). */
    fun onProfileAskShown() = _uiState.update { it.copy(profileRequested = false) }

    private fun scheduleNextCheck() {
        emptyChecks++
        nextCheckAt = clock.now() + recheckBackoff(emptyChecks)
    }

    private fun stopAll() {
        ticker?.cancel()
        ticker = null
        reread?.cancel()
    }

    companion object {
        /**
         * How long typing must pause before a code is priced (MPC-M1): long enough that a code typed at a normal pace is
         * asked for once, within the preview's per-device limit.
         */
        val PROMO_DEBOUNCE = 800.milliseconds

        /** HANDOFF: ticks every 500 ms, so the shown second is never more than half a second late. */
        val TICK = 500.milliseconds

        /** The first re-read after an empty or failed one at zero; doubled each time up to [MAX_RECHECK]. */
        val FIRST_RECHECK = 2.seconds
        val MAX_RECHECK = 30.seconds

        /** Statuses in which the seats are still held for this booking. */
        val HELD_STATUSES = setOf("HELD", "PAYMENT_PENDING")

        /**
         * The server refuses to give a payment up with this little left before the deadline (`abandonPayment`:
         * `booking.policy.payment.min-remaining`, 1 minute in the contract), so the app stops offering it then. A policy
         * value mirrored here: if the server's changes, a tap in between still gets HOLD_EXPIRED and says so.
         */
        val MIN_REMAINING_TO_CHANGE = 1.minutes

        /** How often a payment under way is read again while the screen shows (M3-M1). */
        val POLL = 3.seconds

        /** The slower rhythm once the deadline passed with the payment unconfirmed ([PaymentStep.Late]). */
        val LATE_POLL = 15.seconds

        private const val EXPIRED = "EXPIRED"
        private const val HELD = "HELD"
        private const val ACTION_REDIRECT = "REDIRECT"
        private const val ACTION_CONFIRMED = "CONFIRMED"
    }
}

/**
 * [offered] as the methods shown; the picked one stays if still offered, else Vodafone Cash, else the first offered.
 * Test cash comes after the real methods, so it is picked for the person only when nothing else is offered.
 */
private fun HoldUiState.withMethods(offered: List<PaymentMethod>): HoldUiState {
    val picked =
        when {
            method in offered -> method
            PaymentMethod.VodafoneCash in offered -> PaymentMethod.VodafoneCash
            else -> offered.first()
        }
    return copy(methods = offered, method = picked)
}

/**
 * A held read's price (MPC-M1): its total, its price before its code and the code, as the server says now. The field
 * gives way to a code the hold now has (a payment started with it, then declined), and a removed code that the hold no
 * longer has is simply gone.
 */
private fun HoldUiState.withHoldPrice(booking: BookingDto): HoldUiState {
    val promoNow = booking.promo
    val nowHeld = promoNow != null && promo.code.equals(promoNow.code, ignoreCase = true)
    val changed = promoNow?.code != holdPromo?.code
    return copy(
        totalAmount = booking.total.amount,
        totalCurrency = booking.total.currencyCode,
        totalPiastres = booking.total.amountPiastres,
        holdListTotal = booking.listTotal.takeIf { promoNow != null },
        holdPromo = promoNow,
        promo =
            when {
                nowHeld ->
                    promo.copy(
                        text = "",
                        preview = null,
                        refusal = null,
                        holdCodeRemoved = false,
                        holdCodeRefusal = null,
                        open = false,
                    )
                promoNow == null -> promo.copy(holdCodeRemoved = false, holdCodeRefusal = null)
                changed -> promo.copy(holdCodeRefusal = null)
                else -> promo
            },
    )
}

private fun AppError.isCode(code: String): Boolean = this is AppError.Api && this.code == code

/**
 * The field as the checkout opens (MPC-M1): a link's code the hold is not priced with is in it from the start, with its
 * refusal, but only where a new code can be priced; elsewhere the section says a new code can't be added.
 */
private fun offeredPromo(hold: HoldRoute): CheckoutPromo {
    val canPreview = hold.departureId != null && hold.partySize != null
    val offered = hold.offeredPromoCode?.takeIf { canPreview }
    return CheckoutPromo(
        open = offered != null,
        text = offered.orEmpty(),
        refusal =
            offered?.let {
                hold.offeredPromoRefusal
            },
        canPreview = canPreview,
    )
}
