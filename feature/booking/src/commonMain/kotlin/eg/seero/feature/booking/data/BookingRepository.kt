package eg.seero.feature.booking.data

import co.touchlab.kermit.Logger
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.BookingStore
import eg.seero.core.database.StoreEpoch
import eg.seero.core.database.StoredDetail
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.database.TicketCodeStore
import eg.seero.core.database.codeConfirmedAt
import eg.seero.core.database.day
import eg.seero.core.database.knownSkew
import eg.seero.core.database.storedBookingOf
import eg.seero.core.database.tripSnapshotOf
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.Conditional
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.SessionState
import eg.seero.core.network.decodeContract
import eg.seero.core.network.decodeKept
import eg.seero.feature.booking.model.AccountContactDto
import eg.seero.feature.booking.model.AnswerDateChoiceRequest
import eg.seero.feature.booking.model.BookingCancellationQuoteDto
import eg.seero.feature.booking.model.BookingDateChangeOptionsDto
import eg.seero.feature.booking.model.BookingDateChoiceDto
import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingGuideDto
import eg.seero.feature.booking.model.BookingTripDto
import eg.seero.feature.booking.model.ChangeBookingDateRequest
import eg.seero.feature.booking.model.GuideReportReceiptDto
import eg.seero.feature.booking.model.HeldSeatsDto
import eg.seero.feature.booking.model.PaymentStartedDto
import eg.seero.feature.booking.model.PlaceHoldRequest
import eg.seero.feature.booking.model.PromoPreviewDto
import eg.seero.feature.booking.model.PromoPreviewRequest
import eg.seero.feature.booking.model.ReportBookingGuideRequest
import eg.seero.feature.booking.model.StartPaymentRequest
import eg.seero.feature.booking.model.TicketCodeDto
import kotlinx.coroutines.flow.StateFlow
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The booking data the view models read. An interface so view-model tests can hand in a fake
 * (the project uses hand-written fakes, no mocking library).
 */
internal interface BookingRepository {
    suspend fun tripBySlug(slug: String): AppResult<BookingTripDto>

    suspend fun departuresFor(slug: String): AppResult<List<BookingDepartureDto>>

    suspend fun placeHold(request: PlaceHoldRequest): AppResult<HeldSeatsDto>

    /** `previewPromoCode` (MPC-M1): the checkout's live preview of a code. Reserves nothing. */
    suspend fun previewPromo(request: PromoPreviewRequest): AppResult<PromoPreviewDto>

    /**
     * `getBooking`. Signed in and with no [phone] (a booking's details), the answer is kept on the phone (MO-M1) and the
     * next read sends its tag: a 304 answers the kept booking, its `serverNow` the server's clock from that answer.
     */
    suspend fun bookingByRef(
        ref: String,
        phone: String? = null,
    ): AppResult<BookingDto>

    /**
     * The booking [ref] as kept on the phone for the signed-in account (MO-M1): `getBooking`'s last answer, else the My
     * trips row (no cancellation, no day's plan), also when that is newer and has it elsewhere (ML-M3); null when none is
     * kept or nobody is signed in.
     */
    suspend fun keptBooking(ref: String): KeptBooking?

    suspend fun heldBooking(
        ref: String,
        phone: String,
    ): AppResult<BookingDto>

    suspend fun releaseHold(
        ref: String,
        phone: String,
    ): AppResult<Unit>

    suspend fun startPayment(
        ref: String,
        request: StartPaymentRequest,
    ): AppResult<PaymentStartedDto>

    /** `abandonPayment`: the payment under way is given up, so another method can pay; answers the booking, HELD. */
    suspend fun abandonPayment(ref: String): AppResult<BookingDto>

    /**
     * The booking's boarding QR from the server (`getBookingTicket`, M5-M4). An answer is kept on the device for the bus
     * with no signal (signed in: MO-M2 keeps them with the bookings), asked for again with its tag (304 when unchanged);
     * the server saying there is none (409, 404) forgets the kept one, as the contract asks.
     */
    suspend fun ticket(ref: String): AppResult<TicketCodeDto>

