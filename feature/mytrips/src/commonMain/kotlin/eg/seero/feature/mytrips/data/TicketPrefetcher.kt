package eg.seero.feature.mytrips.data

import co.touchlab.kermit.Logger
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.StoreEpoch
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.database.TicketCodeStore
import eg.seero.core.database.codeConfirmedAt
import eg.seero.core.database.knownSkew
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.Conditional
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.mytrips.model.BookingStatus
import eg.seero.feature.mytrips.model.MyBookingDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What My trips asks of the codes fetched ahead (MO-M2): an interface so the view model's tests hand in a fake. */
internal interface UpcomingTickets {
    /**
     * Fetches, in the background, the boarding codes of [bookings] (Upcoming as just read) due within the week, and never
     * waits for them: the list is shown already. [force] (a pull to refresh) asks again for codes checked a moment ago.
     */
    fun refresh(
        bookings: List<MyBookingDto>,
        force: Boolean = false,
    )

    /** Nothing fetched ahead (previews, tests about the list alone). */
    object None : UpcomingTickets {
        override fun refresh(
            bookings: List<MyBookingDto>,
            force: Boolean,
        ) = Unit
    }
}

/**
 * The boarding codes of the CONFIRMED bookings departing in the next [AHEAD_DAYS] days, fetched ahead and kept on the phone
 * (MO-M2, openapi `getBookingTicket` "Fetch it ahead"), so the QR opens at the meeting point with no signal. The booking
 * feature reads them from the same store.
 *
 * Cheap on a weak line, by design:
 * - **Conditional.** A kept code is asked for with its tag: unchanged is a bodiless 304. One checked less than
 *   [RECHECK_AFTER] ago is not asked for at all when the Upcoming read behind the pass was itself a 304 (nothing on the
 *   list moved); any change to the list, or a pull to refresh, is `force` and asks for every code again (a refund
 *   re-issues a code without changing the booking's status; review #2). A cancel or a move also drops the code in the
 *   list's own write (core:database).
 * - **Bounded.** At most [PARALLEL] requests at once and [MAX_PER_PASS] per pass, soonest first; one pass at a time. A
 *   pass asked for while one runs waits as the one pending pass (the latest bookings, forced if any request was), run as
 *   soon as the current one ends: a pull keeps its `force`, and the next account's pass after a sign-out is never lost
 *   behind the last account's (review #3; that one's answers are refused by the store's epoch).
 * - **Stops at the first sign of trouble.** No signal, a timeout, a server error or a rate limit ends the pass: the rest
 *   would fail the same way. A `Retry-After` is kept to, and nothing is retried here.
 * - 409 / 404 (no code any more) drop the kept one at once, as the contract asks; the others are still fetched.
 *
 * Kept only for the account signed in when the pass began: every write carries the store's epoch.
 */
