package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.currentAppLanguage
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.host_amount_minus
import eg.seero.core.localization.generated.resources.host_balance_as_of
import eg.seero.core.localization.generated.resources.host_balance_label
import eg.seero.core.localization.generated.resources.host_balance_minus_note
import eg.seero.core.localization.generated.resources.host_commission_cash_charged
import eg.seero.core.localization.generated.resources.host_commission_cash_waived
import eg.seero.core.localization.generated.resources.host_commission_fixed
import eg.seero.core.localization.generated.resources.host_commission_hint
import eg.seero.core.localization.generated.resources.host_commission_other
import eg.seero.core.localization.generated.resources.host_commission_percent
import eg.seero.core.localization.generated.resources.host_commission_source_default
import eg.seero.core.localization.generated.resources.host_commission_source_host
import eg.seero.core.localization.generated.resources.host_day_time
import eg.seero.core.localization.generated.resources.host_earnings_body
import eg.seero.core.localization.generated.resources.host_earnings_title
import eg.seero.core.localization.generated.resources.host_event_after_trip_refund
import eg.seero.core.localization.generated.resources.host_event_after_trip_refund_adjusted
import eg.seero.core.localization.generated.resources.host_event_cancellation
import eg.seero.core.localization.generated.resources.host_event_cancellation_adjusted
import eg.seero.core.localization.generated.resources.host_event_collect
import eg.seero.core.localization.generated.resources.host_event_guide_fee
import eg.seero.core.localization.generated.resources.host_event_guide_fee_in_payout
import eg.seero.core.localization.generated.resources.host_event_host_collected
import eg.seero.core.localization.generated.resources.host_event_other
import eg.seero.core.localization.generated.resources.host_event_payout
import eg.seero.core.localization.generated.resources.host_event_payout_voided
import eg.seero.core.localization.generated.resources.host_line_moved_at
import eg.seero.core.localization.generated.resources.host_line_sent_on
import eg.seero.core.localization.generated.resources.host_line_taken_back_on
import eg.seero.core.localization.generated.resources.host_line_trip_on
import eg.seero.core.localization.generated.resources.host_money_guide_fees
import eg.seero.core.localization.generated.resources.host_month_next
import eg.seero.core.localization.generated.resources.host_month_previous
import eg.seero.core.localization.generated.resources.host_payout_for_dates
import eg.seero.core.localization.generated.resources.host_payout_method_bank
import eg.seero.core.localization.generated.resources.host_payout_method_instapay
import eg.seero.core.localization.generated.resources.host_payout_method_other
import eg.seero.core.localization.generated.resources.host_payout_reference
import eg.seero.core.localization.generated.resources.host_payout_sent_on
import eg.seero.core.localization.generated.resources.host_payout_status_other
import eg.seero.core.localization.generated.resources.host_payout_status_paid
import eg.seero.core.localization.generated.resources.host_payout_status_void
import eg.seero.core.localization.generated.resources.host_payout_voided_at
import eg.seero.core.localization.generated.resources.host_payouts_body
import eg.seero.core.localization.generated.resources.host_payouts_empty
import eg.seero.core.localization.generated.resources.host_payouts_failed
import eg.seero.core.localization.generated.resources.host_payouts_hint
import eg.seero.core.localization.generated.resources.host_payouts_title
import eg.seero.core.localization.generated.resources.host_statement_closing
import eg.seero.core.localization.generated.resources.host_statement_commission
import eg.seero.core.localization.generated.resources.host_statement_empty
import eg.seero.core.localization.generated.resources.host_statement_gross
import eg.seero.core.localization.generated.resources.host_statement_guide_fees_hint
import eg.seero.core.localization.generated.resources.host_statement_guide_fees_title
import eg.seero.core.localization.generated.resources.host_statement_hint
import eg.seero.core.localization.generated.resources.host_statement_lines_title
import eg.seero.core.localization.generated.resources.host_statement_month_failed
import eg.seero.core.localization.generated.resources.host_statement_net
import eg.seero.core.localization.generated.resources.host_statement_opening
import eg.seero.core.localization.generated.resources.host_statement_payouts
import eg.seero.core.localization.generated.resources.host_statement_refunds
import eg.seero.core.localization.generated.resources.host_statement_title
import eg.seero.core.localization.generated.resources.host_suspended_banner
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.hostworkspace.data.PayoutLoadException
import eg.seero.feature.hostworkspace.model.HostBalanceNowDto
import eg.seero.feature.hostworkspace.model.HostCommissionTermsDto
import eg.seero.feature.hostworkspace.model.HostMoneyDto
import eg.seero.feature.hostworkspace.model.HostPayoutDto
import eg.seero.feature.hostworkspace.model.HostStatementDto
import eg.seero.feature.hostworkspace.model.HostStatementEntryType
import eg.seero.feature.hostworkspace.model.HostStatementGuideFeeDto
import eg.seero.feature.hostworkspace.model.HostStatementLineDto
import eg.seero.feature.hostworkspace.presentation.components.cairoMoment
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

