package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroEmptyView
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroNavigationBar
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.host_day_time
import eg.seero.core.localization.generated.resources.host_departure_status_cancelled
import eg.seero.core.localization.generated.resources.host_departure_status_completed
import eg.seero.core.localization.generated.resources.host_departures_body
import eg.seero.core.localization.generated.resources.host_departures_empty
import eg.seero.core.localization.generated.resources.host_departures_title
import eg.seero.core.localization.generated.resources.host_mode_exit
import eg.seero.core.localization.generated.resources.host_mode_subtitle
import eg.seero.core.localization.generated.resources.host_mode_title
import eg.seero.core.localization.generated.resources.host_next_departure
import eg.seero.core.localization.generated.resources.host_not_active_body
import eg.seero.core.localization.generated.resources.host_not_active_title
import eg.seero.core.localization.generated.resources.host_profile_email
import eg.seero.core.localization.generated.resources.host_profile_kind
import eg.seero.core.localization.generated.resources.host_profile_kind_company
import eg.seero.core.localization.generated.resources.host_profile_kind_person
import eg.seero.core.localization.generated.resources.host_profile_locked_until
import eg.seero.core.localization.generated.resources.host_profile_login
import eg.seero.core.localization.generated.resources.host_profile_login_active
import eg.seero.core.localization.generated.resources.host_profile_login_disabled
import eg.seero.core.localization.generated.resources.host_profile_login_locked
import eg.seero.core.localization.generated.resources.host_profile_member_since
import eg.seero.core.localization.generated.resources.host_profile_phone
import eg.seero.core.localization.generated.resources.host_profile_read_only
import eg.seero.core.localization.generated.resources.host_profile_trips_run
import eg.seero.core.localization.generated.resources.host_profile_verified
import eg.seero.core.localization.generated.resources.host_seats_of
import eg.seero.core.localization.generated.resources.host_seats_of_held
import eg.seero.core.localization.generated.resources.host_sign_out
import eg.seero.core.localization.generated.resources.host_suspended_tab_body
import eg.seero.core.localization.generated.resources.host_suspended_title
import eg.seero.core.localization.generated.resources.host_tab_departures
import eg.seero.core.localization.generated.resources.host_tab_earnings
import eg.seero.core.localization.generated.resources.tab_profile
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.hostworkspace.model.HostDepartureStatus
import eg.seero.feature.hostworkspace.model.HostDepartureSummaryDto
import eg.seero.feature.hostworkspace.model.HostMeDto
import eg.seero.feature.hostworkspace.presentation.components.InitialDisc
import eg.seero.feature.hostworkspace.presentation.components.SeatBar
import eg.seero.feature.hostworkspace.presentation.components.cairoMoment
import eg.seero.feature.hostworkspace.presentation.components.lowBookingsBadge
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Host mode's own tabs (M5-M1: Departures · Profile; M6-M2: Earnings between them), drawn by host mode, not the
 * traveller's bar. The order is the bar's: an item's index is its entry's.
 */
internal enum class HostTab { Departures, Earnings, Profile }

/**
 * Host mode (M5-M1), pushed from Profile: the sign-in while host mode's own session is signed out, else the host's
 * shell with its own bottom bar (Departures · Profile). [onExit] leaves host mode for the traveller app (the traveller's
 * sign-in was never touched); [onOpenDeparture] opens one date's manifest on top.
 */
@Composable
internal fun HostModeScreen(
    onExit: () -> Unit,
    onOpenDeparture: (departureId: String) -> Unit,
    home: HostHomeViewModel = koinViewModel(),
    signIn: HostSignInViewModel = koinViewModel(),
) {
    val state by home.uiState.collectAsStateWithLifecycle()
    // MGH-M1: host mode ended under the traveller's own sign-in (HOST dropped at a refresh): back to the traveller app,
    // never the password form, which this account cannot use.
    val exit by rememberUpdatedState(onExit)
    LaunchedEffect(state.left) { if (state.left) exit() }
    when (state.session) {
        SessionState.Unknown -> SeeroLoadingView(Modifier.background(MaterialTheme.colorScheme.surface))
        SessionState.SignedOut ->
            if (state.left) {
                SeeroLoadingView(Modifier.background(MaterialTheme.colorScheme.surface))
            } else {
                val form by signIn.uiState.collectAsStateWithLifecycle()
                HostSignInContent(
                    state = form,
                    actions =
                        HostSignInActions(
                            onExit = onExit,
                            onEmail = signIn::onEmail,
                            onPassword = signIn::onPassword,
                            onTogglePassword = signIn::togglePasswordShown,
                            onSignIn = signIn::signIn,
                            onNewPassword = signIn::onNewPassword,
                            onConfirmPassword = signIn::onConfirmPassword,
                            onChangePassword = signIn::changePassword,
                            onOtherAccount = signIn::backToCredentials,
                            onDismissProblem = signIn::dismissProblem,
                        ),
                )
            }
        is SessionState.SignedIn -> {
            RefreshesOnReturn(home::refresh)
            val suspended = state.access == HostAccess.Suspended
            var tab by rememberHostTab(suspended)
            HostHomeContent(
                state = state,
                tab = tab,
                actions =
                    HostHomeActions(
                        onTab = { tab = it },
                        onExit = onExit,
                        onOpenDeparture = onOpenDeparture,
                        onRetry = home::refresh,
                        onSignOut = home::signOut,
                    ),
                earnings = { modifier -> EarningsTab(suspended, modifier) },
            )
        }
    }
}

