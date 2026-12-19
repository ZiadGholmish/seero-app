package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.components.Overline
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.currentAppLanguage
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.guide_earnings_earned
import eg.seero.core.localization.generated.resources.guide_earnings_fee_owed
import eg.seero.core.localization.generated.resources.guide_earnings_fee_own
import eg.seero.core.localization.generated.resources.guide_earnings_fee_paid
import eg.seero.core.localization.generated.resources.guide_earnings_fee_seero
import eg.seero.core.localization.generated.resources.guide_earnings_fees_empty
import eg.seero.core.localization.generated.resources.guide_earnings_fees_title
import eg.seero.core.localization.generated.resources.guide_earnings_hint
import eg.seero.core.localization.generated.resources.guide_earnings_owed
import eg.seero.core.localization.generated.resources.guide_earnings_paid
import eg.seero.core.localization.generated.resources.guide_earnings_payout_bank
import eg.seero.core.localization.generated.resources.guide_earnings_payout_instapay
import eg.seero.core.localization.generated.resources.guide_earnings_payout_other
import eg.seero.core.localization.generated.resources.guide_earnings_payout_ref
import eg.seero.core.localization.generated.resources.guide_earnings_payout_sent
import eg.seero.core.localization.generated.resources.guide_earnings_payout_void
import eg.seero.core.localization.generated.resources.guide_earnings_payouts_empty
import eg.seero.core.localization.generated.resources.guide_earnings_payouts_title
import eg.seero.core.localization.generated.resources.guide_earnings_range
import eg.seero.core.localization.generated.resources.guide_earnings_title
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.core.network.MoneyDto
import eg.seero.feature.guide.model.GuideAssignmentKind
import eg.seero.feature.guide.model.GuideEarningsDto
import eg.seero.feature.guide.model.GuideEarningsFeeDto
import eg.seero.feature.guide.model.GuideEarningsPayoutDto
import eg.seero.feature.guide.model.GuidePayoutStatus
import eg.seero.feature.guide.model.SentPayoutMethod
import eg.seero.feature.guide.presentation.components.GuideErrorLine
import eg.seero.feature.guide.presentation.components.GuideTopBar
import eg.seero.feature.guide.presentation.components.guideMoney
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The guide's earnings (MGP-M1), pushed from the guide page: what Seero charged for the guide, paid them and still owes
 * them, then each fee and each payout, newest first, as the server sends them. Follows host mode's earnings (M6-M2) in
 * the guide pages' look; the handoff has no guide screens.
 */
@Composable
internal fun GuideEarningsScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: GuideEarningsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    // Brought forward later: a payout may have been sent meanwhile.
    RefreshesOnReturn(viewModel::load)
    GuideEarningsContent(state, onBack = onBack, onRetry = viewModel::load)
}

/** Stateless, for the screenshot tests. */
@Composable
internal fun GuideEarningsContent(
    state: GuideEarningsUiState,
    onBack: () -> Unit = {},
    onRetry: () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        GuideTopBar(stringResource(Res.string.guide_earnings_title), onBack)
        val loadError = state.loadError
        val earnings = state.earnings
        when {
            state.loading -> SeeroLoadingView(Modifier.weight(1f))
            loadError?.isOffline == true -> SeeroNoConnectionView(onRetry = onRetry, modifier = Modifier.weight(1f))
            loadError != null ->
                Box(Modifier.weight(1f)) {
                    SeeroErrorView(
                        message = loadError.localizedMessage(),
                        retryLabel = stringResource(Res.string.action_retry),
                        onRetry = if (loadError.isRetryable) onRetry else null,
                    )
                }
            earnings != null -> EarningsList(state, earnings, Modifier.weight(1f))
        }
    }
}

@Composable
private fun EarningsList(
    state: GuideEarningsUiState,
    earnings: GuideEarningsDto,
    modifier: Modifier = Modifier,
) {
    val arabic = currentAppLanguage == AppLanguage.ARABIC
    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag(EARNINGS_LIST_TAG),
        contentPadding =
            PaddingValues(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        state.refreshFailed?.let { error ->
            item(key = KEY_REFRESH_FAILED, contentType = KEY_REFRESH_FAILED) { GuideErrorLine(error.localizedMessage()) }
        }
        item(key = KEY_TOTALS, contentType = KEY_TOTALS) { Totals(earnings, arabic) }
        item(key = KEY_FEES, contentType = KEY_OVERLINE) {
            Overline(
                stringResource(Res.string.guide_earnings_fees_title),
                modifier = Modifier.padding(top = SeeroSpacing.md).semantics { heading() },
            )
        }
        if (earnings.fees.isEmpty()) {
            item(key = KEY_FEES_EMPTY, contentType = KEY_QUIET) { Quiet(stringResource(Res.string.guide_earnings_fees_empty)) }
        }
        items(earnings.fees, key = { "fee_${it.assignmentId}_${it.chargedAt}" }, contentType = { KEY_FEE }) { fee -> FeeCard(fee, arabic) }
        item(key = KEY_PAYOUTS, contentType = KEY_OVERLINE) {
            Overline(
                stringResource(Res.string.guide_earnings_payouts_title),
                modifier = Modifier.padding(top = SeeroSpacing.md).semantics { heading() },
            )
        }
        if (earnings.payouts.isEmpty()) {
            item(key = KEY_PAYOUTS_EMPTY, contentType = KEY_QUIET) { Quiet(stringResource(Res.string.guide_earnings_payouts_empty)) }
        }
        items(earnings.payouts, key = { "payout_${it.id}" }, contentType = { KEY_PAYOUT }) { payout -> PayoutCard(payout, arabic) }
    }
}

