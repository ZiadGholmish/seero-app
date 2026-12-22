package eg.seero.feature.booking.presentation

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeActiveHoldStore
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.di.CheckoutConfig
import eg.seero.feature.booking.navigation.HoldRoute
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * GAP-M4 (review R1-2): the screen's side of the profile ask. A pay tap on an account without a name or phone calls
 * `onAskProfile` once, with the payer's fields as the pay button checked them, and starts no payment. The view model's
 * side (Save pays once, Later pays nothing) is CheckoutViewModelTest's.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1180dp-xhdpi")
class CheckoutProfileAskTest {
    @get:Rule
    val compose = createComposeRule()

    private val clock =
        object : Clock {
            override fun now(): Instant = NOW
        }

    private val hold =
        HoldRoute(
            ref = "BRL-7K4M2X9P",
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
            serverNow = "2026-10-09T22:27:30+03:00",
            totalAmount = 900,
            totalCurrency = "EGP",
            guestPhone = "+201012345678",
            guestName = " Sara Ali ",
        )

    @Before
    fun setUp() {
        // The countdown ticks forever: frames move only when the test moves them.
        compose.mainClock.autoAdvance = false
    }

    @Test
    fun `a pay tap without a name or phone asks for them once with the payer's fields and pays nothing`() {
        val repository =
            FakeBookingRepository(
                heldBooking = { _, _ -> AppResult.Success(BookingFixtures.heldBooking(serverNow = NOW.toString())) },
                startPayment = { _, _ -> AppResult.Success(BookingFixtures.paymentStarted()) },
            ).apply { session.value = FakeBookingRepository.SIGNED_IN.copy(accountName = null, profileComplete = false) }
        val viewModel = HoldViewModel(hold, repository, FakeActiveHoldStore(), clock, checkout = CheckoutConfig("eg.seero.app://checkout"))
        val asks = mutableListOf<Pair<String?, String?>>()

        compose.setContent {
            ProvideAppLanguage(AppLanguage.ENGLISH) {
                SeeroTheme(locale = SeeroLocale.English) {
                    HoldScreen(
                        hold = hold,
                        onEnded = {},
                        onAskProfile = { name, phone -> asks += name to phone },
                        viewModel = viewModel,
                        browser = { _, _ -> },
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()

        compose.onNodeWithTag(PAY_BUTTON_TAG).performClick()
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()

        val payer = viewModel.uiState.value.payer
        assertEquals<List<Pair<String?, String?>>>(listOf(payer.cleanName to payer.cleanPhone), asks)
        assertEquals<Pair<String?, String?>>("Sara Ali" to "01012345678", asks.single(), "the booking's contact, cleaned")
        assertFalse(viewModel.uiState.value.profileRequested, "taken once: a recomposition does not ask again")
        assertTrue(repository.payments.isEmpty())
    }

    private companion object {
        val NOW: Instant = Instant.parse("2026-10-09T19:27:30Z")
    }
}
