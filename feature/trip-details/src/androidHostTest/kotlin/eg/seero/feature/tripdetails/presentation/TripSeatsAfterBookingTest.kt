package eg.seero.feature.tripdetails.presentation

import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.feature.tripdetails.data.FakeTripDetailRepository
import eg.seero.feature.tripdetails.data.TripFixtures.detail
import eg.seero.feature.tripdetails.data.TripFixtures.saturdays
import eg.seero.feature.tripdetails.data.waitlistMemory
import eg.seero.feature.tripdetails.model.DepartureDto
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

/**
 * PX-M1: the trip page stays on the back stack, view model and all, while its date is booked, so on the way back it must
 * read the dates again (it showed 9 seats, the server had 8). Only then: back from any other page reads nothing.
 *
 * On a real back stack; the pages above it are stand-ins, as this feature may not import `feature:booking`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class TripSeatsAfterBookingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var nav: NavHostController
    private var answer: AppResult<List<DepartureDto>> = AppResult.Success(datesWithFirstAt(9))
    private val repo = FakeTripDetailRepository(tripBySlug = { AppResult.Success(detail()) }, departuresFor = { answer })

    @Test
    fun `back from a booking the page shows the seats that are left now`() {
        openTripAndPickFirstDate()
        bar("9 seats left").assertExists()

        compose.onNodeWithText("Continue").performClick()
        compose.onNodeWithText(BOOKING).assertExists()
        answer = AppResult.Success(datesWithFirstAt(8))
        back()

        bar("8 seats left").assertExists()
        assertEquals(2, repo.departureReads.size)
    }

    @Test
    fun `back from another page nothing is read again`() {
        openTripAndPickFirstDate()

        compose.runOnUiThread { nav.navigate(OTHER) }
        compose.onNodeWithText(OTHER).assertExists()
        back()

        assertEquals(1, repo.departureReads.size)
    }

    @Test
    fun `one booking is one read - the next return reads nothing`() {
        openTripAndPickFirstDate()
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()
        back()

        compose.runOnUiThread { nav.navigate(OTHER) }
        compose.waitForIdle()
        back()

        assertEquals(2, repo.departureReads.size)
    }

    @Test
    fun `a failed read keeps the seats shown and is tried again on the next return`() {
        openTripAndPickFirstDate()
        compose.onNodeWithText("Continue").performClick()
        compose.waitForIdle()
        answer = AppResult.Failure(AppError.Network)
        back()
        bar("9 seats left").assertExists()

        answer = AppResult.Success(datesWithFirstAt(8))
        compose.runOnUiThread { nav.navigate(OTHER) }
        compose.waitForIdle()
        back()

        bar("8 seats left").assertExists()
    }

    private fun bar(seats: String) =
        compose.onNode(hasText(seats, substring = true) and hasAnyAncestor(hasTestTag(TRIP_STICKY_BAR_TAG)), useUnmergedTree = true)

    private fun back() {
        compose.runOnUiThread { nav.popBackStack() }
        compose.waitForIdle()
    }

    private fun openTripAndPickFirstDate() {
        lateinit var page: TripDetailViewModel
        compose.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SeeroTheme(locale = SeeroLocale.English) {
                    nav = rememberNavController()
                    NavHost(nav, startDestination = TRIP) {
                        composable(TRIP) {
                            page = viewModel { TripDetailViewModel("burullus-dawn", repo, waitlistMemory()) }
                            TripDetailScreen(
                                slug = "burullus-dawn",
                                onBack = {},
                                onContinue = { _, _ -> nav.navigate(BOOKING) },
                                viewModel = page,
                            )
                        }
                        composable(BOOKING) { Text(BOOKING) }
                        composable(OTHER) { Text(OTHER) }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.runOnUiThread { page.selectDeparture("dep-1") }
        compose.waitForIdle()
    }

    private companion object {
        const val TRIP = "trip"
        const val BOOKING = "booking"
        const val OTHER = "other"

        fun datesWithFirstAt(seats: Int) = saturdays().mapIndexed { i, date -> if (i == 0) date.copy(seatsRemaining = seats) else date }
    }
}
