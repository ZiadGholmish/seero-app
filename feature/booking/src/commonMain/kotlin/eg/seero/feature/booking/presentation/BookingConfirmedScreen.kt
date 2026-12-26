package eg.seero.feature.booking.presentation

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.components.SEERO_TOP_BAR_BACK_TAG
import eg.seero.core.designsystem.components.SeeroBackButton
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLastUpdated
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.components.SeeroNeedsConnection
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroOfflineBanner
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroSkeleton
import eg.seero.core.designsystem.components.SeeroSkeletonBlock
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.components.SeeroTopBar
import eg.seero.core.designsystem.components.animateTopBarSurface
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.overlineCase
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.booking_method_card
import eg.seero.core.localization.generated.resources.booking_method_test_badge
import eg.seero.core.localization.generated.resources.booking_method_test_cash
import eg.seero.core.localization.generated.resources.booking_method_vf
import eg.seero.core.localization.generated.resources.booking_party_count
import eg.seero.core.localization.generated.resources.booking_total
import eg.seero.core.localization.generated.resources.mytrips_rate_trip
import eg.seero.core.localization.generated.resources.mytrips_title
import eg.seero.core.localization.generated.resources.ticket_add_to_calendar
import eg.seero.core.localization.generated.resources.ticket_change_date
import eg.seero.core.localization.generated.resources.ticket_change_date_no_dates
import eg.seero.core.localization.generated.resources.ticket_change_pickup
import eg.seero.core.localization.generated.resources.ticket_directions
import eg.seero.core.localization.generated.resources.ticket_join_group
import eg.seero.core.localization.generated.resources.ticket_moved_to
import eg.seero.core.localization.generated.resources.ticket_not_found
import eg.seero.core.localization.generated.resources.ticket_note_called_off
import eg.seero.core.localization.generated.resources.ticket_note_cancelled
import eg.seero.core.localization.generated.resources.ticket_note_cancelled_by_you
import eg.seero.core.localization.generated.resources.ticket_note_completed
import eg.seero.core.localization.generated.resources.ticket_note_expired
import eg.seero.core.localization.generated.resources.ticket_note_title
import eg.seero.core.localization.generated.resources.ticket_note_unpaid
import eg.seero.core.localization.generated.resources.ticket_overline_called_off
import eg.seero.core.localization.generated.resources.ticket_overline_cancelled
import eg.seero.core.localization.generated.resources.ticket_overline_completed
import eg.seero.core.localization.generated.resources.ticket_overline_confirmed
import eg.seero.core.localization.generated.resources.ticket_overline_expired
import eg.seero.core.localization.generated.resources.ticket_overline_unknown
import eg.seero.core.localization.generated.resources.ticket_overline_unpaid
import eg.seero.core.localization.generated.resources.ticket_promo_value
import eg.seero.core.localization.generated.resources.ticket_qr_description
import eg.seero.core.localization.generated.resources.ticket_qr_failed
import eg.seero.core.localization.generated.resources.ticket_qr_none_called_off
import eg.seero.core.localization.generated.resources.ticket_qr_none_cancelled
import eg.seero.core.localization.generated.resources.ticket_qr_none_completed
import eg.seero.core.localization.generated.resources.ticket_qr_none_expired
import eg.seero.core.localization.generated.resources.ticket_qr_none_unpaid
import eg.seero.core.localization.generated.resources.ticket_qr_saved
import eg.seero.core.localization.generated.resources.ticket_qr_saved_update
import eg.seero.core.localization.generated.resources.ticket_qr_unavailable
import eg.seero.core.localization.generated.resources.ticket_qr_valid_on
import eg.seero.core.localization.generated.resources.ticket_row_date
import eg.seero.core.localization.generated.resources.ticket_row_departure
import eg.seero.core.localization.generated.resources.ticket_row_host
import eg.seero.core.localization.generated.resources.ticket_row_owed_to_host
import eg.seero.core.localization.generated.resources.ticket_row_paid
import eg.seero.core.localization.generated.resources.ticket_row_party
import eg.seero.core.localization.generated.resources.ticket_row_pickup
import eg.seero.core.localization.generated.resources.ticket_row_promo
import eg.seero.core.localization.generated.resources.ticket_row_refund
import eg.seero.core.localization.generated.resources.ticket_row_return
import eg.seero.core.localization.generated.resources.ticket_screenshot_note
import eg.seero.core.localization.generated.resources.ticket_show_host
import eg.seero.core.localization.generated.resources.ticket_show_host_unnamed
import eg.seero.core.localization.generated.resources.ticket_title_confirmation
import eg.seero.core.localization.generated.resources.ticket_title_details
import eg.seero.core.localization.generated.resources.ticket_value_comma
import eg.seero.core.localization.generated.resources.ticket_value_dash
import eg.seero.core.localization.generated.resources.ticket_value_dot
import eg.seero.core.localization.generated.resources.ticket_view_trip
import eg.seero.core.localization.generated.resources.ticket_whatsapp_host
import eg.seero.core.localization.generated.resources.ticket_whatsapp_host_unnamed
import eg.seero.core.localization.generated.resources.ticket_whatsapp_short
import eg.seero.core.localization.generated.resources.ticket_where_to_stand
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.core.network.ApiErrorCodes
import eg.seero.feature.booking.model.BookingCancellationDto
import eg.seero.feature.booking.model.BookingDeparturePlaceDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.PickupDto
import eg.seero.feature.booking.model.laterReturnDate
import eg.seero.feature.booking.model.rateable
import eg.seero.feature.booking.presentation.components.BoardingQr
import eg.seero.feature.booking.presentation.components.pickupPlaceText
import eg.seero.feature.booking.presentation.components.pickupTimeText
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.time.Instant

/**
 * The booking's ticket (HANDOFF §6, MV-M5), designed to be screenshotted: a teal header with the reference centred,
 * then the rows someone needs at the bus (date, departure, return, party, money, host), where to stand, the host's
 * WhatsApp and a note to take a screenshot. Opened after paying and by reference (a notification), so the header
 * follows the booking's status ([TicketState]): only a confirmed booking celebrates and says "Booked".
 *
 * Only what the contract serves is drawn: "Add to calendar" when the server sends the event (`Booking.calendar`, a
 * confirmed booking, MV-M13), handed to [calendar]; no map crop (M3-M2).
 *
 * Since MV-M6 it is also a booking's details, opened from My trips ([TicketEntry.Details]): the bar names the entry
 * and has a way back in every state (loading, error, not found); the details offer the trip's page and, when the
 * booking may be reviewed (`canReview` from `getBooking` since MV-M13, My trips' rule), "Rate your trip", instead of
 * the "My trips" button, which there would only repeat Back. Each return to the screen (back from the review page, the
 * calendar, the app brought forward) reads the booking again without a skeleton, so a review just sent takes "Rate
 * your trip" away.
 *
 * Since M5-M4 a confirmed ticket carries its boarding QR (`getBookingTicket`) under the header, the reference under
 * it, the screen at full brightness while it shows. Any other booking says in one line why it has none. A code once
 * shown is kept on the phone: with no signal (the booking cannot be read) the page still shows it, saying so.
 */
