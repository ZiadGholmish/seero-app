package eg.seero.feature.reviews.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import eg.seero.core.catalog.model.MAX_STARS
import eg.seero.core.designsystem.components.ImageGround
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.components.SeeroNeedsConnection
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.components.rememberSyncedText
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.platform.rememberPhotoPicker
import eg.seero.core.designsystem.theme.SeeroAlpha
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_back
import eg.seero.core.localization.generated.resources.error_title_not_done
import eg.seero.core.localization.generated.resources.error_title_photo
import eg.seero.core.localization.generated.resources.review_add_photos
import eg.seero.core.localization.generated.resources.review_already
import eg.seero.core.localization.generated.resources.review_done
import eg.seero.core.localization.generated.resources.review_error_not_found
import eg.seero.core.localization.generated.resources.review_error_not_yet
import eg.seero.core.localization.generated.resources.review_error_photo_type
import eg.seero.core.localization.generated.resources.review_error_too_large
import eg.seero.core.localization.generated.resources.review_moderation_note
import eg.seero.core.localization.generated.resources.review_photo
import eg.seero.core.localization.generated.resources.review_photos_failed
import eg.seero.core.localization.generated.resources.review_photos_hint
import eg.seero.core.localization.generated.resources.review_photos_label
import eg.seero.core.localization.generated.resources.review_remove_photo
import eg.seero.core.localization.generated.resources.review_star
import eg.seero.core.localization.generated.resources.review_stars_label
import eg.seero.core.localization.generated.resources.review_stars_missing
import eg.seero.core.localization.generated.resources.review_submit
import eg.seero.core.localization.generated.resources.review_submitting
import eg.seero.core.localization.generated.resources.review_text_count
import eg.seero.core.localization.generated.resources.review_text_label
import eg.seero.core.localization.generated.resources.review_text_placeholder
import eg.seero.core.localization.generated.resources.review_text_too_long
import eg.seero.core.localization.generated.resources.review_thanks
import eg.seero.core.localization.generated.resources.review_title
import eg.seero.feature.reviews.model.ReviewLimits
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Review a trip (M3-M4), pushed from My trips' "Rate your trip" (bar hidden). The handoffs draw no such page; the
 * layout is this step's and follows Edit personal info (top bar, a scrolling form, the coral step forward in the sticky
 * bar): the stars, the text, the photos, the moderation note. Sent, the form gives way to the thanks and "Done".
 *
 * [onBack] leaves it (unsent, or after sending); [onDone] is "Done" after sending.
 */
@Composable
internal fun WriteReviewScreen(
    ref: String,
    title: String?,
    onBack: () -> Unit,
    onDone: () -> Unit,
    viewModel: WriteReviewViewModel = koinViewModel(key = "review:$ref") { parametersOf(ref, title) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val picker = rememberPhotoPicker(maxPhotos = ReviewLimits.MAX_PHOTOS, onPicked = viewModel::addPhotos)
    WriteReviewContent(
        state = state,
        actions =
            WriteReviewActions(
                onBack = onBack,
                onDone = onDone,
                onRating = viewModel::setRating,
                onText = viewModel::setText,
                onAddPhotos = { picker.pick(state.photoSlotsLeft) },
                onRemovePhoto = viewModel::removePhoto,
                onSubmit = viewModel::submit,
                onDismissProblem = viewModel::dismissProblem,
            ),
    )
}

internal class WriteReviewActions(
    val onBack: () -> Unit = {},
    val onDone: () -> Unit = {},
    val onRating: (Int) -> Unit = {},
    val onText: (String) -> Unit = {},
    val onAddPhotos: () -> Unit = {},
    val onRemovePhoto: (Int) -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onDismissProblem: () -> Unit = {},
)

/** Stateless, for the screenshot tests. */
@Composable
internal fun WriteReviewContent(
    state: WriteReviewUiState,
    actions: WriteReviewActions,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(WindowInsets.statusBars)
                .imePadding(),
    ) {
        TopBar(state.title, actions.onBack)
        val outcome = state.outcome
        if (outcome != null) {
            Sent(outcome, Modifier.weight(1f))
            StickyActionBar {
                SeeroPrimaryButton(
                    text = stringResource(Res.string.review_done),
                    onClick = actions.onDone,
                    modifier = Modifier.weight(1f).testTag(REVIEW_DONE_TAG),
                )
            }
        } else {
            Form(state, actions, Modifier.weight(1f))
            StickyActionBar {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                    SeeroPrimaryButton(
                        text = stringResource(if (state.submitting) Res.string.review_submitting else Res.string.review_submit),
                        onClick = actions.onSubmit,
                        loading = state.submitting,
                        // Offline (MO-M3): the review stays written; it is sent only once the phone is back online.
                        enabled = !state.offline || state.submitting,
                        modifier = Modifier.fillMaxWidth().testTag(REVIEW_SUBMIT_TAG),
                    )
                    if (state.offline && !state.submitting) SeeroNeedsConnection()
                }
            }
        }
    }
}