internal class HostEarningsActions(
    /** The month on show and the payouts, again. */
    val onRetry: () -> Unit = {},
    val onPreviousMonth: () -> Unit = {},
    val onNextMonth: () -> Unit = {},
)

/**
 * The Earnings tab (M6-M2), one scroll: what Seero owes the host now and the commission terms (the same whatever the
 * month), then one Cairo month's statement (switcher, figures from opening to closing, each money event), then the
 * payouts Seero sent, paged. Read only. [suspended]: the banner a suspended host sees above it (M6-W4's).
 * Every amount is the server's, formatted to the piastre ([SeeroFormat.money]); nothing is added up here (rule 6).
 */
@Composable
internal fun HostEarningsPane(
    state: HostEarningsUiState,
    payouts: LazyPagingItems<HostPayoutDto>,
    actions: HostEarningsActions,
    suspended: Boolean,
    modifier: Modifier = Modifier,
) {
    val statement = state.statement
    val error = state.error
    when {
        statement == null && error == null -> SeeroLoadingView(modifier)
        statement == null && error != null ->
            Column(modifier) {
                if (suspended) SuspendedBanner(Modifier.padding(horizontal = SeeroSpacing.gutter))
                FullPageError(error, actions.onRetry, Modifier.weight(1f))
            }
        statement != null -> {
            val arabic = currentAppLanguage == AppLanguage.ARABIC
            LazyColumn(
                modifier = modifier.fillMaxWidth().testTag(EARNINGS_LIST_TAG),
                contentPadding = PaddingValues(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, bottom = SeeroSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
            ) {
                if (suspended) item(key = KEY_BANNER, contentType = KEY_BANNER) { SuspendedBanner() }
                item(key = KEY_HEADER, contentType = KEY_HEADER) {
                    PaneHeading(stringResource(Res.string.host_earnings_title), stringResource(Res.string.host_earnings_body), large = true)
                }
                statement.balance?.let { balance ->
                    item(key = KEY_BALANCE, contentType = KEY_BALANCE) { BalanceCard(balance, arabic) }
                }
                statement.commission?.let { terms ->
                    item(key = KEY_TERMS, contentType = KEY_TERMS) { CommissionCard(terms, arabic) }
                }
                item(key = KEY_MONTH, contentType = KEY_MONTH) { MonthSwitcher(state, statement, actions) }
                monthSection(state, statement, actions, arabic)
                payoutSection(payouts, arabic)
            }
        }
    }
}

@Composable
private fun FullPageError(
    error: AppError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // M6-M4: the statement could not be read for want of a network.
    if (error.isOffline) {
        SeeroNoConnectionView(onRetry = onRetry, modifier = modifier)
    } else {
        SeeroErrorView(
            message = error.localizedMessage(),
            retryLabel = stringResource(Res.string.action_retry),
            onRetry = if (error.isRetryable) onRetry else null,
            modifier = modifier,
        )
    }
}

/** M6-W4's banner: suspended, and what is still open to the host. */
@Composable
internal fun SuspendedBanner(modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = SeeroSpacing.sm)
                .clip(SeeroTheme.shapes.large)
                .background(MaterialTheme.colorScheme.secondaryContainer)
                .padding(SeeroSpacing.md)
                .testTag(SUSPENDED_BANNER_TAG),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Icon(
            SeeroIcons.Block.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(SeeroSize.iconMedium),
        )
        Text(
            stringResource(Res.string.host_suspended_banner),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun PaneHeading(
    title: String,
    body: String,
    large: Boolean = false,
) {
    Column(Modifier.padding(top = SeeroSpacing.sm), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        Text(
            text = title,
            style = if (large) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(text = body, style = MaterialTheme.typography.bodyMedium, color = SeeroTheme.colors.onSurfaceSecondary)
    }
}

/** What Seero owes the host now (`balance`): the figure first, when it was read, and what a minus means. */
@Composable
private fun BalanceCard(
    balance: HostBalanceNowDto,
    arabic: Boolean,
) {
    val content = MaterialTheme.colorScheme.onPrimaryContainer
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(SeeroSpacing.lg)
                .semantics(mergeDescendants = true) {}
                .testTag(BALANCE_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Icon(SeeroIcons.Payments.outlined(), contentDescription = null, tint = content, modifier = Modifier.size(SeeroSize.iconMedium))
            Text(stringResource(Res.string.host_balance_label), style = MaterialTheme.typography.labelLarge, color = content)
        }
        Text(
            text = money(balance.amount, arabic),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = content,
            modifier = Modifier.spokenMoney(balance.amount, arabic),
        )
        balance.asOf?.let(::parseInstant)?.let {
            Text(
                stringResource(Res.string.host_balance_as_of, cairoMoment(it)),
                style = MaterialTheme.typography.bodySmall,
                color = content,
            )
        }
        if (balance.amount.negative) {
            Text(stringResource(Res.string.host_balance_minus_note), style = MaterialTheme.typography.bodySmall, color = content)
        }
    }
}

/**
 * The terms Seero applies now. PERCENT_PER_SEAT is a percentage of each booking's total (not per seat, whatever its
 * name); FIXED_PER_BOOKING a fee per booking, cut to the booking's total; a type this build does not know shows no
 * figure. Then whose deal it is and whether a cash booking pays it.
 */
@Composable
private fun CommissionCard(
    terms: HostCommissionTermsDto,
    arabic: Boolean,
) {
    val percent = terms.percent
    val fee = terms.fee
    val headline =
        when {
            terms.type == HostCommissionTermsDto.PERCENT_PER_SEAT && percent != null ->
                stringResource(Res.string.host_commission_percent, SeeroFormat.ltr(SeeroFormat.percent(percent)))
            terms.type == HostCommissionTermsDto.FIXED_PER_BOOKING && fee != null ->
                stringResource(Res.string.host_commission_fixed, money(fee, arabic))
            else -> stringResource(Res.string.host_commission_other)
        }
    val source =
        when (terms.source) {
            HostCommissionTermsDto.SOURCE_HOST -> Res.string.host_commission_source_host
            HostCommissionTermsDto.SOURCE_DEFAULT -> Res.string.host_commission_source_default
            // A value this build does not know says nothing rather than a guess about whose deal it is.
            else -> null
        }
    val cash =
        when (terms.cashBookings) {
            HostCommissionTermsDto.CASH_CHARGED -> Res.string.host_commission_cash_charged
            HostCommissionTermsDto.CASH_WAIVED -> Res.string.host_commission_cash_waived
            else -> null
        }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.lg)
                .testTag(COMMISSION_TAG),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Icon(
            SeeroIcons.Sell.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.iconLarge),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(headline, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            source?.let {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = SeeroTheme.colors.onSurfaceSecondary,
                )
            }
            cash?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = SeeroTheme.colors.onSurfaceSecondary) }
            // Why an older line may not match today's terms.
            Text(
                stringResource(Res.string.host_commission_hint),
                style = MaterialTheme.typography.bodySmall,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        }
    }
}

