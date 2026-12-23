package eg.seero.feature.guide.navigation

import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import eg.seero.core.designsystem.theme.SeeroDestination
import eg.seero.feature.guide.presentation.GuideApplyScreen
import eg.seero.feature.guide.presentation.GuideAssignmentsScreen
import eg.seero.feature.guide.presentation.GuideDaysScreen
import eg.seero.feature.guide.presentation.GuideDepartureScreen
import eg.seero.feature.guide.presentation.GuideEarningsScreen
import eg.seero.feature.guide.presentation.GuideFormScreen
import eg.seero.feature.guide.presentation.GuideIdCheckScreen
import eg.seero.feature.guide.presentation.GuidePayoutScreen
import eg.seero.feature.guide.presentation.GuideScanScreen
import eg.seero.feature.guide.presentation.GuideScreen
import kotlinx.serialization.Serializable

/** Work as a trip guide (MG-M1), pushed from Profile. */
@Serializable
data object GuideRoute

/** The guide profile's form: creates one when the account has none, edits it otherwise. */
@Serializable
data object GuideFormRoute

/** The days the guide can't work. */
@Serializable
data object GuideDaysRoute

/** Apply to be a Seero guide (MGP-M1), and the application's state. */
@Serializable
data object GuideApplyRoute

/** MGV-M1: the Seero guide's ID photos, for staff to check before approval. */
@Serializable
data object GuideIdCheckRoute

/** Where Seero pays the guide (MGP-M1), masked. */
@Serializable
data object GuidePayoutRoute

/** What Seero charged, paid and owes the guide (MGP-M1). */
@Serializable
data object GuideEarningsRoute

/**
 * Guide mode's Assignments (MG-M2): requests to answer, accepted dates, past ones. [focusId] names the assignment a
 * tapped `guide_assignment` push is about: the list scrolls to it and outlines it.
 */
@Serializable
data class GuideAssignmentsRoute(
    val focusId: String? = null,
)

/** One accepted date: manifest-lite, the host's contact, the meeting point, the group link. */
@Serializable
data class GuideDepartureRoute(
    val departureId: String,
)

/** Scanning tickets on an accepted date (core:designsystem's TicketScanner, host mode's M5-M5 scanner). */
@Serializable
data class GuideScanRoute(
    val departureId: String,
)

/**
 * The guide page. [onEdit] opens [guideFormScreen], [onDays] [guideDaysScreen], [onAssignments] [guideAssignmentsScreen],
 * [onApply] [guideApplyScreen], [onEarnings] [guideEarningsScreen], [onPayout] [guidePayoutScreen]; [onBack] goes back to
 * Profile.
 */
fun NavGraphBuilder.guideScreen(
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDays: () -> Unit,
    onAssignments: () -> Unit,
    onApply: () -> Unit,
    onEarnings: () -> Unit,
    onPayout: () -> Unit,
) {
    composable<GuideRoute> {
        SeeroDestination(this) {
            GuideScreen(
                onBack = onBack,
                onEdit = onEdit,
                onDays = onDays,
                onAssignments = onAssignments,
                onApply = onApply,
                onEarnings = onEarnings,
                onPayout = onPayout,
            )
        }
    }
}

/**
 * Apply to be a Seero guide. [onDone] after a send (the guide page, under it, then says so); [onPayout] opens
 * [guidePayoutScreen] (an approved guide's only change); [onSignedOut] leaves when the sign-in ends. MGV-M1: [onIdCheck]
 * opens [guideIdCheckScreen] from the application's ID card; [onDoneToIdCheck] replaces [onDone] after a send while the
 * ID photos are still due (this page closes and the ID page opens in its place).
 */
fun NavGraphBuilder.guideApplyScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    onPayout: () -> Unit,
    onSignedOut: () -> Unit,
    onIdCheck: () -> Unit = {},
    onDoneToIdCheck: () -> Unit = onDone,
) {
    composable<GuideApplyRoute> {
        SeeroDestination(this) {
            GuideApplyScreen(
                onBack = onBack,
                onDone = onDone,
                onPayout = onPayout,
                onSignedOut = onSignedOut,
                onIdCheck = onIdCheck,
                onDoneToIdCheck = onDoneToIdCheck,
            )
        }
    }
}

/** MGV-M1: the ID photos. [onDone] after a send (the application page, under it, reads the check again). */
fun NavGraphBuilder.guideIdCheckScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<GuideIdCheckRoute> {
        SeeroDestination(this) { GuideIdCheckScreen(onBack = onBack, onDone = onDone, onSignedOut = onSignedOut) }
    }
}

/** Where Seero pays the guide; saving stays on the page (it is also reached from a request that needs it). */
fun NavGraphBuilder.guidePayoutScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<GuidePayoutRoute> {
        SeeroDestination(this) { GuidePayoutScreen(onBack = onBack, onSignedOut = onSignedOut) }
    }
}

/** The guide's earnings and payouts. */
fun NavGraphBuilder.guideEarningsScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<GuideEarningsRoute> {
        SeeroDestination(this) { GuideEarningsScreen(onBack = onBack, onSignedOut = onSignedOut) }
    }
}

