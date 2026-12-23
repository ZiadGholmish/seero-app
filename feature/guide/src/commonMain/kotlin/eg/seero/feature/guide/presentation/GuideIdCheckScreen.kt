package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPillButton
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.platform.rememberPhotoCamera
import eg.seero.core.designsystem.platform.rememberPhotoPicker
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.error_title_photo
import eg.seero.core.localization.generated.resources.guide_apply_rejected_reason
import eg.seero.core.localization.generated.resources.guide_id_added
import eg.seero.core.localization.generated.resources.guide_id_back
import eg.seero.core.localization.generated.resources.guide_id_badge_needed
import eg.seero.core.localization.generated.resources.guide_id_badge_rejected
import eg.seero.core.localization.generated.resources.guide_id_badge_submitted
import eg.seero.core.localization.generated.resources.guide_id_badge_verified
import eg.seero.core.localization.generated.resources.guide_id_camera_blocked_body
import eg.seero.core.localization.generated.resources.guide_id_camera_blocked_title
import eg.seero.core.localization.generated.resources.guide_id_card_hint
import eg.seero.core.localization.generated.resources.guide_id_card_title
import eg.seero.core.localization.generated.resources.guide_id_choose
import eg.seero.core.localization.generated.resources.guide_id_front
import eg.seero.core.localization.generated.resources.guide_id_intro
import eg.seero.core.localization.generated.resources.guide_id_needed_body
import eg.seero.core.localization.generated.resources.guide_id_not_applied
import eg.seero.core.localization.generated.resources.guide_id_pick_failed
import eg.seero.core.localization.generated.resources.guide_id_privacy
import eg.seero.core.localization.generated.resources.guide_id_rejected_body
import eg.seero.core.localization.generated.resources.guide_id_selfie
import eg.seero.core.localization.generated.resources.guide_id_selfie_hint
import eg.seero.core.localization.generated.resources.guide_id_send
import eg.seero.core.localization.generated.resources.guide_id_sending
import eg.seero.core.localization.generated.resources.guide_id_submitted_body
import eg.seero.core.localization.generated.resources.guide_id_take
import eg.seero.core.localization.generated.resources.guide_id_title
import eg.seero.core.localization.generated.resources.guide_id_unreadable_body
import eg.seero.core.localization.generated.resources.guide_id_unreadable_title
import eg.seero.core.localization.generated.resources.guide_id_verified_body
import eg.seero.core.localization.generated.resources.guide_id_verified_meanwhile
import eg.seero.core.localization.generated.resources.guide_id_verified_title
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.guide.model.GuideIdCheckDto
import eg.seero.feature.guide.model.GuideIdCheckStatus
import eg.seero.feature.guide.presentation.components.GuideStateView
import eg.seero.feature.guide.presentation.components.GuideSuspendedView
import eg.seero.feature.guide.presentation.components.GuideTopBar
import eg.seero.feature.guide.presentation.components.cairoDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Seero guide's ID check (MGV-M1), pushed from the application page. The handoff has no guide screens: this follows
 * the application page (a status card, then the parts, a sticky coral Send). Each photo comes from the camera (the front
 * one for the selfie) or the library; failures of a step on the page go to the error sheet (ERR-M1). [onDone] after a
 * send (the application page, under it, reads the check again).
 */
