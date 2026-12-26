package eg.seero.feature.mytrips.data

import androidx.paging.PagingSource
import androidx.paging.PagingState
import co.touchlab.kermit.Logger
import eg.seero.core.catalog.data.AppErrorException
import eg.seero.core.catalog.data.JoinedWaitlist
import eg.seero.core.catalog.data.TripCardCache
import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.BookingStore
import eg.seero.core.database.ListPage
import eg.seero.core.database.StoreEpoch
import eg.seero.core.database.StoredList
import eg.seero.core.database.storedBookingOf
import eg.seero.core.database.tripSnapshotOf
import eg.seero.core.localization.unreachable
import eg.seero.core.network.Conditional
import eg.seero.core.network.PageDto
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.SessionState
import eg.seero.core.network.decodeContract
import eg.seero.core.network.decodeKept
import eg.seero.feature.mytrips.model.MyBookingDto
import eg.seero.feature.mytrips.model.MyWaitlistEntryDto
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** The two bookings lists of `listMyBookings`. */
internal enum class BookingList(
    val wire: String,
) {
    Upcoming("upcoming"),
    Past("past"),
}

/**
 * A list as the phone kept it (MO-M1): its bookings in the server's order, and when the server last said they were
 * current ([updatedAt], the server's clock), so a screen never passes them off as live. [totalItems] as the server said.
 */
internal data class KeptBookings(
    val items: List<MyBookingDto>,
    val updatedAt: Instant,
    val totalItems: Long,
)

internal interface MyTripsRepository {
    val session: StateFlow<SessionState>

    /** Reads the stored sign-in once (the session starts as Unknown). */
    suspend fun loadSession()

    /**
     * A page of [list] from the server, kept on the phone as it comes (MO-M1). Upcoming's first page is asked for with
     * the tag kept with it, and a 304 answers the kept rows.
     */
    suspend fun bookings(
        list: BookingList,
        page: Int,
        size: Int = MyTripsApiService.PAGE_SIZE,
    ): AppResult<PageDto<MyBookingDto>>

    /** [list] as last kept on the phone for the signed-in account, or null (never read, or nothing kept). */
    suspend fun kept(list: BookingList): KeptBookings?

    /**
     * Whether the last read of Upcoming's first page was a 304 (MO-M2): nothing on it changed since the phone kept it, so
     * the boarding codes checked a moment ago need not be asked for again. False after any other answer.
     */
    val upcomingUnchanged: Boolean

    suspend fun waitlist(): AppResult<List<MyWaitlistEntryDto>>

    /** Signed out: the waiting-list joins this device made (until sign-in attaches them to the account). */
    val deviceJoins: Flow<List<JoinedWaitlist>>

    /**
     * Now by the server's clock as its last bookings answer told it (ML-M1), so a phone set wrong neither hides a
     * question still open nor keeps one that is over. The phone's own clock until an answer has come.
     */
    fun serverNow(): Instant

    /** How far the server's clock is ahead of the phone's; null until an answer has told. */
    val serverAhead: Duration?

    /** The trip's title if a list on this device has shown its card; the joins store none. */
    fun cachedTitle(slug: String): String?
}

/**
 * The lists cache-then-network (MO-M1): every page read is written to [store] (page 0 replaces the list, so a booking
 * the server no longer lists is gone from the phone too); the view model shows [kept] first. The store failing is never
 * a reason to fail the screen: the answer is still shown, only not kept.
 */
