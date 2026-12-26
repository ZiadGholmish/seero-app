package eg.seero.push

import eg.seero.deeplink.PushPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which pushes a tap opens by their `ref` (M3-M7 hold reminder; M6-M1 a booking's push) or `assignmentId` (MG-M2). */
class PushOpenedTest {
    @Test
    fun `a hold reminder and a booking's push keep their ref - any other push drops it`() {
        assertEquals(REF, refToOpen("hold_expiring", REF))
        assertEquals(REF, refToOpen("booking_cancelled", REF))
        assertEquals(REF, refToOpen("booking_changed", REF))
        assertEquals(REF, refToOpen("booking_date_changed", REF), "MR-M1: a booking moved to another date")
        assertEquals(REF, refToOpen("host_message", REF))
        assertNull(refToOpen("broadcast", REF))
        assertNull(refToOpen("booking_refund", REF), "the contract sends no booking_refund push")
        assertNull(refToOpen(null, REF))
        assertNull(refToOpen("booking_cancelled", null))
    }

    @Test
    fun `a guide_assignment push keeps its assignment id - any other push drops it - MG-M2`() {
        assertEquals(ASSIGNMENT, assignmentToOpen("guide_assignment", ASSIGNMENT))
        assertNull(assignmentToOpen("booking_changed", ASSIGNMENT))
        assertNull(assignmentToOpen(null, ASSIGNMENT))
        assertNull(assignmentToOpen("guide_assignment", null))
    }

    @Test
    fun `too few bookings - the traveller's choice - a host's date - the guide's assignments - ML-M1`() {
        listOf("booking_date_choice", "booking_date_choice_reminder").forEach { type ->
            assertEquals(REF, refToOpen(type, REF), type)
            assertEquals(PushPage.DateChoice(REF), pushPage(type, REF, null), type)
        }
        listOf(
            "host_date_below_minimum",
            "host_date_kept_running",
            "host_date_choice_sent",
            "host_date_hand_booked_left",
            "host_date_run_anyway",
            "host_date_called_off",
        ).forEach { type ->
            assertEquals(DEPARTURE, departureToOpen(type, DEPARTURE), type)
            assertEquals(PushPage.HostDate(DEPARTURE), pushPage(type, null, DEPARTURE), type)
        }
        assertEquals(DEPARTURE, departureToOpen("crew_date_called_off", DEPARTURE))
        assertEquals(PushPage.GuideAssignments, pushPage("crew_date_called_off", null, DEPARTURE))
    }

    @Test
    fun `a push type this build does not know - or one without its id - names no page`() {
        assertNull(pushPage("host_date_from_later", REF, DEPARTURE))
        assertNull(departureToOpen("host_date_from_later", DEPARTURE))
        assertNull(pushPage(null, REF, DEPARTURE))
        assertNull(pushPage("booking_date_choice", null, DEPARTURE))
        assertNull(pushPage("host_date_choice_sent", REF, null))
    }

    private companion object {
        const val ASSIGNMENT = "7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d"
        const val DEPARTURE = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e"
        const val REF = "BRL-7K4M2X9P"
    }
}
