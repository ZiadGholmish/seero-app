package eg.seero.feature.booking.presentation

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.designsystem.components.SeeroNeedsConnection
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.host_cancel
import eg.seero.core.localization.generated.resources.host_guides_report_note
import eg.seero.core.localization.generated.resources.host_guides_report_reason_behaviour
import eg.seero.core.localization.generated.resources.host_guides_report_reason_late
import eg.seero.core.localization.generated.resources.host_guides_report_reason_no_show
import eg.seero.core.localization.generated.resources.host_guides_report_reason_other
import eg.seero.core.localization.generated.resources.host_guides_report_reason_safety
import eg.seero.core.localization.generated.resources.host_guides_report_send
import eg.seero.core.localization.generated.resources.note_counter
import eg.seero.core.localization.generated.resources.note_too_long
import eg.seero.core.localization.generated.resources.ticket_guide_report
import eg.seero.core.localization.generated.resources.ticket_guide_report_body
import eg.seero.core.localization.generated.resources.ticket_guide_report_not_allowed
import eg.seero.core.localization.generated.resources.ticket_guide_report_open
import eg.seero.core.localization.generated.resources.ticket_guide_report_title
import eg.seero.core.localization.generated.resources.ticket_guide_report_too_early
import eg.seero.core.localization.generated.resources.ticket_guide_reported
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.booking.model.BookingGuideDto
import eg.seero.feature.booking.model.GuideReportReason
import org.jetbrains.compose.resources.stringResource

/*
 * "Report this guide" on a booking's details (MGV-M1): the way in under the ticket's actions, and the sheet. The reasons'
 * words are the host's report's (HG-M1), which read the same for a traveller. The host's sheet is feature:host-workspace's
 * own; this one follows it (a design-system sheet would need both callers converted, which this step does not do).
 */

/** MGV-M1: the guides of the booking's date and what tapping "Report <name>" does. */
internal class TicketGuides(
    val guides: List<BookingGuideDto> = emptyList(),
    val onReport: (guideId: String) -> Unit = {},
)

/**
 * One outlined "Report <name>" per guide who worked the date, never coral (it is not the page's step forward) and quieter
 * than the cancel's error colour; a guide this account has an open report about reads as reported instead. Offline the
 * entry is disabled and says why, never queued (MO-M3).
 */
@Composable
internal fun GuideReportEntries(
    guides: TicketGuides,
    online: Boolean,
) {
    if (guides.guides.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        guides.guides.forEach { guide ->
            if (guide.reported) {
                Text(
                    text = stringResource(Res.string.ticket_guide_reported, guide.name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag(guideReportedTag(guide.id)),
                )
            } else {
                ReportEntry(guide, online) { guides.onReport(guide.id) }
            }
        }
        if (!online && guides.guides.any { !it.reported }) SeeroNeedsConnection()
    }
}

@Composable
private fun ReportEntry(
    guide: BookingGuideDto,
    online: Boolean,
    onClick: () -> Unit,
) {
    val ink = if (online) MaterialTheme.colorScheme.onSurfaceVariant else SeeroTheme.colors.onSurfaceDisabled
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SeeroSize.touchTarget)
                .clip(SeeroTheme.shapes.full)
                .border(SeeroBorder.hairline, MaterialTheme.colorScheme.outlineVariant, SeeroTheme.shapes.full)
                .clickable(enabled = online, role = Role.Button, onClick = onClick)
                .testTag(guideReportTag(guide.id))
                .padding(horizontal = SeeroSpacing.xl, vertical = SeeroSpacing.md),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(Res.string.ticket_guide_report, guide.name), style = MaterialTheme.typography.titleSmall, color = ink)
    }
}