internal class TicketPrefetcher(
    private val api: MyTripsApiService,
    private val authSession: AuthSession,
    private val tickets: TicketCodeStore,
    private val scope: CoroutineScope,
    private val clock: Clock = Clock.System,
    /** [MyTripsRepository.serverAhead]: what dates a code answered without a `Date` (ML-M3). */
    private val serverAhead: () -> Duration? = { null },
) : UpcomingTickets {
    /** Guards [busy] and [pending]: a pass is running, and the one asked for meanwhile. */
    private val state = Mutex()
    private var busy = false
    private var pending: Pass? = null

    /** A 429's `Retry-After`: no pass before this (the phone's clock; it only spaces requests out). */
    private var pausedUntil: Instant? = null

    override fun refresh(
        bookings: List<MyBookingDto>,
        force: Boolean,
    ) {
        scope.launch { prefetch(bookings, force) }
    }

    /**
     * A pass over [bookings], then the pending one if another was asked for meanwhile. While a pass runs, this one is left
     * pending instead (replacing an earlier pending one, keeping its `force`) and false is returned at once; false too when
     * the pass did not run (a rate limit, nobody signed in).
     */
    suspend fun prefetch(
        bookings: List<MyBookingDto>,
        force: Boolean = false,
    ): Boolean {
        val queued =
            state.withLock {
                if (busy) {
                    pending = Pass(bookings, force || pending?.force == true)
                    true
                } else {
                    busy = true
                    false
                }
            }
        if (queued) return false
        var next: Pass? = Pass(bookings, force)
        var ran = false
        try {
            var first = true
            while (next != null) {
                val did = runPass(next)
                if (first) ran = did
                first = false
                next =
                    state.withLock {
                        val waiting = pending
                        pending = null
                        if (waiting == null) busy = false
                        waiting
                    }
            }
        } finally {
            // Cancelled half-way: the next request starts afresh.
            if (next != null) {
                withContext(NonCancellable) {
                    state.withLock {
                        busy = false
                        pending = null
                    }
                }
            }
        }
        return ran
    }

    private suspend fun runPass(pass: Pass): Boolean {
        if (pausedUntil?.let { clock.now() < it } == true) return false
        if (authSession.load() !is SessionState.SignedIn) return false
        // Read before the requests: a sign-out during the pass makes the store refuse its answers.
        val epoch = safely { tickets.epoch() } ?: return false
        for (batch in due(pass.bookings).chunked(PARALLEL)) {
            val outcomes = coroutineScope { batch.map { ref -> async { fetch(ref, epoch, pass.force) } }.awaitAll() }
            if (Outcome.Stop in outcomes) break
        }
        return true
    }

    private class Pass(
        val bookings: List<MyBookingDto>,
        val force: Boolean,
    )

    /**
     * The references whose code is worth having now: CONFIRMED, departing from yesterday (a day's slack for a phone clock
     * behind; Upcoming holds nothing older) to [AHEAD_DAYS] days ahead on the Cairo calendar, soonest first.
     */
    private fun due(bookings: List<MyBookingDto>): List<String> {
        val today = clock.now().toLocalDateTime(CAIRO).date
        val first = today.minus(DatePeriod(days = 1))
        val last = today.plus(DatePeriod(days = AHEAD_DAYS))
        return bookings
            .asSequence()
            .filter { BookingStatus.of(it.status) == BookingStatus.Confirmed }
            .mapNotNull { booking -> parseDay(booking.date)?.takeIf { it in first..last }?.let { booking.ref to it } }
            .sortedBy { it.second }
            .map { it.first }
            .distinct()
            .take(MAX_PER_PASS)
            .toList()
    }

    private suspend fun fetch(
        ref: String,
        epoch: StoreEpoch,
        force: Boolean,
    ): Outcome {
        val kept = safely { tickets.code(ref) }
        if (!force && kept != null && kept.serverNow(clock) - kept.checkedAt < RECHECK_AFTER) return Outcome.Done
        val answer =
            when (val result = api.ticket(ref, kept?.etag)) {
                is AppResult.Success -> result.data
                is AppResult.Failure -> return failed(ref, result.error)
            }
        // Without a `Date`, the server's clock as last known, never the phone's alone, which may be hours off.
        val known = answer.serverTime?.let { it - clock.now() } ?: serverAhead() ?: kept?.knownSkew
        val checkedAt = codeConfirmedAt(answer.serverTime, clock.now(), known, kept)
        val skew = known ?: Duration.ZERO
        when (answer) {
            is Conditional.NotModified ->
                kept?.let { safely { tickets.confirmCode(ref, it.etag, checkedAt, skew, epoch) } }
            is Conditional.Fresh -> {
                val code = answer.data
                val stored =
                    StoredTicketCode(
                        ref = code.ref,
                        qrPayload = code.qrPayload,
                        validFrom = code.validFrom,
                        validUntil = code.validUntil,
                        etag = answer.etag,
                        checkedAt = checkedAt,
                        skew = skew,
                    )
                safely { tickets.saveCode(stored, epoch) }
            }
        }
        return Outcome.Done
    }

    private suspend fun failed(
        ref: String,
        error: AppError,
    ): Outcome {
        val api = error as? AppError.Api
        if (api?.code in NO_CODE) {
            // The server says this booking has no code (any more): the kept one must not board anyone.
            safely { tickets.forgetCode(ref) }
            return Outcome.Done
        }
        if (api?.code == ApiErrorCodes.RATE_LIMITED) {
            pausedUntil = clock.now() + (api.retryAfterSeconds?.seconds ?: RECHECK_AFTER)
        }
        return Outcome.Stop
    }

    private suspend fun <T> safely(block: suspend () -> T): T? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "The boarding codes kept on the phone could not be read or written" }
            null
        }

    private fun parseDay(text: String): LocalDate? =
        try {
            LocalDate.parse(text)
        } catch (_: IllegalArgumentException) {
            null
        }

    private enum class Outcome { Done, Stop }

    companion object {
        /** The contract's "departing in the next 7 days" (openapi `getBookingTicket`, MO-B1). */
        const val AHEAD_DAYS = 7

        /** Two at a time: quick on a good line, never a burst on a weak one. */
        const val PARALLEL = 2

        /** More bookings in one week than anyone has: a list gone wrong cannot turn into a burst of requests. */
        const val MAX_PER_PASS = 10

        /** A code checked this recently is not asked for again while the list is unchanged (a pull to refresh still asks). */
        val RECHECK_AFTER: Duration = 10.minutes

        /** `getBookingTicket` saying the booking has no code: 409 `TICKET_NOT_AVAILABLE`, or 404. */
        private val NO_CODE = setOf(ApiErrorCodes.CONFLICT, ApiErrorCodes.NOT_FOUND)

        private val CAIRO = TimeZone.of("Africa/Cairo")
        private const val LOG_TAG = "TicketPrefetcher"
    }
}