@Composable
internal fun GuideIdCheckScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: GuideIdCheckViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val done by rememberUpdatedState(onDone)
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.done) { if (state.done) done() }
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    // One picker and one camera per part: each answer lands on the part it was opened for, also after the activity was
    // recreated while the camera app was in front.
    val frontPicker = rememberPhotoPicker(maxPhotos = 1) { jpegs, failed -> viewModel.photoPicked(IdSlot.Front, jpegs, failed) }
    val backPicker = rememberPhotoPicker(maxPhotos = 1) { jpegs, failed -> viewModel.photoPicked(IdSlot.Back, jpegs, failed) }
    val selfiePicker = rememberPhotoPicker(maxPhotos = 1) { jpegs, failed -> viewModel.photoPicked(IdSlot.Selfie, jpegs, failed) }
    val frontCamera = rememberPhotoCamera { viewModel.cameraShot(IdSlot.Front, it) }
    val backCamera = rememberPhotoCamera { viewModel.cameraShot(IdSlot.Back, it) }
    val selfieCamera = rememberPhotoCamera { viewModel.cameraShot(IdSlot.Selfie, it) }
    GuideIdCheckContent(
        state = state,
        actions =
            GuideIdCheckActions(
                onBack = onBack,
                onRetry = viewModel::load,
                onTake = { slot ->
                    when (slot) {
                        IdSlot.Front -> frontCamera.take(front = false)
                        IdSlot.Back -> backCamera.take(front = false)
                        IdSlot.Selfie -> selfieCamera.take(front = true)
                    }
                },
                onChoose = { slot ->
                    when (slot) {
                        IdSlot.Front -> frontPicker.pick(1)
                        IdSlot.Back -> backPicker.pick(1)
                        IdSlot.Selfie -> selfiePicker.pick(1)
                    }
                },
                onSend = viewModel::submit,
                onDismissProblem = viewModel::dismissProblem,
            ),
        cameraAvailable = frontCamera.available,
    )
}

internal class GuideIdCheckActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onTake: (IdSlot) -> Unit = {},
    val onChoose: (IdSlot) -> Unit = {},
    val onSend: () -> Unit = {},
    val onDismissProblem: () -> Unit = {},
)

/** Stateless, for the screenshot tests. [cameraAvailable] false (a simulator) offers the library only. */
@Composable
internal fun GuideIdCheckContent(
    state: GuideIdCheckUiState,
    actions: GuideIdCheckActions,
    cameraAvailable: Boolean = true,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface)
                .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        idProblemSheet(state.problem, actions.onDismissProblem)?.let { SeeroErrorSheet(props = it) }
        GuideTopBar(stringResource(Res.string.guide_id_title), actions.onBack)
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
            state.notApplied ->
                Box(Modifier.weight(1f).testTag(ID_NOT_APPLIED_TAG)) {
                    GuideStateView(
                        title = stringResource(Res.string.guide_id_title),
                        message = stringResource(Res.string.guide_id_not_applied),
                        icon = SeeroIcons.Badge,
                    )
                }
            state.verified -> state.check?.let { Verified(it, Modifier.weight(1f)) }
            else -> PhotosAndSend(state, actions, cameraAvailable)
        }
    }
}

/** What the error sheet says for [problem] (ERR-M1), or null with none. */
@Composable
internal fun idProblemSheet(
    problem: IdProblem?,
    onDismiss: () -> Unit,
): SeeroErrorSheet.Props? =
    when (problem) {
        null -> null
        IdProblem.Unreadable ->
            SeeroErrorSheet.Props(
                error = ErrorText(Res.string.guide_id_unreadable_title, Res.string.guide_id_unreadable_body),
                onDismiss = onDismiss,
            )
        IdProblem.VerifiedMeanwhile ->
            SeeroErrorSheet.Props(
                error = ErrorText(Res.string.guide_id_verified_title, Res.string.guide_id_verified_meanwhile),
                onDismiss = onDismiss,
                // Good news (staff verified it meanwhile), not a fault, as the application's "approved meanwhile".
                tone = SeeroErrorSheet.Tone.Good,
            )
        IdProblem.PhotoFailed ->
            SeeroErrorSheet.Props(error = ErrorText(Res.string.error_title_photo, Res.string.guide_id_pick_failed), onDismiss = onDismiss)
        IdProblem.CameraBlocked ->
            SeeroErrorSheet.Props(
                error = ErrorText(Res.string.guide_id_camera_blocked_title, Res.string.guide_id_camera_blocked_body),
                onDismiss = onDismiss,
            )
        is IdProblem.Failed -> SeeroErrorSheet.Props(error = problem.error.errorText(), onDismiss = onDismiss)
    }

