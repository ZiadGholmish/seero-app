package eg.seero.core.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.components.HoldCountdown
import eg.seero.core.designsystem.components.SeatBadge
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.components.SeeroCard
import eg.seero.core.designsystem.components.SeeroNavigationBar
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroProviderMark
import eg.seero.core.designsystem.components.SeeroSignInButton
import eg.seero.core.designsystem.components.SeeroStepper
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.error.SeeroErrorSheetContent
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.SeeroThemeName
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.core.localization.generated.resources.auth_continue_apple
import eg.seero.core.localization.generated.resources.auth_continue_google
import eg.seero.core.localization.generated.resources.auth_delete_body
import eg.seero.core.localization.generated.resources.auth_delete_cancel
import eg.seero.core.localization.generated.resources.auth_delete_confirm
import eg.seero.core.localization.generated.resources.auth_delete_title
import eg.seero.core.localization.generated.resources.booking_confirm
import eg.seero.core.localization.generated.resources.booking_hold_label
import eg.seero.core.localization.generated.resources.error_network
import eg.seero.core.localization.generated.resources.error_no_seats_available
import eg.seero.core.localization.generated.resources.error_offline_title
import eg.seero.core.localization.generated.resources.error_title_booking
import eg.seero.core.localization.generated.resources.error_title_validation
import eg.seero.core.localization.generated.resources.error_validation
import eg.seero.core.localization.generated.resources.guide_payout_holder
import eg.seero.core.localization.generated.resources.guide_payout_holder_invalid
import eg.seero.core.localization.generated.resources.guide_payout_iban
import eg.seero.core.localization.generated.resources.guide_payout_iban_invalid
import eg.seero.core.localization.generated.resources.guide_payout_instapay
import eg.seero.core.localization.generated.resources.guide_payout_instapay_invalid
import eg.seero.core.localization.generated.resources.nav_item_upcoming
import eg.seero.core.localization.generated.resources.tab_home
import eg.seero.core.localization.generated.resources.tab_hosts
import eg.seero.core.localization.generated.resources.tab_map
import eg.seero.core.localization.generated.resources.tab_my_trips
import eg.seero.core.localization.generated.resources.tab_profile
import eg.seero.core.testing.captureScreenshot
import org.jetbrains.compose.resources.stringResource
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import eg.seero.core.localization.generated.resources.Res as L10n

