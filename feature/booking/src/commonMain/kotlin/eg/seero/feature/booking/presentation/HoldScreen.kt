package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import eg.seero.core.designsystem.components.HoldCountdown
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroNeedsConnection
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroSecondaryButton
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.booking_dates_overnight
import eg.seero.core.localization.generated.resources.booking_departs_at
import eg.seero.core.localization.generated.resources.booking_departs_from
import eg.seero.core.localization.generated.resources.booking_hold_already_held
import eg.seero.core.localization.generated.resources.booking_hold_check_failed
import eg.seero.core.localization.generated.resources.booking_hold_checking
import eg.seero.core.localization.generated.resources.booking_hold_label
import eg.seero.core.localization.generated.resources.booking_hold_minutes_left
import eg.seero.core.localization.generated.resources.booking_hold_time_up
import eg.seero.core.localization.generated.resources.booking_leave_anyway
import eg.seero.core.localization.generated.resources.booking_leave_body
import eg.seero.core.localization.generated.resources.booking_leave_confirm
import eg.seero.core.localization.generated.resources.booking_leave_failed
import eg.seero.core.localization.generated.resources.booking_leave_paying_body
import eg.seero.core.localization.generated.resources.booking_leave_paying_confirm
import eg.seero.core.localization.generated.resources.booking_leave_paying_stay
import eg.seero.core.localization.generated.resources.booking_leave_paying_title
import eg.seero.core.localization.generated.resources.booking_leave_stay
import eg.seero.core.localization.generated.resources.booking_leave_title
import eg.seero.core.localization.generated.resources.booking_party_count
import eg.seero.core.localization.generated.resources.booking_pay_awaiting_checkout
import eg.seero.core.localization.generated.resources.booking_pay_awaiting_wallet
import eg.seero.core.localization.generated.resources.booking_pay_change_body
import eg.seero.core.localization.generated.resources.booking_pay_change_confirm
import eg.seero.core.localization.generated.resources.booking_pay_change_last_body
import eg.seero.core.localization.generated.resources.booking_pay_change_last_confirm
import eg.seero.core.localization.generated.resources.booking_pay_change_last_title
import eg.seero.core.localization.generated.resources.booking_pay_change_method
import eg.seero.core.localization.generated.resources.booking_pay_change_stay
import eg.seero.core.localization.generated.resources.booking_pay_change_title
import eg.seero.core.localization.generated.resources.booking_pay_change_too_late
import eg.seero.core.localization.generated.resources.booking_pay_confirming
import eg.seero.core.localization.generated.resources.booking_pay_cta
import eg.seero.core.localization.generated.resources.booking_pay_foot
import eg.seero.core.localization.generated.resources.booking_pay_hold_again
import eg.seero.core.localization.generated.resources.booking_pay_late
import eg.seero.core.localization.generated.resources.booking_pay_step_title
import eg.seero.core.localization.generated.resources.booking_pay_test_cta
import eg.seero.core.localization.generated.resources.booking_pay_vf_cta
import eg.seero.core.localization.generated.resources.booking_pay_waiting_cta
import eg.seero.core.localization.generated.resources.booking_summary_party
import eg.seero.core.localization.generated.resources.booking_total
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.laterReturnDate
import eg.seero.feature.booking.navigation.HoldRoute
import eg.seero.feature.booking.presentation.components.BookingThumbnail
import eg.seero.feature.booking.presentation.components.BookingTopBar
import eg.seero.feature.booking.presentation.components.DiscountRow
import eg.seero.feature.booking.presentation.components.PAYMENT_ERROR_SHEET_TAG
import eg.seero.feature.booking.presentation.components.PayerFields
import eg.seero.feature.booking.presentation.components.PaymentMethods
import eg.seero.feature.booking.presentation.components.PaymentProblem
import eg.seero.feature.booking.presentation.components.PromoActions
import eg.seero.feature.booking.presentation.components.PromoSection
import eg.seero.feature.booking.presentation.components.StruckTotal
import eg.seero.feature.booking.presentation.components.SummaryRow
import eg.seero.feature.booking.presentation.components.paymentErrorText
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The held seats (HANDOFF screen 5, "Payment", step 2 of 3): the countdown panel, the trip summary
 * and the total, then the checkout (M3-M1): "Pay with" (Vodafone Cash, the default, or card), the
 * picked method's fields and the pay button; since MV-M4 also test cash, last, where the server lists it, which
 * confirms at once and hands over with [onPaid] without any checkout. Paying opens the provider's hosted checkout ([browser]);
 * the screen then waits for the booking to read CONFIRMED and hands over with [onPaid]. Paying needs
 * a sign-in: [onSignIn] opens the sign-in sheet with the payer's name and phone (GAP-M1: a first sign-in's profile sheet
 * starts with them), and the screen is back under it afterwards, where the payment goes on by itself. Signed in without a
 * name or phone, [onAskProfile] opens "One more step" over this screen with the payer's fields (GAP-M4), and its Save
 * goes on to pay the same way.
 *
 * Text first: the countdown and the total come with the route and draw at once; the summary (title,
 * date, party, where the bus leaves) arrives with `GET /bookings/{ref}`, its thumbnail size reserved.
 *
 * Back (top bar or system) asks before giving the seats up; [onEnded] is called once the hold is
 * over, `true` when it ran out, `false` when the user left.
 *
 * [reminderPrompt] is placed for a hold just placed (M3-M7): the push pre-prompt, asking for the notification
 * permission the hold reminder needs; [onReminderPromptDone] once it is answered or not needed.
 */
