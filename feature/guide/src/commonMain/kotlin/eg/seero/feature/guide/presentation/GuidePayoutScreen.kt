package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.edit_saving
import eg.seero.core.localization.generated.resources.error_title_validation
import eg.seero.core.localization.generated.resources.error_validation
import eg.seero.core.localization.generated.resources.guide_payout_cancel
import eg.seero.core.localization.generated.resources.guide_payout_change
import eg.seero.core.localization.generated.resources.guide_payout_current
import eg.seero.core.localization.generated.resources.guide_payout_intro
import eg.seero.core.localization.generated.resources.guide_payout_method_iban
import eg.seero.core.localization.generated.resources.guide_payout_method_instapay
import eg.seero.core.localization.generated.resources.guide_payout_none
import eg.seero.core.localization.generated.resources.guide_payout_save
import eg.seero.core.localization.generated.resources.guide_payout_saved
import eg.seero.core.localization.generated.resources.guide_payout_title
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.guide.model.GuidePayoutDto
import eg.seero.feature.guide.model.PayoutMethod
import eg.seero.feature.guide.presentation.components.GuideSnackbarHost
import eg.seero.feature.guide.presentation.components.GuideSuspendedView
import eg.seero.feature.guide.presentation.components.GuideTopBar
import eg.seero.feature.guide.presentation.components.PayoutFields
import eg.seero.feature.guide.presentation.components.PayoutFieldsActions
import eg.seero.feature.guide.presentation.components.PayoutFieldsFocus
import eg.seero.feature.guide.presentation.components.PayoutFieldsState
import eg.seero.feature.guide.presentation.components.payoutDetailsFix
import eg.seero.feature.guide.presentation.components.payoutHolderFix
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Where Seero pays the guide (MGP-M1), pushed from the guide page, the application, or a request that needs them. The
 * details on file show masked, with Change; the form shows straight away while there are none. A save stays here (the
 * page under it may be the request waiting to be accepted).
 */
@Composable
internal fun GuidePayoutScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: GuidePayoutViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    GuidePayoutContent(
        state = state,
        actions =
            GuidePayoutActions(
                onBack = onBack,
                onRetry = viewModel::load,
                onChange = viewModel::startEditing,
                onCancel = viewModel::cancelEditing,
                payout = PayoutFieldsActions(viewModel::setMethod, viewModel::setHolder, viewModel::setDetails),
                onSave = viewModel::save,
                onSavedShown = viewModel::savedShown,
                onDismissProblem = viewModel::dismissProblem,
            ),
    )
}

internal class GuidePayoutActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onChange: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val payout: PayoutFieldsActions = PayoutFieldsActions(),
    val onSave: () -> Unit = {},
    val onSavedShown: () -> Unit = {},
    val onDismissProblem: () -> Unit = {},
)

/** What the error sheet says on a failed save (ERR-M1), or null: the fields to fix with their format, or the error. */
@Composable
internal fun payoutProblemSheet(
    state: GuidePayoutUiState,
    onDismiss: () -> Unit,
): SeeroErrorSheet.Props? {
    val invalid = state.invalid
    val failure = state.failure
    return when {
        invalid != null ->
            SeeroErrorSheet.Props(
                error = ErrorText(Res.string.error_title_validation, Res.string.error_validation),
                onDismiss = onDismiss,
                fixes = invalid.map { if (it == PayoutField.Holder) payoutHolderFix() else payoutDetailsFix(state.form.method) },
            )
        failure != null -> SeeroErrorSheet.Props(error = failure.errorText(), onDismiss = onDismiss)
        else -> null
    }
}

