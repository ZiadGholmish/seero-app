package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.catalog.presentation.components.InitialAvatar
import eg.seero.core.catalog.presentation.components.Tint
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPillButton
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroSkeleton
import eg.seero.core.designsystem.components.SeeroSkeletonBlock
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.platform.rememberPhotoPicker
import eg.seero.core.designsystem.platform.rememberShareSheet
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.action_share
import eg.seero.core.localization.generated.resources.error_title_photo
import eg.seero.core.localization.generated.resources.guide_applied_notice
import eg.seero.core.localization.generated.resources.guide_assignments_entry_sub
import eg.seero.core.localization.generated.resources.guide_assignments_title
import eg.seero.core.localization.generated.resources.guide_code_body
import eg.seero.core.localization.generated.resources.guide_code_copied
import eg.seero.core.localization.generated.resources.guide_code_copy
import eg.seero.core.localization.generated.resources.guide_code_new
import eg.seero.core.localization.generated.resources.guide_code_share_text
import eg.seero.core.localization.generated.resources.guide_code_title
import eg.seero.core.localization.generated.resources.guide_created_notice
import eg.seero.core.localization.generated.resources.guide_days_saved_notice
import eg.seero.core.localization.generated.resources.guide_days_title
import eg.seero.core.localization.generated.resources.guide_details_bio
import eg.seero.core.localization.generated.resources.guide_details_title
import eg.seero.core.localization.generated.resources.guide_earnings_entry_sub
import eg.seero.core.localization.generated.resources.guide_earnings_title
import eg.seero.core.localization.generated.resources.guide_edit
import eg.seero.core.localization.generated.resources.guide_field_city
import eg.seero.core.localization.generated.resources.guide_field_languages
import eg.seero.core.localization.generated.resources.guide_field_phone
import eg.seero.core.localization.generated.resources.guide_intro_body
import eg.seero.core.localization.generated.resources.guide_intro_point_code
import eg.seero.core.localization.generated.resources.guide_intro_point_days
import eg.seero.core.localization.generated.resources.guide_intro_point_fee
import eg.seero.core.localization.generated.resources.guide_intro_start
import eg.seero.core.localization.generated.resources.guide_intro_title
import eg.seero.core.localization.generated.resources.guide_payout_entry_sub
import eg.seero.core.localization.generated.resources.guide_payout_title
import eg.seero.core.localization.generated.resources.guide_photo_add
import eg.seero.core.localization.generated.resources.guide_photo_change
import eg.seero.core.localization.generated.resources.guide_photo_remove
import eg.seero.core.localization.generated.resources.guide_photo_too_big
import eg.seero.core.localization.generated.resources.guide_photo_unreadable
import eg.seero.core.localization.generated.resources.guide_photo_uploading
import eg.seero.core.localization.generated.resources.guide_rotate_body
import eg.seero.core.localization.generated.resources.guide_rotate_confirm
import eg.seero.core.localization.generated.resources.guide_rotate_keep
import eg.seero.core.localization.generated.resources.guide_rotate_title
import eg.seero.core.localization.generated.resources.guide_rotated_notice
import eg.seero.core.localization.generated.resources.guide_seero_applied_badge
import eg.seero.core.localization.generated.resources.guide_seero_applied_body
import eg.seero.core.localization.generated.resources.guide_seero_apply
import eg.seero.core.localization.generated.resources.guide_seero_apply_again
import eg.seero.core.localization.generated.resources.guide_seero_approved_badge
import eg.seero.core.localization.generated.resources.guide_seero_approved_body
import eg.seero.core.localization.generated.resources.guide_seero_none_body
import eg.seero.core.localization.generated.resources.guide_seero_rejected_badge
import eg.seero.core.localization.generated.resources.guide_seero_rejected_body
import eg.seero.core.localization.generated.resources.guide_seero_title
import eg.seero.core.localization.generated.resources.guide_seero_view
import eg.seero.core.localization.generated.resources.guide_title
import eg.seero.core.localization.generated.resources.profile_saved
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.guide.model.GuideProfileDto
import eg.seero.feature.guide.model.SeeroGuideStatus
import eg.seero.feature.guide.presentation.components.GUIDE_SUSPENDED_TAG
import eg.seero.feature.guide.presentation.components.GuideSuspendedView
import eg.seero.feature.guide.presentation.components.GuideTopBar
import eg.seero.feature.guide.presentation.components.daysCountText
import eg.seero.feature.guide.presentation.components.languageName
import eg.seero.feature.guide.presentation.components.rememberClipboardWriter
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Work as a trip guide (MG-M1), pushed from Profile. [onEdit] opens the profile's form: creating one when the account
 * has none, editing it otherwise. [onDays] opens the days calendar; [onAssignments] guide mode's Assignments (MG-M2).
 */