internal class GuideReportActions(
    val onReason: (String) -> Unit = {},
    val onNote: (String) -> Unit = {},
    val onSend: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** "Report <name>" while open. Busy (no swipe away) while the report is on its way; a refusal is said inside it. */
@Composable
internal fun GuideReportSheetHost(
    sheet: GuideReportSheet,
    actions: GuideReportActions,
    offline: Boolean = false,
) {
    SeeroBottomSheet(props = reportProps(sheet, actions, offline)) { ReportBody(sheet, actions, offline) }
}

/** The sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun GuideReportSheetContent(
    sheet: GuideReportSheet,
    offline: Boolean = false,
) {
    SeeroBottomSheetContent(reportProps(sheet, GuideReportActions(), offline)) { ReportBody(sheet, GuideReportActions(), offline) }
}

@Composable
private fun reportProps(
    sheet: GuideReportSheet,
    actions: GuideReportActions,
    offline: Boolean,
): SeeroBottomSheet.Props =
    SeeroBottomSheet.Props(
        title = stringResource(Res.string.ticket_guide_report_title, sheet.guide.name),
        onDismiss = actions.onDismiss,
        dismissible = !sheet.sending,
        actions =
            listOf(
                SeeroBottomSheet.Action(
                    text = stringResource(Res.string.host_guides_report_send),
                    onClick = actions.onSend,
                    loading = sheet.sending,
                    enabled = !offline && sheet.canSend,
                    testTag = GUIDE_REPORT_SEND_TAG,
                ),
            ),
        cancel = SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = actions.onDismiss, enabled = !sheet.sending),
    )

@Composable
private fun ColumnScope.ReportBody(
    sheet: GuideReportSheet,
    actions: GuideReportActions,
    offline: Boolean,
) {
    val c = MaterialTheme.colorScheme
    Text(
        stringResource(Res.string.ticket_guide_report_body, sheet.guide.name),
        style = MaterialTheme.typography.bodyLarge,
        color = c.onSurfaceVariant,
    )
    // One choice of five: read as radio buttons ("Came late, selected").
    Column(Modifier.selectableGroup()) {
        GuideReportReason.ALL.forEach { reason ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = SeeroSize.touchTarget)
                        .selectable(
                            selected = sheet.reason == reason,
                            enabled = !sheet.sending,
                            role = Role.RadioButton,
                            onClick = { actions.onReason(reason) },
                        ).testTag(guideReasonTag(reason)),
            ) {
                RadioButton(
                    selected = sheet.reason == reason,
                    onClick = null,
                    enabled = !sheet.sending,
                    colors = RadioButtonDefaults.colors(selectedColor = c.primary),
                )
                Text(reasonText(reason), style = MaterialTheme.typography.bodyLarge, color = c.onSurface)
            }
        }
    }
    SeeroFormField(
        props =
            SeeroFormField.Props(
                label = stringResource(Res.string.host_guides_report_note),
                value = sheet.note,
                onValueChange = actions.onNote,
                enabled = !sheet.sending,
                counter = stringResource(Res.string.note_counter, sheet.noteLength, GuideReportReason.NOTE_MAX),
                error = if (sheet.noteTooLong) stringResource(Res.string.note_too_long, GuideReportReason.NOTE_MAX) else null,
                imeAction = ImeAction.Default,
                minLines = NOTE_LINES,
                testTag = GUIDE_REPORT_NOTE_TAG,
            ),
    )
    val problem =
        when (val p = sheet.problem) {
            null -> null
            GuideReportProblem.TooEarly -> stringResource(Res.string.ticket_guide_report_too_early)
            GuideReportProblem.AlreadyOpen -> stringResource(Res.string.ticket_guide_report_open)
            GuideReportProblem.NotAllowed -> stringResource(Res.string.ticket_guide_report_not_allowed)
            is GuideReportProblem.Failed -> p.error.localizedMessage()
        }
    // Inside the open sheet, not the error sheet: a second sheet over this one would hide what to change (ERR-M1).
    problem?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyLarge,
            color = c.onErrorContainer,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag(GUIDE_REPORT_PROBLEM_TAG),
        )
    }
    if (offline && !sheet.sending) SeeroNeedsConnection()
}

@Composable
private fun reasonText(reason: String): String =
    stringResource(
        when (reason) {
            GuideReportReason.NO_SHOW -> Res.string.host_guides_report_reason_no_show
            GuideReportReason.LATE -> Res.string.host_guides_report_reason_late
            GuideReportReason.BEHAVIOUR -> Res.string.host_guides_report_reason_behaviour
            GuideReportReason.SAFETY -> Res.string.host_guides_report_reason_safety
            else -> Res.string.host_guides_report_reason_other
        },
    )

/** The note box's height in lines: room for a few sentences before it grows. */
private const val NOTE_LINES = 3

internal fun guideReportTag(guideId: String) = "ticket_guide_report_$guideId"

internal fun guideReportedTag(guideId: String) = "ticket_guide_reported_$guideId"

internal fun guideReasonTag(reason: String) = "ticket_guide_reason_$reason"

internal const val GUIDE_REPORT_SEND_TAG = "ticket_guide_report_send"
internal const val GUIDE_REPORT_NOTE_TAG = "ticket_guide_report_note"
internal const val GUIDE_REPORT_PROBLEM_TAG = "ticket_guide_report_problem"
