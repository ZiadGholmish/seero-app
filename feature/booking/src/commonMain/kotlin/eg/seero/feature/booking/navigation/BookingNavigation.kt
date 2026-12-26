package eg.seero.feature.booking.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import eg.seero.core.designsystem.theme.SeeroDestination
import eg.seero.feature.booking.presentation.BookingConfirmedScreen
import eg.seero.feature.booking.presentation.BookingScreen
import eg.seero.feature.booking.presentation.DateChoiceScreen
import eg.seero.feature.booking.presentation.HoldScreen
import eg.seero.feature.booking.presentation.OpenHoldScreen
import eg.seero.feature.booking.presentation.TicketCallbacks
import eg.seero.feature.booking.presentation.TicketEntry

/**
 * The booking feature's public surface: destinations for the app's NavHost, and how to reach them.
 *
 * [onHeld] gets the placed hold once seats are held; the caller decides where it goes (the held
 * seats, [holdScreen], via [navigateToHold]). `alreadyHeld` is true when, instead of placing a second
 * hold, the device's stored live hold is handed back (M2-M4).
 */
fun NavGraphBuilder.bookingScreen(
    onBack: () -> Unit,
    onHeld: (hold: HoldRoute, alreadyHeld: Boolean) -> Unit,
) {
    composable<BookingRoute> { entry ->
        val route = entry.toRoute<BookingRoute>()
        // Set by [returnToDateSelection] when the held seats above this entry end.
        val holdEnded by entry.savedStateHandle.getStateFlow<String?>(HOLD_ENDED_KEY, null).collectAsStateWithLifecycle()
        SeeroDestination(this) {
            BookingScreen(
                slug = route.slug,
                departureId = route.departureId,
                promoCode = route.promoCode,
                onBack = onBack,
                onHeld = onHeld,
                holdEnded = holdEnded?.let { it == HOLD_ENDED_EXPIRED },
                onHoldEndedHandled = { entry.savedStateHandle[HOLD_ENDED_KEY] = null },
            )
        }
    }
}

/**
 * The held seats, their countdown and the checkout (M3-M1). [onEnded] is called once the hold is over, [holdExpired]
 * true when it ran out and false when the user released it (or left while a payment was under way); wire it to
 * [returnToDateSelection]. [onPaid] once the booking reads paid: wire it to [navigateToPaidBooking]. [onSignIn] when
 * paying needs a sign-in: open the sign-in sheet over this screen (feature:auth), which comes back to it. It gets the
 * booking's contact as the payer typed it (GAP-M1), for a first sign-in's "One more step" to start with. [onAskProfile]
 * when paying finds the signed-in account without a name or phone (GAP-M4): open "One more step" over this screen
 * (feature:auth's `MissingProfileAsk`), with the same contact; the payment goes on once the profile is complete.
 */
fun NavGraphBuilder.holdScreen(
    onEnded: (holdExpired: Boolean) -> Unit,
    onPaid: (ref: String) -> Unit,
    onSignIn: (contactName: String?, contactPhone: String?) -> Unit,
    onAskProfile: (contactName: String?, contactPhone: String?) -> Unit,
    reminderPrompt: (@Composable (onDone: () -> Unit) -> Unit)? = null,
) {
    composable<HoldRoute> { entry ->
        // Set by [navigateToBooking] when Continue elsewhere was turned back to this hold.
        val alreadyHeld by entry.savedStateHandle.getStateFlow(ALREADY_HELD_KEY, false).collectAsStateWithLifecycle()
        // Set by [navigateToBooking] alongside it (MPC-M1): the link's promo code, offered at this checkout.
        val offeredPromo by entry.savedStateHandle.getStateFlow<String?>(OFFERED_PROMO_KEY, null).collectAsStateWithLifecycle()
        // Set by [navigateToHold] for a hold just placed (M3-M7); kept in the entry's saved state so the prompt is
        // offered once per placement, not again on a configuration change.
        val promptPending by entry.savedStateHandle.getStateFlow(REMINDER_PROMPT_KEY, false).collectAsStateWithLifecycle()
        SeeroDestination(this) {
            HoldScreen(
                hold = entry.toRoute<HoldRoute>(),
                onEnded = onEnded,
                onPaid = onPaid,
                onSignIn = onSignIn,
                onAskProfile = onAskProfile,
                alreadyHeldNotice = alreadyHeld,
                onAlreadyHeldNoticeSeen = { entry.savedStateHandle[ALREADY_HELD_KEY] = false },
                offeredPromoCode = offeredPromo,
                onOfferedPromoTaken = { entry.savedStateHandle[OFFERED_PROMO_KEY] = null },
                reminderPrompt = reminderPrompt?.takeIf { promptPending },
                onReminderPromptDone = { entry.savedStateHandle[REMINDER_PROMPT_KEY] = false },
            )
        }
    }
}

