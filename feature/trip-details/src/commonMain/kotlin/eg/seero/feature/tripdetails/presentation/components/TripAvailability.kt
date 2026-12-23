package eg.seero.feature.tripdetails.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import eg.seero.core.catalog.presentation.components.SectionTitle
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.designsystem.theme.seeroShimmer
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.departure_back_on
import eg.seero.core.localization.generated.resources.departure_cancelled
import eg.seero.core.localization.generated.resources.departure_closed
import eg.seero.core.localization.generated.resources.departure_seats_left
import eg.seero.core.localization.generated.resources.departure_sold_out
import eg.seero.core.localization.generated.resources.departures_pick_a_date
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.generated.resources.seat_count
import eg.seero.core.localization.generated.resources.trip_bar_per_person
import eg.seero.core.localization.generated.resources.trip_cta_choose_date
import eg.seero.core.localization.generated.resources.trip_cta_continue
import eg.seero.core.localization.generated.resources.trip_cta_no_dates
import eg.seero.core.localization.generated.resources.trip_cta_sold_out
import eg.seero.core.localization.generated.resources.trip_dates_empty
import eg.seero.core.localization.generated.resources.trip_policy_cancellation_days
import eg.seero.core.localization.generated.resources.trip_policy_cancellation_hours
import eg.seero.core.localization.generated.resources.trip_policy_cancellation_none
import eg.seero.core.localization.generated.resources.trip_policy_units
import eg.seero.core.localization.generated.resources.trip_sold_out_alternative
import eg.seero.core.localization.generated.resources.trip_sold_out_alternative_same_price
import eg.seero.core.localization.generated.resources.trip_sold_out_body
import eg.seero.core.localization.generated.resources.trip_sold_out_title
import eg.seero.core.localization.generated.resources.waitlist_tag
import eg.seero.core.network.MoneyDto
import eg.seero.feature.tripdetails.model.DepartureDto
import eg.seero.feature.tripdetails.model.PolicyDto
import eg.seero.feature.tripdetails.model.laterReturnDate
import eg.seero.feature.tripdetails.presentation.CancellationWindow
import eg.seero.feature.tripdetails.presentation.DateAvailability
import eg.seero.feature.tripdetails.presentation.TripCta
import eg.seero.feature.tripdetails.presentation.WaitlistOutcome
import eg.seero.feature.tripdetails.presentation.availability
import eg.seero.feature.tripdetails.presentation.cancellationWindow
import eg.seero.feature.tripdetails.presentation.isSelectable
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Availability (item 10): a `primaryContainer` band with a row of date cards, the sold-out notice
 * with its waiting list when a full date is picked, what a refused join turned out to mean, and the
 * policy in small print.
 */
