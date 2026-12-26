package eg.seero.feature.notifications.presentation

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroSkeleton
import eg.seero.core.designsystem.components.SeeroSkeletonCircle
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroAnimateItem
import eg.seero.core.designsystem.theme.seeroTween
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_back
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.alerts_clear_read
import eg.seero.core.localization.generated.resources.alerts_clear_read_body
import eg.seero.core.localization.generated.resources.alerts_clear_read_keep
import eg.seero.core.localization.generated.resources.alerts_clear_read_title
import eg.seero.core.localization.generated.resources.alerts_delete
import eg.seero.core.localization.generated.resources.alerts_delete_cancel
import eg.seero.core.localization.generated.resources.alerts_delete_title
import eg.seero.core.localization.generated.resources.alerts_earlier
import eg.seero.core.localization.generated.resources.alerts_empty_body
import eg.seero.core.localization.generated.resources.alerts_empty_title
import eg.seero.core.localization.generated.resources.alerts_mark_all_read
import eg.seero.core.localization.generated.resources.alerts_more
import eg.seero.core.localization.generated.resources.alerts_time_days
import eg.seero.core.localization.generated.resources.alerts_time_hours
import eg.seero.core.localization.generated.resources.alerts_time_minutes
import eg.seero.core.localization.generated.resources.alerts_time_now
import eg.seero.core.localization.generated.resources.alerts_title
import eg.seero.core.localization.generated.resources.alerts_today
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.notifications.data.InboxLoadException
import eg.seero.feature.notifications.data.inboxOwner
import eg.seero.feature.notifications.presentation.components.NotificationRow
import eg.seero.feature.notifications.presentation.components.NotificationRowActions
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Where a tap on an item goes, joined in :composeApp (see `notificationsScreen`). */
internal data class AlertDestinations(
    val onOpenTrip: (slug: String, date: String?, placeOpened: Boolean) -> Unit,
    val onOpenBooking: (ref: String) -> Unit,
    val onOpenDateChoice: (ref: String) -> Unit,
    val onOpenHostDate: (departureId: String) -> Unit,
    /** My reviews; null until it exists (M3-M4): a review's item then only reads. */
    val onOpenReview: ((id: String) -> Unit)?,
)