/**
 * The tab on show, kept across a rotation. M6-M2, as the web (M6-W4): a suspended host lands on Earnings, the one thing
 * still open to them, whatever tab was chosen before; they may still open the others (each says why it is closed).
 */
@Composable
internal fun rememberHostTab(suspended: Boolean): MutableState<HostTab> {
    val tab = rememberSaveable { mutableStateOf(HostTab.Departures) }
    LaunchedEffect(suspended) { if (suspended) tab.value = HostTab.Earnings }
    return tab
}

/** The Earnings tab with its own view model (kept while host mode is open, so a month chosen survives a tab switch). */
@Composable
private fun EarningsTab(
    suspended: Boolean,
    modifier: Modifier = Modifier,
    viewModel: HostEarningsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val payouts = viewModel.payouts.collectAsLazyPagingItems()
    val again = {
        viewModel.refresh()
        payouts.refresh()
    }
    RefreshesOnReturn(again)
    HostEarningsPane(
        state = state,
        payouts = payouts,
        actions = HostEarningsActions(onRetry = again, onPreviousMonth = viewModel::previousMonth, onNextMonth = viewModel::nextMonth),
        suspended = suspended,
        modifier = modifier,
    )
}

internal class HostHomeActions(
    val onTab: (HostTab) -> Unit = {},
    val onExit: () -> Unit = {},
    val onOpenDeparture: (String) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onSignOut: () -> Unit = {},
)

/**
 * Signed in: who the host is decides what shows. Stateless, for the screenshot tests; [earnings] draws the Earnings
 * tab (its own view model in the app, a fixed state in the tests). A suspended host (M6-M2, as M6-W4) gets the shell
 * all the same: Earnings, with its banner, and the suspended notice on the other two tabs, which ask for nothing.
 */