/** The 64dp top bar: back (auto-mirrored), "Rate your trip" and the trip's title under it. */
@Composable
private fun TopBar(
    title: String?,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = SeeroSize.topBar).padding(horizontal = SeeroSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(SeeroSize.touchTarget)) {
            Icon(
                SeeroIcons.ArrowBack.outlined(),
                contentDescription = stringResource(Res.string.action_back),
                // Set, not inherited: iOS roots have no Scaffold to provide a content colour.
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(SeeroSize.iconNav),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.review_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            title?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Form(
    state: WriteReviewUiState,
    actions: WriteReviewActions,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xl),
    ) {
        Stars(state, actions.onRating)
        ReviewText(state, actions.onText)
        Photos(state, actions)
        // The moderation note on the advisory tint (the account prototype's revHint).
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(SeeroTheme.shapes.large)
                    .background(c.secondaryContainer)
                    .padding(SeeroSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        ) {
            Icon(
                SeeroIcons.Info.outlined(),
                contentDescription = null,
                tint = c.onSecondaryContainer,
                modifier = Modifier.size(SeeroSize.iconMedium),
            )
            Text(
                text = stringResource(Res.string.review_moderation_note),
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSecondaryContainer,
            )
        }
        // A send that did not go through is told in the error sheet (ERR-M1); the review stays as typed.
        state.problem?.let { problem ->
            SeeroErrorSheet(
                props =
                    SeeroErrorSheet.Props(
                        error = problem.errorText(),
                        onDismiss = actions.onDismissProblem,
                        testTag = REVIEW_PROBLEM_TAG,
                    ),
            )
        }
    }
}

/** Five stars, each a 48dp target, chosen as one group ("3 stars, selected"). Required: its error after a first "Send". */
@Composable
private fun Stars(
    state: WriteReviewUiState,
    onRating: (Int) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        Text(stringResource(Res.string.review_stars_label), style = MaterialTheme.typography.titleMedium, color = c.onSurface)
        Row(Modifier.selectableGroup()) {
            for (stars in 1..MAX_STARS) {
                val spoken = pluralStringResource(Res.plurals.review_star, stars, stars)
                Box(
                    modifier =
                        Modifier
                            .size(SeeroSize.touchTarget)
                            .selectable(
                                selected = state.rating == stars,
                                enabled = state.editable,
                                role = Role.RadioButton,
                                onClick = { onRating(stars) },
                            ).semantics { contentDescription = spoken }
                            .testTag(starTag(stars)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (stars <= state.rating) SeeroIcons.Star.filled() else SeeroIcons.Star.outlined(),
                        contentDescription = null,
                        tint = if (stars <= state.rating) c.secondary else c.onSurfaceVariant,
                        modifier = Modifier.size(SeeroSize.iconNav),
                    )
                }
            }
        }
        if (state.ratingMissing) FieldError(stringResource(Res.string.review_stars_missing))
    }
}

