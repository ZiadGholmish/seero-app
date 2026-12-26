package eg.seero.feature.mytrips.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.designsystem.components.ImageGround
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroNeedsConnection
import eg.seero.core.designsystem.components.SeeroPillButton
import eg.seero.core.designsystem.components.SeeroSkeleton
import eg.seero.core.designsystem.components.SeeroSkeletonBlock
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.booking_method_card
import eg.seero.core.localization.generated.resources.booking_method_test_badge
import eg.seero.core.localization.generated.resources.booking_method_test_cash
import eg.seero.core.localization.generated.resources.booking_method_vf
import eg.seero.core.localization.generated.resources.booking_paid_with
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.generated.resources.mytrips_answer_needed
import eg.seero.core.localization.generated.resources.mytrips_date_closed
import eg.seero.core.localization.generated.resources.mytrips_party_count
import eg.seero.core.localization.generated.resources.mytrips_place_opened
import eg.seero.core.localization.generated.resources.mytrips_rate_trip
import eg.seero.core.localization.generated.resources.mytrips_review_pending
import eg.seero.core.localization.generated.resources.mytrips_review_published
import eg.seero.core.localization.generated.resources.mytrips_review_rejected
import eg.seero.core.localization.generated.resources.mytrips_status_cancelled
import eg.seero.core.localization.generated.resources.mytrips_status_completed
import eg.seero.core.localization.generated.resources.mytrips_status_confirmed
import eg.seero.core.localization.generated.resources.mytrips_status_expired
import eg.seero.core.localization.generated.resources.mytrips_status_held
import eg.seero.core.localization.generated.resources.mytrips_status_paying
import eg.seero.core.localization.generated.resources.mytrips_still_full
import eg.seero.core.localization.generated.resources.mytrips_trip_fallback
import eg.seero.core.localization.generated.resources.pickup_time_next_day
import eg.seero.feature.mytrips.model.BookingStatus
import eg.seero.feature.mytrips.model.MyBookingDto
import eg.seero.feature.mytrips.model.MyWaitlistEntryDto
import eg.seero.feature.mytrips.model.ReviewStatus
import eg.seero.feature.mytrips.presentation.DeviceJoin
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * "Rate your trip" is offered: the server says the booking may be reviewed and it has no review yet. The row's button
 * and the booking's details (MV-M6, handed over on the tap) follow this one rule.
 */
internal val MyBookingDto.rateable: Boolean get() = canReview && review == null

/**
 * A booking in Upcoming or Past: the trip's thumbnail, its title, "Sat 10 Oct · 05:00", the party, and
 * the booking's status as a badge. Text first: the thumbnail has its size before the photo loads.
 */
@Composable
internal fun BookingRow(
    booking: MyBookingDto,
    onClick: () -> Unit,
    onRateTrip: () -> Unit = {},
    /** False offline (MO-M3): a review needs the server, so "Rate your trip" is disabled and says why. */
    rateEnabled: Boolean = true,
    /** ML-M1: the traveller is asked to move or cancel; the booking's details, a tap away, lead to the question. */
    answerNeeded: Boolean = false,
) {
    val status = BookingStatus.of(booking.status)
    val (label, tone) = status.badge()
    val method = paidMethodName(booking.method)
    TripRow(
        image = booking.trip?.cardImage,
        title = booking.trip?.title,
        // MK-M1: the booking's own pickup time, with "(next day)" when the bus reaches it past midnight.
        whenText =
            whenLine(
                booking.date,
                booking.pickup?.timeLocal ?: booking.departure?.timeLocal,
                nextDay = booking.pickup?.dayOffset == NEXT_DAY,
            ),
        party = booking.partySize,
        badge = label?.let { SeeroBadge.Props(text = stringResource(it), tone = tone) },
        onClick = onClick,
        // How it was paid (MV-M4); a test booking also wears a "Test" badge, as on the confirmation.
        paidWith = method?.let { stringResource(Res.string.booking_paid_with, stringResource(it)) },
        testBadge = booking.method == TEST_CASH,
        // A finished trip (M3-M4): "Rate your trip" while it may be reviewed, then where its review stands.
        review = booking.review?.let { ReviewStatus.of(it.status).badge() },
        onRateTrip = if (booking.rateable) onRateTrip else null,
        rateEnabled = rateEnabled,
        answerNeeded = answerNeeded,
    )
}

/**
 * A signed-in waiting-list entry: "A place opened. Book now" when the date is bookable (a hint: the
 * hold decides), else still full, or no longer bookable.
 */