/** ‹ November 2026 ›: the month is the server's (`from`), never the device's; there is nothing after this month. */
@Composable
private fun MonthSwitcher(
    state: HostEarningsUiState,
    statement: HostStatementDto,
    actions: HostEarningsActions,
) {
    val shown = state.period ?: statement.period
    val label =
        (if (shown == statement.period) statement.from else "$shown$FIRST_OF_MONTH")
            .let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?.let { SeeroFormat.monthYear(it) } ?: shown
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = SeeroSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = actions.onPreviousMonth, enabled = state.canGoBack, modifier = Modifier.testTag(MONTH_PREVIOUS_TAG)) {
            // Auto-mirrored: points to the start in either direction, as "back in time".
            Icon(SeeroIcons.ArrowBack.outlined(), contentDescription = stringResource(Res.string.host_month_previous))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }.testTag(MONTH_LABEL_TAG),
        )
        IconButton(onClick = actions.onNextMonth, enabled = state.canGoForward, modifier = Modifier.testTag(MONTH_NEXT_TAG)) {
            Icon(SeeroIcons.ArrowForward.outlined(), contentDescription = stringResource(Res.string.host_month_next))
        }
    }
}

/** The month asked for: loading, failed, or its figures and lines (never another month's under its name). */
private fun LazyListScope.monthSection(
    state: HostEarningsUiState,
    statement: HostStatementDto,
    actions: HostEarningsActions,
    arabic: Boolean,
) {
    val error = state.error
    when {
        // A refresh of the month on show keeps it on screen; only another month waits behind the spinner.
        state.current -> {
            // A failed re-read of the month on show: its last answer stays, with a way to try again.
            if (error != null && !state.loading) {
                item(key = KEY_MONTH_FAILED, contentType = KEY_RETRY) { InlineRetry(monthFailure(error), actions.onRetry) }
            }
            item(key = KEY_FIGURES, contentType = KEY_FIGURES) { FiguresCard(statement, arabic) }
            item(key = KEY_LINES_HEADER, contentType = KEY_LINES_HEADER) {
                Text(
                    stringResource(Res.string.host_statement_lines_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = SeeroSpacing.sm).semantics { heading() },
                )
            }
            // MGP-B2: a month with only guide fees is not empty; its lines are in their own group below.
            if (statement.lines.isEmpty() && statement.guideFees.isEmpty()) {
                item(key = KEY_LINES_EMPTY, contentType = KEY_QUIET) { QuietLine(stringResource(Res.string.host_statement_empty)) }
            }
            // Lines carry no id, and two can share a moment, type and booking: the index keeps every key unique.
            itemsIndexed(
                statement.lines,
                key = { index, line -> "${statement.period}:$index:${line.entryType}:${line.bookingId}" },
                contentType = { _, _ -> KEY_LINE },
            ) { _, line -> LineCard(line, arabic) }
            guideFeeSection(statement, arabic)
        }
        state.loading -> item(key = KEY_MONTH_LOADING, contentType = KEY_PROGRESS) { Progress() }
        error != null ->
            item(key = KEY_MONTH_FAILED, contentType = KEY_RETRY) {
                InlineRetry(monthFailure(error), actions.onRetry)
            }
    }
}

