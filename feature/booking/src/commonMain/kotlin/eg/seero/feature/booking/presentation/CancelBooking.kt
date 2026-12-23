package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.booking.model.BookingCancellationQuoteDto
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/*
 * The traveller cancels their own paid booking from its details (M6-M1, openapi `getBookingCancellationQuote` and
 * `cancelBooking`, M6-B10). The server decides everything about it: whether the booking can be cancelled now, what it
 * gives back, and how and when the money goes back. The app shows its answers and works nothing out.
 */

/** What the details know about cancelling (the quote); [None] draws nothing. */
internal sealed interface CancelOffer {
    /** Not a confirmed booking, not asked yet, or the quote could not be read: no button, no line. */
    data object None : CancelOffer

    /** The server's quote: the button when [BookingCancellationQuoteDto.cancellable], else the line saying why not. */
    data class Quoted(
        val quote: BookingCancellationQuoteDto,
    ) : CancelOffer
}

/**
 * The confirm sheet. It opens on the quote shown and reads it again at once ([checking]), so the refund confirmed is the
 * server's at that moment (the free-cancellation deadline may have passed while the page was open); confirming waits for
 * that read. [sending] while the cancel (or, after an unclear answer, the booking's re-read) is under way.
 */
internal data class CancelSheet(
    val quote: BookingCancellationQuoteDto,
    val checking: Boolean = true,
    val sending: Boolean = false,
    val problem: CancelProblem? = null,
) {
    /** The cancel may be sent: the fresh quote says it can, nothing is under way, and the server has not said no. */
    val canConfirm: Boolean
        get() = !checking && !sending && quote.cancellable && problem !is CancelProblem.Refused && problem !is CancelProblem.QuoteFailed
}

/** Why the sheet is not simply asking to confirm. */
internal sealed interface CancelProblem {
    /** No clear answer came back (no signal, a server error): it may have gone through. Trying again sends the same key. */
    data object Unclear : CancelProblem

    /** The server said no, and nothing changed: [reason] is the contract's `DEPARTURE_STARTED` / `BOOKING_NOT_CANCELLABLE`. */
    data class Refused(
        val reason: String?,
    ) : CancelProblem

    /** The fresh quote could not be read: "Try again" reads it again; nothing is sent on an old one. */
    data class QuoteFailed(
        val error: AppError,
    ) : CancelProblem

    /** Any other refusal (too many tries, …): its own message; the cancel may be tried again. */
    data class Failed(
        val error: AppError,
    ) : CancelProblem
}

/** `cancelBooking`'s and the quote's reasons for "no": both say nothing changed and trying again will not help. */
internal val CANCEL_REFUSALS = setOf(ApiErrorReasons.DEPARTURE_STARTED, ApiErrorReasons.BOOKING_NOT_CANCELLABLE)

/**
 * No clear answer to a cancel: it may have been done. A lost connection, a timeout, a body that is not ours, a server
 * error. A 4xx with a code is a clear "not done" (the contract changes nothing on CONFLICT, VALIDATION_FAILED, 404, 429).
 */
internal fun AppError.cancelOutcomeUnclear(): Boolean =
    when (this) {
        AppError.Network, AppError.Timeout, is AppError.Serialization, is AppError.Unknown -> true
        is AppError.Api ->
            (httpStatus ?: 0) >= SERVER_ERROR_FLOOR || code == ApiErrorCodes.NON_JSON_RESPONSE || code == ApiErrorCodes.UNKNOWN
    }

/** One key per cancel the traveller confirms (a UUID, as the contract asks), the same on a retry of it. */
@OptIn(ExperimentalUuidApi::class)
internal fun newCancelKey(): String = Uuid.random().toString()

private const val SERVER_ERROR_FLOOR = 500

/** The quote's free-cancellation line, as the server put it; [BookingCancellationQuoteDto.cancelDeadline] picks it. */
internal sealed interface CancelDeadline {
    /** FULL: everything back until [at] (Cairo wall time). */
    data class Until(
        val at: LocalDateTime,
    ) : CancelDeadline

    /** NONE: the deadline at [at] has passed, nothing back. */
    data class Ended(
        val at: LocalDateTime,
    ) : CancelDeadline

    /** MS-B1b: sold with no free cancellation at all (the instant is the payment time, not a deadline, so none is shown). */
    data object NoFreeCancellation : CancelDeadline
}

/**
 * The line under the refund: until / ended for FULL / NONE, "no free cancellation" when the server says the booking never
 * had any. Nothing for CALLED_OFF (a called-off date gives everything back, whatever the window) or NOT_PAID, and nothing
 * for a FULL quote flagged with no free cancellation (the server never sends it; the amount alone is then the truth).
 */
internal val BookingCancellationQuoteDto.cancelDeadline: CancelDeadline?
    get() =
        when (tier) {
            TIER_FULL -> if (noFreeCancellation) null else cairoDateTime(fullRefundUntil)?.let(CancelDeadline::Until)
            TIER_NONE ->
                if (noFreeCancellation) CancelDeadline.NoFreeCancellation else cairoDateTime(fullRefundUntil)?.let(CancelDeadline::Ended)
            else -> null
        }

// openapi `BookingCancellationQuote.tier` values the line reads.
internal const val TIER_FULL = "FULL"
internal const val TIER_NONE = "NONE"

/** An ISO-8601 instant from the server (Cairo offset), as a Cairo wall time to show; null if it does not parse. */
internal fun cairoDateTime(iso: String?): LocalDateTime? {
    if (iso == null) return null
    return try {
        Instant.parse(iso).toLocalDateTime(CAIRO)
    } catch (_: IllegalArgumentException) {
        null
    }
}

private val CAIRO = TimeZone.of("Africa/Cairo")