@Composable
internal fun BookingConfirmedScreen(
    ref: String,
    actions: TicketCallbacks,
    modifier: Modifier = Modifier,
    entry: TicketEntry = TicketEntry.Paid,
    calendar: CalendarInserter = rememberCalendarInserter(),
    // The cancel is offered on the details only (M6-M1), so only they read its quote.
    // Keyed by the reference too (M6-M1 review): a page that ever showed another booking never gets its view model.
    viewModel: BookingConfirmedViewModel = koinViewModel(key = "booking:$ref") { parametersOf(ref, entry == TicketEntry.Details) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val booking = state.booking
    RefreshesOnReturn(viewModel::refresh)

    when {
        state.isLoading -> TicketSkeleton(entry, actions.onBack, modifier)

        booking == null && state.boarding is BoardingCode.Shown ->
            OfflineTicket(state.boarding as BoardingCode.Shown, entry, actions.onBack, viewModel::load, modifier, offline = state.offline)

        booking == null ->
            Column(modifier.fillMaxSize()) {
                // No header without a booking: the bar on the page's own ground, so a 404 or no network is never a dead end.
                TicketBar(
                    entry,
                    actions.onBack,
                    onHero = false,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = SeeroSpacing.gutter),
                )
                val error = state.error
                if (error?.isOffline == true) {
                    // M6-M4: no network and no ticket kept on the device.
                    SeeroNoConnectionView(onRetry = viewModel::load, modifier = Modifier.weight(1f), ground = SeeroLottie.Ground.Background)
                    return@Column
                }
                SeeroErrorView(
                    // Not found (an unknown reference, or a booking of another account) says so; anything else as usual.
                    message =
                        if ((error as? AppError.Api)?.code == ApiErrorCodes.NOT_FOUND) {
                            stringResource(Res.string.ticket_not_found)
                        } else {
                            error?.localizedMessage().orEmpty()
                        },
                    retryLabel = stringResource(Res.string.action_retry),
                    onRetry = if (state.error?.isRetryable == true) viewModel::load else null,
                    modifier = Modifier.weight(1f),
                )
            }

        else -> {
            val cancel =
                TicketCancel(
                    offer = if (entry == TicketEntry.Details) state.cancelOffer else CancelOffer.None,
                    onCancel = viewModel::openCancel,
                )
            Ticket(
                booking,
                state.boarding,
                viewModel::retryBoarding,
                entry,
                actions,
                calendar,
                modifier,
                cancel,
                TicketKept(keptSince = state.keptSince, offline = state.offline),
                TicketPickup(offered = state.pickupOffered, onChange = viewModel::openPickupChange),
                TicketDateChange(offer = state.dateOffer, onChange = viewModel::openDateChange, movedTo = state.movedTo),
                // MGV-M1: the details only (the view model reads the guides there alone).
                TicketGuides(guides = state.guides, onReport = viewModel::openGuideReport),
                // ML-M1: on the details only; right after paying the page is the confirmation.
                state.openChoice
                    ?.takeIf { entry == TicketEntry.Details }
                    ?.let { TicketChoice(answerBy = it.answerBy, onOpen = { actions.onAnswerChoice(booking.ref) }) },
            )
        }
    }
    // The traveller's own cancel (M6-M1): the confirm sheet over the details.
    state.cancelSheet?.let {
        CancelSheetHost(
            sheet = it,
            onConfirm = viewModel::confirmCancel,
            onDismiss = viewModel::dismissCancel,
            offline = state.offline,
            asked = booking?.dateChoice != null,
        )
    }
    // MK-M1: "Change pickup" over the details.
    state.pickupSheet?.let { sheet ->
        PickupSheetHost(
            sheet = sheet,
            current = booking?.pickup?.id,
            date = booking?.date,
            actions =
                PickupSheetActions(
                    onSelect = viewModel::selectSheetPickup,
                    onConfirm = viewModel::confirmPickupChange,
                    onDismiss = viewModel::dismissPickupChange,
                ),
            offline = state.offline,
        )
    }
    // MGV-M1: "Report <guide>" over the details.
    state.guideReport?.let { sheet ->
        GuideReportSheetHost(
            sheet = sheet,
            actions =
                GuideReportActions(
                    onReason = viewModel::selectGuideReportReason,
                    onNote = viewModel::setGuideReportNote,
                    onSend = viewModel::sendGuideReport,
                    onDismiss = viewModel::dismissGuideReport,
                ),
            offline = state.offline,
        )
    }
    // MR-M1: "Change date" over the details.
    state.dateSheet?.let { sheet ->
        DateSheetHost(
            sheet = sheet,
            booking = booking,
            actions =
                DateSheetActions(
                    onSelect = viewModel::selectSheetDate,
                    onContinue = viewModel::reviewDateChange,
                    onBack = viewModel::backToDatePick,
                    onConfirm = viewModel::confirmDateChange,
                    onDismiss = viewModel::dismissDateChange,
                ),
            offline = state.offline,
        )
    }
}

/**
 * MR-M1: what the details say about moving the booking ([offer]: the button, a line saying why not, or nothing), its
 * tap, and [movedTo], the date it was just moved to from this page (said above the new code).
 */
internal class TicketDateChange(
    val offer: DateChangeOffer = DateChangeOffer.None,
    val onChange: () -> Unit = {},
    val movedTo: LocalDate? = null,
)

/** MK-M1: whether the details offer "Change pickup" (the trip has another pickup and the date is open), and its tap. */
internal class TicketPickup(
    val offered: Boolean = false,
    val onChange: () -> Unit = {},
)

/**
 * The ticket's way to cancel (M6-M1): the server's quote, offered on a booking's details only (not straight after paying,
 * where the page is the confirmation), and what tapping "Cancel booking" does.
 */
internal class TicketCancel(
    val offer: CancelOffer = CancelOffer.None,
    val onCancel: () -> Unit = {},
)

/**
 * How current the ticket on screen is (MO-M1, MO-M3): [keptSince] when it is the booking kept on the phone (the server
 * could not be reached), [offline] while the platform says there is no connection. Offline, the banner says so in place
 * of the "Last updated" line, carrying it, and the actions that need the server are disabled with their reason.
 */
internal data class TicketKept(
    val keptSince: Instant? = null,
    val offline: Boolean = false,
)

/** How the ticket was opened (MV-M6): what its bar says and which way out it offers. */
internal enum class TicketEntry {
    /** Right after paying: "Booking confirmation", and "My trips" (GAP-M2: the My trips tab, was "Trips" back to the tab's root). */
    Paid,

    /** A booking looked up later (a My trips row, a notification): "Booking details", and the trip's page. */
    Details,
}

/**
 * Where the ticket's buttons lead, all wired in `:composeApp`: [onBack] the bar's back button, [onDone] "My trips" after
 * paying, [onViewTrip] the trip's page (feature:trip-details), [onRateTrip] the review page (feature:reviews),
 * [onAnswerChoice] the choice when the date has too few bookings (ML-M1).
 */
internal class TicketCallbacks(
    val onBack: () -> Unit = {},
    val onDone: () -> Unit = {},
    val onViewTrip: (slug: String) -> Unit = {},
    val onRateTrip: (ref: String, title: String?) -> Unit = { _, _ -> },
    val onAnswerChoice: (ref: String) -> Unit = {},
)

