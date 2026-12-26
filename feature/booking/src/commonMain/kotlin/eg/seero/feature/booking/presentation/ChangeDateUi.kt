package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.change_date_blocked_cutoff
import eg.seero.core.localization.generated.resources.change_date_blocked_limit
import eg.seero.core.localization.generated.resources.change_date_blocked_not_confirmed
import eg.seero.core.localization.generated.resources.change_date_blocked_not_open
import eg.seero.core.localization.generated.resources.change_date_blocked_other
import eg.seero.core.localization.generated.resources.change_date_blocked_price
import eg.seero.core.localization.generated.resources.date_sheet_back
import eg.seero.core.localization.generated.resources.date_sheet_body
import eg.seero.core.localization.generated.resources.date_sheet_changes_left
import eg.seero.core.localization.generated.resources.date_sheet_continue
import eg.seero.core.localization.generated.resources.date_sheet_done
import eg.seero.core.localization.generated.resources.date_sheet_free_ended
import eg.seero.core.localization.generated.resources.date_sheet_free_until
import eg.seero.core.localization.generated.resources.date_sheet_from
import eg.seero.core.localization.generated.resources.date_sheet_full
import eg.seero.core.localization.generated.resources.date_sheet_keep
import eg.seero.core.localization.generated.resources.date_sheet_move
import eg.seero.core.localization.generated.resources.date_sheet_new_ticket
import eg.seero.core.localization.generated.resources.date_sheet_no_free
import eg.seero.core.localization.generated.resources.date_sheet_not_moved
import eg.seero.core.localization.generated.resources.date_sheet_same_price
import eg.seero.core.localization.generated.resources.date_sheet_seats
import eg.seero.core.localization.generated.resources.date_sheet_stale
import eg.seero.core.localization.generated.resources.date_sheet_title
import eg.seero.core.localization.generated.resources.date_sheet_to
import eg.seero.core.localization.generated.resources.date_sheet_unavailable
import eg.seero.core.localization.generated.resources.date_sheet_unclear
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.localizedMessage
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.presentation.components.DateRows
import eg.seero.feature.booking.presentation.components.SummaryRow
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the "Change date" sheet's controls call (MR-M1). */
internal class DateSheetActions(
    val onSelect: (departureId: String) -> Unit = {},
    val onContinue: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onConfirm: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/**
 * "Change date" (MR-M1), one sheet in two steps. Pick: the dates the server offers as the date step's own rows
 * ([DateRows]: seats left, times), how many moves are left, and "Continue". Confirm: from → to, the party, that nothing is
 * paid, what free cancellation becomes after the move (the server's deadline for that date), that the QR code changes,
 * and the coral "Move my booking". Busy (no swipe away) while the move is on its way. A refusal that no other date would
 * change leaves only "OK".
 */
@Composable
internal fun DateSheetHost(
    sheet: DateSheet,
    booking: BookingDto?,
    actions: DateSheetActions,
    offline: Boolean = false,
) {
    SeeroBottomSheet(props = dateSheetProps(sheet, actions, offline)) { DateSheetBody(sheet, booking, actions.onSelect) }
}

/** The sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun DateSheetContent(
    sheet: DateSheet,
    booking: BookingDto?,
    offline: Boolean = false,
) {
    SeeroBottomSheetContent(dateSheetProps(sheet, DateSheetActions(), offline)) { DateSheetBody(sheet, booking) {} }
}

@Composable
private fun dateSheetProps(
    sheet: DateSheet,
    actions: DateSheetActions,
    offline: Boolean,
): SeeroBottomSheet.Props {
    val title = stringResource(Res.string.date_sheet_title)
    if (sheet.problem is DateProblem.Refused) {
        return SeeroBottomSheet.Props(
            title = title,
            onDismiss = actions.onDismiss,
            cancel = SeeroBottomSheet.Action(stringResource(Res.string.date_sheet_done), onClick = actions.onDismiss),
        )
    }
    return when (sheet.stage) {
        DateSheetStage.Pick ->
            SeeroBottomSheet.Props(
                title = title,
                onDismiss = actions.onDismiss,
                actions =
                    listOf(
                        SeeroBottomSheet.Action(
                            text = stringResource(Res.string.date_sheet_continue),
                            onClick = actions.onContinue,
                            enabled = sheet.canReview,
                            testTag = DATE_SHEET_CONTINUE_TAG,
                        ),
                    ),
                cancel = SeeroBottomSheet.Action(stringResource(Res.string.date_sheet_keep), onClick = actions.onDismiss),
            )
        DateSheetStage.Confirm ->
            SeeroBottomSheet.Props(
                title = title,
                onDismiss = actions.onDismiss,
                actions =
                    listOf(
                        SeeroBottomSheet.Action(
                            text = stringResource(Res.string.date_sheet_move),
                            onClick = actions.onConfirm,
                            loading = sheet.sending,
                            enabled = !offline && sheet.canConfirm,
                            testTag = DATE_SHEET_CONFIRM_TAG,
                        ),
                    ),
                cancel =
                    SeeroBottomSheet.Action(
                        stringResource(Res.string.date_sheet_back),
                        onClick = actions.onBack,
                        enabled = !sheet.sending,
                    ),
                dismissible = !sheet.sending,
            )
    }
}

@Composable
private fun DateSheetBody(
    sheet: DateSheet,
    booking: BookingDto?,
    onSelect: (String) -> Unit,
) {
    // One emitter: the sheet lays its content out in its own column.
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        val target = sheet.selected
        when {
            sheet.problem is DateProblem.Refused -> Unit
            sheet.stage == DateSheetStage.Confirm && target != null -> ConfirmBody(sheet, target, booking)
            else -> PickBody(sheet, onSelect)
        }
        sheetProblemText(sheet.problem)?.let { ProblemBox(it) }
    }
}

@Composable
private fun PickBody(
    sheet: DateSheet,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Text(
            text = stringResource(Res.string.date_sheet_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        sheet.options.changesLeft?.let { left ->
            Text(
                text = pluralStringResource(Res.plurals.date_sheet_changes_left, left, left),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        DateRows(departures = sheet.options.dates, selectedId = sheet.selectedId, onSelect = onSelect)
    }
}

@Composable
private fun ConfirmBody(
    sheet: DateSheet,
    target: BookingDepartureDto,
    booking: BookingDto?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        booking?.let { SummaryRow(stringResource(Res.string.date_sheet_from), fromText(it)) }
        SummaryRow(stringResource(Res.string.date_sheet_to), toText(target))
        booking?.let { SummaryRow(stringResource(Res.string.date_sheet_seats), SeeroFormat.count(it.partySize)) }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        ConfirmLine(stringResource(Res.string.date_sheet_same_price))
        // MS-B1b: sold with no free cancellation, so it has none on any date. The server's instants are then the payment
        // time, never shown as a deadline.
        if (sheet.noFreeCancellation) {
            ConfirmLine(stringResource(Res.string.date_sheet_no_free), Modifier.testTag(DATE_SHEET_DEADLINE_TAG))
        }
        // MR-B1 pending decision (a): a move keeps the earliest free-cancellation deadline; the server says which per date.
        sheet.deadlineAfter?.takeUnless { sheet.noFreeCancellation }?.let(::cairoDateTime)?.let { at ->
            val line =
                if (sheet.deadlineEnded) {
                    stringResource(Res.string.date_sheet_free_ended, moment(at))
                } else {
                    stringResource(Res.string.date_sheet_free_until, moment(at))
                }
            ConfirmLine(line, Modifier.testTag(DATE_SHEET_DEADLINE_TAG))
        }
        ConfirmLine(stringResource(Res.string.date_sheet_new_ticket))
    }
}

/** "Sat 10 Oct, 05:00": the date the booking is on now and its bus's time, the time left to right in Arabic too. */
@Composable
private fun fromText(booking: BookingDto): String {
    val date = SeeroFormat.date(booking.date)
    val time = booking.departure?.timeLocal?.let(::timeOrNull) ?: return date
    return stringResource(Res.string.format_pair, date, SeeroFormat.ltr(SeeroFormat.time(time)))
}

/** "Sat 17 Oct · 05:00 → 22:00": the date picked and its times, as its row showed them. */
@Composable
private fun toText(target: BookingDepartureDto): String {
    val date = SeeroFormat.date(target.date)
    val from = target.departTime?.let(::timeOrNull) ?: return date
    val to = target.returnTime?.let(::timeOrNull)
    val times = if (to != null) SeeroFormat.timeRange(from, to) else SeeroFormat.ltr(SeeroFormat.time(from))
    return stringResource(Res.string.format_pair, date, times)
}

private fun timeOrNull(text: String): LocalTime? =
    try {
        LocalTime.parse(text)
    } catch (_: IllegalArgumentException) {
        null
    }

@Composable
private fun ConfirmLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)
}

