package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.components.SeeroNeedsConnection
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroOfflineBanner
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroSecondaryButton
import eg.seero.core.designsystem.components.SeeroTopBar
import eg.seero.core.designsystem.components.animateTopBarSurface
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.cancel_sheet_asked_body
import eg.seero.core.localization.generated.resources.cancel_sheet_asked_refund_how
import eg.seero.core.localization.generated.resources.cancel_sheet_confirm
import eg.seero.core.localization.generated.resources.cancel_sheet_keep
import eg.seero.core.localization.generated.resources.cancel_sheet_refund
import eg.seero.core.localization.generated.resources.cancel_sheet_title
import eg.seero.core.localization.generated.resources.cancel_sheet_unclear
import eg.seero.core.localization.generated.resources.date_choice_already_answered
import eg.seero.core.localization.generated.resources.date_choice_answer_by
import eg.seero.core.localization.generated.resources.date_choice_cancel_title
import eg.seero.core.localization.generated.resources.date_choice_cancelled
import eg.seero.core.localization.generated.resources.date_choice_closed
import eg.seero.core.localization.generated.resources.date_choice_closed_body
import eg.seero.core.localization.generated.resources.date_choice_closed_cancelled
import eg.seero.core.localization.generated.resources.date_choice_move_body
import eg.seero.core.localization.generated.resources.date_choice_move_title
import eg.seero.core.localization.generated.resources.date_choice_moved
import eg.seero.core.localization.generated.resources.date_choice_moved_body
import eg.seero.core.localization.generated.resources.date_choice_moved_by_staff
import eg.seero.core.localization.generated.resources.date_choice_moved_no_date
import eg.seero.core.localization.generated.resources.date_choice_not_cancelled
import eg.seero.core.localization.generated.resources.date_choice_open_booking
import eg.seero.core.localization.generated.resources.date_choice_sign_in
import eg.seero.core.localization.generated.resources.date_choice_title
import eg.seero.core.localization.generated.resources.date_choice_unknown
import eg.seero.core.localization.generated.resources.date_choice_why
import eg.seero.core.localization.generated.resources.date_sheet_continue
import eg.seero.core.localization.generated.resources.ticket_cancel_action
import eg.seero.core.localization.generated.resources.ticket_change_date_no_dates
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.core.network.MoneyDto
import eg.seero.feature.booking.model.BookingDateChoiceDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.presentation.components.DateRows
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The choice when a date has too few bookings to run (ML-M1), opened from its push, its inbox item and the booking: why,
 * until when it may be answered (Cairo time), the dates the server offers, and cancelling with everything back. Each is
 * confirmed in a sheet. Once settled the page says how, with the way to the booking ([onOpenBooking]). Signed out, it
 * offers the sign-in ([onSignIn]) and reads the choice on coming back.
 *
 * It never says what happens without an answer: the server cancels only a traveller it could tell of the choice, and one
 * who opens this page on their own may not be one of them.
 */
@Composable
internal fun DateChoiceScreen(
    ref: String,
    onBack: () -> Unit,
    onOpenBooking: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DateChoiceViewModel = koinViewModel(key = "date-choice:$ref") { parametersOf(ref) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RefreshesOnReturn(viewModel::refresh)
    val openBooking by rememberUpdatedState(onOpenBooking)
    val signIn by rememberUpdatedState(onSignIn)
    LaunchedEffect(state.page) { if (state.page == DateChoicePage.NotAsked) openBooking() }

    DateChoiceContent(
        state = state,
        actions =
            remember(viewModel, onBack) {
                DateChoiceActions(
                    onBack = onBack,
                    onRetry = viewModel::load,
                    onSelect = viewModel::select,
                    onContinue = viewModel::reviewMove,
                    onCancel = viewModel::openCancel,
                    onOpenBooking = { openBooking() },
                    onSignIn = { signIn() },
                )
            },
        modifier = modifier,
    )
    state.moveSheet?.let { sheet ->
        DateSheetHost(
            sheet = sheet,
            booking = state.booking,
            actions =
                DateSheetActions(
                    onBack = viewModel::dismissMove,
                    onConfirm = viewModel::confirmMove,
                    onDismiss = viewModel::dismissMove,
                ),
            offline = state.offline,
        )
    }
    state.cancelSheet?.let { sheet ->
        SeeroBottomSheet(props = choiceCancelProps(sheet, state.offline, viewModel::confirmCancel, viewModel::dismissCancel)) {
            ChoiceCancelBody(sheet, state.offline)
        }
    }
}

internal class DateChoiceActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSelect: (departureId: String) -> Unit = {},
    val onContinue: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onOpenBooking: () -> Unit = {},
    val onSignIn: () -> Unit = {},
)

