package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.booking.model.BookingDateChangeOptionsDto
import eg.seero.feature.booking.model.BookingDepartureDto

/*
 * "Change date" on a booking's details (MR-M1, openapi `getMyBookingDateChangeOptions` and `changeMyBookingDate`,
 * MR-B1). The server decides everything: whether the booking may move now, to which dates (OPEN, before their cutoff,
 * with room for the whole party, at the price it paid), and what free cancellation becomes after the move. The app shows
 * its answers, sends the date picked, and replaces the ticket with the answer.
 */

/** What the details know about moving the booking (the options); [None] draws nothing. */
internal sealed interface DateChangeOffer {
    /**
     * Not a confirmed booking on its details, not read yet, the read failed, or a block the ticket already explains (not
     * confirmed: its header says so; its date called off: the ticket says that).
     */
    data object None : DateChangeOffer

    /** "Change date": the dates it may move to now. */
    data class Open(
        val options: BookingDateChangeOptionsDto,
    ) : DateChangeOffer

    /** It may move, but no other date has room for the whole party right now: said in one line, no button. */
    data object NoDates : DateChangeOffer

    /** It cannot move now, and why ([reason], the contract's `DateChangeBlock`; one this build does not know reads generic). */
    data class Blocked(
        val reason: String?,
    ) : DateChangeOffer
}

/**
 * The details' offer for [this] answer (MR-M1): the button, a line saying why not, or nothing. [calledOff]: the ticket
 * already says the booking's date was called off (`Booking.dateCalledOff`), so `DEPARTURE_NOT_OPEN` needs no second line;
 * with the date still on and the trip off sale, the ticket says nothing, so the reason shows (review #2).
 */
internal fun BookingDateChangeOptionsDto.offer(calledOff: Boolean = false): DateChangeOffer =
    when {
        allowed && dates.isNotEmpty() -> DateChangeOffer.Open(this)
        allowed -> DateChangeOffer.NoDates
        // Its header says "not paid" / "cancelled" / "completed": a second line would only repeat it.
        reason == ApiErrorReasons.BOOKING_NOT_CONFIRMED -> DateChangeOffer.None
        reason == BLOCK_DEPARTURE_NOT_OPEN && calledOff -> DateChangeOffer.None
        else -> DateChangeOffer.Blocked(reason)
    }

/** The contract's `DateChangeBlock` for a date called off or a trip off sale (the same word as the error code). */
private const val BLOCK_DEPARTURE_NOT_OPEN = ApiErrorCodes.DEPARTURE_NOT_OPEN

/** The sheet's two steps: pick a date ([DateRows], the date step's own rows), then confirm the move. */
internal enum class DateSheetStage { Pick, Confirm }

/**
 * The "Change date" sheet. [options] are the ones it opened on (read again after a refusal that may have changed them);
 * [selectedId] the date picked, none at first. [deadlineEnded]: by the server's clock, free cancellation would already be
 * over after moving to the picked date (judged when it is picked, so the confirm says "has ended" rather than a past
 * time as "until"). [sending] while the move, or the re-read after an unclear answer, is under way.
 */
internal data class DateSheet(
    val options: BookingDateChangeOptionsDto,
    val selectedId: String? = null,
    val stage: DateSheetStage = DateSheetStage.Pick,
    val deadlineEnded: Boolean = false,
    val sending: Boolean = false,
    val problem: DateProblem? = null,
) {
    /** The date picked, among the dates offered now; null when none is (or it is no longer offered). */
    val selected: BookingDepartureDto? get() = selectedId?.let { id -> options.dates.firstOrNull { it.id == id } }

    /** The free-cancellation deadline after moving to the picked date: the server's entry for it, matched by id (never by position). */
    val deadlineAfter: String?
        get() = selectedId?.let { id -> options.freeCancellationUntilAfter.firstOrNull { it.departureId == id }?.freeCancellationUntil }

    /** MS-B1b: the booking was sold with no free cancellation, so the confirm step says so instead of any deadline. */
    val noFreeCancellation: Boolean get() = options.noFreeCancellation

    /** "Continue" on the picker: a date is picked and the server has not said this booking cannot move. */
    val canReview: Boolean get() = !sending && selected != null && problem !is DateProblem.Refused

    /** "Move my booking" on the confirm step. */
    val canConfirm: Boolean get() = stage == DateSheetStage.Confirm && canReview
}