internal class DefaultMyTripsRepository(
    private val api: MyTripsApiService,
    private val authSession: AuthSession,
    private val waitlists: WaitlistMemory,
    private val cards: TripCardCache,
    private val store: BookingStore,
    private val clock: Clock = Clock.System,
) : MyTripsRepository {
    override val session: StateFlow<SessionState> = authSession.state

    override var upcomingUnchanged: Boolean = false
        private set

    override var serverAhead: Duration? = null
        private set

    override fun serverNow(): Instant = clock.now() + (serverAhead ?: Duration.ZERO)

    override suspend fun loadSession() {
        authSession.load()
    }

    override suspend fun bookings(
        list: BookingList,
        page: Int,
        size: Int,
    ): AppResult<PageDto<MyBookingDto>> {
        // Read before the request: a sign-out while it is on its way makes the store refuse this answer (BookingStore).
        val epoch = safely { store.epoch() } ?: return fetch(list, page, size, epoch = null, kept = null)
        // Only a list kept whole in one page is asked for conditionally: a 304 then stands for all of it.
        val kept = if (list == BookingList.Upcoming && page == FIRST_PAGE) safely { store.list(list.wire) } else null
        return fetch(list, page, size, epoch, kept?.takeIf { it.pages <= 1 && it.etag != null })
    }

    private suspend fun fetch(
        list: BookingList,
        page: Int,
        size: Int,
        epoch: StoreEpoch?,
        kept: StoredList?,
    ): AppResult<PageDto<MyBookingDto>> {
        val answer =
            when (val result = api.bookings(list.wire, page, size, etag = kept?.etag)) {
                is AppResult.Failure -> {
                    if (list == BookingList.Upcoming && page == FIRST_PAGE) upcomingUnchanged = false
                    return result
                }
                is AppResult.Success -> result.data
            }
        val at = answeredAt(answer, kept)
        if (list == BookingList.Upcoming && page == FIRST_PAGE) upcomingUnchanged = answer is Conditional.NotModified
        return when (answer) {
            is Conditional.NotModified -> {
                // Without every row the 304 stands for (one no longer decodes), ask again for the whole page.
                val rows = kept?.decodedWhole() ?: return fetch(list, page, size, epoch, kept = null)
                epoch?.let { safely { store.confirmList(list.wire, at, it) } }
                AppResult.Success(PageDto(rows, page = page, size = size, totalItems = kept.totalItems, totalPages = kept.pages))
            }
            is Conditional.Fresh -> {
                val decoded =
                    when (val read = decodeContract<List<MyBookingDto>>(JsonArray(answer.data.items))) {
                        is AppResult.Failure -> return read
                        is AppResult.Success -> read.data
                    }
                epoch?.let { keepRead(list, page, answer, at, it) }
                AppResult.Success(
                    PageDto(decoded, answer.data.page, answer.data.size, answer.data.totalItems, answer.data.totalPages),
                )
            }
        }
    }

    /**
     * When the server gave [answer], by its clock, which this tells [serverAhead] too. Without a `Date`, a whole answer still
     * has the time in its bookings, and a 304 is dated by the clock as last known, or no later than [kept] was. Never by the
     * phone's own, which may be hours off: this time decides whether the list or a booking's details are believed (ML-M3).
     */
    private fun answeredAt(
        answer: Conditional<PageDto<JsonObject>>,
        kept: StoredList?,
    ): Instant {
        val told = answer.serverTime ?: (answer as? Conditional.Fresh)?.data?.items?.firstNotNullOfOrNull(::serverNowOf)
        if (told != null) serverAhead = told - clock.now()
        return told ?: kept?.fetchedAt?.takeIf { serverAhead == null } ?: serverNow()
    }

    /**
     * Upcoming is read whole (several pages for a long list): its pages wait here until the last one is in, then are kept
     * together. A read failing half-way keeps nothing, so the phone still has the last complete list rather than its
     * first page alone (MO-M1 review #4). Past is paged on screen: each page is kept as it comes.
     */
    private val upcomingRead = mutableListOf<ReadPage>()

    /** A page as the server answered it at [at], by its clock. */
    private class ReadPage(
        val page: Int,
        val answer: Conditional.Fresh<PageDto<JsonObject>>,
        val at: Instant,
    )

    /** The epoch read before Upcoming's first page: a sign-out during a later page refuses the whole read. */
    private var upcomingEpoch: StoreEpoch? = null

    /** The buffer is the repository's (a Koin single): two reads of Upcoming at once must not interleave their pages. */
    private val upcomingLock = Mutex()

    private suspend fun keepRead(
        list: BookingList,
        page: Int,
        answer: Conditional.Fresh<PageDto<JsonObject>>,
        at: Instant,
        epoch: StoreEpoch,
    ) {
        if (list != BookingList.Upcoming) return keep(list, listOf(ReadPage(page, answer, at)), epoch)
        val read =
            upcomingLock.withLock {
                if (page == FIRST_PAGE) {
                    upcomingRead.clear()
                    upcomingEpoch = epoch
                } else if (upcomingRead.lastOrNull()?.page != page - 1) {
                    // Not the page after the last one held (a read started over elsewhere): nothing whole to keep from this one.
                    return
                }
                upcomingRead += ReadPage(page, answer, at)
                // The last page, or the last one allBookings reads (its cap): the list as the screen shows it is complete.
                val pages = minOf(answer.data.totalPages, WHOLE_LIST_MAX_PAGES)
                val last = answer.data.items.isEmpty() || page + 1 >= pages
                if (!last) return
                (upcomingRead.toList() to (upcomingEpoch ?: epoch)).also {
                    upcomingRead.clear()
                    upcomingEpoch = null
                }
            }
        keep(list, read.first, read.second)
    }

    private suspend fun keep(
        list: BookingList,
        pages: List<ReadPage>,
        epoch: StoreEpoch,
    ) {
        safely {
            store.saveListPages(
                list = list.wire,
                pages =
                    pages.map { read ->
                        val answer = read.answer
                        ListPage(
                            page = read.page,
                            rows = answer.data.items.mapNotNull(::storedBookingOf),
                            etag = answer.etag,
                            fetchedAt = read.at,
                            totalItems = answer.data.totalItems,
                            pages = answer.data.totalPages,
                            language = answer.language,
                        )
                    },
                trips =
                    pages
                        .flatMap { read ->
                            read.answer.data.items
                                .mapNotNull { tripSnapshotOf(it, read.answer.language) }
                        }.distinctBy { it.slug },
                epoch = epoch,
            )
        }
    }

    override suspend fun kept(list: BookingList): KeptBookings? {
        // Kept rows are the signed-in account's; nobody signed in, none are shown (the store is cleared then too).
        if (authSession.load() !is SessionState.SignedIn) return null
        val stored = safely { store.list(list.wire) } ?: return null
        return KeptBookings(stored.decoded(), stored.fetchedAt, stored.totalItems)
    }

    override suspend fun waitlist() = api.waitlist()

    override val deviceJoins: Flow<List<JoinedWaitlist>> = waitlists.joins

    override fun cachedTitle(slug: String): String? = cards.card(slug)?.title

    /** A row that no longer decodes (a DTO changed since it was kept) is left out rather than failing the list. */
    private fun StoredList.decoded(): List<MyBookingDto> = rows.mapNotNull { decodeKept<MyBookingDto>(it.json) }

    /** Every row, or null when one no longer decodes: a 304 stands for the whole page, never for part of it. */
    private fun StoredList.decodedWhole(): List<MyBookingDto>? = decoded().takeIf { it.size == rows.size }

    private suspend fun <T> safely(block: suspend () -> T): T? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "The bookings kept on the phone could not be read or written" }
            null
        }

    private fun serverNowOf(booking: JsonObject): Instant? =
        try {
            (booking["serverNow"] as? JsonPrimitive)?.contentOrNull?.let(Instant::parse)
        } catch (_: IllegalArgumentException) {
            null
        }

    private companion object {
        const val FIRST_PAGE = 0
        const val LOG_TAG = "MyTripsRepository"
    }
}

