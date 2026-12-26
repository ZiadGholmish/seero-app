package eg.seero.core.database

import eg.seero.core.database.room.SeeroDatabase
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The boarding codes kept in the bookings' database (MO-M2), on a real Room database with the platform's driver: kept per
 * sign-in (a clear drops them and refuses a late write), dropped by the sync that shows their booking cancelled, moved or
 * gone, and pruned once their day is over by the server's clock.
 */
class TicketCodeStoreTest : DatabaseTest() {
    private val database: SeeroDatabase = inMemoryDatabase()
    private val store = RoomBookingStore(database, pastRetentionDays = 30, clock = FixedClock(NOW))

    @AfterTest
    fun close() = database.close()

    @Test
    fun `a code is kept with its tag - clock and skew - and a 304 makes it current again`() =
        runTest {
            assertTrue(store.saveCode(code(), store.epoch()))
            assertEquals(code(), store.code(REF))

            val later = Instant.parse("2026-11-19T11:00:00Z")
            assertTrue(store.confirmCode(REF, code().etag, later, skew = 3.minutes, epoch = store.epoch()))

            val kept = assertNotNull(store.code(REF))
            assertEquals(later, kept.checkedAt)
            assertEquals(3.minutes, kept.skew)
            assertEquals(code().qrPayload, kept.qrPayload, "a 304 changes nothing else")
            assertFalse(store.confirmCode("BRL-NONE", code().etag, later, Duration.ZERO, store.epoch()), "nothing kept to confirm")
        }

    /** ML-M1: when a code was confirmed decides whether a move left it behind, so a late 304 must not date another code. */
    @Test
    fun `a 304 about a code replaced meanwhile says nothing about the new one`() =
        runTest {
            store.saveCode(code(), store.epoch())

            val later = Instant.parse("2026-11-19T11:00:00Z")
            assertFalse(store.confirmCode(REF, "W/\"replaced\"", later, skew = 3.minutes, epoch = store.epoch()))

            assertEquals(code(), store.code(REF))
        }

    @Test
    fun `signing out drops every code - and refuses one read for the account that left`() =
        runTest {
            val before = store.epoch()
            store.saveCode(code(), before)

            store.clearAccount()

            assertNull(store.code(REF))
            assertFalse(store.saveCode(code(), before), "fetched before the sign-out: not kept for the next account")
            assertFalse(store.confirmCode(REF, code().etag, ANSWERED, Duration.ZERO, before))
            assertNull(store.code(REF))
        }

    @Test
    fun `a list showing the booking cancelled drops its code at once`() =
        runTest {
            val epoch = store.epoch()
            store.saveCode(code(), epoch)
            store.saveCode(code("BRL-B"), epoch)

            store.saveListPage(UPCOMING_LIST, page(0, row(REF, status = "CANCELLED"), row("BRL-B")), emptyList(), epoch)

            assertNull(store.code(REF))
            assertNotNull(store.code("BRL-B"), "still CONFIRMED on its day")
        }

    @Test
    fun `a booking moved to another day loses its code - a new time on the same day does not`() =
        runTest {
            val epoch = store.epoch()
            store.saveCode(code(), epoch)
            store.saveCode(code("BRL-B"), epoch)

            store.saveListPage(UPCOMING_LIST, page(0, row(REF, date = "2026-11-28"), row("BRL-B", time = "07:30")), emptyList(), epoch)

            assertNull(store.code(REF), "the code binds the day")
            assertNotNull(store.code("BRL-B"), "it binds the day, not the hour")
        }

    @Test
    fun `a whole Upcoming read drops the code of a booking it no longer lists - unless the code is newer than the list`() =
        runTest {
            val epoch = store.epoch()
            store.saveCode(code(), epoch)
            store.saveCode(code("BRL-NEW", checkedAt = ANSWERED + 1.minutes), epoch)

            store.saveListPage(UPCOMING_LIST, page(0, row("BRL-B")), emptyList(), epoch)

            assertNull(store.code(REF), "gone from Upcoming: cancelled since")
            assertNotNull(store.code("BRL-NEW"), "answered after the list was: a booking the list did not have yet")
        }

    @Test
    fun `an empty whole Upcoming read drops every code older than it`() =
        runTest {
            val epoch = store.epoch()
            store.saveCode(code(), epoch)
            store.saveCode(code("BRL-NEW", checkedAt = ANSWERED + 1.minutes), epoch)

            store.saveListPage(UPCOMING_LIST, page(0), emptyList(), epoch)

            assertNull(store.code(REF), "nothing ahead any more: no code to keep")
            assertNotNull(store.code("BRL-NEW"), "answered after the list was")
        }

