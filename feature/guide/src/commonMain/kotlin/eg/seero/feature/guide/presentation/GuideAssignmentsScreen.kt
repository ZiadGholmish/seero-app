package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.components.Overline
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroEmptyView
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroSecondaryButton
import eg.seero.core.designsystem.components.SeeroSkeleton
import eg.seero.core.designsystem.components.SeeroSkeletonBlock
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.theme.SeeroAlpha
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.currentAppLanguage
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.error_title_not_done
import eg.seero.core.localization.generated.resources.guide_accept
import eg.seero.core.localization.generated.resources.guide_accepted_notice
import eg.seero.core.localization.generated.resources.guide_assignment_answer_by
import eg.seero.core.localization.generated.resources.guide_assignment_host
import eg.seero.core.localization.generated.resources.guide_assignment_lapsed
import eg.seero.core.localization.generated.resources.guide_assignment_when
import eg.seero.core.localization.generated.resources.guide_assignments_empty_body
import eg.seero.core.localization.generated.resources.guide_assignments_empty_title
import eg.seero.core.localization.generated.resources.guide_assignments_past
import eg.seero.core.localization.generated.resources.guide_assignments_pending
import eg.seero.core.localization.generated.resources.guide_assignments_title
import eg.seero.core.localization.generated.resources.guide_assignments_upcoming
import eg.seero.core.localization.generated.resources.guide_call_host
import eg.seero.core.localization.generated.resources.guide_decline
import eg.seero.core.localization.generated.resources.guide_decline_body
import eg.seero.core.localization.generated.resources.guide_decline_title
import eg.seero.core.localization.generated.resources.guide_declined_notice
import eg.seero.core.localization.generated.resources.guide_departure_closed
import eg.seero.core.localization.generated.resources.guide_fee_host
import eg.seero.core.localization.generated.resources.guide_fee_through
import eg.seero.core.localization.generated.resources.guide_keep
import eg.seero.core.localization.generated.resources.guide_not_available
import eg.seero.core.localization.generated.resources.guide_open_trip
import eg.seero.core.localization.generated.resources.guide_payout_needed_add
import eg.seero.core.localization.generated.resources.guide_payout_needed_body
import eg.seero.core.localization.generated.resources.guide_payout_needed_later
import eg.seero.core.localization.generated.resources.guide_payout_needed_title
import eg.seero.core.localization.generated.resources.guide_request_closed
import eg.seero.core.localization.generated.resources.guide_request_expired
import eg.seero.core.localization.generated.resources.guide_status_called_off
import eg.seero.core.localization.generated.resources.guide_status_closed
import eg.seero.core.localization.generated.resources.guide_status_declined
import eg.seero.core.localization.generated.resources.guide_status_done
import eg.seero.core.localization.generated.resources.guide_status_expired
import eg.seero.core.localization.generated.resources.guide_status_removed
import eg.seero.core.localization.generated.resources.guide_status_withdrawn
import eg.seero.core.localization.generated.resources.guide_withdraw
import eg.seero.core.localization.generated.resources.guide_withdraw_body
import eg.seero.core.localization.generated.resources.guide_withdraw_closed
import eg.seero.core.localization.generated.resources.guide_withdraw_title
import eg.seero.core.localization.generated.resources.guide_withdrawn_notice
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.guide.model.GuideAssignmentDto
import eg.seero.feature.guide.presentation.components.CallButton
import eg.seero.feature.guide.presentation.components.GuideSnackbarHost
import eg.seero.feature.guide.presentation.components.GuideSuspendedView
import eg.seero.feature.guide.presentation.components.GuideTopBar
import eg.seero.feature.guide.presentation.components.cairoDate
import eg.seero.feature.guide.presentation.components.cairoTime
import eg.seero.feature.guide.presentation.components.guideMoney
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Guide mode's Assignments (MG-M2), pushed from the guide page (or opened by a `guide_assignment` push, [focusId]
 * naming the request). The handoff has no guide screens: this follows host mode's dates list (M5-M1) in the guide
 * pages' look. [onOpenDeparture] opens an accepted date; [onSignedOut] leaves when the sign-in ends.
 */
