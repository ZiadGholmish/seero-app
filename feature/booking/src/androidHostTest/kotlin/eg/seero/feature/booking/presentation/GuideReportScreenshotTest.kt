package eg.seero.feature.booking.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.model.BookingGuideDto
import eg.seero.feature.booking.model.GuideReportReason
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * MGV-M1 × {ar, en}: a past booking's details with "Report <guide>" for one guide and the line for one already reported,
 * the same offline (the entry disabled, saying why), and the "Report <guide>" sheet {a reason picked with a note (light
 * and dark), the server's "still looking into your earlier report"}.
 *
 * Record: `./gradlew :feature:booking:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1600dp-xhdpi")
class GuideReportScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun detailsArabic() = shootDetails(AppLanguage.ARABIC, "ticket_guide_report")

    @Test fun detailsEnglish() = shootDetails(AppLanguage.ENGLISH, "ticket_guide_report")

    @Test fun offlineArabic() = shootDetails(AppLanguage.ARABIC, "ticket_guide_report_offline", online = false)

    @Test fun offlineEnglish() = shootDetails(AppLanguage.ENGLISH, "ticket_guide_report_offline", online = false)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetArabic() = shootSheet(AppLanguage.ARABIC, "guide_report_sheet")

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetEnglish() = shootSheet(AppLanguage.ENGLISH, "guide_report_sheet")

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetDarkArabic() = shootSheet(AppLanguage.ARABIC, "guide_report_sheet_dark", theme = SeeroThemeName.Dark)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetDarkEnglish() = shootSheet(AppLanguage.ENGLISH, "guide_report_sheet_dark", theme = SeeroThemeName.Dark)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetOpenArabic() = shootSheet(AppLanguage.ARABIC, "guide_report_sheet_open", problem = GuideReportProblem.AlreadyOpen)

    @Config(qualifiers = "en-w360dp-h800dp-xhdpi")
    @Test
    fun sheetOpenEnglish() = shootSheet(AppLanguage.ENGLISH, "guide_report_sheet_open", problem = GuideReportProblem.AlreadyOpen)

    private fun guides(arabic: Boolean) =
        listOf(
            BookingGuideDto(id = "g1", name = if (arabic) "منة حسن" else "Menna Hassan"),
            BookingGuideDto(id = "g2", name = if (arabic) "عمر نبيل" else "Omar Nabil", reported = true),
        )

    private fun shootDetails(
        language: AppLanguage,
        golden: String,
        online: Boolean = true,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val booking =
            BookingFixtures.heldBooking(
                status = "COMPLETED",
                title = if (arabic) "الفجر على بحيرة البرلس" else "Dawn on Lake Burullus",
                dayLabel = if (arabic) "السبت 10 أكتوبر" else "Sat 10 Oct",
                method = "card",
                host = BookingFixtures.host(if (arabic) "أشرف البحر" else "Ashraf El Bahr"),
            )
        val repository =
            FakeBookingRepository(
                bookingByRef = { AppResult.Success(booking) },
                bookingGuides = { AppResult.Success(guides(arabic)) },
            )
        val viewModel = BookingConfirmedViewModel(REF, repository, connectivity = FakeConnectivity(online = online))
        setThemed(language) {
            BookingConfirmedScreen(ref = REF, actions = TicketCallbacks(), entry = TicketEntry.Details, viewModel = viewModel)
        }
        // A completed ticket has no celebration to wait for (captureScreenshot waits for any animation still loading).
        compose.waitForIdle()
        compose.onNodeWithTag(guideReportedTag("g2")).assertExists()
        if (!online) compose.onNodeWithTag(guideReportTag("g1")).assertIsNotEnabled()
        compose.captureScreenshot("${golden}_${language.tag}")
    }

    private fun shootSheet(
        language: AppLanguage,
        golden: String,
        problem: GuideReportProblem? = null,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        val arabic = language == AppLanguage.ARABIC
        val sheet =
            GuideReportSheet(
                guide = guides(arabic).first(),
                reason = GuideReportReason.LATE,
                note = if (arabic) "وصل بعد ميعاد الأتوبيس بساعة." else "Came an hour after the bus left.",
                problem = problem,
            )
        setThemed(language, Alignment.BottomCenter, theme) { GuideReportSheetContent(sheet) }
        compose.captureScreenshot("${golden}_${language.tag}")
    }

    private fun setThemed(
        language: AppLanguage,
        alignment: Alignment = Alignment.TopStart,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        content: @Composable () -> Unit,
    ) {
        val arabic = language == AppLanguage.ARABIC
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (arabic) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = theme,
                    reducedMotion = true,
                ) {
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = alignment) {
                            content()
                        }
                    }
                }
            }
        }
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
    }
}