/**
 * A bookings list read whole (MV-M2: Upcoming, a handful for anyone), page after page at the contract's largest
 * page size until the server says there is no more. Stops at [maxPages] pages so a wrong total cannot loop; the
 * list then shows what it has (beyond 250 upcoming bookings, which no traveller has). Any page failing fails the
 * whole read: half a list would show a wrong count.
 */
internal suspend fun MyTripsRepository.allBookings(
    list: BookingList,
    maxPages: Int = WHOLE_LIST_MAX_PAGES,
): AppResult<List<MyBookingDto>> {
    val items = mutableListOf<MyBookingDto>()
    var page = 0
    while (page < maxPages) {
        when (val result = bookings(list, page, MyTripsApiService.MAX_PAGE_SIZE)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> {
                items += result.data.items
                if (!result.data.hasMore || result.data.items.isEmpty()) break
            }
        }
        page++
    }
    return AppResult.Success(items)
}

/** 5 pages of 50: the cap on a list read whole. */
internal const val WHOLE_LIST_MAX_PAGES = 5

/**
 * One of the bookings lists (Past, MV-M2), page by page from 0; a refresh starts over at the top. [onFirstPage] hears
 * the first page's `totalItems` (the section header's count) and, when the server could not be reached and the rows
 * kept on the phone stand in for it (MO-M1), when those were last current; null when they came from the server now.
 */
internal class MyBookingsPagingSource(
    private val repository: MyTripsRepository,
    private val list: BookingList,
    private val onFirstPage: (total: Long, keptSince: Instant?) -> Unit = { _, _ -> },
) : PagingSource<Int, MyBookingDto>() {
    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, MyBookingDto> {
        val page = params.key ?: FIRST_PAGE
        return when (val result = repository.bookings(list, page)) {
            is AppResult.Success -> {
                if (page == FIRST_PAGE) onFirstPage(result.data.totalItems, null)
                LoadResult.Page(
                    data = result.data.items,
                    prevKey = null,
                    // No next page past the total, nor after an empty page (a wrong total cannot loop).
                    nextKey = (page + 1).takeIf { result.data.hasMore && result.data.items.isNotEmpty() },
                )
            }
            is AppResult.Failure -> {
                // No signal: the rows kept from earlier reads, all of them as one page; a later page's failure stays one.
                val kept = if (page == FIRST_PAGE && result.error.unreachable) repository.kept(list) else null
                if (kept == null) {
                    LoadResult.Error(AppErrorException(result.error))
                } else {
                    onFirstPage(kept.totalItems, kept.updatedAt)
                    LoadResult.Page(data = kept.items, prevKey = null, nextKey = null)
                }
            }
        }
    }

    override fun getRefreshKey(state: PagingState<Int, MyBookingDto>): Int? = null

    private companion object {
        const val FIRST_PAGE = 0
    }
}
