package eg.seero.feature.guide.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.guide_suspended_body
import eg.seero.core.localization.generated.resources.guide_suspended_title
import eg.seero.core.network.MoneyDto
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Instant

/** Cairo: every guide-mode time is the trip's local time, whatever the phone's zone. */
internal val CAIRO: TimeZone = TimeZone.of("Africa/Cairo")

/** "05:00" in Cairo, 24 h. */
internal fun cairoTime(instant: Instant): String = SeeroFormat.time(instant.toLocalDateTime(CAIRO).time)

internal fun cairoDate(instant: Instant): LocalDate = instant.toLocalDateTime(CAIRO).date

/** Formatted only, to the piastre: the server computed it (rule 6). [arabic] read once per screen, not per row. */
internal fun guideMoney(
    value: MoneyDto,
    arabic: Boolean,
): String = SeeroFormat.money(value.amount, value.amountPiastres, value.currencyCode, arabic)

/**
 * A page with nothing else to show: a tinted disc with [icon], [title] and [message], and "Try again" when [onRetry] is
 * set. Suspended (MG-M1's page, guide mode's) and "not on this trip any more" (MG-M2).
 */
@Composable
internal fun GuideStateView(
    title: String,
    message: String,
    icon: SeeroIcons,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    SeeroErrorView(
        title = title,
        message = message,
        retryLabel = stringResource(Res.string.action_retry),
        onRetry = onRetry,
        modifier = modifier,
        art = {
            Box(
                modifier =
                    Modifier
                        .size(SeeroSize.stateDisc)
                        .clip(SeeroTheme.shapes.full)
                        .background(MaterialTheme.colorScheme.errorContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon.outlined(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(SeeroSize.iconState),
                )
            }
        },
    )
}

/**
 * Staff suspended the guide: say so and who to contact; nothing else works until they lift it (openapi
 * `GUIDE_SUSPENDED`). The guide page's (MG-M1) and guide mode's.
 */
@Composable
internal fun GuideSuspendedView(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxWidth().testTag(GUIDE_SUSPENDED_TAG)) {
        GuideStateView(
            title = stringResource(Res.string.guide_suspended_title),
            message = stringResource(Res.string.guide_suspended_body),
            icon = SeeroIcons.Block,
            onRetry = onRetry,
        )
    }
}

/**
 * A phone number to tap and call: the phone icon and the number, left to right inside Arabic too. Read out as [label]
 * ("Call Ashraf"), with the number itself left out of what is said twice.
 */
@Composable
internal fun CallButton(
    phone: String,
    label: String,
    onCall: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        modifier =
            modifier
                .heightIn(min = SeeroSize.touchTarget)
                .clip(SeeroTheme.shapes.full)
                .clickable(role = Role.Button, onClick = { onCall(phone) })
                .padding(horizontal = SeeroSpacing.sm)
                .clearAndSetSemantics {
                    contentDescription = label
                    onClick(label = label) {
                        onCall(phone)
                        true
                    }
                },
    ) {
        Icon(
            SeeroIcons.Smartphone.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.iconSmall),
        )
        Text(text = SeeroFormat.ltr(phone), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
}

/** The guide pages' snackbar, as the guide page's (MG-M1). */
@Composable
internal fun GuideSnackbarHost(
    state: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(state, modifier.padding(SeeroSpacing.gutter)) { data ->
        Snackbar(
            shape = SeeroTheme.shapes.medium,
            containerColor = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        ) { Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium) }
    }
}

internal const val GUIDE_SUSPENDED_TAG = "guide_suspended"