@Composable
private fun Ticket(
    booking: BookingDto,
    boarding: BoardingCode,
    onRetryBoarding: () -> Unit,
    entry: TicketEntry,
    actions: TicketCallbacks,
    calendar: CalendarInserter,
    modifier: Modifier = Modifier,
    cancel: TicketCancel = TicketCancel(),
    kept: TicketKept = TicketKept(),
    pickup: TicketPickup = TicketPickup(),
    dateChange: TicketDateChange = TicketDateChange(),
    guides: TicketGuides = TicketGuides(),
    choice: TicketChoice? = null,
) {
    val ticket = booking.ticketState
    val scroll = rememberScrollState()
    // The way back is pinned over the page (user, 2026-12-18): the header keeps the page's name beside the button's
    // place, and once the page moves, the bar's surface and the name ease in over the header scrolling under it.
    Box(modifier.fillMaxSize()) {
        TicketPage(
            booking,
            ticket,
            boarding,
            onRetryBoarding,
            entry,
            actions,
            calendar,
            scroll,
            cancel,
            kept,
            pickup,
            dateChange,
            guides,
            choice,
        )
        val raised by remember(scroll) { derivedStateOf { scroll.value > 0 } }
        SeeroTopBar(
            props = SeeroTopBar.Props(onBack = actions.onBack, title = stringResource(entry.title)),
            surface = animateTopBarSurface(raised),
        )
    }
}

