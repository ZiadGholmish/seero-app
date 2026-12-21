package eg.seero.feature.home.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import eg.seero.core.catalog.data.appError
import eg.seero.core.catalog.presentation.components.FacetFilterChips
import eg.seero.core.catalog.presentation.components.ListHeading
import eg.seero.core.catalog.presentation.components.PagedListStatus
import eg.seero.core.catalog.presentation.components.RefreshBarBelow
import eg.seero.core.catalog.presentation.components.listBody
import eg.seero.core.catalog.presentation.components.rememberListMotion
import eg.seero.core.catalog.presentation.components.rememberQueryStatus
import eg.seero.core.catalog.presentation.components.selectedOrder
import eg.seero.core.catalog.presentation.heartTap
import eg.seero.core.catalog.presentation.rememberThrottled
import eg.seero.core.designsystem.components.SeeroCountBadge
import eg.seero.core.designsystem.components.SeeroEmptyView
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLogoMark
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPillButton
import eg.seero.core.designsystem.components.navigationBarsSpacer
import eg.seero.core.designsystem.components.seeroNavigationSpokenLabel
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.reducedMotion
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.alerts_title
import eg.seero.core.localization.generated.resources.home_wordmark
import eg.seero.core.localization.generated.resources.map_open
import eg.seero.core.localization.generated.resources.search_hint
import eg.seero.core.localization.generated.resources.trip_per_person
import eg.seero.core.localization.generated.resources.trips_all_title
import eg.seero.core.localization.generated.resources.trips_empty
import eg.seero.core.localization.generated.resources.trips_filter_empty
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.home.model.key
import eg.seero.feature.home.navigation.HomeAction
import eg.seero.feature.home.presentation.components.HomeSection
import eg.seero.feature.home.presentation.components.HomeSkeleton
import eg.seero.feature.home.presentation.components.homeSectionContentType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Home: the trips on sale. [header] is drawn under the search entry in the list, and at the top of the
 * loading, error and empty views, so it is never hidden behind a failed list; another feature fills
 * it through `tripListScreen(header = …)` (M2-M4: "Continue your booking").
 * It is handed the gap that separates it from what is above, as a modifier for its content: drawn
 * inside the slot's own enter/exit animation, the gap grows and shrinks with it (M4-M4), where a gap
 * the list kept would make everything below jump at the end of an exit. With nothing to show it
 * must draw nothing at all, gap included.
 *
 * Top to bottom (HANDOFF Home, M4-M1): the app bar (logo, wordmark, the Map pill, the Alerts bell), the search entry
 * (M4-M3, not in the handoff), the header, Home's server-driven sections in the server's order
 * (M4-M1a), the filter chips (wrapping, with live counts), "All trips" with its count at the end of the
 * line, the cards, and once the last page is in, Home's trailing notes (see [HomePlacement], M4-M7). A banner tap goes to [onAction]; a trip card in a row to
 * [onTripClick], like one in the list.
 *
 * A filter tap reloads only the list (M4-M6 rules, as on the category page): the cards stay, dimmed,
 * until the new ones slide in from the tapped chip's side, or the error with its retry replaces them.
 * The whole screen is a skeleton (M3-M14), an error or "no trips" only until the list has first answered.
 *
 * Once it has, a pull down at the top reads it all again (MH-M2, Material's pull to refresh, as My trips and a campaign's
 * page): Home's sections and "All trips" from its first page. Only a vertical pull triggers it (the hero pager and the
 * rails scroll sideways without it). What is on screen stays, undimmed, under the indicator until the answers replace
 * it; a failed pull keeps it too, and the app's message host says so.
 */
