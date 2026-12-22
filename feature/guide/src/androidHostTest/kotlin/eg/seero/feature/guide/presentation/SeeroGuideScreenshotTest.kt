package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.error.SeeroErrorSheetContent
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.guide.data.FakeGuideRepository
import eg.seero.feature.guide.data.SAMPLE_IBAN
import eg.seero.feature.guide.data.sampleApplication
import eg.seero.feature.guide.data.sampleEarnings
import eg.seero.feature.guide.data.samplePayout
import eg.seero.feature.guide.model.GuideEarningsDto
import eg.seero.feature.guide.model.PayoutMethod
import eg.seero.feature.guide.model.SeeroGuideStatus
import eg.seero.feature.guide.presentation.components.PAYOUT_DETAILS_TAG
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * MGP-M1 × {ar, en}: the guide page's Seero guide card {not applied, approved}; the application {loading, new, the
 * errors after Send, rejected, approved}; the payout page {none yet: the form, on file: masked}; the earnings {loading,
 * loaded, nothing yet}; the "add payout details" sheet; and the taps the guide page hands on.
 *
 * Record: `./gradlew :feature:guide:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class SeeroGuideScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    // ---------- The guide page's card ----------

    @Test fun guideApprovedArabic() = guide(AppLanguage.ARABIC, SeeroGuideStatus.APPROVED)

    @Test fun guideApprovedEnglish() = guide(AppLanguage.ENGLISH, SeeroGuideStatus.APPROVED)

    @Test
    fun theGuidePageOpensTheApplicationEarningsAndPayout() {
        val taps = mutableListOf<String>()
        compose.setContent {
            Themed(AppLanguage.ENGLISH) {
                GuideContent(
                    GuideUiState(loading = false, profile = FakeGuideRepository.profile()),
                    GuideActions(onApply = { taps += "apply" }, onEarnings = { taps += "earnings" }, onPayout = { taps += "payout" }),
                )
            }
        }
        compose.onNodeWithTag(SEERO_CARD_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(EARNINGS_ROW_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(PAYOUT_ROW_TAG).performScrollTo().performClick()
        assertEquals(listOf("apply", "earnings", "payout"), taps)
    }

    // ---------- The application ----------

    @Test fun applyLoadingArabic() = apply("guide_apply_loading", AppLanguage.ARABIC, GuideApplyUiState())

    @Test fun applyLoadingEnglish() = apply("guide_apply_loading", AppLanguage.ENGLISH, GuideApplyUiState())

    @Test fun applyNewArabic() = apply("guide_apply_new", AppLanguage.ARABIC, newForm(arabic = true))

    @Test fun applyNewEnglish() = apply("guide_apply_new", AppLanguage.ENGLISH, newForm(arabic = false))

    /** Send with nothing filled in: every field says what it needs. */
    @Test fun applyErrorsArabic() = apply("guide_apply_errors", AppLanguage.ARABIC, errors())

    @Test fun applyErrorsEnglish() = apply("guide_apply_errors", AppLanguage.ENGLISH, errors())

    @Test fun applyRejectedArabic() = apply("guide_apply_rejected", AppLanguage.ARABIC, rejected(arabic = true))

    @Test fun applyRejectedEnglish() = apply("guide_apply_rejected", AppLanguage.ENGLISH, rejected(arabic = false))

    @Test fun applyApprovedArabic() = apply("guide_apply_approved", AppLanguage.ARABIC, approved())

    @Test fun applyApprovedEnglish() = apply("guide_apply_approved", AppLanguage.ENGLISH, approved())

    // ---------- The payout page ----------

    @Test fun payoutNoneArabic() = payout("guide_payout_none", AppLanguage.ARABIC, payoutNone())

    @Test fun payoutNoneEnglish() = payout("guide_payout_none", AppLanguage.ENGLISH, payoutNone())

    @Test fun payoutCurrentArabic() =
        payout("guide_payout_current", AppLanguage.ARABIC, GuidePayoutUiState(loading = false, current = samplePayout()))

    @Test fun payoutCurrentEnglish() =
        payout("guide_payout_current", AppLanguage.ENGLISH, GuidePayoutUiState(loading = false, current = samplePayout()))

    // ---------- The earnings ----------

    @Test fun earningsLoadingArabic() = earnings("guide_earnings_loading", AppLanguage.ARABIC, GuideEarningsUiState())

    @Test fun earningsLoadingEnglish() = earnings("guide_earnings_loading", AppLanguage.ENGLISH, GuideEarningsUiState())

    @Test fun earningsArabic() = earnings("guide_earnings", AppLanguage.ARABIC, loadedEarnings(arabic = true))

    @Test fun earningsEnglish() = earnings("guide_earnings", AppLanguage.ENGLISH, loadedEarnings(arabic = false))

    @Test fun earningsEmptyArabic() = earnings("guide_earnings_empty", AppLanguage.ARABIC, emptyEarnings())

    @Test fun earningsEmptyEnglish() = earnings("guide_earnings_empty", AppLanguage.ENGLISH, emptyEarnings())

    // ---------- ERR-M1: a refused application (the dev incident: VALIDATION_FAILED naming no field) ----------

    @Test fun applyRefusedPayoutArabic() =
        apply("guide_apply_refused_payout", AppLanguage.ARABIC, refusedPayout(arabic = true), PAYOUT_DETAILS_TAG)

    @Test fun applyRefusedPayoutEnglish() =
        apply("guide_apply_refused_payout", AppLanguage.ENGLISH, refusedPayout(arabic = false), PAYOUT_DETAILS_TAG)

    @Test fun applyRefusedSheetArabic() = applySheet("guide_apply_refused_sheet", AppLanguage.ARABIC, SeeroThemeName.LakeBurullus)

    @Test fun applyRefusedSheetEnglish() = applySheet("guide_apply_refused_sheet", AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus)

    @Test fun applyRefusedSheetDarkArabic() = applySheet("guide_apply_refused_sheet_dark", AppLanguage.ARABIC, SeeroThemeName.Dark)

    @Test fun applyRefusedSheetDarkEnglish() = applySheet("guide_apply_refused_sheet_dark", AppLanguage.ENGLISH, SeeroThemeName.Dark)

    /** Approved while the guide was sending: good news in the same sheet, with the check, not the red disc. */
    @Test fun applyApprovedMeanwhileSheetArabic() =
        applySheet("guide_apply_approved_meanwhile_sheet", AppLanguage.ARABIC, SeeroThemeName.LakeBurullus, ApplyProblem.ApprovedMeanwhile)

    @Test fun applyApprovedMeanwhileSheetEnglish() =
        applySheet("guide_apply_approved_meanwhile_sheet", AppLanguage.ENGLISH, SeeroThemeName.LakeBurullus, ApplyProblem.ApprovedMeanwhile)

    @Test fun applyApprovedMeanwhileSheetDarkArabic() =
        applySheet("guide_apply_approved_meanwhile_sheet_dark", AppLanguage.ARABIC, SeeroThemeName.Dark, ApplyProblem.ApprovedMeanwhile)

    @Test fun applyApprovedMeanwhileSheetDarkEnglish() =
        applySheet("guide_apply_approved_meanwhile_sheet_dark", AppLanguage.ENGLISH, SeeroThemeName.Dark, ApplyProblem.ApprovedMeanwhile)

    // ---------- The sheet when accepting needs payout details ----------

    @Test fun payoutNeededSheetArabic() = payoutNeededSheet(AppLanguage.ARABIC)

    @Test fun payoutNeededSheetEnglish() = payoutNeededSheet(AppLanguage.ENGLISH)

    // ---------- Plumbing ----------

    private fun newForm(arabic: Boolean) =
        GuideApplyUiState(
            loading = false,
            languages = listOf("ar", "en"),
            years = "6",
            experience = if (arabic) "رحلات يوم للفيوم ووادي الريان، بالعربي والإنجليزي." else "Day trips to Fayoum and Wadi El Rayan.",
            regions = if (arabic) listOf("الفيوم", "القاهرة") else listOf("Fayoum", "Cairo"),
            payout = PayoutForm(method = PayoutMethod.IBAN, holder = if (arabic) "منة الله حسن" else "Menna Hassan"),
        )

    private fun errors() = GuideApplyUiState(loading = false, languages = listOf("ar"), checked = true)

    /** Sent, refused, the sheet closed: the payout details marked, scrolled into view by the focus on the device. */
    private fun refusedPayout(arabic: Boolean) =
        newForm(
            arabic,
        ).copy(checked = true, refused = setOf(ApplyField.Details), payout = newForm(arabic).payout.copy(details = SAMPLE_IBAN))

    private fun applySheet(
        prefix: String,
        language: AppLanguage,
        theme: SeeroThemeName,
        problem: ApplyProblem = ApplyProblem.Invalid(listOf(ApplyField.Details)),
    ) {
        val state = refusedPayout(arabic = language == AppLanguage.ARABIC).copy(problem = problem)
        compose.setContent {
            Themed(language, theme) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                    applyProblemSheet(state, onDismiss = {})?.let { SeeroErrorSheetContent(it) }
                }
            }
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun rejected(arabic: Boolean) =
        newForm(arabic).copy(
            application =
                sampleApplication(
                    status = SeeroGuideStatus.REJECTED,
                    rejectReason = if (arabic) "ابعت صورة كارنيه الإرشاد." else "Please add a photo of your guiding licence.",
                ),
        )

    private fun approved() =
        GuideApplyUiState(loading = false, languages = listOf("ar", "en"), application = sampleApplication(SeeroGuideStatus.APPROVED))

    private fun payoutNone() = GuidePayoutUiState(loading = false, editing = true)

    private fun loadedEarnings(arabic: Boolean): GuideEarningsUiState {
        val base = sampleEarnings()
        if (!arabic) return GuideEarningsUiState(loading = false, earnings = base)
        val titles = listOf("ليلة في وادي الريان", "البرلس مع الفجر")
        return GuideEarningsUiState(
            loading = false,
            earnings = base.copy(fees = base.fees.mapIndexed { i, fee -> fee.copy(tripTitle = titles[i]) }),
        )
    }

    private fun emptyEarnings(): GuideEarningsUiState {
        val none = sampleEarnings(fees = emptyList(), payouts = emptyList())
        val zero = none.paid.copy(amount = 0, amountPiastres = 0)
        return GuideEarningsUiState(loading = false, earnings = GuideEarningsDto(zero, zero, zero))
    }

    private fun guide(
        language: AppLanguage,
        status: String,
    ) {
        val profile = FakeGuideRepository.profile().copy(seeroStatus = status)
        compose.setContent { Themed(language) { GuideContent(GuideUiState(loading = false, profile = profile), GuideActions()) } }
        compose.captureScreenshot("guide_seero_${status.lowercase()}_${language.tag}")
    }

    private fun apply(
        prefix: String,
        language: AppLanguage,
        state: GuideApplyUiState,
        scrollTo: String? = null,
    ) {
        compose.setContent { Themed(language) { GuideApplyContent(state, GuideApplyActions()) } }
        scrollTo?.let { compose.onNodeWithTag(it).performScrollTo() }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun payout(
        prefix: String,
        language: AppLanguage,
        state: GuidePayoutUiState,
    ) {
        compose.setContent { Themed(language) { GuidePayoutContent(state, GuidePayoutActions()) } }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun earnings(
        prefix: String,
        language: AppLanguage,
        state: GuideEarningsUiState,
    ) {
        compose.setContent { Themed(language) { GuideEarningsContent(state) } }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun payoutNeededSheet(language: AppLanguage) {
        compose.setContent {
            Themed(language) { SeeroBottomSheetContent(payoutNeededSheetProps(onAdd = {}, onDismiss = {})) { PayoutNeededSheetBody() } }
        }
        compose.captureScreenshot("guide_payout_needed_sheet_${language.tag}")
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
