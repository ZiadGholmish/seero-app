package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.feature.booking.data.KeptBooking
import eg.seero.feature.booking.data.KeptCode
import eg.seero.feature.booking.model.AnswerDateChoiceRequest
import eg.seero.feature.booking.model.BookingDateChoiceDto
import eg.seero.feature.booking.model.BookingDto
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/*
 * The choice a traveller has when their date has too few bookings to run (ML-M1, openapi `getMyBookingDateChoice` and
 * `answerMyBookingDateChoice`): move to another date of the trip, or cancel with everything back. The server decides who
 * is asked, until when, where they may move and what they get back; the app shows it and sends one answer.
 */

/** What the choice page shows, from the server's `state` and `answer`. */
internal sealed interface DateChoicePage {
    /** It may be answered now. */
    data class Open(
        val choice: BookingDateChoiceDto,
    ) : DateChoicePage

    /** Answered: the booking moved to [date] (null when unknown), by our staff when [byStaff]. See [withDateOf]. */
    data class Moved(
        val date: LocalDate?,
        val byStaff: Boolean = false,
    ) : DateChoicePage

    /** Answered: cancelled, with [refund] approved. */
    data class Cancelled(
        val refund: MoneyDto?,
    ) : DateChoicePage

    /**
     * Not answered in time, or the date was called off first. With a [refund] the booking was cancelled; without one it
     * may well still stand (a traveller who could not be told is never cancelled by the server), so nothing is promised.
     */
    data class Closed(
        val refund: MoneyDto?,
    ) : DateChoicePage

    /** A state or an answer this build does not know: only the way to the booking. */
    data object Unknown : DateChoicePage

    /** NOT_FOUND: this booking was never asked (or is not theirs). The booking's own page says what there is to say. */
    data object NotAsked : DateChoicePage
}

internal fun BookingDateChoiceDto.page(): DateChoicePage =
    when (state) {
        STATE_OPEN -> DateChoicePage.Open(this)
        STATE_ANSWERED ->
            when (answer?.kind) {
                ANSWER_MOVED -> DateChoicePage.Moved(date = answer.toDate, byStaff = answer.by == BY_STAFF)
                ANSWER_CANCELLED -> DateChoicePage.Cancelled(refund)
                else -> DateChoicePage.Unknown
            }
        STATE_CLOSED -> DateChoicePage.Closed(refund)
        else -> DateChoicePage.Unknown
    }

/** Whether the booking is still on the date [choice] asks about; one kept without its departure's id is told by the day. */
private fun BookingDto.isOnDateOf(choice: BookingDateChoiceDto): Boolean =
    departureId?.let { it == choice.departureId } ?: (date == choice.date)

/**
 * Whether the booking, read just now, was cancelled or moved in a way [choice] does not tell, so that its kept code cannot be
 * trusted. Where the answer moved it, [outdatesCode] has judged the code already, and the booking the phone knew [before] may
 * be older than a good code.
 */
internal fun BookingDto.leftUntold(
    before: BookingDto?,
    choice: BookingDateChoiceDto,
): Boolean {
    if (ticketState != TicketState.Confirmed) return true
    val whereMoved = departureId != null && departureId == choice.answer?.toDepartureId
    return !whereMoved && before.movedFrom(this)
}

/**
 * Whether [this] choice says that the boarding code [kept] on the phone boards nobody any more. The one place that decides
 * it, from what is on the phone alone, so it needs no read that may fail:
 *
 * - **Cancelled** (answered so, or closed with a refund): yes.
 * - **Moved**: when the server last confirmed the code before it moved the booking. Both times are the server's, so neither
 *   the phone's clock counts nor the booking kept beside the code, which may be older or newer than it.
 */
internal fun BookingDateChoiceDto.outdatesCode(kept: KeptCode?): Boolean =
    when (val page = page()) {
        is DateChoicePage.Cancelled -> true
        is DateChoicePage.Closed -> page.refund != null
        is DateChoicePage.Moved -> kept != null && outdates(kept)
        else -> false
    }

/**
 * `Date` headers have whole seconds, so seconds are compared. Within one second (or with an answer's time that does not
 * parse) the times do not tell: the code stays, as it may be the new one, unless its day proves it old, being the day asked
 * about when the booking moved to another. An old code of a move between two buses of one day may so stay; its tag no longer
 * matches, so the next read of the code replaces it.
 */
private fun BookingDateChoiceDto.outdates(kept: KeptCode): Boolean {
    val moved = answeredAt?.epochSeconds
    val confirmed = kept.confirmedAt.epochSeconds
    if (moved != null && confirmed != moved) return confirmed < moved
    val movedTo = answer?.toDate
    return movedTo != null && movedTo != date && cairoDateTime(kept.code.validFrom)?.date == date
}

private val BookingDateChoiceDto.answeredAt: Instant?
    get() = answer?.at?.let(::instantOrNull)

/**
 * The page before the booking is read again, with [kept] as the phone has it. That one only counts if it was read since the
 * answer: an older one names a date the booking left, maybe not even the one asked about.
 */