@Composable
internal fun TripListScreen(
    onTripClick: (slug: String) -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable (gap: Modifier) -> Unit = {},
    onAction: (HomeAction) -> Unit = {},
    onSearch: () -> Unit = {},
    onMap: (() -> Unit)? = null,
    onAlerts: (() -> Unit)? = null,
    unreadAlerts: StateFlow<Int?> = NoUnreadAlerts,
    scrollToTop: Flow<Unit> = emptyFlow(),
    onSignIn: () -> Unit = {},
    viewModel: TripListViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // A heart tapped by a guest opens the sign-in sheet (MP-M1).
    val onLike = remember(viewModel, onSignIn) { heartTap(viewModel::toggleLike, onSignIn) }
    // A StateFlow, so the bell has its count on the first frame (a language switch rebuilds Home).
    val unread by unreadAlerts.collectAsStateWithLifecycle()
    val trips = viewModel.trips.collectAsLazyPagingItems()
    val listState = rememberLazyListState()
    // A re-tap of the selected Home tab (M4-M8). At once when the system asks for less motion.
    val reduced = SeeroTheme.reducedMotion
    LaunchedEffect(scrollToTop, reduced) {
        scrollToTop.collect { if (reduced) listState.scrollToItem(0) else listState.animateScrollToItem(0) }
    }
    val perPersonLabel = stringResource(Res.string.trip_per_person)
    val queried = trips.rememberQueryStatus()
    val holdsCards = state.keepsCards && trips.itemCount > 0
    val status = queried.keptBy(holdsCards)
    val chips = state.filterChips
    val motion = rememberListMotion(status, switchKey = state.filter, order = selectedOrder(chips, state::isSelected))
    val appendRetry = rememberThrottled(trips::retry)
    // A pull's reload starts the list's paging over, which forgets it had reached the end; until that reload has
    // answered (or for good, if it failed) the end it had reached holds, so the trailing notes under the last card
    // stay on screen (MH-M2).
    val reloadPending = state.keepsCards && trips.loadState.refresh !is LoadState.NotLoading
    val listEnded = rememberHeldWhile(trips.loadState.append.endOfPaginationReached, hold = reloadPending)

    // The app is edge-to-edge. Home is laid out below the status bar and clipped there: content
    // scrolled up stops at the bar instead of drawing under the clock and icons (M4-M1a: a scrolled
    // banner overlapped them). Applied here, not at the NavHost, because the trip detail hero is
    // meant to run full-bleed under the bar.
    val statusBar = WindowInsets.statusBars
    val stateModifier = modifier.windowInsetsPadding(statusBar)

    val sections = state.sections
    // HANDOFF Home: the footer note sits under the last card (user decision 2026-10-11, M4-M7).
    val placed = remember(sections) { HomePlacement.of(sections) }
    // One loading state for the list and Home's sections (see HOME_WAIT_MILLIS), and only until the
    // list has answered once: after that, a reload happens under the chips (they must stay, or a
    // filter that failed or found nothing could not be changed back).
    val showsLoading = state.awaitingHome || !state.listAnswered && status !is PagedListStatus.Failed
    val firstFailure = (status as? PagedListStatus.Failed)?.takeIf { !state.listAnswered && !showsLoading }
    // Nothing on sale at all (no filter to blame). With sections, those still show above "no trips".
    val nothingOnSale = !showsLoading && state.filter == null && status == PagedListStatus.Empty && sections.isEmpty()
    if (showsLoading || firstFailure != null || nothingOnSale) {
        // The full-page error can be pulled too, as a campaign's ended page can (MH-M2 review #6): its view scrolls, which
        // is what the pull listens to. The skeleton and "no trips" cannot.
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = viewModel::pullToRefresh,
            enabled = firstFailure != null,
            modifier = stateModifier.fillMaxSize(),
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // The app bar, the map and search stay one tap away while the list loads or fails (M4-M2
                // review #10).
                Column(modifier = Modifier.padding(start = SeeroSpacing.gutter, top = SeeroSpacing.lg, end = SeeroSpacing.gutter)) {
                    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg)) {
                        HomeAppBar(onMap = onMap, onAlerts = onAlerts, unreadAlerts = unread)
                        SearchEntry(onClick = onSearch)
                    }
                    // The gap above the header is the header's, so it comes and goes with it.
                    header(Modifier.padding(top = SeeroSpacing.lg))
                }
                val fill = Modifier.weight(1f)
                when {
                    showsLoading -> HomeSkeleton(fill)

                    firstFailure != null -> {
                        val error = firstFailure.error
                        // M6-M4: no route to the server gets the traveller and "No connection"; anything else its line.
                        if (error.isOffline) {
                            SeeroNoConnectionView(onRetry = viewModel::refresh, modifier = fill, ground = SeeroLottie.Ground.Background)
                        } else {
                            SeeroErrorView(
                                message = error.localizedMessage(),
                                retryLabel = stringResource(Res.string.action_retry),
                                // Reads Home again too, and starts the list over from its first page.
                                onRetry = if (error.isRetryable) viewModel::refresh else null,
                                modifier = fill,
                            )
                        }
                    }

                    else -> SeeroEmptyView(message = stringResource(Res.string.trips_empty), modifier = fill)
                }
            }
        }
        return
    }

    // Below the status bar like the list, so the indicator comes down from under it rather than behind the clock.
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = viewModel::pullToRefresh, modifier = stateModifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            // The last item ends xl above whatever of the navigation bar is left (M1-M1a review #10):
            // the spacer item below carries that inset, after its own LIST_GAP.
            contentPadding = PaddingValues(top = SeeroSpacing.lg, bottom = SeeroSpacing.xl - LIST_GAP),
            // The handoff's 16px gap between trip cards.
            verticalArrangement = Arrangement.spacedBy(LIST_GAP),
        ) {
            item(key = KEY_TOP, contentType = KEY_TOP) {
                Column(modifier = Modifier.padding(horizontal = SeeroSpacing.gutter)) {
                    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.lg)) {
                        HomeAppBar(onMap = onMap, onAlerts = onAlerts, unreadAlerts = unread)
                        SearchEntry(onClick = onSearch)
                    }
                    // The header grows and shrinks inside this item (M4-M4), and the items below follow
                    // it frame by frame; its gap is given to it so that shrinks too.
                    header(Modifier.padding(top = SeeroSpacing.lg))
                }
            }

            // Sections can arrive after the list (the view model caps how long the list waits for them).
            // Every item is keyed, so a user who has scrolled keeps the card they are on: LazyColumn
            // holds its position by the first visible item's key, and the sections go in above it.
            items(placed.inline, key = { homeSectionKey(it.key) }, contentType = ::homeSectionContentType) { section ->
                HomeSection(
                    section = section,
                    perPersonLabel = perPersonLabel,
                    waitlistTags = state.waitlistTags,
                    onTripClick = onTripClick,
                    onAction = onAction,
                    likes = state.likes,
                    onLike = onLike,
                )
            }

            // Not while a pull's own indicator shows; but a held list read again from its retry footer (below) gets the
            // bar, its cards staying as they are.
            val refreshing = status == PagedListStatus.Refreshing || holdsCards && !state.refreshing && queried.isLoading
            // No trip on sale at all, with no chip to blame (the sections above still show): the sentence
            // under "All trips" says so, and a "0 trips" line over four 0-count chips would only say it
            // twice (as in search, M4-M3 review S1; M4-M1 review #1). With a chip active they stay, so
            // the filter can be changed back.
            val nothingOnSaleHere = state.filter == null && status == PagedListStatus.Empty
            // HANDOFF Home: the filter chips wrap onto a second line rather than scroll; a zero-count chip
            // is dimmed. Only once the server has sent them (an older server sends none).
            if (chips.isNotEmpty() && !nothingOnSaleHere) {
                item(key = KEY_CHIPS, contentType = KEY_CHIPS) {
                    RefreshBarBelow(visible = refreshing, gap = LIST_GAP) {
                        FacetFilterChips(chips, isSelected = state::isSelected, onSelect = viewModel::selectFilter)
                    }
                }
            }
            item(key = KEY_ALL_TRIPS, contentType = KEY_ALL_TRIPS) {
                // HANDOFF Home: "All trips" with its result count at the end of the line (M4-M7).
                ListHeading(
                    label = stringResource(Res.string.trips_all_title),
                    totalItems = state.totalItems.takeUnless { nothingOnSaleHere },
                    stale = refreshing,
                    countAtEnd = true,
                    modifier = Modifier.padding(horizontal = SeeroSpacing.gutter),
                )
            }

            // Paged (M4-M1b): the next page loads as the end comes near, with a footer while it does.
            listBody(
                trips = trips,
                status = status,
                motion = motion,
                perPersonLabel = perPersonLabel,
                waitlistTags = state.waitlistTags,
                emptyMessage = { stringResource(if (state.filter != null) Res.string.trips_filter_empty else Res.string.trips_empty) },
                onRetry = viewModel::refresh,
                onAppendRetry = appendRetry,
                onTripClick = onTripClick,
                likes = state.likes,
                onLike = onLike,
            )

            // A pull whose reload failed kept the cards (MH-M2), but they are a list that can no longer load its next
            // page: under them the failure and its Retry, as a failed next page has (review #3). Retry reads the first
            // page again; the cards stay until it answers.
            val heldFailure = (trips.loadState.refresh as? LoadState.Error)?.takeIf { holdsCards }
            if (heldFailure != null) {
                item(key = KEY_HELD_ERROR, contentType = KEY_HELD_ERROR) {
                    val error = heldFailure.error.appError()
                    SeeroErrorView(
                        message = error.localizedMessage(),
                        retryLabel = stringResource(Res.string.action_retry),
                        onRetry = if (error.isRetryable) appendRetry else null,
                    )
                }
            }

            // Under the last card only, as the app's own footer note was: while more pages can load, the
            // notes would sit between them.
            if (status == PagedListStatus.Loaded && listEnded) {
                items(placed.trailing, key = { homeSectionKey(it.key) }, contentType = ::homeSectionContentType) { section ->
                    HomeSection(
                        section = section,
                        perPersonLabel = perPersonLabel,
                        waitlistTags = state.waitlistTags,
                        onTripClick = onTripClick,
                        onAction = onAction,
                        likes = state.likes,
                        onLike = onLike,
                    )
                }
            }

            // Under Android's tab bar this is 0: the bar has already padded for the inset (Compose audit M3).
            navigationBarsSpacer()
        }
    }
}