/**
 * Between a tap on the hold reminder and the held seats (M3-M7, [navigateToHoldByRef]): [onOpen] gets the live hold
 * (wire it to [openHeldSeats]); [onEnded] is called when it is over, once the app has said so (wire it to a plain pop).
 */
fun NavGraphBuilder.openHoldScreen(
    onOpen: (HoldRoute) -> Unit,
    onEnded: () -> Unit,
    onBack: () -> Unit,
) {
    composable<OpenHoldRoute> { entry ->
        SeeroDestination(this) {
            OpenHoldScreen(ref = entry.toRoute<OpenHoldRoute>().ref, onOpen = onOpen, onEnded = onEnded, onBack = onBack)
        }
    }
}

/**
 * A tap on the hold reminder (M3-M7): the held seats of [ref]. Already on the back stack (the person was booking in
 * this tab) → back to them, which re-reads the deadline as it shows; otherwise [OpenHoldRoute] on top of what is open,
 * which reads the hold again and hands over to the held seats.
 */
fun NavController.navigateToHoldByRef(ref: String) {
    // The topmost held-seats entry (getBackStackEntry), if any.
    val held = if (hasEntry<HoldRoute>()) getBackStackEntry<HoldRoute>().toRoute<HoldRoute>() else null
    if (held?.ref == ref) {
        popBackStack<HoldRoute>(inclusive = false)
    } else {
        navigate(OpenHoldRoute(ref)) { launchSingleTop = true }
    }
}

/** [openHoldScreen]'s live hold: the held seats take its place, so Back from them returns to where the tap landed. */
fun NavController.openHeldSeats(hold: HoldRoute) =
    navigate(hold) {
        popUpTo<OpenHoldRoute> { inclusive = true }
        launchSingleTop = true
    }

/**
 * The booking's ticket. [onBack] is its bar's back button; [onDone] the "My trips" button after paying (GAP-M2:
 * wire it to the My trips tab). Opened as details (MV-M6, [navigateToBookingDetails]): [onViewTrip] opens the trip's page (slug),
 * and [onRateTrip] the review page of booking `ref` (feature:reviews), offered when the booking may be reviewed.
 * [onAnswerChoice] while the booking's date has too few bookings and an answer is awaited (ML-M1): wire it to
 * [navigateToDateChoice].
 */
fun NavGraphBuilder.bookingConfirmedScreen(
    onDone: () -> Unit,
    onBack: () -> Unit = onDone,
    onViewTrip: (slug: String) -> Unit = {},
    onRateTrip: (ref: String, title: String?) -> Unit = { _, _ -> },
    onAnswerChoice: (ref: String) -> Unit = {},
) {
    composable<BookingConfirmedRoute> { entry ->
        val route = entry.toRoute<BookingConfirmedRoute>()
        // One instance for the destination's life: the graph's lambdas do not change, so the ticket need not redraw for them.
        val actions =
            remember(onBack, onDone, onViewTrip, onRateTrip, onAnswerChoice) {
                TicketCallbacks(
                    onBack = onBack,
                    onDone = onDone,
                    onViewTrip = onViewTrip,
                    onRateTrip = onRateTrip,
                    onAnswerChoice = onAnswerChoice,
                )
            }
        SeeroDestination(this) {
            BookingConfirmedScreen(
                ref = route.ref,
                entry = if (route.details) TicketEntry.Details else TicketEntry.Paid,
                actions = actions,
            )
        }
    }
}

