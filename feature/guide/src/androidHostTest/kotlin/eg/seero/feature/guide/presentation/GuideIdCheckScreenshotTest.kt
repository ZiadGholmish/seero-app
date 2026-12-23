package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.error.SeeroErrorSheetContent
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.guide.data.sampleApplication
import eg.seero.feature.guide.data.sampleIdCheck
import eg.seero.feature.guide.model.GuideIdCheckStatus
import eg.seero.feature.guide.model.PayoutMethod
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * MGV-M1 × {ar, en}: the ID page {loading, nothing sent (light and dark), refused with staff's reason, verified, not
 * applied yet, no camera}; its error sheets {a photo the server could not read (light and dark), verified meanwhile}; and
 * the application page's ID card. Plus the taps each part hands on.
 *
 * Record: `./gradlew :feature:guide:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h1400dp-xhdpi")
class GuideIdCheckScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Test fun loadingArabic() = page("guide_id_loading", AppLanguage.ARABIC, GuideIdCheckUiState())

    @Test fun loadingEnglish() = page("guide_id_loading", AppLanguage.ENGLISH, GuideIdCheckUiState())

    @Test fun newArabic() = page("guide_id_new", AppLanguage.ARABIC, loaded(GuideIdCheckStatus.NOT_SUBMITTED))

    @Test fun newEnglish() = page("guide_id_new", AppLanguage.ENGLISH, loaded(GuideIdCheckStatus.NOT_SUBMITTED))

    @Test fun newDarkArabic() = page("guide_id_new_dark", AppLanguage.ARABIC, loaded(GuideIdCheckStatus.NOT_SUBMITTED), SeeroThemeName.Dark)

    @Test fun newDarkEnglish() =
        page(
            "guide_id_new_dark",
            AppLanguage.ENGLISH,
            loaded(GuideIdCheckStatus.NOT_SUBMITTED),
            SeeroThemeName.Dark,
        )

    @Test fun rejectedArabic() = page("guide_id_rejected", AppLanguage.ARABIC, rejected(arabic = true))

    @Test fun rejectedEnglish() = page("guide_id_rejected", AppLanguage.ENGLISH, rejected(arabic = false))

    @Test fun verifiedArabic() = page("guide_id_verified", AppLanguage.ARABIC, loaded(GuideIdCheckStatus.VERIFIED))

    @Test fun verifiedEnglish() = page("guide_id_verified", AppLanguage.ENGLISH, loaded(GuideIdCheckStatus.VERIFIED))

    @Test fun notAppliedArabic() = page("guide_id_not_applied", AppLanguage.ARABIC, GuideIdCheckUiState(loading = false, notApplied = true))

    @Test fun notAppliedEnglish() =
        page(
            "guide_id_not_applied",
            AppLanguage.ENGLISH,
            GuideIdCheckUiState(loading = false, notApplied = true),
        )

    /** An iOS simulator, a camera-less tablet: the library only. */
    @Test fun noCameraEnglish() = page("guide_id_no_camera", AppLanguage.ENGLISH, loaded(GuideIdCheckStatus.NOT_SUBMITTED), camera = false)

    @Test fun unreadableSheetArabic() = sheet("guide_id_unreadable_sheet", AppLanguage.ARABIC, IdProblem.Unreadable)

    @Test fun unreadableSheetEnglish() = sheet("guide_id_unreadable_sheet", AppLanguage.ENGLISH, IdProblem.Unreadable)

    @Test fun unreadableSheetDarkArabic() =
        sheet(
            "guide_id_unreadable_sheet_dark",
            AppLanguage.ARABIC,
            IdProblem.Unreadable,
            SeeroThemeName.Dark,
        )

    @Test fun unreadableSheetDarkEnglish() =
        sheet("guide_id_unreadable_sheet_dark", AppLanguage.ENGLISH, IdProblem.Unreadable, SeeroThemeName.Dark)

    @Test fun verifiedMeanwhileSheetArabic() = sheet("guide_id_verified_meanwhile_sheet", AppLanguage.ARABIC, IdProblem.VerifiedMeanwhile)

    @Test fun verifiedMeanwhileSheetEnglish() = sheet("guide_id_verified_meanwhile_sheet", AppLanguage.ENGLISH, IdProblem.VerifiedMeanwhile)

    @Test fun applyIdCardArabic() = applyWithCard(AppLanguage.ARABIC)

    @Test fun applyIdCardEnglish() = applyWithCard(AppLanguage.ENGLISH)

    @Test
    fun theSlotsHandOnTheirPartAndSendWaitsForAllThree() {
        val taken = mutableListOf<IdSlot>()
        val chosen = mutableListOf<IdSlot>()
        compose.setContent {
            Themed(AppLanguage.ENGLISH) {
                GuideIdCheckContent(
                    loaded(GuideIdCheckStatus.NOT_SUBMITTED),
                    GuideIdCheckActions(onTake = { taken += it }, onChoose = { chosen += it }),
                )
            }
        }
        compose.onNodeWithTag(idTakeTag(IdSlot.Selfie)).performClick()
        compose.onNodeWithTag(idChooseTag(IdSlot.Back)).performClick()
        compose.onNodeWithTag(ID_SEND_TAG).assertIsNotEnabled()
        assertEquals(listOf(IdSlot.Selfie), taken)
        assertEquals(listOf(IdSlot.Back), chosen)
    }

    @Test
    fun theApplicationCardOpensTheIdPage() {
        var opened = 0
        compose.setContent {
            Themed(AppLanguage.ENGLISH) { GuideApplyContent(withCard(arabic = false), GuideApplyActions(onIdCheck = { opened++ })) }
        }
        compose.onNodeWithTag(APPLY_ID_CHECK_TAG).performClick()
        assertEquals(1, opened)
    }

    // ---------- Plumbing ----------

    private fun loaded(status: String) = GuideIdCheckUiState(loading = false, check = sampleIdCheck(status))

    private fun rejected(arabic: Boolean) =
        GuideIdCheckUiState(
            loading = false,
            check =
                sampleIdCheck(
                    GuideIdCheckStatus.REJECTED,
                    rejectReason = if (arabic) "صورة ضهر البطاقة مش واضحة." else "The back of the card is blurred.",
                ),
        )

    private fun withCard(arabic: Boolean) =
        GuideApplyUiState(
            loading = false,
            languages = listOf("ar", "en"),
            years = "6",
            experience = if (arabic) "رحلات يوم للفيوم ووادي الريان." else "Day trips to Fayoum and Wadi El Rayan.",
            regions = if (arabic) listOf("الفيوم") else listOf("Fayoum"),
            payout = PayoutForm(method = PayoutMethod.IBAN, holder = if (arabic) "منة الله حسن" else "Menna Hassan"),
            application = sampleApplication(),
            idCheck = sampleIdCheck(GuideIdCheckStatus.NOT_SUBMITTED),
        )

    private fun page(
        prefix: String,
        language: AppLanguage,
        state: GuideIdCheckUiState,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        camera: Boolean = true,
    ) {
        compose.setContent { Themed(language, theme) { GuideIdCheckContent(state, GuideIdCheckActions(), cameraAvailable = camera) } }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun sheet(
        prefix: String,
        language: AppLanguage,
        problem: IdProblem,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        compose.setContent {
            Themed(language, theme) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                    idProblemSheet(problem, onDismiss = {})?.let { SeeroErrorSheetContent(it) }
                }
            }
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun applyWithCard(language: AppLanguage) {
        compose.setContent { Themed(language) { GuideApplyContent(withCard(language == AppLanguage.ARABIC), GuideApplyActions()) } }
        compose.captureScreenshot("guide_apply_id_card_${language.tag}")
    }

    @Composable
    private fun Themed(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        content: @Composable () -> Unit,
    ) {
        ProvideAppLanguage(language) {
            SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                CompositionLocalProvider(
                    LocalContentColor provides
                        if (theme == SeeroThemeName.Dark) MaterialTheme.colorScheme.onBackground else LocalContentColor.current,
                ) { content() }
            }
        }
    }
}