/** What the page's controls call, the view model's in the app and no-ops in the screenshot tests. */
internal data class NotificationsActions(
    val onBack: () -> Unit,
    val onOpen: (InboxEntry.Item) -> Unit = {},
    val onSetRead: (InboxEntry.Item, Boolean) -> Unit = { _, _ -> },
    val onAskDelete: (InboxEntry.Item) -> Unit = {},
    val onDismissDelete: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onMarkAllRead: () -> Unit = {},
    val onAskClearRead: () -> Unit = {},
    val onDismissClearRead: () -> Unit = {},
    val onClearRead: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/**
 * The notifications page (M3-M6, account handoff §3), pushed from Home's bell (M3-M6a): newest first in Today and
 * Earlier, unread rows tinted with a dot, a tap reads the item and opens its page ([destinations]), "Mark all as read",
 * a long swipe towards the start asks to delete (a sheet confirms it, M3-M22), a long press reads, unreads or deletes,
 * and the overflow's "Clear read", which asks too. Signed out it is
 * this install's guest inbox (M3-B12), so there is no sign-in prompt. Reads again on each return.
 */
@Composable
internal fun NotificationsScreen(
    onBack: () -> Unit,
    destinations: AlertDestinations,
    viewModel: NotificationsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val items = viewModel.notifications.collectAsLazyPagingItems()
    RefreshesOnReturn(viewModel::refresh)
    val actions =
        remember(viewModel, destinations, onBack) {
            NotificationsActions(
                onBack = onBack,
                onOpen = { item ->
                    viewModel.open(item)
                    destinations.open(item.target)
                },
                onSetRead = viewModel::setRead,
                onAskDelete = viewModel::askDelete,
                onDismissDelete = viewModel::dismissDelete,
                onDelete = viewModel::delete,
                onMarkAllRead = viewModel::markAllRead,
                onAskClearRead = viewModel::askClearRead,
                onDismissClearRead = viewModel::dismissClearRead,
                onClearRead = viewModel::clearRead,
                onRetry = viewModel::refresh,
            )
        }
    NotificationsContent(state = state, items = items, actions = actions)
    if (state.confirmClearRead) {
        SeeroBottomSheet(props = clearReadProps(state, actions)) { ClearReadBody() }
    }
    state.confirmDelete?.let { item ->
        SeeroBottomSheet(props = deleteProps(actions)) { DeleteBody(item) }
    }
}

private fun AlertDestinations.open(target: AlertTarget?) {
    when (target) {
        is AlertTarget.Trip -> onOpenTrip(target.slug, target.date, target.placeOpened)
        is AlertTarget.Booking -> onOpenBooking(target.ref)
        is AlertTarget.DateChoice -> onOpenDateChoice(target.ref)
        is AlertTarget.HostDate -> onOpenHostDate(target.departureId)
        is AlertTarget.Review -> onOpenReview?.invoke(target.id)
        null -> Unit
    }
}

/** Stateless, for the screenshot tests. */
@Composable
internal fun NotificationsContent(
    state: NotificationsUiState,
    items: LazyPagingItems<InboxEntry>,
    actions: NotificationsActions,
) {
    val refresh = items.loadState.refresh
    // M6-M4: why the first page failed. "No connection" only for a network failure; a 500 or a refused secret says
    // what it is (before M6-M4 every failure read "Your connection looks weak").
    val loadError = (refresh as? LoadState.Error)?.error?.let { (it as? InboxLoadException)?.error ?: AppError.Unknown(it.message) }
    val owner = state.session.inboxOwner
    // Rows count only under their own inbox (M3-M23, the M3-M0 rule): after a sign-in or sign-out the session can
    // name the new inbox a frame before the list lets go of the previous one's rows.
    val listOwner = if (items.itemCount > 0) items.peek(0)?.owner else null
    val hasItems = listOwner != null && listOwner == owner
    // The handoff's page is `surface` (not the off-white page of the trip lists), in light and dark.
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            // A pushed page (M3-M6a): no tab bar takes the gesture area, so the list's end stays above it.
            .windowInsetsPadding(WindowInsets.navigationBars),
    ) {
        Column(Modifier.fillMaxSize()) {
            TopBar(actions, showListActions = hasItems && state.session != SessionState.Unknown)
            val shown =
                when {
                    // The stored sign-in not read yet: which inbox is not known, so nothing flashes.
                    state.session == SessionState.Unknown -> InboxShown.Unknown
                    hasItems -> InboxShown.List
                    // The previous inbox's rows, still held: the new one is on its way.
                    listOwner != null || refresh is LoadState.Loading -> InboxShown.Loading
                    loadError?.isOffline == true -> InboxShown.Offline
                    loadError != null -> InboxShown.Error
                    else -> InboxShown.Empty
                }
            // A cross-fade between them (M3-M22): the last row deleted fades out while the empty state fades in, as
            // the list keeps drawing its going row for the fade. Instant under reduce motion.
            // Never out of one person's inbox into another's (M3-M23): a new owner starts a new cross-fade, with
            // nothing to fade from, and the list going to Loading or Unknown (only an owner change empties it while
            // loading: a re-read keeps the rows) stops drawing at once instead of fading its rows out.
            key(owner) {
                Crossfade(
                    targetState = shown,
                    animationSpec = seeroTween(),
                    label = "inbox",
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) { target ->
                    when (target) {
                        InboxShown.Unknown -> Unit
                        InboxShown.List -> if (shown.keepsListDrawn) InboxList(items, state.now, actions)
                        InboxShown.Loading -> InboxSkeleton()
                        InboxShown.Offline -> Centred { SeeroNoConnectionView(onRetry = actions.onRetry) }
                        InboxShown.Error -> {
                            // Held while the cross-fade leaves it, when the error itself may be gone.
                            val error = loadError ?: AppError.Unknown(null)
                            Centred {
                                SeeroErrorView(
                                    message = error.localizedMessage(),
                                    retryLabel = stringResource(Res.string.action_retry),
                                    onRetry = if (error.isRetryable) actions.onRetry else null,
                                )
                            }
                        }
                        InboxShown.Empty -> Centred { EmptyState() }
                    }
                }
            }
        }
    }
}

