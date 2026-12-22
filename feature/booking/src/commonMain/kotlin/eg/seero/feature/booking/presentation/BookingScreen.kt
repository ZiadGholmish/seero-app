package eg.seero.feature.booking.presentation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.booking_blocked_in_days
import eg.seero.core.localization.generated.resources.booking_blocked_in_hours
import eg.seero.core.localization.generated.resources.booking_blocked_in_minutes
import eg.seero.core.localization.generated.resources.booking_blocked_later
import eg.seero.core.localization.generated.resources.booking_blocked_still_open
import eg.seero.core.localization.generated.resources.booking_blocked_title
import eg.seero.core.localization.generated.resources.booking_blocked_why
import eg.seero.core.localization.generated.resources.booking_hold_cta
import eg.seero.core.localization.generated.resources.booking_hold_note
import eg.seero.core.localization.generated.resources.booking_pickup_changed
import eg.seero.core.localization.generated.resources.booking_price_per_person
import eg.seero.core.localization.generated.resources.booking_step_title
import eg.seero.core.localization.generated.resources.error_hold_expired
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.booking.model.BookingTripDto
import eg.seero.feature.booking.navigation.HoldRoute
import eg.seero.feature.booking.presentation.components.BookingFormSkeleton
import eg.seero.feature.booking.presentation.components.BookingTopBar
import eg.seero.feature.booking.presentation.components.DateRows
import eg.seero.feature.booking.presentation.components.GuestDetails
import eg.seero.feature.booking.presentation.components.NoteToHostField
import eg.seero.feature.booking.presentation.components.PartyStepper
import eg.seero.feature.booking.presentation.components.PickupRows
import eg.seero.feature.booking.presentation.components.PriceSummary
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Date and party (HANDOFF screen 4): the trip's dates as rows, the party stepper, the lead contact,
 * the price per person, and the coral "Hold seats and pay".
 *
 * Under the party, the optional note to the host (MN-M1), sent with the hold.
 *
 * The handoff collects name and number on the payment screen, but the contract's hold
 * (`PlaceHoldRequest.guest`) needs them, so they are asked for here, just above the price.
 *
 * Once seats are held, [onHeld] gets the hold and the screen stays on the back stack underneath, so
 * Back returns here; the view model forgets the hold so returning does not navigate forward again.
 * `alreadyHeld` is true when no new hold was placed because this device already had a live one
 * (M2-M4: one hold at a time, also across a restart); [onHeld] then gets that one.
 */
