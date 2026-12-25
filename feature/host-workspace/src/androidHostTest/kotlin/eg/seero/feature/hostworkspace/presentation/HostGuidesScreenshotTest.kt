package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.testing.captureScreenshot
import eg.seero.feature.hostworkspace.data.sampleAssignment
import eg.seero.feature.hostworkspace.data.sampleAssignments
import eg.seero.feature.hostworkspace.data.sampleDeparture
import eg.seero.feature.hostworkspace.data.sampleGuide
import eg.seero.feature.hostworkspace.data.sampleOffers
import eg.seero.feature.hostworkspace.model.GuideReportReason
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostDepartureStatus
import eg.seero.feature.hostworkspace.model.HostGuideAssignmentDto
import eg.seero.feature.hostworkspace.model.HostGuideRatingDto
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Instant

/**
 * HG-M1, a date's guides × {ar, en} (× dark for the list): the list before the date (an accepted own guide with a fee paid
 * through Seero, a pending Seero guide without a number yet, a declined one to ask again) with the "asked" notice; after
 * the date (rated, rate and report offered, an overlap); loading; a called-off date with no guides. The ask sheet: own
 * guide found by code with "Your guides", the fee step, the Seero list with a changed price, the Seero confirm. Remove,
 * rate and report (a late leave) sheets. Drawn from the stateless content, the sheets without their window.
 *
 * Record: `./gradlew :feature:host-workspace:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h800dp-xhdpi")
class HostGuidesScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val before = Instant.parse("2026-11-20T10:00:00Z")
    private val after = Instant.parse("2026-11-23T10:00:00Z")

    private fun loaded(
        departure: HostDepartureDto = sampleDeparture(),
        assignments: List<HostGuideAssignmentDto> = sampleAssignments(),
        now: Instant = before,
    ): GuidesLoad.Loaded {
        val facts = departure.facts(now)
        return GuidesLoad.Loaded(departure, guideRows(assignments, facts, now), facts)
    }

    private val listState = HostGuidesUiState(load = loaded(), notice = GuidesNotice.Asked("Omar Nabil", seero = true))

    @Test fun listAr() = shoot("host_guides_list", AppLanguage.ARABIC) { HostGuidesContent(listState, HostGuidesActions()) }

    @Test fun listEn() = shoot("host_guides_list", AppLanguage.ENGLISH) { HostGuidesContent(listState, HostGuidesActions()) }

    @Test fun listDarkAr() =
        shoot("host_guides_list_dark", AppLanguage.ARABIC, dark = true) {
            HostGuidesContent(listState, HostGuidesActions())
        }

    @Test fun listDarkEn() =
        shoot("host_guides_list_dark", AppLanguage.ENGLISH, dark = true) {
            HostGuidesContent(listState, HostGuidesActions())
        }

    private val afterState =
        HostGuidesUiState(
            load =
                loaded(
                    departure = sampleDeparture(status = HostDepartureStatus.COMPLETED),
                    assignments =
                        listOf(
                            sampleAssignment(
                                rating = HostGuideRatingDto(4, "On time", "2026-11-22T10:00:00Z", "2026-11-29T10:00:00Z"),
                            ),
                            sampleAssignment(
                                id = "a5",
                                guide = sampleGuide(id = "g5", name = "Hana Samir", phone = "01112223334"),
                                overlap = true,
                            ),
                        ),
                    now = after,
                ),
        )

    @Test fun afterAr() = shoot("host_guides_after", AppLanguage.ARABIC) { HostGuidesContent(afterState, HostGuidesActions()) }

    @Test fun afterEn() = shoot("host_guides_after", AppLanguage.ENGLISH) { HostGuidesContent(afterState, HostGuidesActions()) }

    @Test fun loadingAr() = shoot("host_guides_loading", AppLanguage.ARABIC) { HostGuidesContent(HostGuidesUiState(), HostGuidesActions()) }

    @Test fun loadingEn() =
        shoot(
            "host_guides_loading",
            AppLanguage.ENGLISH,
        ) { HostGuidesContent(HostGuidesUiState(), HostGuidesActions()) }

    private val closedState =
        HostGuidesUiState(load = loaded(departure = sampleDeparture(status = HostDepartureStatus.CANCELLED), assignments = emptyList()))

    @Test fun closedAr() = shoot("host_guides_closed", AppLanguage.ARABIC) { HostGuidesContent(closedState, HostGuidesActions()) }

    @Test fun closedEn() =
        shoot(
            "host_guides_closed",
            AppLanguage.ENGLISH,
        ) { HostGuidesContent(closedState, HostGuidesActions()) }

    /** HG-M2: an open date after the bus left: no "Ask a guide", no "Ask again", no Remove; the reason said instead. */
    private val startedState = HostGuidesUiState(load = loaded(now = Instant.parse("2026-11-21T04:00:00Z")))

    @Test fun startedAr() = shoot("host_guides_started", AppLanguage.ARABIC) { HostGuidesContent(startedState, HostGuidesActions()) }

    @Test fun startedEn() =
        shoot(
            "host_guides_started",
            AppLanguage.ENGLISH,
        ) { HostGuidesContent(startedState, HostGuidesActions()) }

    // ---------- the ask sheet ----------

    private val found = sampleGuide(id = "g9", name = "Karim Adel")
    private val search =
        AskSheet(
            query = "K7M2QX",
            found = listOf(found),
            foundByCode = "K7M2QX",
            yourGuides = listOf(sampleGuide(id = "g1"), sampleGuide(id = "g8", name = "Mona Fathy")),
        )

    @Test fun askOwnAr() = ask("host_guides_ask_own", AppLanguage.ARABIC, search, onDate = setOf("g1"))

    @Test fun askOwnEn() = ask("host_guides_ask_own", AppLanguage.ENGLISH, search, onDate = setOf("g1"))

    private val fee = AskSheet(pick = OwnPick(found, "K7M2QX"), fee = "450.50", paidThroughSeero = true)

    @Test fun askFeeAr() = ask("host_guides_ask_fee", AppLanguage.ARABIC, fee)

    @Test fun askFeeEn() = ask("host_guides_ask_fee", AppLanguage.ENGLISH, fee)

    private val seeroList =
        AskSheet(tab = AskTab.Seero, offers = OffersLoad.Loaded(sampleOffers()), problem = GuideProblem.PriceChanged("Youssef Kamal"))

    @Test fun askSeeroAr() = ask("host_guides_ask_seero", AppLanguage.ARABIC, seeroList)

    @Test fun askSeeroEn() = ask("host_guides_ask_seero", AppLanguage.ENGLISH, seeroList)

    private val seeroConfirm = AskSheet(tab = AskTab.Seero, offers = OffersLoad.Loaded(sampleOffers()), offer = sampleOffers().first())

    @Test fun askSeeroConfirmAr() = ask("host_guides_ask_seero_confirm", AppLanguage.ARABIC, seeroConfirm)

    @Test fun askSeeroConfirmEn() = ask("host_guides_ask_seero_confirm", AppLanguage.ENGLISH, seeroConfirm)

    private fun ask(
        prefix: String,
        language: AppLanguage,
        sheet: AskSheet,
        onDate: Set<String> = emptySet(),
    ) = shoot(prefix, language) {
        AskGuideSheet(
            sheet,
            dayLabel =
                if (language ==
                    AppLanguage.ARABIC
                ) {
                    DAY_AR
                } else {
                    DAY_EN
                },
            onDate = onDate,
            actions = AskGuideActions(),
            inSheet = false,
        )
    }

    // ---------- remove, rate, report ----------

    @Test fun removeAr() =
        shoot("host_guides_remove", AppLanguage.ARABIC) {
            RemoveGuideSheet(RemoveConfirm(sampleAssignment()), DAY_AR, {}, {}, inSheet = false)
        }

    @Test fun removeEn() =
        shoot("host_guides_remove", AppLanguage.ENGLISH) {
            RemoveGuideSheet(RemoveConfirm(sampleAssignment()), DAY_EN, {}, {}, inSheet = false)
        }

    private val rating = RatingForm("a1", "Karim Adel", stars = 4, note = "On time and kind with the families.")

    @Test fun rateAr() = shoot("host_guides_rate", AppLanguage.ARABIC) { RateGuideSheet(rating, RateGuideActions(), inSheet = false) }

    @Test fun rateEn() = shoot("host_guides_rate", AppLanguage.ENGLISH) { RateGuideSheet(rating, RateGuideActions(), inSheet = false) }

    private val report =
        ReportForm("a1", "Karim Adel", GuideReportReason.LATE_LEAVE, reason = GuideReportReason.NO_SHOW, problem = GuideProblem.ReportOpen)

    @Test fun reportAr() =
        shoot(
            "host_guides_report",
            AppLanguage.ARABIC,
        ) { ReportGuideSheet(report, ReportGuideActions(), inSheet = false) }

    @Test fun reportEn() =
        shoot(
            "host_guides_report",
            AppLanguage.ENGLISH,
        ) { ReportGuideSheet(report, ReportGuideActions(), inSheet = false) }

    private fun shoot(
        prefix: String,
        language: AppLanguage,
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(
                    locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English,
                    theme = if (dark) SeeroThemeName.Dark else SeeroThemeName.LakeBurullus,
                ) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                }
            }
        }
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private companion object {
        const val DAY_AR = "السبت 21 نوفمبر"
        const val DAY_EN = "Sat 21 Nov"
    }
}