@Composable
internal fun GuideScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDays: () -> Unit,
    onAssignments: () -> Unit,
    onApply: () -> Unit,
    onEarnings: () -> Unit,
    onPayout: () -> Unit,
    viewModel: GuideViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Back from the form or the calendar, or the app brought forward: staff may have suspended the guide meanwhile.
    RefreshesOnReturn(viewModel::load)
    val picker = rememberPhotoPicker(maxPhotos = 1, onPicked = viewModel::photoPicked)
    val sharer = rememberShareSheet()
    val clipboard = rememberClipboardWriter()
    val scope = rememberCoroutineScope()
    val shareText = state.profile?.let { stringResource(Res.string.guide_code_share_text, it.inviteCode) }
    var rotateOpen by rememberSaveable { mutableStateOf(false) }

    GuideContent(
        state = state,
        actions =
            GuideActions(
                onBack = onBack,
                onRetry = viewModel::load,
                onCreate = onEdit,
                onEdit = onEdit,
                onDays = onDays,
                onPickPhoto = { picker.pick(1) },
                onRemovePhoto = viewModel::removePhoto,
                onCopy = {
                    state.profile?.let { profile ->
                        scope.launch {
                            clipboard.write(profile.inviteCode)
                            viewModel.copied()
                        }
                    }
                },
                onShare = { anchor -> shareText?.let { sharer.shareText(it, anchor) } },
                onNewCode = { rotateOpen = true },
                onMessageShown = viewModel::messageShown,
                onAssignments = onAssignments,
                onApply = onApply,
                onEarnings = onEarnings,
                onPayout = onPayout,
            ),
    )
    if (rotateOpen) {
        SeeroBottomSheet(
            props =
                rotateSheetProps(
                    onRotate = {
                        rotateOpen = false
                        viewModel.rotateInviteCode()
                    },
                    onDismiss = { rotateOpen = false },
                ),
        ) { RotateSheetBody() }
    }
}

/** "New code?": the old code stops working, so it is asked first. Shared with the screenshot test (sheet content only). */
@Composable
internal fun rotateSheetProps(
    onRotate: () -> Unit,
    onDismiss: () -> Unit,
) = SeeroBottomSheet.Props(
    title = stringResource(Res.string.guide_rotate_title),
    onDismiss = onDismiss,
    actions =
        listOf(
            SeeroBottomSheet.Action(
                text = stringResource(Res.string.guide_rotate_confirm),
                onClick = onRotate,
                testTag = ROTATE_CONFIRM_TAG,
            ),
        ),
    cancel = SeeroBottomSheet.Action(text = stringResource(Res.string.guide_rotate_keep), onClick = onDismiss),
)