@Composable
internal fun WaitlistRow(
    entry: MyWaitlistEntryDto,
    onClick: () -> Unit,
) {
    val badge =
        when {
            entry.bookable -> SeeroBadge.Props(stringResource(Res.string.mytrips_place_opened), SeeroBadge.Tone.Success)
            entry.unavailableReason == null || entry.unavailableReason == SOLD_OUT ->
                SeeroBadge.Props(stringResource(Res.string.mytrips_still_full), SeeroBadge.Tone.Secondary)
            else -> SeeroBadge.Props(stringResource(Res.string.mytrips_date_closed), SeeroBadge.Tone.Quaternary)
        }
    TripRow(
        image = entry.trip?.cardImage,
        title = entry.trip?.title,
        whenText = whenLine(entry.date, entry.departTime),
        party = entry.partySize,
        badge = badge,
        onClick = onClick,
    )
}

/** Signed out: a join this device made. Only what the device knows: no photo, the title if a card showed it. */
@Composable
internal fun DeviceJoinRow(
    join: DeviceJoin,
    onClick: () -> Unit,
) {
    TripRow(
        image = null,
        title = join.title,
        whenText = SeeroFormat.date(join.date),
        party = join.partySize,
        badge = null,
        onClick = onClick,
    )
}

@Composable
private fun TripRow(
    image: ImageDto?,
    title: String?,
    whenText: String?,
    party: Int,
    badge: SeeroBadge.Props?,
    onClick: () -> Unit,
    review: Pair<StringResource, SeeroBadge.Tone>? = null,
    onRateTrip: (() -> Unit)? = null,
    paidWith: String? = null,
    testBadge: Boolean = false,
    rateEnabled: Boolean = true,
    answerNeeded: Boolean = false,
) {
    val x = SeeroTheme.colors
    val shape = SeeroTheme.shapes.extraLarge
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .seeroShadow(SeeroElevation.Level1, shape, x)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = SeeroSpacing.minTouch)
                .padding(SeeroSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Thumbnail(image)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                text = title ?: stringResource(Res.string.mytrips_trip_fallback),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val partyText = pluralStringResource(Res.plurals.mytrips_party_count, party, party)
            Text(
                text = whenText?.let { stringResource(Res.string.format_pair, it, partyText) } ?: partyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            paidWith?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(PAID_WITH_TAG),
                )
            }
            val needed = SeeroBadge.Props(stringResource(Res.string.mytrips_answer_needed), SeeroBadge.Tone.Secondary)
            val test = SeeroBadge.Props(stringResource(Res.string.booking_method_test_badge), SeeroBadge.Tone.Quaternary)
            Badges(
                listOfNotNull(
                    needed.takeIf { answerNeeded },
                    badge,
                    test.takeIf { testBadge },
                    review?.let { (text, tone) -> SeeroBadge.Props(stringResource(text), tone) },
                ),
            )
            // Its own target inside the row: the row opens the booking (MV-M6; a waiting-list entry its trip), this the review page. A way in, not the
            // screen's one step forward (a list may offer it many times), so primary, never coral.
            onRateTrip?.let {
                SeeroPillButton(
                    modifier = Modifier.padding(top = SeeroSpacing.xs).testTag(RATE_TRIP_TAG),
                    props =
                        SeeroPillButton.Props(
                            text = stringResource(Res.string.mytrips_rate_trip),
                            icon = SeeroIcons.RateReview,
                            onClick = it,
                            enabled = rateEnabled,
                        ),
                )
                // Offline (MO-M3): disabled, never queued, and why.
                if (!rateEnabled) SeeroNeedsConnection()
            }
        }
    }
}

/** Wraps: "Answer needed" beside the status is wider than a row at large text. Nothing at all without a badge. */
@Composable
private fun Badges(badges: List<SeeroBadge.Props>) {
    if (badges.isEmpty()) return
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        badges.forEach { SeeroBadge(props = it) }
    }
}

/** For tests: a row's "Rate your trip". */
internal const val RATE_TRIP_TAG = "mytrips_rate_trip"

/** For tests: a row's "Paid with …". */
internal const val PAID_WITH_TAG = "mytrips_paid_with"

// openapi `PaymentMethod` values; `test_cash` (MV-B2) marks a test booking, local and dev only.
private const val VODAFONE_CASH = "vodafone_cash"
private const val CARD = "card"
private const val TEST_CASH = "test_cash"