@Composable
private fun Verified(
    check: GuideIdCheckDto,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
    ) {
        IdCheckStatusCard(check)
        PrivacyLine()
    }
}

@Composable
private fun ColumnScope.PhotosAndSend(
    state: GuideIdCheckUiState,
    actions: GuideIdCheckActions,
    cameraAvailable: Boolean,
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
        val check = state.check
        // Waiting or refused: the card says so (staff's reason) above the parts; nothing sent yet: what and why.
        if (check != null && check.status != GuideIdCheckStatus.NOT_SUBMITTED) {
            IdCheckStatusCard(check)
        } else {
            Text(
                text = stringResource(Res.string.guide_id_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        }
        IdSlot.entries.forEach { slot ->
            PhotoPart(
                slot = slot,
                photo = state.photos[slot],
                enabled = state.editable,
                cameraAvailable = cameraAvailable,
                actions = actions,
            )
        }
        PrivacyLine()
    }
    StickyActionBar {
        SeeroPrimaryButton(
            text = stringResource(if (state.sending) Res.string.guide_id_sending else Res.string.guide_id_send),
            onClick = actions.onSend,
            enabled = state.canSend,
            loading = state.sending,
            modifier = Modifier.weight(1f).testTag(ID_SEND_TAG),
        )
    }
}

/** One part: what it is and how to take it, its photo (or the space it will take), and the camera and the library. */
@Composable
private fun PhotoPart(
    slot: IdSlot,
    photo: IdPhoto?,
    enabled: Boolean,
    cameraAvailable: Boolean,
    actions: GuideIdCheckActions,
) {
    val label = stringResource(slot.label)
    SeeroCard(Modifier.fillMaxWidth().testTag(idSlotTag(slot))) {
        Column(Modifier.padding(SeeroSpacing.lg), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(if (slot == IdSlot.Selfie) Res.string.guide_id_selfie_hint else Res.string.guide_id_card_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
            PhotoFrame(photo, stringResource(Res.string.guide_id_added, label))
            Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                if (cameraAvailable) {
                    SeeroPillButton(
                        modifier = Modifier.testTag(idTakeTag(slot)),
                        props =
                            SeeroPillButton.Props(
                                text = stringResource(Res.string.guide_id_take),
                                icon = SeeroIcons.AddAPhoto,
                                onClick = { actions.onTake(slot) },
                                enabled = enabled,
                            ),
                    )
                }
                SeeroPillButton(
                    modifier = Modifier.testTag(idChooseTag(slot)),
                    props =
                        SeeroPillButton.Props(
                            text = stringResource(Res.string.guide_id_choose),
                            icon = SeeroIcons.Add,
                            onClick = { actions.onChoose(slot) },
                            enabled = enabled,
                        ),
                )
            }
        }
    }
}

/**
 * The photo in the space an ID card takes (reserved before there is one, so nothing moves when it arrives). Drawn from
 * the bytes in memory with Coil's caches off: the photo is never written to the disk cache, nor kept in memory past the
 * page (MGV-B2 privacy).
 */
@Composable
private fun PhotoFrame(
    photo: IdPhoto?,
    addedDescription: String,
) {
    val shape = SeeroTheme.shapes.medium
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .aspectRatio(ID_CARD_RATIO)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (photo == null) {
            Icon(
                SeeroIcons.AddAPhoto.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SeeroSize.iconState),
            )
        } else {
            val context = LocalPlatformContext.current
            val request =
                remember(photo, context) {
                    ImageRequest
                        .Builder(context)
                        .data(photo.jpeg)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .build()
                }
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().semantics { contentDescription = addedDescription },
            )
        }
    }
}