    @Test
    fun `a partial Upcoming read or the Past list drops nothing it does not list`() =
        runTest {
            val epoch = store.epoch()
            store.saveCode(code(), epoch)

            store.saveListPage(UPCOMING_LIST, page(0, row("BRL-B"), pages = 6), emptyList(), epoch)
            store.saveListPage("past", page(0, row("BRL-C", status = "COMPLETED")), emptyList(), epoch)

            assertNotNull(store.code(REF))
        }

    @Test
    fun `a booking's details showing it cancelled drop its code - forgetting the booking drops it too`() =
        runTest {
            val epoch = store.epoch()
            store.saveCode(code(), epoch)
            store.saveCode(code("BRL-B"), epoch)

            store.saveDetail(StoredDetail(row(REF, status = "CANCELLED"), "W/\"d\"", ANSWERED, "ar"), null, epoch)
            store.forget("BRL-B")

            assertNull(store.code(REF))
            assertNull(store.code("BRL-B"))
        }

    /** ML-M1: in one transaction, so the app killed right after a booking read again leaves no old code beside its new date. */
    @Test
    fun `a booking's details showing it on another day drop its code with the same write`() =
        runTest {
            val epoch = store.epoch()
            store.saveDetail(StoredDetail(row(REF), "W/\"d\"", ANSWERED, "ar"), null, epoch)
            store.saveCode(code(), epoch)

            store.saveDetail(StoredDetail(row(REF, date = "2026-11-28"), "W/\"e\"", ANSWERED, "ar"), null, epoch)

            assertNull(store.code(REF))
        }

    @Test
    fun `a code answered after its booking was kept cancelled or moved is not kept`() =
        runTest {
            val epoch = store.epoch()
            store.saveDetail(StoredDetail(row(REF, status = "CANCELLED"), null, ANSWERED, "ar"), null, epoch)
            store.saveDetail(StoredDetail(row("BRL-B", date = "2026-11-28"), null, ANSWERED, "ar"), null, epoch)

            assertFalse(store.saveCode(code(), epoch))
            assertFalse(store.saveCode(code("BRL-B"), epoch))
            assertNull(store.code(REF))
            assertNull(store.code("BRL-B"))
        }

    @Test
    fun `a code whose day is over by the server's clock is neither kept nor left behind`() =
        runTest {
            val epoch = store.epoch()
            // The phone says 12:00 on the 19th; a skew of three days puts the server past the code's day (the 21st, Cairo).
            assertFalse(store.saveCode(code(skew = 3.hours * 24), epoch))
            assertNull(store.code(REF))

            // Kept while good, then pruned by the next write once the server's clock is past its day.
            store.saveCode(code("BRL-B"), epoch)
            store.saveCode(code("BRL-OLD", validFrom = "2026-11-19T00:00:00+02:00", validUntil = "2026-11-20T00:00:00+02:00"), epoch)
            store.confirmCode("BRL-OLD", code("BRL-OLD").etag, ANSWERED, skew = 12.hours, epoch = epoch)
            store.prune()

            assertNull(store.code("BRL-OLD"), "server time 22:00Z on the 19th: the 20th has begun in Cairo")
            assertNotNull(store.code("BRL-B"))
        }

    @Test
    fun `a code with a validity that does not parse is not kept`() =
        runTest {
            assertFalse(store.saveCode(code(validFrom = "soon"), store.epoch()))
            assertNull(store.code(REF))
        }

    private fun code(
        ref: String = REF,
        validFrom: String = "2026-11-21T00:00:00+02:00",
        validUntil: String = "2026-11-22T00:00:00+02:00",
        checkedAt: Instant = FETCHED,
        skew: Duration = 2.minutes,
    ) = StoredTicketCode(ref, "AQEBmafCWx58PZ8$ref", validFrom, validUntil, etag = "W/\"t-$ref\"", checkedAt = checkedAt, skew = skew)

    private fun row(
        ref: String,
        status: String = "CONFIRMED",
        date: String = "2026-11-21",
        time: String = "05:00",
    ) = StoredBooking(
        ref,
        status,
        LocalDate.parse(date),
        "dawn",
        """{"ref":"$ref","status":"$status","date":"$date","departure":{"timeLocal":"$time"}}""",
    )

    private fun page(
        number: Int,
        vararg rows: StoredBooking,
        pages: Int = 1,
    ) = ListPage(number, rows.toList(), etag = null, fetchedAt = ANSWERED, totalItems = rows.size.toLong(), pages = pages, language = "ar")

    private class FixedClock(
        private val now: Instant,
    ) : Clock {
        override fun now(): Instant = now
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"

        /** 12:00 in Cairo on 2026-11-19. */
        val NOW: Instant = Instant.parse("2026-11-19T10:00:00Z")
        val ANSWERED: Instant = Instant.parse("2026-11-19T09:58:00Z")

        /** When the codes were fetched, by the server's clock: before the lists in these tests were answered. */
        val FETCHED: Instant = Instant.parse("2026-11-19T08:00:00Z")
    }
}