@Composable
private fun monthFailure(error: AppError): String =
    if (error.isOffline) stringResource(Res.string.host_statement_month_failed) else error.localizedMessage()

/** The month's figures as the web's: opening, what moved, closing (emphasised), and how closing is meant. */
@Composable
private fun FiguresCard(
    statement: HostStatementDto,
    arabic: Boolean,
) {
    val label =
        runCatching { LocalDate.parse(statement.from) }.getOrNull()?.let { SeeroFormat.monthYear(it) } ?: statement.period
    val totals = statement.totals
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.lg)
                .testTag(FIGURES_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Text(
            stringResource(Res.string.host_statement_title, label),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Figure(Res.string.host_statement_opening, statement.opening, arabic)
        Figure(Res.string.host_statement_gross, totals.gross, arabic)
        Figure(Res.string.host_statement_commission, totals.commission, arabic)
        Figure(Res.string.host_statement_refunds, totals.refunds, arabic)
        // MGP-B2: out of what Seero owes, before payouts (a server older than MGP-B2 sends none).
        totals.guideFees?.takeUnless { it.zero }?.let { Figure(Res.string.host_money_guide_fees, it, arabic) }
        Figure(Res.string.host_statement_payouts, totals.payouts, arabic)
        Figure(Res.string.host_statement_net, totals.net, arabic)
        Figure(Res.string.host_statement_closing, statement.closing, arabic, emphasis = true)
        Text(
            stringResource(Res.string.host_statement_hint),
            style = MaterialTheme.typography.bodySmall,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
    }
}

@Composable
private fun Figure(
    label: StringResource,
    amount: HostMoneyDto,
    arabic: Boolean,
    emphasis: Boolean = false,
    small: Boolean = false,
) {
    val style =
        when {
            emphasis -> MaterialTheme.typography.titleSmall
            small -> MaterialTheme.typography.bodySmall
            else -> MaterialTheme.typography.bodyMedium
        }
    // One TalkBack stop per row: its label, then its amount.
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            stringResource(label),
            style = style,
            color = if (emphasis) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            money(amount, arabic),
            style = style,
            fontWeight = if (emphasis) FontWeight.Bold else null,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.spokenMoney(amount, arabic),
        )
    }
}

