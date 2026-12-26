package eg.seero.core.database

import androidx.room3.withReadTransaction
import androidx.room3.withWriteTransaction
import eg.seero.core.database.room.BookingDetailEntity
import eg.seero.core.database.room.BookingListEntity
import eg.seero.core.database.room.BookingSummaryEntity
import eg.seero.core.database.room.EPOCH_ROW
import eg.seero.core.database.room.OWNER_ACCOUNT
import eg.seero.core.database.room.SeeroDatabase
import eg.seero.core.database.room.StoreEpochEntity
import eg.seero.core.database.room.TicketCodeEntity
import eg.seero.core.database.room.TripSnapshotEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

/**
 * [BookingStore] and [TicketCodeStore] on Room, one object over one database (MO-M2 folded the codes in, so a sync drops a
 * code in the same transaction that shows its booking cancelled or moved). Every write that keeps a server answer runs in
 * one write transaction that first checks the epoch, so a [clearAccount] (which bumps it in its own transaction) either
 * runs before the write, and the write is refused, or after it, and removes what it wrote: never a row (or a code) of the
 * account that left surviving the clear.
 *
 * [pastRetentionDays]: a booking is kept until that many days after its trip's last day (Cairo calendar, the trips'
 * own), then pruned with its trip's text once nothing else refers to it.
 */
