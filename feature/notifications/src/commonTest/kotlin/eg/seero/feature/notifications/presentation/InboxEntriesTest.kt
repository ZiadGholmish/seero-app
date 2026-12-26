package eg.seero.feature.notifications.presentation

import eg.seero.feature.notifications.data.InboxOwner
import eg.seero.feature.notifications.data.LoadedNotification
import eg.seero.feature.notifications.data.NotificationFixtures.item
import eg.seero.feature.notifications.model.NotificationTargetDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/** Each type's page (handoff §3's table, and the decisions for the types added since). */
class InboxEntriesTest {
    private fun target(
        type: String,
        kind: String,
        id: String = "BRL-7K4M2X9P",
        slug: String? = null,
    ) = LoadedNotification(
        item("n", type = type, target = NotificationTargetDto(kind = kind, id = id, tripSlug = slug)),
        1,
        InboxOwner.Account,
    ).toItem(InboxEdits())
        .target

    @Test
    fun `targets by kind - unknown types and kinds degrade to a plain item`() {
        assertEquals(AlertTarget.Booking("BRL-7K4M2X9P"), target("booking_confirmed", "booking"))
        assertEquals(AlertTarget.Booking("BRL-7K4M2X9P"), target("trip_reminder", "booking"))
        assertNull(target("hold_expiring", "hold"), "no hold page from an id: the hold screen needs its deadline and total")
        // M6-M1: the booking's details tell it as it is now (cancelled, called off), so these open them too.
        assertEquals(AlertTarget.Booking("BRL-7K4M2X9P"), target("booking_cancelled", "booking"))
        assertEquals(AlertTarget.Booking("BRL-7K4M2X9P"), target("booking_refund", "booking"))
        assertEquals(AlertTarget.Booking("BRL-7K4M2X9P"), target("booking_changed", "booking"))
        // MR-M1: a booking moved to another date opens its details, which read its new code.
        assertEquals(AlertTarget.Booking("BRL-7K4M2X9P"), target("booking_date_changed", "booking"))
        assertEquals(AlertKind.BookingDateChanged, AlertKind.of("booking_date_changed"))
        assertEquals(AlertTarget.Trip("burullus-dawn"), target("broadcast", "trip", id = "burullus-dawn", slug = "burullus-dawn"))
        assertEquals(AlertTarget.Review("r-1"), target("review_approved", "review", id = "r-1"))
        assertNull(target("broadcast", "none", id = "b-1"))
        assertNull(target("booking_confirmed", "a_kind_from_later"))
        assertEquals(AlertKind.Other, AlertKind.of("a_type_from_later"))
    }

    @Test
    fun `too few bookings - the traveller's items open the choice - a host's their date - ML-M1`() {
        listOf("booking_date_choice", "booking_date_choice_reminder").forEach {
            assertEquals(AlertTarget.DateChoice("BRL-7K4M2X9P"), target(it, "booking"), it)
        }
        val host = listOf("below_minimum", "kept_running", "choice_sent", "hand_booked_left", "run_anyway", "called_off")
        host.map { "host_date_$it" }.forEach {
            assertEquals(AlertTarget.HostDate("d-1"), target(it, "host_departure", id = "d-1"), it)
            assertNotEquals(AlertKind.Other, AlertKind.of(it), it)
        }
        // A host's notice added later still names its date, so it still opens it.
        assertEquals(AlertTarget.HostDate("d-1"), target("host_date_from_later", "host_departure", id = "d-1"))
    }

    @Test
    fun `a moved date opens on its new date without saying a place opened`() {
        val moved =
            LoadedNotification(
                item(
                    "n",
                    type = "waitlist_date_moved",
                    target =
                        NotificationTargetDto(
                            kind = "trip_date",
                            id = "d",
                            tripSlug = "burullus-dawn",
                            departureId = "d",
                            date = "2026-11-07",
                        ),
                ),
                1,
                InboxOwner.Account,
            ).toItem(InboxEdits())

        assertEquals(AlertTarget.Trip("burullus-dawn", date = "2026-11-07", placeOpened = false), moved.target)
    }

    @Test
    fun `edits - by hand wins over mark all - and mark all holds only for the reads it saw`() {
        val unread = item("n")
        val all = InboxEdits(allReadUpTo = 2)

        assertEquals(true, LoadedNotification(unread, 2, InboxOwner.Account).toItem(all).read)
        assertEquals(false, LoadedNotification(unread, 3, InboxOwner.Account).toItem(all).read, "a later read shows the server's state")
        assertEquals(false, LoadedNotification(unread, 2, InboxOwner.Account).toItem(all.copy(read = mapOf("n" to false))).read)
    }
}