    /**
     * The code kept for [ref] (from [ticket], or fetched ahead by My trips, MO-M2), while its day has not ended by the
     * server's clock ([ticketClock]) and someone is signed in (the screen reads bookings by the account's token alone);
     * null otherwise. It may be one for a day still ahead: the screen says which day it boards.
     */
    suspend fun savedTicket(ref: String): TicketCodeDto?

    /**
     * The code kept for [ref] whatever its day, with when the server last confirmed it (ML-M1): what tells whether it is
     * older than a move. Never to be shown from here ([savedTicket]); null when none is kept or nobody is signed in.
     */
    suspend fun keptCode(ref: String): KeptCode?

    /**
     * The server's clock now as far as the phone knows (MO-M2): the phone's, corrected by the skew of the last answer
     * about [ref]'s code (kept with it, so it holds offline), else of the last answer this process had; the phone's own
     * when there is neither. What a code's window (`validFrom` ≤ now < `validUntil`) is judged by.
     */
    suspend fun ticketClock(ref: String): Instant

    /** Forgets the code kept for [ref]: the booking read says it is no longer a ticket for a bus ahead. */
    suspend fun forgetTicket(ref: String)

    /** `getBookingCancellationQuote` (M6-B10): whether [ref] can be cancelled now, and what it would give back. */
    suspend fun cancellationQuote(ref: String): AppResult<BookingCancellationQuoteDto>

    /**
     * `cancelBooking` (M6-B10) with [idempotencyKey], the same on a retry of one cancel. A success forgets the boarding
     * code kept for [ref]: the server stops it working at once.
     */
    suspend fun cancel(
        ref: String,
        idempotencyKey: String,
    ): AppResult<BookingDto>

    /**
     * `changeMyBookingPickup` (MK-M1): [ref] boards at [pickupId] from now on. The booking answered replaces the one kept
     * on the phone at once (details and My trips row), so the ticket shows the new pickup offline too. The boarding code
     * does not name the pickup, so it is kept as it is.
     */
    suspend fun changePickup(
        ref: String,
        pickupId: String,
    ): AppResult<BookingDto>

    /** `getMyBookingDateChangeOptions` (MR-M1): whether [ref] may move to another date now, and to which. */
    suspend fun dateChangeOptions(ref: String): AppResult<BookingDateChangeOptionsDto>

    /**
     * `changeMyBookingDate` (MR-M1): [ref] moves to [departureId] (shown as on [date]). The booking answered replaces the one
     * kept on the phone at once (details and My trips row), and the boarding code kept for it is forgotten: the code signs
     * the departure, so the old one boards nobody any more and the new one is read afresh.
     */
    suspend fun changeDate(
        ref: String,
        departureId: String,
        date: LocalDate?,
    ): AppResult<BookingDto>

    /** `getMyBookingDateChoice` (ML-M1): the choice [ref]'s traveller has when their date has too few bookings. */
    suspend fun dateChoice(ref: String): AppResult<BookingDateChoiceDto>

    /**
     * `answerMyBookingDateChoice` (ML-M1): moves [ref] or cancels it. As [changeDate], the booking answered replaces the one
     * kept on the phone and the code kept for it is forgotten: after a move it is the old date's, after a cancel nobody's.
     * Sending the same [request] again is safe (the route has no idempotency key).
     */
    suspend fun answerDateChoice(
        ref: String,
        request: AnswerDateChoiceRequest,
    ): AppResult<BookingDto>

    /** `listMyBookingGuides` (MGV-M1): who guided [ref]'s date, once it has ended. Nothing is kept on the phone. */
    suspend fun bookingGuides(ref: String): AppResult<List<BookingGuideDto>>

    /** `reportMyBookingGuide` (MGV-M1): a report about one of [bookingGuides], read by Seero's staff only. */
    suspend fun reportGuide(
        ref: String,
        request: ReportBookingGuideRequest,
    ): AppResult<GuideReportReceiptDto>

