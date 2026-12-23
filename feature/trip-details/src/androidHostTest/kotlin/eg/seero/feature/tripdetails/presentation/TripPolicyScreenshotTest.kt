package eg.seero.feature.tripdetails.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.tripdetails.model.PolicyDto
import eg.seero.feature.tripdetails.presentation.components.PolicyNote
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * MS-M1 × {ar, en}: the trip page's small print with the free-cancellation window staff set in the console, at 0 days
 * ("no free cancellation"), 1, 3 (Arabic's 3–10 form) and 5, plus an older server's 30 hours (not whole days). The
 * policy comes as the server sends it (days and the matching hours), so the shots also prove days win.
 *
 * Record: `./gradlew :feature:trip-details:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h120dp-xhdpi")
class TripPolicyScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    // ProvideAppLanguage sets the process locale; the next test class must not inherit it.
    private val deviceLocale: Locale = Locale.getDefault()

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    @Test
    fun noneArabic() = shoot(AppLanguage.ARABIC, days = 0)

    @Test
    fun noneEnglish() = shoot(AppLanguage.ENGLISH, days = 0)

    @Test
    fun oneDayArabic() = shoot(AppLanguage.ARABIC, days = 1)

    @Test
    fun oneDayEnglish() = shoot(AppLanguage.ENGLISH, days = 1)

    @Test
    fun threeDaysArabic() = shoot(AppLanguage.ARABIC, days = 3)

    @Test
    fun threeDaysEnglish() = shoot(AppLanguage.ENGLISH, days = 3)

    @Test
    fun fiveDaysArabic() = shoot(AppLanguage.ARABIC, days = 5)

    @Test
    fun fiveDaysEnglish() = shoot(AppLanguage.ENGLISH, days = 5)

    @Test
    fun oddHoursArabic() = shoot(AppLanguage.ARABIC, "trip_policy_hours_$ODD_HOURS", PolicyDto(freeCancellationHours = ODD_HOURS))

    @Test
    fun oddHoursEnglish() = shoot(AppLanguage.ENGLISH, "trip_policy_hours_$ODD_HOURS", PolicyDto(freeCancellationHours = ODD_HOURS))

    private fun shoot(
        language: AppLanguage,
        days: Int,
    ) = shoot(
        language,
        "trip_policy_days_$days",
        PolicyDto(freeCancellationHours = days * HOURS_PER_DAY, freeCancellationDays = days, maxPartySize = MAX_PARTY),
    )

    private fun shoot(
        language: AppLanguage,
        prefix: String,
        policy: PolicyDto,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        // The page's gutter, as the availability band lays the note out.
                        PolicyNote(policy, Modifier.padding(SeeroSpacing.gutter))
                    }
                }
            }
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private companion object {
        const val HOURS_PER_DAY = 24
        const val MAX_PARTY = 6
        const val ODD_HOURS = 30
    }
}
