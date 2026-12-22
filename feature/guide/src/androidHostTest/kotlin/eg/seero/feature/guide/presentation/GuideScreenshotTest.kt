package eg.seero.feature.guide.presentation

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureFullScreen
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.guide.model.GuideProfileDto
import eg.seero.feature.guide.presentation.components.CalendarActions
import eg.seero.feature.guide.presentation.components.DAY_TAG_PREFIX
import eg.seero.feature.guide.presentation.components.LANGUAGE_TAG_PREFIX
import eg.seero.feature.guide.presentation.components.NEXT_MONTH_TAG
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * MG-M1: the guide page × {ar, en} × {loading, no profile yet, the profile, suspended} (the profile in dark too), the
 * form × {new, the errors after Save, editing}, and the days calendar (dark too), plus the taps the screens hand on.
 *
 * Record: `./gradlew :feature:guide:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class GuideScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    // ---------- The guide page ----------

    @Test
    fun loadingArabic() = guide("guide_loading", AppLanguage.ARABIC, GuideUiState())

    @Test
    fun loadingEnglish() = guide("guide_loading", AppLanguage.ENGLISH, GuideUiState())

    @Test
    fun introArabic() = guide("guide_intro", AppLanguage.ARABIC, GuideUiState(loading = false))

    @Test
    fun introEnglish() = guide("guide_intro", AppLanguage.ENGLISH, GuideUiState(loading = false))

    @Test
    fun profileArabic() = guide("guide_profile", AppLanguage.ARABIC, GuideUiState(loading = false, profile = profile(arabic = true)))

    @Test
    fun profileEnglish() = guide("guide_profile", AppLanguage.ENGLISH, GuideUiState(loading = false, profile = profile(arabic = false)))

    @Test
    fun profileDarkArabic() =
        guide(
            "guide_profile_dark",
            AppLanguage.ARABIC,
            GuideUiState(loading = false, profile = profile(arabic = true)),
            SeeroThemeName.Dark,
        )

    /** No photo, no bio, no days, and the photo uploading: the page's quiet edge. */
    @Test
    fun profileBareEnglish() =
        guide(
            "guide_profile_bare",
            AppLanguage.ENGLISH,
            GuideUiState(
                loading = false,
                photoBusy = true,
                profile = profile(arabic = false).copy(bio = null, unavailableDays = emptyList()),
            ),
        )

    @Test
    fun suspendedArabic() = guide("guide_suspended", AppLanguage.ARABIC, GuideUiState(loading = false, suspended = true))

    @Test
    fun suspendedEnglish() = guide("guide_suspended", AppLanguage.ENGLISH, GuideUiState(loading = false, suspended = true))

    @Test
    fun loadFailedArabic() =
        guide(
            "guide_load_failed",
            AppLanguage.ARABIC,
            GuideUiState(loading = false, loadError = AppError.Api("INTERNAL_ERROR", null, 500)),
        )

    @Test
    fun loadFailedEnglish() =
        guide(
            "guide_load_failed",
            AppLanguage.ENGLISH,
            GuideUiState(loading = false, loadError = AppError.Api("INTERNAL_ERROR", null, 500)),
        )

    // ---------- The form ----------

    @Test
    fun formNewArabic() = form("guide_form_new", AppLanguage.ARABIC, GuideFormUiState(name = "منة الله حسن"))

    @Test
    fun formNewEnglish() = form("guide_form_new", AppLanguage.ENGLISH, GuideFormUiState(name = "Menna Hassan"))

    /** Save pressed with the city, the languages and a good number missing; the server said no for the rest. */
    @Test
    fun formErrorsArabic() = form("guide_form_errors", AppLanguage.ARABIC, errors("منة"))

    @Test
    fun formErrorsEnglish() = form("guide_form_errors", AppLanguage.ENGLISH, errors("Menna"))

    /** The fields' own marks; a refused save is the error sheet's (ERR-M1), shot on its own below. */
    private fun errors(name: String) = GuideFormUiState(name = name, phone = "0101", checked = true)

    /** A host's sign-in tried to become a guide: the error sheet over the form. */
    @Test
    fun formNotAllowedArabic() = form("guide_form_not_allowed", AppLanguage.ARABIC, notAllowed("منة"), full = true)

    @Test
    fun formNotAllowedEnglish() = form("guide_form_not_allowed", AppLanguage.ENGLISH, notAllowed("Menna"), full = true)

    private fun notAllowed(name: String) =
        GuideFormUiState(
            name = name,
            phone = "01012345678",
            city = "Cairo",
            languages = listOf("ar"),
            problem = GuideFormProblem.NotAllowed,
        )

    @Test
    fun formLoadingEnglish() = form("guide_form_loading", AppLanguage.ENGLISH, GuideFormUiState(loading = true))

    @Test
    fun formOfflineArabic() = form("guide_form_offline", AppLanguage.ARABIC, GuideFormUiState(loadError = AppError.Network))

    @Test
    fun formEditArabic() = form("guide_form_edit", AppLanguage.ARABIC, editing(profile(arabic = true)))

    @Test
    fun formEditEnglish() = form("guide_form_edit", AppLanguage.ENGLISH, editing(profile(arabic = false)))

    private fun editing(profile: GuideProfileDto) =
        GuideFormUiState(
            editing = true,
            name = profile.name,
            phone = profile.phone,
            city = profile.city,
            languages = profile.languages,
            bio = profile.bio.orEmpty(),
        )

    // ---------- The days calendar ----------

    @Test
    fun daysArabic() = days("guide_days", AppLanguage.ARABIC, daysState())

    @Test
    fun daysEnglish() = days("guide_days", AppLanguage.ENGLISH, daysState())

    @Test
    fun daysDarkEnglish() = days("guide_days_dark", AppLanguage.ENGLISH, daysState(), SeeroThemeName.Dark)

    /** Nothing marked yet, saving refused. */
    @Test
    fun daysEmptyFailedArabic() =
        days(
            "guide_days_failed",
            AppLanguage.ARABIC,
            daysState(selected = emptySet()).copy(problem = GuideFormProblem.Failed(AppError.Network)),
        )

    private fun daysState(selected: Set<LocalDate> = setOf(LocalDate(2026, 12, 12), LocalDate(2026, 12, 13), LocalDate(2026, 12, 25))) =
        GuideDaysUiState(
            today = TODAY,
            lastDay = LocalDate(2027, 12, 9),
            month = LocalDate(2026, 12, 1),
            selected = selected,
        )

    @Test
    fun daysLoadingArabic() = days("guide_days_loading", AppLanguage.ARABIC, daysState().copy(loading = true))

    @Test
    fun daysLoadingEnglish() = days("guide_days_loading", AppLanguage.ENGLISH, daysState().copy(loading = true))

    @Test
    fun daysEmptyFailedEnglish() =
        days(
            "guide_days_failed",
            AppLanguage.ENGLISH,
            daysState(selected = emptySet()).copy(problem = GuideFormProblem.Failed(AppError.Network)),
        )

    // ---------- The rotate-code sheet (content only: a test cannot draw the sheet's window) ----------

    @Test
    fun rotateSheetArabic() = rotateSheet(AppLanguage.ARABIC)

    @Test
    fun rotateSheetEnglish() = rotateSheet(AppLanguage.ENGLISH)

    private fun rotateSheet(language: AppLanguage) {
        compose.setContent {
            Themed(language) { SeeroBottomSheetContent(rotateSheetProps(onRotate = {}, onDismiss = {})) { RotateSheetBody() } }
        }
        compose.captureScreenshot("guide_rotate_sheet_${language.tag}")
    }

    // ---------- Taps ----------

    @Test
    fun `a tap on a day hands it on - days before today take none`() {
        val tapped = mutableListOf<LocalDate>()
        var next = 0
        compose.setContent {
            Themed(AppLanguage.ENGLISH) {
                GuideDaysContent(
                    daysState(),
                    GuideDaysActions(calendar = CalendarActions(onToggle = { tapped += it }, onNext = { next++ })),
                )
            }
        }
        compose.onNodeWithTag("${DAY_TAG_PREFIX}2026-12-20").performClick()
        compose.onNodeWithTag("${DAY_TAG_PREFIX}2026-12-01").performClick()
        compose.onNodeWithTag(NEXT_MONTH_TAG).performClick()

        assertEquals(listOf(LocalDate(2026, 12, 20)), tapped)
        assertEquals(1, next)
    }

    @Test
    fun `the form hands on a language tap and Save`() {
        val languages = mutableListOf<String>()
        var saves = 0
        compose.setContent {
            Themed(AppLanguage.ENGLISH) {
                GuideFormContent(GuideFormUiState(), GuideFormActions(onLanguage = { languages += it }, onSave = { saves++ }))
            }
        }
        compose.onNodeWithTag("${LANGUAGE_TAG_PREFIX}fr").performScrollTo().performClick()
        compose.onNodeWithTag(FORM_SAVE_TAG).performClick()

        assertEquals(listOf("fr"), languages)
        assertEquals(1, saves)
    }

    @Test
    fun `the profile's buttons call back - copy - new code - days - edit`() {
        val taps = mutableListOf<String>()
        compose.setContent {
            Themed(AppLanguage.ENGLISH) {
                GuideContent(
                    GuideUiState(loading = false, profile = profile(arabic = false)),
                    GuideActions(
                        onCopy = { taps += "copy" },
                        onNewCode = { taps += "new" },
                        onDays = { taps += "days" },
                        onEdit = { taps += "edit" },
                    ),
                )
            }
        }
        compose.onNodeWithTag(COPY_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(NEW_CODE_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(DAYS_ROW_TAG).performScrollTo().performClick()
        compose.onNodeWithTag(GUIDE_EDIT_TAG).performScrollTo().performClick()

        assertEquals(listOf("copy", "new", "days", "edit"), taps)
    }

    // ---------- Plumbing ----------

    private fun profile(arabic: Boolean) =
        GuideProfileDto(
            id = "5f0c7a52-3c1e-4c55-9d0b-2f3c8e1a7b44",
            name = if (arabic) "منة الله حسن" else "Menna Hassan",
            phone = "01012345678",
            city = if (arabic) "اسكندرية" else "Alexandria",
            languages = listOf("ar", "en", "fr"),
            bio =
                if (arabic) {
                    "مرشدة في الإسكندرية والساحل من 2018، أعرف البرلس كويس."
                } else {
                    "Guiding in Alexandria and the coast since 2018."
                },
            inviteCode = "K7Q2MX",
            unavailableDays = listOf(LocalDate(2026, 12, 12), LocalDate(2026, 12, 13), LocalDate(2026, 12, 25)),
            createdAt = "2026-12-08T10:00:00Z",
        )

    private fun guide(
        prefix: String,
        language: AppLanguage,
        state: GuideUiState,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        compose.setContent { Themed(language, theme) { GuideContent(state, GuideActions()) } }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun form(
        prefix: String,
        language: AppLanguage,
        state: GuideFormUiState,
        full: Boolean = false,
    ) {
        compose.setContent { Themed(language) { GuideFormContent(state, GuideFormActions()) } }
        // The error sheet is a second window, which only the whole screen shows.
        if (full) compose.captureFullScreen("${prefix}_${language.tag}") else compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun days(
        prefix: String,
        language: AppLanguage,
        state: GuideDaysUiState,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
    ) {
        compose.setContent { Themed(language, theme) { GuideDaysContent(state, GuideDaysActions()) } }
        // A refused save opens the error sheet (ERR-M1), a second window: the whole screen shows it.
        if (state.problem !=
            null
        ) {
            compose.captureFullScreen("${prefix}_${language.tag}")
        } else {
            compose.captureScreenshot("${prefix}_${language.tag}")
        }
    }

    @Composable
    private fun Themed(
        language: AppLanguage,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        content: @Composable () -> Unit,
    ) {
        ProvideAppLanguage(language) {
            SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                // A bare test root has no Scaffold to set the content colour, so dark shots would draw it black.
                CompositionLocalProvider(
                    LocalContentColor provides
                        if (theme == SeeroThemeName.Dark) MaterialTheme.colorScheme.onBackground else LocalContentColor.current,
                ) { content() }
            }
        }
    }

    private companion object {
        val TODAY = LocalDate(2026, 12, 9)
    }
}