/** The page without its view model, for the screenshot tests. */
@Composable
internal fun DateChoiceContent(
    state: DateChoiceUiState,
    actions: DateChoiceActions,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    val raised by remember(scroll) { derivedStateOf { scroll.value > 0 } }
    Column(modifier.fillMaxSize()) {
        SeeroTopBar(
            props = SeeroTopBar.Props(onBack = actions.onBack, title = stringResource(Res.string.date_choice_title)),
            surface = animateTopBarSurface(raised),
            reveal = { 1f },
        )
        val page = state.page
        val error = state.error
        when {
            state.isLoading || page == DateChoicePage.NotAsked -> SeeroLoadingView(Modifier.fillMaxWidth().weight(1f))
            error?.isOffline == true ->
                SeeroNoConnectionView(
                    onRetry = actions.onRetry,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    ground = SeeroLottie.Ground.Background,
                )
            // Not "Try again", which cannot help: back from signing in, the choice is read again.
            error?.signedOut == true ->
                SeeroErrorView(
                    message = error.localizedMessage(),
                    retryLabel = stringResource(Res.string.date_choice_sign_in),
                    onRetry = actions.onSignIn,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            page == null ->
                SeeroErrorView(
                    message = error?.localizedMessage().orEmpty(),
                    retryLabel = stringResource(Res.string.action_retry),
                    onRetry = if (error?.isRetryable == true) actions.onRetry else null,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            else ->
                Column(
                    modifier =
                        Modifier
                            .weight(1f)
                            .verticalScroll(scroll)
                            .navigationBarsPadding()
                            .padding(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
                ) {
                    if (state.offline) SeeroOfflineBanner(props = SeeroOfflineBanner.Props(lastUpdated = null))
                    state.notice?.let { ProblemBox(noticeText(it), Modifier.testTag(DATE_CHOICE_NOTICE_TAG)) }
                    if (page is DateChoicePage.Open) {
                        OpenChoice(page.choice, state, actions)
                    } else {
                        SettledChoice(page, state.booking, actions.onOpenBooking)
                    }
                }
        }
    }
}

@Composable
private fun ColumnScope.OpenChoice(
    choice: BookingDateChoiceDto,
    state: DateChoiceUiState,
    actions: DateChoiceActions,
) {
    val online = !state.offline
    WhyAndUntil(choice, state.booking?.trip?.title)
    val move = choice.move
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        SectionTitle(stringResource(Res.string.date_choice_move_title))
        if (move != null && move.allowed && move.dates.isNotEmpty()) {
            BodyText(stringResource(Res.string.date_choice_move_body))
            DateRows(departures = move.dates, selectedId = state.selectedId, onSelect = actions.onSelect)
            SeeroPrimaryButton(
                text = stringResource(Res.string.date_sheet_continue),
                onClick = actions.onContinue,
                enabled = online && state.selectedId != null,
                modifier = Modifier.fillMaxWidth().testTag(DATE_CHOICE_CONTINUE_TAG),
            )
        } else {
            // Nothing to move to: why, in the "Change date" words. Cancelling is still offered under it.
            BodyText(
                if (move == null || move.allowed) {
                    stringResource(Res.string.ticket_change_date_no_dates)
                } else {
                    dateBlockText(move.reason)
                },
                Modifier.testTag(DATE_CHOICE_NO_MOVE_TAG),
            )
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        SectionTitle(stringResource(Res.string.date_choice_cancel_title))
        choice.refund?.let { RefundAmount(stringResource(Res.string.cancel_sheet_refund), it) }
        SeeroSecondaryButton(
            props =
                SeeroSecondaryButton.Props(
                    text = stringResource(Res.string.ticket_cancel_action),
                    onClick = actions.onCancel,
                    enabled = online,
                    testTag = DATE_CHOICE_CANCEL_TAG,
                ),
        )
        if (!online) SeeroNeedsConnection()
    }
}

/** The trip, that its date has too few bookings, and until when it may be answered, read out as one. */
@Composable
private fun WhyAndUntil(
    choice: BookingDateChoiceDto,
    title: String?,
) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.extraLarge)
                .background(scheme.secondaryContainer)
                .padding(SeeroSpacing.lg)
                .semantics(mergeDescendants = true) {}
                .testTag(DATE_CHOICE_WHY_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        title?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = scheme.onSecondaryContainer) }
        Text(
            stringResource(Res.string.date_choice_why, SeeroFormat.date(choice.date)),
            style = MaterialTheme.typography.bodyLarge,
            color = scheme.onSecondaryContainer,
        )
        cairoDateTime(choice.answerBy)?.let {
            Text(
                stringResource(Res.string.date_choice_answer_by, moment(it)),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSecondaryContainer,
            )
        }
    }
}