/**
 * The text, optional: a several-line box drawn as the design system's form field draws its box (one caller, so it
 * stays here), its count at the end under it, red past the server's limit.
 */
@Composable
private fun ReviewText(
    state: WriteReviewUiState,
    onText: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val label = stringResource(Res.string.review_text_label)
    val tooLong = state.textTooLong
    val error = if (tooLong) stringResource(Res.string.review_text_too_long, ReviewLimits.MAX_TEXT) else null
    val shape = SeeroTheme.shapes.medium
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = c.onSurface)
        // Not the view model's text as is: it comes back a frame late, which threw the cursor on iOS (see SyncedText).
        val text = rememberSyncedText(state.text, onText)
        BasicTextField(
            value = text.value,
            onValueChange = text.onValueChange,
            enabled = state.editable,
            minLines = TEXT_MIN_LINES,
            maxLines = TEXT_MAX_LINES,
            cursorBrush = SolidColor(c.primary),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .then(if (state.editable) Modifier else Modifier.alpha(SeeroAlpha.disabledField))
                    .semantics {
                        contentDescription = label
                        error?.let { error(it) }
                    }.testTag(REVIEW_TEXT_TAG),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .clip(shape)
                        .background(c.surface)
                        .border(if (tooLong) SeeroBorder.selected else SeeroBorder.hairline, if (tooLong) c.error else c.outline, shape)
                        .padding(SeeroSpacing.lg),
                ) {
                    if (text.value.isEmpty()) {
                        Text(
                            stringResource(Res.string.review_text_placeholder),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SeeroTheme.colors.onSurfaceDisabled,
                        )
                    }
                    inner()
                }
            },
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { error?.let { FieldError(it) } }
            Text(
                text = stringResource(Res.string.review_text_count, state.text.length, ReviewLimits.MAX_TEXT),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = if (tooLong) c.onErrorContainer else c.onSurfaceVariant,
                // Read as part of the field, not on its own.
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
    }
}

