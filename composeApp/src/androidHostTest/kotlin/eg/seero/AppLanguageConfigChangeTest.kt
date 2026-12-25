package eg.seero

import android.content.res.Configuration
import android.content.res.Resources
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.booking_total
import eg.seero.core.localization.generated.resources.trips_title
import org.jetbrains.compose.resources.stringResource
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertSame

/**
 * PX-M1: the app language survives a configuration change the activity handles itself. The phone is English, the app
 * Arabic, and light/dark flips while the app is open.
 *
 * The change goes through Android's own code, not a stand-in: `ActivityThread`'s `ConfigurationController` (in
 * Robolectric's real framework jar), which is what puts the JVM default locale back to the application's resources'
 * locale. The activity's own configuration is left as it is, as on a phone where AppCompat pins the night mode (Profile →
 * Appearance: Light or Dark): Compose then has nothing to recompose for, so nothing in a composition can repair it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi", application = AppLanguageConfigChangeTest.TestApplication::class)
class AppLanguageConfigChangeTest {
    /** [EgApplication][SeeroApplication]'s base without its Koin start. */
    class TestApplication : SeeroApplication()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var deviceLocale: Locale
    private lateinit var nav: NavHostController
    private var sequence = 0

    @Before
    fun rememberDeviceLocale() {
        deviceLocale = Locale.getDefault()
    }

    @After
    fun restoreDeviceLocale() {
        Locale.setDefault(deviceLocale)
    }

    @Test
    fun `a screen opened after a light - dark switch is still in the app language`() {
        setContent(AppLanguage.ARABIC)
        compose.onNodeWithText("الرحلات").assertExists()
        val activity = compose.activity

        switchNightMode(Configuration.UI_MODE_NIGHT_YES)
        switchNightMode(Configuration.UI_MODE_NIGHT_NO)
        compose.runOnUiThread { nav.navigate(DETAIL) }
        compose.waitForIdle()

        compose.onNodeWithText("الإجمالي").assertExists()
        assertEquals("ar-u-nu-latn", Locale.getDefault().toLanguageTag())
        assertSame(activity, compose.activity, "the activity was not recreated")
        assertEquals(LIST, nav.previousBackStackEntry?.destination?.route, "the back stack is the one from before the switch")
    }

    /** The activity hears of the change too (Appearance: System), but the process's update comes after its recomposition. */
    @Test
    fun `an update after the activity has recomposed keeps the app language`() {
        setContent(AppLanguage.ARABIC)
        compose.runOnUiThread {
            val view = compose.activity.window.decorView
            view.dispatchConfigurationChanged(Configuration(view.resources.configuration).apply { night(Configuration.UI_MODE_NIGHT_YES) })
        }
        compose.waitForIdle()

        switchNightMode(Configuration.UI_MODE_NIGHT_YES)
        compose.runOnUiThread { nav.navigate(DETAIL) }
        compose.waitForIdle()

        compose.onNodeWithText("الإجمالي").assertExists()
    }

    @Test
    fun `a language switch is what later changes keep`() {
        var language by mutableStateOf(AppLanguage.ARABIC)
        setContent { language }
        switchNightMode(Configuration.UI_MODE_NIGHT_YES)

        compose.runOnUiThread { language = AppLanguage.ENGLISH }
        compose.waitForIdle()
        switchNightMode(Configuration.UI_MODE_NIGHT_NO)

        compose.onNodeWithText("Trips").assertExists()
        assertEquals("en-u-nu-latn", Locale.getDefault().toLanguageTag())
    }

    /**
     * Android also resets the default without telling anyone: a configuration that differs only in its sequence number
     * reaches no `onConfigurationChanged` at all.
     */
    @Test
    fun `a configuration update nobody is told about keeps the app language`() {
        setContent(AppLanguage.ARABIC)
        // The process's first configuration is always news to its components; the app language is applied after it.
        applyProcessConfiguration {}
        compose.runOnUiThread { Locale.setDefault(Locale.forLanguageTag("ar-u-nu-latn")) }

        applyProcessConfiguration {}

        assertEquals("ar-u-nu-latn", Locale.getDefault().toLanguageTag())
    }

    @Test
    fun `the other changes still reach the application's resources`() {
        setContent(AppLanguage.ARABIC)

        switchNightMode(Configuration.UI_MODE_NIGHT_YES)

        val seen = RuntimeEnvironment.getApplication().resources.configuration
        assertEquals(Configuration.UI_MODE_NIGHT_YES, seen.uiMode and Configuration.UI_MODE_NIGHT_MASK)
    }

    private fun setContent(language: AppLanguage) = setContent { language }

    private fun setContent(language: () -> AppLanguage) {
        compose.setContent {
            ProvideAppLanguage(language()) {
                nav = rememberNavController()
                NavHost(nav, startDestination = LIST) {
                    composable(LIST) { Column { Text(stringResource(Res.string.trips_title)) } }
                    composable(DETAIL) { Text(stringResource(Res.string.booking_total)) }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun switchNightMode(night: Int) = applyProcessConfiguration { night(night) }

    private fun Configuration.night(night: Int) {
        uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
    }

    /** What the system server sends the process: the phone's configuration (its own language), changed, one newer. */
    private fun applyProcessConfiguration(change: Configuration.() -> Unit) {
        compose.runOnUiThread {
            val thread = RuntimeEnvironment.getActivityThread()
            val controller =
                thread.javaClass
                    .getDeclaredField("mConfigurationController")
                    .apply { isAccessible = true }
                    .get(thread)
            // The system's own resources: always the phone's configuration, never the app language's.
            val next = Configuration(Resources.getSystem().configuration).apply(change)
            Configuration::class.java.getField("seq").setInt(next, ++sequence)
            controller.javaClass
                .getDeclaredMethod("handleConfigurationChanged", Configuration::class.java)
                .apply { isAccessible = true }
                .invoke(controller, next)
        }
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private companion object {
        const val LIST = "list"
        const val DETAIL = "detail"
    }
}