/** How it ended, as the server has it, and the way to the booking. */
@Composable
private fun ColumnScope.SettledChoice(
    page: DateChoicePage,
    booking: BookingDto?,
    onOpenBooking: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Icon(
            imageVector = page.icon.outlined(),
            // The title under it says it.
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.stateDisc),
        )
        Text(
            settledTitle(page),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() }.testTag(DATE_CHOICE_SETTLED_TAG),
        )
        booking?.trip?.title?.let { BodyText(it, centered = true) }
        when (page) {
            // Moved, and since cancelled or travelled: no ticket to speak of.
            is DateChoicePage.Moved ->
                if (booking == null || booking.ticketState == TicketState.Confirmed) {
                    BodyText(stringResource(Res.string.date_choice_moved_body), centered = true)
                }
            is DateChoicePage.Cancelled -> Refund(page.refund, booking)
            is DateChoicePage.Closed ->
                if (page.refund != null) {
                    BodyText(stringResource(Res.string.date_choice_closed_cancelled), centered = true)
                    Refund(page.refund, booking)
                } else {
                    BodyText(stringResource(Res.string.date_choice_closed_body), centered = true)
                }
            else -> Unit
        }
    }
    SeeroPrimaryButton(
        text = stringResource(Res.string.date_choice_open_booking),
        onClick = onOpenBooking,
        modifier = Modifier.fillMaxWidth().testTag(DATE_CHOICE_OPEN_BOOKING_TAG),
    )
}

@Composable
private fun Refund(
    refund: MoneyDto?,
    booking: BookingDto?,
) {
    refund?.let { RefundAmount(stringResource(Res.string.cancel_sheet_refund), it) }
    booking?.cancellation?.let { BodyText(refundStatusLine(it), centered = true) }
}

@Composable
private fun settledTitle(page: DateChoicePage): String =
    when (page) {
        is DateChoicePage.Moved -> {
            val date = page.date?.let { SeeroFormat.date(it) }
            when {
                date == null -> stringResource(Res.string.date_choice_moved_no_date)
                page.byStaff -> stringResource(Res.string.date_choice_moved_by_staff, date)
                else -> stringResource(Res.string.date_choice_moved, date)
            }
        }
        is DateChoicePage.Cancelled -> stringResource(Res.string.date_choice_cancelled)
        is DateChoicePage.Closed -> stringResource(Res.string.date_choice_closed)
        else -> stringResource(Res.string.date_choice_unknown)
    }

