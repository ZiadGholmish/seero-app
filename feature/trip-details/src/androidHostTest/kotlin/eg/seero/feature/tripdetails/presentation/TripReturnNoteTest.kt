package eg.seero.feature.tripdetails.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.theme.SeeroLocale
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ProvideAppLanguage
import eg.seero.feature.tripdetails.data.TripFixtures.detail
import eg.seero.feature.tripdetails.data.TripFixtures.saturdays
import eg.seero.feature.tripdetails.model.TripDetailDto
import eg.seero.feature.tripdetails.presentation.components.TripFacts
import eg.seero.feature.tripdetails.presentation.components.factsSource
import kotlinx.datetime.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * PX-M1: the facts grid says which day a multi-day trip is back in the app's own words, as its date cards do, not in the
 * server's `returnLabel`, whose Arabic weekdays are spelled differently on the four days tested here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "en-w360dp-h1600dp-xhdpi")
class TripReturnNoteTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `Arabic names the day it is back as the rest of the app does`() {
        show(
            AppLanguage.ARABIC,
            overnight(back = "2026-10-11", serverLabel = "الرجوع الأحد 22:00"),
            overnight(back = "2026-10-12", serverLabel = "الرجوع الاثنين 22:00"),
            overnight(back = "2026-10-13", serverLabel = "الرجوع الثلاثاء 22:00"),
            overnight(back = "2026-10-14", serverLabel = "الرجوع الأربعاء 22:00"),
        )

        val time = SeeroFormat.ltr("22:00")
        listOf("الحد", "الاتنين", "التلات", "الأربع").forEach { compose.onNodeWithText("الرجوع $it $time").assertExists() }
        listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء").forEach {
            compose.onAllNodesWithText(it, substring = true).assertCountEquals(0)
        }
    }

    @Test
    fun `English says the day and the time`() {
        show(AppLanguage.ENGLISH, overnight(back = "2026-10-12", serverLabel = "Back Mon 22:00"))

        compose.onNodeWithText("Back Mon ${SeeroFormat.ltr("22:00")}").assertExists()
    }

    @Test
    fun `without the date's return time the day stands alone`() {
        val trip = overnight(back = "2026-10-12", serverLabel = "الرجوع الاثنين")
        show(AppLanguage.ARABIC, trip.copy(dates = trip.dates.map { it.copy(returnTime = null) }))

        compose.onNodeWithText("الرجوع الاتنين").assertExists()
    }

    @Test
    fun `without a return date it says the hours - never the server's day`() {
        val trip = overnight(back = "2026-10-12", serverLabel = "الرجوع الاثنين 22:00")
        show(AppLanguage.ARABIC, trip.copy(nextDeparture = NextDepartureDto(date = trip.dates.first().date), durationMinutes = 40 * 60))

        compose.onNodeWithText("40", substring = true).assertExists()
        compose.onAllNodesWithText("الاثنين", substring = true).assertCountEquals(0)
    }

    /** The trip's next date is its second one: its return time counts, not the first's. */
    private fun overnight(
        back: String,
        serverLabel: String,
    ): TripDetailDto {
        val dates = saturdays()
        val next = dates[1]
        return detail(dates = listOf(dates[0].copy(returnTime = "09:00"), next)).copy(
            nights = 2,
            durationLabel = "3 days",
            returnLabel = serverLabel,
            nextDeparture = NextDepartureDto(id = next.id, date = next.date, returnDate = LocalDate.parse(back)),
        )
    }

    private fun show(
        language: AppLanguage,
        vararg trips: TripDetailDto,
    ) {
        val locale = if (language == AppLanguage.ARABIC) SeeroLocale.Arabic else SeeroLocale.English
        compose.setContent {
            ProvideAppLanguage(language) {
                SeeroTheme(locale = locale) { Column { trips.forEach { TripFacts(it.factsSource()) } } }
            }
        }
        compose.waitForIdle()
    }
}