internal fun BookingDateChoiceDto.pageWith(kept: KeptBooking?): DateChoicePage {
    val moved = answeredAt?.epochSeconds
    val since = kept?.takeIf { moved != null && it.updatedAt.epochSeconds >= moved }
    return page().withDateOf(since?.booking, this)
}

/**
 * A move's page with the date [booking] (read since the answer) is on now: the answer is history, and the booking may have
 * moved again. One still on the date asked about was read in the answer's own second, just before it, and says nothing; nor
 * does one no longer a ticket. Moved again, it is not said by whom: the answer only knows who made the first move.
 */
internal fun DateChoicePage.withDateOf(
    booking: BookingDto?,
    choice: BookingDateChoiceDto,
): DateChoicePage {
    if (this !is DateChoicePage.Moved || booking?.ticketState != TicketState.Confirmed) return this
    return if (booking.isOnDateOf(choice) || booking.date == date) this else DateChoicePage.Moved(booking.date)
}

/** The page for the booking [this] an answer brought back: cancelled (also when it was cancelled before a retry), else moved. */
internal fun BookingDto.answeredPage(): DateChoicePage =
    when (ticketState) {
        TicketState.Cancelled, TicketState.CalledOff -> DateChoicePage.Cancelled(cancellation?.refund)
        else -> DateChoicePage.Moved(date)
    }

/** Whether the choice reads answered with exactly what [request] asked for: a lost answer that did arrive. */
internal fun BookingDateChoiceDto.answeredWith(request: AnswerDateChoiceRequest): Boolean =
    state == STATE_ANSWERED &&
        departureId == request.departureId &&
        when (request.answer) {
            AnswerDateChoiceRequest.CANCEL -> answer?.kind == ANSWER_CANCELLED
            else -> answer?.kind == ANSWER_MOVED && answer.toDepartureId == request.toDepartureId
        }

/** Said above the page after an answer that was not taken; the page under it is the choice as read again. */
internal sealed interface DateChoiceNotice {
    /** The date picked is full, gone or changed, or the booking cannot move: the "Change date" sheet's own words. */
    data class Date(
        val problem: DateProblem,
    ) : DateChoiceNotice

    /** Another answer was given first (another phone, or our staff). */
    data object AlreadyAnswered : DateChoiceNotice

    /** The cancel was refused while the choice is still open. */
    data object NotCancelled : DateChoiceNotice
}

/** The "cancel with everything back" confirm sheet; [refund] is the server's amount. */
internal data class ChoiceCancelSheet(
    val refund: MoneyDto?,
    val sending: Boolean = false,
    val problem: ChoiceCancelProblem? = null,
)

internal sealed interface ChoiceCancelProblem {
    /** No clear answer, and the choice could not be read either. The same answer again is safe. */
    data object Unclear : ChoiceCancelProblem

    /** No answer came, but the choice is still open: nothing was cancelled. */
    data object NotCancelled : ChoiceCancelProblem

    /** Any other refusal (too many tries, …): its own message. */
    data class Failed(
        val error: AppError,
    ) : ChoiceCancelProblem
}

/**
 * What a clear "no" to [request] says above the choice read again; null when the refusal is not about the choice (too many
 * tries, signed out): it is then said in the sheet and nothing is read again.
 */
internal fun AppError.choiceNotice(request: AnswerDateChoiceRequest): DateChoiceNotice? {
    if ((this as? AppError.Api)?.reason == ApiErrorReasons.LOW_BOOKINGS_ALREADY_ANSWERED) return DateChoiceNotice.AlreadyAnswered
    if (request.answer == AnswerDateChoiceRequest.CANCEL) {
        return if (isAboutTheChoice) DateChoiceNotice.NotCancelled else null
    }
    return when (val problem = dateProblem()) {
        is DateProblem.Failed, DateProblem.Unclear -> null
        is DateProblem.Refused ->
            when {
                problem.reason in LOW_BOOKINGS_REASONS -> DateChoiceNotice.Date(DateProblem.NotMoved)
                problem.mayBeTheDate -> DateChoiceNotice.Date(DateProblem.Unavailable)
                else -> DateChoiceNotice.Date(problem)
            }
        else -> DateChoiceNotice.Date(problem)
    }
}

/** Nobody is signed in any more: only signing in helps, not "Try again". */
internal val AppError.signedOut: Boolean
    get() = (this as? AppError.Api)?.code == ApiErrorCodes.UNAUTHORIZED

private val AppError.isAboutTheChoice: Boolean
    get() = (this as? AppError.Api)?.code in setOf(ApiErrorCodes.CONFLICT, ApiErrorCodes.NOT_FOUND, ApiErrorCodes.DEPARTURE_NOT_OPEN)

private val LOW_BOOKINGS_REASONS = setOf(ApiErrorReasons.LOW_BOOKINGS_NO_CHOICE, ApiErrorReasons.LOW_BOOKINGS_ANSWER_CLOSED)

// openapi `BookingDateChoice.state`, `BookingDateChoiceAnswer.kind` and `.by`.
private const val STATE_OPEN = "OPEN"
private const val STATE_ANSWERED = "ANSWERED"
private const val STATE_CLOSED = "CLOSED"
private const val ANSWER_MOVED = "MOVED"
private const val ANSWER_CANCELLED = "CANCELLED"
private const val BY_STAFF = "STAFF"