/**
 * The picked photos, each with its remove button, and the "Add photos" tile while there is room: square tiles, three
 * to a row. A plain flow, not a lazy one: five photos at most.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Photos(
    state: WriteReviewUiState,
    actions: WriteReviewActions,
) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(stringResource(Res.string.review_photos_label), style = MaterialTheme.typography.titleMedium, color = c.onSurface)
            Text(
                stringResource(Res.string.review_photos_hint, ReviewLimits.MAX_PHOTOS),
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant,
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        ) {
            state.photos.forEachIndexed { index, photo ->
                PhotoTile(photo, index + 1, enabled = state.editable, onRemove = { actions.onRemovePhoto(photo.id) })
            }
            if (state.photoSlotsLeft > 0) AddPhotosTile(enabled = state.editable, onClick = actions.onAddPhotos)
        }
        if (state.photoFailed) FieldError(stringResource(Res.string.review_photos_failed))
    }
}

/** A picked photo (its compressed JPEG, from memory) with a remove button at its top end corner. */
@Composable
private fun PhotoTile(
    photo: ReviewPhoto,
    position: Int,
    enabled: Boolean,
    onRemove: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val spoken = stringResource(Res.string.review_photo, position)
    Box(Modifier.size(SeeroSize.photoTile).testTag(photoTag(position))) {
        ImageGround(modifier = Modifier.fillMaxSize().clip(SeeroTheme.shapes.medium).clearAndSetSemantics { contentDescription = spoken }) {
            AsyncImage(model = photo.jpeg, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        IconButton(
            onClick = onRemove,
            enabled = enabled,
            modifier = Modifier.align(Alignment.TopEnd).size(SeeroSize.touchTarget).testTag(removePhotoTag(position)),
        ) {
            Box(
                modifier = Modifier.size(SeeroSize.marker).clip(SeeroTheme.shapes.full).background(c.surface),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    SeeroIcons.Close.outlined(),
                    contentDescription = stringResource(Res.string.review_remove_photo, position),
                    tint = c.onSurface,
                    modifier = Modifier.size(SeeroSize.iconSmall),
                )
            }
        }
    }
}

/** "Add photos": a tile the size of a photo on the quiet container fill, a way in rather than the page's goal. */
@Composable
private fun AddPhotosTile(
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val shape = SeeroTheme.shapes.medium
    Column(
        modifier =
            Modifier
                .size(SeeroSize.photoTile)
                .clip(shape)
                .background(c.primaryContainer)
                .border(SeeroBorder.hairline, c.outlineVariant, shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(SeeroSpacing.sm)
                .testTag(ADD_PHOTOS_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(SeeroIcons.Add.outlined(), contentDescription = null, tint = c.primary, modifier = Modifier.size(SeeroSize.iconLarge))
        Text(
            text = stringResource(Res.string.review_add_photos),
            style = MaterialTheme.typography.labelMedium,
            color = c.primary,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

/** Sent: the check, the thanks (or "already reviewed") and the moderation note. */
@Composable
private fun Sent(
    outcome: ReviewOutcome,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(SeeroSpacing.gutter),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SeeroLottie(
            modifier = Modifier.width(SeeroSize.lottieMoment),
            props = SeeroLottie.Props(SeeroLottie.Animation.SuccessCheck),
        )
        Text(
            text = stringResource(if (outcome == ReviewOutcome.Submitted) Res.string.review_thanks else Res.string.review_already),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag(REVIEW_SENT_TAG),
        )
        Text(
            text = stringResource(Res.string.review_moderation_note),
            style = MaterialTheme.typography.bodyMedium,
            color = SeeroTheme.colors.onSurfaceSecondary,
            textAlign = TextAlign.Center,
        )
    }
}

/** An error line under a part of the form, announced at once (as the design system's form field does). */
@Composable
private fun FieldError(text: String) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Icon(
            SeeroIcons.Error.outlined(),
            contentDescription = null,
            tint = c.onErrorContainer,
            modifier = Modifier.size(SeeroSize.iconSmall),
        )
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = c.onErrorContainer)
    }
}

/** The error sheet's words for a send that did not go through, by the refusal's code. */
internal fun SubmitProblem.errorText(): ErrorText =
    when (this) {
        SubmitProblem.NotYet -> ErrorText(Res.string.error_title_not_done, Res.string.review_error_not_yet)
        SubmitProblem.NotFound -> ErrorText(Res.string.error_title_not_done, Res.string.review_error_not_found)
        SubmitProblem.PhotoType -> ErrorText(Res.string.error_title_photo, Res.string.review_error_photo_type)
        SubmitProblem.TooLarge -> ErrorText(Res.string.error_title_photo, Res.string.review_error_too_large)
        is SubmitProblem.Other -> error.errorText()
    }

/** The text box's height before it grows: room for a few sentences. */
private const val TEXT_MIN_LINES = 4

/** Where it stops growing and scrolls inside, so the photos and the note stay within reach of a long text. */
private const val TEXT_MAX_LINES = 10

internal fun starTag(stars: Int) = "review_star_$stars"

internal fun photoTag(position: Int) = "review_photo_$position"

internal fun removePhotoTag(position: Int) = "review_remove_photo_$position"

internal const val REVIEW_TEXT_TAG = "review_text"
internal const val ADD_PHOTOS_TAG = "review_add_photos"
internal const val REVIEW_SUBMIT_TAG = "review_submit"
internal const val REVIEW_DONE_TAG = "review_done"
internal const val REVIEW_SENT_TAG = "review_sent"
internal const val REVIEW_PROBLEM_TAG = "review_problem"