    /** Whether someone is signed in (M3-M1: paying needs a customer's token); the checkout fills the payer's name from it. */
    val session: StateFlow<SessionState>

    /** [session] once the secure store has been read, so a tap right after launch does not see "unknown" as signed out. */
    suspend fun currentSession(): SessionState

    /**
     * The signed-in account's name and phone (`getMe`, MP-M5), which "Your details" starts with; null when nobody is
     * signed in or the read failed (the form then simply starts empty, as a guest's does).
     */
    suspend fun accountContact(): AccountContactDto?
}

/**
 * A booking as kept on the phone (MO-M1), and when the server last said it was current ([updatedAt], the server's
 * clock), so the details never pass it off as live.
 */
internal data class KeptBooking(
    val booking: BookingDto,
    val updatedAt: Instant,
    /**
     * ML-M3: the code kept is newer than this booking and for another day, so the booking was moved and has not been read
     * since. The two must not show together; the code is the one that is right.
     */
    val movedSince: Boolean = false,
)

/** A boarding code as kept on the phone, and when the server last said it was good ([confirmedAt], the server's clock). */
internal data class KeptCode(
    val code: TicketCodeDto,
    val confirmedAt: Instant,
)

/**
 * A pass-through, except what is kept for offline use: a signed-in account's bookings as `getBooking` answers them (MO-M1)
 * in [store], and their boarding codes (M5-M4; with the bookings since MO-M2) in [tickets], the same database. The store
 * failing never fails the screen.
 */
