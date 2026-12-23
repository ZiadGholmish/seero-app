package eg.seero.feature.tripdetails.presentation

import eg.seero.feature.tripdetails.model.PolicyDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** MS-M1: the trip page states the server's window, in days, falling back to an older server's hours. */
class CancellationWindowTest {
    @Test
    fun `days from the server win over its hours`() =
        assertEquals(CancellationWindow.Days(5), PolicyDto(freeCancellationHours = 72, freeCancellationDays = 5).cancellationWindow())

    @Test
    fun `zero days is no free cancellation`() =
        assertEquals(CancellationWindow.None, PolicyDto(freeCancellationHours = 0, freeCancellationDays = 0).cancellationWindow())

    @Test
    fun `an older server's whole-day hours read as days`() =
        assertEquals(CancellationWindow.Days(3), PolicyDto(freeCancellationHours = 72).cancellationWindow())

    @Test
    fun `an older server's zero hours is no free cancellation`() =
        assertEquals(CancellationWindow.None, PolicyDto(freeCancellationHours = 0).cancellationWindow())

    @Test
    fun `hours that are not whole days stay hours`() =
        assertEquals(CancellationWindow.Hours(30), PolicyDto(freeCancellationHours = 30).cancellationWindow())

    @Test
    fun `nothing is stated without a window`() = assertNull(PolicyDto(maxPartySize = 6).cancellationWindow())

    @Test
    fun `a negative value is not stated`() {
        assertNull(PolicyDto(freeCancellationDays = -1).cancellationWindow())
        assertNull(PolicyDto(freeCancellationHours = -24).cancellationWindow())
    }
}
