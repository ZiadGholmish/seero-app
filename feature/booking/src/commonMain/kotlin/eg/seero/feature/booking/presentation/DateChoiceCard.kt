package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import eg.seero.core.designsystem.components.SeeroNeedsConnection
import eg.seero.core.designsystem.components.SeeroSecondaryButton
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.date_choice_card_action
import eg.seero.core.localization.generated.resources.date_choice_card_title
import eg.seero.core.localization.generated.resources.date_choice_card_until
import eg.seero.core.localization.generated.resources.date_choice_why
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

/** ML-M1: what the ticket says while the traveller's answer is awaited: [answerBy] as served, and the way to the choice. */
internal class TicketChoice(
    val answerBy: String,
    val onOpen: () -> Unit = {},
)

/**
 * "We need your answer", above the boarding code: the date has too few bookings, until when the traveller may answer
 * (Cairo time), and the way to the choice. On `secondaryContainer`, never coral: WhatsApp is the ticket's coral step.
 */
@Composable
internal fun DateChoiceCard(
    choice: TicketChoice,
    date: LocalDate,
    online: Boolean,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.extraLarge)
                .background(scheme.secondaryContainer)
                .padding(SeeroSpacing.lg)
                .testTag(TICKET_CHOICE_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        ) {
            Text(
                stringResource(Res.string.date_choice_card_title),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSecondaryContainer,
            )
            Text(
                stringResource(Res.string.date_choice_why, SeeroFormat.date(date)),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSecondaryContainer,
            )
            cairoDateTime(choice.answerBy)?.let {
                Text(
                    stringResource(Res.string.date_choice_card_until, moment(it)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSecondaryContainer,
                )
            }
        }
        SeeroSecondaryButton(
            props =
                SeeroSecondaryButton.Props(
                    text = stringResource(Res.string.date_choice_card_action),
                    onClick = choice.onOpen,
                    enabled = online,
                    testTag = TICKET_CHOICE_OPEN_TAG,
                ),
        )
        if (!online) SeeroNeedsConnection()
    }
}

/** For tests (ML-M1). */
internal const val TICKET_CHOICE_TAG = "ticket_choice"
internal const val TICKET_CHOICE_OPEN_TAG = "ticket_choice_open"