internal class DefaultBookingRepository(
    private val api: BookingApiService,
    private val authSession: AuthSession,
    private val tickets: TicketCodeStore,
    private val store: BookingStore,
    private val clock: Clock = Clock.System,
) : BookingRepository {
    override suspend fun tripBySlug(slug: String): AppResult<BookingTripDto> = api.tripBySlug(slug)

    override suspend fun departuresFor(slug: String): AppResult<List<BookingDepartureDto>> = api.departuresFor(slug)

    override suspend fun placeHold(request: PlaceHoldRequest): AppResult<HeldSeatsDto> = api.placeHold(request)

    override suspend fun previewPromo(request: PromoPreviewRequest): AppResult<PromoPreviewDto> = api.previewPromo(request)

    override suspend fun bookingByRef(
        ref: String,
        phone: String?,
    ): AppResult<BookingDto> {
        // A guest's read by phone, or nobody signed in: nothing of an account's to keep.
        if (phone != null || authSession.load() !is SessionState.SignedIn) return api.bookingByRef(ref, phone)
        // Read before the request: a sign-out while it is on its way makes the store refuse this answer (BookingStore).
        val epoch = safely { store.epoch() }
        val kept = epoch?.let { safely { store.detail(ref) } }
        return readKept(ref, epoch, kept)
    }

    private suspend fun readKept(
        ref: String,
        epoch: StoreEpoch?,
        kept: StoredDetail?,
    ): AppResult<BookingDto> {
        val answer =
            when (val result = api.bookingAnswer(ref, kept?.etag)) {
                is AppResult.Failure -> {
                    // Not this account's (any more), or not there: it must not show offline either.
                    if ((result.error as? AppError.Api)?.code == ApiErrorCodes.NOT_FOUND) safely { store.forget(ref) }
                    return result
                }
                is AppResult.Success -> result.data
            }
        return when (answer) {
            is Conditional.NotModified -> {
                val booking = kept?.let { decodeKept<BookingDto>(it.booking.json) }
                val serverTime = answer.serverTime
                // The kept booking is gone or unreadable, or the 304 has no clock to correct the stale serverNow with:
                // ask again for the whole answer.
                if (booking == null || serverTime == null) return readKept(ref, epoch, kept = null)
                epoch?.let { safely { store.confirmDetail(ref, serverTime, it) } }
                AppResult.Success(booking.copy(serverNow = serverTime.toString()))
            }
            is Conditional.Fresh -> {
                val booking =
                    when (val read = decodeContract<BookingDto>(answer.data)) {
                        is AppResult.Failure -> return read
                        is AppResult.Success -> read.data
                    }
                val at = answer.serverTime ?: booking.serverInstant()
                // A code answered without a `Date` is dated by this: it is compared with the booking's time (ML-M3).
                lastSkew = at - clock.now()
                epoch?.let { keep(answer.data, answer.etag, at, answer.language, it) }
                AppResult.Success(booking)
            }
        }
    }

    /**
     * Keeps [json] (an openapi `Booking`) as its booking's details, unless a sign-out has happened since [epoch]. [tag] is
     * the language it was asked in.
     */
    private suspend fun keep(
        json: JsonObject,
        etag: String?,
        fetchedAt: Instant,
        tag: String?,
        epoch: StoreEpoch,
    ) {
        val row = storedBookingOf(json) ?: return
        safely { store.saveDetail(StoredDetail(row, etag, fetchedAt, tag), tripSnapshotOf(json, tag), epoch) }
    }

    override suspend fun keptBooking(ref: String): KeptBooking? {
        // Kept bookings are the signed-in account's; nobody signed in, none are shown (the store is cleared then too).
        if (authSession.load() !is SessionState.SignedIn) return null
        val kept = safely { store.detail(ref) } ?: safely { store.summary(ref) } ?: return null
        val booking = decodeKept<BookingDto>(kept.booking.json) ?: return null
        val codeDay = read { tickets.code(ref) }?.day
        return KeptBooking(booking, kept.fetchedAt, movedSince = codeDay != null && codeDay != booking.date)
    }

    private fun BookingDto.serverInstant(): Instant = runCatchingParse { Instant.parse(serverNow) } ?: clock.now()

    private suspend fun <T> safely(block: suspend () -> T): T? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "The bookings kept on the phone could not be read or written" }
            null
        }

    override suspend fun heldBooking(
        ref: String,
        phone: String,
    ): AppResult<BookingDto> = api.heldBooking(ref, phone)

    override suspend fun releaseHold(
        ref: String,
        phone: String,
    ): AppResult<Unit> = api.releaseHold(ref, phone)

    override suspend fun startPayment(
        ref: String,
        request: StartPaymentRequest,
    ): AppResult<PaymentStartedDto> = api.startPayment(ref, request)

    override suspend fun abandonPayment(ref: String): AppResult<BookingDto> = api.abandonPayment(ref)

    override suspend fun ticket(ref: String): AppResult<TicketCodeDto> {
        // Only a signed-in account's codes are kept (and cleared with it); read the epoch before the request (BookingStore).
        val epoch = if (authSession.load() is SessionState.SignedIn) safely { tickets.epoch() } else null
        val kept = epoch?.let { safely { tickets.code(ref) } }
        return readTicket(ref, epoch, kept)
    }

    private suspend fun readTicket(
        ref: String,
        epoch: StoreEpoch?,
        kept: StoredTicketCode?,
    ): AppResult<TicketCodeDto> {
        val answer =
            when (val result = api.ticket(ref, kept?.etag)) {
                is AppResult.Failure -> {
                    // The answer is about this booking: it has no code (any more), so a kept one must not board anyone.
                    if ((result.error as? AppError.Api)?.code in NO_TICKET_CODES) keep { tickets.forgetCode(ref) }
                    return result
                }
                is AppResult.Success -> result.data
            }
        answer.serverTime?.let { lastSkew = it - clock.now() }
        // Without a `Date`, the server's clock as last known, never the phone's alone, which may be hours off.
        val skew = lastSkew ?: kept?.knownSkew
        val checkedAt = codeConfirmedAt(answer.serverTime, clock.now(), skew, kept)
        return when (answer) {
            is Conditional.NotModified -> {
                // A 304 with nothing kept to stand for (gone meanwhile): ask again for the whole code.
                if (kept == null) return readTicket(ref, epoch, kept = null)
                epoch?.let { keep { tickets.confirmCode(ref, kept.etag, checkedAt, skew ?: Duration.ZERO, it) } }
                AppResult.Success(kept.dto())
            }
            is Conditional.Fresh -> {
                val code = answer.data
                epoch?.let {
                    keep {
                        tickets.saveCode(
                            StoredTicketCode(
                                ref = code.ref,
                                qrPayload = code.qrPayload,
                                validFrom = code.validFrom,
                                validUntil = code.validUntil,
                                etag = answer.etag,
                                checkedAt = checkedAt,
                                skew = skew ?: Duration.ZERO,
                            ),
                            it,
                        )
                    }
                }
                AppResult.Success(code)
            }
        }
    }

    /** The skew of the last answer this process had that told the server's time: for a code not kept, or without a `Date`. */
    private var lastSkew: Duration? = null

    override suspend fun savedTicket(ref: String): TicketCodeDto? {
        // Signed out since the codes were kept: they are the last account's, and the store is being cleared (StoredBookingsSignOut).
        if (authSession.load() !is SessionState.SignedIn) return null
        val stored = read { tickets.code(ref) } ?: return null
        val until = runCatchingParse { Instant.parse(stored.validUntil) } ?: return null
        // Over by the server's clock, whatever the phone's says: a code past its day boards nobody and is never shown.
        return if (until > clock.now() + stored.skew) stored.dto() else null
    }

    override suspend fun keptCode(ref: String): KeptCode? {
        if (authSession.load() !is SessionState.SignedIn) return null
        return read { tickets.code(ref) }?.let { KeptCode(it.dto(), it.checkedAt) }
    }

    override suspend fun ticketClock(ref: String): Instant {
        val kept = if (authSession.load() is SessionState.SignedIn) read { tickets.code(ref) } else null
        return clock.now() + (kept?.skew ?: lastSkew ?: Duration.ZERO)
    }

    override suspend fun forgetTicket(ref: String) = keep { tickets.forgetCode(ref) }

    override suspend fun cancellationQuote(ref: String): AppResult<BookingCancellationQuoteDto> = api.cancellationQuote(ref)

    override suspend fun cancel(
        ref: String,
        idempotencyKey: String,
    ): AppResult<BookingDto> {
        val epoch = safely { store.epoch() }
        val answer =
            when (val result = api.cancel(ref, idempotencyKey)) {
                is AppResult.Failure -> return result
                // A POST has no 304; anything but a body would break the contract.
                is AppResult.Success -> result.data as? Conditional.Fresh ?: return AppResult.Failure(AppError.Serialization("no body"))
            }
        val booking =
            when (val read = decodeContract<BookingDto>(answer.data)) {
                is AppResult.Failure -> return read
                is AppResult.Success -> read.data
            }
        forgetTicket(ref)
        // The cancelled booking replaces the kept one at once, in its details and its My trips rows (saveDetail), so offline
        // neither shows it as still booked. It carries no tag: the next read asks for it whole.
        if (epoch != null && authSession.load() is SessionState.SignedIn) {
            keep(answer.data, etag = null, fetchedAt = answer.serverTime ?: booking.serverInstant(), tag = answer.language, epoch = epoch)
        }
        return AppResult.Success(booking)
    }

    override suspend fun changePickup(
        ref: String,
        pickupId: String,
    ): AppResult<BookingDto> {
        val epoch = safely { store.epoch() }
        val answer =
            when (val result = api.changePickup(ref, pickupId)) {
                is AppResult.Failure -> return result
                // A PATCH has no 304; anything but a body would break the contract.
                is AppResult.Success -> result.data as? Conditional.Fresh ?: return AppResult.Failure(AppError.Serialization("no body"))
            }
        val booking =
            when (val read = decodeContract<BookingDto>(answer.data)) {
                is AppResult.Failure -> return read
                is AppResult.Success -> read.data
            }
        // As a cancel's answer: it replaces the kept booking, untagged, so the next read asks for it whole.
        if (epoch != null && authSession.load() is SessionState.SignedIn) {
            keep(answer.data, etag = null, fetchedAt = answer.serverTime ?: booking.serverInstant(), tag = answer.language, epoch = epoch)
        }
        return AppResult.Success(booking)
    }

    override suspend fun dateChangeOptions(ref: String): AppResult<BookingDateChangeOptionsDto> = api.dateChangeOptions(ref)

    override suspend fun bookingGuides(ref: String): AppResult<List<BookingGuideDto>> = api.bookingGuides(ref)

    override suspend fun reportGuide(
        ref: String,
        request: ReportBookingGuideRequest,
    ): AppResult<GuideReportReceiptDto> = api.reportGuide(ref, request)

    override suspend fun changeDate(
        ref: String,
        departureId: String,
        date: LocalDate?,
    ): AppResult<BookingDto> = replacingTicket(ref) { api.changeDate(ref, ChangeBookingDateRequest(departureId, date)) }

    override suspend fun dateChoice(ref: String): AppResult<BookingDateChoiceDto> = api.dateChoice(ref)

    override suspend fun answerDateChoice(
        ref: String,
        request: AnswerDateChoiceRequest,
    ): AppResult<BookingDto> = replacingTicket(ref) { api.answerDateChoice(ref, request) }

    /** [send] answers the booking on another date, or cancelled: it replaces the kept one, and the kept code goes. */
    private suspend fun replacingTicket(
        ref: String,
        send: suspend () -> AppResult<Conditional<JsonObject>>,
    ): AppResult<BookingDto> {
        val epoch = safely { store.epoch() }
        val answer =
            when (val result = send()) {
                is AppResult.Failure -> return result
                // A POST has no 304; anything but a body would break the contract.
                is AppResult.Success -> result.data as? Conditional.Fresh ?: return AppResult.Failure(AppError.Serialization("no body"))
            }
        val booking =
            when (val read = decodeContract<BookingDto>(answer.data)) {
                is AppResult.Failure -> return read
                is AppResult.Success -> read.data
            }
        // Unlike a pickup change, the code changes: the old one names the date left (or an older version) and is refused at
        // boarding, so it must not show offline. The new one is read by the caller.
        forgetTicket(ref)
        // As a cancel's answer: it replaces the kept booking (details and My trips rows), untagged, so the next read asks
        // for it whole.
        if (epoch != null && authSession.load() is SessionState.SignedIn) {
            keep(answer.data, etag = null, fetchedAt = answer.serverTime ?: booking.serverInstant(), tag = answer.language, epoch = epoch)
        }
        return AppResult.Success(booking)
    }

    /** The device's store failing is no reason to fail the screen: the code then just is not kept (or not forgotten). */
    private suspend fun keep(write: suspend () -> Unit) {
        try {
            write()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "Could not update the kept boarding codes" }
        }
    }

    private suspend fun read(block: suspend () -> StoredTicketCode?): StoredTicketCode? =
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "Could not read the kept boarding codes" }
            null
        }

    private inline fun <T> runCatchingParse(parse: () -> T): T? =
        try {
            parse()
        } catch (_: IllegalArgumentException) {
            null
        }

    override val session: StateFlow<SessionState> = authSession.state

    override suspend fun currentSession(): SessionState = authSession.load()

    override suspend fun accountContact(): AccountContactDto? {
        if (authSession.load() !is SessionState.SignedIn) return null
        return (api.me() as? AppResult.Success)?.data
    }
}

private fun StoredTicketCode.dto() = TicketCodeDto(qrPayload = qrPayload, ref = ref, validFrom = validFrom, validUntil = validUntil)

/**
 * `getBookingTicket`'s answers that mean "this booking has no code": 409 `TICKET_NOT_AVAILABLE`, or 404. The repository
 * forgets a kept code on them; the ticket says there is none.
 */
internal val NO_TICKET_CODES = setOf(ApiErrorCodes.CONFLICT, ApiErrorCodes.NOT_FOUND)

private const val LOG_TAG = "BookingRepository"