@Composable
private fun TicketPage(
    booking: BookingDto,
    ticket: TicketState,
    boarding: BoardingCode,
    onRetryBoarding: () -> Unit,
    entry: TicketEntry,
    actions: TicketCallbacks,
    calendar: CalendarInserter,
    scroll: ScrollState,
    cancel: TicketCancel,
    kept: TicketKept,
    pickup: TicketPickup,
    dateChange: TicketDateChange,
    guides: TicketGuides,
    choice: TicketChoice?,
) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        // The button itself is the pinned bar's, drawn over this place.
        TicketHeader(booking, ticket) { TicketBar(entry, onBack = null, onHero = true) }
        Column(
            modifier = Modifier.padding(horizontal = SeeroSpacing.gutter).padding(top = SeeroSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        ) {
            // MR-M1: just moved from here; said first, so the code under it is read as the new one.
            dateChange.movedTo?.let { MovedNotice(it) }
            // ML-M1: the date may not run and an answer is awaited; nothing on the page matters more until it is given.
            choice?.let { DateChoiceCard(it, booking.date, online = !kept.offline) }
            // First under the header: the thing the host scans, before anything else on the page.
            BoardingSection(ticket, boarding, onRetryBoarding)
            // MO-M1: the booking is the one kept on the phone; never passed off as live. MO-M3: offline, the banner says it.
            KeptLine(kept)
            booking.trip?.title?.let { title ->
                Text(text = title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            }
            TicketRows(booking)
            // Where to stand matters only while there is a bus to catch; the server sends it on every status.
            if (ticket in BUS_AHEAD) WhereToStand(booking)
            // MN-M1: what the booker asked the host, on every status (the server sends it as long as it is kept).
            booking.note?.takeIf { it.isNotBlank() }?.let { TicketHostNote(it) }
            TicketActions(booking, ticket, entry, actions, calendar, online = !kept.offline, pickup = pickup, dateChange = dateChange)
            // MGV-M1: after the date, under "Rate your trip"; never beside the cancel (one is before the date, one after).
            if (entry == TicketEntry.Details) GuideReportEntries(guides, online = !kept.offline)
            // Last, away from the ticket's own steps: a way back out of the booking, never the page's coral step.
            CancelEntry(cancel.offer, cancel.onCancel, online = !kept.offline)
        }
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/** "You're offline" with the line under it (MO-M3), else "Last updated" alone when the server could not be reached. */
@Composable
private fun KeptLine(kept: TicketKept) {
    if (kept.offline) {
        SeeroOfflineBanner(props = SeeroOfflineBanner.Props(lastUpdated = kept.keptSince))
    } else {
        kept.keptSince?.let { SeeroLastUpdated(props = SeeroLastUpdated.Props(at = it)) }
    }
}

/**
 * The ticket's boarding code (M5-M4): the QR on a confirmed booking (a placeholder while it is read, a line and "Try
 * again" if it could not be), else one line saying why there is none. Unknown statuses say nothing.
 */
@Composable
private fun BoardingSection(
    ticket: TicketState,
    boarding: BoardingCode,
    onRetry: () -> Unit,
) {
    when (boarding) {
        is BoardingCode.Shown -> BoardingCard(boarding)

        BoardingCode.Loading -> {
            // The card's room is kept while the code is read (the code, the reference line and the card's padding, as
            // in [BoardingCard]), so the rows under it do not jump when it lands.
            val refLine =
                with(LocalDensity.current) {
                    MaterialTheme.typography.titleMedium.lineHeight
                        .toDp()
                }
            SeeroSkeletonBlock(
                Modifier
                    .fillMaxWidth()
                    .wrapContentWidth()
                    .size(
                        width = SeeroSize.ticketQr + SeeroSpacing.xs * 2,
                        height = SeeroSize.ticketQr + SeeroSpacing.xs + refLine + SeeroSpacing.md,
                    ),
                SeeroSkeletonBlock.Props(SeeroTheme.shapes.extraLarge),
            )
        }

        BoardingCode.Unavailable -> BoardingLine(stringResource(Res.string.ticket_qr_unavailable))

        is BoardingCode.Failed ->
            Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                BoardingLine(stringResource(Res.string.ticket_qr_failed))
                // No icon, as the app's other "Try again" buttons (SeeroErrorView); a ticket icon would say something else.
                SecondaryButton(icon = null, text = stringResource(Res.string.action_retry), onClick = onRetry, tag = TICKET_QR_RETRY_TAG)
            }

        BoardingCode.None -> ticket.noCodeReason?.let { BoardingLine(stringResource(it)) }
    }
}

/**
 * The QR on a white card (in every theme: a camera reads dark on light), the reference under it left to right (a host
 * can type it in by hand), for a code before its day the day it boards (MO-M2), and, for a code kept on the phone, a
 * line saying it is shown offline.
 */
@Composable
private fun BoardingCard(shown: BoardingCode.Shown) {
    val x = SeeroTheme.colors
    val code = shown.code
    // Only a code to board with now: a look at next week's ticket must not flare the screen (MO-M2 review #4).
    if (shown.validOn == null) FullBrightnessWhileShown()
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Column(
            modifier =
                Modifier
                    .clip(SeeroTheme.shapes.extraLarge)
                    .background(x.qrGround)
                    .padding(SeeroSpacing.xs)
                    .padding(bottom = SeeroSpacing.md)
                    .testTag(TICKET_QR_TAG),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoardingQr(payload = code.qrPayload, description = stringResource(Res.string.ticket_qr_description, code.ref))
            Text(
                text = code.ref,
                style = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr),
                color = x.qrInk,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(TICKET_QR_REF_TAG),
            )
        }
        // Fetched ahead (MO-M2): a code before its day is the right one to keep, but boards nobody yet. Said, never implied.
        shown.validOn?.let { day ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag(TICKET_QR_VALID_ON_TAG),
            ) {
                Icon(
                    imageVector = SeeroIcons.EventUpcoming.outlined(),
                    // The line next to it says it.
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(SeeroSize.iconMedium),
                )
                Text(
                    text = stringResource(Res.string.ticket_qr_valid_on, SeeroFormat.date(day)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (shown.saved) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag(TICKET_QR_SAVED_TAG),
            ) {
                Icon(
                    // Refused for its version (MU-M1), the phone is online: no cloud-off there.
                    imageVector = if (shown.updateRequired) SeeroIcons.Smartphone.outlined() else SeeroIcons.CloudOff.outlined(),
                    // The line next to it says it.
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(SeeroSize.iconMedium),
                )
                Text(
                    text = stringResource(if (shown.updateRequired) Res.string.ticket_qr_saved_update else Res.string.ticket_qr_saved),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Why there is no code, in one short line under the header. */
@Composable
private fun BoardingLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().testTag(TICKET_QR_LINE_TAG),
    )
}

/**
 * The booking could not be read (no signal) but its code was kept on the phone: the bar, the code with its reference
 * and the offline line, and "Try again" for the whole ticket. Nothing else is kept, so nothing else is shown.
 */
@Composable
private fun OfflineTicket(
    shown: BoardingCode.Shown,
    entry: TicketEntry,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    offline: Boolean = false,
) {
    // The pinned bar above the scrolling part, so the way back stays while the code is scrolled (user, 2026-12-18); its
    // surface eases in once the code moves under it. The page's name is always shown: there is no header to collapse.
    val scroll = rememberScrollState()
    Column(modifier.fillMaxSize()) {
        val raised by remember(scroll) { derivedStateOf { scroll.value > 0 } }
        SeeroTopBar(
            props = SeeroTopBar.Props(onBack = onBack, title = stringResource(entry.title)),
            surface = animateTopBarSurface(raised),
            reveal = { 1f },
        )
        Column(Modifier.weight(1f).verticalScroll(scroll)) {
            Column(
                modifier = Modifier.padding(horizontal = SeeroSpacing.gutter).padding(top = SeeroSpacing.gutter),
                verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
            ) {
                // MO-M3: no booking to show, only the code kept; the banner says why at once.
                if (offline) SeeroOfflineBanner()
                BoardingCard(shown)
                // No icon, as the app's other "Try again" buttons (SeeroErrorView); a ticket icon would say something else.
                SecondaryButton(icon = null, text = stringResource(Res.string.action_retry), onClick = onRetry, tag = TICKET_QR_RETRY_TAG)
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

/** Why a booking that is not a confirmed ticket has no code; null where the header says enough (an unknown status). */
private val TicketState.noCodeReason: StringResource?
    get() =
        when (this) {
            TicketState.Completed -> Res.string.ticket_qr_none_completed
            TicketState.CalledOff -> Res.string.ticket_qr_none_called_off
            TicketState.Cancelled -> Res.string.ticket_qr_none_cancelled
            TicketState.Expired -> Res.string.ticket_qr_none_expired
            TicketState.Unpaid -> Res.string.ticket_qr_none_unpaid
            TicketState.Confirmed, TicketState.Unknown -> null
        }

/**
 * The gradient header (`160deg`, the theme's hero stops, a 30dp bottom radius), its content centred (the user,
 * 2026-11-12): the celebration or the status's icon, the overline, the reference and one line under it. It runs under
 * the status bar, its content below it.
 */
@Composable
private fun TicketHeader(
    booking: BookingDto,
    ticket: TicketState,
    bar: @Composable () -> Unit,
) {
    val x = SeeroTheme.colors
    val arabic = SeeroTheme.locale.isArabic
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.header)
                .heroBackground()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = SeeroSpacing.gutter)
                .padding(top = SeeroSpacing.sm, bottom = SeeroSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        bar()
        if (ticket == TicketState.Confirmed) {
            // The booked moment, drawn in once (MV-M5). Decorative: the overline under it says it.
            SeeroLottie(
                modifier = Modifier.width(SeeroSize.lottieCelebration),
                props = SeeroLottie.Props(SeeroLottie.Animation.BookingConfirmed),
            )
        } else {
            StatusDisc(ticket)
        }
        Text(
            text = stringResource(ticket.overline).overlineCase(arabic),
            style = SeeroTheme.type.overline,
            color = x.onHero,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        // The one thing the traveller is asked to keep: the largest thing on screen, left to right in Arabic too (the
        // handoff's `dir="ltr"`), shrunk only if a long reference would not fit one line.
        BasicText(
            text = booking.ref,
            style = SeeroTheme.type.display.copy(textAlign = TextAlign.Center, textDirection = TextDirection.Ltr),
            color = { x.onHero },
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(maxFontSize = SeeroTheme.type.display.fontSize),
            modifier = Modifier.fillMaxWidth().testTag(TICKET_REF_TAG),
        )
        ticketNote(booking, ticket)?.let { note ->
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium,
                // Full white, not the handoff's translucent white: it is the instruction needed at the bus (MV-M5 review #1).
                color = x.onHero,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(TICKET_NOTE_TAG),
            )
        }
    }
}

/** The handoff's gradient and the soft disc in its top end corner, drawn behind the content (sizes from the width). */
@Composable
private fun Modifier.heroBackground(): Modifier {
    val x = SeeroTheme.colors
    val start = x.heroStart
    val mid = x.heroMid
    val end = x.heroEnd
    val bubble = x.onHero.copy(alpha = HERO_BUBBLE_ALPHA)
    return drawWithCache {
        // CSS `linear-gradient(160deg, …)`: the line runs at 160° clockwise from "up", long enough that both corners
        // on it get the end colours. Not mirrored in RTL, as in the prototype.
        val radians = GRADIENT_ANGLE_DEGREES * PI / HALF_TURN_DEGREES
        val dx = sin(radians).toFloat()
        val dy = -cos(radians).toFloat()
        val half = (abs(size.width * dx) + abs(size.height * dy)) / 2
        val center = Offset(size.width / 2, size.height / 2)
        val brush =
            Brush.linearGradient(
                0f to start,
                GRADIENT_MID_STOP to mid,
                1f to end,
                start = center - Offset(dx * half, dy * half),
                end = center + Offset(dx * half, dy * half),
            )
        val radius = size.width * BUBBLE_RADIUS_SHARE
        val inset = size.width * BUBBLE_CENTER_INSET_SHARE
        val bubbleCenter =
            Offset(
                if (layoutDirection == LayoutDirection.Rtl) inset else size.width - inset,
                size.width * BUBBLE_CENTER_TOP_SHARE,
            )
        onDrawBehind {
            drawRect(brush)
            drawCircle(bubble, radius, bubbleCenter)
        }
    }
}

/** Instead of the celebration, for a booking that is not (or no longer) a ticket for a bus ahead: a still icon. */
@Composable
private fun StatusDisc(ticket: TicketState) {
    val x = SeeroTheme.colors
    Box(
        modifier = Modifier.size(SeeroSize.stateDisc).clip(SeeroTheme.shapes.full).background(x.onHero),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = ticket.icon.filled(),
            // Decorative: the overline next to it says the status.
            contentDescription = null,
            tint = x.heroStart,
            modifier = Modifier.size(SeeroSize.iconState),
        )
    }
}

/** The ticket's rows, each only when the server sent its value. */
@Composable
private fun TicketRows(booking: BookingDto) {
    val arabic = SeeroTheme.locale.isArabic
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        TicketRow(SeeroIcons.Event, stringResource(Res.string.ticket_row_date), SeeroFormat.date(booking.date))
        // MK-M1: where this booking boards and the bus's time there that day; else the trip's departure as before.
        val pickup = booking.pickup
        if (pickup != null) {
            pickupValue(booking, pickup)?.let {
                TicketRow(SeeroIcons.DirectionsBus, stringResource(Res.string.ticket_row_pickup), it, valueTag = TICKET_PICKUP_TAG)
            }
        } else {
            departureValue(booking)?.let { TicketRow(SeeroIcons.DirectionsBus, stringResource(Res.string.ticket_row_departure), it) }
        }
        booking.returnTime?.takeIf { it.isNotBlank() }?.let { time ->
            val clock = SeeroFormat.ltr(time)
            // A multi-day trip comes back on a later day: say which.
            val value =
                booking.laterReturnDate?.let { stringResource(Res.string.ticket_value_comma, SeeroFormat.date(it), clock) } ?: clock
            TicketRow(SeeroIcons.Schedule, stringResource(Res.string.ticket_row_return), value)
        }
        TicketRow(
            SeeroIcons.Groups,
            stringResource(Res.string.ticket_row_party),
            pluralStringResource(Res.plurals.booking_party_count, booking.partySize, booking.partySize),
        )
        MoneyRow(booking, arabic)
        // MPC-M1: the receipt's discount line, "SUMMER25 · −90 EGP" ("SUMMER25 · خصم 90 ج.م"); kept with the booking, so offline too.
        booking.promo?.let { promo ->
            TicketRow(
                icon = SeeroIcons.Sell,
                key = stringResource(Res.string.ticket_row_promo),
                value =
                    stringResource(
                        Res.string.ticket_promo_value,
                        SeeroFormat.ltr(promo.code),
                        SeeroFormat.money(promo.discount.amount, promo.discount.amountPiastres, promo.discount.currencyCode, arabic),
                    ),
                valueTag = TICKET_PROMO_TAG,
            )
        }
        // Cancelled (M6-B10's `cancellation`): what the cancellation gives back and where that money is.
        booking.cancellation?.let { RefundRow(it, arabic) }
        booking.host?.let { host ->
            val phone = host.phone?.takeIf { it.isNotBlank() }
            val name = host.name?.takeIf { it.isNotBlank() }
            // The phone on its own line, one left-to-right unit that shrinks rather than breaks mid-number (review #11).
            if (name != null || phone != null) TicketRow(SeeroIcons.Person, stringResource(Res.string.ticket_row_host), name, phone = phone)
        }
    }
}

/**
 * "06:30 — Nasr City, City Stars" (MK-M1): the bus's time at the booking's pickup on its date, with the next day's date
 * beside it past midnight, then the place.
 */
@Composable
private fun pickupValue(
    booking: BookingDto,
    pickup: PickupDto,
): String? {
    val choice = pickup.choice()
    val time = pickupTimeText(choice, booking.date)
    val place = pickupPlaceText(choice)
    return when {
        time != null && place != null -> stringResource(Res.string.ticket_value_dash, time, place)
        else -> time ?: place
    }
}

/** "05:00 — Cairo, Abdel Moneim Riad": the time (left to right), then the place; either alone if the other is missing. */
@Composable
private fun departureValue(booking: BookingDto): String? {
    val departure = booking.departure ?: return null
    val time = departure.timeLocal?.takeIf { it.isNotBlank() }?.let(SeeroFormat::ltr)
    val place = departurePlace(departure)
    return when {
        time != null && place != null -> stringResource(Res.string.ticket_value_dash, time, place)
        else -> time ?: place
    }
}

/**
 * The money row: "Paid  900 EGP · Vodafone Cash" (with the Test badge for test cash, MV-M4), "To pay the host" on a
 * host's own unpaid booking, else "Total". "Paid" says what was paid in the app (`Booking.paid`, MV-B3: the same as the
 * total today, and kept after a refund); a paid booking without it (a host's own booking paid to the host, an older
 * server) says the server's total. The app adds nothing up either way.
 */
@Composable
private fun MoneyRow(
    booking: BookingDto,
    arabic: Boolean,
) {
    val payment = booking.ticketPayment
    val money = booking.paid?.takeIf { payment == TicketPayment.Paid } ?: booking.total
    val amount = SeeroFormat.money(money.amount, money.amountPiastres, money.currencyCode, arabic)
    val method = PaymentMethod.of(booking.method)
    val key =
        when (payment) {
            TicketPayment.Paid -> Res.string.ticket_row_paid
            TicketPayment.OwedToHost -> Res.string.ticket_row_owed_to_host
            TicketPayment.Unpaid -> Res.string.booking_total
        }
    val value =
        if (payment == TicketPayment.Paid && method != null) {
            stringResource(Res.string.ticket_value_dot, amount, stringResource(method.paidName))
        } else {
            amount
        }
    TicketRow(
        icon = SeeroIcons.Payments,
        key = stringResource(key),
        value = value,
        valueTag = TICKET_MONEY_TAG,
        // A test booking says so where it is shown: no money moved for it.
        badge = if (method == PaymentMethod.TestCash) stringResource(Res.string.booking_method_test_badge) else null,
    )
}

/** "Refund  900 EGP" and under it where the money is (`refundStatus`, `expectedBy`), all as the server sends them. */
@Composable
private fun RefundRow(
    cancellation: BookingCancellationDto,
    arabic: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        TicketRow(
            icon = SeeroIcons.Payments,
            key = stringResource(Res.string.ticket_row_refund),
            value =
                SeeroFormat.money(
                    cancellation.refund.amount,
                    cancellation.refund.amountPiastres,
                    cancellation.refund.currencyCode,
                    arabic,
                ),
            valueTag = TICKET_REFUND_TAG,
        )
        Text(
            text = refundStatusLine(cancellation),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = SeeroSpacing.md).testTag(TICKET_REFUND_STATUS_TAG),
        )
    }
}

/**
 * One row: the icon in its disc, the key as an overline, the value bold at the end. The handoff draws the rows on
 * `surfaceLow` over a white page; the app's page has been that off-white since M4-M12, so the rows are `surface`
 * (as cards on the page are) and the icon discs take `surfaceLow`, keeping the handoff's two steps apart.
 */
@Composable
private fun TicketRow(
    icon: SeeroIcons,
    key: String,
    value: String?,
    valueTag: String? = null,
    badge: String? = null,
    phone: String? = null,
) {
    val x = SeeroTheme.colors
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = SeeroSpacing.md, vertical = SeeroSpacing.md),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        ) {
            Box(
                modifier = Modifier.size(SeeroSize.listDisc).clip(SeeroTheme.shapes.full).background(x.surfaceLow),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon.outlined(),
                    // The key next to it says what the row is.
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(SeeroSize.iconMedium),
                )
            }
            Text(
                text = key.overlineCase(SeeroTheme.locale.isArabic),
                style = SeeroTheme.type.overline,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // The value takes the rest of the row and sits at its end (the handoff's `margin-inline-start: auto`).
            Text(
                text = value.orEmpty(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f).then(if (valueTag != null) Modifier.testTag(valueTag) else Modifier),
            )
            badge?.let { SeeroBadge(props = SeeroBadge.Props(it, SeeroBadge.Tone.Quaternary)) }
        }
        // Under the row, the card's whole width: a long number fits there at any font size (review #11).
        phone?.let { PhoneValue(it) }
    }
}