@Composable
internal fun TripAvailability(
    departures: List<DepartureDto>,
    loading: Boolean,
    selected: DepartureDto?,
    alternative: DepartureDto?,
    policy: PolicyDto?,
    waitlist: WaitlistPanelState,
    waitlistOutcome: WaitlistOutcome?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    joinedIds: Set<String> = emptySet(),
    seatsLoading: Boolean = false,
    policyPending: Boolean = false,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(vertical = SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        val gutter = Modifier.padding(horizontal = SeeroSpacing.gutter)
        SectionTitle(stringResource(Res.string.departures_pick_a_date), gutter)
        when {
            // The loaded row itself, with cards of a loaded card's height (MV-M7): the band keeps its size when the dates
            // land. A lazy row, as the loaded one, so the cards past the screen's edge run off it at their own width
            // instead of being squeezed (and their lines wrapped) to fit.
            loading ->
                LazyRow(
                    modifier = Modifier.testTag(TRIP_DATE_ROW_TAG),
                    contentPadding = PaddingValues(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                    userScrollEnabled = false,
                ) {
                    items(SKELETON_CARDS, contentType = { CONTENT_DATE_CARD_SKELETON }) { DateCardSkeleton() }
                }

            departures.isEmpty() ->
                Text(
                    text = stringResource(Res.string.trip_dates_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = SeeroTheme.colors.onSurfaceSecondary,
                    modifier = gutter,
                )

            else ->
                LazyRow(
                    modifier = Modifier.testTag(TRIP_DATE_ROW_TAG),
                    contentPadding = PaddingValues(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                ) {
                    items(departures, key = { it.id }, contentType = { CONTENT_DATE_CARD }) { departure ->
                        DateCard(
                            departure = departure,
                            selected = departure.id == selected?.id,
                            joined = departure.id in joinedIds,
                            seatsPending = seatsLoading,
                            onSelect = { onSelect(departure.id) },
                        )
                    }
                }
        }
        waitlistOutcome?.let { WaitlistOutcomeNote(it, gutter) }
        if (selected?.availability == DateAvailability.SoldOut) SoldOutNotice(selected, alternative, waitlist, gutter)
        when {
            policy != null -> PolicyNote(policy, gutter)
            policyPending -> PolicyNoteSkeleton(gutter)
        }
    }
}

/**
 * One date: weekday, day and month (and the day it is back, on a multi-day trip), and the seats left
 * or why it cannot be booked. Selected = primary
 * fill with `elevation.raised`. A date that cannot be booked is drawn by its reason (D3), so the three
 * never look alike:
 * - sold out: muted `surfaceContainer` with a `block` icon; it can be picked (it shows the sold-out
 *   notice), and when picked a coral-family ground ringed in `error` rather than the prototype's
 *   coral, which is for actions;
 * - cancelled: the same muted ground, but label and `event_busy` icon in `error`: the host called the
 *   date off, which is news, not just "full";
 * - booking closed: no fill at all, only an `outlineVariant` hairline and a `lock` icon, so it reads
 *   as past rather than taken.
 *
 * A sold-out date the device is on the waiting list of ([joined], M4-M5) keeps the sold-out look but
 * reads "Waiting list" with a bell (the list cards' tag wording: one line in Arabic, two in English
 * on the narrow card, the same height as its "N seats left" neighbours), so the user sees they need
 * not join again. Only a sold-out
 * date can say so (D3: only it has a list).
 */
@Composable
private fun DateCard(
    departure: DepartureDto,
    selected: Boolean,
    joined: Boolean,
    seatsPending: Boolean,
    onSelect: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val x = SeeroTheme.colors
    val shape = SeeroTheme.shapes.extraLarge
    val availability = departure.availability
    val waiting = joined && availability == DateAvailability.SoldOut
    val look =
        when (availability) {
            DateAvailability.Open ->
                if (selected) {
                    DateCardLook(c.primary, c.onPrimary, SeeroIcons.EventSeat, SeeroElevation.Raised)
                } else {
                    DateCardLook(c.surface, c.onSurface, SeeroIcons.EventSeat, SeeroElevation.Level1)
                }
            DateAvailability.SoldOut ->
                if (selected) {
                    DateCardLook(c.tertiaryContainer, c.onTertiaryContainer, SeeroIcons.Block, ring = c.error)
                } else {
                    DateCardLook(c.surfaceContainer, x.onSurfaceDisabled, SeeroIcons.Block)
                }
            DateAvailability.Cancelled -> DateCardLook(c.surfaceContainer, c.error, SeeroIcons.EventBusy)
            DateAvailability.Closed -> DateCardLook(null, c.onSurfaceVariant, SeeroIcons.Lock, hairline = c.outlineVariant)
        }
    Column(
        modifier =
            Modifier
                .width(dateCardWidth())
                .then(if (look.elevation != null) Modifier.seeroShadow(look.elevation, shape, x) else Modifier)
                .clip(shape)
                .then(if (look.background != null) Modifier.background(look.background) else Modifier)
                .then(if (look.ring != null) Modifier.border(SeeroBorder.selected, look.ring, shape) else Modifier)
                .then(if (look.hairline != null) Modifier.border(SeeroBorder.hairline, look.hairline, shape) else Modifier)
                .selectable(
                    selected = selected,
                    enabled = departure.isSelectable(),
                    role = Role.RadioButton,
                    onClick = onSelect,
                ).heightIn(min = SeeroSpacing.minTouch)
                .padding(SeeroSpacing.md),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        val content = look.content
        Text(text = SeeroFormat.weekday(departure.date), style = MaterialTheme.typography.labelMedium, color = content)
        Text(text = SeeroFormat.dayMonth(departure.date), style = MaterialTheme.typography.titleMedium, color = content, maxLines = 1)
        // A multi-day trip (M4-B0b) is back on a later day; a day trip's card is unchanged.
        departure.laterReturnDate?.let { back ->
            Text(
                text = stringResource(Res.string.departure_back_on, SeeroFormat.dayMonth(back)),
                style = MaterialTheme.typography.labelMedium,
                color = content,
            )
        }
        Row(
            modifier = Modifier.padding(top = SeeroSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        ) {
            Icon(
                imageVector = if (waiting) SeeroIcons.NotificationsActive.outlined() else look.icon.outlined(),
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(SeeroSize.iconSmall),
            )
            // Wraps rather than clips: "11 seats left" is wider than the 100dp card in English.
            val seats = if (waiting) stringResource(Res.string.waitlist_tag) else seatsText(departure)
            if (seatsPending) {
                SeatsSkeleton(seats)
            } else {
                Text(text = seats, style = MaterialTheme.typography.labelMedium, color = content)
            }
        }
    }
}

/**
 * The seats line while the live count is on its way (HANDOFF §loading: "live seat counts shimmer", MV-M7): the date
 * itself is known from the trip, only the count is not. The trip's own count holds the line's room, undrawn.
 */
@Composable
private fun SeatsSkeleton(placeholder: String) {
    Box {
        InvisibleText(placeholder, MaterialTheme.typography.labelMedium)
        Column(Modifier.matchParentSize(), verticalArrangement = Arrangement.Center) { SeeroSkeletonLine() }
    }
}

/**
 * A date card while nothing about the dates is known: [DateCard]'s padding and lines laid out but not drawn, so the
 * shimmering card is a loaded card's height. The seats line holds "10 seats left" in the page's language, which wraps
 * on the narrow card in English as a real count does.
 */
@Composable
private fun DateCardSkeleton() {
    Column(
        modifier =
            Modifier
                .width(dateCardWidth())
                .seeroShimmer(SeeroTheme.shapes.extraLarge)
                .heightIn(min = SeeroSpacing.minTouch)
                .padding(SeeroSpacing.md),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        ReservedText(MaterialTheme.typography.labelMedium)
        ReservedText(MaterialTheme.typography.titleMedium)
        Row(
            modifier = Modifier.padding(top = SeeroSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        ) {
            Spacer(Modifier.size(SeeroSize.iconSmall))
            InvisibleText(
                pluralStringResource(Res.plurals.departure_seats_left, TYPICAL_SEATS, TYPICAL_SEATS),
                MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/**
 * A date card's width (MV-M11): [SeeroSize.dateCard] at the default text size, and wider in step with a larger one, so the
 * lines break where they do at the default size. At a fixed width, the Pixel's 1.3 text size clipped the Arabic month
 * ("21 نوفم") and wrapped "باقي 8 مقاعد" onto two lines. The padding and the icon are fixed, so the text gains a little
 * room; Android 14's non-linear scaling grows text by at most the linear factor. Never narrower than the default (a
 * smaller text size keeps the designed card). The skeleton card has the same width, so it wraps its placeholder count as a
 * loaded card wraps its own, and the row keeps its height when the dates land (MV-M7).
 */
@Composable
@ReadOnlyComposable
private fun dateCardWidth(): Dp = SeeroSize.dateCard * LocalDensity.current.fontScale.coerceAtLeast(1f)

/** A date card's colours, icon and edge for one availability × selection. */
private class DateCardLook(
    val background: Color?,
    val content: Color,
    val icon: SeeroIcons,
    val elevation: SeeroElevation? = null,
    val ring: Color? = null,
    val hairline: Color? = null,
)

/** "6 seats left" / "Sold out" / "Cancelled" / "Booking closed", from the date's [availability]. */
@Composable
internal fun seatsText(departure: DepartureDto): String =
    when (departure.availability) {
        DateAvailability.Open -> pluralStringResource(Res.plurals.departure_seats_left, departure.seatsRemaining, departure.seatsRemaining)
        DateAvailability.SoldOut -> stringResource(Res.string.departure_sold_out)
        DateAvailability.Cancelled -> stringResource(Res.string.departure_cancelled)
        DateAvailability.Closed -> stringResource(Res.string.departure_closed)
    }

/**
 * "Sat 17 Oct is full. All 18 seats are booked. Sat 24 Oct has 11 seats left, same price." The
 * price sentence is only said when the two prices are equal (a comparison, never arithmetic). Then
 * the waiting list: the button, its form, or the confirmation ([WaitlistPanel]).
 */
@Composable
private fun SoldOutNotice(
    full: DepartureDto,
    alternative: DepartureDto?,
    waitlist: WaitlistPanelState,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.extraLarge)
                .background(c.tertiaryContainer)
                .padding(SeeroSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Icon(SeeroIcons.EventBusy.filled(), contentDescription = null, tint = c.error, modifier = Modifier.size(SeeroSize.iconMedium))
            Text(
                text = stringResource(Res.string.trip_sold_out_title, SeeroFormat.date(full.date)),
                style = MaterialTheme.typography.labelLarge,
                color = c.onTertiaryContainer,
            )
        }
        Text(
            text = stringResource(Res.string.trip_sold_out_body, full.capacity),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onTertiaryContainer,
        )
        alternative?.let {
            val seats = pluralStringResource(Res.plurals.seat_count, it.seatsRemaining, it.seatsRemaining)
            val sentence =
                if (it.price == full.price) Res.string.trip_sold_out_alternative_same_price else Res.string.trip_sold_out_alternative
            Text(
                text = stringResource(sentence, SeeroFormat.date(it.date), seats),
                style = MaterialTheme.typography.bodyMedium,
                color = c.onTertiaryContainer,
            )
        }
        Box(Modifier.padding(top = SeeroSpacing.sm)) {
            WaitlistPanel(fullDate = SeeroFormat.date(full.date), panel = waitlist)
        }
    }
}

/**
 * The cancellation rule from the server's policy, then the units line. No child fare (D1): every seat is charged.
 * Internal for its screenshot test (MS-M1: 0, 1, 3 and 5 days), which shoots it alone rather than scrolling the page.
 */
@Composable
internal fun PolicyNote(
    policy: PolicyDto,
    modifier: Modifier = Modifier,
) {
    val color = SeeroTheme.colors.onSurfaceSecondary
    val style = MaterialTheme.typography.labelMedium
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        cancellationLine(policy.cancellationWindow())?.let { Text(it, style = style, color = color) }
        Text(stringResource(Res.string.trip_policy_units), style = style, color = color)
    }
}

/** The window in days (MS-M1), "no free cancellation" at 0, hours only for an older server's odd window. */
@Composable
private fun cancellationLine(window: CancellationWindow?): String? =
    when (window) {
        null -> null
        CancellationWindow.None -> stringResource(Res.string.trip_policy_cancellation_none)
        is CancellationWindow.Days -> pluralStringResource(Res.plurals.trip_policy_cancellation_days, window.days, window.days)
        is CancellationWindow.Hours -> pluralStringResource(Res.plurals.trip_policy_cancellation_hours, window.hours, window.hours)
    }

/**
 * The small print while the trip loads (MV-M7): the cancellation rule is the trip's and shimmers; the units line is
 * fixed copy and is text.
 */
@Composable
private fun PolicyNoteSkeleton(modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.labelMedium
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        LinesSkeleton(style, widthFraction = POLICY_SKELETON_FRACTION)
        Text(stringResource(Res.string.trip_policy_units), style = style, color = SeeroTheme.colors.onSurfaceSecondary)
    }
}

/**
 * The sticky bottom bar (item 11): what the price is for ("Per person", or the picked date and its
 * seats) and the price, then the one coral button. Its label follows the selection: "Choose a date"
 * → "Continue" → a disabled "Sold out" (also with no date picked when nothing can be booked, MV-M9).
 * [ctaEnabled] comes from the state ([TripDetailUiState.ctaEnabled]).
 */
@Composable
internal fun TripStickyBar(
    price: MoneyDto?,
    selected: DepartureDto?,
    cta: TripCta,
    ctaEnabled: Boolean,
    onCta: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StickyActionBar(modifier = modifier) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                text =
                    selected?.let { stringResource(Res.string.format_pair, SeeroFormat.date(it.date), seatsText(it)) }
                        ?: stringResource(Res.string.trip_bar_per_person),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            // The picked date's own price when there is one: a date may be priced differently. Not known yet (a cold
            // open, MV-M7): the line shimmers at its own height, so the bar does not grow when the trip lands.
            val shown = selected?.price ?: price
            if (shown != null) {
                Text(
                    text = SeeroFormat.money(shown.amount, shown.amountPiastres, shown.currencyCode, SeeroTheme.locale.isArabic),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    modifier = Modifier.testTag(TRIP_BAR_PRICE_TAG),
                )
            } else {
                LinesSkeleton(
                    MaterialTheme.typography.titleLarge,
                    Modifier.testTag(TRIP_BAR_PRICE_TAG),
                    widthFraction = PRICE_SKELETON_FRACTION,
                )
            }
        }
        SeeroPrimaryButton(
            text =
                stringResource(
                    when (cta) {
                        TripCta.ChooseDate -> Res.string.trip_cta_choose_date
                        TripCta.Continue -> Res.string.trip_cta_continue
                        TripCta.SoldOut -> Res.string.trip_cta_sold_out
                        TripCta.NoDates -> Res.string.trip_cta_no_dates
                    },
                ),
            onClick = onCta,
            // MV-M9 reverses the earlier "normal look while loading": a button that looked ready and then did nothing, or
            // was refused, read as a bug. Disabled is the same size (only the fill changes), so the bar does not jump.
            enabled = ctaEnabled,
            leadingIcon = if (cta == TripCta.Continue) SeeroIcons.ArrowForward.outlined() else null,
            modifier = Modifier.testTag(TRIP_CTA_TAG),
        )
    }
}

/** For tests (MV-M9): the sticky bar's button, disabled while sold out or not yet known. */
internal const val TRIP_CTA_TAG = "trip_cta"

/** For tests (MV-M7): the sticky bar's price, whose bounds must not move while the page loads. */
internal const val TRIP_BAR_PRICE_TAG = "trip_bar_price"

private const val PRICE_SKELETON_FRACTION = 0.4f
private const val POLICY_SKELETON_FRACTION = 0.6f

/** For tests (MV-M7): the row of date cards, loaded or not, whose height must not change while the page loads. */
internal const val TRIP_DATE_ROW_TAG = "trip_date_row"

/** Placeholder date cards while the live seat counts load. */
private const val SKELETON_CARDS = 4

/** The count a skeleton date card's seats line is laid out with: two digits, as most open dates have. */
private const val TYPICAL_SEATS = 10

/** The date row holds date cards only; named, as every lazy list here names its content types (M3-M11). */
private const val CONTENT_DATE_CARD = "date-card"
private const val CONTENT_DATE_CARD_SKELETON = "date-card-skeleton"