/** The name of the method a booking was paid with (openapi `Booking.method`), or null when absent or unknown. */
private fun paidMethodName(method: String?): StringResource? =
    when (method) {
        VODAFONE_CASH -> Res.string.booking_method_vf
        CARD -> Res.string.booking_method_card
        TEST_CASH -> Res.string.booking_method_test_cash
        else -> null
    }

/** Where moderation has the booking's review. Not published is the quiet neutral tone, not an error. */
private fun ReviewStatus.badge(): Pair<StringResource, SeeroBadge.Tone> =
    when (this) {
        ReviewStatus.Pending -> Res.string.mytrips_review_pending to SeeroBadge.Tone.Secondary
        ReviewStatus.Published -> Res.string.mytrips_review_published to SeeroBadge.Tone.Success
        ReviewStatus.Rejected -> Res.string.mytrips_review_rejected to SeeroBadge.Tone.Quaternary
    }

/**
 * Booking or waiting-list rows still loading (M3-M14): [rows] rows drawn as [TripRow] lays one out (its
 * ground, radius and shadow, the thumbnail's room, then the title, the date line and the badge), at the
 * list's gap, read out as one "Loading".
 */
@Composable
internal fun TripRowsSkeleton(
    rows: Int,
    modifier: Modifier = Modifier,
) {
    val x = SeeroTheme.colors
    val shape = SeeroTheme.shapes.extraLarge
    SeeroSkeleton(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        repeat(rows) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .seeroShadow(SeeroElevation.Level1, shape, x)
                        .clip(shape)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(SeeroSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
            ) {
                SeeroSkeletonBlock(
                    modifier = Modifier.size(SeeroSize.thumbnail),
                    props = SeeroSkeletonBlock.Props(shape = SeeroTheme.shapes.medium),
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                    SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_TITLE_WIDTH))
                    SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_WHEN_WIDTH))
                    SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_BADGE_WIDTH))
                }
            }
        }
    }
}

// The skeleton row's lines, as shares of the text column: the title, the date and party, the badge.
private const val SKELETON_TITLE_WIDTH = .75f
private const val SKELETON_WHEN_WIDTH = .55f
private const val SKELETON_BADGE_WIDTH = .3f

/** The trip's card image at the summary-thumbnail size; the LQIP first, the photo over it. */
@Composable
private fun Thumbnail(image: ImageDto?) {
    ImageGround(modifier = Modifier.size(SeeroSize.thumbnail).clip(SeeroTheme.shapes.medium)) {
        image?.lqip?.let {
            AsyncImage(
                model = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        image?.let {
            AsyncImage(
                model = it.url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** "Sat 10 Oct · 05:00" (the time left to right inside Arabic); just the date without a usable time; null if neither parses. */
@Composable
private fun whenLine(
    isoDate: String,
    time: String?,
    nextDay: Boolean = false,
): String? {
    val date = runCatching { LocalDate.parse(isoDate) }.getOrNull() ?: return null
    val clock = time?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
    return if (clock == null) {
        SeeroFormat.date(date)
    } else {
        val shown = SeeroFormat.ltr(SeeroFormat.time(clock))
        stringResource(
            Res.string.format_pair,
            SeeroFormat.date(date),
            if (nextDay) stringResource(Res.string.pickup_time_next_day, shown) else shown,
        )
    }
}

/** A badge per status. Held and paying are coral-free tints: coral stays for primary actions. */
private fun BookingStatus.badge(): Pair<StringResource?, SeeroBadge.Tone> =
    when (this) {
        BookingStatus.Held -> Res.string.mytrips_status_held to SeeroBadge.Tone.Secondary
        BookingStatus.PaymentPending -> Res.string.mytrips_status_paying to SeeroBadge.Tone.Secondary
        BookingStatus.Confirmed -> Res.string.mytrips_status_confirmed to SeeroBadge.Tone.Success
        BookingStatus.Completed -> Res.string.mytrips_status_completed to SeeroBadge.Tone.Primary
        // The error tone (M6-M1, user 2026-11-17): a cancelled booking must stand out from "Done" and a review's tags.
        BookingStatus.Cancelled -> Res.string.mytrips_status_cancelled to SeeroBadge.Tone.Error
        BookingStatus.Expired -> Res.string.mytrips_status_expired to SeeroBadge.Tone.Quaternary
        BookingStatus.Other -> null to SeeroBadge.Tone.Primary
    }

private const val SOLD_OUT = "SOLD_OUT"

/** openapi `Pickup.dayOffset`: the only value it takes, the day after the date. */
private const val NEXT_DAY = 1