private val DateChoicePage.icon: SeeroIcons
    get() =
        when (this) {
            is DateChoicePage.Moved -> SeeroIcons.CheckCircle
            is DateChoicePage.Cancelled -> SeeroIcons.EventBusy
            is DateChoicePage.Closed -> SeeroIcons.HourglassTop
            else -> SeeroIcons.ConfirmationNumber
        }

@Composable
private fun noticeText(notice: DateChoiceNotice): String =
    when (notice) {
        is DateChoiceNotice.Date -> sheetProblemText(notice.problem).orEmpty()
        DateChoiceNotice.AlreadyAnswered -> stringResource(Res.string.date_choice_already_answered)
        DateChoiceNotice.NotCancelled -> stringResource(Res.string.date_choice_not_cancelled)
    }

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun BodyText(
    text: String,
    modifier: Modifier = Modifier,
    centered: Boolean = false,
) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
        modifier = modifier,
    )
}

/** The cancel sheet's inside, for the screenshot tests (a sheet is a second window they cannot draw). */
@Composable
internal fun ChoiceCancelContent(
    sheet: ChoiceCancelSheet,
    offline: Boolean = false,
) {
    SeeroBottomSheetContent(choiceCancelProps(sheet, offline, {}, {})) { ChoiceCancelBody(sheet, offline) }
}

@Composable
private fun choiceCancelProps(
    sheet: ChoiceCancelSheet,
    offline: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) = SeeroBottomSheet.Props(
    title = stringResource(Res.string.cancel_sheet_title),
    onDismiss = onDismiss,
    dismissible = !sheet.sending,
    actions =
        listOf(
            SeeroBottomSheet.Action(
                text =
                    stringResource(
                        if (sheet.problem == ChoiceCancelProblem.Unclear) Res.string.action_retry else Res.string.cancel_sheet_confirm,
                    ),
                style = SeeroBottomSheet.Action.Style.Destructive,
                onClick = onConfirm,
                loading = sheet.sending,
                enabled = !offline && !sheet.sending,
                testTag = DATE_CHOICE_CANCEL_CONFIRM_TAG,
            ),
        ),
    cancel = SeeroBottomSheet.Action(stringResource(Res.string.cancel_sheet_keep), onClick = onDismiss, enabled = !sheet.sending),
)

@Composable
private fun ChoiceCancelBody(
    sheet: ChoiceCancelSheet,
    offline: Boolean,
) {
    // One emitter: the sheet lays its content out in its own column.
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        BodyText(stringResource(Res.string.cancel_sheet_asked_body))
        sheet.refund?.let {
            RefundAmount(stringResource(Res.string.cancel_sheet_refund), it)
            if (it.exactPiastres > 0) BodyText(stringResource(Res.string.cancel_sheet_asked_refund_how))
        }
        val problem =
            when (val p = sheet.problem) {
                null -> null
                ChoiceCancelProblem.Unclear -> stringResource(Res.string.cancel_sheet_unclear)
                ChoiceCancelProblem.NotCancelled -> stringResource(Res.string.date_choice_not_cancelled)
                is ChoiceCancelProblem.Failed -> p.error.localizedMessage()
            }
        problem?.let { ProblemBox(it) }
        if (offline && !sheet.sending) SeeroNeedsConnection()
    }
}

/** For tests (ML-M1). */
internal const val DATE_CHOICE_WHY_TAG = "date_choice_why"
internal const val DATE_CHOICE_NOTICE_TAG = "date_choice_notice"
internal const val DATE_CHOICE_CONTINUE_TAG = "date_choice_continue"
internal const val DATE_CHOICE_NO_MOVE_TAG = "date_choice_no_move"
internal const val DATE_CHOICE_CANCEL_TAG = "date_choice_cancel"
internal const val DATE_CHOICE_CANCEL_CONFIRM_TAG = "date_choice_cancel_confirm"
internal const val DATE_CHOICE_SETTLED_TAG = "date_choice_settled"
internal const val DATE_CHOICE_OPEN_BOOKING_TAG = "date_choice_open_booking"