/** Stateless, for the screenshot tests. */
@Composable
internal fun GuidePayoutContent(
    state: GuidePayoutUiState,
    actions: GuidePayoutActions,
) {
    val snackbar = remember { SnackbarHostState() }
    val saved = if (state.saved) stringResource(Res.string.guide_payout_saved) else null
    // Cleared once the snackbar has gone (Profile's rule, M3-M0b review #1): clearing it first would cancel it.
    LaunchedEffect(saved) {
        if (saved != null) {
            try {
                snackbar.showSnackbar(saved)
            } finally {
                actions.onSavedShown()
            }
        }
    }
    val focus = remember { PayoutFieldsFocus() }
    // The field the sheet named, focused once the sheet has gone (a focus asked for under its window would not land).
    var focusAfter by remember { mutableStateOf<PayoutField?>(null) }
    val problemOpen = state.failure != null || state.invalid != null
    LaunchedEffect(focusAfter, problemOpen, state.editing) {
        val field = focusAfter ?: return@LaunchedEffect
        if (problemOpen) return@LaunchedEffect
        if (state.editing) (if (field == PayoutField.Holder) focus.holder else focus.details).requestFocus()
        focusAfter = null
    }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        payoutProblemSheet(state, actions.onDismissProblem)?.let { props ->
            SeeroErrorSheet(
                props =
                    props.copy(onDismiss = {
                        focusAfter = state.invalid?.firstOrNull()
                        actions.onDismissProblem()
                    }),
            )
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).imePadding()) {
            GuideTopBar(stringResource(Res.string.guide_payout_title), actions.onBack)
            val loadError = state.loadError
            when {
                state.suspended -> GuideSuspendedView(actions.onRetry, Modifier.weight(1f))
                state.loading -> SeeroLoadingView(Modifier.weight(1f))
                loadError?.isOffline == true -> SeeroNoConnectionView(onRetry = actions.onRetry, modifier = Modifier.weight(1f))
                loadError != null ->
                    Box(Modifier.weight(1f)) {
                        SeeroErrorView(
                            message = loadError.localizedMessage(),
                            retryLabel = stringResource(Res.string.action_retry),
                            onRetry = if (loadError.isRetryable) actions.onRetry else null,
                        )
                    }
                else -> Page(state, actions, focus)
            }
        }
        GuideSnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ColumnScope.Page(
    state: GuidePayoutUiState,
    actions: GuidePayoutActions,
    focus: PayoutFieldsFocus,
) {
    Column(
        modifier =
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.gutter),
    ) {
        Text(
            text = stringResource(Res.string.guide_payout_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
        val current = state.current
        if (current != null) {
            CurrentCard(current, showChange = !state.editing, onChange = actions.onChange)
        } else {
            Text(
                text = stringResource(Res.string.guide_payout_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag(PAYOUT_NONE_TAG),
            )
        }
        if (state.editing) {
            PayoutFields(
                state = PayoutFieldsState(state.form, state.holderInvalid, state.detailsInvalid, enabled = !state.saving),
                actions = actions.payout,
                focus = focus,
            )
        }
    }
    if (state.editing) {
        StickyActionBar {
            if (state.current != null) {
                TextButton(onClick = actions.onCancel, enabled = !state.saving, modifier = Modifier.testTag(PAYOUT_CANCEL_TAG)) {
                    Text(
                        stringResource(Res.string.guide_payout_cancel),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            SeeroPrimaryButton(
                text = stringResource(if (state.saving) Res.string.edit_saving else Res.string.guide_payout_save),
                onClick = actions.onSave,
                loading = state.saving,
                modifier = Modifier.weight(1f).testTag(PAYOUT_SAVE_TAG),
            )
        }
    }
}

/** The details on file, masked as the server sends them (left to right in Arabic too), with Change. */
@Composable
private fun CurrentCard(
    current: GuidePayoutDto,
    showChange: Boolean,
    onChange: () -> Unit,
) {
    SeeroCard(Modifier.fillMaxWidth().testTag(PAYOUT_CURRENT_TAG)) {
        Row(
            modifier = Modifier.padding(SeeroSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                SeeroIcons.CreditCard.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(SeeroSize.iconLarge),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Text(
                    stringResource(Res.string.guide_payout_current),
                    style = MaterialTheme.typography.labelLarge,
                    color = SeeroTheme.colors.onSurfaceSecondary,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    stringResource(methodName(current.method)),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(current.holderName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    SeeroFormat.ltr(current.hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showChange) {
                TextButton(onClick = onChange, modifier = Modifier.testTag(PAYOUT_CHANGE_TAG)) {
                    Text(
                        stringResource(Res.string.guide_payout_change),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/** A method newer than this build reads as a bank account's: the masked hint still says which. */
private fun methodName(method: String) =
    if (method == PayoutMethod.INSTAPAY) Res.string.guide_payout_method_instapay else Res.string.guide_payout_method_iban

internal const val PAYOUT_NONE_TAG = "guide_payout_none"
internal const val PAYOUT_CURRENT_TAG = "guide_payout_current"
internal const val PAYOUT_CHANGE_TAG = "guide_payout_change"
internal const val PAYOUT_CANCEL_TAG = "guide_payout_cancel"
internal const val PAYOUT_SAVE_TAG = "guide_payout_save"
