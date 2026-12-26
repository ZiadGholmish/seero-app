package eg.seero.feature.mytrips.model

import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.network.MoneyDto
import kotlinx.serialization.Serializable

/**
 * openapi `Booking`, as `listMyBookings` serves it: only the fields My trips shows. A partial copy on
 * purpose (as feature:booking's `BookingDto`); the parser ignores the rest (`host`, `calendar`, …).
 */
@Serializable
internal data class MyBookingDto(
    val ref: String,
    val status: String,
    val date: String,
    val partySize: Int,
    val total: MoneyDto? = null,
    val dayLabel: String? = null,
    val holdExpiresAt: String? = null,
    val trip: MyTripDto? = null,
    val departure: MyDepartureDto? = null,
    /** Since M3-B7, `listMyBookings` only: the booking may be reviewed now ("Rate your trip", M3-M4). */
    val canReview: Boolean = false,
    /** Since M3-B7, `listMyBookings` only: the review written for this booking, if any. */
    val review: MyBookingReviewDto? = null,
    /**
     * Since MV-B2: how the booking was paid (`card`, `vodafone_cash`, `test_cash`); absent while unpaid and on a booking
     * the host entered. A string, so a method added later cannot fail the decode; an unknown one shows nothing.
     */
    val method: String? = null,
    /**
     * Since MK-B1: where the booking boards and the bus's time there. [departure] carries the same time but not
     * `dayOffset`, so a pickup past midnight is read from here to say it is the next day's.
     */
    val pickup: MyPickupDto? = null,
    /** Since ML-B2: the traveller is asked to move or cancel (too few booked the date); null on every other booking. */
    val dateChoice: MyDateChoiceDto? = null,
)

/** openapi `BookingOpenChoice` (ML-B2), only what a row needs: until when the traveller may answer. */
@Serializable
internal data class MyDateChoiceDto(
    val answerBy: String,
)

/** openapi `Pickup` (MK-B1), only the fields a row shows: the bus's time there and whether it is the next day's. */
@Serializable
internal data class MyPickupDto(
    val timeLocal: String? = null,
    val dayOffset: Int? = null,
)

/** openapi `Booking.review` (M3-B7): the booking's review and where moderation has it. */
@Serializable
internal data class MyBookingReviewDto(
    val id: String,
    val status: String,
    val canEdit: Boolean = false,
)

/** openapi `MyReviewStatus`. The contract says to read an unknown value as [Pending]. */
internal enum class ReviewStatus {
    Pending,
    Published,
    Rejected,
    ;

    companion object {
        fun of(wire: String): ReviewStatus =
            when (wire) {
                "published" -> Published
                "rejected" -> Rejected
                else -> Pending
            }
    }
}

/** openapi `Booking.trip` / `MyWaitlistEntry.trip`. */
@Serializable
internal data class MyTripDto(
    val slug: String? = null,
    val title: String? = null,
    val cardImage: ImageDto? = null,
)

/** openapi `Booking.departure`: only the time is shown here. */
@Serializable
internal data class MyDepartureDto(
    val timeLocal: String? = null,
)

/**
 * openapi `TicketCode` (`getBookingTicket`): the boarding QR My trips fetches ahead for the bookings due within a week
 * (MO-M2), so the ticket opens with no signal. This feature never draws it: it only keeps it (core:database), as served.
 */
@Serializable
internal data class MyTicketCodeDto(
    val qrPayload: String,
    val ref: String,
    val validFrom: String,
    val validUntil: String,
)

/** openapi `MyWaitlistEntry`. [seatsRemaining] is a display hint; the hold decides. */
@Serializable
internal data class MyWaitlistEntryDto(
    val id: String,
    val departureId: String,
    val date: String,
    val partySize: Int,
    val dayLabel: String? = null,
    val departTime: String? = null,
    val locale: String? = null,
    val joinedAt: String? = null,
    val seatsRemaining: Int = 0,
    val soldOut: Boolean = true,
    val bookable: Boolean = false,
    val unavailableReason: String? = null,
    val trip: MyTripDto? = null,
)

/** openapi `Booking.status`. An unknown value (a later server) reads as [Other]. */
internal enum class BookingStatus {
    Held,
    PaymentPending,
    Confirmed,
    Completed,
    Cancelled,
    Expired,
    Other,
    ;

    companion object {
        fun of(wire: String): BookingStatus =
            when (wire) {
                "HELD" -> Held
                "PAYMENT_PENDING" -> PaymentPending
                "CONFIRMED" -> Confirmed
                "COMPLETED" -> Completed
                "CANCELLED" -> Cancelled
                "EXPIRED" -> Expired
                else -> Other
            }
    }
}
