package eg.seero.core.database

import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/**
 * The traveller's bookings as the server last answered them (MO-M1), so My trips, a booking's details and its trip's
 * text open with no signal. Plain values in and out: the rows hold the server's JSON as it came (openapi `Booking`), and
 * each feature decodes it with its own DTOs, so a field the server adds later needs no migration here.
 *
 * - **What is current is the server's to say.** Every stored answer carries its `ETag` and when the server last
 *   confirmed it ([StoredList.fetchedAt], [StoredDetail.fetchedAt], server time), so a screen can say "Last updated …"
 *   rather than pass it off as live.
 * - **One signed-in account at a time.** Rows are the signed-in account's; [clearAccount] drops them all when nobody is
 *   signed in (sign-out, account deletion, a refused refresh). A read made for the account that just left must not write
 *   its answer back for the next one: every write takes the [StoreEpoch] read before its request and is refused (false)
 *   once [clearAccount] has run since.
 * - **The later answer is right** (ML-M3): a booking's details and its My trips row are read apart, so after a move by staff
 *   or another phone they may contradict each other, and the one the server confirmed later counts ([newestBooking]).
 * - **Boarding codes follow their bookings** (MO-M2, [TicketCodeStore], the same object): a list or details write that
 *   shows a booking cancelled or moved drops its code in the same transaction; [clearAccount] and [forget] drop them too.
 * - **Past trips do not stay for ever.** Rows whose trip ended more than the retention ago are dropped ([prune], and on
 *   every write).
 */
interface BookingStore {
    /** The current epoch: read it before the request whose answer a write will keep. */
    suspend fun epoch(): StoreEpoch

    /** The list [list] (the contract's `upcoming` or `past`) as last kept, its rows in the server's order; null if never. */
    suspend fun list(list: String): StoredList?

    /**
     * [list]'s rows as kept, in the server's order, and again after every change to them (MV-M15: the My trips tab's
     * badge): a list read kept, a booking's details written into its rows ([saveDetail], a cancel), [forget],
     * [clearAccount]. Empty when nothing is kept.
     */
    fun observeRows(list: String): Flow<List<StoredBooking>>

    /**
     * Keeps a page of [list]: [page] 0 replaces the whole list (a booking gone from the server's answer is gone here
     * too); a later page is added after the rows kept. [trips] are the rows' trip texts. False when [epoch] is stale.
     */
    suspend fun saveListPage(
        list: String,
        page: ListPage,
        trips: List<TripSnapshot>,
        epoch: StoreEpoch,
    ): Boolean = saveListPages(list, listOf(page), trips, epoch)

    /**
     * Keeps [pages] of [list] in one transaction, in order, as [saveListPage] would one by one: a list read whole (several
     * pages) is kept all at once or not at all, so a read that fails half-way leaves the last complete list.
     */
    suspend fun saveListPages(
        list: String,
        pages: List<ListPage>,
        trips: List<TripSnapshot>,
        epoch: StoreEpoch,
    ): Boolean

    /** The server said the list is unchanged (304): it is current as of [fetchedAt]. False when [epoch] is stale. */
    suspend fun confirmList(
        list: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean

    /**
     * The booking [ref] as `getBooking` last answered it, or null: also when a list read since has it on another bus or day,
     * or cancelled, and [summary] is what is known of it ([newestBooking]).
     */
    suspend fun detail(ref: String): StoredDetail?

    /**
     * The booking [ref] as a My trips list last showed it (no cancellation, no itinerary), with its list's tag-less
     * state: [StoredDetail.etag] null, [StoredDetail.fetchedAt] when that list was last current; or null. The newer row of two.
     */
    suspend fun summary(ref: String): StoredDetail?

    /**
     * Keeps `getBooking`'s answer for [StoredBooking.ref], with its trip's text, and puts it in that booking's My trips rows
     * too (in place), so the list never contradicts the details offline. An answer older than what is kept does not replace
     * where that has the booking ([newestBooking]). False when nothing was kept: that, or [epoch] is stale.
     */
    suspend fun saveDetail(
        detail: StoredDetail,
        trip: TripSnapshot?,
        epoch: StoreEpoch,
    ): Boolean

    /** `getBooking` said [ref] is unchanged (304): current as of [fetchedAt]. False when [epoch] is stale or none is kept. */
    suspend fun confirmDetail(
        ref: String,
        fetchedAt: Instant,
        epoch: StoreEpoch,
    ): Boolean

    /** Forgets [ref] everywhere (the server says it is not this account's, or not there): it must not show offline. */
    suspend fun forget(ref: String)

    /** The trip [slug]'s text as a booking of it last carried it, or null. */
    suspend fun trip(slug: String): TripSnapshot?

    /** Nobody is signed in: every kept booking goes, and writes for the reads still on their way are refused. */
    suspend fun clearAccount()

    /** Drops the bookings whose trip ended more than the retention ago, and the trip texts nothing refers to any more. */
    suspend fun prune()
}

/**
 * openapi `listMyBookings` `status=upcoming`: every live hold and CONFIRMED booking whose date is today or later. Read
 * whole, it is the list a kept boarding code must be on (MO-M2): one missing from it was cancelled.
 */
const val UPCOMING_LIST = "upcoming"

/** Which sign-in a write belongs to (see [BookingStore.epoch]). */
data class StoreEpoch(
    val value: Long,
)

/**
 * One booking as the server answered it: [json] is the openapi `Booking` object itself. [lastDay] is the day its trip
 * ends (`returnDate`, else `date`), what pruning goes by; [status] and [tripSlug] as in [json], for the store's own use.
 */
data class StoredBooking(
    val ref: String,
    val status: String,
    val lastDay: LocalDate,
    val tripSlug: String?,
    val json: String,
)

/** A list as kept: [rows] in order; [etag] and [fetchedAt] of its first page; [totalItems] / [pages] as the server said. */
data class StoredList(
    val rows: List<StoredBooking>,
    val etag: String?,
    val fetchedAt: Instant,
    val totalItems: Long,
    val pages: Int,
    val language: String?,
)

/** One page of a list to keep: [page] is its number (0 replaces the list); [etag] is kept from page 0 only. */
data class ListPage(
    val page: Int,
    val rows: List<StoredBooking>,
    val etag: String?,
    val fetchedAt: Instant,
    val totalItems: Long,
    val pages: Int,
    val language: String?,
)

/** `getBooking`'s answer as kept, with its [etag] and when the server last confirmed it ([fetchedAt], server time). */
data class StoredDetail(
    val booking: StoredBooking,
    val etag: String?,
    val fetchedAt: Instant,
    val language: String?,
)

/**
 * What a booking's trip looks like to its traveller, kept apart from the bookings so one trip booked twice is kept once
 * and its day's plan ([itineraryJson], openapi `Booking.trip.itinerary`, `getBooking` only) outlives a My trips refresh,
 * which carries the title and cover but no plan. [coverJson] is openapi `Image`. All in [language].
 */
data class TripSnapshot(
    val slug: String,
    val title: String?,
    val coverJson: String?,
    val itineraryJson: String?,
    val language: String?,
)