/**
 * The choice when a booking's date has too few bookings (ML-M1). [onOpenBooking] once it is settled, or when the booking was
 * never asked: wire it to [openBookingFromChoice]. [onSignIn] when signed out: wire it to the sign-in, on top of this page.
 */
fun NavGraphBuilder.dateChoiceScreen(
    onBack: () -> Unit,
    onOpenBooking: (ref: String) -> Unit,
    onSignIn: () -> Unit,
) {
    composable<DateChoiceRoute> { entry ->
        val ref = entry.toRoute<DateChoiceRoute>().ref
        SeeroDestination(this) { DateChoiceScreen(ref = ref, onBack = onBack, onOpenBooking = { onOpenBooking(ref) }, onSignIn = onSignIn) }
    }
}

/** The choice of booking [ref], on top of what is open; the same one already on top (its push twice) is not stacked again. */
fun NavController.navigateToDateChoice(ref: String) {
    val top = currentBackStackEntry
    if (top?.destination?.hasRoute<DateChoiceRoute>() == true && top.toRoute<DateChoiceRoute>().ref == ref) return
    navigate(DateChoiceRoute(ref))
}

/**
 * From the choice to the booking's details: a fresh page in the choice's place, so it opens on the booking as the answer
 * left it, with its new code. The same booking's old details under the choice go too; another booking's stay.
 */
fun NavController.openBookingFromChoice(ref: String) {
    if (currentBackStackEntry?.destination?.hasRoute<DateChoiceRoute>() == true) popBackStack()
    val under = currentBackStackEntry
    if (under?.destination?.hasRoute<BookingConfirmedRoute>() == true && under.toRoute<BookingConfirmedRoute>().ref == ref) popBackStack()
    navigateToBookingDetails(ref)
}

/**
 * Date + party for a trip's date ([promoCode]: a link's code, MPC-M1, placed with the hold), unless seats are already
 * held: then back to that live countdown instead, with a notice, and the link's code offered at its checkout. A trip opened by a link sits on top of a live hold (Back returns to the
 * countdown), and Continue from it must not start a second hold while the first keeps its seats off
 * sale (M2-M2 review #1).
 */
fun NavController.navigateToBooking(
    slug: String,
    departureId: String,
    promoCode: String? = null,
) {
    if (hasEntry<HoldRoute>()) {
        val held = getBackStackEntry<HoldRoute>().savedStateHandle
        held[ALREADY_HELD_KEY] = true
        if (promoCode != null) held[OFFERED_PROMO_KEY] = promoCode
        popBackStack<HoldRoute>(inclusive = false)
    } else {
        navigate(BookingRoute(slug, departureId, promoCode))
    }
}

/**
 * Date + party stays under the held seats, so Back returns to date selection (HANDOFF: the back
 * button pops the stack; at 00:00 the user goes back to date selection). The screen does not
 * navigate forward again on return: it consumes the hold once.
 *
 * [alreadyHeld]: the hold is the device's existing one, not the one this date + party was about to
 * place. That date + party leaves the stack (it belongs to another booking) and the hold screen
 * shows the "already held" notice. Also how Home's "Continue your booking" card opens the hold, with
 * [alreadyHeld] false; single-top, so a double tap does not stack it twice.
 */
fun NavController.navigateToHold(
    hold: HoldRoute,
    alreadyHeld: Boolean = false,
) {
    navigate(hold) {
        if (alreadyHeld) popUpTo<BookingRoute> { inclusive = true }
        launchSingleTop = true
    }
    val entry = currentBackStackEntry?.savedStateHandle ?: return
    if (alreadyHeld) {
        entry[ALREADY_HELD_KEY] = true
    } else if (previousBackStackEntry?.destination?.hasRoute<BookingRoute>() == true) {
        // Just placed from date + party (M3-M7): offer the reminder's pre-prompt once. Not for Home's card, a
        // reminder's tap or a hold handed back, which reopen a hold the person has already been asked about.
        entry[REMINDER_PROMPT_KEY] = true
    }
}

