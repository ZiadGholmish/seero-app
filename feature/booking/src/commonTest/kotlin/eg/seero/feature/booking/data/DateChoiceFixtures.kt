package eg.seero.feature.booking.data

import eg.seero.core.network.MoneyDto
import eg.seero.feature.booking.model.BookingDateChangeOptionsDto
import eg.seero.feature.booking.model.BookingDateChoiceAnswerDto
import eg.seero.feature.booking.model.BookingDateChoiceDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingOpenChoiceDto
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/**
 * ML-M1: `getMyBookingDateChoice` for the fixture's confirmed booking on Sat 10 Oct (`dep-1`), field for field from the
 * schema (the contract has no example): it may be answered until Tue 6 Oct, 18:00, with [DateChangeFixtures]' dates.
 */
internal object DateChoiceFixtures {
    const val ANSWER_BY = "2026-10-06T18:00:00+03:00"
    val BEFORE_DEADLINE: Instant = Instant.parse("2026-10-05T12:00:00+03:00")
    val AFTER_DEADLINE: Instant = Instant.parse("2026-10-06T18:00:01+03:00")
    val REFUND = MoneyDto(amount = 900, currencyCode = "EGP")

    fun choice(
        state: String = "OPEN",
        move: BookingDateChangeOptionsDto? = DateChangeFixtures.open().copy(changesLeft = null),
        refund: MoneyDto? = REFUND,
        answer: BookingDateChoiceAnswerDto? = null,
        departureId: String = DateChangeFixtures.CURRENT,
    ) = BookingDateChoiceDto(
        ref = "BRL-7K4M2X9P",
        departureId = departureId,
        date = LocalDate(2026, 10, 10),
        state = state,
        answerBy = ANSWER_BY,
        move = move.takeIf { state == "OPEN" },
        refund = refund,
        answer = answer,
    )

    fun movedChoice(
        by: String = "TRAVELLER",
        to: String = DateChangeFixtures.OCT_17,
    ) = choice(
        state = "ANSWERED",
        refund = null,
        answer =
            BookingDateChoiceAnswerDto(
                kind = "MOVED",
                by = by,
                at = "2026-10-05T12:00:00+03:00",
                toDepartureId = to,
                toDate = BookingFixtures.saturdays().first { it.id == to }.date,
            ),
    )

    fun cancelledChoice() =
        choice(state = "ANSWERED", answer = BookingDateChoiceAnswerDto("CANCELLED", "TRAVELLER", "2026-10-05T12:00:00+03:00"))

    /** The booking while its answer is awaited. */
    fun asked(): BookingDto =
        DateChangeFixtures.booked().copy(
            departureId = DateChangeFixtures.CURRENT,
            dateChoice = BookingOpenChoiceDto(DateChangeFixtures.CURRENT, ANSWER_BY),
        )

    /** As `answerMyBookingDateChoice` answers it: on 17 Oct, a moment later. */
    fun moved(): BookingDto =
        DateChangeFixtures.moved().copy(departureId = DateChangeFixtures.OCT_17, serverNow = "2026-10-09T23:00:00+03:00")

    /** Cancelled with everything back, left to staff to pay (`REQUESTED` without a day). */
    fun cancelled(): BookingDto =
        asked().copy(
            status = "CANCELLED",
            serverNow = "2026-10-09T23:00:00+03:00",
            dateChoice = null,
            calendar = null,
            cancellation = BookingFixtures.cancellation(expectedBy = null),
        )
}