/**
 * One money event: what it was and its effect on what the host is owed; the day it counts on (the trip's date for a
 * booking's money, the day it was sent for a payout, M6-B8b) and the trip; the booking and when the money moved; then
 * its parts that are not zero.
 */
@Composable
private fun LineCard(
    line: HostStatementLineDto,
    arabic: Boolean,
) {
    val payout = line.entryType == HostStatementEntryType.PAYOUT || line.entryType == HostStatementEntryType.PAYOUT_VOIDED
    val moved = parseInstant(line.occurredAt)
    val tripDate = line.departureDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    // A booking's money counts on its trip's date; a payout's (or a line without one) on the moment it moved, which
    // then needs no "Money moved" of its own.
    val byTripDate = !payout && tripDate != null
    val countsOn =
        when {
            byTripDate && tripDate != null -> stringResource(Res.string.host_line_trip_on, SeeroFormat.date(tripDate))
            moved == null -> null
            line.entryType == HostStatementEntryType.PAYOUT_VOIDED ->
                stringResource(Res.string.host_line_taken_back_on, cairoMoment(moved))
            else -> stringResource(Res.string.host_line_sent_on, cairoMoment(moved))
        }
    val muted = SeeroTheme.colors.onSurfaceSecondary
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.lg)
                // One TalkBack stop per money event: what it was, its effect, when, and its parts.
                .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md), verticalAlignment = Alignment.Top) {
            Text(
                stringResource(eventWord(line.entryType)),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                money(line.hostAmount, arabic),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.spokenMoney(line.hostAmount, arabic),
            )
        }
        val where = listOfNotNull(countsOn, line.tripTitle)
        if (where.isNotEmpty()) {
            Text(
                if (where.size == 2) stringResource(Res.string.host_day_time, where[0], where[1]) else where[0],
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val booking = line.bookingRef?.let(SeeroFormat::ltr)
        val movedAt = moved?.takeIf { byTripDate }?.let { stringResource(Res.string.host_line_moved_at, cairoMoment(it)) }
        val detail = listOfNotNull(booking, movedAt)
        if (detail.isNotEmpty()) {
            Text(
                if (detail.size == 2) stringResource(Res.string.host_day_time, detail[0], detail[1]) else detail[0],
                style = MaterialTheme.typography.bodySmall,
                color = muted,
            )
        }
        Column(Modifier.padding(top = SeeroSpacing.xs), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            if (!line.gross.zero) Figure(Res.string.host_statement_gross, line.gross, arabic, small = true)
            if (!line.commission.zero) Figure(Res.string.host_statement_commission, line.commission, arabic, small = true)
            if (!line.refund.zero) Figure(Res.string.host_statement_refunds, line.refund, arabic, small = true)
            if (!line.payout.zero) Figure(Res.string.host_statement_payouts, line.payout, arabic, small = true)
        }
    }
}

/**
 * The month's guide fee lines (MGP-B2, `HostStatement.guideFees`), apart from the bookings' lines as the console has
 * them (MGP-W1): a fee charged on the date's last day, and the payout that took it out of the transfer.
 */
