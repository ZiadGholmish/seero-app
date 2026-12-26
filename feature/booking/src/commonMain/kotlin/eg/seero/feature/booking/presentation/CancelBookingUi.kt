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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.components.SeeroNeedsConnection
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.overlineCase
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.cancel_sheet_asked_body
import eg.seero.core.localization.generated.resources.cancel_sheet_asked_refund_how
import eg.seero.core.localization.generated.resources.cancel_sheet_body
import eg.seero.core.localization.generated.resources.cancel_sheet_confirm
import eg.seero.core.localization.generated.resources.cancel_sheet_keep
import eg.seero.core.localization.generated.resources.cancel_sheet_refund
import eg.seero.core.localization.generated.resources.cancel_sheet_refund_how
import eg.seero.core.localization.generated.resources.cancel_sheet_title
import eg.seero.core.localization.generated.resources.cancel_sheet_unclear
import eg.seero.core.localization.generated.resources.ticket_cancel_action
import eg.seero.core.localization.generated.resources.ticket_cancel_free_ended
import eg.seero.core.localization.generated.resources.ticket_cancel_free_until
import eg.seero.core.localization.generated.resources.ticket_cancel_no_free
import eg.seero.core.localization.generated.resources.ticket_cancel_reason_not_cancellable
import eg.seero.core.localization.generated.resources.ticket_cancel_reason_started
import eg.seero.core.localization.generated.resources.ticket_refund_done
import eg.seero.core.localization.generated.resources.ticket_refund_done_by
import eg.seero.core.localization.generated.resources.ticket_refund_failed
import eg.seero.core.localization.generated.resources.ticket_refund_none
import eg.seero.core.localization.generated.resources.ticket_refund_on_way
import eg.seero.core.localization.generated.resources.ticket_refund_on_way_by
import eg.seero.core.localization.generated.resources.ticket_refund_staff
import eg.seero.core.localization.generated.resources.ticket_value_comma
import eg.seero.core.localization.localizedMessage
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.feature.booking.model.BookingCancellationDto
import eg.seero.feature.booking.model.BookingCancellationQuoteDto
import kotlinx.datetime.LocalDateTime
import org.jetbrains.compose.resources.stringResource

/*
 * The cancel flow's parts on the booking's details (M6-M1): the way in under the ticket's actions, the confirm sheet,
 * and the refund the server approved once it is cancelled. Every amount, tier, status and date is the server's.
 */

/**
 * Under the details' actions, last (a step back, never coral): for a booking the server says can be cancelled, the
 * free-cancellation line and an outlined "Cancel booking" in the error colour; for one it says cannot, why not.
 */
@Composable
internal fun CancelEntry(
    offer: CancelOffer,
    onCancel: () -> Unit,
    /** False offline (MO-M3): the cancel needs the server, so the button is disabled and says why; never queued. */
    online: Boolean = true,
) {
    val quote = (offer as? CancelOffer.Quoted)?.quote ?: return
    if (!quote.cancellable) {
        refusalLine(quote.reason)?.let { CancelLine(it, Modifier.testTag(TICKET_CANCEL_REASON_TAG)) }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        deadlineLine(quote)?.let { CancelLine(it, Modifier.testTag(TICKET_CANCEL_DEADLINE_TAG)) }
        val error = if (online) MaterialTheme.colorScheme.error else SeeroTheme.colors.onSurfaceDisabled
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = SeeroSize.touchTarget)
                    .clip(SeeroTheme.shapes.full)
                    .border(SeeroBorder.hairline, error, SeeroTheme.shapes.full)
                    .clickable(enabled = online, role = Role.Button, onClick = onCancel)
                    .testTag(TICKET_CANCEL_TAG)
                    .padding(horizontal = SeeroSpacing.xl, vertical = SeeroSpacing.md),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(Res.string.ticket_cancel_action), style = MaterialTheme.typography.titleSmall, color = error)
        }
        if (!online) SeeroNeedsConnection()
    }
}

/**
 * "Cancel this booking?": while open. Busy (no swipe away) while the cancel is on its way. [asked]: the booking's date has
 * too few bookings and asks its travellers to move or cancel (ML-M1). It sells no more seats, and staff may pay the refund
 * back by hand, without a day, so the sheet says neither that the seats are sold again nor when the money comes.
 */
