package eg.seero.core.database

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The boarding QR codes of the signed-in account's bookings (openapi `getBookingTicket`), kept so the ticket opens at the
 * bus with no signal (MO-M2; M5-M4 kept them in DataStore). A code boards whoever shows it, so it lives exactly as long as
 * it can board anyone, in the same database and under the same rules as the bookings ([BookingStore]):
 *
 * - **One account.** [BookingStore.clearAccount] drops every code with the bookings; a write takes the [StoreEpoch] read
 *   before its request and is refused once a clear has run since, so a code fetched for the account that left is never
 *   kept for the next one.
 * - **Dropped the moment a sync says so**, in the same transaction as the booking's own write: a booking kept as anything
 *   but CONFIRMED, or moved to another day or bus since its code was confirmed ([outdatedBy], [leftOnAnotherBus]), loses its code; so does one missing from a whole
 *   Upcoming read (cancelled), and one the server no longer knows ([BookingStore.forget]).
 * - **Not past its day.** A code whose `validUntil` has passed by the server's clock is pruned on every write.
 *
 * Whether a kept code may be shown now (inside its window, by the server-corrected clock) is the caller's to judge, with
 * [StoredTicketCode.serverNow].
 */
interface TicketCodeStore {
    /** The current epoch: read it before the request whose answer [saveCode] or [confirmCode] will keep. */
    suspend fun epoch(): StoreEpoch

    /**
     * The code kept for [ref], or null. Its [day] is the kept booking's, except when the code is the newer of the two: then
     * the booking was moved and has not been read since, and the code must not show beside it.
     */
    suspend fun code(ref: String): StoredTicketCode?

    /**
     * Keeps [code], replacing the one kept for its booking. False (nothing kept) when [epoch] is stale, when `validFrom` /
     * `validUntil` do not parse, or when the booking is kept as no longer CONFIRMED or, by an answer not older than
     * [code], on another day (an answer that raced the sync which dropped it).
     */
    suspend fun saveCode(
        code: StoredTicketCode,
        epoch: StoreEpoch,
    ): Boolean

    /**
     * The server said [ref]'s code with the tag [etag] is unchanged (304): current as of [checkedAt] (its clock), [skew] its
     * clock minus the phone's. False when [epoch] is stale, or when no code or one with another tag is kept: it was replaced
     * while the request was on its way, and the answer says nothing about the new one.
     */
    suspend fun confirmCode(
        ref: String,
        etag: String?,
        checkedAt: Instant,
        skew: Duration,
        epoch: StoreEpoch,
    ): Boolean

    /** Forgets [ref]'s code (the server says it has none: 409, 404, or the booking was cancelled here). */
    suspend fun forgetCode(ref: String)
}

/**
 * A boarding code as the server answered it: [qrPayload], [ref], [validFrom] and [validUntil] as openapi `TicketCode`
 * sends them (ISO-8601 with the Cairo offset), its [etag] for the next `If-None-Match`, when the server last answered for
 * it ([checkedAt], its clock) and [skew], the server's clock minus the phone's at that answer.
 */
data class StoredTicketCode(
    val ref: String,
    val qrPayload: String,
    val validFrom: String,
    val validUntil: String,
    val etag: String?,
    val checkedAt: Instant,
    val skew: Duration,
) {
    /** The server's clock as best known offline: the phone's [clock] corrected by the [skew] of the last answer. */
    fun serverNow(clock: Clock = Clock.System): Instant = clock.now() + skew
}