/**
 * Design-system goldens. Record: `./gradlew recordRoborazziAndroidHostTest`; verify:
 * `./gradlew verifyRoborazziAndroidHostTest` (see README.md → Testing).
 *
 * Every capture goes through [ProvideAppLanguage] + [SeeroTheme], the same pair the app root uses,
 * so the Arabic shots also prove the real Plex Arabic face and RTL reach the screenshot.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xhdpi")
class DesignSystemScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private lateinit var deviceLocale: Locale

    @Before
    fun freezeClock() {
        deviceLocale = Locale.getDefault()
        // Indeterminate spinners animate forever; a paused clock makes the frame deterministic.
        compose.mainClock.autoAdvance = false
    }

    @After
    fun restoreLocale() = Locale.setDefault(deviceLocale)

    @Test
    fun primaryButton() =
        snapEach(perLanguage("primary_button")) {
            val label = stringResource(L10n.string.booking_confirm)
            SeeroPrimaryButton(text = label, onClick = {}, modifier = Modifier.fillMaxWidth())
            SeeroPrimaryButton(text = label, onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth())
            SeeroPrimaryButton(text = label, onClick = {}, loading = true, modifier = Modifier.fillMaxWidth())
            SeeroPrimaryButton(
                text = label,
                onClick = {},
                leadingIcon = SeeroIcons.ArrowForward.outlined(),
                trailing = SeeroFormat.money(450, "EGP", SeeroTheme.locale.isArabic),
                modifier = Modifier.fillMaxWidth(),
            )
        }

    /**
     * M3-M0: the stepper on the page (raised − on the grey track) and on a tint (white track, flat −),
     * at its lower bound (− disabled) and its upper bound (+ disabled). In RTL − sits at the start (right).
     */
    @Test
    fun stepper() =
        snapEach(perLanguage("stepper")) {
            fun props(
                value: Int,
                ground: SeeroStepper.Ground,
            ) = SeeroStepper.Props(
                value = value,
                canDecrease = value > 1,
                canIncrease = value < STEPPER_MAX,
                decreaseLabel = "−",
                increaseLabel = "+",
                valueDescription = "$value",
                ground = ground,
            )
            SeeroStepper(props = props(1, SeeroStepper.Ground.Page))
            SeeroStepper(props = props(3, SeeroStepper.Ground.Page))
            Box(Modifier.background(MaterialTheme.colorScheme.tertiaryContainer).padding(SeeroSpacing.md)) {
                SeeroStepper(props = props(STEPPER_MAX, SeeroStepper.Ground.Tint))
            }
        }

    /**
     * M3-M0: Apple's and Google's buttons by their own guidelines, idle and busy, with the app's copy.
     * M3-M0b: their colours are tokens.json's `brand` values, which have a dark form (Google's dark
     * button, Apple's white one).
     */
    @Test
    fun signInButtons() = snapEach(perLanguage("sign_in_buttons")) { SignInButtons() }

    @Test
    fun signInButtonsDark() = snapEach(perLanguage("sign_in_buttons_dark"), theme = SeeroThemeName.Dark) { SignInButtons() }

    @Composable
    private fun SignInButtons() {
        val apple = stringResource(L10n.string.auth_continue_apple)
        val google = stringResource(L10n.string.auth_continue_google)
        SeeroSignInButton(props = SeeroSignInButton.Props(SeeroSignInButton.Provider.Apple, apple))
        SeeroSignInButton(props = SeeroSignInButton.Props(SeeroSignInButton.Provider.Google, google))
        SeeroSignInButton(props = SeeroSignInButton.Props(SeeroSignInButton.Provider.Google, google, loading = true))
        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            SeeroProviderMark(SeeroSignInButton.Provider.Google)
            SeeroProviderMark(SeeroSignInButton.Provider.Apple)
        }
    }

    /** 12 = available, 3 = few, 0 = sold out. Not 1: "1 seats left" is the known plural gap (M1-M1). */
    @Test
    fun seatBadge() =
        snapEach(perLanguage("seat_badge")) {
            SeatBadge(left = 12)
            SeatBadge(left = 3)
            SeatBadge(left = 0)
        }

    /**
     * Every [SeeroIcons] entry, outlined then filled. In RTL exactly the directional symbols
     * (arrows, chat, event_upcoming, format_list_bulleted) must mirror; nothing else may.
     * Also catches an icon whose XML only fails at draw time.
     */
    @OptIn(ExperimentalLayoutApi::class)
    @Test
    fun iconGallery() =
        snapEach(listOf(AppLanguage.ENGLISH to "icons_ltr", AppLanguage.ARABIC to "icons_rtl")) {
            listOf(true, false).forEach { outlined ->
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                ) {
                    SeeroIcons.entries.forEach { icon ->
                        Icon(
                            imageVector = if (outlined) icon.outlined() else icon.filled(),
                            contentDescription = icon.name,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

    /**
     * The bottom bar (M3-M0b, handoff §1, option 1b; both platforms): each tab selected in turn, filled
     * icon on the `navIndicator` pill and a heavier label, the others outlined and muted; one tab with a
     * count (3 on the first bar, 9+ when selected). Since MV-M1 the app's five tabs (Home · Map · Hosts · My trips ·
     * Profile) at 360dp, the narrowest phone the app is laid out for, so a truncated Arabic label shows here. In Arabic the tabs run from the right (Home first at
     * the right edge) without the list being reversed, and the badge sits on the icon's top-end corner.
     */
    @Test
    fun navigationBar() = snapEach(perLanguage("navigation_bar")) { NavigationBars() }

    @Test
    fun navigationBarDark() = snapEach(perLanguage("navigation_bar_dark"), theme = SeeroThemeName.Dark) { NavigationBars() }

    /**
     * MV-M15: My trips' badge, the booked trips still ahead, on the tab not selected (2) and selected (9+ for 12), with
     * Home selected in the first bar as on launch. Visually the bar's one badge; it is the words a screen reader hears
     * that differ ("My trips, 2 upcoming", SeeroNavigationBarSemanticsTest).
     */
    @Test
    fun navigationBarUpcoming() =
        snapEach(perLanguage("navigation_bar_upcoming")) {
            val tabs =
                listOf(
                    SeeroIcons.TabHome to stringResource(L10n.string.tab_home),
                    SeeroIcons.TabMap to stringResource(L10n.string.tab_map),
                    SeeroIcons.TabHosts to stringResource(L10n.string.tab_hosts),
                    SeeroIcons.TabMyTrips to stringResource(L10n.string.tab_my_trips),
                    SeeroIcons.TabProfile to stringResource(L10n.string.tab_profile),
                )
            listOf(0 to UPCOMING_FEW, BADGED to BADGE_MANY).forEach { (selected, count) ->
                SeeroNavigationBar(
                    props =
                        SeeroNavigationBar.Props(
                            items =
                                tabs.mapIndexed { index, (icon, label) ->
                                    SeeroNavigationBar.Item(
                                        label,
                                        icon,
                                        index == selected,
                                        badgeCount = count.takeIf { index == BADGED },
                                        badgeSpoken = L10n.string.nav_item_upcoming,
                                    )
                                },
                        ),
                )
            }
        }

    @Composable
    private fun NavigationBars() {
        val tabs =
            listOf(
                SeeroIcons.TabHome to stringResource(L10n.string.tab_home),
                SeeroIcons.TabMap to stringResource(L10n.string.tab_map),
                SeeroIcons.TabHosts to stringResource(L10n.string.tab_hosts),
                SeeroIcons.TabMyTrips to stringResource(L10n.string.tab_my_trips),
                SeeroIcons.TabProfile to stringResource(L10n.string.tab_profile),
            )
        tabs.indices.forEach { selected ->
            val badge =
                when (selected) {
                    0 -> BADGE_FEW
                    BADGED -> BADGE_MANY
                    else -> null
                }
            SeeroNavigationBar(
                props =
                    SeeroNavigationBar.Props(
                        items =
                            tabs.mapIndexed { index, (icon, label) ->
                                SeeroNavigationBar.Item(label, icon, index == selected, badgeCount = badge.takeIf { index == BADGED })
                            },
                    ),
            )
        }
    }

    /**
     * M3-M0b (user decision 2026-10-14: sheets instead of dialogs): the confirm sheet's inside, the
     * destructive step first and the way out last, and a choice sheet with a coral step.
     */
    @Test
    fun bottomSheet() =
        snapEach(perLanguage("bottom_sheet")) {
            SeeroBottomSheetContent(
                SeeroBottomSheet.Props(
                    title = stringResource(L10n.string.auth_delete_title),
                    onDismiss = {},
                    actions =
                        listOf(
                            SeeroBottomSheet.Action(
                                stringResource(L10n.string.auth_delete_confirm),
                                SeeroBottomSheet.Action.Style.Destructive,
                            ),
                        ),
                    cancel = SeeroBottomSheet.Action(stringResource(L10n.string.auth_delete_cancel)),
                ),
            ) {
                Text(stringResource(L10n.string.auth_delete_body), color = MaterialTheme.colorScheme.onErrorContainer)
            }
            SeeroBottomSheetContent(
                SeeroBottomSheet.Props(
                    title = stringResource(L10n.string.booking_hold_label),
                    onDismiss = {},
                    actions = listOf(SeeroBottomSheet.Action(stringResource(L10n.string.booking_confirm), loading = true)),
                ),
            )
        }

    /** ERR-M1: the error sheet, a failure with only a message and a refused form that names its field. */
    @Test
    fun errorSheet() = snapEach(perLanguage("error_sheet")) { ErrorSheets() }

    @Test
    fun errorSheetDark() = snapEach(perLanguage("error_sheet_dark"), theme = SeeroThemeName.Dark) { ErrorSheets() }

    /** The no-connection picture and a long, two-field list, the fields as a guide's application names them. */
    @Test
    fun errorSheetOffline() = snapEach(perLanguage("error_sheet_offline")) { OfflineErrorSheet() }

    @Test
    fun errorSheetOfflineDark() = snapEach(perLanguage("error_sheet_offline_dark"), theme = SeeroThemeName.Dark) { OfflineErrorSheet() }

    @Composable
    private fun ErrorSheets() {
        SeeroErrorSheetContent(
            SeeroErrorSheet.Props(
                error = ErrorText(L10n.string.error_title_booking, L10n.string.error_no_seats_available),
                onDismiss = {},
            ),
        )
        SeeroErrorSheetContent(
            SeeroErrorSheet.Props(
                error = ErrorText(L10n.string.error_title_validation, L10n.string.error_validation),
                onDismiss = {},
                fixes =
                    listOf(
                        SeeroErrorSheet.Fix(
                            stringResource(L10n.string.guide_payout_iban),
                            stringResource(L10n.string.guide_payout_iban_invalid),
                        ),
                    ),
            ),
        )
    }

    @Composable
    private fun OfflineErrorSheet() {
        SeeroErrorSheetContent(
            SeeroErrorSheet.Props(
                error = ErrorText(L10n.string.error_offline_title, L10n.string.error_network, offline = true),
                onDismiss = {},
            ),
        )
        SeeroErrorSheetContent(
            SeeroErrorSheet.Props(
                error = ErrorText(L10n.string.error_title_validation, L10n.string.error_validation),
                onDismiss = {},
                fixes =
                    listOf(
                        SeeroErrorSheet.Fix(
                            stringResource(L10n.string.guide_payout_holder),
                            stringResource(L10n.string.guide_payout_holder_invalid, HOLDER_MAX),
                        ),
                        SeeroErrorSheet.Fix(
                            stringResource(L10n.string.guide_payout_instapay),
                            stringResource(L10n.string.guide_payout_instapay_invalid),
                        ),
                    ),
            ),
        )
    }

    /**
     * HighContrast: every `level1..3` surface swaps its shadow for a 1dp ink outline, drawn by
     * `seeroShadow` itself, so a bare elevated surface gets it as well as a [SeeroCard] (M0-M2 review #5).
     * `raised` keeps its shadow, as in tokens.css.
     */
    @Test
    fun highContrastElevation() =
        snapEach(listOf(AppLanguage.ENGLISH to "elevation_high_contrast"), theme = SeeroThemeName.HighContrast) {
            val surface = MaterialTheme.colorScheme.surface
            SeeroCard(Modifier.fillMaxWidth().height(SeeroSize.dateCard)) {}
            listOf(SeeroElevation.Level1, SeeroElevation.Raised).forEach { level ->
                val shape = SeeroTheme.shapes.extraLarge
                Box(
                    Modifier
                        .size(SeeroSize.dateCard)
                        .seeroShadow(level, shape, SeeroTheme.colors)
                        .clip(shape)
                        .background(surface),
                )
            }
        }

    /**
     * The hold countdown at twice the font size (M4-M4 review #4): the time shrinks to fit its column
     * instead of painting into the bar. 260dp wide, so the column is narrower than the time at 2x.
     */
    @Test
    fun holdCountdownLargeFont() =
        snapEach(perLanguage("hold_countdown_font_2x")) {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = LARGE_FONT_SCALE)) {
                HoldCountdown(
                    secondsLeft = 14 * 60 + 58,
                    label = stringResource(L10n.string.booking_hold_label),
                    progress = .6f,
                    icon = SeeroIcons.Timer.filled(),
                    modifier = Modifier.width(260.dp),
                )
            }
        }

    /**
     * One composition per test (a compose rule allows a single `setContent`), re-rendered per
     * language by flipping the language the same way the app's in-place toggle does.
     */
    private fun snapEach(
        shots: List<Pair<AppLanguage, String>>,
        theme: SeeroThemeName = SeeroThemeName.LakeBurullus,
        content: @Composable () -> Unit,
    ) {
        var language by mutableStateOf(shots.first().first)
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English, theme = theme) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background)
                                .padding(SeeroSpacing.gutter),
                        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
                    ) { content() }
                }
            }
        }
        shots.forEach { (shotLanguage, name) ->
            compose.runOnUiThread { language = shotLanguage }
            // The clock is paused: let the snapshot change apply, then draw exactly one frame.
            compose.waitForIdle()
            compose.mainClock.advanceTimeByFrame()
            compose.captureScreenshot(name)
        }
    }

    private fun perLanguage(prefix: String) = AppLanguage.entries.map { it to "${prefix}_${it.tag}" }

    private companion object {
        const val LARGE_FONT_SCALE = 2f

        /** The payout holder's limit, as feature:guide's ApplicationLimits. */
        const val HOLDER_MAX = 80

        /** The tab the bars draw a count on: My trips, its booked trips still ahead (MV-M15). */
        const val BADGED = 3
        const val UPCOMING_FEW = 2
        const val BADGE_FEW = 3
        const val BADGE_MANY = 12
        const val STEPPER_MAX = 6
    }
}
