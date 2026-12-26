package eg.seero.feature.hostworkspace.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.generated.resources.host_low_answers_over
import eg.seero.core.localization.generated.resources.host_low_answers_until
import eg.seero.core.localization.generated.resources.host_low_below
import eg.seero.core.localization.generated.resources.host_low_below_body
import eg.seero.core.localization.generated.resources.host_low_bookings_count
import eg.seero.core.localization.generated.resources.host_low_cancelled
import eg.seero.core.localization.generated.resources.host_low_counts
import eg.seero.core.localization.generated.resources.host_low_hand
import eg.seero.core.localization.generated.resources.host_low_hand_body
import eg.seero.core.localization.generated.resources.host_low_moved
import eg.seero.core.localization.generated.resources.host_low_no_more
import eg.seero.core.localization.generated.resources.host_low_running
import eg.seero.core.localization.generated.resources.host_low_running_body
import eg.seero.core.localization.generated.resources.host_low_sent
import eg.seero.core.localization.generated.resources.host_low_sent_body
import eg.seero.core.localization.generated.resources.host_low_waiting
import eg.seero.core.localization.generated.resources.host_seats_count
import eg.seero.feature.hostworkspace.model.HostBookingsCountDto
import eg.seero.feature.hostworkspace.model.HostLowBookingsDto
import eg.seero.feature.hostworkspace.model.HostLowBookingsState
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/**
 * ML-M1: a date with too few bookings, as the server counts it: what stands, the booked seats against the minimum, and
 * once the travellers were asked, how many answered what. Never who: the server sends counts only. [answersUntil] is null
 * once the time to answer is over, which the date may outlast while staff reach those left.
 */
@Composable
internal fun LowBookingsCard(
    low: HostLowBookingsDto,
    answersUntil: Instant?,
    modifier: Modifier = Modifier,
) {
    val state = HostLowBookingsState.of(low.state)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.lg)
                .testTag(LOW_BOOKINGS_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Text(
            stringResource(state.label()),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            stringResource(Res.string.host_low_counts, low.seatsBooked, low.minimum),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
        Line(state.body())
        if (state == HostLowBookingsState.ChoiceSent && low.answerBy != null) {
            Text(
                answersUntil?.let { stringResource(Res.string.host_low_answers_until, cairoMoment(it)) }
                    ?: stringResource(Res.string.host_low_answers_over),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        low.answers?.let { answers ->
            Answer(Res.string.host_low_waiting, answers.waiting)
            Answer(Res.string.host_low_moved, answers.moved)
            Answer(Res.string.host_low_cancelled, answers.cancelled)
        }
        if (!low.selling) Line(Res.string.host_low_no_more)
    }
}

/** The state on a date's card in the list. */
@Composable
internal fun lowBookingsBadge(low: HostLowBookingsDto): SeeroBadge.Props {
    val state = HostLowBookingsState.of(low.state)
    return SeeroBadge.Props(
        stringResource(state.label()),
        if (state == HostLowBookingsState.KeptRunning) SeeroBadge.Tone.Success else SeeroBadge.Tone.Secondary,
    )
}

@Composable
private fun Line(text: StringResource) {
    Text(stringResource(text), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** "Moved to another date": "2 bookings · 5 seats", read together; at large text the count goes under its label. */
@Composable
private fun Answer(
    label: StringResource,
    count: HostBookingsCountDto,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = SeeroSpacing.sm),
        )
        Text(
            stringResource(
                Res.string.format_pair,
                pluralStringResource(Res.plurals.host_low_bookings_count, count.bookings, count.bookings),
                pluralStringResource(Res.plurals.host_seats_count, count.seats, count.seats),
            ),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private fun HostLowBookingsState.label(): StringResource =
    when (this) {
        HostLowBookingsState.BelowMinimum -> Res.string.host_low_below
        HostLowBookingsState.KeptRunning -> Res.string.host_low_running
        HostLowBookingsState.ChoiceSent -> Res.string.host_low_sent
        HostLowBookingsState.HandBookedLeft -> Res.string.host_low_hand
    }

private fun HostLowBookingsState.body(): StringResource =
    when (this) {
        HostLowBookingsState.BelowMinimum -> Res.string.host_low_below_body
        HostLowBookingsState.KeptRunning -> Res.string.host_low_running_body
        HostLowBookingsState.ChoiceSent -> Res.string.host_low_sent_body
        HostLowBookingsState.HandBookedLeft -> Res.string.host_low_hand_body
    }

internal const val LOW_BOOKINGS_TAG = "host_low_bookings"
