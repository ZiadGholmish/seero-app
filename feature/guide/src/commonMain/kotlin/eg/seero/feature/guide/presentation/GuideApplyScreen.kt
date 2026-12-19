package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroFilterChip
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPillButton
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroSecondaryButton
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.guide_apply_applied_body
import eg.seero.core.localization.generated.resources.guide_apply_approved_body
import eg.seero.core.localization.generated.resources.guide_apply_approved_meanwhile
import eg.seero.core.localization.generated.resources.guide_apply_approved_title
import eg.seero.core.localization.generated.resources.guide_apply_change_payout
import eg.seero.core.localization.generated.resources.guide_apply_experience
import eg.seero.core.localization.generated.resources.guide_apply_experience_invalid
import eg.seero.core.localization.generated.resources.guide_apply_experience_placeholder
import eg.seero.core.localization.generated.resources.guide_apply_intro
import eg.seero.core.localization.generated.resources.guide_apply_languages
import eg.seero.core.localization.generated.resources.guide_apply_payout_again
import eg.seero.core.localization.generated.resources.guide_apply_payout_title
import eg.seero.core.localization.generated.resources.guide_apply_region_add
import eg.seero.core.localization.generated.resources.guide_apply_region_field
import eg.seero.core.localization.generated.resources.guide_apply_region_placeholder
import eg.seero.core.localization.generated.resources.guide_apply_region_remove
import eg.seero.core.localization.generated.resources.guide_apply_regions
import eg.seero.core.localization.generated.resources.guide_apply_regions_invalid
import eg.seero.core.localization.generated.resources.guide_apply_rejected_body
import eg.seero.core.localization.generated.resources.guide_apply_rejected_reason
import eg.seero.core.localization.generated.resources.guide_apply_send
import eg.seero.core.localization.generated.resources.guide_apply_sending
import eg.seero.core.localization.generated.resources.guide_apply_title
import eg.seero.core.localization.generated.resources.guide_apply_update
import eg.seero.core.localization.generated.resources.guide_apply_years
import eg.seero.core.localization.generated.resources.guide_apply_years_invalid
import eg.seero.core.localization.generated.resources.guide_apply_years_value
import eg.seero.core.localization.generated.resources.guide_bio_count
import eg.seero.core.localization.generated.resources.guide_seero_applied_badge
import eg.seero.core.localization.generated.resources.guide_seero_apply_again
import eg.seero.core.localization.generated.resources.guide_seero_approved_badge
import eg.seero.core.localization.generated.resources.guide_seero_rejected_badge
import eg.seero.core.localization.generated.resources.guide_seero_title
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.guide.model.ApplicationLimits
import eg.seero.feature.guide.model.GuideApplicationDto
import eg.seero.feature.guide.model.SeeroGuideStatus
import eg.seero.feature.guide.presentation.components.GuideErrorLine
import eg.seero.feature.guide.presentation.components.GuideSuspendedView
import eg.seero.feature.guide.presentation.components.GuideTopBar
import eg.seero.feature.guide.presentation.components.PayoutFields
import eg.seero.feature.guide.presentation.components.PayoutFieldsActions
import eg.seero.feature.guide.presentation.components.PayoutFieldsState
import eg.seero.feature.guide.presentation.components.cairoDate
import eg.seero.feature.guide.presentation.components.languageName
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Apply to be a Seero guide (MGP-M1), pushed from the guide page. The handoff has no guide screens: this follows the
 * guide profile's form (MG-M1), with the application's state on a card above it. [onDone] after a send; [onPayout]
 * opens the payout page (an approved guide's only change).
 */
@Composable
internal fun GuideApplyScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    onPayout: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: GuideApplyViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val done by rememberUpdatedState(onDone)
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.done) { if (state.done) done() }
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    GuideApplyContent(
        state = state,
        actions =
            GuideApplyActions(
                onBack = onBack,
                onRetry = viewModel::load,
                onYears = viewModel::setYears,
                onExperience = viewModel::setExperience,
                onRegionDraft = viewModel::setRegionDraft,
                onAddRegion = viewModel::addRegion,
                onRemoveRegion = viewModel::removeRegion,
                payout = PayoutFieldsActions(viewModel::setMethod, viewModel::setHolder, viewModel::setDetails),
                onSubmit = viewModel::submit,
                onPayout = onPayout,
            ),
    )
}

internal class GuideApplyActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onYears: (String) -> Unit = {},
    val onExperience: (String) -> Unit = {},
    val onRegionDraft: (String) -> Unit = {},
    val onAddRegion: () -> Unit = {},
    val onRemoveRegion: (String) -> Unit = {},
    val payout: PayoutFieldsActions = PayoutFieldsActions(),
    val onSubmit: () -> Unit = {},
    val onPayout: () -> Unit = {},
)

