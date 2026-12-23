package eg.seero.feature.booking.data

import eg.seero.feature.booking.model.BookingDateChangeOptionsDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.DateChangeDeadlineDto
import kotlinx.datetime.LocalDate

/**
 * MR-M1: `getMyBookingDateChangeOptions` for the fixture's confirmed booking on Sat 10 Oct (`dep-1`), field for field from
 * the schema (the contract has no example): it may move to Sat 17 Oct (`dep-2`) or Sat 31 Oct (`dep-4`), two moves left.
 * Free cancellation stays at its earliest (7 Oct, 05:00) after either move (MR-B1 pending decision (a)).
 */
internal object DateChangeFixtures {
    const val CURRENT = "dep-1"
    const val OCT_17 = "dep-2"
    const val OCT_31 = "dep-4"
    const val DEADLINE = "2026-10-07T05:00:00+03:00"

    fun open(
        changesLeft: Int = 2,
        current: String = CURRENT,
        ids: List<String> = listOf(OCT_17, OCT_31),
        freeCancellation: Boolean? = null,
    ): BookingDateChangeOptionsDto {
        val dates = BookingFixtures.saturdays().filter { it.id in ids }
        // MS-B1b: with no free cancellation every instant is the payment time, not a deadline.
        val deadline = if (freeCancellation == false) BookingFixtures.PAID_AT else DEADLINE
        return BookingDateChangeOptionsDto(
            allowed = true,
            changesLeft = changesLeft,
            currentDepartureId = current,
            dates = dates,
            freeCancellationUntil = deadline,
            freeCancellationUntilAfter = dates.map { DateChangeDeadlineDto(it.id, deadline) },
            freeCancellation = freeCancellation,
        )
    }

    fun blocked(
        reason: String?,
        current: String = CURRENT,
    ) = BookingDateChangeOptionsDto(
        allowed = false,
        reason = reason,
        changesLeft = 0,
        currentDepartureId = current,
        freeCancellationUntil = DEADLINE,
    )

    /** The fixture's booking, confirmed and paid, on 10 Oct. */
    fun booked(): BookingDto = BookingFixtures.heldBooking(status = "CONFIRMED", method = "card")

    /** The same booking after the move, on 17 Oct, as `changeMyBookingDate` answers it. */
    fun moved(date: String = "2026-10-17"): BookingDto = booked().copy(date = LocalDate.parse(date), dayLabel = null)
}