@Composable
internal fun CancelSheetHost(
    sheet: CancelSheet,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    offline: Boolean = false,
    asked: Boolean = false,
) {
    SeeroBottomSheet(props = cancelProps(sheet, onConfirm, onDismiss, offline)) { CancelBody(sheet, offline, asked) }
}

/** The sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun CancelSheetContent(
    sheet: CancelSheet,
    offline: Boolean = false,
    asked: Boolean = false,
) {
    SeeroBottomSheetContent(cancelProps(sheet, {}, {}, offline)) { CancelBody(sheet, offline, asked) }
}

@Composable
private fun cancelProps(
    sheet: CancelSheet,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    offline: Boolean,
): SeeroBottomSheet.Props {
    val refused = sheet.problem is CancelProblem.Refused
    val confirm =
        when (sheet.problem) {
            // The fresh quote could not be read: try that again; nothing is sent on the old one.
            is CancelProblem.QuoteFailed -> stringResource(Res.string.action_retry)
            // Couldn't tell: the same cancel again, with the same key.
            CancelProblem.Unclear -> stringResource(Res.string.action_retry)
            else -> stringResource(Res.string.cancel_sheet_confirm)
        }
    return SeeroBottomSheet.Props(
        title = stringResource(Res.string.cancel_sheet_title),
        onDismiss = onDismiss,
        dismissible = !sheet.sending,
        // After a "no" there is nothing left to confirm: only the way out.
        actions =
            if (refused) {
                emptyList()
            } else {
                listOf(
                    SeeroBottomSheet.Action(
                        text = confirm,
                        style = SeeroBottomSheet.Action.Style.Destructive,
                        onClick = onConfirm,
                        loading = sheet.sending || sheet.checking,
                        // Offline (MO-M3) nothing can be sent: disabled, the body says why. A cancel already on its way
                        // keeps its spinner (its answer, or the lack of one, is handled as before).
                        enabled = !offline && (sheet.canConfirm || (sheet.problem is CancelProblem.QuoteFailed && !sheet.checking)),
                        testTag = CANCEL_CONFIRM_TAG,
                    ),
                )
            },
        cancel =
            SeeroBottomSheet.Action(
                text = stringResource(Res.string.cancel_sheet_keep),
                onClick = onDismiss,
                enabled = !sheet.sending,
                testTag = CANCEL_KEEP_TAG,
            ),
    )
}

@Composable
private fun ColumnScope.CancelBody(
    sheet: CancelSheet,
    offline: Boolean,
    asked: Boolean,
) {
    val quote = sheet.quote
    Text(
        stringResource(if (asked) Res.string.cancel_sheet_asked_body else Res.string.cancel_sheet_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    RefundAmount(stringResource(Res.string.cancel_sheet_refund), quote.suggestedRefund, Modifier.testTag(CANCEL_REFUND_TAG))
    deadlineLine(quote)?.let {
        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    // "When to expect your money" only when there is money to expect (review #2): never under the server's 0.
    if (quote.suggestedRefund.exactPiastres > 0) {
        Text(
            stringResource(if (asked) Res.string.cancel_sheet_asked_refund_how else Res.string.cancel_sheet_refund_how),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val problem =
        when (val p = sheet.problem) {
            null -> null
            CancelProblem.Unclear -> stringResource(Res.string.cancel_sheet_unclear)
            is CancelProblem.Refused -> refusalLine(p.reason) ?: stringResource(Res.string.ticket_cancel_reason_not_cancellable)
            is CancelProblem.QuoteFailed -> p.error.localizedMessage()
            is CancelProblem.Failed -> p.error.localizedMessage()
        }
    problem?.let {
        Text(
            it,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag(CANCEL_PROBLEM_TAG),
        )
    }
    if (offline && !sheet.sending) SeeroNeedsConnection()
}

/** "You get back · 900 EGP" as one row on the sheet's ground: the server's amount, formatted only. */
@Composable
internal fun RefundAmount(
    key: String,
    money: MoneyDto,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = SeeroSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Text(
            key.overlineCase(SeeroTheme.locale.isArabic),
            style = SeeroTheme.type.overline,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            SeeroFormat.money(money.amount, money.amountPiastres, money.currencyCode, SeeroTheme.locale.isArabic),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Under a cancelled booking's refund row: where the money is, from `refundStatus` and `expectedBy` as served. No status
 * (nothing approved) is "no refund"; REQUESTED without a date waits for staff; an unknown status says it is on its way.
 */
@Composable
internal fun refundStatusLine(cancellation: BookingCancellationDto): String {
    // The contract's "day to expect the money": its Cairo date only (the time is the day's start, nothing to read).
    val by = cairoDateTime(cancellation.expectedBy)?.let { SeeroFormat.date(it.date) }
    return when (cancellation.refundStatus) {
        null -> stringResource(Res.string.ticket_refund_none)
        REFUND_SUCCEEDED ->
            by?.let { stringResource(Res.string.ticket_refund_done_by, it) }
                ?: stringResource(Res.string.ticket_refund_done)
        REFUND_FAILED -> stringResource(Res.string.ticket_refund_failed)
        REFUND_REQUESTED ->
            by?.let { stringResource(Res.string.ticket_refund_on_way_by, it) }
                ?: stringResource(Res.string.ticket_refund_staff)
        else -> by?.let { stringResource(Res.string.ticket_refund_on_way_by, it) } ?: stringResource(Res.string.ticket_refund_on_way)
    }
}

/**
 * "Free cancellation until Thu 20 Nov, 05:00" (FULL), "… ended …" (NONE), or "This booking has no free cancellation"
 * (MS-B1b, no time: the server's instant is then only the payment time); nothing for any other tier.
 */
@Composable
private fun deadlineLine(quote: BookingCancellationQuoteDto): String? =
    when (val deadline = quote.cancelDeadline) {
        is CancelDeadline.Until -> stringResource(Res.string.ticket_cancel_free_until, moment(deadline.at))
        is CancelDeadline.Ended -> stringResource(Res.string.ticket_cancel_free_ended, moment(deadline.at))
        CancelDeadline.NoFreeCancellation -> stringResource(Res.string.ticket_cancel_no_free)
        null -> null
    }

/** Why the server says no; null for no reason (an already cancelled booking says so in its header). */
@Composable
private fun refusalLine(reason: String?): String? =
    when (reason) {
        ApiErrorReasons.DEPARTURE_STARTED -> stringResource(Res.string.ticket_cancel_reason_started)
        ApiErrorReasons.BOOKING_NOT_CANCELLABLE -> stringResource(Res.string.ticket_cancel_reason_not_cancellable)
        else -> null
    }

/** "Thu 20 Nov, 05:00", the time left to right in Arabic too. */
@Composable
internal fun moment(at: LocalDateTime): String =
    stringResource(Res.string.ticket_value_comma, SeeroFormat.date(at.date), SeeroFormat.ltr(SeeroFormat.time(at.time)))

@Composable
private fun CancelLine(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth(),
    )
}

// openapi `BookingCancellation.refundStatus` values this file names.
private const val REFUND_REQUESTED = "REQUESTED"
private const val REFUND_SUCCEEDED = "SUCCEEDED"
private const val REFUND_FAILED = "FAILED"

/** openapi `BookingCancellation.initiator` for the traveller's own cancel. */
internal const val INITIATOR_CUSTOMER = "CUSTOMER"

/** For tests (M6-M1). */
internal const val TICKET_CANCEL_TAG = "ticket_cancel"
internal const val TICKET_CANCEL_DEADLINE_TAG = "ticket_cancel_deadline"
internal const val TICKET_CANCEL_REASON_TAG = "ticket_cancel_reason"
internal const val TICKET_REFUND_TAG = "ticket_refund"
internal const val TICKET_REFUND_STATUS_TAG = "ticket_refund_status"
internal const val CANCEL_CONFIRM_TAG = "cancel_confirm"
internal const val CANCEL_KEEP_TAG = "cancel_keep"
internal const val CANCEL_REFUND_TAG = "cancel_refund"
internal const val CANCEL_PROBLEM_TAG = "cancel_problem"