/**
 * Assignments. [onOpenDeparture] opens an accepted date ([navigateToGuideDeparture]); [onSignedOut]: the sign-in ended
 * (nothing of guide mode stays on screen), usually a pop. [onPayoutDetails] opens [guidePayoutScreen] when accepting a
 * request Seero pays needs them first.
 */
fun NavGraphBuilder.guideAssignmentsScreen(
    onBack: () -> Unit,
    onOpenDeparture: (departureId: String) -> Unit,
    onSignedOut: () -> Unit,
    onPayoutDetails: () -> Unit,
) {
    composable<GuideAssignmentsRoute> { entry ->
        val route = entry.toRoute<GuideAssignmentsRoute>()
        SeeroDestination(this) {
            GuideAssignmentsScreen(
                focusId = route.focusId,
                onBack = onBack,
                onOpenDeparture = onOpenDeparture,
                onSignedOut = onSignedOut,
                onPayoutDetails = onPayoutDetails,
            )
        }
    }
}

/** An accepted date. [onScan] opens its scanner ([navigateToGuideScan]); the date is read again on the way back. */
fun NavGraphBuilder.guideDepartureScreen(
    onBack: () -> Unit,
    onScan: (departureId: String) -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<GuideDepartureRoute> { entry ->
        val route = entry.toRoute<GuideDepartureRoute>()
        SeeroDestination(this) {
            GuideDepartureScreen(
                departureId = route.departureId,
                onBack = onBack,
                onScan = { onScan(route.departureId) },
                onSignedOut = onSignedOut,
            )
        }
    }
}

/** The scanner of one accepted date. */
fun NavGraphBuilder.guideScanScreen(
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
) {
    composable<GuideScanRoute> { entry ->
        val route = entry.toRoute<GuideScanRoute>()
        SeeroDestination(this) { GuideScanScreen(departureId = route.departureId, onBack = onBack, onSignedOut = onSignedOut) }
    }
}

/** The profile's form. [onBack] leaves it unsaved; [onDone] after a save (the guide page, under it, then says so). */
fun NavGraphBuilder.guideFormScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    composable<GuideFormRoute> {
        SeeroDestination(this) { GuideFormScreen(onBack = onBack, onDone = onDone) }
    }
}

/** The days calendar. [onBack] leaves it unsaved; [onDone] after a save. */
fun NavGraphBuilder.guideDaysScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    composable<GuideDaysRoute> {
        SeeroDestination(this) { GuideDaysScreen(onBack = onBack, onDone = onDone) }
    }
}

fun NavController.navigateToGuide() = navigate(GuideRoute) { launchSingleTop = true }

fun NavController.navigateToGuideForm() = navigate(GuideFormRoute) { launchSingleTop = true }

fun NavController.navigateToGuideDays() = navigate(GuideDaysRoute) { launchSingleTop = true }

fun NavController.navigateToGuideApply() = navigate(GuideApplyRoute) { launchSingleTop = true }

fun NavController.navigateToGuideIdCheck() = navigate(GuideIdCheckRoute) { launchSingleTop = true }

/** After a first application (MGV-M1): the application page gives way to the ID page, so Back from it goes to the guide page. */
fun NavController.navigateToGuideIdCheckFromApply() =
    navigate(GuideIdCheckRoute) {
        popUpTo(GuideApplyRoute) { inclusive = true }
        launchSingleTop = true
    }

fun NavController.navigateToGuidePayout() = navigate(GuidePayoutRoute) { launchSingleTop = true }

fun NavController.navigateToGuideEarnings() = navigate(GuideEarningsRoute) { launchSingleTop = true }

fun NavController.navigateToGuideAssignments(focusId: String? = null) = navigate(GuideAssignmentsRoute(focusId)) { launchSingleTop = true }

fun NavController.navigateToGuideDeparture(departureId: String) = navigate(GuideDepartureRoute(departureId)) { launchSingleTop = true }

fun NavController.navigateToGuideScan(departureId: String) = navigate(GuideScanRoute(departureId)) { launchSingleTop = true }

/**
 * Guide mode's sign-in ended (a sign-out elsewhere): every guide-mode screen leaves, down to the guide page's caller.
 * A stack without the guide page (opened from a push) just goes back to what is under guide mode.
 */
fun NavController.leaveGuideMode() {
    while (currentBackStackEntry?.destination?.let { d -> LEFT_ON_SIGN_OUT.any { d.hasRoute(it) } } == true) {
        if (!popBackStack()) return
    }
}

/**
 * The pages that hold one sign-in's guide data. MGP-M1 added the application (payout details typed), the payout page and
 * the earnings.
 */
private val LEFT_ON_SIGN_OUT =
    listOf(
        GuideAssignmentsRoute::class,
        GuideDepartureRoute::class,
        GuideScanRoute::class,
        GuideApplyRoute::class,
        GuideIdCheckRoute::class,
        GuidePayoutRoute::class,
        GuideEarningsRoute::class,
    )

/** Back to the guide page from the form or the calendar (a save done). */
fun NavController.popToGuide() = popBackStack(GuideRoute, inclusive = false)