internal class RoomBookingStore(
    private val database: SeeroDatabase,
    private val pastRetentionDays: Int = DEFAULT_PAST_RETENTION_DAYS,
    private val clock: Clock = Clock.System,
) : BookingStore,
    TicketCodeStore {
    private val dao = database.bookings()

    override suspend fun epoch(): StoreEpoch = StoreEpoch(dao.epoch() ?: 0L)

    override suspend fun list(list: String): StoredList? {
        val state = dao.listState(OWNER_ACCOUNT, list) ?: return null
        return StoredList(
            rows = dao.summaries(OWNER_ACCOUNT, list).map { it.stored() },
            etag = state.etag,
            fetchedAt = Instant.fromEpochMilliseconds(state.fetchedAtMillis),
            totalItems = state.totalItems,
            pages = state.pages,
            language = state.language,
        )
    }

    override fun observeRows(list: String): Flow<List<StoredBooking>> =
        dao.observeSummaries(OWNER_ACCOUNT, list).map { rows -> rows.map { it.stored() } }

    override suspend fun saveListPages(
        list: String,
        pages: List<ListPage>,
        trips: List<TripSnapshot>,
        epoch: StoreEpoch,
    ): Boolean =
        writeIfCurrent(epoch) {
            droppingOutdatedCodes { pages.forEach { keepPage(list, it) } }
            trips.forEach { keepTrip(it) }
            if (list == UPCOMING_LIST) dropCodesNotListed(pages)
            pruneLocked()
            true
        }

    /**
     * [write] changes what is kept of the bookings; a code they then say boards nobody goes with it, in the same transaction:
     * its booking is no ticket any more, or was moved to another day or bus since the code was confirmed ([outdatedBy],
     * [leftOnAnotherBus]).
     */
    private suspend fun droppingOutdatedCodes(write: suspend () -> Unit) {
        val before = dao.codes(OWNER_ACCOUNT).associate { it.ref to latestAnswer(keptDetail(it.ref), keptRow(it.ref)) }
        write()
        dao.codes(OWNER_ACCOUNT).map { it.stored() }.forEach { code ->
            val details = keptDetail(code.ref)
            val row = keptRow(code.ref)
            if (code.outdatedBy(details, row) || code.leftOnAnotherBus(before[code.ref], latestAnswer(details, row))) {
                dao.deleteCode(OWNER_ACCOUNT, code.ref)
            }
        }
    }

    /**
     * Upcoming read whole, from its first page to its last, lists every booking that still has a bus ahead: a kept code for
     * a booking it does not list was cancelled (or moved into the past) since. A partial read (a capped one) proves nothing.
     */
    private suspend fun dropCodesNotListed(pages: List<ListPage>) {
        val first = pages.firstOrNull()?.takeIf { it.page == FIRST_PAGE } ?: return
        val last = pages.last()
        if (last.rows.isNotEmpty() && last.page + 1 < last.pages) return
        dao.deleteCodesNotIn(OWNER_ACCOUNT, pages.flatMap { page -> page.rows.map { it.ref } }, first.fetchedAt.toEpochMilliseconds())
    }

    private suspend fun keepPage(
        list: String,
        page: ListPage,
    ) {
        val first = page.page == FIRST_PAGE
        val start =
            if (first) {
                dao.deleteSummaries(OWNER_ACCOUNT, list)
                0
            } else {
                (dao.lastPosition(OWNER_ACCOUNT, list) ?: -1) + 1
            }
        dao.insertSummaries(
            page.rows.mapIndexed { index, row ->
                BookingSummaryEntity(
                    owner = OWNER_ACCOUNT,
                    list = list,
                    ref = row.ref,
                    position = start + index,
                    status = row.status,
                    lastDay = row.lastDay.toString(),
                    tripSlug = row.tripSlug,
                    json = row.json,
                )
            },
        )
        val kept = dao.listState(OWNER_ACCOUNT, list)
        dao.upsertListState(
            BookingListEntity(
                owner = OWNER_ACCOUNT,
                list = list,
                // The tag names the first page's answer only; a later page keeps it, and its own answer counts for nothing.
                etag = if (first) page.etag else kept?.etag,
                language = page.language,
                fetchedAtMillis = if (first || kept == null) page.fetchedAt.toEpochMilliseconds() else kept.fetchedAtMillis,
                totalItems = page.totalItems,
                pages = page.pages,
            ),
        )
    }

    override suspend fun confirmList(
        list: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean =
        writeIfCurrent(epoch) {
            var kept = false
            droppingOutdatedCodes { kept = dao.touchList(OWNER_ACCOUNT, list, fetchedAt.toEpochMilliseconds()) > 0 }
            kept
        }

    override suspend fun detail(ref: String): StoredDetail? =
        database.withReadTransaction { keptDetail(ref)?.takeIf { newestBooking(it, keptRow(ref)) == it } }

    private suspend fun keptDetail(ref: String): StoredDetail? =
        dao.detail(OWNER_ACCOUNT, ref)?.let {
            StoredDetail(
                booking = StoredBooking(it.ref, it.status, LocalDate.parse(it.lastDay), it.tripSlug, it.json),
                etag = it.etag,
                fetchedAt = Instant.fromEpochMilliseconds(it.fetchedAtMillis),
                language = it.language,
            )
        }

    override suspend fun summary(ref: String): StoredDetail? = database.withReadTransaction { keptRow(ref) }

    private suspend fun keptRow(ref: String): StoredDetail? {
        val row = dao.summary(OWNER_ACCOUNT, ref) ?: return null
        val list = dao.listState(OWNER_ACCOUNT, row.list) ?: return null
        return StoredDetail(
            row.stored(),
            etag = null,
            fetchedAt = Instant.fromEpochMilliseconds(list.fetchedAtMillis),
            language = list.language,
        )
    }

    override suspend fun saveDetail(
        detail: StoredDetail,
        trip: TripSnapshot?,
        epoch: StoreEpoch,
    ): Boolean =
        writeIfCurrent(epoch) {
            val booking = detail.booking
            val known = keptDetail(booking.ref)
            // Read before the details kept, which have the booking elsewhere: this answer is only late.
            if (known != null && known.booking.contradicts(booking) && latestAnswer(detail, known) == known) return@writeIfCurrent false
            droppingOutdatedCodes {
                dao.upsertDetail(
                    BookingDetailEntity(
                        owner = OWNER_ACCOUNT,
                        ref = booking.ref,
                        status = booking.status,
                        lastDay = booking.lastDay.toString(),
                        tripSlug = booking.tripSlug,
                        json = booking.json,
                        etag = detail.etag,
                        language = detail.language,
                        fetchedAtMillis = detail.fetchedAt.toEpochMilliseconds(),
                    ),
                )
                putInLists(detail)
            }
            trip?.let { keepTrip(it) }
            pruneLocked()
            true
        }

    /**
     * The same booking in My trips takes the details' answer too, so offline the list and the details agree (a cancel shows
     * cancelled in both). Its place in the list stays; the next list read reorders it if it moved. A row that is newer and
     * has the booking elsewhere stays.
     */
    private suspend fun putInLists(detail: StoredDetail) {
        val booking = detail.booking
        val row = keptRow(booking.ref) ?: return
        if (newestBooking(detail, row) != detail) return
        // Moved back later, the list would be what its tag names again while this row is not: ask for it whole.
        if (booking.contradicts(row.booking)) dao.forgetListTags(OWNER_ACCOUNT, booking.ref)
        dao.updateSummaries(OWNER_ACCOUNT, booking.ref, booking.status, booking.lastDay.toString(), booking.tripSlug, booking.json)
    }

    override suspend fun confirmDetail(
        ref: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean =
        writeIfCurrent(epoch) {
            var kept = false
            droppingOutdatedCodes { kept = dao.touchDetail(OWNER_ACCOUNT, ref, fetchedAt.toEpochMilliseconds()) > 0 }
            kept
        }

    override suspend fun forget(ref: String) {
        database.withWriteTransaction {
            dao.deleteDetail(OWNER_ACCOUNT, ref)
            dao.deleteSummary(OWNER_ACCOUNT, ref)
            dao.deleteCode(OWNER_ACCOUNT, ref)
            dao.pruneOrphanTrips()
        }
    }

    override suspend fun trip(slug: String): TripSnapshot? =
        dao.trip(OWNER_ACCOUNT, slug)?.let { TripSnapshot(it.slug, it.title, it.coverJson, it.itineraryJson, it.language) }

    override suspend fun clearAccount() {
        database.withWriteTransaction {
            dao.deleteAllSummaries(OWNER_ACCOUNT)
            dao.deleteAllListStates(OWNER_ACCOUNT)
            dao.deleteAllDetails(OWNER_ACCOUNT)
            dao.deleteAllTrips(OWNER_ACCOUNT)
            dao.deleteAllCodes(OWNER_ACCOUNT)
            // Bumped even with nothing to delete: a read for the account that left may still be on its way.
            dao.setEpoch(StoreEpochEntity(EPOCH_ROW, (dao.epoch() ?: 0L) + 1))
        }
    }

    // ---------- boarding codes (MO-M2) ----------

    /** Judged on reading too: a phone from before ML-M3 may hold a code its newer My trips row has outdated, or the reverse. */
    override suspend fun code(ref: String): StoredTicketCode? =
        database.withReadTransaction { keptCode(ref)?.takeUnless { it.outdatedBy(keptDetail(ref), keptRow(ref)) } }

    private suspend fun keptCode(ref: String): StoredTicketCode? = dao.code(OWNER_ACCOUNT, ref)?.stored()

    private fun TicketCodeEntity.stored() =
        StoredTicketCode(
            ref = ref,
            qrPayload = qrPayload,
            validFrom = validFrom,
            validUntil = validUntil,
            etag = etag,
            checkedAt = Instant.fromEpochMilliseconds(checkedAtMillis),
            skew = skewMillis.milliseconds,
        )

    override suspend fun saveCode(
        code: StoredTicketCode,
        epoch: StoreEpoch,
    ): Boolean {
        val day = code.day ?: return false
        val until = instantOrNull(code.validUntil) ?: return false
        // Already over by the server's clock: nothing to keep (the prune would only drop it again).
        if (until <= clock.now() + code.skew) return false
        return writeIfCurrent(epoch) {
            // The booking as kept says this code is stale (cancelled, or moved off its day): the answer raced the sync that
            // dropped it, and must not bring it back. Later than the booking, it is the code of a move not read yet.
            if (code.outdatedBy(keptDetail(code.ref), keptRow(code.ref))) {
                false
            } else {
                dao.upsertCode(
                    TicketCodeEntity(
                        owner = OWNER_ACCOUNT,
                        ref = code.ref,
                        qrPayload = code.qrPayload,
                        validFrom = code.validFrom,
                        validUntil = code.validUntil,
                        validUntilMillis = until.toEpochMilliseconds(),
                        day = day.toString(),
                        etag = code.etag,
                        checkedAtMillis = code.checkedAt.toEpochMilliseconds(),
                        skewMillis = code.skew.inWholeMilliseconds,
                    ),
                )
                true
            }
        }
    }

    override suspend fun confirmCode(
        ref: String,
        etag: String?,
        checkedAt: Instant,
        skew: Duration,
        epoch: StoreEpoch,
    ): Boolean =
        writeIfCurrent(epoch) {
            dao.touchCode(OWNER_ACCOUNT, ref, etag, checkedAt.toEpochMilliseconds(), skew.inWholeMilliseconds) > 0
        }

    override suspend fun forgetCode(ref: String) {
        database.withWriteTransaction { dao.deleteCode(OWNER_ACCOUNT, ref) }
    }

    override suspend fun prune() {
        database.withWriteTransaction { pruneLocked() }
    }

    /** [write] only if no clear has run since [epoch] was read; false when one has (nothing written) or [write] says so. */
    private suspend fun writeIfCurrent(
        epoch: StoreEpoch,
        write: suspend () -> Boolean,
    ): Boolean =
        database.withWriteTransaction {
            (dao.epoch() ?: 0L) == epoch.value && write()
        }

    /**
     * A trip's text from a booking: a newer one replaces it, except that a My trips row (no day's plan) keeps the plan a
     * booking's details brought, in the same language; in another language the old plan would be the wrong one.
     */
    private suspend fun keepTrip(trip: TripSnapshot) {
        val kept = dao.trip(OWNER_ACCOUNT, trip.slug)
        val itinerary = trip.itineraryJson ?: kept?.itineraryJson?.takeIf { kept.language == trip.language }
        dao.upsertTrip(
            TripSnapshotEntity(
                owner = OWNER_ACCOUNT,
                slug = trip.slug,
                title = trip.title ?: kept?.title?.takeIf { kept.language == trip.language },
                coverJson = trip.coverJson ?: kept?.coverJson,
                itineraryJson = itinerary,
                language = trip.language,
            ),
        )
    }

    private suspend fun pruneLocked() {
        val before = (today() - DatePeriod(days = pastRetentionDays)).toString()
        dao.pruneSummaries(before)
        dao.pruneDetails(before)
        dao.pruneOrphanTrips()
        dao.pruneCodes(clock.now().toEpochMilliseconds())
    }

    private fun today(): LocalDate = clock.now().toLocalDateTime(TRIPS_TIME_ZONE).date

    private fun BookingSummaryEntity.stored() = StoredBooking(ref, status, LocalDate.parse(lastDay), tripSlug, json)

    private companion object {
        const val FIRST_PAGE = 0
    }
}

/** How long a booking is kept after its trip's last day (PLAN MO-M1: "past trips pruned after N days, default 30"). */
const val DEFAULT_PAST_RETENTION_DAYS = 30