/** Earned, paid and owed (emphasised), as the server sends them; and what is not counted here. */
@Composable
private fun Totals(
    earnings: GuideEarningsDto,
    arabic: Boolean,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.lg)
                .testTag(EARNINGS_TOTALS_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Figure(Res.string.guide_earnings_earned, earnings.earned, arabic)
        Figure(Res.string.guide_earnings_paid, earnings.paid, arabic)
        Figure(Res.string.guide_earnings_owed, earnings.owed, arabic, emphasis = true)
        Text(
            stringResource(Res.string.guide_earnings_hint),
            style = MaterialTheme.typography.bodySmall,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
    }
}

@Composable
private fun Figure(
    label: StringResource,
    amount: MoneyDto,
    arabic: Boolean,
    emphasis: Boolean = false,
) {
    val style = if (emphasis) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium
    // One screen-reader stop per row: its label, then its amount.
    Row(modifier = Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Text(
            stringResource(label),
            style = style,
            color = if (emphasis) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            guideMoney(amount, arabic),
            style = style,
            fontWeight = if (emphasis) FontWeight.Bold else null,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
        )
    }
}

/** One fee: the trip, its days, what kind of fee, the amount, and whether a payout paid it yet. */
@Composable
private fun FeeCard(
    fee: GuideEarningsFeeDto,
    arabic: Boolean,
) {
    val paid = fee.owed.isZero
    Card(Modifier.testTag(feeRowTag(fee.assignmentId))) {
        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                SeeroBadge(
                    props =
                        if (paid) {
                            SeeroBadge.Props(stringResource(Res.string.guide_earnings_fee_paid), SeeroBadge.Tone.Success)
                        } else {
                            SeeroBadge.Props(stringResource(Res.string.guide_earnings_fee_owed), SeeroBadge.Tone.Secondary)
                        },
                )
                fee.tripTitle?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(days(fee), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    stringResource(
                        if (fee.kind ==
                            GuideAssignmentKind.OWN
                        ) {
                            Res.string.guide_earnings_fee_own
                        } else {
                            Res.string.guide_earnings_fee_seero
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = SeeroTheme.colors.onSurfaceSecondary,
                )
            }
            Text(
                guideMoney(fee.amount, arabic),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

/** "Sat 20 Dec", or "Sat 20 Dec – Sun 21 Dec" for a date over several days. */
@Composable
private fun days(fee: GuideEarningsFeeDto): String {
    val first = runCatching { LocalDate.parse(fee.date) }.getOrNull()?.let { SeeroFormat.date(it) } ?: fee.date
    if (fee.lastDay == fee.date) return first
    val last = runCatching { LocalDate.parse(fee.lastDay) }.getOrNull()?.let { SeeroFormat.date(it) } ?: fee.lastDay
    return stringResource(Res.string.guide_earnings_range, first, last)
}

/** One payout: the amount, how and when it was sent, the transfer's reference, and "Taken back" when void. */
@Composable
private fun PayoutCard(
    payout: GuideEarningsPayoutDto,
    arabic: Boolean,
) {
    val void = payout.status == GuidePayoutStatus.VOID
    val sentOn = runCatching { LocalDate.parse(payout.paidOn) }.getOrNull()?.let { SeeroFormat.date(it) } ?: payout.paidOn
    Card(Modifier.testTag(payoutRowTag(payout.id))) {
        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                if (void) {
                    SeeroBadge(
                        props = SeeroBadge.Props(stringResource(Res.string.guide_earnings_payout_void), SeeroBadge.Tone.Tertiary),
                    )
                }
                Text(
                    stringResource(sentMethodName(payout.method)),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    stringResource(Res.string.guide_earnings_payout_sent, sentOn),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(Res.string.guide_earnings_payout_ref, SeeroFormat.ltr(payout.reference)),
                    style = MaterialTheme.typography.bodySmall,
                    color = SeeroTheme.colors.onSurfaceSecondary,
                )
            }
            Text(
                guideMoney(payout.amount, arabic),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (void) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

private fun sentMethodName(method: String): StringResource =
    when (method) {
        SentPayoutMethod.BANK -> Res.string.guide_earnings_payout_bank
        SentPayoutMethod.INSTAPAY -> Res.string.guide_earnings_payout_instapay
        else -> Res.string.guide_earnings_payout_other
    }

/** A row on `surfaceLow`, as host mode's statement lines; one screen-reader stop per row. */
@Composable
private fun Card(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(SeeroTheme.shapes.large)
            .background(SeeroTheme.colors.surfaceLow)
            .padding(SeeroSpacing.lg)
            .semantics(mergeDescendants = true) {},
    ) { content() }
}

@Composable
private fun Quiet(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = SeeroTheme.colors.onSurfaceSecondary)
}

/** Zero as the server sent it: a comparison, not arithmetic. */
private val MoneyDto.isZero: Boolean get() = (amountPiastres ?: amount) == 0L

private const val KEY_REFRESH_FAILED = "refresh_failed"
private const val KEY_TOTALS = "totals"
private const val KEY_FEES = "fees"
private const val KEY_FEES_EMPTY = "fees_empty"
private const val KEY_FEE = "fee"
private const val KEY_PAYOUTS = "payouts"
private const val KEY_PAYOUTS_EMPTY = "payouts_empty"
private const val KEY_PAYOUT = "payout"
private const val KEY_OVERLINE = "overline"
private const val KEY_QUIET = "quiet"

internal const val EARNINGS_LIST_TAG = "guide_earnings_list"
internal const val EARNINGS_TOTALS_TAG = "guide_earnings_totals"

internal fun feeRowTag(id: String) = "guide_earnings_fee_$id"

internal fun payoutRowTag(id: String) = "guide_earnings_payout_$id"