@Composable
internal fun HoldScreen(
    hold: HoldRoute,
    onEnded: (holdExpired: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onPaid: (ref: String) -> Unit = {},
    onSignIn: (contactName: String?, contactPhone: String?) -> Unit = { _, _ -> },
    onAskProfile: (contactName: String?, contactPhone: String?) -> Unit = { _, _ -> },
    alreadyHeldNotice: Boolean = false,
    onAlreadyHeldNoticeSeen: () -> Unit = {},
    offeredPromoCode: String? = null,
    onOfferedPromoTaken: () -> Unit = {},
    reminderPrompt: (@Composable (onDone: () -> Unit) -> Unit)? = null,
    onReminderPromptDone: () -> Unit = {},
    viewModel: HoldViewModel = koinViewModel { parametersOf(hold) },
    browser: CheckoutBrowser = rememberCheckoutBrowser(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // The effects below outlive recompositions: they call the latest callbacks, not the ones they started with.
    val ended by rememberUpdatedState(onEnded)
    val paid by rememberUpdatedState(onPaid)
    val alreadyHeldNoticeSeen by rememberUpdatedState(onAlreadyHeldNoticeSeen)
    val offeredPromoTaken by rememberUpdatedState(onOfferedPromoTaken)
    val promoActions =
        remember(viewModel) {
            PromoActions(
                onOpen = viewModel::openPromo,
                onTextChange = viewModel::onPromoTextChange,
                onApply = viewModel::applyPromo,
                onClear = viewModel::clearPromo,
                onRemoveHoldCode = viewModel::removeHoldPromo,
            )
        }
    // MPC-M1: the hold's price, a previewed code's or the hold's before its code; all the server's figures.
    val price = state.price

    // STARTED, not composition: also covers coming back from the background, and back from a trip a
    // link opened over this screen. Each start re-reads the deadline from the server.
    LifecycleStartEffect(viewModel) {
        viewModel.onStart()
        onStopOrDispose {
            viewModel.onStop()
            // The "already held" notice is for this return only.
            alreadyHeldNoticeSeen()
        }
    }

    // One-shot: the VM marks the end as reported, so a re-run of this effect (a configuration change
    // before the pop lands) cannot pop a second time.
    LaunchedEffect(state.phase, state.isEndReported) {
        if (!state.phase.isEnded || state.isEndReported) return@LaunchedEffect
        viewModel.onEndReported()
        if (state.phase == HoldPhase.Paid) paid(state.ref) else ended(state.phase == HoldPhase.Expired)
    }

    // MPC-M1: a link's code opened while these seats were held came back here; offered (and priced) once.
    LaunchedEffect(offeredPromoCode) {
        val code = offeredPromoCode ?: return@LaunchedEffect
        viewModel.offerPromo(code)
        offeredPromoTaken()
    }

    // The hosted checkout (M3-M1). Cleared only once the browser hands back (onCheckoutClosed), so the key does not
    // change, and cancel the iOS session, while it is open.
    LaunchedEffect(state.checkoutToOpen) {
        val url = state.checkoutToOpen ?: return@LaunchedEffect
        browser.open(url, state.checkoutReturnUrl)
        viewModel.onCheckoutClosed()
    }

    AccountAsks(
        state = state,
        onSignInShown = viewModel::onSignInShown,
        onProfileAskShown = viewModel::onProfileAskShown,
        onSignIn = onSignIn,
        onAskProfile = onAskProfile,
    )

    // System back and the iOS back gesture ask first too, like the top bar's arrow.
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = !state.phase.isEnded,
        onBackCompleted = viewModel::requestLeave,
    )

    // The payer's fields (M3-M1) sit above the sticky pay bar: the keyboard must push both up (edge-to-edge, as
    // BookingScreen does), or it covers the field being typed into.
    val scroll = rememberScrollState()
    Column(modifier = modifier.fillMaxSize().imePadding()) {
        BookingTopBar(
            title = stringResource(Res.string.booking_pay_step_title),
            step = 2,
            onBack = viewModel::requestLeave,
            scrolled = { scroll.value > 0 },
        )
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag(HOLD_CONTENT_TAG)
                    .verticalScroll(scroll)
                    .padding(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
        ) {
            Countdown(state)
            PaymentProgress(payment = state.payment)
            if (alreadyHeldNotice) {
                Text(
                    text = stringResource(Res.string.booking_hold_already_held),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(ALREADY_HELD_TAG),
                )
            }
            TripSummary(state.booking)
            // The fields each reads, not the whole state: those skip the 500 ms ticks (Compose audit L15).
            TotalPanel(partySize = state.booking?.partySize, price = price)
            // The form until a payment is under way; then the progress line above says what happens.
            if (!state.payment.isUnderWay) {
                val editable = state.payment == PaymentStep.Choosing && !state.phase.isEnded
                // MPC-M1: "Have a promo code?" under the total it changes; not once no payment can start any more.
                if (!state.attemptsExhausted) {
                    PromoSection(
                        promo = state.promo,
                        holdPromo = state.holdPromo,
                        holdCodeRemovable = state.holdCodeRemovable,
                        enabled = editable,
                        actions = promoActions,
                    )
                }
                // A payment that did not start is told in the error sheet (ERR-M1); a decline at the provider's page and
                // a hold out of attempts are the hold's state, so they stay in place above the methods.
                if (!state.attemptsExhausted) {
                    state.paymentError?.let { error ->
                        SeeroErrorSheet(
                            props =
                                SeeroErrorSheet.Props(
                                    error = paymentErrorText(error),
                                    onDismiss = viewModel::dismissPaymentError,
                                    testTag = PAYMENT_ERROR_SHEET_TAG,
                                ),
                        )
                    }
                }
                PaymentProblem(declined = state.declined, attemptsExhausted = state.attemptsExhausted)
                // No picker once this hold takes no more payment attempts: only the pay bar's "hold again" goes on.
                if (!state.attemptsExhausted) {
                    PaymentMethods(methods = state.methods, selected = state.method, enabled = editable, onSelect = viewModel::selectMethod)
                    PayerFields(
                        method = state.method,
                        payer = state.payer,
                        showErrors = state.showPayerErrors,
                        enabled = editable,
                        onNameChange = viewModel::onPayerNameChange,
                        onPhoneChange = viewModel::onPayerPhoneChange,
                        onDone = viewModel::pay,
                    )
                }
            }
        }
        PayBar(
            look = payBarLook(state),
            totalAmount = price.total.amount,
            totalPiastres = price.total.amountPiastres,
            totalCurrency = price.total.currencyCode,
            phone = state.payer.takeIf { state.method == PaymentMethod.VodafoneCash && it.phoneValid }?.cleanPhone,
            testCash = state.method == PaymentMethod.TestCash,
            onPay = viewModel::pay,
            onReopen = viewModel::reopenCheckout,
            onHoldAgain = viewModel::releaseAndHoldAgain,
            changeMethod = changeMethodOffer(state),
            onChangeMethod = viewModel::requestChangeMethod,
            offline = state.offline,
        )
    }

    // A hold just placed (M3-M7): feature:notifications' pre-prompt, if notifications are off, so the "about to
    // expire" reminder can show. It decides itself whether to ask; once it is done it is not placed again.
    if (reminderPrompt != null && !state.phase.isEnded) {
        reminderPrompt {
            onReminderPromptDone()
            viewModel.onReminderPromptDone()
        }
    }

    // Shown while it may still be acted on: a read that moves on (paid, declined, too late) takes it away.
    if (state.isChangeMethodConfirmVisible && (state.canChangeMethod || state.isChangingMethod)) {
        ChangeMethodSheet(
            state = state,
            onConfirm = viewModel::confirmChangeMethod,
            onDismiss = viewModel::dismissChangeMethod,
        )
    }

    if (state.isLeaveConfirmVisible) {
        LeaveSheet(
            state = state,
            onConfirm = viewModel::confirmLeave,
            onLeaveAnyway = viewModel::leaveWithoutRelease,
            onDismiss = viewModel::dismissLeave,
        )
    }
}

@Composable
private fun Countdown(state: HoldUiState) {
    // Past the visible deadline with a payment under way (the server's grace, or Late): "Seats held for 00:00" would
    // contradict the progress line under it, which then says what is happening instead (M3-M1 review #5).
    if (state.payment.isUnderWay && state.secondsLeft == 0) return
    val announcement =
        if (state.payment.isUnderWay && state.minutesLeft == 0) {
            // Under a minute left while paying the seats are still kept (the server's grace): not "time is up".
            stringResource(Res.string.booking_pay_confirming)
        } else if (state.minutesLeft > 0) {
            pluralStringResource(Res.plurals.booking_hold_minutes_left, state.minutesLeft, state.minutesLeft)
        } else {
            stringResource(Res.string.booking_hold_time_up)
        }
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        HoldCountdown(
            secondsLeft = state.secondsLeft,
            label = stringResource(Res.string.booking_hold_label),
            progress = state.progress,
            icon = SeeroIcons.Timer.filled(),
            announcement = announcement,
        )
        if (state.phase == HoldPhase.Checking && !state.payment.isUnderWay) {
            val failed = state.checkError != null
            Text(
                text = stringResource(if (failed) Res.string.booking_hold_check_failed else Res.string.booking_hold_checking),
                style = MaterialTheme.typography.bodyMedium,
                color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Thumbnail, title, "Sat 7 Nov · 2 people" and where the bus leaves; lines wait for the re-read. */
@Composable
private fun TripSummary(booking: BookingDto?) {
    SeeroCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.padding(SeeroSpacing.md), horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            BookingThumbnail(booking?.trip?.cardImage)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                if (booking == null) {
                    // Pulsing like every placeholder now (M3-M14); before, these two lines were still.
                    SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = TITLE_SKELETON))
                    SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = META_SKELETON))
                } else {
                    booking.trip?.title?.let { Text(text = it, style = MaterialTheme.typography.titleMedium) }
                    val party = pluralStringResource(Res.plurals.booking_party_count, booking.partySize, booking.partySize)
                    val leaves = booking.dayLabel ?: SeeroFormat.date(booking.date)
                    // A multi-day booking (M4-B0b) says the day it is back too.
                    val date =
                        booking.laterReturnDate?.let {
                            stringResource(Res.string.booking_dates_overnight, leaves, SeeroFormat.date(it))
                        } ?: leaves
                    SecondaryLine(stringResource(Res.string.format_pair, date, party))
                    departsLine(booking)?.let { SecondaryLine(it) }
                }
            }
        }
    }
}