/**
 * A phone number as one unit on its own line at the card's end: left to right in Arabic too (isolated, so the line's
 * end is still the reading direction's), its type stepping down to the theme's small label size if a large font would
 * not fit it on the card's whole width, so it never breaks in the middle of the number.
 */
@Composable
private fun PhoneValue(phone: String) {
    val color = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelLarge
    BasicText(
        text = SeeroFormat.ltr(phone),
        style = style.copy(textAlign = TextAlign.End),
        color = { color },
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = MaterialTheme.typography.labelSmall.fontSize, maxFontSize = style.fontSize),
        modifier = Modifier.fillMaxWidth().testTag(TICKET_HOST_PHONE_TAG),
    )
}

/** "Cairo, Abdel Moneim Riad": the departure point's city and place, either alone if the other is missing. */
@Composable
private fun departurePlace(departure: BookingDeparturePlaceDto): String? {
    val placeName = departure.placeName?.takeIf { it.isNotBlank() }
    val city = departure.city?.takeIf { it.isNotBlank() }
    return when {
        city != null && placeName != null -> stringResource(Res.string.ticket_value_comma, city, placeName)
        else -> placeName ?: city
    }
}

/**
 * The gold "Where to stand" panel (GAP-M2): first the place this booking boards at, its pickup (MK-B1), else the trip's
 * departure point; then the host's meeting instructions when they wrote some (`departure.whereToStand`, the trip's own
 * text: the contract has no notes per pickup). The pickup's time is in its row above, so it is not repeated. Nothing
 * when there is neither a place nor instructions.
 */