/**
 * HANDOFF Home app bar: the logo tile (LOGO-M2, user 2026-12-21: the Seero mark on the brand teal, as the app icon,
 * instead of the handoff's `sailing` icon; decorative), the "Seero" wordmark in primary,
 * and the Map pill at the end; then, outermost, the Alerts bell (M3-M6a, user 2026-10-23: top right in
 * English, top left in Arabic; the row mirrors, nothing is reversed). The wordmark is the screen's
 * heading for screen readers.
 */
@Composable
private fun HomeAppBar(
    onMap: (() -> Unit)?,
    onAlerts: (() -> Unit)?,
    unreadAlerts: Int?,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Box(
            modifier =
                Modifier
                    .size(SeeroSize.logoTile)
                    .clip(SeeroTheme.shapes.small)
                    .background(SeeroTheme.colors.logoGround),
            contentAlignment = Alignment.Center,
        ) {
            // Decorative: the wordmark beside it is the heading screen readers announce.
            SeeroLogoMark(contentDescription = null, size = SeeroSize.logoTileMark)
        }
        Text(
            text = stringResource(Res.string.home_wordmark),
            style = SeeroTheme.type.wordmark,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        // HANDOFF Home app bar: the "Map" pill at the end (M4-M2).
        onMap?.let { MapPill(onClick = it) }
        onAlerts?.let { AlertsBell(unread = unreadAlerts, onClick = it) }
    }
}