/** Stateless, for the screenshot tests. */
@Composable
internal fun GuideApplyContent(
    state: GuideApplyUiState,
    actions: GuideApplyActions,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(WindowInsets.statusBars)
                .imePadding(),
    ) {
        GuideTopBar(stringResource(if (state.approved) Res.string.guide_seero_title else Res.string.guide_apply_title), actions.onBack)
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
            state.approved -> state.application?.let { Approved(state, it, actions, Modifier.weight(1f)) }
            else -> FormAndSend(state, actions)
        }
    }
}

/** Approved: the badge, what was sent, and the payout details' page; nothing else changes now. */
@Composable
private fun Approved(
    state: GuideApplyUiState,
    application: GuideApplicationDto,
    actions: GuideApplyActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
    ) {
        if (state.problem == ApplyProblem.ApprovedMeanwhile) GuideErrorLine(stringResource(Res.string.guide_apply_approved_meanwhile))
        StatusCard(application)
        Text(
            text = stringResource(Res.string.guide_apply_years_value, application.experienceYears),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(text = application.experience, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Summary(Res.string.guide_apply_regions, application.regions.joinToString(LIST_SEPARATOR))
        if (state.languages.isNotEmpty()) {
            Summary(Res.string.guide_apply_languages, state.languages.map { languageName(it) }.joinToString(LIST_SEPARATOR))
        }
        Summary(
            Res.string.guide_apply_payout_title,
            "${application.payout.holderName}$LIST_SEPARATOR${SeeroFormat.ltr(application.payout.hint)}",
        )
        SeeroSecondaryButton(
            modifier = Modifier.fillMaxWidth(),
            props =
                SeeroSecondaryButton.Props(
                    text = stringResource(Res.string.guide_apply_change_payout),
                    onClick = actions.onPayout,
                    testTag = APPLY_CHANGE_PAYOUT_TAG,
                ),
        )
    }
}

@Composable
private fun Summary(
    label: StringResource,
    value: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = SeeroTheme.colors.onSurfaceSecondary)
        Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** The application's state: waiting, approved, or not approved with staff's reason. */
@Composable
private fun StatusCard(application: GuideApplicationDto) {
    val sent = parseInstant(application.submittedAt)?.let { SeeroFormat.date(cairoDate(it)) }
    val reviewed = parseInstant(application.reviewedAt)?.let { SeeroFormat.date(cairoDate(it)) }
    val (badge, tone) =
        when (application.status) {
            SeeroGuideStatus.APPROVED -> Res.string.guide_seero_approved_badge to SeeroBadge.Tone.Success
            SeeroGuideStatus.REJECTED -> Res.string.guide_seero_rejected_badge to SeeroBadge.Tone.Tertiary
            else -> Res.string.guide_seero_applied_badge to SeeroBadge.Tone.Secondary
        }
    SeeroCard(Modifier.fillMaxWidth().testTag(APPLY_STATUS_TAG)) {
        Column(Modifier.padding(SeeroSpacing.lg), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            SeeroBadge(props = SeeroBadge.Props(stringResource(badge), tone))
            when (application.status) {
                SeeroGuideStatus.APPROVED -> {
                    CardTitle(stringResource(Res.string.guide_apply_approved_title))
                    reviewed?.let { CardBody(stringResource(Res.string.guide_apply_approved_body, it)) }
                }
                SeeroGuideStatus.REJECTED -> {
                    application.rejectReason?.let { CardBody(stringResource(Res.string.guide_apply_rejected_reason, it)) }
                    CardBody(stringResource(Res.string.guide_apply_rejected_body))
                }
                else -> sent?.let { CardBody(stringResource(Res.string.guide_apply_applied_body, it)) }
            }
        }
    }
}

@Composable
private fun CardTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun CardBody(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = SeeroTheme.colors.onSurfaceSecondary)
}

@Composable
private fun ColumnScope.FormAndSend(
    state: GuideApplyUiState,
    actions: GuideApplyActions,
) {
    Form(state, actions, Modifier.weight(1f))
    StickyActionBar {
        val label =
            when {
                state.saving -> Res.string.guide_apply_sending
                state.status == SeeroGuideStatus.REJECTED -> Res.string.guide_seero_apply_again
                state.status == SeeroGuideStatus.APPLIED -> Res.string.guide_apply_update
                else -> Res.string.guide_apply_send
            }
        SeeroPrimaryButton(
            text = stringResource(label),
            onClick = actions.onSubmit,
            loading = state.saving,
            modifier = Modifier.weight(1f).testTag(APPLY_SEND_TAG),
        )
    }
}

