package eg.seero.core.database

import eg.seero.core.database.room.OWNER_ACCOUNT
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

    // ---------- ML-M3: the later answer is right, whichever of the details, the list and the code it is ----------

    @Test
    fun `15 - moved to another day by staff - the list says so - the new code is kept beside the old details`() =
        runTest {
            val epoch = store.epoch()
            store.saveDetail(details(REF, at = FETCHED), null, epoch)
            store.saveCode(code(), epoch)

            store.saveListPage(UPCOMING_LIST, page(0, row(REF, date = MOVED)), emptyList(), epoch)
            assertNull(store.code(REF), "the old day's")
            assertNull(store.detail(REF), "outdated: the list's row is what is known")
            assertEquals(MOVED, departureDayOf(assertNotNull(store.summary(REF)).booking.json).toString())

            assertTrue(store.saveCode(moved(checkedAt = ANSWERED), epoch))
            assertEquals(moved(checkedAt = ANSWERED), store.code(REF))
            assertFalse(store.saveCode(code(), epoch), "the old code's answer arriving late")
            assertFalse(store.saveCode(code(checkedAt = ANSWERED), epoch), "nor one of the list's own second")
            assertEquals(MOVED, store.code(REF)?.day.toString())
        }

    /** What a phone may hold from the published version: details, a list read since, and the code it refused never kept. */
    @Test
    fun `an old booking kept beside a newer row - a 304 for the list is enough for the new code`() =
        runTest {
            val epoch = store.epoch()
            store.saveListPage(UPCOMING_LIST, page(0, row(REF, date = MOVED)), emptyList(), epoch)
            store.saveDetail(details(REF, at = FETCHED), null, epoch)
            assertNull(store.detail(REF), "read before the list")
            assertEquals(MOVED, departureDayOf(assertNotNull(store.summary(REF)).booking.json).toString(), "nor put into its row")

            assertTrue(store.confirmList(UPCOMING_LIST, ANSWERED + 1.minutes, epoch))
            assertTrue(store.saveCode(moved(checkedAt = ANSWERED + 1.minutes), epoch))
        }

    @Test
    fun `a code answered later than the booking kept is of a move not read yet - it stays through late answers`() =
        runTest {
            val epoch = store.epoch()
            store.saveDetail(details(REF), null, epoch)
            val new = moved(checkedAt = ANSWERED + 1.minutes)
            assertTrue(store.saveCode(new, epoch))

            store.saveListPage(UPCOMING_LIST, page(0, row(REF)), emptyList(), epoch)
            store.saveDetail(details(REF), null, epoch)
            assertEquals(new, store.code(REF), "both older than the code")

            store.saveDetail(details(REF, MOVED, at = ANSWERED + 2.minutes), null, epoch)
            assertEquals(new, store.code(REF), "the move, read")
            assertFalse(store.saveDetail(details(REF), null, epoch), "the old day, late")
            assertEquals(MOVED, departureDayOf(assertNotNull(store.detail(REF)).booking.json).toString())
            assertEquals(new, store.code(REF))
        }

    /** The published version judged a code by the details alone, so it could keep one its newer list had outdated. */
    @Test
    fun `a code the published version left beside a newer row is not told`() =
        runTest {
            val epoch = store.epoch()
            store.saveListPage(UPCOMING_LIST, page(0, row(REF)).copy(fetchedAt = FETCHED), emptyList(), epoch)
            store.saveCode(code(), epoch)
            assertNotNull(store.code(REF))
            database.bookings().run {
                updateSummaries(OWNER_ACCOUNT, REF, "CONFIRMED", MOVED, "dawn", row(REF, date = MOVED).json)
                touchList(OWNER_ACCOUNT, UPCOMING_LIST, ANSWERED.toEpochMilliseconds())
            }
            assertNull(store.code(REF))
        }

    @Test
    fun `moved there and back - the details or the list confirmed again drop the code of the day between`() =
        runTest {
            val epoch = store.epoch()
            store.saveListPage(UPCOMING_LIST, page(0, row(REF)), emptyList(), epoch)
            store.saveDetail(details(REF), null, epoch)
            store.saveCode(moved(checkedAt = ANSWERED + 1.minutes), epoch)
            store.confirmList(UPCOMING_LIST, ANSWERED + 2.minutes, epoch)
            assertNull(store.code(REF), "by the list's 304")

            store.saveCode(moved(checkedAt = ANSWERED + 3.minutes), epoch)
            store.confirmDetail(REF, ANSWERED + 4.minutes, epoch)
            assertNull(store.code(REF), "by the details' 304")
        }

    @Test
    fun `a move written into the list's row takes its tag - else moved back it would be confirmed as it is not`() =
        runTest {
            val epoch = store.epoch()
            val listed = page(0, row(REF)).copy(etag = "W/\"first\"")
            store.saveListPage(UPCOMING_LIST, listed, emptyList(), epoch)
            store.saveDetail(details(REF), null, epoch)
            assertEquals("W/\"first\"", store.list(UPCOMING_LIST)?.etag, "the same booking: still what the tag names")

            store.saveDetail(details(REF, MOVED, at = ANSWERED + 1.minutes), null, epoch)
            assertNull(store.list(UPCOMING_LIST)?.etag)
        }

    @Test
    fun `moved to another bus of the day - its code goes unless confirmed since - no id is no move`() =
        runTest {
            val epoch = store.epoch()

            suspend fun after(
                from: String?,
                to: String?,
                checkedAt: Instant = FETCHED,
            ): StoredTicketCode? {
                store.forget(REF)
                store.saveDetail(StoredDetail(row(REF, bus = from), null, FETCHED, "ar"), null, epoch)
                store.saveCode(code(checkedAt = checkedAt), epoch)
                store.saveListPage(UPCOMING_LIST, page(0, row(REF, bus = to)), emptyList(), epoch)
                return store.code(REF)
            }
            assertNull(after("bus-1", "bus-2"))
            assertNotNull(after("bus-1", "bus-2", checkedAt = ANSWERED + 1.minutes))
            assertNotNull(after("bus-1", "bus-1"))
            assertNotNull(after(null, "bus-2"), "kept before departure ids")
            assertNotNull(after("bus-1", null))
        }

    @Test
    fun `cancelled by either answer - no code - however late it was confirmed`() =
        runTest {
            val epoch = store.epoch()
            store.saveDetail(details(REF), null, epoch)
            store.saveListPage(
                UPCOMING_LIST,
                page(0, row(REF, status = "CANCELLED")).copy(fetchedAt = ANSWERED + 1.minutes),
                emptyList(),
                epoch,
            )
            assertFalse(store.saveCode(code(checkedAt = ANSWERED + 2.minutes), epoch))
            assertNull(store.detail(REF))
            assertEquals("CANCELLED", store.summary(REF)?.booking?.status)
        }

    @Test
    fun `a trip that has run keeps its details - in both lists the newer row counts`() =
        runTest {
            val epoch = store.epoch()
            store.saveDetail(details(REF), null, epoch)
            store.saveListPage("past", page(0, row(REF, status = "COMPLETED")).copy(fetchedAt = ANSWERED + 1.minutes), emptyList(), epoch)
            assertNotNull(store.detail(REF), "they say more than the row")

            store.saveListPage(UPCOMING_LIST, page(0, row(REF, date = MOVED)).copy(fetchedAt = ANSWERED + 2.minutes), emptyList(), epoch)
            assertEquals("CONFIRMED", store.summary(REF)?.booking?.status)
            assertNull(store.detail(REF))
        }

    private fun moved(checkedAt: Instant) =
        code(validFrom = "${MOVED}T00:00:00+02:00", validUntil = "2026-11-29T00:00:00+02:00", checkedAt = checkedAt)

    private fun details(
        ref: String,
        date: String = "2026-11-21",
        at: Instant = ANSWERED,
    ) = StoredDetail(row(ref, date = date), "W/\"$date\"", at, "ar")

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
        bus: String? = null,
    ) = StoredBooking(
        ref,
        status,
        LocalDate.parse(date),
        "dawn",
        """{"ref":"$ref","status":"$status","date":"$date","departure":{"timeLocal":"$time"},"departureId":${bus?.let { "\"$it\"" }}}""",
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
        const val MOVED = "2026-11-28"

        /** 12:00 in Cairo on 2026-11-19. */
        val NOW: Instant = Instant.parse("2026-11-19T10:00:00Z")
        val ANSWERED: Instant = Instant.parse("2026-11-19T09:58:00Z")

        /** When the codes were fetched, by the server's clock: before the lists in these tests were answered. */
        val FETCHED: Instant = Instant.parse("2026-11-19T08:00:00Z")
    }
}