@Composable
private fun WhereToStand(booking: BookingDto) {
    val place = booking.pickup?.let { pickupPlaceText(it.choice()) } ?: booking.departure?.let { departurePlace(it) }
    val instructions = booking.departure?.whereToStand?.takeIf { it.isNotBlank() }
    if (place == null && instructions == null) return
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.extraLarge)
                .background(scheme.secondaryContainer)
                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.lg)
                .semantics(mergeDescendants = true) {}
                .testTag(TICKET_WHERE_TO_STAND_TAG),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Icon(
            imageVector = SeeroIcons.PinDrop.filled(),
            contentDescription = null,
            tint = SeeroTheme.colors.secondaryDim,
            modifier = Modifier.size(SeeroSize.iconLarge),
        )
        Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                text = stringResource(Res.string.ticket_where_to_stand),
                style = MaterialTheme.typography.titleSmall,
                color = scheme.onSecondaryContainer,
            )
            place?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelLarge,
                    color = scheme.onSecondaryContainer,
                    modifier = Modifier.testTag(TICKET_WHERE_TO_STAND_PLACE_TAG),
                )
            }
            instructions?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSecondaryContainer) }
        }
    }
}

/**
 * "Your note to the host" (MN-M1): the booker's own words, as the server keeps them, line breaks and all. Read only:
 * a note cannot be changed once paid (the host's WhatsApp is there for anything else). An English note in the Arabic
 * app (or the other way round) reads in its own direction.
 */
@Composable
private fun TicketHostNote(note: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(scheme.surface)
                .padding(SeeroSpacing.md)
                .semantics(mergeDescendants = true) {}
                .testTag(TICKET_HOST_NOTE_TAG),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Box(
            modifier = Modifier.size(SeeroSize.listDisc).clip(SeeroTheme.shapes.full).background(SeeroTheme.colors.surfaceLow),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = SeeroIcons.StickyNote.outlined(),
                contentDescription = null,
                tint = scheme.primary,
                modifier = Modifier.size(SeeroSize.iconMedium),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                text = stringResource(Res.string.ticket_note_title).overlineCase(SeeroTheme.locale.isArabic),
                style = SeeroTheme.type.overline,
                color = scheme.onSurfaceVariant,
            )
            Text(
                text = note,
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                color = scheme.onSurface,
            )
        }
    }
}

/**
 * The host's WhatsApp (coral: the one step forward here) when the server sent the link; "Add Sat 10 Oct to calendar"
 * when it sent the event (HANDOFF §6's second action, on `primaryContainer`), "Join the trip group" before it when the
 * server sent the host's group link (MW2-M1); then after paying the way back to the
 * trips, or on a booking's details "Rate your trip" (when it may be rated) and the trip's page; and on a confirmed
 * ticket the note to take a screenshot.
 */