/**
 * Home's way into Alerts (M3-M6a; the Alerts tab before). Not in the handoff, which had it as a tab: drawn
 * as the round app-bar button next to it (the Map pill's `primaryContainer` and 44dp disc, as the round
 * back button), inside a 48dp touch target (handoff: touch targets >= 48dp; M3-M6a review #1), which makes
 * the app bar row 48dp. The unread count sits on the disc's top-end corner, ringed in the page colour; the
 * badge is silent and the button says the count instead ("Notifications, 3 unread").
 */
@Composable
private fun AlertsBell(
    unread: Int?,
    onClick: () -> Unit,
) {
    val description = seeroNavigationSpokenLabel(stringResource(Res.string.alerts_title), unread)
    // Not clipped, so the badge may stand past the target's edge; the ripple is the target's circle.
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(SeeroSize.touchTarget)
                .testTag(HOME_ALERTS_TAG)
                .clickable(
                    interactionSource = null,
                    indication = ripple(bounded = false, radius = SeeroSize.touchTarget / 2),
                    role = Role.Button,
                    onClick = onClick,
                ).semantics { contentDescription = description },
    ) {
        BadgedBox(
            badge = { SeeroCountBadge(props = SeeroCountBadge.Props(count = unread, ring = MaterialTheme.colorScheme.background)) },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(SeeroSpacing.minTouch)
                        .clip(SeeroTheme.shapes.full)
                        .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
                Icon(
                    imageVector = SeeroIcons.Notifications.outlined(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(SeeroSize.iconMedium),
                )
            }
        }
    }
}