@Composable
internal fun RotateSheetBody() {
    Text(
        text = stringResource(Res.string.guide_rotate_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

internal class GuideActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onCreate: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onDays: () -> Unit = {},
    val onPickPhoto: () -> Unit = {},
    val onRemovePhoto: () -> Unit = {},
    val onCopy: () -> Unit = {},
    /** The Share button's bounds in the root, for iPad's popover. */
    val onShare: (anchor: Rect?) -> Unit = {},
    val onNewCode: () -> Unit = {},
    val onMessageShown: () -> Unit = {},
    /** Guide mode's Assignments (MG-M2). */
    val onAssignments: () -> Unit = {},
    /** MGP-M1: the Seero guide application, the earnings, the payout details. */
    val onApply: () -> Unit = {},
    val onEarnings: () -> Unit = {},
    val onPayout: () -> Unit = {},
)

/** Stateless, for the screenshot tests. A white (`surface`) page, as Profile's settings pages. */
@Composable
internal fun GuideContent(
    state: GuideUiState,
    actions: GuideActions,
) {
    val snackbar = remember { SnackbarHostState() }
    // A failure is told in the error sheet (ERR-M1), a done thing in the snackbar.
    val failure = state.message?.let { failureText(it) }
    val message = state.message?.takeIf { failure == null }?.let { messageText(it) }
    // The flag is cleared once the snackbar has gone (Profile's rule, M3-M0b review #1): clearing it first would cancel it.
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
        failure?.let { SeeroErrorSheet(props = SeeroErrorSheet.Props(error = it, onDismiss = actions.onMessageShown)) }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            GuideTopBar(stringResource(Res.string.guide_title), actions.onBack)
            val loadError = state.loadError
            when {
                state.suspended -> {
                    GuideSuspendedView(actions.onRetry, Modifier.weight(1f))
                    // The earnings stay open to a suspended guide (openapi `getMyGuideEarnings`: it is their money).
                    Box(Modifier.padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, bottom = SeeroSpacing.lg)) {
                        Group {
                            NavRow(
                                SeeroIcons.Payments,
                                stringResource(Res.string.guide_earnings_title),
                                stringResource(Res.string.guide_earnings_entry_sub),
                                EARNINGS_ROW_TAG,
                                actions.onEarnings,
                            )
                        }
                    }
                }
                state.loading -> ProfileSkeleton(Modifier.weight(1f))
                loadError?.isOffline == true -> SeeroNoConnectionView(onRetry = actions.onRetry, modifier = Modifier.weight(1f))
                loadError != null ->
                    Box(Modifier.weight(1f)) {
                        SeeroErrorView(
                            message = loadError.localizedMessage(),
                            retryLabel = stringResource(Res.string.action_retry),
                            onRetry = if (loadError.isRetryable) actions.onRetry else null,
                        )
                    }
                state.profile == null -> {
                    Intro(Modifier.weight(1f))
                    StickyActionBar {
                        SeeroPrimaryButton(
                            text = stringResource(Res.string.guide_intro_start),
                            onClick = actions.onCreate,
                            modifier = Modifier.weight(1f).testTag(GUIDE_CREATE_TAG),
                        )
                    }
                }
                else -> Profile(state, state.profile, actions, Modifier.weight(1f))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(SeeroSpacing.gutter)) { data ->
            Snackbar(
                shape = SeeroTheme.shapes.medium,
                containerColor = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
            ) { Text(data.visuals.message, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

/** What the error sheet says for a failure (ERR-M1), or null for a done thing. */
internal fun failureText(message: GuideMessage): ErrorText? =
    when (message) {
        GuideMessage.PhotoUnreadable -> ErrorText(Res.string.error_title_photo, Res.string.guide_photo_unreadable)
        GuideMessage.PhotoTooBig -> ErrorText(Res.string.error_title_photo, Res.string.guide_photo_too_big)
        is GuideMessage.Failed -> message.error.errorText()
        else -> null
    }

@Composable
private fun messageText(message: GuideMessage): String? =
    when (message) {
        GuideMessage.Created -> stringResource(Res.string.guide_created_notice)
        GuideMessage.Saved -> stringResource(Res.string.profile_saved)
        GuideMessage.DaysSaved -> stringResource(Res.string.guide_days_saved_notice)
        GuideMessage.Applied -> stringResource(Res.string.guide_applied_notice)
        GuideMessage.Rotated -> stringResource(Res.string.guide_rotated_notice)
        GuideMessage.Copied -> stringResource(Res.string.guide_code_copied)
        GuideMessage.PhotoUnreadable, GuideMessage.PhotoTooBig, is GuideMessage.Failed -> null
    }

/** No profile yet: what being a guide means here (PLAN MG Q1–Q7, in a guide's words), above "Create guide profile". */
@Composable
private fun Intro(modifier: Modifier = Modifier) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg),
    ) {
        Box(
            modifier =
                Modifier
                    .size(
                        SeeroSize.stateDisc,
                    ).clip(SeeroTheme.shapes.full)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                SeeroIcons.TravelExplore.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(SeeroSize.iconState),
            )
        }
        Text(
            text = stringResource(Res.string.guide_intro_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.guide_intro_body),
            style = MaterialTheme.typography.bodyLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
        IntroPoint(SeeroIcons.Badge, stringResource(Res.string.guide_intro_point_code))
        IntroPoint(SeeroIcons.EventBusy, stringResource(Res.string.guide_intro_point_days))
        IntroPoint(SeeroIcons.Payments, stringResource(Res.string.guide_intro_point_fee))
    }
}

@Composable
private fun IntroPoint(
    icon: SeeroIcons,
    text: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.iconLarge),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun Profile(
    state: GuideUiState,
    profile: GuideProfileDto,
    actions: GuideActions,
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
        Header(state, profile, actions)
        // Guide mode (MG-M2): first under the name, the reason a guide opens this page on a trip day.
        AssignmentsRow(actions.onAssignments)
        // MGP-M1: being a Seero guide, then the money Seero pays (earnings) and where it goes (payout details).
        SeeroGuideCard(profile.seeroStatus, actions.onApply)
        MoneyRows(actions)
        InviteCard(profile.inviteCode, state.rotating, actions)
        // The days before the details: they change week to week, the details hardly ever.
        DaysRow(profile, actions.onDays)
        Details(profile, actions.onEdit)
    }
}

/** The photo (or the initial while there is none), the name and the city, and the photo's actions. */
@Composable
private fun Header(
    state: GuideUiState,
    profile: GuideProfileDto,
    actions: GuideActions,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
        InitialAvatar(name = profile.name, tint = Tint.Teal, size = SeeroSize.avatarProfile, image = profile.photo?.url)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                text = profile.name,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(text = profile.city, style = MaterialTheme.typography.bodyMedium, color = SeeroTheme.colors.onSurfaceSecondary)
            PhotoActions(state.photoBusy, profile.photo != null, actions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoActions(
    busy: Boolean,
    hasPhoto: Boolean,
    actions: GuideActions,
) {
    if (busy) {
        Text(
            text = stringResource(Res.string.guide_photo_uploading),
            style = MaterialTheme.typography.labelLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
            modifier = Modifier.heightIn(min = SeeroSize.touchTarget).padding(vertical = SeeroSpacing.md),
        )
        return
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        TextButton(onClick = actions.onPickPhoto, modifier = Modifier.testTag(PHOTO_PICK_TAG)) {
            Icon(
                SeeroIcons.AddAPhoto.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(SeeroSize.iconMedium),
            )
            Text(
                text = stringResource(if (hasPhoto) Res.string.guide_photo_change else Res.string.guide_photo_add),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = SeeroSpacing.sm),
            )
        }
        if (hasPhoto) {
            TextButton(onClick = actions.onRemovePhoto, modifier = Modifier.testTag(PHOTO_REMOVE_TAG)) {
                Text(
                    text = stringResource(Res.string.guide_photo_remove),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

/** The six characters hosts find the guide by, left to right in Arabic too, with Copy, Share and New code. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InviteCard(
    code: String,
    rotating: Boolean,
    actions: GuideActions,
) {
    SeeroCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(SeeroSpacing.lg), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            Text(
                text = stringResource(Res.string.guide_code_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.guide_code_body),
                style = MaterialTheme.typography.bodyMedium,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
            Text(
                text = code,
                // A code reads left to right whatever the app's language.
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold, textDirection = TextDirection.Ltr),
                color = if (rotating) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(SeeroTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(vertical = SeeroSpacing.md)
                        .testTag(INVITE_CODE_TAG),
                textAlign = TextAlign.Center,
            )
            var shareBounds by remember { mutableStateOf<Rect?>(null) }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
            ) {
                SeeroPillButton(
                    modifier = Modifier.testTag(COPY_TAG),
                    props =
                        SeeroPillButton.Props(
                            stringResource(Res.string.guide_code_copy),
                            SeeroIcons.ContentCopy,
                            actions.onCopy,
                            enabled = !rotating,
                        ),
                )
                SeeroPillButton(
                    modifier = Modifier.onPlaced { shareBounds = it.boundsInRoot() }.testTag(SHARE_TAG),
                    props =
                        SeeroPillButton.Props(
                            stringResource(Res.string.action_share),
                            SeeroIcons.IosShare,
                            { actions.onShare(shareBounds) },
                            enabled = !rotating,
                        ),
                )
                SeeroPillButton(
                    modifier = Modifier.testTag(NEW_CODE_TAG),
                    props =
                        SeeroPillButton.Props(
                            stringResource(Res.string.guide_code_new),
                            SeeroIcons.History,
                            actions.onNewCode,
                            enabled = !rotating,
                        ),
                )
            }
        }
    }
}

/** The profile's details as hosts see them, with Edit. */
@Composable
private fun Details(
    profile: GuideProfileDto,
    onEdit: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(Res.string.guide_details_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TextButton(onClick = onEdit, modifier = Modifier.testTag(GUIDE_EDIT_TAG)) {
                Text(
                    stringResource(Res.string.guide_edit),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Group {
            DetailRow(SeeroIcons.Smartphone, stringResource(Res.string.guide_field_phone), SeeroFormat.ltr(profile.phone))
            Rule()
            DetailRow(SeeroIcons.Place, stringResource(Res.string.guide_field_city), profile.city)
            Rule()
            DetailRow(SeeroIcons.Translate, stringResource(Res.string.guide_field_languages), languageList(profile.languages))
            profile.bio?.let { bio ->
                Rule()
                DetailRow(SeeroIcons.Person, stringResource(Res.string.guide_details_bio), bio)
            }
        }
    }
}

@Composable
private fun languageList(codes: List<String>): String = codes.map { languageName(it) }.joinToString(LIST_SEPARATOR)

/** A group of rows on `surfaceLow` with `extraLarge` corners, as Profile's groups. */
@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SeeroTheme.shapes.extraLarge)
            .background(SeeroTheme.colors.surfaceLow),
    ) { content() }
}

@Composable
private fun Rule() = HorizontalDivider(thickness = SeeroBorder.hairline, color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun DetailRow(
    icon: SeeroIcons,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Icon(
            icon.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.iconLarge),
        )
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = SeeroTheme.colors.onSurfaceSecondary)
            Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** "Days you can't work · 3 days", opening the calendar. */
@Composable
private fun DaysRow(
    profile: GuideProfileDto,
    onDays: () -> Unit,
) {
    val count = profile.unavailableDays.size
    val value = daysCountText(count)
    val title = stringResource(Res.string.guide_days_title)
    Group {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = SeeroSize.touchTarget)
                    .clickable(onClick = onDays)
                    .semantics(mergeDescendants = true) { contentDescription = "$title, $value" }
                    .testTag(DAYS_ROW_TAG)
                    .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                SeeroIcons.EventBusy.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(SeeroSize.iconLarge),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(value, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Auto-mirrored: points to the reading end in both languages.
            Icon(
                SeeroIcons.ChevronForward.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SeeroSize.iconLarge),
            )
        }
    }
}

/** Guide mode's way in (MG-M2): the hosts' requests, the accepted dates and their scanner. */
@Composable
private fun AssignmentsRow(onAssignments: () -> Unit) {
    val title = stringResource(Res.string.guide_assignments_title)
    val sub = stringResource(Res.string.guide_assignments_entry_sub)
    Group {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = SeeroSize.touchTarget)
                    .clickable(onClick = onAssignments)
                    .semantics(mergeDescendants = true) { contentDescription = "$title, $sub" }
                    .testTag(ASSIGNMENTS_ROW_TAG)
                    .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                SeeroIcons.QrCodeScanner.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(SeeroSize.iconLarge),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(sub, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                SeeroIcons.ChevronForward.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SeeroSize.iconLarge),
            )
        }
    }
}

/**
 * The Seero guide application's state (MGP-B1), from the profile's `seeroStatus`: an invitation to apply, waiting,
 * approved (the badge), or not approved. The whole card opens the application page, which says the rest.
 */
@Composable
private fun SeeroGuideCard(
    status: String?,
    onApply: () -> Unit,
) {
    val badge: SeeroBadge.Props? =
        when (status) {
            null -> null
            SeeroGuideStatus.APPROVED -> SeeroBadge.Props(stringResource(Res.string.guide_seero_approved_badge), SeeroBadge.Tone.Success)
            SeeroGuideStatus.REJECTED -> SeeroBadge.Props(stringResource(Res.string.guide_seero_rejected_badge), SeeroBadge.Tone.Tertiary)
            else -> SeeroBadge.Props(stringResource(Res.string.guide_seero_applied_badge), SeeroBadge.Tone.Secondary)
        }
    val (body, action) =
        when (status) {
            null -> Res.string.guide_seero_none_body to Res.string.guide_seero_apply
            SeeroGuideStatus.APPROVED -> Res.string.guide_seero_approved_body to Res.string.guide_seero_view
            SeeroGuideStatus.REJECTED -> Res.string.guide_seero_rejected_body to Res.string.guide_seero_apply_again
            else -> Res.string.guide_seero_applied_body to Res.string.guide_seero_view
        }
    SeeroCard(Modifier.fillMaxWidth().testTag(SEERO_CARD_TAG), onClick = onApply) {
        Column(Modifier.padding(SeeroSpacing.lg), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    SeeroIcons.Verified.outlined(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(SeeroSize.iconLarge),
                )
                Text(
                    text = stringResource(Res.string.guide_seero_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                badge?.let { SeeroBadge(props = it) }
            }
            Text(
                text = stringResource(body),
                style = MaterialTheme.typography.bodyMedium,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
            Text(
                text = stringResource(action),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Earnings and payout details, one group of two rows (any guide may be paid through Seero, applied or not). */
@Composable
private fun MoneyRows(actions: GuideActions) {
    Group {
        NavRow(
            SeeroIcons.Payments,
            stringResource(Res.string.guide_earnings_title),
            stringResource(Res.string.guide_earnings_entry_sub),
            EARNINGS_ROW_TAG,
            actions.onEarnings,
        )
        Rule()
        NavRow(
            SeeroIcons.CreditCard,
            stringResource(Res.string.guide_payout_title),
            stringResource(Res.string.guide_payout_entry_sub),
            PAYOUT_ROW_TAG,
            actions.onPayout,
        )
    }
}

/** A row that opens a page: icon, title, a line under it, and the chevron to the reading end. */
@Composable
private fun NavRow(
    icon: SeeroIcons,
    title: String,
    sub: String,
    tag: String,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SeeroSize.touchTarget)
                .clickable(onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = "$title, $sub" }
                .testTag(tag)
                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.iconLarge),
        )
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(sub, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            SeeroIcons.ChevronForward.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SeeroSize.iconLarge),
        )
    }
}

/** The page while the profile loads: the title is known, the rest shimmers in the profile's shape. */
@Composable
private fun ProfileSkeleton(modifier: Modifier = Modifier) {
    SeeroSkeleton(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.lg),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
            SeeroSkeletonBlock(
                modifier = Modifier.size(SeeroSize.avatarProfile),
                props = SeeroSkeletonBlock.Props(shape = SeeroTheme.shapes.full),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_NAME_FRACTION))
                SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_CITY_FRACTION))
            }
        }
        SeeroSkeletonBlock(
            modifier = Modifier.fillMaxWidth().height(SeeroSize.stateDisc + SeeroSize.stateDisc),
            props = SeeroSkeletonBlock.Props(shape = SeeroTheme.shapes.card),
        )
        SeeroSkeletonBlock(
            modifier = Modifier.fillMaxWidth().height(SeeroSize.stateDisc + SeeroSize.touchTarget),
            props = SeeroSkeletonBlock.Props(shape = SeeroTheme.shapes.extraLarge),
        )
    }
}

private const val LIST_SEPARATOR = " · "
private const val SKELETON_NAME_FRACTION = .6f
private const val SKELETON_CITY_FRACTION = .4f

internal const val GUIDE_CREATE_TAG = "guide_create"
internal const val ASSIGNMENTS_ROW_TAG = "guide_assignments_row"
internal const val GUIDE_EDIT_TAG = "guide_edit"
internal const val INVITE_CODE_TAG = "guide_invite_code"
internal const val COPY_TAG = "guide_copy"
internal const val SHARE_TAG = "guide_share"
internal const val NEW_CODE_TAG = "guide_new_code"
internal const val ROTATE_CONFIRM_TAG = "guide_rotate_confirm"
internal const val PHOTO_PICK_TAG = "guide_photo_pick"
internal const val PHOTO_REMOVE_TAG = "guide_photo_remove"
internal const val DAYS_ROW_TAG = "guide_days"
internal const val SEERO_CARD_TAG = "guide_seero_card"
internal const val EARNINGS_ROW_TAG = "guide_earnings_row"
internal const val PAYOUT_ROW_TAG = "guide_payout_row"
internal const val SUSPENDED_TAG = GUIDE_SUSPENDED_TAG