/** The check's state: needed, waiting for staff (since when), verified (when), or refused with staff's reason. */
@Composable
internal fun IdCheckStatusCard(
    check: GuideIdCheckDto,
    modifier: Modifier = Modifier,
    footer: @Composable ColumnScope.() -> Unit = {},
) {
    val sent = parseInstant(check.submittedAt)?.let { SeeroFormat.date(cairoDate(it)) }
    val decided = parseInstant(check.decidedAt)?.let { SeeroFormat.date(cairoDate(it)) }
    val (badge, tone) =
        when (check.status) {
            GuideIdCheckStatus.NOT_SUBMITTED -> Res.string.guide_id_badge_needed to SeeroBadge.Tone.Tertiary
            GuideIdCheckStatus.VERIFIED -> Res.string.guide_id_badge_verified to SeeroBadge.Tone.Success
            GuideIdCheckStatus.REJECTED -> Res.string.guide_id_badge_rejected to SeeroBadge.Tone.Tertiary
            // SUBMITTED, and a state newer than this build: with staff.
            else -> Res.string.guide_id_badge_submitted to SeeroBadge.Tone.Secondary
        }
    SeeroCard(modifier.fillMaxWidth().testTag(ID_STATUS_TAG)) {
        Column(Modifier.padding(SeeroSpacing.lg), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                Text(
                    text = stringResource(Res.string.guide_id_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                SeeroBadge(props = SeeroBadge.Props(stringResource(badge), tone))
            }
            when (check.status) {
                GuideIdCheckStatus.NOT_SUBMITTED -> StatusBody(stringResource(Res.string.guide_id_needed_body))
                GuideIdCheckStatus.VERIFIED -> decided?.let { StatusBody(stringResource(Res.string.guide_id_verified_body, it)) }
                GuideIdCheckStatus.REJECTED -> {
                    check.rejectReason?.takeIf { it.isNotBlank() }?.let {
                        StatusBody(stringResource(Res.string.guide_apply_rejected_reason, it))
                    }
                    StatusBody(stringResource(Res.string.guide_id_rejected_body))
                }
                else -> sent?.let { StatusBody(stringResource(Res.string.guide_id_submitted_body, it)) }
            }
            footer()
        }
    }
}

@Composable
private fun StatusBody(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = SeeroTheme.colors.onSurfaceSecondary)
}

/** Who sees the photos and how long they are kept, with the lock: said before anything is sent. */
@Composable
private fun PrivacyLine() {
    Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm), verticalAlignment = Alignment.Top) {
        Icon(
            SeeroIcons.Lock.outlined(),
            contentDescription = null,
            tint = SeeroTheme.colors.onSurfaceSecondary,
            modifier = Modifier.size(SeeroSize.iconNav),
        )
        Text(
            text = stringResource(Res.string.guide_id_privacy),
            style = MaterialTheme.typography.bodySmall,
            color = SeeroTheme.colors.onSurfaceSecondary,
            modifier = Modifier.weight(1f),
        )
    }
}

private val IdSlot.label: StringResource
    get() =
        when (this) {
            IdSlot.Front -> Res.string.guide_id_front
            IdSlot.Back -> Res.string.guide_id_back
            IdSlot.Selfie -> Res.string.guide_id_selfie
        }

/** An ID-1 card (the Egyptian national ID's format, 85.6 × 54 mm): the selfie is cropped to the same frame. */
private const val ID_CARD_RATIO = 85.6f / 54f

internal fun idSlotTag(slot: IdSlot) = "guide_id_slot_${slot.name.lowercase()}"

internal fun idTakeTag(slot: IdSlot) = "guide_id_take_${slot.name.lowercase()}"

internal fun idChooseTag(slot: IdSlot) = "guide_id_choose_${slot.name.lowercase()}"

internal const val ID_STATUS_TAG = "guide_id_status"
internal const val ID_SEND_TAG = "guide_id_send"
internal const val ID_NOT_APPLIED_TAG = "guide_id_not_applied"
