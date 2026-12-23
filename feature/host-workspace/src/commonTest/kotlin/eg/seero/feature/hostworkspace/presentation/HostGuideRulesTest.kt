package eg.seero.feature.hostworkspace.presentation

import eg.seero.feature.hostworkspace.data.GuideQuery
import eg.seero.feature.hostworkspace.data.sampleAssignment
import eg.seero.feature.hostworkspace.data.sampleDeparture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

/** HG-M1: what the host types: a guide's code or mobile number (the web's `readGuideSearch`), and a fee in pounds. */
class HostGuideRulesTest {
    @Test
    fun `a code reads in any case with spaces - a dash and Arabic-Indic digits`() {
        assertEquals(GuideQuery.Code("K7M2QX"), readGuideQuery(" k7m-2qx ").getOrThrow())
        assertEquals(GuideQuery.Code("K7M2QX"), readGuideQuery("K٧M٢QX").getOrThrow())
    }

    @Test
    fun `a mobile number reads in its national form`() {
        assertEquals(GuideQuery.Phone("01001234567"), readGuideQuery("+20 100 123 4567").getOrThrow())
        assertEquals(GuideQuery.Phone("01001234567"), readGuideQuery("٠١٠٠١٢٣٤٥٦٧").getOrThrow())
    }

    @Test
    fun `a code with I or O - a short code or a landline is refused`() {
        listOf("K7M2QI", "K7M2Q", "0233334444", "hello").forEach { typed ->
            assertEquals(GuideQueryProblem.Invalid, (readGuideQuery(typed).exceptionOrNull() as GuideQueryError).problem, typed)
        }
        assertEquals(GuideQueryProblem.Required, (readGuideQuery("  ").exceptionOrNull() as GuideQueryError).problem)
    }

    @Test
    fun `a fee reads in piastres from pounds with up to two decimals`() {
        assertEquals(null, readFeePiastres("  ").getOrThrow())
        assertEquals(50000L, readFeePiastres("500").getOrThrow())
        assertEquals(45050L, readFeePiastres("450.5").getOrThrow())
        assertEquals(45005L, readFeePiastres("450,05").getOrThrow())
        assertEquals(45050L, readFeePiastres("٤٥٠٫٥٠").getOrThrow())
    }

    @Test
    fun `a fee that is zero - negative - too precise or not a number is refused`() {
        listOf("0", "0.00", "-5", "12.345", "abc", "1.2.3", "99999999").forEach { typed ->
            assertTrue(readFeePiastres(typed).isFailure, typed)
        }
    }

    // ---------- when the date has ended (HG-M1 #2, MGP-B3 `ended` / `lastDay`) ----------

    @Test
    fun `the servers ended decides - the same evening a day trip is back its guide may be rated and reported`() {
        // 21 Nov at 23:00 Cairo: the day has not passed, but the trip is back (22:00).
        val evening = Instant.parse("2026-11-21T21:00:00Z")
        val facts = sampleDeparture().copy(lastDay = "2026-11-21", ended = true).facts(evening)
        assertTrue(facts.ended)
        val row = guideRows(listOf(sampleAssignment()), facts, evening).single()
        assertTrue(row.canRate)
        assertTrue(row.reportReasons.isNotEmpty())
    }

    @Test
    fun `a multi-day date is not ended the day after it starts while the server says it is not`() {
        val dayTwo = Instant.parse("2026-11-22T10:00:00Z")
        val facts = sampleDeparture().copy(lastDay = "2026-11-23", ended = false).facts(dayTwo)
        assertFalse(facts.ended)
        val row = guideRows(listOf(sampleAssignment()), facts, dayTwo).single()
        assertFalse(row.canRate)
        assertTrue(row.reportReasons.isEmpty())
    }

    @Test
    fun `from an older server the day after the last day stands in`() {
        val dayThree = Instant.parse("2026-11-23T10:00:00Z")
        val dayFour = Instant.parse("2026-11-24T10:00:00Z")
        val multiDay = sampleDeparture().copy(lastDay = "2026-11-23")
        assertFalse(multiDay.facts(dayThree).ended)
        assertTrue(multiDay.facts(dayFour).ended)
        // Neither field (a server before MGP-B3): the day after the first day.
        assertTrue(sampleDeparture().facts(Instant.parse("2026-11-22T10:00:00Z")).ended)
    }
}