/** No unread count: the bell without a badge (one instance, so a default never restarts collection). */
internal val NoUnreadAlerts: StateFlow<Int?> = MutableStateFlow(null)

/** For tests and UI automation: Home's Alerts bell. */
internal const val HOME_ALERTS_TAG = "home_alerts"

/** Home's way into the map (M4-M2, HANDOFF Home app bar: `map` + "Map" on primary-container). */
@Composable
private fun MapPill(onClick: () -> Unit) {
    SeeroPillButton(props = SeeroPillButton.Props(text = stringResource(Res.string.map_open), icon = SeeroIcons.Map, onClick = onClick))
}

/**
 * Home's way into search (M4-M3): looks like a search field, opens the search screen, where the real
 * field takes the keyboard. A button rather than a field here, so Home never brings the keyboard up.
 * Not coral: coral is for the primary action, and search is a way around, not the goal.
 */
@Composable
private fun SearchEntry(onClick: () -> Unit) {
    val shape = SeeroTheme.shapes.full
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SeeroSpacing.minTouch)
                .clip(shape)
                // White on the off-white page (M4-M12), as the search screen's field it opens.
                .background(MaterialTheme.colorScheme.surface)
                .border(SeeroBorder.hairline, MaterialTheme.colorScheme.outlineVariant, shape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Icon(
            SeeroIcons.Search.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SeeroSize.iconLarge),
        )
        Text(
            text = stringResource(Res.string.search_hint),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The gap between Home's items; the refresh bar is drawn in the middle of the one under the chips. */
private val LIST_GAP = SeeroSpacing.lg

/** [value], or while [hold] the one it last had without it. A plain holder: written after composition, never observed. */
@Composable
private fun rememberHeldWhile(
    value: Boolean,
    hold: Boolean,
): Boolean {
    val last = remember { HeldValue(value) }
    SideEffect { if (!hold) last.value = value }
    return if (hold) last.value else value
}

private class HeldValue(
    var value: Boolean,
)

/**
 * The list's status as drawn (MH-M2). While a pull reloads cards that are the current filter's own ([holdsCards], see
 * `TripListUiState.keepsCards`) they are shown as they are: not dimmed (the pull's indicator already says it is
 * loading), and not replaced by the list's error if the reload fails (the message host says so, and a Retry follows
 * the last card).
 */
private fun PagedListStatus.keptBy(holdsCards: Boolean): PagedListStatus =
    when {
        !holdsCards -> this
        // Loading too: read again after a failure, the list reports Loading (not Refreshing) over the cards it holds.
        isLoading || this is PagedListStatus.Failed -> PagedListStatus.Loaded
        else -> this
    }

/** A first page loading, over cards ([PagedListStatus.Refreshing]) or not. */
private val PagedListStatus.isLoading: Boolean
    get() = this == PagedListStatus.Refreshing || this == PagedListStatus.Loading

// Keys of the single items, each also its item's content type (one drawing each, M3-M11).
private const val KEY_TOP = "top"
private const val KEY_CHIPS = "chips"
private const val KEY_ALL_TRIPS = "all-trips"
private const val KEY_SECTION = "section:"
private const val KEY_HELD_ERROR = "held-error"

/** A section's list key; tests scroll to one. */
internal fun homeSectionKey(sectionKey: String): String = "$KEY_SECTION$sectionKey"