@Composable
private fun TicketActions(
    booking: BookingDto,
    ticket: TicketState,
    entry: TicketEntry,
    actions: TicketCallbacks,
    calendar: CalendarInserter,
    online: Boolean = true,
    pickup: TicketPickup = TicketPickup(),
    dateChange: TicketDateChange = TicketDateChange(),
) {
    Column(
        modifier = Modifier.padding(vertical = SeeroSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        val host = booking.host
        val whatsapp = host?.whatsappUrl?.takeIf { it.isNotBlank() }
        if (whatsapp != null) {
            val uriHandler = LocalUriHandler.current
            val name = host.name?.takeIf { it.isNotBlank() }
            // A short one-line label in the other buttons' size (user 2026-11-17); the full sentence, with the host's name,
            // is what a screen reader says.
            SeeroPrimaryButton(
                text = stringResource(Res.string.ticket_whatsapp_short),
                contentDescription =
                    if (name != null) {
                        stringResource(Res.string.ticket_whatsapp_host, name)
                    } else {
                        stringResource(Res.string.ticket_whatsapp_host_unnamed)
                    },
                textStyle = MaterialTheme.typography.titleSmall,
                onClick = { uriHandler.openUri(whatsapp) },
                leadingIcon = SeeroIcons.Chat.outlined(),
                modifier = Modifier.fillMaxWidth().testTag(TICKET_WHATSAPP_TAG),
            )
        }
        // MW2-M1: the host's WhatsApp group of the date. The https link opens WhatsApp where it is installed and the
        // browser otherwise (the OS decides); on a confirmed ticket only, since a booking kept offline may be stale. Not
        // coral (the host's WhatsApp is the page's one coral step), and offline too: only another app is opened.
        val group = booking.groupLink?.takeIf { it.isNotBlank() && ticket == TicketState.Confirmed }
        if (group != null) {
            val uriHandler = LocalUriHandler.current
            SecondaryButton(
                icon = SeeroIcons.Groups,
                text = stringResource(Res.string.ticket_join_group),
                // A phone with nothing to open a web link would throw: then the tap does nothing, as for the host's phone.
                onClick = { runCatching { uriHandler.openUri(group) } },
                tag = TICKET_JOIN_GROUP_TAG,
            )
        }
        val event = remember(booking.calendar) { booking.calendar?.toEvent() }
        if (event != null) {
            SecondaryButton(
                icon = SeeroIcons.Event,
                text = stringResource(Res.string.ticket_add_to_calendar, SeeroFormat.date(booking.date)),
                onClick = { calendar.add(event) },
                tag = TICKET_CALENDAR_TAG,
            )
        }
        // MO-M3: the way to where the bus leaves, from the booking as kept (offline too: only the maps app is opened).
        val point = remember(booking.departure, booking.pickup) { booking.meetingPoint() }
        if (point != null && ticket in BUS_AHEAD) {
            val directions = rememberDirectionsOpener()
            SecondaryButton(
                icon = SeeroIcons.Map,
                text = stringResource(Res.string.ticket_directions),
                onClick = { directions.open(point) },
                tag = TICKET_DIRECTIONS_TAG,
            )
        }
        ChangePickupEntry(pickup, entry, online)
        ChangeDateEntry(dateChange, entry, online)
        when (entry) {
            TicketEntry.Paid -> SecondaryButton(SeeroIcons.Sailing, stringResource(Res.string.mytrips_title), actions.onDone)
            TicketEntry.Details -> {
                if (booking.rateable) {
                    SecondaryButton(
                        icon = SeeroIcons.RateReview,
                        text = stringResource(Res.string.mytrips_rate_trip),
                        onClick = { actions.onRateTrip(booking.ref, booking.trip?.title) },
                        tag = TICKET_RATE_TAG,
                        enabled = online,
                    )
                    // Offline (MO-M3): a review needs the server; disabled, never queued, and why.
                    if (!online) SeeroNeedsConnection()
                }
                // The trip's page needs its slug; a booking served without one simply has no way there.
                booking.trip?.slug?.takeIf { it.isNotBlank() }?.let { slug ->
                    SecondaryButton(
                        icon = SeeroIcons.Sailing,
                        text = stringResource(Res.string.ticket_view_trip),
                        onClick = { actions.onViewTrip(slug) },
                        tag = TICKET_VIEW_TRIP_TAG,
                    )
                }
            }
        }
        if (ticket == TicketState.Confirmed) {
            Text(
                text = stringResource(Res.string.ticket_screenshot_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** MK-M1: another of the trip's pickups, until the date's cutoff; offline disabled and saying why, never queued. */
@Composable
private fun ChangePickupEntry(
    pickup: TicketPickup,
    entry: TicketEntry,
    online: Boolean,
) {
    // On a booking's details only: right after paying the page is the confirmation.
    if (!pickup.offered || entry != TicketEntry.Details) return
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        SecondaryButton(
            icon = SeeroIcons.PinDrop,
            text = stringResource(Res.string.ticket_change_pickup),
            onClick = pickup.onChange,
            tag = TICKET_CHANGE_PICKUP_TAG,
            enabled = online,
        )
        if (!online) SeeroNeedsConnection()
    }
}

/**
 * MR-M1: "Change date" while the server says the booking may move; offline disabled and saying why, never queued. When it
 * may not, one line says why instead (the cutoff passed, the moves used up, the price changed, no date with room).
 */
@Composable
private fun ChangeDateEntry(
    dateChange: TicketDateChange,
    entry: TicketEntry,
    online: Boolean,
) {
    // On a booking's details only: right after paying the page is the confirmation.
    if (entry != TicketEntry.Details) return
    when (val offer = dateChange.offer) {
        is DateChangeOffer.Open ->
            Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
                SecondaryButton(
                    icon = SeeroIcons.CalendarMonth,
                    text = stringResource(Res.string.ticket_change_date),
                    onClick = dateChange.onChange,
                    tag = TICKET_CHANGE_DATE_TAG,
                    enabled = online,
                )
                if (!online) SeeroNeedsConnection()
            }
        DateChangeOffer.NoDates -> DateChangeLine(stringResource(Res.string.ticket_change_date_no_dates))
        is DateChangeOffer.Blocked -> DateChangeLine(dateBlockText(offer.reason))
        DateChangeOffer.None -> Unit
    }
}

@Composable
private fun DateChangeLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().testTag(TICKET_CHANGE_DATE_LINE_TAG),
    )
}

/** MR-M1: "Moved to Sat 17 Oct. This is your new ticket", on `primaryContainer` (news, not a failure), announced as it shows. */
@Composable
private fun MovedNotice(date: LocalDate) {
    Text(
        text = stringResource(Res.string.ticket_moved_to, SeeroFormat.date(date)),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(SeeroSpacing.md)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag(TICKET_MOVED_TAG),
    )
}

/**
 * A way on from the ticket (back to the trips, the trip's page, the review page) on `primaryContainer` (the handoff's
 * second action's look): never coral, so the WhatsApp button stays the screen's one coral action.
 */
@Composable
private fun SecondaryButton(
    icon: SeeroIcons?,
    text: String,
    onClick: () -> Unit,
    tag: String? = null,
    enabled: Boolean = true,
) {
    val scheme = MaterialTheme.colorScheme
    // Disabled (MO-M3, offline): greyed as the app's other disabled controls, not tappable.
    val ink = if (enabled) scheme.primary else SeeroTheme.colors.onSurfaceDisabled
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SeeroSize.touchTarget)
                .clip(SeeroTheme.shapes.full)
                .background(if (enabled) scheme.primaryContainer else SeeroTheme.colors.surfaceLowest)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                .padding(horizontal = SeeroSpacing.xl, vertical = SeeroSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon.outlined(),
                contentDescription = null,
                tint = ink,
                modifier = Modifier.size(SeeroSize.iconMedium),
            )
        }
        Text(text = text, style = MaterialTheme.typography.titleSmall, color = ink)
    }
}

/**
 * The ticket's bar (MV-M6): the round back button and what the page is, "Booking confirmation" after paying or
 * "Booking details" from My trips. On the teal header ([onHero]) its title is white; on the page's ground (the error
 * view, which has no header) it is the ground's text colour. The title is the page's heading for screen readers.
 */
@Composable
private fun TicketBar(
    entry: TicketEntry,
    onBack: (() -> Unit)?,
    onHero: Boolean,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = SeeroSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        if (onBack != null) {
            SeeroBackButton(modifier = Modifier.testTag(TICKET_BACK_TAG), props = SeeroBackButton.Props(onClick = onBack))
        } else {
            // The pinned bar's button is drawn over this place (the loaded ticket): the name keeps its place beside it.
            Spacer(Modifier.size(SeeroSpacing.minTouch))
        }
        Text(
            text = stringResource(entry.title),
            style = MaterialTheme.typography.titleMedium,
            color = if (onHero) SeeroTheme.colors.onHero else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
    }
}

private val TicketEntry.title: StringResource
    get() =
        when (this) {
            TicketEntry.Paid -> Res.string.ticket_title_confirmation
            TicketEntry.Details -> Res.string.ticket_title_details
        }

/**
 * While the booking is read (M3-M14): the header's ground with the reference's place shimmering, then the rows'
 * places. The status is not known yet, so no header text is drawn. The bar (MV-M6) sits outside the skeleton's
 * region: [SeeroSkeleton] clears the semantics inside it, and the back button must stay reachable by screen readers.
 */
@Composable
private fun TicketSkeleton(
    entry: TicketEntry,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.gutter)) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(SeeroTheme.shapes.header)
                    .heroBackground()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = SeeroSpacing.gutter)
                    .padding(top = SeeroSpacing.sm, bottom = SeeroSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        ) {
            // The bar is drawn as it will be: the way back works while the booking is read.
            TicketBar(entry, onBack, onHero = true)
            // The one "Loading" for screen readers; the row places below carry no semantics of their own.
            SeeroSkeleton(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SeeroSkeletonBlock(Modifier.size(SeeroSize.stateDisc), SeeroSkeletonBlock.Props(SeeroTheme.shapes.full))
                SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_OVERLINE_WIDTH))
                SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_REF_WIDTH))
            }
        }
        Column(
            modifier = Modifier.padding(horizontal = SeeroSpacing.gutter),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        ) {
            repeat(SKELETON_ROWS) {
                // About a loaded row's height (its disc plus padding), so the rows do not jump in.
                SeeroSkeletonBlock(Modifier.fillMaxWidth().height(SeeroSize.formField), SeeroSkeletonBlock.Props(SeeroTheme.shapes.large))
            }
        }
    }
}