@Composable
internal fun GuideAssignmentsScreen(
    focusId: String?,
    onBack: () -> Unit,
    onOpenDeparture: (departureId: String) -> Unit,
    onSignedOut: () -> Unit,
    onPayoutDetails: () -> Unit,
    viewModel: GuideAssignmentsViewModel = koinViewModel(key = "guide_assignments_$focusId") { parametersOf(focusId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    // Back from a date (a withdrawal there, a host removing the guide meanwhile), or the app brought forward.
    RefreshesOnReturn(viewModel::load)
    val uriHandler = LocalUriHandler.current
    GuideAssignmentsContent(
        state = state,
        actions =
            AssignmentsActions(
                onBack = onBack,
                onRetry = viewModel::load,
                onAccept = viewModel::accept,
                onDecline = viewModel::askDecline,
                onWithdraw = viewModel::askWithdraw,
                onOpen = onOpenDeparture,
                onCall = { phone -> runCatching { uriHandler.openUri("tel:$phone") } },
                onMessageShown = viewModel::messageShown,
                onFocusShown = viewModel::focusShown,
            ),
    )
    state.confirm?.let { confirm ->
        SeeroBottomSheet(props = confirmSheetProps(confirm, onConfirm = viewModel::confirm, onDismiss = viewModel::dismissConfirm)) {
            ConfirmSheetBody(confirm)
        }
    }
    if (state.payoutNeeded != null) {
        SeeroBottomSheet(
            props =
                payoutNeededSheetProps(
                    onAdd = {
                        viewModel.dismissPayoutNeeded()
                        onPayoutDetails()
                    },
                    onDismiss = viewModel::dismissPayoutNeeded,
                ),
        ) { PayoutNeededSheetBody() }
    }
}

/**
 * Accepting a request whose fee Seero pays needs payout details first (`GUIDE_PAYOUT_DETAILS_MISSING`): the way to the
 * payout page. Shared with the screenshot test (content only).
 */
@Composable
internal fun payoutNeededSheetProps(
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) = SeeroBottomSheet.Props(
    title = stringResource(Res.string.guide_payout_needed_title),
    onDismiss = onDismiss,
    actions =
        listOf(
            SeeroBottomSheet.Action(
                text = stringResource(Res.string.guide_payout_needed_add),
                onClick = onAdd,
                testTag = PAYOUT_NEEDED_ADD_TAG,
            ),
        ),
    cancel = SeeroBottomSheet.Action(text = stringResource(Res.string.guide_payout_needed_later), onClick = onDismiss),
)

@Composable
internal fun PayoutNeededSheetBody() {
    Text(
        text = stringResource(Res.string.guide_payout_needed_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

internal class AssignmentsActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAccept: (id: String) -> Unit = {},
    val onDecline: (id: String) -> Unit = {},
    val onWithdraw: (id: String) -> Unit = {},
    val onOpen: (departureId: String) -> Unit = {},
    val onCall: (phone: String) -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val onFocusShown: () -> Unit = {},
)

/** Decline or withdraw, asked first: neither can be taken back. Shared with the screenshot test (content only). */
@Composable
internal fun confirmSheetProps(
    confirm: AssignmentConfirm,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
): SeeroBottomSheet.Props {
    val decline = confirm is AssignmentConfirm.Decline
    return SeeroBottomSheet.Props(
        title = stringResource(if (decline) Res.string.guide_decline_title else Res.string.guide_withdraw_title),
        onDismiss = onDismiss,
        actions =
            listOf(
                SeeroBottomSheet.Action(
                    text = stringResource(if (decline) Res.string.guide_decline else Res.string.guide_withdraw),
                    onClick = onConfirm,
                    testTag = CONFIRM_TAG,
                ),
            ),
        cancel = SeeroBottomSheet.Action(text = stringResource(Res.string.guide_keep), onClick = onDismiss),
    )
}

@Composable
internal fun ConfirmSheetBody(confirm: AssignmentConfirm) {
    Text(
        text = stringResource(if (confirm is AssignmentConfirm.Decline) Res.string.guide_decline_body else Res.string.guide_withdraw_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Stateless, for the screenshot tests. */
@Composable
internal fun GuideAssignmentsContent(
    state: GuideAssignmentsUiState,
    actions: AssignmentsActions,
) {
    val snackbar = remember { SnackbarHostState() }
    // A refusal is told in the error sheet (ERR-M1), a done thing in the snackbar.
    val refusal = state.message?.let { refusalText(it) }
    val message = state.message?.takeIf { refusal == null }?.let { messageText(it) }
    // Cleared once the snackbar has gone (Profile's rule, M3-M0b review #1): clearing it first would cancel it.
    LaunchedEffect(message) {
        if (message != null) {
            try {
                snackbar.showSnackbar(message)
            } finally {
                actions.onMessageShown()
            }
        }
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        refusal?.let { SeeroErrorSheet(props = SeeroErrorSheet.Props(error = it, onDismiss = actions.onMessageShown)) }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            GuideTopBar(stringResource(Res.string.guide_assignments_title), actions.onBack)
            val loadError = state.loadError
            when {
                state.suspended -> GuideSuspendedView(actions.onRetry, Modifier.weight(1f))
                state.loading -> ListSkeleton(Modifier.weight(1f))
                loadError?.isOffline == true -> SeeroNoConnectionView(onRetry = actions.onRetry, modifier = Modifier.weight(1f))
                loadError != null ->
                    Box(Modifier.weight(1f)) {
                        SeeroErrorView(
                            message = loadError.localizedMessage(),
                            retryLabel = stringResource(Res.string.action_retry),
                            onRetry = if (loadError.isRetryable) actions.onRetry else null,
                        )
                    }
                state.assignments.isEmpty() ->
                    Box(Modifier.weight(1f).testTag(EMPTY_TAG)) {
                        SeeroEmptyView(
                            message =
                                stringResource(Res.string.guide_assignments_empty_title) + "\n" +
                                    stringResource(Res.string.guide_assignments_empty_body),
                        )
                    }
                else -> AssignmentList(state, actions, Modifier.weight(1f))
            }
        }
        GuideSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun messageText(message: AssignmentMessage): String? =
    when (message) {
        AssignmentMessage.Accepted -> stringResource(Res.string.guide_accepted_notice)
        AssignmentMessage.Declined -> stringResource(Res.string.guide_declined_notice)
        AssignmentMessage.Withdrawn -> stringResource(Res.string.guide_withdrawn_notice)
        else -> null
    }

/** What the error sheet says for a refused answer (ERR-M1), or null for a done one. */
internal fun refusalText(message: AssignmentMessage): ErrorText? =
    when (message) {
        AssignmentMessage.Accepted, AssignmentMessage.Declined, AssignmentMessage.Withdrawn -> null
        AssignmentMessage.NotAvailable -> ErrorText(Res.string.error_title_not_done, Res.string.guide_not_available)
        AssignmentMessage.Expired -> ErrorText(Res.string.error_title_not_done, Res.string.guide_request_expired)
        AssignmentMessage.Closed -> ErrorText(Res.string.error_title_not_done, Res.string.guide_request_closed)
        AssignmentMessage.DepartureClosed -> ErrorText(Res.string.error_title_not_done, Res.string.guide_departure_closed)
        AssignmentMessage.TooLate -> ErrorText(Res.string.error_title_not_done, Res.string.guide_withdraw_closed)
        is AssignmentMessage.Failed -> message.error.errorText()
    }

/** The three groups, each under its overline; a group with nothing in it is left out. */
@Composable
private fun AssignmentList(
    state: GuideAssignmentsUiState,
    actions: AssignmentsActions,
    modifier: Modifier = Modifier,
) {
    val groups =
        listOf(
            Res.string.guide_assignments_pending to state.pending,
            Res.string.guide_assignments_upcoming to state.upcoming,
            Res.string.guide_assignments_past to state.past,
        ).filter { it.second.isNotEmpty() }
    val listState = rememberLazyListState()
    val arabic = currentAppLanguage == AppLanguage.ARABIC
    // A tapped push names a request: scroll it into view once the list has it, then forget it (a reload stays put).
    val focusIndex =
        state.focusId?.let { id ->
            var index = 0
            groups.forEach { (_, rows) ->
                index++ // the group's overline
                val at = rows.indexOfFirst { it.assignment.id == id }
                if (at >= 0) return@let index + at
                index += rows.size
            }
            null
        }
    val focusShown by rememberUpdatedState(actions.onFocusShown)
    LaunchedEffect(focusIndex) {
        if (focusIndex != null) {
            listState.scrollToItem(focusIndex)
            focusShown()
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        groups.forEach { (title, rows) ->
            item(key = "group_${title.key}", contentType = GROUP_TYPE) {
                Overline(stringResource(title), modifier = Modifier.padding(top = SeeroSpacing.md).semantics { heading() })
            }
            items(rows, key = { it.assignment.id }, contentType = { ROW_TYPE }) { row ->
                AssignmentCard(
                    row = row,
                    busy = state.acting != null,
                    acting = state.acting == row.assignment.id,
                    focused = row.assignment.id == state.focusId,
                    arabic = arabic,
                    actions = actions,
                )
            }
        }
    }
}

@Composable
private fun AssignmentCard(
    row: AssignmentRow,
    busy: Boolean,
    acting: Boolean,
    focused: Boolean,
    arabic: Boolean,
    actions: AssignmentsActions,
) {
    val assignment = row.assignment
    val outline =
        if (focused) Modifier.border(SeeroBorder.selected, MaterialTheme.colorScheme.primary, SeeroTheme.shapes.card) else Modifier
    SeeroCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(outline)
                // A lapsed request is still listed, greyed: it no longer counts (MG-B2 open point).
                .then(if (row.lapsed) Modifier.alpha(SeeroAlpha.stale) else Modifier)
                .testTag(assignmentTag(assignment.id)),
        onClick = if (row.canOpen) ({ actions.onOpen(assignment.departure.id) }) else null,
    ) {
        Column(Modifier.padding(SeeroSpacing.lg), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            statusBadge(row)?.let { SeeroBadge(props = it) }
            Text(
                text = assignment.trip.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = whenLine(assignment),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.guide_assignment_host, assignment.host.name),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                CallButton(
                    phone = assignment.host.phone,
                    label = stringResource(Res.string.guide_call_host, assignment.host.name),
                    onCall = actions.onCall,
                )
            }
            // MGP-B1: what the date pays, and who pays it (Seero needs payout details before accepting such a request).
            assignment.fee?.let { fee ->
                Text(
                    text =
                        stringResource(
                            if (assignment.paidThroughSeero) Res.string.guide_fee_through else Res.string.guide_fee_host,
                            guideMoney(fee, arabic),
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag(feeTag(assignment.id)),
                )
            }
            when (row.group) {
                AssignmentGroup.Pending -> PendingFooter(row, busy, acting, actions)
                AssignmentGroup.Upcoming -> UpcomingFooter(row, busy, acting, actions)
                AssignmentGroup.Past -> Unit
            }
        }
    }
}

/** "Sat 20 Dec · 05:00" (Cairo). */
@Composable
private fun whenLine(assignment: GuideAssignmentDto): String {
    val day =
        runCatching { LocalDate.parse(assignment.departure.date) }.getOrNull()?.let { SeeroFormat.date(it) } ?: assignment.departure.date
    val time = parseInstant(assignment.departure.startsAt)?.let { SeeroFormat.ltr(cairoTime(it)) }
    return time?.let { stringResource(Res.string.guide_assignment_when, day, it) } ?: day
}

/** Answer by a time, then Accept (the step forward, coral) and Decline; a lapsed one says so instead. */
@Composable
private fun PendingFooter(
    row: AssignmentRow,
    busy: Boolean,
    acting: Boolean,
    actions: AssignmentsActions,
) {
    // The card's own rhythm: one source at the top level (Compose rules), the same gaps as before.
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        if (row.lapsed) {
            Text(
                text = stringResource(Res.string.guide_assignment_lapsed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        val id = row.assignment.id
        parseInstant(row.assignment.expiresAt)?.let { by ->
            val day = SeeroFormat.date(cairoDate(by))
            Text(
                text = stringResource(Res.string.guide_assignment_answer_by, "$day ${SeeroFormat.ltr(cairoTime(by))}"),
                style = MaterialTheme.typography.labelLarge,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = SeeroSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SeeroSecondaryButton(
                modifier = Modifier.weight(1f),
                props =
                    SeeroSecondaryButton.Props(
                        text = stringResource(Res.string.guide_decline),
                        onClick = { actions.onDecline(id) },
                        enabled = !busy,
                        testTag = declineTag(id),
                    ),
            )
            SeeroPrimaryButton(
                text = stringResource(Res.string.guide_accept),
                onClick = { actions.onAccept(id) },
                enabled = !busy,
                loading = acting,
                textStyle = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f).testTag(acceptTag(id)),
            )
        }
    }
}

/** Open the date, and withdraw while there is time; later, the way out is the host. */
@Composable
private fun UpcomingFooter(
    row: AssignmentRow,
    busy: Boolean,
    acting: Boolean,
    actions: AssignmentsActions,
) {
    // The card's own rhythm: one source at the top level (Compose rules), the same gaps as before.
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        val id = row.assignment.id
        if (!row.canWithdraw) {
            Text(
                text = stringResource(Res.string.guide_withdraw_closed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = SeeroSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        ) {
            if (row.canWithdraw) {
                SeeroSecondaryButton(
                    modifier = Modifier.weight(1f),
                    props =
                        SeeroSecondaryButton.Props(
                            text = stringResource(Res.string.guide_withdraw),
                            onClick = { actions.onWithdraw(id) },
                            enabled = !busy && !acting,
                            testTag = withdrawTag(id),
                        ),
                )
            }
            SeeroSecondaryButton(
                modifier = Modifier.weight(1f),
                props =
                    SeeroSecondaryButton.Props(
                        text = stringResource(Res.string.guide_open_trip),
                        onClick = { actions.onOpen(row.assignment.departure.id) },
                        testTag = openTag(id),
                    ),
            )
        }
    }
}

/** What happened to it, in the guide's words; an upcoming or pending one needs no badge beyond its group. */
@Composable
private fun statusBadge(row: AssignmentRow): SeeroBadge.Props? {
    val assignment = row.assignment
    if (row.lapsed) return SeeroBadge.Props(stringResource(Res.string.guide_status_expired), SeeroBadge.Tone.Secondary)
    if (row.group != AssignmentGroup.Past) return null
    val (text, tone) =
        when {
            assignment.departure.calledOff -> Res.string.guide_status_called_off to SeeroBadge.Tone.Tertiary
            assignment.status == GuideAssignmentDto.ACCEPTED -> Res.string.guide_status_done to SeeroBadge.Tone.Success
            assignment.status == GuideAssignmentDto.DECLINED -> Res.string.guide_status_declined to SeeroBadge.Tone.Secondary
            assignment.status == GuideAssignmentDto.WITHDRAWN -> Res.string.guide_status_withdrawn to SeeroBadge.Tone.Secondary
            assignment.status == GuideAssignmentDto.REMOVED -> Res.string.guide_status_removed to SeeroBadge.Tone.Tertiary
            assignment.status == GuideAssignmentDto.EXPIRED -> Res.string.guide_status_expired to SeeroBadge.Tone.Secondary
            else -> Res.string.guide_status_closed to SeeroBadge.Tone.Secondary
        }
    return SeeroBadge.Props(stringResource(text), tone)
}

/** The list while it loads: the title is known, the cards shimmer in their shape. */
@Composable
private fun ListSkeleton(modifier: Modifier = Modifier) {
    SeeroSkeleton(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.md),
    ) {
        repeat(SKELETON_CARDS) {
            SeeroSkeletonBlock(
                modifier = Modifier.fillMaxWidth().height(SeeroSize.stateDisc + SeeroSize.stateDisc).clip(SeeroTheme.shapes.card),
                props = SeeroSkeletonBlock.Props(shape = SeeroTheme.shapes.card),
            )
        }
    }
}

private const val SKELETON_CARDS = 3
private const val GROUP_TYPE = "group"
private const val ROW_TYPE = "assignment"

internal const val CONFIRM_TAG = "guide_assignment_confirm"
internal const val EMPTY_TAG = "guide_assignments_empty"
internal const val PAYOUT_NEEDED_ADD_TAG = "guide_payout_needed_add"

internal fun feeTag(id: String) = "guide_fee_$id"

internal fun assignmentTag(id: String) = "guide_assignment_$id"

internal fun acceptTag(id: String) = "guide_accept_$id"

internal fun declineTag(id: String) = "guide_decline_$id"

internal fun withdrawTag(id: String) = "guide_withdraw_$id"

internal fun openTag(id: String) = "guide_open_$id"