@Composable
internal fun HostHomeContent(
    state: HostHomeUiState,
    tab: HostTab,
    actions: HostHomeActions,
    windowInsets: Boolean = true,
    earnings: @Composable (Modifier) -> Unit = {},
) {
    val surface = MaterialTheme.colorScheme.surface
    when (val access = state.access) {
        HostAccess.Loading -> SeeroLoadingView(Modifier.background(surface))
        HostAccess.Suspended ->
            HostShell(
                name = (state.session as? SessionState.SignedIn)?.accountName,
                tab = tab,
                actions = actions,
                windowInsets = windowInsets,
            ) {
                when (tab) {
                    HostTab.Earnings -> earnings(Modifier.weight(1f))
                    else ->
                        BlockedNotice(
                            stringResource(Res.string.host_suspended_title),
                            stringResource(Res.string.host_suspended_tab_body),
                            state,
                            actions,
                            Modifier.weight(1f),
                        )
                }
            }
        HostAccess.NotActive ->
            HostBlocked(
                stringResource(Res.string.host_not_active_title),
                stringResource(Res.string.host_not_active_body),
                state,
                actions,
            )
        is HostAccess.Failed ->
            Column(Modifier.fillMaxSize().background(surface).windowInsetsPadding(WindowInsets.statusBars)) {
                HomeHeader(name = null, onExit = actions.onExit)
                // M6-M4: the host's access could not be read for want of a network.
                if (access.error.isOffline) {
                    SeeroNoConnectionView(onRetry = actions.onRetry, modifier = Modifier.weight(1f))
                } else {
                    SeeroErrorView(
                        message = access.error.localizedMessage(),
                        retryLabel = stringResource(Res.string.action_retry),
                        onRetry = if (access.error.isRetryable) actions.onRetry else null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        is HostAccess.Ready ->
            HostShell(name = access.me.name, tab = tab, actions = actions, windowInsets = windowInsets) {
                when (tab) {
                    HostTab.Departures -> DeparturesPane(state.departures, actions, Modifier.weight(1f))
                    HostTab.Earnings -> earnings(Modifier.weight(1f))
                    HostTab.Profile -> ProfilePane(access.me, state, actions, Modifier.weight(1f))
                }
            }
    }
}

/** The header, the tab's [content], and host mode's own bar: Departures · Earnings · Profile. */
@Composable
private fun HostShell(
    name: String?,
    tab: HostTab,
    actions: HostHomeActions,
    windowInsets: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.weight(1f).windowInsetsPadding(WindowInsets.statusBars)) {
            HomeHeader(name = name, onExit = actions.onExit)
            content()
        }
        SeeroNavigationBar(
            props =
                SeeroNavigationBar.Props(
                    // In HostTab's order: onSelect maps an index back to its entry.
                    items =
                        listOf(
                            SeeroNavigationBar.Item(
                                label = stringResource(Res.string.host_tab_departures),
                                icon = SeeroIcons.EventUpcoming,
                                selected = tab == HostTab.Departures,
                                testTag = HOST_TAB_DEPARTURES_TAG,
                            ),
                            SeeroNavigationBar.Item(
                                label = stringResource(Res.string.host_tab_earnings),
                                icon = SeeroIcons.Payments,
                                selected = tab == HostTab.Earnings,
                                testTag = HOST_TAB_EARNINGS_TAG,
                            ),
                            SeeroNavigationBar.Item(
                                label = stringResource(Res.string.tab_profile),
                                icon = SeeroIcons.Person,
                                selected = tab == HostTab.Profile,
                                testTag = HOST_TAB_PROFILE_TAG,
                            ),
                        ),
                    onSelect = { index -> actions.onTab(HostTab.entries[index]) },
                    windowInsets = windowInsets,
                ),
        )
    }
}

/** The handoff's host header: the initials disc, the name, "Host mode" under it, and the way back at the end. */
@Composable
private fun HomeHeader(
    name: String?,
    onExit: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = SeeroSize.topBar).padding(start = SeeroSpacing.gutter, end = SeeroSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        name?.let {
            InitialDisc(
                name = it,
                size = SeeroSize.avatarSmall,
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = name ?: stringResource(Res.string.host_mode_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (name != null) {
                Text(
                    text = stringResource(Res.string.host_mode_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onExit, modifier = Modifier.size(SeeroSize.touchTarget).testTag(HOST_EXIT_TAG)) {
            Icon(
                SeeroIcons.Close.outlined(),
                contentDescription = stringResource(Res.string.host_mode_exit),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SeeroSize.iconNav),
            )
        }
    }
}

/** The departure picker: every date from today, by day then time; the first open one is the "Next departure". */
@Composable
private fun DeparturesPane(
    departures: HostDepartures,
    actions: HostHomeActions,
    modifier: Modifier = Modifier,
) {
    when (departures) {
        HostDepartures.Loading -> SeeroLoadingView(modifier)
        is HostDepartures.Failed if departures.error.isOffline -> SeeroNoConnectionView(onRetry = actions.onRetry, modifier = modifier)
        is HostDepartures.Failed ->
            SeeroErrorView(
                message = departures.error.localizedMessage(),
                retryLabel = stringResource(Res.string.action_retry),
                onRetry = if (departures.error.isRetryable) actions.onRetry else null,
                modifier = modifier,
            )
        is HostDepartures.Loaded -> {
            val next = departures.items.firstOrNull { it.status == HostDepartureStatus.OPEN }?.id
            LazyColumn(
                modifier = modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, bottom = SeeroSpacing.xl),
                verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
            ) {
                item(key = PANE_HEADER_KEY, contentType = PANE_HEADER_KEY) {
                    Column(Modifier.padding(top = SeeroSpacing.sm), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                        Text(
                            text = stringResource(Res.string.host_departures_title),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Text(
                            text = stringResource(Res.string.host_departures_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = SeeroTheme.colors.onSurfaceSecondary,
                        )
                    }
                }
                if (departures.items.isEmpty()) {
                    item(key = PANE_EMPTY_KEY, contentType = PANE_EMPTY_KEY) {
                        SeeroEmptyView(
                            message = stringResource(Res.string.host_departures_empty),
                            modifier = Modifier.heightIn(min = SeeroSize.lottieState),
                        )
                    }
                }
                items(departures.items, key = { it.id }, contentType = { DEPARTURE_ROW }) { item ->
                    DepartureRow(item, next = item.id == next, onClick = { actions.onOpenDeparture(item.id) })
                }
            }
        }
    }
}

@Composable
private fun DepartureRow(
    item: HostDepartureSummaryDto,
    next: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(SeeroSpacing.lg)
                .testTag(departureRowTag(item.id)),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            Text(
                // "Sat 21 Nov · 05:00": the day, then the bus time left to right.
                text = stringResource(Res.string.host_day_time, SeeroFormat.date(item.date), SeeroFormat.ltr(item.departTime)),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            statusBadge(item.status)?.let { SeeroBadge(props = it) }
            if (next && item.status == HostDepartureStatus.OPEN) {
                SeeroBadge(props = SeeroBadge.Props(stringResource(Res.string.host_next_departure), SeeroBadge.Tone.Primary))
            }
        }
        Text(
            text = item.tripTitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SeeroTheme.colors.onSurfaceSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // ML-M1: on its own line, as the state's words are longer than the day's row has room for.
        item.lowBookings?.let { SeeroBadge(props = lowBookingsBadge(it)) }
        val calledOff = item.status == HostDepartureStatus.CANCELLED
        // M6-M6: the counts line is the card's one description; the bar under it is the same fact at a glance (silent).
        Text(
            text =
                if (item.seatsHeld > 0) {
                    stringResource(Res.string.host_seats_of_held, item.seatsBooked, item.capacity, item.seatsHeld)
                } else {
                    stringResource(Res.string.host_seats_of, item.seatsBooked, item.capacity)
                },
            style = MaterialTheme.typography.labelLarge,
            color = if (calledOff) SeeroTheme.colors.onSurfaceSecondary else MaterialTheme.colorScheme.primary,
        )
        SeatBar(
            booked = item.seatsBooked,
            held = item.seatsHeld,
            capacity = item.capacity,
            description = null,
            compact = true,
            muted = calledOff,
            modifier = Modifier.padding(top = SeeroSpacing.xs),
        )
    }
}

/** A date that no longer runs says so; an open one needs no badge. */
@Composable
internal fun statusBadge(status: String): SeeroBadge.Props? =
    when (status) {
        HostDepartureStatus.CANCELLED ->
            SeeroBadge.Props(
                stringResource(Res.string.host_departure_status_cancelled),
                SeeroBadge.Tone.Tertiary,
            )
        HostDepartureStatus.COMPLETED ->
            SeeroBadge.Props(
                stringResource(Res.string.host_departure_status_completed),
                SeeroBadge.Tone.Secondary,
            )
        else -> null
    }

/** The host's own details as Seero keeps them (read only), the way back to the traveller app, and sign out. */
@Composable
private fun ProfilePane(
    me: HostMeDto,
    state: HostHomeUiState,
    actions: HostHomeActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.sm, bottom = SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            InitialDisc(
                name = me.name,
                size = SeeroSize.avatarProfile,
                container = SeeroTheme.colors.quaternaryContainer,
                content = SeeroTheme.colors.onQuaternaryContainer,
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Text(
                    text = me.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                me.role?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (me.verified == true) {
                    SeeroBadge(props = SeeroBadge.Props(stringResource(Res.string.host_profile_verified), SeeroBadge.Tone.Success))
                }
            }
        }
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(SeeroTheme.shapes.large)
                    .background(SeeroTheme.colors.surfaceLow)
                    .padding(SeeroSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        ) {
            Fact(stringResource(Res.string.host_profile_email), SeeroFormat.ltr(me.email))
            me.phone?.let { Fact(stringResource(Res.string.host_profile_phone), SeeroFormat.ltr(it)) }
            me.kind?.let {
                val kind = if (it == KIND_COMPANY) Res.string.host_profile_kind_company else Res.string.host_profile_kind_person
                Fact(stringResource(Res.string.host_profile_kind), stringResource(kind))
            }
            me.memberSince?.let { since ->
                runCatching { LocalDate.parse(since) }.getOrNull()?.let {
                    Fact(stringResource(Res.string.host_profile_member_since), SeeroFormat.dayMonthYear(it))
                }
            }
            me.tripsRun?.let { Fact(stringResource(Res.string.host_profile_trips_run), it.toString()) }
            me.login?.let { login ->
                val status =
                    when (login.status) {
                        LOGIN_LOCKED -> Res.string.host_profile_login_locked
                        LOGIN_DISABLED -> Res.string.host_profile_login_disabled
                        else -> Res.string.host_profile_login_active
                    }
                Fact(stringResource(Res.string.host_profile_login), stringResource(status))
                login.lockedUntil?.let(::parseInstant)?.let { Fact(stringResource(Res.string.host_profile_locked_until), cairoMoment(it)) }
            }
        }
        Text(
            text = stringResource(Res.string.host_profile_read_only),
            style = MaterialTheme.typography.bodyMedium,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
        HostOutlinedButton(stringResource(Res.string.host_mode_exit), actions.onExit, Modifier.testTag(HOST_PROFILE_EXIT_TAG))
        // MGH-M1: on the traveller's own sign-in there is no host sign-in to end; Profile's sign-out ends that one.
        if (!state.onAccountSignIn) {
            TextButton(
                onClick = actions.onSignOut,
                enabled = !state.signingOut,
                modifier = Modifier.fillMaxWidth().heightIn(min = SeeroSize.touchTarget).testTag(HOST_SIGN_OUT_TAG),
            ) {
                Text(
                    stringResource(Res.string.host_sign_out),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun Fact(
    label: String,
    value: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md), verticalAlignment = Alignment.Top) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

/** Suspended, or no approved host behind the account: said plainly, with sign out and the way back; nothing else. */
@Composable
private fun HostBlocked(
    title: String,
    body: String,
    state: HostHomeUiState,
    actions: HostHomeActions,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).windowInsetsPadding(WindowInsets.statusBars)) {
        HomeHeader(name = null, onExit = actions.onExit)
        BlockedNotice(title, body, state, actions, Modifier.weight(1f))
    }
}

/** Why host mode is closed here, with the two ways out (back to the traveller app, sign out); it asks for nothing. */
@Composable
private fun BlockedNotice(
    title: String,
    body: String,
    state: HostHomeUiState,
    actions: HostHomeActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier
                    .size(
                        SeeroSize.stateDisc,
                    ).clip(SeeroTheme.shapes.full)
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
        ) {
            Icon(
                SeeroIcons.Block.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.size(SeeroSize.iconState),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
            textAlign = TextAlign.Center,
        )
        HostOutlinedButton(stringResource(Res.string.host_mode_exit), actions.onExit)
        if (!state.onAccountSignIn) SignOutOfHostMode(state, actions)
    }
}

/** "Sign out of host mode", for host mode's own (password) sign-in only. */
@Composable
private fun SignOutOfHostMode(
    state: HostHomeUiState,
    actions: HostHomeActions,
) {
    TextButton(onClick = actions.onSignOut, enabled = !state.signingOut, modifier = Modifier.testTag(HOST_SIGN_OUT_TAG)) {
        Text(
            stringResource(Res.string.host_sign_out),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

/** A way that is not the screen's step forward: outlined, never coral (the bottom sheets' cancel style). */
@Composable
internal fun HostOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: SeeroIcons? = null,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = SeeroTheme.shapes.full,
        modifier = modifier.fillMaxWidth().heightIn(min = SeeroSize.touchTarget),
    ) {
        leadingIcon?.let {
            Icon(
                it.outlined(),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(end = SeeroSpacing.sm).size(SeeroSize.iconMedium),
            )
        }
        // Wraps rather than clips: two of these share a row on the manifest, and a large font must still read whole.
        Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center)
    }
}

internal fun departureRowTag(id: String) = "host_departure_$id"

internal const val HOST_TAB_DEPARTURES_TAG = "host_tab_departures"
internal const val HOST_TAB_PROFILE_TAG = "host_tab_profile"
internal const val HOST_TAB_EARNINGS_TAG = "host_tab_earnings"
internal const val HOST_EXIT_TAG = "host_mode_exit"
internal const val HOST_PROFILE_EXIT_TAG = "host_profile_exit"
internal const val HOST_SIGN_OUT_TAG = "host_sign_out"
private const val PANE_HEADER_KEY = "header"
private const val PANE_EMPTY_KEY = "empty"
private const val DEPARTURE_ROW = "departure"
private const val KIND_COMPANY = "company"
private const val LOGIN_LOCKED = "LOCKED"
private const val LOGIN_DISABLED = "DISABLED"