/** The line under the reference: "show this screen to the host" on a ticket, else what became of the booking. */
@Composable
private fun ticketNote(
    booking: BookingDto,
    ticket: TicketState,
): String? =
    when (ticket) {
        TicketState.Confirmed ->
            booking.host
                ?.name
                ?.takeIf { it.isNotBlank() }
                ?.let { stringResource(Res.string.ticket_show_host, it) }
                ?: stringResource(Res.string.ticket_show_host_unnamed)
        TicketState.Completed -> stringResource(Res.string.ticket_note_completed)
        TicketState.CalledOff -> stringResource(Res.string.ticket_note_called_off)
        // The traveller's own cancel says so (M6-B10's `initiator`); staff's, or any other, the general line.
        TicketState.Cancelled ->
            if (booking.cancellation?.initiator == INITIATOR_CUSTOMER) {
                stringResource(Res.string.ticket_note_cancelled_by_you)
            } else {
                stringResource(Res.string.ticket_note_cancelled)
            }
        TicketState.Expired -> stringResource(Res.string.ticket_note_expired)
        TicketState.Unpaid -> stringResource(Res.string.ticket_note_unpaid)
        TicketState.Unknown -> null
    }

private val TicketState.overline: StringResource
    get() =
        when (this) {
            TicketState.Confirmed -> Res.string.ticket_overline_confirmed
            TicketState.Completed -> Res.string.ticket_overline_completed
            TicketState.CalledOff -> Res.string.ticket_overline_called_off
            TicketState.Cancelled -> Res.string.ticket_overline_cancelled
            TicketState.Expired -> Res.string.ticket_overline_expired
            TicketState.Unpaid -> Res.string.ticket_overline_unpaid
            TicketState.Unknown -> Res.string.ticket_overline_unknown
        }

private val TicketState.icon: SeeroIcons
    get() =
        when (this) {
            TicketState.Confirmed, TicketState.Completed -> SeeroIcons.CheckCircle
            TicketState.CalledOff, TicketState.Cancelled -> SeeroIcons.EventBusy
            TicketState.Expired -> SeeroIcons.HourglassTop
            TicketState.Unpaid -> SeeroIcons.Timer
            TicketState.Unknown -> SeeroIcons.ConfirmationNumber
        }

/** The method's name on a paid booking: "Vodafone Cash / Card / Test cash". */
private val PaymentMethod.paidName: StringResource
    get() =
        when (this) {
            PaymentMethod.VodafoneCash -> Res.string.booking_method_vf
            PaymentMethod.Card -> Res.string.booking_method_card
            PaymentMethod.TestCash -> Res.string.booking_method_test_cash
        }

/** A bus still to catch: where to stand is worth showing. */
private val BUS_AHEAD = setOf(TicketState.Confirmed, TicketState.Unpaid)

/** For tests: the reference, the line under it, the money row's value and the WhatsApp button. */
internal const val TICKET_REF_TAG = "ticket_ref"
internal const val TICKET_NOTE_TAG = "ticket_note"
internal const val TICKET_MONEY_TAG = "ticket_money"
internal const val TICKET_PROMO_TAG = "ticket_promo"
internal const val TICKET_WHATSAPP_TAG = "ticket_whatsapp"

/** For tests (M6-M1 review #11): the host's phone, kept whole. */
internal const val TICKET_HOST_PHONE_TAG = "ticket_host_phone"

/** For tests (MV-M6): the bar's back button, the details' "View trip" and "Rate your trip". */
internal const val TICKET_BACK_TAG = SEERO_TOP_BAR_BACK_TAG
internal const val TICKET_VIEW_TRIP_TAG = "ticket_view_trip"
internal const val TICKET_RATE_TAG = "ticket_rate"

/** For tests (MW2-M1): "Join the trip group". */
internal const val TICKET_JOIN_GROUP_TAG = "ticket_join_group"

/** For tests (MV-M13): "Add to calendar". */
internal const val TICKET_CALENDAR_TAG = "ticket_calendar"

/** For tests (MN-M1): "Your note to the host". */
internal const val TICKET_HOST_NOTE_TAG = "ticket_host_note"

/** For tests (GAP-M2): the "Where to stand" panel and its place line. */
internal const val TICKET_WHERE_TO_STAND_TAG = "ticket_where_to_stand"
internal const val TICKET_WHERE_TO_STAND_PLACE_TAG = "ticket_where_to_stand_place"

/** For tests (MK-M1): the pickup row's value and "Change pickup". */
internal const val TICKET_PICKUP_TAG = "ticket_pickup"
internal const val TICKET_CHANGE_PICKUP_TAG = "ticket_change_pickup"

/** For tests (MR-M1): "Change date", the line saying why it cannot, and the "moved" notice. */
internal const val TICKET_CHANGE_DATE_TAG = "ticket_change_date"
internal const val TICKET_CHANGE_DATE_LINE_TAG = "ticket_change_date_line"
internal const val TICKET_MOVED_TAG = "ticket_moved"

/** For tests (MO-M3): "Directions to the meeting point". */
internal const val TICKET_DIRECTIONS_TAG = "ticket_directions"

/** For tests (M5-M4): the QR card, the reference under the code, the offline line, the why-line and "Try again". */
internal const val TICKET_QR_TAG = "ticket_qr"
internal const val TICKET_QR_REF_TAG = "ticket_qr_ref"
internal const val TICKET_QR_SAVED_TAG = "ticket_qr_saved"
internal const val TICKET_QR_VALID_ON_TAG = "ticket_qr_valid_on"
internal const val TICKET_QR_LINE_TAG = "ticket_qr_line"
internal const val TICKET_QR_RETRY_TAG = "ticket_qr_retry"

// The handoff's `linear-gradient(160deg, primary, teal-50 60%, teal-60)`.
private const val GRADIENT_ANGLE_DEGREES = 160.0
private const val HALF_TURN_DEGREES = 180.0
private const val GRADIENT_MID_STOP = .6f

// The handoff's 200px disc, 60px above and 40px past the header's top end corner, as shares of a 390px-wide header,
// so it scales with the screen. White at 4%, not the handoff's 12%: on a wide screen it reaches the overline, and at
// 4% white text over it still reads 4.6:1 or better in every theme (see SeeroExtendedColors.heroStart; MV-M5 review #1).
private const val HERO_BUBBLE_ALPHA = .04f
private const val BUBBLE_RADIUS_SHARE = .256f
private const val BUBBLE_CENTER_INSET_SHARE = .154f
private const val BUBBLE_CENTER_TOP_SHARE = .103f

// The skeleton: the overline's and the reference's widths as shares of the header, and how many rows it draws.
private const val SKELETON_OVERLINE_WIDTH = .4f
private const val SKELETON_REF_WIDTH = .7f
private const val SKELETON_ROWS = 5