@Composable
internal fun sheetProblemText(problem: DateProblem?): String? =
    when (problem) {
        DateProblem.Stale -> stringResource(Res.string.date_sheet_stale)
        DateProblem.Full -> stringResource(Res.string.date_sheet_full)
        DateProblem.Unavailable -> stringResource(Res.string.date_sheet_unavailable)
        DateProblem.NotMoved -> stringResource(Res.string.date_sheet_not_moved)
        DateProblem.Unclear -> stringResource(Res.string.date_sheet_unclear)
        is DateProblem.Refused -> dateBlockText(problem.reason)
        is DateProblem.Failed -> problem.error.localizedMessage()
        null -> null
    }

@Composable
internal fun ProblemBox(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier =
            modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(SeeroSpacing.md)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag(DATE_SHEET_PROBLEM_TAG),
    )
}

/**
 * Why the booking cannot move (the contract's `DateChangeBlock`, and the same words as a refused move's reason); one this
 * build does not know, or none, says it generically.
 */
@Composable
internal fun dateBlockText(reason: String?): String =
    stringResource(
        when (reason) {
            ApiErrorReasons.CUTOFF_PASSED -> Res.string.change_date_blocked_cutoff
            ApiErrorReasons.CHANGE_LIMIT_REACHED -> Res.string.change_date_blocked_limit
            ApiErrorReasons.PRICE_DIFFERS -> Res.string.change_date_blocked_price
            ApiErrorReasons.BOOKING_NOT_CONFIRMED -> Res.string.change_date_blocked_not_confirmed
            ApiErrorCodes.DEPARTURE_NOT_OPEN -> Res.string.change_date_blocked_not_open
            else -> Res.string.change_date_blocked_other
        },
    )

/** For tests (MR-M1). */
internal const val DATE_SHEET_CONTINUE_TAG = "date_sheet_continue"
internal const val DATE_SHEET_CONFIRM_TAG = "date_sheet_confirm"
internal const val DATE_SHEET_PROBLEM_TAG = "date_sheet_problem"
internal const val DATE_SHEET_DEADLINE_TAG = "date_sheet_deadline"