/**
 * The page's bar: Back, and with a list "Mark all as read" (the prototype's text button) and an overflow holding
 * "Clear read" (not in the prototype: see the step report); the title under it, at the prototype's heading size. One
 * row cannot hold Back, the title and both actions at 360dp ("Notifications" was cut), and the prototype, drawn as a
 * tab, had no Back.
 */
@Composable
private fun TopBar(
    actions: NotificationsActions,
    showListActions: Boolean,
) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = SeeroSize.touchTarget).padding(horizontal = SeeroSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        ) {
            IconButton(onClick = actions.onBack, modifier = Modifier.size(SeeroSize.touchTarget)) {
                Icon(
                    SeeroIcons.ArrowBack.outlined(),
                    contentDescription = stringResource(Res.string.action_back),
                    // Set, not inherited: iOS roots have no Scaffold to provide a content colour, so dark
                    // would draw it black on the dark page.
                    tint = c.onSurface,
                    modifier = Modifier.size(SeeroSize.iconNav),
                )
            }
            Box(Modifier.weight(1f))
            if (showListActions) {
                TextButton(onClick = actions.onMarkAllRead, modifier = Modifier.heightIn(min = SeeroSize.touchTarget)) {
                    Icon(
                        SeeroIcons.DoneAll.outlined(),
                        contentDescription = null,
                        tint = c.primary,
                        modifier = Modifier.size(SeeroSize.iconMedium),
                    )
                    Text(
                        text = stringResource(Res.string.alerts_mark_all_read),
                        style = MaterialTheme.typography.labelLarge,
                        color = c.primary,
                        modifier = Modifier.padding(start = SeeroSpacing.xs),
                    )
                }
                Overflow(actions)
            }
        }
        Text(
            text = stringResource(Res.string.alerts_title),
            // The prototype's 26px heading at 800.
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
            color = c.onSurface,
            modifier = Modifier.padding(horizontal = SeeroSpacing.gutter).padding(bottom = SeeroSpacing.xs).semantics { heading() },
        )
    }
}

@Composable
private fun Overflow(actions: NotificationsActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(SeeroSize.touchTarget)) {
            Icon(
                SeeroIcons.MoreVert.outlined(),
                contentDescription = stringResource(Res.string.alerts_more),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SeeroSize.iconNav),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.alerts_clear_read)) },
                leadingIcon = { Icon(SeeroIcons.Delete.outlined(), contentDescription = null) },
                onClick = {
                    open = false
                    actions.onAskClearRead()
                },
            )
        }
    }
}

@Composable
private fun InboxList(
    items: LazyPagingItems<InboxEntry>,
    now: Instant,
    actions: NotificationsActions,
) {
    LazyColumn(state = rememberLazyListState(), modifier = Modifier.fillMaxSize().testTag(INBOX_LIST_TAG)) {
        items(
            count = items.itemCount,
            key = items.itemKey { it.key },
            contentType = items.itemContentType { if (it is InboxEntry.Header) CONTENT_HEADER else CONTENT_ITEM },
        ) { index ->
            // Keyed by item id and heading: a delete, Clear read, a row coming back or a new one fades and the rest slide
            // (M3-M22). Placement only: the row's own swipe offset is drawn inside it, so the two never fight.
            val motion = seeroAnimateItem()
            when (val entry = items[index]) {
                is InboxEntry.Header -> GroupLabel(entry.group, motion)
                is InboxEntry.Item ->
                    NotificationRow(
                        modifier = motion,
                        item = entry,
                        time = relativeTime(entry.createdAt, now),
                        actions =
                            NotificationRowActions(
                                onOpen = { actions.onOpen(entry) },
                                onSetRead = { read -> actions.onSetRead(entry, read) },
                                onAskDelete = { actions.onAskDelete(entry) },
                            ),
                    )
                null -> Unit
            }
        }
        when (items.loadState.append) {
            is LoadState.Loading -> item(key = KEY_APPEND, contentType = CONTENT_SKELETON) { SkeletonRow(SKELETON_WIDTHS.first()) }
            is LoadState.Error ->
                item(key = KEY_APPEND, contentType = CONTENT_RETRY) {
                    Box(Modifier.fillMaxWidth().padding(SeeroSpacing.md), contentAlignment = Alignment.Center) {
                        TextButton(onClick = items::retry) { Text(stringResource(Res.string.action_retry)) }
                    }
                }
            is LoadState.NotLoading -> Unit
        }
    }
}

