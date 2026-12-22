package eg.seero.core.designsystem.error

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.test.espresso.Espresso
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.error_network
import eg.seero.core.localization.generated.resources.error_offline_title
import eg.seero.core.localization.generated.resources.error_timeout
import eg.seero.core.localization.generated.resources.error_title_timeout
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en")
class SeeroErrorHostTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var deviceLocale: Locale

    /** Stands in for AppErrorController: the head is shown until the host acknowledges it. */
    private var queue by mutableStateOf(emptyList<SeeroErrorMessage>())
    private var language by mutableStateOf(AppLanguage.ARABIC)
    private var hostMounted by mutableStateOf(true)
    private var showing by mutableStateOf(true)
    private var dismissed = 0

    @Before
    fun setUp() {
        deviceLocale = Locale.getDefault()
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme {
                    if (hostMounted) {
                        SeeroErrorHost(
                            message = queue.firstOrNull(),
                            onDismissed = { shown ->
                                dismissed++
                                queue = queue.filterNot { it == shown }
                            },
                            showing = showing,
                        ) {}
                    }
                }
            }
        }
    }

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    @Test
    fun `a message is shown in the app language, not the device language`() {
        queue = listOf(networkError)

        compose.waitUntil { compose.countNodesWithText(NETWORK_AR) == 1 }
    }

    @Test
    fun `messages queue - the second shows once the first is closed with OK`() {
        queue = listOf(networkError, timeoutError)

        compose.onNodeWithText(NETWORK_AR).assertExists()
        compose.onNodeWithText(TIMEOUT_AR).assertDoesNotExist()

        compose.onNodeWithTag(SEERO_ERROR_SHEET_OK_TAG).performClick()

        compose.waitUntil { compose.countNodesWithText(TIMEOUT_AR) == 1 }
        compose.onNodeWithText(NETWORK_AR).assertDoesNotExist()
        assertEquals(1, dismissed)
    }

    @Test
    fun `messages queue - the second shows once the first is closed with Back`() {
        queue = listOf(networkError, timeoutError)
        compose.waitUntil { compose.countNodesWithText(NETWORK_AR) == 1 }

        Espresso.pressBack()

        compose.waitUntil { dismissed == 1 }
        compose.assertShownAlone(TIMEOUT_AR)
    }

    @Test
    fun `messages queue - the second shows once the first is swiped away`() {
        queue = listOf(networkError, timeoutError)
        compose.waitUntil { compose.countNodesWithText(NETWORK_AR) == 1 }

        compose.onNodeWithTag(SEERO_ERROR_SHEET_TAG).performTouchInput { swipeDown() }

        compose.waitUntil { dismissed == 1 }
        compose.assertShownAlone(TIMEOUT_AR)
    }

    @Test
    fun `the sheet stays until it is closed - it never times out`() {
        compose.mainClock.autoAdvance = false
        queue = listOf(networkError)
        compose.advanceShortly()
        compose.mainClock.advanceTimeBy(LONG_AFTER_A_SNACKBAR_MS)
        compose.waitForIdle()

        compose.onNodeWithText(NETWORK_AR).assertExists()
        assertEquals(0, dismissed)
    }

    @Test
    fun `the sheet announces its title and OK is a button`() {
        queue = listOf(networkError)

        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, OFFLINE_TITLE_AR)).assertExists()
        compose.onNodeWithTag(SEERO_ERROR_SHEET_OK_TAG).assertHasClickAction()
    }

    @Test
    fun `a host that is not showing keeps the message back without dropping it`() {
        showing = false
        queue = listOf(networkError)
        compose.waitForIdle()
        compose.onNodeWithText(NETWORK_AR).assertDoesNotExist()

        showing = true

        compose.waitUntil { compose.countNodesWithText(NETWORK_AR) == 1 }
        assertEquals(0, dismissed)
    }

    @Test
    fun `a language switch keeps the message on screen, now in the new language`() {
        compose.mainClock.autoAdvance = false
        queue = listOf(networkError)
        compose.advanceShortly()
        compose.onNodeWithText(NETWORK_AR).assertExists()

        language = AppLanguage.ENGLISH
        compose.advanceShortly()

        compose.onNodeWithText(NETWORK_EN).assertExists()
        compose.onNodeWithText(NETWORK_AR).assertDoesNotExist()
        assertEquals(0, dismissed, "a torn-down host must not acknowledge the message")
    }

    @Test
    fun `a host rebuilt after being torn down (Activity recreation) shows the message again`() {
        compose.mainClock.autoAdvance = false
        queue = listOf(networkError)
        compose.advanceShortly()
        compose.onNodeWithText(NETWORK_AR).assertExists()

        hostMounted = false
        compose.advanceShortly()
        compose.onNodeWithText(NETWORK_AR).assertDoesNotExist()

        hostMounted = true
        compose.advanceShortly()

        compose.onNodeWithText(NETWORK_AR).assertExists()
        assertEquals(0, dismissed)
    }

    private companion object {
        val networkError =
            SeeroErrorMessage(id = 1, text = ErrorText(Res.string.error_offline_title, Res.string.error_network, offline = true))
        val timeoutError = SeeroErrorMessage(id = 2, text = ErrorText(Res.string.error_title_timeout, Res.string.error_timeout))
        const val OFFLINE_TITLE_AR = "مفيش نت"
        const val NETWORK_AR = "لا يوجد اتصال. تحقق من الإنترنت وحاول مرة أخرى."
        const val NETWORK_EN = "No connection. Check your internet and try again."
        const val TIMEOUT_AR = "استغرق الأمر وقتًا طويلًا. حاول مرة أخرى."
    }
}

/** Long enough for the sheet to open. */
private const val SHORTLY_MS = 500L

/** Well past the 4 s the snackbar used to stay for. */
private const val LONG_AFTER_A_SNACKBAR_MS = 10_000L

/** Recompose on the state change first, then run frames: the sheet's window and its animation need both. */
private fun ComposeContentTestRule.advanceShortly() {
    waitForIdle()
    mainClock.advanceTimeBy(SHORTLY_MS)
    waitForIdle()
}

private fun ComposeContentTestRule.countNodesWithText(text: String): Int = onAllNodes(hasText(text)).fetchSemanticsNodes().size

/**
 * [text] is on screen and the sheet holding it is open (OK is shown and clickable): a hidden sheet keeps its nodes, so
 * the text alone does not prove the person can see it.
 */
private fun ComposeContentTestRule.assertShownAlone(text: String) {
    waitUntil { countNodesWithText(text) == 1 }
    mainClock.advanceTimeBy(SHORTLY_MS)
    waitForIdle()
    onNodeWithTag(SEERO_ERROR_SHEET_OK_TAG).assertIsDisplayed()
}
