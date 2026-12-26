package eg.seero.feature.booking.data

import eg.seero.core.database.BookingStore
import eg.seero.core.database.ListPage
import eg.seero.core.database.StoreEpoch
import eg.seero.core.database.StoredDetail
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.database.TicketCodeStore
import eg.seero.core.database.TripSnapshot
import eg.seero.core.database.latestAnswer
import eg.seero.core.database.leftOnAnotherBus
import eg.seero.core.database.newestBooking
import eg.seero.core.database.outdatedBy
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The bookings and their codes as one store in memory (ML-M3), judged by the real store's own rule: [FakeBookingStore] and
 * [MemoryTicketCodes] apart keep whatever they are given. That Room follows the rule is core:database's to test.
 */
internal class KeptOnPhone(
    private val bookings: FakeBookingStore = FakeBookingStore(),
    val codes: MemoryTicketCodes = MemoryTicketCodes(),
) : BookingStore by bookings,
    TicketCodeStore {
    override suspend fun epoch(): StoreEpoch = bookings.epoch()

    private fun details(ref: String): StoredDetail? = bookings.details[ref]

    override suspend fun summary(ref: String): StoredDetail? =
        bookings.lists.values
            .sortedByDescending { it.fetchedAt }
            .firstNotNullOfOrNull { list ->
                list.rows.firstOrNull { it.ref == ref }?.let { StoredDetail(it, null, list.fetchedAt, list.language) }
            }

    override suspend fun detail(ref: String): StoredDetail? = details(ref)?.takeIf { newestBooking(it, summary(ref)) == it }

    override suspend fun code(ref: String): StoredTicketCode? = codes.code(ref)?.takeUnless { it.outdatedBy(details(ref), summary(ref)) }

    override suspend fun saveCode(
        code: StoredTicketCode,
        epoch: StoreEpoch,
    ): Boolean = epoch == epoch() && !code.outdatedBy(details(code.ref), summary(code.ref)) && codes.saveCode(code, codes.epoch())

    override suspend fun confirmCode(
        ref: String,
        etag: String?,
        checkedAt: Instant,
        skew: Duration,
        epoch: StoreEpoch,
    ): Boolean = epoch == epoch() && codes.confirmCode(ref, etag, checkedAt, skew, codes.epoch())

    override suspend fun forgetCode(ref: String) = codes.forgetCode(ref)

    /** Delegation would send the interface's default to [bookings], past the judging below. */
    override suspend fun saveListPage(
        list: String,
        page: ListPage,
        trips: List<TripSnapshot>,
        epoch: StoreEpoch,
    ): Boolean = saveListPages(list, listOf(page), trips, epoch)

    override suspend fun saveListPages(
        list: String,
        pages: List<ListPage>,
        trips: List<TripSnapshot>,
        epoch: StoreEpoch,
    ): Boolean = judgingCodes { bookings.saveListPages(list, pages, trips, epoch) }

    override suspend fun confirmList(
        list: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean = judgingCodes { bookings.confirmList(list, fetchedAt, epoch) }

    override suspend fun saveDetail(
        detail: StoredDetail,
        trip: TripSnapshot?,
        epoch: StoreEpoch,
    ): Boolean {
        val ref = detail.booking.ref
        val known = details(ref)
        if (known != null && newestBooking(detail, known) == known && known != detail) return false
        return judgingCodes {
            if (newestBooking(detail, summary(ref)) == detail) {
                bookings.saveDetail(detail, trip, epoch)
            } else {
                bookings.details[ref] = detail
                true
            }
        }
    }

    override suspend fun confirmDetail(
        ref: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean = judgingCodes { bookings.confirmDetail(ref, fetchedAt, epoch) }

    override suspend fun clearAccount() {
        bookings.clearAccount()
        codes.clear()
    }

    private suspend fun judgingCodes(write: suspend () -> Boolean): Boolean {
        val before = codes.codes.keys.associateWith { latestAnswer(details(it), summary(it)) }
        return write().also {
            codes.codes.values.toList().forEach { code ->
                val row = summary(code.ref)
                val after = latestAnswer(details(code.ref), row)
                if (code.outdatedBy(details(code.ref), row) || code.leftOnAnotherBus(before[code.ref], after)) codes.forgetCode(code.ref)
            }
        }
    }
}
