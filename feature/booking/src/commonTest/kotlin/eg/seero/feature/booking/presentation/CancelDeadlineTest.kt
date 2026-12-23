package eg.seero.feature.booking.presentation

import eg.seero.feature.booking.data.BookingFixtures
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The cancel line's choice (MS-B1b): the server's deadline for FULL / NONE, "no free cancellation" when the quote says the
 * booking never had any (its instant is then the payment time, never shown), and nothing where a deadline means nothing.
 */
class CancelDeadlineTest {
    private val deadline = LocalDateTime(2026, 10, 7, 5, 0)

    @Test
    fun `an older server - no flag - FULL is until the deadline and NONE says it ended`() {
        assertEquals(CancelDeadline.Until(deadline), BookingFixtures.quote().cancelDeadline)
        assertEquals(CancelDeadline.Ended(deadline), BookingFixtures.quote(tier = "NONE", suggested = 0).cancelDeadline)
    }

    @Test
    fun `free cancellation true - the same as no flag`() {
        assertEquals(CancelDeadline.Until(deadline), BookingFixtures.quote(freeCancellation = true).cancelDeadline)
        assertEquals(
            CancelDeadline.Ended(deadline),
            BookingFixtures.quote(tier = "NONE", suggested = 0, freeCancellation = true).cancelDeadline,
        )
    }

    @Test
    fun `no free cancellation - NONE says so - no time`() {
        assertEquals(
            CancelDeadline.NoFreeCancellation,
            BookingFixtures.quote(tier = "NONE", suggested = 0, freeCancellation = false).cancelDeadline,
        )
    }

    @Test
    fun `no free cancellation - a called-off date still gives everything back - no line`() {
        assertNull(BookingFixtures.quote(tier = "CALLED_OFF", freeCancellation = false).cancelDeadline)
    }

    @Test
    fun `a FULL quote flagged with no free cancellation - which the server never sends - shows no line rather than a past time`() {
        assertNull(BookingFixtures.quote(freeCancellation = false).cancelDeadline)
    }

    @Test
    fun `not paid - no line either way`() {
        assertNull(BookingFixtures.quote(tier = "NOT_PAID", suggested = 0).cancelDeadline)
        assertNull(BookingFixtures.quote(tier = "NOT_PAID", suggested = 0, freeCancellation = false).cancelDeadline)
    }
}