/** What the space under the bar shows; the cross-fade's key. */
private enum class InboxShown {
    Unknown,
    List,
    Loading,

    /** M6-M4: the first page failed for want of a network. */
    Offline,
    Error,
    Empty,
    ;

    /**
     * Whether a list fading out under this state still draws its rows: towards Empty or Error it does (the last row
     * deleted fades), towards Loading or Unknown the rows it held are another inbox's (M3-M23), so it draws none.
     */
    val keepsListDrawn: Boolean get() = this != Loading && this != Unknown
}

@Composable
private fun GroupLabel(
    group: InboxGroup,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(if (group == InboxGroup.Today) Res.string.alerts_today else Res.string.alerts_earlier),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.md, bottom = SeeroSpacing.xs)
                .semantics { heading() },
    )
}

/**
 * "now", "12 min", "1 h", "12 d" (the prototype's), in Western digits. Counted from [now], the time of the last read,
 * so the rows do not tick on screen; each return reads the list (and the time) again.
 */
@Composable
private fun relativeTime(
    createdAt: Instant,
    now: Instant,
): String {
    val elapsed = (now - createdAt).coerceAtLeast(Duration.ZERO)
    return when {
        elapsed < 1.minutes -> stringResource(Res.string.alerts_time_now)
        elapsed < 1.hours -> stringResource(Res.string.alerts_time_minutes, elapsed.inWholeMinutes.toInt())
        elapsed < 1.days -> stringResource(Res.string.alerts_time_hours, elapsed.inWholeHours.toInt())
        else -> elapsed.inWholeDays.toInt().let { pluralStringResource(Res.plurals.alerts_time_days, it, it) }
    }
}

/** The handoff's loading state: the group label, then 7 rows, at the prototype's widths. One "Loading" node for readers. */
@Composable
private fun InboxSkeleton() {
    SeeroSkeleton(modifier = Modifier.fillMaxSize().padding(top = SeeroSpacing.sm), verticalArrangement = Arrangement.Top) {
        SeeroSkeletonLine(
            modifier =
                Modifier
                    .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.sm, bottom = SeeroSpacing.md)
                    .width(SeeroSize.skeletonLabelWidth),
        )
        SKELETON_WIDTHS.forEach { SkeletonRow(it) }
    }
}

@Composable
private fun SkeletonRow(widths: SkeletonWidths) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        SeeroSkeletonCircle(props = SeeroSkeletonCircle.Props(SeeroSize.notificationDisc))
        Column(
            Modifier.weight(1f).padding(top = SeeroSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        ) {
            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = widths.title))
            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = widths.body, height = SeeroSize.skeletonLineSmall))
        }
    }
}

/** A skeleton row's two lines, as shares of the text column (the prototype's `skel` list, docs/reviews/M3-M14). */
private data class SkeletonWidths(
    val title: Float,
    val body: Float,
)

private val SKELETON_WIDTHS =
    listOf(
        SkeletonWidths(0.62f, 0.88f),
        SkeletonWidths(0.74f, 0.76f),
        SkeletonWidths(0.55f, 0.92f),
        SkeletonWidths(0.68f, 0.70f),
        SkeletonWidths(0.80f, 0.84f),
        SkeletonWidths(0.58f, 0.66f),
        SkeletonWidths(0.70f, 0.90f),
    )