/**
 * Back from the held seats to date + party under them (HANDOFF: at 00:00 the user goes back to date
 * selection), telling it whether the hold ran out so it can say so; it re-reads its dates either way.
 *
 * Pops up to the topmost held-seats entry rather than "one back": if a trip opened by a link sits
 * above the hold, the hold is not what plain `popBackStack()` would remove. Only the held-seats screen
 * calls this, and only while it is showing. The entry under it is usually its date + party; when the
 * hold was opened from Home's "Continue your booking" card (or handed back instead of a second hold)
 * it is Home or a trip page, which ignore the key, so the user lands there.
 */
fun NavController.returnToDateSelection(holdExpired: Boolean) {
    if (currentBackStackEntry?.destination?.hasRoute<HoldRoute>() == true) {
        previousBackStackEntry?.savedStateHandle?.set(HOLD_ENDED_KEY, if (holdExpired) HOLD_ENDED_EXPIRED else HOLD_ENDED_RELEASED)
    }
    popBackStack<HoldRoute>(inclusive = true)
}

/**
 * True while a booking is under way on the back stack: date + party, or held seats. A link opened
 * then goes on top of it instead of replacing it (decided 2026-10-09: Back returns to the
 * countdown and the hold stays alive).
 */
fun NavController.hasBookingInProgress(): Boolean = hasEntry<BookingRoute>() || hasEntry<HoldRoute>()

private inline fun <reified T : Any> NavController.hasEntry(): Boolean =
    try {
        getBackStackEntry<T>()
        true
    } catch (_: IllegalArgumentException) {
        // getBackStackEntry answers "not on the stack" only by throwing.
        false
    }

internal const val ALREADY_HELD_KEY = "already_held"
internal const val REMINDER_PROMPT_KEY = "hold_reminder_prompt"
internal const val OFFERED_PROMO_KEY = "offered_promo_code"
internal const val HOLD_ENDED_KEY = "hold_ended"
internal const val HOLD_ENDED_EXPIRED = "expired"
internal const val HOLD_ENDED_RELEASED = "released"

/**
 * The hold screen is finished once seats are held; going "back" into it would place a second
 * hold, so it leaves the back stack.
 */
fun NavController.navigateToBookingConfirmed(ref: String) =
    navigate(BookingConfirmedRoute(ref)) {
        popUpTo<BookingRoute> { inclusive = true }
    }

/**
 * Paid (M3-M1): the booking's page in place of the booking flow, so Back from it does not return to a checkout that
 * is over. Everything from date + party up goes when it is on the stack (a hold placed in this tab); otherwise only
 * the held seats (opened from Home's card or a reminder), so Back returns to where they were opened from.
 */
fun NavController.navigateToPaidBooking(ref: String) {
    val fromDateSelection = hasEntry<BookingRoute>()
    navigate(BookingConfirmedRoute(ref)) {
        if (fromDateSelection) popUpTo<BookingRoute> { inclusive = true } else popUpTo<HoldRoute> { inclusive = true }
        launchSingleTop = true
    }
}

/**
 * A booking opened from outside the booking flow (M3-M6: a notification about it), on top of what is open, by its
 * reference: its details ([navigateToBookingDetails], since MV-M6), which read the booking again and show it as it is
 * now. Unlike [navigateToBookingConfirmed] it pops nothing, so Back returns to where it was opened from.
 */
fun NavController.navigateToBookingByRef(ref: String) = navigateToBookingDetails(ref)

/**
 * A booking's details (MV-M6): a My trips row's booking, on top of the list, so Back returns to it with its scroll.
 * The same ticket as after paying, read by [ref], with a way to the trip's page; "Rate your trip" when the booking may
 * be reviewed (its own `canReview`, MV-M13).
 *
 * The same booking's details already on top (a double tap, the same push again) are not stacked twice. Another booking's
 * always get a new entry (M6-M1 review): `launchSingleTop` would hand booking B the entry of booking A on top, with A's
 * view model and scroll, since single-top matches the destination, not its reference.
 */
fun NavController.navigateToBookingDetails(ref: String) {
    val top = currentBackStackEntry
    if (top?.destination?.hasRoute<BookingConfirmedRoute>() == true) {
        val shown = top.toRoute<BookingConfirmedRoute>()
        if (shown.details && shown.ref == ref) return
    }
    navigate(BookingConfirmedRoute(ref, details = true))
}