private fun LazyListScope.guideFeeSection(
    statement: HostStatementDto,
    arabic: Boolean,
) {
    if (statement.guideFees.isEmpty()) return
    item(key = KEY_GUIDE_FEES_HEADER, contentType = KEY_GUIDE_FEES_HEADER) {
        Column(Modifier.padding(top = SeeroSpacing.sm), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                stringResource(Res.string.host_statement_guide_fees_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(Res.string.host_statement_guide_fees_hint),
                style = MaterialTheme.typography.bodySmall,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        }
    }
    // No id on a line, and a fee and its payout share the assignment: the index keeps every key unique.
    itemsIndexed(
        statement.guideFees,
        key = { index, line -> "${statement.period}:guide:$index:${line.entryType}:${line.assignmentId}" },
        contentType = { _, _ -> KEY_GUIDE_FEE },
    ) { _, line -> GuideFeeCard(line, arabic) }
}

/**
 * One guide fee line: what it was (a fee, or taken from a payout) and its effect on what the host is owed; the day it
 * counts on (the trip's date for a fee, the day it moved for a payout) and the trip; then its parts that are not zero.
 */
@Composable
private fun GuideFeeCard(
    line: HostStatementGuideFeeDto,
    arabic: Boolean,
) {
    val payout = line.entryType == HostStatementEntryType.PAYOUT || line.entryType == HostStatementEntryType.PAYOUT_VOIDED
    val moved = parseInstant(line.occurredAt)
    val tripDate = line.departureDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val countsOn =
        when {
            !payout && tripDate != null -> stringResource(Res.string.host_line_trip_on, SeeroFormat.date(tripDate))
            moved == null -> null
            line.entryType == HostStatementEntryType.PAYOUT_VOIDED ->
                stringResource(Res.string.host_line_taken_back_on, cairoMoment(moved))
            else -> stringResource(Res.string.host_line_sent_on, cairoMoment(moved))
        }
    val event =
        when (line.entryType) {
            HostStatementEntryType.GUIDE_FEE -> Res.string.host_event_guide_fee
            HostStatementEntryType.PAYOUT -> Res.string.host_event_guide_fee_in_payout
            HostStatementEntryType.PAYOUT_VOIDED -> Res.string.host_event_payout_voided
            else -> Res.string.host_event_other
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.lg)
                .testTag(GUIDE_FEE_LINE_TAG)
                // One TalkBack stop per line: what it was, its effect, when, and its parts.
                .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md), verticalAlignment = Alignment.Top) {
            Text(
                stringResource(event),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                money(line.hostAmount, arabic),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.spokenMoney(line.hostAmount, arabic),
            )
        }
        val where = listOfNotNull(countsOn, line.tripTitle)
        if (where.isNotEmpty()) {
            Text(
                if (where.size == 2) stringResource(Res.string.host_day_time, where[0], where[1]) else where[0],
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(Modifier.padding(top = SeeroSpacing.xs), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            if (!line.guideFee.zero) Figure(Res.string.host_money_guide_fees, line.guideFee, arabic, small = true)
            if (!line.payout.zero) Figure(Res.string.host_statement_payouts, line.payout, arabic, small = true)
        }
    }
}

/** A money event in the host's words; a value newer than this build is a generic "money movement". */
private fun eventWord(type: String): StringResource =
    when (type) {
        HostStatementEntryType.COLLECT -> Res.string.host_event_collect
        HostStatementEntryType.HOST_COLLECTED -> Res.string.host_event_host_collected
        HostStatementEntryType.CANCELLATION -> Res.string.host_event_cancellation
        HostStatementEntryType.CANCELLATION_ADJUSTED -> Res.string.host_event_cancellation_adjusted
        HostStatementEntryType.AFTER_TRIP_REFUND -> Res.string.host_event_after_trip_refund
        HostStatementEntryType.AFTER_TRIP_REFUND_ADJUSTED -> Res.string.host_event_after_trip_refund_adjusted
        HostStatementEntryType.PAYOUT -> Res.string.host_event_payout
        HostStatementEntryType.PAYOUT_VOIDED -> Res.string.host_event_payout_voided
        else -> Res.string.host_event_other
    }