@Composable
internal fun BookingScreen(
    slug: String,
    departureId: String,
    onBack: () -> Unit,
    onHeld: (hold: HoldRoute, alreadyHeld: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    holdEnded: Boolean? = null,
    onHoldEndedHandled: () -> Unit = {},
    /** MPC-M1: the link's promo code, placed with the hold. */
    promoCode: String? = null,
    viewModel: BookingViewModel = koinViewModel { parametersOf(slug, departureId, promoCode) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val heldOut by rememberUpdatedState(onHeld)
    val holdEndedHandled by rememberUpdatedState(onHoldEndedHandled)
    LaunchedEffect(state.held) {
        val held = state.held ?: return@LaunchedEffect
        heldOut(held, state.heldAlready)
        viewModel.onHeldHandled()
    }

    // Back from the held seats: [holdEnded] is true when the hold ran out, false when it was released.
    LaunchedEffect(holdEnded) {
        val expired = holdEnded ?: return@LaunchedEffect
        viewModel.onHoldEnded(expired)
        holdEndedHandled()
    }

    val formActions =
        remember(viewModel) {
            BookingFormActions(
                onSelectDeparture = viewModel::selectDeparture,
                onDecreaseParty = viewModel::decreaseParty,
                onIncreaseParty = viewModel::increaseParty,
                onNameChange = viewModel::setGuestName,
                onPhoneChange = viewModel::setGuestPhone,
                onPlaceHold = viewModel::placeHold,
            )
        }
    // Here, not in the form, so the pinned bar can tell when the form has moved under it.
    val formScroll = rememberScrollState()
    Column(modifier = modifier.fillMaxSize().imePadding()) {
        BookingTopBar(
            title = stringResource(Res.string.booking_step_title),
            step = 1,
            onBack = onBack,
            scrolled = { formScroll.value > 0 },
        )
        val trip = state.trip
        val loadError = state.loadError
        Box(modifier = Modifier.weight(1f)) {
            when {
                trip != null ->
                    BookingForm(
                        state,
                        trip,
                        formActions,
                        formScroll,
                        onNoteChange = viewModel::setNote,
                        onSelectPickup = viewModel::selectPickup,
                    )
                // M6-M4: the trip could not be read for want of a network.
                loadError?.isOffline == true -> SeeroNoConnectionView(onRetry = viewModel::load, ground = SeeroLottie.Ground.Background)
                loadError != null ->
                    SeeroErrorView(
                        message = loadError.localizedMessage(),
                        retryLabel = stringResource(Res.string.action_retry),
                        onRetry = if (loadError.isRetryable) viewModel::load else null,
                    )
                else -> BookingFormSkeleton()
            }
        }
        HoldBar(state, onHold = viewModel::placeHold, onDismissError = viewModel::dismissHoldError)
    }
}

/** What the form's controls call: the view model's methods, so the form never holds the view model itself. */
private class BookingFormActions(
    val onSelectDeparture: (departureId: String) -> Unit,
    val onDecreaseParty: () -> Unit,
    val onIncreaseParty: () -> Unit,
    val onNameChange: (String) -> Unit,
    val onPhoneChange: (String) -> Unit,
    val onPlaceHold: () -> Unit,
)

@Composable
private fun BookingForm(
    state: BookingUiState,
    trip: BookingTripDto,
    actions: BookingFormActions,
    scroll: ScrollState,
    onNoteChange: (String) -> Unit,
    onSelectPickup: (pickupId: String) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .testTag(BOOKING_FORM_TAG)
                .verticalScroll(scroll)
                .padding(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xl),
    ) {
        Heading(trip)
        DateRows(
            departures = state.departures,
            selectedId = state.selectedDeparture?.id,
            onSelect = actions.onSelectDeparture,
        )
        // MK-M1: where the party boards, with each pickup's time on the date picked (none on a trip without pickups).
        PickupRows(
            choices = state.pickupChoices,
            selectedId = state.selectedPickupIdOrNull,
            date = state.selectedDeparture?.date,
            onSelect = onSelectPickup,
        )
        PartyStepper(
            partySize = state.partySize,
            maxPartySize = state.maxPartySize,
            seatsLeftCap = state.seatsLeftCap,
            canDecrease = state.canDecreaseParty,
            canIncrease = state.canIncreaseParty,
            onDecrease = actions.onDecreaseParty,
            onIncrease = actions.onIncreaseParty,
        )
        NoteToHostField(
            note = state.note,
            length = state.noteLength,
            tooLong = state.isNoteTooLong,
            onNoteChange = onNoteChange,
        )
        GuestDetails(
            name = state.guestName,
            phone = state.guestPhone,
            phoneValid = state.isPhoneValid,
            onNameChange = actions.onNameChange,
            onPhoneChange = actions.onPhoneChange,
            onDone = actions.onPlaceHold,
        )
        PriceSummary(
            pricePerPerson = state.selectedDeparture?.price ?: trip.price,
            partySize = state.partySize,
        )
    }
}

/** The trip's title, then "450 EGP per person · 05:00 → 22:00", both from the server. */
@Composable
private fun Heading(trip: BookingTripDto) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        Text(text = trip.title, style = MaterialTheme.typography.titleLarge)
        val price =
            stringResource(
                Res.string.booking_price_per_person,
                SeeroFormat.money(trip.price.amount, trip.price.amountPiastres, trip.price.currencyCode, SeeroTheme.locale.isArabic),
            )
        // A day trip's "05:00 → 22:00" stays left to right in Arabic; a multi-day label is words.
        val duration = trip.durationLabel?.takeIf { it.isNotBlank() }?.let { if (trip.nights > 0) it else SeeroFormat.ltr(it) }
        Text(
            text = if (duration != null) stringResource(Res.string.format_pair, price, duration) else price,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The sticky bar: why the seats were let go (if they were), the one coral button, and the hold
 * explanation. While the hold is in flight the button keeps its coral fill with a progress
 * indicator and ignores taps, so a double tap cannot place two holds.
 *
 * While holds are blocked (`HOLD_BLOCKED`, MB-M1) the bar holds only [HoldBlockedNotice]: no button to try again
 * until the time has passed, when the view model drops the block and the button comes back.
 */
@Composable
private fun HoldBar(
    state: BookingUiState,
    onHold: () -> Unit,
    onDismissError: () -> Unit = {},
) {
    // A refused hold (seats gone, booking closed, no connection) is told in the error sheet (ERR-M1).
    state.holdError?.let { SeeroErrorSheet(props = SeeroErrorSheet.Props(error = it.errorText(), onDismiss = onDismissError)) }
    StickyActionBar {
        val block = state.holdBlock
        if (block != null) {
            HoldBlockedNotice(block, Modifier.weight(1f))
            return@StickyActionBar
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            val message =
                when {
                    state.holdExpired -> stringResource(Res.string.error_hold_expired)
                    state.pickupChanged -> stringResource(Res.string.booking_pickup_changed)
                    else -> null
                }
            message?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            SeeroPrimaryButton(
                text = stringResource(Res.string.booking_hold_cta),
                onClick = onHold,
                enabled = state.canPlaceHold,
                loading = state.isPlacingHold,
                leadingIcon = SeeroIcons.ArrowForward.outlined(),
                modifier = Modifier.fillMaxWidth().testTag(HOLD_BUTTON_TAG),
            )
            Text(
                text = stringResource(Res.string.booking_hold_note),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Why booking is paused (holds left unpaid), when it opens again ("in 5 hours", rounded up), and what still works.
 * On `secondaryContainer` (gold): a pause, not a failure, and coral is for actions only. Announced as it appears.
 */
@Composable
private fun HoldBlockedNotice(
    block: HoldBlock,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier =
            modifier
                .clip(SeeroTheme.shapes.medium)
                .background(c.secondaryContainer)
                .padding(SeeroSpacing.md)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
                .testTag(HOLD_BLOCKED_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Icon(
                SeeroIcons.HourglassTop.filled(),
                contentDescription = null,
                tint = c.onSecondaryContainer,
                modifier = Modifier.size(SeeroSize.iconMedium),
            )
            Text(
                text = stringResource(Res.string.booking_blocked_title),
                style = MaterialTheme.typography.titleSmall,
                color = c.onSecondaryContainer,
            )
        }
        Text(
            text = stringResource(Res.string.booking_blocked_why),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSecondaryContainer,
        )
        Text(
            text = blockedUntilText(block.left),
            style = MaterialTheme.typography.labelLarge,
            color = c.onSecondaryContainer,
        )
        Text(
            text = stringResource(Res.string.booking_blocked_still_open),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSecondaryContainer,
        )
    }
}

@Composable
private fun blockedUntilText(left: BlockTimeLeft?): String =
    when (left?.unit) {
        BlockUnit.MINUTES -> pluralStringResource(Res.plurals.booking_blocked_in_minutes, left.count, left.count)
        BlockUnit.HOURS -> pluralStringResource(Res.plurals.booking_blocked_in_hours, left.count, left.count)
        BlockUnit.DAYS -> pluralStringResource(Res.plurals.booking_blocked_in_days, left.count, left.count)
        null -> stringResource(Res.string.booking_blocked_later)
    }

/** The "booking paused" notice, for tests. */
internal const val HOLD_BLOCKED_TAG = "booking_hold_blocked"

/** The scrolling form, for tests that scroll to a part of it. */
internal const val BOOKING_FORM_TAG = "booking_form"

/** "Hold seats and pay" (ME-3: the Maestro flows tap it). */
internal const val HOLD_BUTTON_TAG = "booking_hold_button"
