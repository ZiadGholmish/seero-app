package eg.seero.feature.hostworkspace.navigation

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import eg.seero.core.designsystem.theme.SeeroDestination
import eg.seero.feature.hostworkspace.presentation.HostDepartureScreen
import eg.seero.feature.hostworkspace.presentation.HostGuidesScreen
import eg.seero.feature.hostworkspace.presentation.HostModeScreen
import eg.seero.feature.hostworkspace.presentation.HostScanScreen
import kotlinx.serialization.Serializable

/**
 * Host mode (M5-M1): its sign-in while host mode's own session is signed out, else its shell with its own bar
 * (Departures · Profile). Pushed from Profile ("I'm a host"), so the traveller's bar hides under it.
 */
@Serializable
data object HostModeRoute

/** One of the host's dates: the manifest, broadcast and manual bookings. */
@Serializable
data class HostDepartureRoute(
    val departureId: String,
)

/** Scanning tickets on one of the host's dates (M5-M5): the camera, a typed reference, the result and undo. */
@Serializable
data class HostScanRoute(
    val departureId: String,
)

/** The guides of one of the host's dates (HG-M1): who was asked and what each answered, ask, remove, rate and report. */
@Serializable
data class HostGuidesRoute(
    val departureId: String,
)

/** [onExit] goes back to the traveller app (usually a pop); [onOpenDeparture] opens a date ([navigateToHostDeparture]). */
fun NavGraphBuilder.hostModeScreen(
    onExit: () -> Unit,
    onOpenDeparture: (departureId: String) -> Unit,
) {
    composable<HostModeRoute> {
        SeeroDestination(this) { HostModeScreen(onExit = onExit, onOpenDeparture = onOpenDeparture) }
    }
}

/**
 * [onSignedOut]: host mode's sign-in ended while the date was open; usually [popToHostMode], which then shows the sign-in.
 * [onScan]: "Scan tickets" on the date ([navigateToHostScan]); the manifest is read again on the way back.
 * [onGuides] (HG-M1): the date's guides ([navigateToHostGuides]).
 */
fun NavGraphBuilder.hostDepartureScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    onScan: (departureId: String) -> Unit,
    onGuides: (departureId: String) -> Unit,
) {
    composable<HostDepartureRoute> { entry ->
        val route = entry.toRoute<HostDepartureRoute>()
        SeeroDestination(this) {
            HostDepartureScreen(
                departureId = route.departureId,
                onBack = onBack,
                onSignedOut = onSignedOut,
                onScan = { onScan(route.departureId) },
                onGuides = { onGuides(route.departureId) },
            )
        }
    }
}

/** The ticket scanner of one date. [onSignedOut] as for [hostDepartureScreen]. */
fun NavGraphBuilder.hostScanScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<HostScanRoute> { entry ->
        val route = entry.toRoute<HostScanRoute>()
        SeeroDestination(this) { HostScanScreen(departureId = route.departureId, onBack = onBack, onSignedOut = onSignedOut) }
    }
}

/** The guides of one date (HG-M1). [onSignedOut] as for [hostDepartureScreen]. */
fun NavGraphBuilder.hostGuidesScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<HostGuidesRoute> { entry ->
        val route = entry.toRoute<HostGuidesRoute>()
        SeeroDestination(this) { HostGuidesScreen(departureId = route.departureId, onBack = onBack, onSignedOut = onSignedOut) }
    }
}

fun NavController.navigateToHostMode() = navigate(HostModeRoute) { launchSingleTop = true }

fun NavController.navigateToHostDeparture(departureId: String) = navigate(HostDepartureRoute(departureId)) { launchSingleTop = true }

/**
 * A date from the host's notice (ML-M1: a push, an inbox item), on top of what is open, with host mode under it: signed out
 * of host mode, its sign-in shows there ([popToHostMode]). The same date on top is not stacked again; another date always
 * gets its own page (single-top would hand it the one on top, with the other date's list).
 */
fun NavController.navigateToHostDate(departureId: String) {
    val top = currentBackStackEntry
    if (top?.destination?.hasRoute<HostDepartureRoute>() == true && top.toRoute<HostDepartureRoute>().departureId == departureId) return
    if (runCatching { getBackStackEntry<HostModeRoute>() }.isFailure) navigate(HostModeRoute)
    navigate(HostDepartureRoute(departureId))
}

fun NavController.navigateToHostScan(departureId: String) = navigate(HostScanRoute(departureId)) { launchSingleTop = true }

fun NavController.navigateToHostGuides(departureId: String) = navigate(HostGuidesRoute(departureId)) { launchSingleTop = true }

/** Back to host mode's shell (its sign-in when signed out); a stack without it just goes back once. */
fun NavController.popToHostMode() {
    if (!popBackStack<HostModeRoute>(inclusive = false)) popBackStack()
}