@Composable
private fun Form(
    state: GuideApplyUiState,
    actions: GuideApplyActions,
    modifier: Modifier = Modifier,
) {
    val enabled = !state.saving
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.gutter),
    ) {
        state.application?.let { StatusCard(it) }
            ?: Text(
                text = stringResource(Res.string.guide_apply_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(Res.string.guide_apply_years),
                    value = state.years,
                    onValueChange = actions.onYears,
                    enabled = enabled,
                    error =
                        if (state.yearsInvalid) {
                            stringResource(
                                Res.string.guide_apply_years_invalid,
                                ApplicationLimits.MAX_YEARS,
                            )
                        } else {
                            null
                        },
                    leftToRight = true,
                    keyboard = SeeroFormField.Keyboard.Decimal,
                    testTag = APPLY_YEARS_TAG,
                ),
        )
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(Res.string.guide_apply_experience),
                    value = state.experience,
                    onValueChange = actions.onExperience,
                    enabled = enabled,
                    placeholder = stringResource(Res.string.guide_apply_experience_placeholder),
                    counter = stringResource(Res.string.guide_bio_count, state.experienceLength, ApplicationLimits.MAX_EXPERIENCE),
                    error =
                        if (state.experienceInvalid) {
                            stringResource(Res.string.guide_apply_experience_invalid, ApplicationLimits.MAX_EXPERIENCE)
                        } else {
                            null
                        },
                    keyboard = SeeroFormField.Keyboard.Text,
                    imeAction = ImeAction.Default,
                    minLines = EXPERIENCE_LINES,
                    testTag = APPLY_EXPERIENCE_TAG,
                ),
        )
        Regions(state, actions, enabled)
        if (state.languages.isNotEmpty()) {
            Summary(Res.string.guide_apply_languages, state.languages.map { languageName(it) }.joinToString(LIST_SEPARATOR))
        }
        Text(
            text = stringResource(Res.string.guide_apply_payout_title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        state.application?.payout?.let { payout ->
            CardBody(stringResource(Res.string.guide_apply_payout_again, SeeroFormat.ltr(payout.hint)))
        }
        PayoutFields(
            state = PayoutFieldsState(state.payout, state.holderInvalid, state.detailsInvalid, enabled),
            actions = actions.payout,
        )
        when (val problem = state.problem) {
            null -> Unit
            ApplyProblem.ApprovedMeanwhile -> GuideErrorLine(stringResource(Res.string.guide_apply_approved_meanwhile))
            is ApplyProblem.Failed -> GuideErrorLine(problem.error.localizedMessage())
        }
    }
}

/** The places added, each one removable, and a field to add another (Send adds one typed but not added). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Regions(
    state: GuideApplyUiState,
    actions: GuideApplyActions,
    enabled: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        Text(
            text = stringResource(Res.string.guide_apply_regions),
            style = MaterialTheme.typography.labelLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
        if (state.regions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
            ) {
                state.regions.forEach { region ->
                    val remove = stringResource(Res.string.guide_apply_region_remove, region)
                    SeeroFilterChip(
                        label = region,
                        selected = true,
                        onClick = { if (enabled) actions.onRemoveRegion(region) },
                        icon = SeeroIcons.Close.outlined(),
                        modifier = Modifier.semantics { contentDescription = remove },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                SeeroFormField(
                    props =
                        SeeroFormField.Props(
                            label = stringResource(Res.string.guide_apply_region_field),
                            value = state.regionDraft,
                            onValueChange = actions.onRegionDraft,
                            enabled = enabled,
                            placeholder = stringResource(Res.string.guide_apply_region_placeholder),
                            keyboard = SeeroFormField.Keyboard.Name,
                            imeAction = ImeAction.Done,
                            onImeAction = actions.onAddRegion,
                            testTag = APPLY_REGION_TAG,
                        ),
                )
            }
            SeeroPillButton(
                modifier = Modifier.testTag(APPLY_REGION_ADD_TAG),
                props =
                    SeeroPillButton.Props(
                        text = stringResource(Res.string.guide_apply_region_add),
                        icon = SeeroIcons.Add,
                        onClick = actions.onAddRegion,
                        enabled = enabled && state.canAddRegion,
                    ),
            )
        }
        if (state.regionsInvalid) {
            GuideErrorLine(
                stringResource(Res.string.guide_apply_regions_invalid, ApplicationLimits.MAX_REGIONS, ApplicationLimits.MAX_REGION),
            )
        }
    }
}

private const val LIST_SEPARATOR = " · "

/** The experience box's height in lines: room for a few sentences before it grows. */
private const val EXPERIENCE_LINES = 4

internal const val APPLY_STATUS_TAG = "guide_apply_status"
internal const val APPLY_YEARS_TAG = "guide_apply_years"
internal const val APPLY_EXPERIENCE_TAG = "guide_apply_experience"
internal const val APPLY_REGION_TAG = "guide_apply_region"
internal const val APPLY_REGION_ADD_TAG = "guide_apply_region_add"
internal const val APPLY_SEND_TAG = "guide_apply_send"
internal const val APPLY_CHANGE_PAYOUT_TAG = "guide_apply_change_payout"