/** The payouts, newest sent first, a page at a time; their own loading, empty and failed states. */
private fun LazyListScope.payoutSection(
    payouts: LazyPagingItems<HostPayoutDto>,
    arabic: Boolean,
) {
    item(key = KEY_PAYOUTS_HEADER, contentType = KEY_PAYOUTS_HEADER) {
        PaneHeading(stringResource(Res.string.host_payouts_title), stringResource(Res.string.host_payouts_body))
    }
    when (val refresh = payouts.loadState.refresh) {
        is LoadState.Loading ->
            if (payouts.itemCount == 0) item(key = KEY_PAYOUTS_LOADING, contentType = KEY_PROGRESS) { Progress() }
        is LoadState.Error ->
            item(key = KEY_PAYOUTS_FAILED, contentType = KEY_RETRY) { InlineRetry(payoutFailure(refresh.error), payouts::retry) }
        is LoadState.NotLoading ->
            if (payouts.itemCount == 0) {
                item(key = KEY_PAYOUTS_EMPTY, contentType = KEY_QUIET) { QuietLine(stringResource(Res.string.host_payouts_empty)) }
            }
    }
    items(
        count = payouts.itemCount,
        key = payouts.itemKey { it.id },
        contentType = payouts.itemContentType { KEY_PAYOUT },
    ) { index -> payouts[index]?.let { PayoutCard(it, arabic) } }
    when (val append = payouts.loadState.append) {
        is LoadState.Loading -> item(key = KEY_PAYOUTS_MORE, contentType = KEY_PROGRESS) { Progress() }
        is LoadState.Error ->
            item(key = KEY_PAYOUTS_MORE_FAILED, contentType = KEY_RETRY) { InlineRetry(payoutFailure(append.error), payouts::retry) }
        is LoadState.NotLoading -> Unit
    }
    item(key = KEY_PAYOUTS_HINT, contentType = KEY_QUIET) {
        Text(
            stringResource(Res.string.host_payouts_hint),
            style = MaterialTheme.typography.bodySmall,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
    }
}

@Composable
private fun payoutFailure(error: Throwable): String {
    val appError = (error as? PayoutLoadException)?.error
    return if (appError == null || appError.isOffline) stringResource(Res.string.host_payouts_failed) else appError.localizedMessage()
}

/** One payout: amount and status (VOID: taken back, and when), sent on, how, its reference, and the dates it paid. */
@Composable
private fun PayoutCard(
    payout: HostPayoutDto,
    arabic: Boolean,
) {
    val void = payout.status == HostPayoutDto.VOID
    val status =
        when (payout.status) {
            HostPayoutDto.PAID -> SeeroBadge.Props(stringResource(Res.string.host_payout_status_paid), SeeroBadge.Tone.Success)
            HostPayoutDto.VOID -> SeeroBadge.Props(stringResource(Res.string.host_payout_status_void), SeeroBadge.Tone.Error)
            // A status newer than this build is never shown as sent.
            else -> SeeroBadge.Props(stringResource(Res.string.host_payout_status_other), SeeroBadge.Tone.Secondary)
        }
    val method =
        when (payout.method) {
            HostPayoutDto.BANK -> stringResource(Res.string.host_payout_method_bank)
            HostPayoutDto.INSTAPAY -> stringResource(Res.string.host_payout_method_instapay)
            // A way this build does not know: a generic word, never the raw code.
            else -> stringResource(Res.string.host_payout_method_other)
        }
    val sentOn = runCatching { LocalDate.parse(payout.paidOn) }.getOrNull()?.let { SeeroFormat.dayMonthYear(it) } ?: payout.paidOn
    val muted = SeeroTheme.colors.onSurfaceSecondary
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.lg)
                .semantics(mergeDescendants = true) {}
                .testTag(payoutTag(payout.id)),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            Text(
                money(payout.amount, arabic),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                // A payout taken back is not money the host has: shown, but quietened.
                color = if (void) muted else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            SeeroBadge(props = status)
        }
        Text(
            stringResource(Res.string.host_payout_sent_on, sentOn, method),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            stringResource(Res.string.host_payout_reference, SeeroFormat.ltr(payout.reference)),
            style = MaterialTheme.typography.bodySmall,
            color = muted,
        )
        if (void) {
            payout.voidedAt?.let(::parseInstant)?.let {
                Text(
                    stringResource(Res.string.host_payout_voided_at, cairoMoment(it)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        payout.departures.forEach { departure ->
            val date = departure.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { SeeroFormat.date(it) }
            val what = listOfNotNull(date, departure.tripTitle)
            if (what.isNotEmpty()) {
                val text = if (what.size == 2) stringResource(Res.string.host_day_time, what[0], what[1]) else what[0]
                Text(stringResource(Res.string.host_payout_for_dates, text), style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
    }
}

@Composable
private fun Progress() {
    Box(Modifier.fillMaxWidth().padding(SeeroSpacing.lg), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun QuietLine(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = SeeroSpacing.lg),
    )
}

/** A part that failed inside a page that loaded: the line, and "Try again" as a quiet text button (not the page's CTA). */
@Composable
private fun InlineRetry(
    message: String,
    onRetry: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = SeeroSpacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onRetry) {
            Text(
                stringResource(Res.string.action_retry),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Formatted only, to the piastre: the server computed it (rule 6). */
internal fun money(
    value: HostMoneyDto,
    arabic: Boolean,
): String = SeeroFormat.money(value.amount, value.amountPiastres, value.currency, arabic)

/**
 * A negative amount is spoken with a word ("minus 202.50 EGP" / «ناقص …»), not left to how a screen reader voices a
 * hyphen inside a left-to-right isolate. Positive amounts read as written. The figure is the formatted text with its
 * isolate and sign taken off: a string operation, not arithmetic.
 */
@Composable
internal fun Modifier.spokenMoney(
    value: HostMoneyDto,
    arabic: Boolean,
): Modifier {
    if (!value.negative) return this
    val unsigned =
        money(value, arabic)
            .filterNot { it == LTR_ISOLATE || it == POP_ISOLATE }
            .removePrefix("-")
    val spoken = stringResource(Res.string.host_amount_minus, unsigned)
    return semantics { contentDescription = spoken }
}

private const val LTR_ISOLATE = '\u2066'
private const val POP_ISOLATE = '\u2069'

/** The sign as the server sent it: a comparison, not arithmetic. */
internal val HostMoneyDto.negative: Boolean get() = (amountPiastres ?: amount) < 0

internal val HostMoneyDto.zero: Boolean get() = (amountPiastres ?: amount) == 0L

internal fun payoutTag(id: String) = "host_payout_$id"

internal const val EARNINGS_LIST_TAG = "host_earnings_list"
internal const val SUSPENDED_BANNER_TAG = "host_suspended_banner"
internal const val BALANCE_TAG = "host_balance"
internal const val COMMISSION_TAG = "host_commission"
internal const val FIGURES_TAG = "host_statement_figures"
internal const val GUIDE_FEE_LINE_TAG = "host_statement_guide_fee"
internal const val MONTH_LABEL_TAG = "host_month_label"
internal const val MONTH_PREVIOUS_TAG = "host_month_previous"
internal const val MONTH_NEXT_TAG = "host_month_next"

/** `YYYY-MM` + this is the month's first day, to name a month still loading. */
private const val FIRST_OF_MONTH = "-01"
private const val KEY_BANNER = "banner"
private const val KEY_HEADER = "header"
private const val KEY_BALANCE = "balance"
private const val KEY_TERMS = "terms"
private const val KEY_MONTH = "month"
private const val KEY_FIGURES = "figures"
private const val KEY_LINES_HEADER = "lines_header"
private const val KEY_LINES_EMPTY = "lines_empty"
private const val KEY_LINE = "line"
private const val KEY_GUIDE_FEES_HEADER = "guide_fees_header"
private const val KEY_GUIDE_FEE = "guide_fee"
private const val KEY_MONTH_LOADING = "month_loading"
private const val KEY_MONTH_FAILED = "month_failed"
private const val KEY_PAYOUTS_HEADER = "payouts_header"
private const val KEY_PAYOUTS_LOADING = "payouts_loading"
private const val KEY_PAYOUTS_FAILED = "payouts_failed"
private const val KEY_PAYOUTS_EMPTY = "payouts_empty"
private const val KEY_PAYOUTS_MORE = "payouts_more"
private const val KEY_PAYOUTS_MORE_FAILED = "payouts_more_failed"
private const val KEY_PAYOUTS_HINT = "payouts_hint"
private const val KEY_PAYOUT = "payout"
private const val KEY_PROGRESS = "progress"
private const val KEY_RETRY = "retry"
private const val KEY_QUIET = "quiet"