@Composable
private fun departsLine(booking: BookingDto): String? {
    val place = booking.departure?.placeName ?: return null
    val time = booking.departure.timeLocal?.let(SeeroFormat::ltr) ?: return null
    val city = booking.departure.city
    return if (city != null) {
        stringResource(Res.string.booking_departs_from, city, place, time)
    } else {
        stringResource(Res.string.booking_departs_at, place, time)
    }
}

@Composable
private fun SecondaryLine(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/**
 * The server's total (from the hold, or a previewed code's, MPC-M1), and the party once the booking is re-read. With a
 * code, its discount line and the total before it struck through beside the one to pay. No client arithmetic.
 */
@Composable
private fun TotalPanel(
    partySize: Int?,
    price: CheckoutPrice,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.card)
                // White on the off-white page (M4-M12): `surfaceLow` would vanish into it.
                .background(MaterialTheme.colorScheme.surface)
                .padding(SeeroSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        partySize?.let {
            SummaryRow(
                label = stringResource(Res.string.booking_summary_party),
                value = pluralStringResource(Res.plurals.booking_party_count, it, it),
            )
        }
        if (price.discounted && price.code != null && price.discount != null) DiscountRow(price.code, price.discount)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        ) {
            Text(
                text = stringResource(Res.string.booking_total),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (price.discounted) price.listTotal?.let { StruckTotal(it) }
            val total = price.total
            Text(
                text = SeeroFormat.money(total.amount, total.amountPiastres, total.currencyCode, SeeroTheme.locale.isArabic),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** What the pay bar offers, from the payment's step. */
internal enum class PayBarLook {
    /** "Pay 900 EGP" / "Send request to 010…", live while the seats are held with time left. */
    Pay,

    /** The same, spinning: the payment is being started. */
    Starting,

    /** The same, off: the countdown is at zero, or the screen is leaving. */
    Off,

    /**
     * The card checkout waits: "Pay 900 EGP" opens its page again (closed before paying, or never finished), with
     * "Pay another way" under it.
     */
    Reopen,

    /** A payment waits with no page to open (Vodafone Cash on the phone, or found on a read): "Pay another way" only. */
    ChangeOnly,

    /** Nothing to do but wait for the provider's answer. */
    Waiting,

    /** This hold takes no more payment attempts (`PAYMENT_ATTEMPTS_EXHAUSTED`): release the seats and hold again. */
    HoldAgain,

    /** The same, spinning: the release is on its way. */
    Releasing,
}

internal fun payBarLook(state: HoldUiState): PayBarLook =
    when (state.payment) {
        PaymentStep.Choosing ->
            when {
                state.attemptsExhausted && state.isReleasing -> PayBarLook.Releasing
                state.attemptsExhausted && !state.phase.isEnded -> PayBarLook.HoldAgain
                state.canPay -> PayBarLook.Pay
                else -> PayBarLook.Off
            }
        PaymentStep.Starting -> PayBarLook.Starting
        PaymentStep.AwaitingCheckout -> if (state.checkoutUrl != null) PayBarLook.Reopen else PayBarLook.ChangeOnly
        PaymentStep.AwaitingWallet, PaymentStep.Confirming -> PayBarLook.ChangeOnly
        PaymentStep.Late -> PayBarLook.Waiting
    }

/** What the pay bar says about paying another way while a payment waits. */
internal enum class ChangeMethodOffer {
    /** Nothing: no payment waits, or the screen is leaving. */
    None,

    /** The full-width secondary "Pay another way" (opens its sheet; at the cap, the "stop waiting" one). */
    Offered,

    /** The server refuses it now (it said so, or its last minute): the line saying so instead. */
    TooLate,
}

internal fun changeMethodOffer(state: HoldUiState): ChangeMethodOffer =
    when {
        !state.payment.canChangeMethod -> ChangeMethodOffer.None
        state.isChangeMethodTooLate -> ChangeMethodOffer.TooLate
        state.canChangeMethod -> ChangeMethodOffer.Offered
        else -> ChangeMethodOffer.None
    }

/**
 * The sticky pay button with `lock` (HANDOFF screen 5): "Pay 900 EGP" for card, "Send request to 010…" for Vodafone
 * Cash once its number is valid ([phone], left to right inside Arabic), then the footnote. While a payment waits
 * (user feedback 2026-11-19: switching must be plain to see, and reopening the card page must read as paying), the card
 * checkout keeps "Pay 900 EGP" (it opens the page again) with the secondary "Pay another way" under it; with no page to
 * open only "Pay another way" shows ([changeMethod]). Late, it waits.
 */
@Composable
private fun PayBar(
    look: PayBarLook,
    totalAmount: Long,
    totalPiastres: Long?,
    totalCurrency: String,
    phone: String?,
    onPay: () -> Unit,
    onReopen: () -> Unit,
    testCash: Boolean = false,
    onHoldAgain: () -> Unit = {},
    changeMethod: ChangeMethodOffer = ChangeMethodOffer.None,
    onChangeMethod: () -> Unit = {},
    /** MO-M3: what needs the server (pay, the page again, pay another way, hold again) is disabled and says why. */
    offline: Boolean = false,
) {
    val total = SeeroFormat.money(totalAmount, totalPiastres, totalCurrency, SeeroTheme.locale.isArabic)
    val text =
        when (look) {
            // Opening the page again is paying (user feedback 2026-11-19): the total, whatever method's page it is.
            PayBarLook.Reopen -> stringResource(Res.string.booking_pay_cta, total)
            PayBarLook.Waiting -> stringResource(Res.string.booking_pay_waiting_cta)
            PayBarLook.HoldAgain, PayBarLook.Releasing -> stringResource(Res.string.booking_pay_hold_again)
            else ->
                when {
                    // Test cash takes no money (MV-M4 review #4): "Pay 900 EGP" would say otherwise.
                    testCash -> stringResource(Res.string.booking_pay_test_cta)
                    phone != null -> stringResource(Res.string.booking_pay_vf_cta, SeeroFormat.ltr(phone))
                    else -> stringResource(Res.string.booking_pay_cta, total)
                }
        }
    StickyActionBar {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            // With no page to open, nothing to pay here: the bar is "Pay another way" alone.
            if (look != PayBarLook.ChangeOnly) {
                PrimaryAction(look = look, text = text, onPay = onPay, onReopen = onReopen, onHoldAgain = onHoldAgain, offline = offline)
            }
            when (changeMethod) {
                ChangeMethodOffer.Offered ->
                    SeeroSecondaryButton(
                        props =
                            SeeroSecondaryButton.Props(
                                text = stringResource(Res.string.booking_pay_change_method),
                                onClick = onChangeMethod,
                                enabled = !offline,
                                testTag = CHANGE_METHOD_TAG,
                            ),
                    )
                ChangeMethodOffer.TooLate ->
                    Text(
                        text = stringResource(Res.string.booking_pay_change_too_late),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier =
                            Modifier
                                .semantics { liveRegion = LiveRegionMode.Polite }
                                .testTag(CHANGE_METHOD_TOO_LATE_TAG),
                    )
                ChangeMethodOffer.None -> Unit
            }
            // Offline (MO-M3), when the bar offers a step that needs the server: why it is off. Never queued.
            if (offline && (look in OFFLINE_GATED || changeMethod == ChangeMethodOffer.Offered)) SeeroNeedsConnection()
            // About the reference a payment brings; nothing to do with releasing the seats.
            if (look != PayBarLook.HoldAgain && look != PayBarLook.Releasing) {
                Text(
                    text = stringResource(Res.string.booking_pay_foot),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The bar's coral button: pay, pay on the page again, hold again, or its spinning/off forms. */
@Composable
private fun PrimaryAction(
    look: PayBarLook,
    text: String,
    onPay: () -> Unit,
    onReopen: () -> Unit,
    onHoldAgain: () -> Unit,
    offline: Boolean = false,
) {
    SeeroPrimaryButton(
        text = text,
        onClick =
            when (look) {
                PayBarLook.Reopen -> onReopen
                PayBarLook.HoldAgain -> onHoldAgain
                else -> onPay
            },
        enabled = look in OFFLINE_GATED && !offline,
        loading = look == PayBarLook.Starting || look == PayBarLook.Waiting || look == PayBarLook.Releasing,
        // The lock is for paying; holding again pays nothing yet.
        leadingIcon = SeeroIcons.Lock.outlined().takeUnless { look == PayBarLook.HoldAgain || look == PayBarLook.Releasing },
        modifier = Modifier.fillMaxWidth().testTag(PAY_BUTTON_TAG),
    )
}

/** The pay bar's steps that each start a request: off with no connection (MO-M3). Spinning ones keep their spinner. */
private val OFFLINE_GATED = setOf(PayBarLook.Pay, PayBarLook.Reopen, PayBarLook.HoldAgain)

/**
 * What happens while a payment is under way, under the countdown: finish on the payment page, approve on the phone,
 * we're confirming, or the time ran out before it was confirmed. Announced as it changes. "Pay another way" is the pay
 * bar's (user feedback 2026-11-19: it must be plain to see), not this card's.
 */
@Composable
private fun PaymentProgress(payment: PaymentStep) {
    val text =
        when (payment) {
            PaymentStep.AwaitingCheckout -> Res.string.booking_pay_awaiting_checkout
            PaymentStep.AwaitingWallet -> Res.string.booking_pay_awaiting_wallet
            PaymentStep.Confirming -> Res.string.booking_pay_confirming
            PaymentStep.Late -> Res.string.booking_pay_late
            PaymentStep.Choosing, PaymentStep.Starting -> return
        }
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.card)
                .background(MaterialTheme.colorScheme.surface)
                .padding(SeeroSpacing.lg)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag(PAYMENT_PROGRESS_TAG),
    )
}

/**
 * "Pay another way?" (2026-11-19), a bottom sheet like every confirmation here: the payment under way is given up and
 * the methods come back. It says the one thing that worries people here: if the first payment still goes through they
 * are not charged twice, the second is refunded automatically. Giving up is the sheet's step (coral); keeping on
 * waiting is the way out, last. Stays up while the request is out, so a failure is said in it.
 */
@Composable
private fun ChangeMethodSheet(
    state: HoldUiState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    SeeroBottomSheet(props = changeMethodProps(state, onConfirm, onDismiss)) { ChangeMethodBody(state) }
}

/** The change-method sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun ChangeMethodSheetContent(state: HoldUiState) {
    SeeroBottomSheetContent(changeMethodProps(state, {}, {})) { ChangeMethodBody(state) }
}

@Composable
private fun changeMethodProps(
    state: HoldUiState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
): SeeroBottomSheet.Props =
    SeeroBottomSheet.Props(
        title =
            stringResource(if (state.attemptsExhausted) Res.string.booking_pay_change_last_title else Res.string.booking_pay_change_title),
        onDismiss = onDismiss,
        dismissible = !state.isChangingMethod,
        actions =
            listOf(
                SeeroBottomSheet.Action(
                    // On the hold's last attempt nothing else can be picked after it: it only stops the waiting.
                    text =
                        stringResource(
                            if (state.attemptsExhausted) {
                                Res.string.booking_pay_change_last_confirm
                            } else {
                                Res.string.booking_pay_change_confirm
                            },
                        ),
                    style = SeeroBottomSheet.Action.Style.Primary,
                    onClick = onConfirm,
                    loading = state.isChangingMethod,
                    // Offline (MO-M3): nothing can be given up; the body says why. One already on its way keeps its spinner.
                    enabled = !state.offline || state.isChangingMethod,
                    testTag = CHANGE_METHOD_CONFIRM_TAG,
                ),
            ),
        cancel =
            SeeroBottomSheet.Action(
                text = stringResource(Res.string.booking_pay_change_stay),
                onClick = onDismiss,
                enabled = !state.isChangingMethod,
                testTag = CHANGE_METHOD_STAY_TAG,
            ),
    )

@Composable
private fun ColumnScope.ChangeMethodBody(state: HoldUiState) {
    Text(
        // The last attempt: no other method follows, the seats must be released and held again, and a late completion
        // counts only while they are held (abandonPayment gives up the grace at the cap).
        stringResource(if (state.attemptsExhausted) Res.string.booking_pay_change_last_body else Res.string.booking_pay_change_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    state.changeMethodError?.let {
        Text(
            it.localizedMessage(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (state.offline && !state.isChangingMethod) SeeroNeedsConnection()
}

/**
 * "Leave and release your seats?", a bottom sheet since M3-M0b (user decision 2026-10-14: sheets instead
 * of dialogs). Neither action is coral (coral is the step forward): releasing is the destructive fill,
 * keeping the seats is the way out, last, with the default focus. If the release fails, the sheet says the
 * seats free themselves at the deadline and offers to leave anyway.
 */
@Composable
private fun LeaveSheet(
    state: HoldUiState,
    onConfirm: () -> Unit,
    onLeaveAnyway: () -> Unit,
    onDismiss: () -> Unit,
) {
    SeeroBottomSheet(props = leaveProps(state, onConfirm, onLeaveAnyway, onDismiss)) { LeaveBody(state) }
}

/** The leave sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun LeaveSheetContent(state: HoldUiState) {
    SeeroBottomSheetContent(leaveProps(state, {}, {}, {})) { LeaveBody(state) }
}

@Composable
private fun leaveProps(
    state: HoldUiState,
    onConfirm: () -> Unit,
    onLeaveAnyway: () -> Unit,
    onDismiss: () -> Unit,
): SeeroBottomSheet.Props {
    if (state.payment.isUnderWay) return leavePayingProps(onConfirm, onDismiss)
    val failed = state.releaseError != null
    return SeeroBottomSheet.Props(
        title = stringResource(Res.string.booking_leave_title),
        onDismiss = onDismiss,
        // Stays up while releasing, so a failed release can say "leave anyway" in it (review R4-2).
        dismissible = !state.isReleasing,
        actions =
            listOf(
                SeeroBottomSheet.Action(
                    text = stringResource(if (failed) Res.string.booking_leave_anyway else Res.string.booking_leave_confirm),
                    style = SeeroBottomSheet.Action.Style.Destructive,
                    onClick = if (failed) onLeaveAnyway else onConfirm,
                    loading = state.isReleasing,
                    testTag = LEAVE_CONFIRM_TAG,
                ),
            ),
        cancel =
            SeeroBottomSheet.Action(
                text = stringResource(Res.string.booking_leave_stay),
                onClick = onDismiss,
                enabled = !state.isReleasing,
                testTag = LEAVE_STAY_TAG,
            ),
    )
}

/**
 * While a payment is under way (M3-M1) the seats cannot be released, so leaving gives nothing up: a plain action, no
 * "release" and no "leave anyway".
 */
@Composable
private fun leavePayingProps(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
): SeeroBottomSheet.Props =
    SeeroBottomSheet.Props(
        title = stringResource(Res.string.booking_leave_paying_title),
        onDismiss = onDismiss,
        actions =
            listOf(
                SeeroBottomSheet.Action(
                    text = stringResource(Res.string.booking_leave_paying_confirm),
                    style = SeeroBottomSheet.Action.Style.Primary,
                    onClick = onConfirm,
                    testTag = LEAVE_CONFIRM_TAG,
                ),
            ),
        cancel =
            SeeroBottomSheet.Action(
                text = stringResource(Res.string.booking_leave_paying_stay),
                onClick = onDismiss,
                testTag = LEAVE_STAY_TAG,
            ),
    )

@Composable
private fun ColumnScope.LeaveBody(state: HoldUiState) {
    Text(
        stringResource(if (state.payment.isUnderWay) Res.string.booking_leave_paying_body else Res.string.booking_leave_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    // One message for every failure (no connection, server error, payment already started): whatever
    // the cause, the way out is the same.
    if (state.releaseError != null) {
        Text(
            stringResource(Res.string.booking_leave_failed),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

/** The leave sheet's buttons, for tests. */
internal const val LEAVE_CONFIRM_TAG = "hold_leave_confirm"
internal const val LEAVE_STAY_TAG = "hold_leave_stay"

/** The pay button and the payment's progress line, for tests. */
internal const val PAY_BUTTON_TAG = "hold_pay"
internal const val PAYMENT_PROGRESS_TAG = "hold_payment_progress"

/** "Pay another way", its sheet's buttons and the "too late for that" line, for tests. */
internal const val CHANGE_METHOD_TAG = "hold_change_method"
internal const val CHANGE_METHOD_CONFIRM_TAG = "hold_change_method_confirm"
internal const val CHANGE_METHOD_STAY_TAG = "hold_change_method_stay"
internal const val CHANGE_METHOD_TOO_LATE_TAG = "hold_change_method_too_late"

/** The scrolling content, for tests. */
internal const val HOLD_CONTENT_TAG = "hold_content"

/** The "you already have seats on hold" notice, for tests. */
internal const val ALREADY_HELD_TAG = "hold_already_held"

private const val TITLE_SKELETON = .8f
private const val META_SKELETON = .5f

/**
 * What paying asks of the account, as one-shot effects: a sign-in (GAP-M1) or, signed in, the account's missing name or
 * phone (GAP-M4). Both get the payer's fields, already checked by the pay button, so the sheets do not ask for them again.
 * [onSignInShown] / [onProfileAskShown] mark each one-shot as taken before it opens.
 */
@Composable
private fun AccountAsks(
    state: HoldUiState,
    onSignInShown: () -> Unit,
    onProfileAskShown: () -> Unit,
    onSignIn: (contactName: String?, contactPhone: String?) -> Unit,
    onAskProfile: (contactName: String?, contactPhone: String?) -> Unit,
) {
    val signInShown by rememberUpdatedState(onSignInShown)
    val profileAskShown by rememberUpdatedState(onProfileAskShown)
    val signIn by rememberUpdatedState(onSignIn)
    val askProfile by rememberUpdatedState(onAskProfile)

    // Paying needs a sign-in: the sheet opens over this screen, which reads the session again under it.
    LaunchedEffect(state.signInRequested) {
        if (!state.signInRequested) return@LaunchedEffect
        signInShown()
        signIn(state.payer.cleanName, state.payer.cleanPhone)
    }

    // GAP-M4: signed in without a name or phone, "One more step" opens over this screen. The screen stays shown under
    // it, and its Save goes on to pay.
    LaunchedEffect(state.profileRequested) {
        if (!state.profileRequested) return@LaunchedEffect
        profileAskShown()
        askProfile(state.payer.cleanName, state.payer.cleanPhone)
    }
}