/** Empty (M3-M8): the bell rings, over and over while on screen (M3-M8b). Decorative: the title says it. */
@Composable
private fun EmptyState() {
    StateMessage(
        art = {
            SeeroLottie(
                modifier = Modifier.width(SeeroSize.lottieState),
                props = SeeroLottie.Props(SeeroLottie.Animation.Bell, playback = SeeroLottie.Playback.Loop),
            )
        },
        title = stringResource(Res.string.alerts_empty_title),
        body = stringResource(Res.string.alerts_empty_body),
    )
}

/** The state sits in the middle of the space under the title, and scrolls when it does not fit (large text). */
@Composable
private fun Centred(content: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).fillMaxWidth(),
            verticalArrangement = Arrangement.Center,
        ) { content() }
    }
}

/** The handoff's centred state: its art (a 72dp tinted disc), a title, a line, and optionally what to do. */
@Composable
private fun StateMessage(
    art: @Composable () -> Unit,
    title: String,
    body: String,
    action: @Composable () -> Unit = {},
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = SeeroSpacing.xxl, end = SeeroSpacing.xxl, bottom = SeeroSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Box(Modifier.padding(bottom = SeeroSpacing.xs)) { art() }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action()
    }
}

/** "Clear read" cannot be undone (deletion is for good), so it asks first; Keep is the safe way out. */
@Composable
private fun clearReadProps(
    state: NotificationsUiState,
    actions: NotificationsActions,
) = SeeroBottomSheet.Props(
    title = stringResource(Res.string.alerts_clear_read_title),
    onDismiss = actions.onDismissClearRead,
    actions =
        listOf(
            SeeroBottomSheet.Action(
                text = stringResource(Res.string.alerts_clear_read),
                style = SeeroBottomSheet.Action.Style.Destructive,
                onClick = actions.onClearRead,
                loading = state.clearingRead,
            ),
        ),
    cancel =
        SeeroBottomSheet.Action(
            text = stringResource(Res.string.alerts_clear_read_keep),
            onClick = actions.onDismissClearRead,
            enabled = !state.clearingRead,
        ),
    dismissible = !state.clearingRead,
)

@Composable
private fun ClearReadBody() {
    Text(
        text = stringResource(Res.string.alerts_clear_read_body),
        style = MaterialTheme.typography.bodyMedium,
        color = SeeroTheme.colors.onSurfaceSecondary,
    )
}

/**
 * "Delete this notification?" (M3-M22): asked after a full swipe, the menu's Delete or the screen reader's, as a
 * deletion cannot be undone. The destructive Delete first, Cancel (the default focus) last; any way out leaves the row.
 */
@Composable
internal fun deleteProps(actions: NotificationsActions) =
    SeeroBottomSheet.Props(
        title = stringResource(Res.string.alerts_delete_title),
        onDismiss = actions.onDismissDelete,
        actions =
            listOf(
                SeeroBottomSheet.Action(
                    text = stringResource(Res.string.alerts_delete),
                    style = SeeroBottomSheet.Action.Style.Destructive,
                    onClick = actions.onDelete,
                ),
            ),
        cancel = SeeroBottomSheet.Action(text = stringResource(Res.string.alerts_delete_cancel), onClick = actions.onDismissDelete),
    )

/** Which one: the row's title, as the list shows it. */
@Composable
internal fun DeleteBody(item: InboxEntry.Item) {
    Text(
        text = item.title,
        style = MaterialTheme.typography.bodyMedium,
        color = SeeroTheme.colors.onSurfaceSecondary,
    )
}

/** The inbox's list, while it is composed (M3-M23's owner-change test: never across a sign-in or sign-out). */
internal const val INBOX_LIST_TAG = "alerts-list"

private const val CONTENT_HEADER = "header"
private const val CONTENT_ITEM = "item"
private const val CONTENT_SKELETON = "skeleton"
private const val CONTENT_RETRY = "retry"
private const val KEY_APPEND = "append"
