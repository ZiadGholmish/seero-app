package eg.seero

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.components.SeeroNavigationBar
import eg.seero.core.designsystem.components.seeroNavigationSpokenLabel
import eg.seero.core.designsystem.error.SeeroErrorHost
import eg.seero.core.designsystem.error.SeeroErrorMessage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.localization.errorText
import eg.seero.deeplink.AppDeepLinkInbox
import eg.seero.di.AppAppearanceState
import eg.seero.di.AppLanguageState
import eg.seero.feature.auth.navigation.CompleteProfileSheetSlot
import eg.seero.feature.mytrips.navigation.UpcomingTrips
import eg.seero.feature.settings.navigation.AppUpdates
import eg.seero.feature.settings.navigation.UpdateOfferSlot
import eg.seero.feature.settings.navigation.UpdateRequiredSlot
import eg.seero.navigation.AppNavHost
import eg.seero.navigation.AppTab
import eg.seero.navigation.AppTabs
import eg.seero.navigation.AppTabsState
import eg.seero.navigation.badgeCount
import eg.seero.navigation.badgeSpoken
import eg.seero.navigation.title
import eg.seero.testing.testTagsAsResourceIds
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * The composition root on Android: the whole app, bottom bar included (M4-M8).
 *
 * The selected tab lives here, above the language: a language switch redraws everything below in the
 * new script and direction (and starts each tab's stack over, which also reloads its data in the new
 * `Accept-Language`), but the reader stays on the tab they switched from: Profile.
 */
@Composable
fun App(
    appVersion: String,
    modifier: Modifier = Modifier,
) {
    val tabs = rememberSaveable(saver = TabsSaver) { AppTabsState() }

    // A link from outside opens in the Home tab's stack (its NavHost opens it).
    val pendingLink by AppDeepLinkInbox.pending.collectAsStateWithLifecycle()
    // And so does a tapped hold reminder (M3-M7).
    val pendingHold by AppDeepLinkInbox.pendingHold.collectAsStateWithLifecycle()
    // And a tapped booking push (M6-M1).
    val pendingBooking by AppDeepLinkInbox.pendingBooking.collectAsStateWithLifecycle()
    // And a tapped `guide_assignment` push (MG-M2): guide mode's Assignments, in Home's stack.
    val pendingAssignment by AppDeepLinkInbox.pendingAssignment.collectAsStateWithLifecycle()
    // And a tapped push about a date with too few bookings (ML-M1).
    val pendingPage by AppDeepLinkInbox.pendingPage.collectAsStateWithLifecycle()
    // Synchronous, so a keyed SideEffect (Compose 1.12) rather than a coroutine (Compose audit L9).
    SideEffect(pendingLink, pendingHold, pendingBooking, pendingAssignment, pendingPage) {
        if (listOf(pendingLink, pendingHold, pendingBooking, pendingAssignment, pendingPage).any { it != null }) tabs.select(AppTab.Home)
    }

    // A language switch rebuilds every tab's NavHost at its root: the tab state hears of each language, so a stack
    // reported in an earlier one counts as on its root (MV-M8, AppTabsState.onLanguage).
    val languages: AppLanguageState = koinInject()
    LaunchedEffect(languages, tabs) { languages.language.collect(tabs::onLanguage) }

    // My trips' badge (MV-M15): one count per app, kept up by feature:mytrips.
    val upcomingTrips by koinInject<UpcomingTrips>().count.collectAsStateWithLifecycle()

    // Below the server's minimum version (MU-M1): the tab state decides what the update screen covers.
    val updates: AppUpdates = koinInject()
    LaunchedEffect(updates, tabs) { updates.blocked.collect(tabs::onBlocked) }
    val tabState by tabs.state.collectAsStateWithLifecycle()

    App(modifier) {
        val gated = tabState.gateShown(tabState.selected)
        AppTabs(
            // Under the update screen nothing is reachable by touch (its Surface takes it), nor by a screen reader.
            modifier = if (gated) Modifier.clearAndSetSemantics {} else Modifier,
            tabs = tabs,
            appVersion = appVersion,
            upcomingTrips = upcomingTrips,
            // The offered update (MU-M1), on a tab's root above the bar.
            banner = { placement -> UpdateOfferSlot(placement) },
        )
        // The forced update over everything, the bar included; "My tickets" shows My trips under none.
        if (gated) UpdateRequiredSlot(onMyTickets = tabs::openTickets)
    }
}

/**
 * What the native iOS bar shows (M4-M8; the M3-M0b tabs), all resolved here so Swift keeps no copy and
 * no colour: the language (for the bar's direction), each tab's label, what a screen reader should say
 * for it (the unread count inside, handoff §1), its badge text ("3", "9+", or null), the selected tint
 * (`onPrimaryContainer`, as the Compose bar's selected icon) and the muted tint of the others.
 */
data class IosBarContent(
    val language: AppLanguage,
    val titles: List<String>,
    val spokenLabels: List<String>,
    val badges: List<String?>,
    val selectedTint: Color,
    val unselectedTint: Color,
)

/**
 * The composition root of one tab on iOS (M4-M8): SwiftUI's `TabView` hosts four of these (M3-M6a), one per
 * tab, each with its own NavHost, all over the one Koin graph and the one [tabs] state. Every root sends
 * the bar's content ([onBarContent]); Swift ignores repeats. The selected tab's root also hosts
 * "Complete your profile" (M3-M0b), so the sheet shows once, over what is on screen.
 */
