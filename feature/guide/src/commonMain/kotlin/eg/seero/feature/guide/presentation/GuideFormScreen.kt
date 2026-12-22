package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.account_phone_help
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.auth_profile_save
import eg.seero.core.localization.generated.resources.edit_saving
import eg.seero.core.localization.generated.resources.guide_bio_count
import eg.seero.core.localization.generated.resources.guide_bio_too_long
import eg.seero.core.localization.generated.resources.guide_city_invalid
import eg.seero.core.localization.generated.resources.guide_field_bio
import eg.seero.core.localization.generated.resources.guide_field_bio_placeholder
import eg.seero.core.localization.generated.resources.guide_field_city
import eg.seero.core.localization.generated.resources.guide_field_city_placeholder
import eg.seero.core.localization.generated.resources.guide_field_languages
import eg.seero.core.localization.generated.resources.guide_field_name
import eg.seero.core.localization.generated.resources.guide_field_phone
import eg.seero.core.localization.generated.resources.guide_form_create
import eg.seero.core.localization.generated.resources.guide_form_create_title
import eg.seero.core.localization.generated.resources.guide_form_creating
import eg.seero.core.localization.generated.resources.guide_form_edit_title
import eg.seero.core.localization.generated.resources.guide_form_intro
import eg.seero.core.localization.generated.resources.guide_languages_invalid
import eg.seero.core.localization.generated.resources.guide_name_invalid
import eg.seero.core.localization.generated.resources.guide_title
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.core.localization.mobileDigitsCounter
import eg.seero.feature.guide.model.GuideLimits
import eg.seero.feature.guide.presentation.components.GuideErrorLine
import eg.seero.feature.guide.presentation.components.GuideTopBar
import eg.seero.feature.guide.presentation.components.LanguageChips
import eg.seero.feature.guide.presentation.components.guideProblemSheet
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The guide profile's form (MG-M1), pushed from the guide page. [onDone] once it is saved (the guide page says so). */
@Composable
internal fun GuideFormScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    viewModel: GuideFormViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(state.done) { if (state.done) done() }
    GuideFormContent(
        state = state,
        actions =
            GuideFormActions(
                onBack = onBack,
                onName = viewModel::setName,
                onPhone = viewModel::setPhone,
                onCity = viewModel::setCity,
                onLanguage = viewModel::toggleLanguage,
                onBio = viewModel::setBio,
                onSave = viewModel::save,
                onRetry = viewModel::load,
                onDismissProblem = viewModel::dismissProblem,
            ),
    )
}

internal class GuideFormActions(
    val onBack: () -> Unit = {},
    val onName: (String) -> Unit = {},
    val onPhone: (String) -> Unit = {},
    val onCity: (String) -> Unit = {},
    val onLanguage: (String) -> Unit = {},
    val onBio: (String) -> Unit = {},
    val onSave: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onDismissProblem: () -> Unit = {},
)

/** Stateless, for the screenshot tests: Edit personal info's layout, the save in the sticky bar. */
@Composable
internal fun GuideFormContent(
    state: GuideFormUiState,
    actions: GuideFormActions,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(WindowInsets.statusBars)
                .imePadding(),
    ) {
        val loadError = state.loadError
        val title =
            when {
                // Not known yet whether this is a create or an edit.
                state.loading || loadError != null -> Res.string.guide_title
                state.editing -> Res.string.guide_form_edit_title
                else -> Res.string.guide_form_create_title
            }
        GuideTopBar(stringResource(title), actions.onBack)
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
            else -> FormAndSave(state, actions)
        }
    }
}

@Composable
private fun ColumnScope.FormAndSave(
    state: GuideFormUiState,
    actions: GuideFormActions,
) {
    Form(state, actions, Modifier.weight(1f))
    StickyActionBar {
        val label =
            when {
                state.saving && state.editing -> Res.string.edit_saving
                state.saving -> Res.string.guide_form_creating
                state.editing -> Res.string.auth_profile_save
                else -> Res.string.guide_form_create
            }
        SeeroPrimaryButton(
            text = stringResource(label),
            onClick = actions.onSave,
            loading = state.saving,
            modifier = Modifier.weight(1f).testTag(FORM_SAVE_TAG),
        )
    }
}

@Composable
private fun Form(
    state: GuideFormUiState,
    actions: GuideFormActions,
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
        Text(
            text = stringResource(Res.string.guide_form_intro),
            style = MaterialTheme.typography.bodyLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(Res.string.guide_field_name),
                    value = state.name,
                    onValueChange = actions.onName,
                    enabled = enabled,
                    error = if (state.nameInvalid) stringResource(Res.string.guide_name_invalid) else null,
                    keyboard = SeeroFormField.Keyboard.Name,
                    testTag = FORM_NAME_TAG,
                ),
        )
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(Res.string.guide_field_phone),
                    value = state.phone,
                    onValueChange = actions.onPhone,
                    enabled = enabled,
                    leadingIcon = SeeroIcons.Smartphone,
                    counter = mobileDigitsCounter(state.digits),
                    support = stringResource(Res.string.account_phone_help),
                    supportIsHelp = true,
                    error = state.phoneProblem?.localizedMessage(),
                    leftToRight = true,
                    keyboard = SeeroFormField.Keyboard.Phone,
                    testTag = FORM_PHONE_TAG,
                ),
        )
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(Res.string.guide_field_city),
                    value = state.city,
                    onValueChange = actions.onCity,
                    enabled = enabled,
                    leadingIcon = SeeroIcons.Place,
                    placeholder = stringResource(Res.string.guide_field_city_placeholder),
                    error = if (state.cityInvalid) stringResource(Res.string.guide_city_invalid) else null,
                    keyboard = SeeroFormField.Keyboard.Name,
                    testTag = FORM_CITY_TAG,
                ),
        )
        Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Text(
                text = stringResource(Res.string.guide_field_languages),
                style = MaterialTheme.typography.labelLarge,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
            LanguageChips(selected = state.languages, onToggle = actions.onLanguage, enabled = enabled)
            if (state.languagesInvalid) GuideErrorLine(stringResource(Res.string.guide_languages_invalid))
        }
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(Res.string.guide_field_bio),
                    value = state.bio,
                    onValueChange = actions.onBio,
                    enabled = enabled,
                    placeholder = stringResource(Res.string.guide_field_bio_placeholder),
                    counter = stringResource(Res.string.guide_bio_count, state.bioLength, GuideLimits.MAX_BIO),
                    error = if (state.bioTooLong) stringResource(Res.string.guide_bio_too_long, GuideLimits.MAX_BIO) else null,
                    keyboard = SeeroFormField.Keyboard.Text,
                    imeAction = ImeAction.Default,
                    minLines = BIO_LINES,
                    testTag = FORM_BIO_TAG,
                ),
        )
        guideProblemSheet(state.problem, actions.onDismissProblem)?.let { SeeroErrorSheet(props = it) }
    }
}

/** The bio box's height in lines: room for a few sentences before it grows. */
private const val BIO_LINES = 4

internal const val FORM_NAME_TAG = "guide_form_name"
internal const val FORM_PHONE_TAG = "guide_form_phone"
internal const val FORM_CITY_TAG = "guide_form_city"
internal const val FORM_BIO_TAG = "guide_form_bio"
internal const val FORM_SAVE_TAG = "guide_form_save"