/** Why the last move did not go through (or might not have). */
internal sealed interface DateProblem {
    /** CONFLICT `STALE_VERSION`: the booking or the dates changed meanwhile; both were read again, and the person checks and confirms again. */
    data object Stale : DateProblem

    /** NO_SEATS_AVAILABLE: that date no longer has room for the whole party; the dates were read again. */
    data object Full : DateProblem

    /**
     * Review #1: the date picked closed (its cutoff passed), was called off, or is gone (`CUTOFF_PASSED`,
     * `DEPARTURE_NOT_OPEN` or NOT_FOUND are sent for either date), while the booking itself may still move: the dates
     * were read again and the person picks another.
     */
    data object Unavailable : DateProblem

    /**
     * Review #4: no answer came, but the options read right after show the booking still on its old date: it did not
     * move (a move is one transaction). Sending it again is safe.
     */
    data object NotMoved : DateProblem

    /**
     * The booking cannot move now, whatever date is picked, and trying again will not help: [reason] is the contract's
     * (`CUTOFF_PASSED`, `CHANGE_LIMIT_REACHED`, `PRICE_DIFFERS`, `BOOKING_NOT_CONFIRMED`, `DEPARTURE_NOT_OPEN`), null for
     * one said generically (not found, another trip's date). The booking and its options are read again.
     */
    data class Refused(
        val reason: String?,
    ) : DateProblem

    /** No clear answer, and the booking still reads on its old date: it may not have moved. Trying again is safe. */
    data object Unclear : DateProblem

    /** Any other refusal (too many tries, …): its own message; the move may be tried again. */
    data class Failed(
        val error: AppError,
    ) : DateProblem
}

/** A refused move's meaning for the sheet (openapi `changeMyBookingDate`, "Refusals"). */
internal fun AppError.dateProblem(): DateProblem {
    if (cancelOutcomeUnclear()) return DateProblem.Unclear
    val api = this as? AppError.Api ?: return DateProblem.Failed(this)
    return when {
        api.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.STALE_VERSION -> DateProblem.Stale
        api.code == ApiErrorCodes.CONFLICT -> DateProblem.Refused(api.reason)
        api.code == ApiErrorCodes.NO_SEATS_AVAILABLE -> DateProblem.Full
        api.code == ApiErrorCodes.DEPARTURE_NOT_OPEN -> DateProblem.Refused(BLOCK_DEPARTURE_NOT_OPEN)
        api.code == ApiErrorCodes.NOT_FOUND -> DateProblem.Refused(null)
        // Another trip's date: the dates on screen are not the booking's trip's any more. Nothing moved; read them again.
        api.code == ApiErrorCodes.VALIDATION_FAILED && api.reason == ApiErrorReasons.NOT_SAME_TRIP -> DateProblem.Stale
        else -> DateProblem.Failed(this)
    }
}

/**
 * Refusals that may be about the date picked rather than the booking (openapi `changeMyBookingDate`: "either date"): the
 * options say which. A null reason is NOT_FOUND (an unknown `departureId`). The others (`CHANGE_LIMIT_REACHED`,
 * `PRICE_DIFFERS`, `BOOKING_NOT_CONFIRMED`) are about the booking whatever date is picked.
 */
internal val DateProblem.Refused.mayBeTheDate: Boolean
    get() = reason == null || reason == ApiErrorReasons.CUTOFF_PASSED || reason == BLOCK_DEPARTURE_NOT_OPEN

/**
 * The picked date still offered after the options were read again: the same departure, still on the same day; else none
 * (gone, full, or moved to another day: the person picks again). As the console's `keepPicked` (MR-W1).
 */
internal fun BookingDateChangeOptionsDto.keepPicked(picked: BookingDepartureDto?): String? {
    picked ?: return null
    return dates.firstOrNull { it.id == picked.id }?.takeIf { it.date == picked.date }?.id
}
