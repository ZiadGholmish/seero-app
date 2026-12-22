package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.auth_profile_save
import eg.seero.core.localization.generated.resources.edit_saving
import eg.seero.core.localization.generated.resources.guide_days_clear
import eg.seero.core.localization.generated.resources.guide_days_intro
import eg.seero.core.localization.generated.resources.guide_days_title
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.guide.presentation.components.CalendarActions
import eg.seero.feature.guide.presentation.components.CalendarMonth
import eg.seero.feature.guide.presentation.components.GuideCalendar
import eg.seero.feature.guide.presentation.components.GuideTopBar
import eg.seero.feature.guide.presentation.components.daysCountText
import eg.seero.feature.guide.presentation.components.guideProblemSheet
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The days the guide can't work (MG-M1), pushed from the guide page. [onDone] once saved (the guide page says so). */
@Composable
internal fun GuideDaysScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    viewModel: GuideDaysViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(state.done) { if (state.done) done() }
    GuideDaysContent(
        state = state,
        actions =
            GuideDaysActions(
                onBack = onBack,
                onRetry = viewModel::load,
                onSave = viewModel::save,
                onClear = viewModel::clear,
                onDismissProblem = viewModel::dismissProblem,
                calendar =
                    CalendarActions(
                        onToggle = viewModel::toggle,
                        onPrevious = viewModel::previousMonth,
                        onNext = viewModel::nextMonth,
                    ),
            ),
    )
}

internal class GuideDaysActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onClear: () -> Unit = {},
    val onDismissProblem: () -> Unit = {},
    val calendar: CalendarActions = CalendarActions(),
)

/** Stateless, for the screenshot tests. */
@Composable
internal fun GuideDaysContent(
    state: GuideDaysUiState,
    actions: GuideDaysActions,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        GuideTopBar(stringResource(Res.string.guide_days_title), actions.onBack)
        val loadError = state.loadError
        when {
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
            else -> {
                Days(state, actions, Modifier.weight(1f))
                StickyActionBar {
                    SeeroPrimaryButton(
                        text = stringResource(if (state.saving) Res.string.edit_saving else Res.string.auth_profile_save),
                        onClick = actions.onSave,
                        loading = state.saving,
                        modifier = Modifier.weight(1f).testTag(DAYS_SAVE_TAG),
                    )
                }
            }
        }
    }
}

@Composable
private fun Days(
    state: GuideDaysUiState,
    actions: GuideDaysActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
    ) {
        Text(
            text = stringResource(Res.string.guide_days_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
        GuideCalendar(
            month =
                CalendarMonth(
                    month = state.month,
                    today = state.today,
                    selected = state.selected,
                    canGoBack = state.canGoBack,
                    canGoForward = state.canGoForward,
                    isSelectable = state::isSelectable,
                ),
            actions = actions.calendar,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            val count = state.selected.size
            Text(
                text = daysCountText(count),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).testTag(DAYS_COUNT_TAG),
            )
            if (count > 0) {
                TextButton(onClick = actions.onClear, enabled = !state.saving, modifier = Modifier.testTag(DAYS_CLEAR_TAG)) {
                    Text(
                        stringResource(Res.string.guide_days_clear),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        guideProblemSheet(state.problem, actions.onDismissProblem)?.let { SeeroErrorSheet(props = it) }
    }
}

internal const val DAYS_SAVE_TAG = "guide_days_save"
internal const val DAYS_CLEAR_TAG = "guide_days_clear"
internal const val DAYS_COUNT_TAG = "guide_days_count"