@Composable
fun App(
    tab: AppTab,
    tabs: AppTabsState,
    appVersion: String,
    onBarContent: (IosBarContent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected by tabs.state.collectAsStateWithLifecycle()
    // The app-wide error sheet (ERR-M1) opens on the selected tab's root only, once, over what is on screen.
    App(modifier, showsErrors = selected.selected == tab) {
        val language by koinInject<AppLanguageState>().language.collectAsStateWithLifecycle()
        // My trips' badge (MV-M15), on the native bar as on Android's.
        val upcomingTrips by koinInject<UpcomingTrips>().count.collectAsStateWithLifecycle()
        val titles = AppTab.entries.map { stringResource(it.title) }
        val spoken =
            AppTab.entries.mapIndexed { index, tab ->
                seeroNavigationSpokenLabel(titles[index], tab.badgeCount(upcomingTrips), tab.badgeSpoken)
            }
        val content =
            IosBarContent(
                language = language,
                titles = titles,
                spokenLabels = spoken,
                badges = AppTab.entries.map { SeeroNavigationBar.badgeText(it.badgeCount(upcomingTrips)) },
                selectedTint = MaterialTheme.colorScheme.onPrimaryContainer,
                // As Android's bar: the tabs not selected are muted, so the bar stays calm.
                unselectedTint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        val barContent by rememberUpdatedState(onBarContent)
        LaunchedEffect(content) { barContent(content) }
        val state by tabs.state.collectAsStateWithLifecycle()
        // Under the update screen (MU-M1) the tab is out of reach of VoiceOver too, not only of touch.
        Box(if (state.gateShown(tab)) Modifier.clearAndSetSemantics {} else Modifier) {
            AppNavHost(tab = tab, tabs = tabs, appVersion = appVersion)
        }
        if (state.selected == tab) CompleteProfileSheetSlot()
        // The offered update (MU-M1), on this tab's root, above the native bar (the safe area includes it).
        if (state.barVisible(tab)) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(SeeroSpacing.lg)) {
                UpdateOfferSlot(Modifier.align(Alignment.BottomCenter))
            }
        }
        // The forced update over this tab; IosTabs hides the native bar under it (the tab state's barVisible).
        if (state.gateShown(tab)) UpdateRequiredSlot(onMyTickets = tabs::openTickets)
    }
}

/**
 * Language, theme and the error host around [content].
 *
 * The language is read from the process-wide [AppLanguageState] before anything is drawn, so the first
 * frame is already in the right script and layout direction — Arabic is the default, so getting this
 * wrong is the common case, not an edge one — and a switch (Profile, a link's `?lang=`) reaches every
 * root at once. [showsErrors] is false on an iOS tab root not on screen (each tab is its own root).
 */
@Composable
private fun App(
    modifier: Modifier = Modifier,
    showsErrors: Boolean = true,
    content: @Composable () -> Unit,
) {
    val languages: AppLanguageState = koinInject()
    val language by languages.language.collectAsStateWithLifecycle()
    // Light unless the person picked Dark, or the phone's setting (System) in Profile (M3-M0b).
    val appearance by koinInject<AppAppearanceState>().appearance.collectAsStateWithLifecycle()
    val theme = if (appearance.isDark(isSystemInDarkTheme())) SeeroThemeName.Dark else SeeroThemeName.LakeBurullus

    // App-scoped (Koin single), so a message on screen survives the language switch's re-keyed
    // composition and an Activity recreation: it leaves the queue only on dismiss.
    val errors: AppErrorController = koinInject()
    val pendingError by errors.current.collectAsStateWithLifecycle(initialValue = null)

    ProvideAppLanguage(language) {
        SeeroTheme(locale = language.toSeeroLocale(), theme = theme) {
            // Inside the theme and the language: the error sheet is themed, mirrored and localized.
            SeeroErrorHost(
                message = pendingError?.let { SeeroErrorMessage(id = it.id, text = it.error.errorText()) },
                onDismissed = { shown -> errors.dismiss(shown.id) },
                showing = showsErrors,
            ) {
                // The page's off-white (M4-M12) under every screen, before the tab Scaffold paints it too.
                Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTagsAsResourceIds()) {
                    content()
                }
            }
        }
    }
}

/** The stored language decides the theme's script, type rules and direction, not the device. */
private fun AppLanguage.toSeeroLocale(): SeeroLocale =
    when (this) {
        AppLanguage.ARABIC -> SeeroLocale.Arabic
        AppLanguage.ENGLISH -> SeeroLocale.English
    }

/**
 * The selected tab and whether splash has run survive an Activity recreation and process death. Each
 * tab's back stack is saved by the tab host itself.
 */
private val TabsSaver: Saver<AppTabsState, List<Any>> =
    Saver(
        save = { listOf(it.selected.name, it.splashDone) },
        // A tab saved by an older build (M3-M0b removed Search and renamed Settings) restores as Home.
        restore = { saved ->
            AppTabsState(initial = AppTab.entries.firstOrNull { it.name == saved[0] } ?: AppTab.Home, splashDone = saved[1] as Boolean)
        },
    )
