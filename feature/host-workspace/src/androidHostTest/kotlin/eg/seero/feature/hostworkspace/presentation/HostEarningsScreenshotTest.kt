package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.network.auth.SessionState
import eg.seero.core.testing.captureScreenshot
import eg.seero.core.testing.reduceSystemMotion
import eg.seero.feature.hostworkspace.data.fixedTerms
import eg.seero.feature.hostworkspace.data.sampleDeparture
import eg.seero.feature.hostworkspace.data.sampleDepartures
import eg.seero.feature.hostworkspace.data.sampleFigures
import eg.seero.feature.hostworkspace.data.sampleGuideFees
import eg.seero.feature.hostworkspace.data.sampleMe
import eg.seero.feature.hostworkspace.data.samplePayouts
import eg.seero.feature.hostworkspace.data.sampleStatement
import eg.seero.feature.hostworkspace.model.HostPayoutDto
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals

/**
 * M6-M2, the Earnings tab × {ar, en} (× dark for the main state), in host mode's shell: percent terms with a month's
 * lines (a cash booking's commission, a payout, an event type this build does not know) and a VOID payout; fixed terms
 * with a negative balance; an empty month with no payouts; no connection on the first read; a suspended host's banner.
 * Then the manifest's money row (M6-B11). A tall window, so the payouts below the statement are in the picture.
 *
 * Record: `./gradlew :feature:host-workspace:recordRoborazziAndroidHostTest`; verify: `verifyRoborazziAndroidHostTest`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h2200dp-xhdpi")
class HostEarningsScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val signedIn = SessionState.SignedIn(accountName = "أشرف البحر", profileComplete = true, providers = emptySet())
    private val loaded = LoadStates(LoadState.NotLoading(true), LoadState.NotLoading(true), LoadState.NotLoading(true))

    private val percent = HostEarningsUiState(thisMonth = "2026-11", period = "2026-11", statement = sampleStatement(), loading = false)

    // A host with only cash bookings owes Seero their commission: the balance and closing are below zero.
    private val fixedNegative =
        percent.copy(
            statement =
                sampleStatement(
                    lines = emptyList(),
                    balance = -135_00,
                    commission = fixedTerms(),
                    totals = sampleFigures(gross = 0, commission = 135_00, refunds = 0, payouts = 0, net = -135_00, hostShare = -135_00),
                    opening = 0,
                    closing = -135_00,
                ),
        )
    private val emptyMonth =
        HostEarningsUiState(
            thisMonth = "2026-11",
            period = "2026-10",
            statement =
                sampleStatement(
                    period = "2026-10",
                    lines = emptyList(),
                    totals = sampleFigures(gross = 0, commission = 0, refunds = 0, payouts = 0, net = 0, hostShare = 0),
                    opening = 0,
                    closing = 0,
                    commission = null,
                ),
            loading = false,
        )

    @Test fun earningsAr() = shoot("host_earnings", AppLanguage.ARABIC) { Earnings(percent, samplePayouts()) }

    @Test fun earningsEn() = shoot("host_earnings", AppLanguage.ENGLISH) { Earnings(percent, samplePayouts()) }

    @Test fun earningsDarkAr() = shoot("host_earnings_dark", AppLanguage.ARABIC, dark = true) { Earnings(percent, samplePayouts()) }

    @Test fun earningsDarkEn() = shoot("host_earnings_dark", AppLanguage.ENGLISH, dark = true) { Earnings(percent, samplePayouts()) }

    @Test fun fixedNegativeAr() = shoot("host_earnings_fixed_negative", AppLanguage.ARABIC) { Earnings(fixedNegative, emptyList()) }

    @Test fun fixedNegativeEn() = shoot("host_earnings_fixed_negative", AppLanguage.ENGLISH) { Earnings(fixedNegative, emptyList()) }

    @Test fun fixedNegativeDarkAr() =
        shoot("host_earnings_fixed_negative_dark", AppLanguage.ARABIC, dark = true) { Earnings(fixedNegative, emptyList()) }

    @Test fun fixedNegativeDarkEn() =
        shoot("host_earnings_fixed_negative_dark", AppLanguage.ENGLISH, dark = true) { Earnings(fixedNegative, emptyList()) }

    /** M6-W4's rule: whatever tab was on show, a host found suspended lands on Earnings. */
    @Test
    fun aSuspendedHostLandsOnEarnings() {
        var suspended by mutableStateOf(false)
        var shown: HostTab? = null
        compose.setContent {
            val tab by rememberHostTab(suspended)
            shown = tab
        }
        compose.waitForIdle()
        assertEquals(HostTab.Departures, shown)
        suspended = true
        compose.waitForIdle()
        assertEquals(HostTab.Earnings, shown)
    }

    @Test fun emptyMonthAr() = shoot("host_earnings_empty", AppLanguage.ARABIC) { Earnings(emptyMonth, emptyList()) }

    @Test fun emptyMonthEn() = shoot("host_earnings_empty", AppLanguage.ENGLISH) { Earnings(emptyMonth, emptyList()) }

    @Test fun offlineAr() {
        reduceSystemMotion()
        shoot("host_earnings_offline", AppLanguage.ARABIC) {
            Earnings(HostEarningsUiState(loading = false, error = AppError.Network), emptyList())
        }
    }

    @Test fun offlineEn() {
        reduceSystemMotion()
        shoot("host_earnings_offline", AppLanguage.ENGLISH) {
            Earnings(HostEarningsUiState(loading = false, error = AppError.Network), emptyList())
        }
    }

    @Test fun suspendedAr() =
        shoot(
            "host_earnings_suspended",
            AppLanguage.ARABIC,
        ) { Earnings(percent, samplePayouts(), HostAccess.Suspended) }

    @Test fun suspendedEn() =
        shoot(
            "host_earnings_suspended",
            AppLanguage.ENGLISH,
        ) { Earnings(percent, samplePayouts(), HostAccess.Suspended) }

    // ---------- the manifest's money row ----------

    // A date with app bookings and one cash booking: Seero's commission on both, the host's part after it.
    private val withMoney =
        HostDepartureUiState(
            load =
                ManifestLoad.Loaded(
                    sampleDeparture().copy(
                        money =
                            sampleFigures(
                                gross = 3_600_00,
                                commission = 742_50,
                                refunds = 0,
                                payouts = 0,
                                net = 2_857_50,
                                hostShare = 2_857_50,
                            ),
                    ),
                ),
        )

    @Test fun manifestMoneyAr() =
        shoot(
            "host_manifest_money",
            AppLanguage.ARABIC,
        ) { HostDepartureContent(withMoney, HostDepartureActions()) }

    @Test fun manifestMoneyEn() =
        shoot(
            "host_manifest_money",
            AppLanguage.ENGLISH,
        ) { HostDepartureContent(withMoney, HostDepartureActions()) }

    @Test fun manifestMoneyDarkAr() =
        shoot("host_manifest_money_dark", AppLanguage.ARABIC, dark = true) { HostDepartureContent(withMoney, HostDepartureActions()) }

    @Test fun manifestMoneyDarkEn() =
        shoot("host_manifest_money_dark", AppLanguage.ENGLISH, dark = true) { HostDepartureContent(withMoney, HostDepartureActions()) }

    // Cash bookings only: Seero's commission on them and nothing paid in the app leave the host's part below zero.
    private val cashOnly =
        HostDepartureUiState(
            load =
                ManifestLoad.Loaded(
                    sampleDeparture().copy(
                        money = sampleFigures(gross = 0, commission = 135_00, refunds = 0, payouts = 0, net = -135_00, hostShare = -135_00),
                    ),
                ),
        )

    @Test fun manifestMoneyNegativeAr() =
        shoot("host_manifest_money_negative", AppLanguage.ARABIC) { HostDepartureContent(cashOnly, HostDepartureActions()) }

    @Test fun manifestMoneyNegativeEn() =
        shoot("host_manifest_money_negative", AppLanguage.ENGLISH) { HostDepartureContent(cashOnly, HostDepartureActions()) }

    // ---------- guide fees (MGP-M1): in the month's figures, their own lines, and the date's money ----------

    // The sample month plus a Seero guide's 600 EGP fee, charged and then netted out of a payout (the server's totals).
    private val withGuideFees =
        percent.copy(
            statement =
                sampleStatement(
                    guideFees = sampleGuideFees(),
                    totals = sampleFigures(commission = 472_50, refunds = 0, net = 327_50, hostShare = 1_327_50, guideFees = 600_00),
                ),
        )

    // Only guide fee lines this month: not the "nothing this month" line.
    private val onlyGuideFees =
        percent.copy(
            statement =
                sampleStatement(
                    lines = emptyList(),
                    guideFees = sampleGuideFees(),
                    totals = sampleFigures(gross = 0, commission = 0, refunds = 0, payouts = 0, net = 0, hostShare = 0, guideFees = 600_00),
                ),
        )

    @Test fun guideFeesAr() = shoot("host_earnings_guide_fees", AppLanguage.ARABIC) { Earnings(withGuideFees, emptyList()) }

    @Test fun guideFeesEn() = shoot("host_earnings_guide_fees", AppLanguage.ENGLISH) { Earnings(withGuideFees, emptyList()) }

    private val withGuideFeeMoney =
        HostDepartureUiState(
            load =
                ManifestLoad.Loaded(
                    sampleDeparture().copy(
                        money =
                            sampleFigures(
                                gross = 3_600_00,
                                commission = 742_50,
                                refunds = 0,
                                payouts = 0,
                                net = 2_257_50,
                                hostShare = 2_857_50,
                                guideFees = 600_00,
                            ),
                    ),
                ),
        )

    @Test fun manifestGuideFeesAr() =
        shoot("host_manifest_money_guide_fees", AppLanguage.ARABIC) { HostDepartureContent(withGuideFeeMoney, HostDepartureActions()) }

    @Test fun manifestGuideFeesEn() =
        shoot("host_manifest_money_guide_fees", AppLanguage.ENGLISH) { HostDepartureContent(withGuideFeeMoney, HostDepartureActions()) }

    @Test
    fun aMonthWithOnlyGuideFeesListsThemAndIsNotEmpty() {
        show(AppLanguage.ENGLISH) { Earnings(onlyGuideFees, emptyList()) }
        compose.onAllNodesWithTag(GUIDE_FEE_LINE_TAG).assertCountEquals(2)
        compose.onAllNodes(hasText("Nothing on your statement for this month."), useUnmergedTree = true).assertCountEquals(0)
        compose.onNode(hasText("Guide fee") and hasContentDescription("minus 600 EGP")).assertExists()
    }

    @Test
    fun aDateWithoutGuideFeesShowsNoGuideFeeRow() {
        show(AppLanguage.ENGLISH) { HostDepartureContent(withMoney, HostDepartureActions()) }
        compose.onAllNodesWithTag(MONEY_GUIDE_FEES_TAG, useUnmergedTree = true).assertCountEquals(0)
    }

    // ---------- semantics (what TalkBack reads; checked here, not with TalkBack on the device) ----------

    /** Each statement row is one stop, label then amount; a negative amount is spoken with "minus". */
    @Test
    fun aStatementRowAndALineReadAsOneItemWithTheSignSpoken() {
        show(AppLanguage.ENGLISH) { Earnings(percent, emptyList()) }
        compose.onNodeWithTag(FIGURES_TAG).assertExists()
        // The figures card's closing row: one merged node holding both texts.
        compose.onNode(hasText("Owed to you after the month") and hasText("1,727.50 EGP")).assertExists()
        // The cash booking's commission line: one card, its effect spoken as "minus".
        compose
            .onNode(hasText("Commission on a booking paid to you in cash") and hasContentDescription("minus 202.50 EGP"))
            .assertExists()
    }

    @Test
    fun aNegativeBalanceIsSpokenWithMinusInArabic() {
        show(AppLanguage.ARABIC) { Earnings(fixedNegative, emptyList()) }
        compose.onNodeWithTag(BALANCE_TAG).assert(hasContentDescription("ناقص 135 ج.م"))
    }

    @Test
    fun anUnknownDealSourceSaysNothingAboutWhoseDealItIs() {
        val unknown = percent.copy(statement = sampleStatement(commission = fixedTerms().copy(source = "SOMETHING_NEW")))
        show(AppLanguage.ENGLISH) { Earnings(unknown, emptyList()) }
        compose.onNodeWithTag(COMMISSION_TAG, useUnmergedTree = true).assertExists()
        compose
            .onAllNodes(
                hasText("Your own deal with Seero.") or hasText("Seero’s standard deal."),
                useUnmergedTree = true,
            ).assertCountEquals(0)
    }

    @Test
    fun aCashOnlyDateExplainsTheNegativeShare() {
        show(AppLanguage.ENGLISH) { HostDepartureContent(cashOnly, HostDepartureActions()) }
        compose.onNodeWithTag(MONEY_NEGATIVE_TAG, useUnmergedTree = true).assertExists()
        compose.onNode(hasText("Yours after commission and refunds") and hasContentDescription("minus 135 EGP")).assertExists()
    }

    /** The tab as host mode shows it: header, the pane, and the bar with Earnings chosen. */
    @Composable
    private fun Earnings(
        state: HostEarningsUiState,
        payouts: List<HostPayoutDto>,
        access: HostAccess = HostAccess.Ready(sampleMe()),
    ) {
        val items = flowOf(PagingData.from(payouts, loaded)).collectAsLazyPagingItems()
        HostHomeContent(
            HostHomeUiState(session = signedIn, access = access, departures = HostDepartures.Loaded(sampleDepartures())),
            HostTab.Earnings,
            HostHomeActions(),
            windowInsets = false,
            earnings = { modifier ->
                HostEarningsPane(state, items, HostEarningsActions(), suspended = access == HostAccess.Suspended, modifier = modifier)
            },
        )
    }

    private fun shoot(
        prefix: String,
        language: AppLanguage,
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        show(language, dark, content)
        compose.captureScreenshot("${prefix}_${language.tag}")
    }

    private fun show(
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
    }
}
