package eg.seero.feature.guide.model

import eg.seero.core.boarding.BoardedTraveller
import eg.seero.core.boarding.BoardingAnswer
import eg.seero.core.network.MoneyDto
import kotlinx.serialization.Serializable

/**
 * openapi `GuideAssignment` (MG-B2): a host's request to guide a date, as the guide sees it. Times are ISO date-times
 * with the Cairo offset, kept as text and read where they are shown or compared. [status] is text: new values may be
 * added (a status this build does not know reads as past).
 */
@Serializable
internal data class GuideAssignmentDto(
    val id: String,
    val status: String,
    val departure: GuideAssignmentDepartureDto,
    val trip: GuideAssignmentTripDto,
    val host: GuideAssignmentHostDto,
    val assignedAt: String,
    /** PENDING only: answer before this. Past it the request no longer counts, though it may still read PENDING. */
    val expiresAt: String? = null,
    val respondedAt: String? = null,
    val endedAt: String? = null,
    /** An accepted guide may withdraw until then; later, ask the host. */
    val withdrawUntil: String,
    /** Since MGP-B1: [GuideAssignmentKind] OWN (the host's own guide) or SEERO; null from an older server. */
    val kind: String? = null,
    /** Since MGP-B1: what the guide is paid for the date (SEERO: fixed once accepted); null when the host entered none. */
    val fee: MoneyDto? = null,
    /** Since MGP-B1: Seero pays the fee (accepting then needs payout details); false: settled with the host. */
    val paidThroughSeero: Boolean = false,
) {
    companion object {
        const val PENDING = "PENDING"
        const val ACCEPTED = "ACCEPTED"
        const val DECLINED = "DECLINED"
        const val WITHDRAWN = "WITHDRAWN"
        const val REMOVED = "REMOVED"
        const val EXPIRED = "EXPIRED"
    }
}

/** openapi `GuideAssignmentDeparture`. [date] and [lastDay] are Cairo dates (`YYYY-MM-DD`). */
@Serializable
internal data class GuideAssignmentDepartureDto(
    val id: String,
    val date: String,
    val lastDay: String,
    val startsAt: String,
    val endsAt: String,
    val calledOff: Boolean = false,
)

/** openapi `GuideAssignmentTrip`: [title] in the request's language. */
@Serializable
internal data class GuideAssignmentTripDto(
    val slug: String,
    val title: String,
)

/** openapi `GuideAssignmentHost`: the host's name and contact phone, nothing else of the host. */
@Serializable
internal data class GuideAssignmentHostDto(
    val name: String,
    val phone: String,
)

/**
 * openapi `GuideDeparture` (MG-B3): a date the guide accepted, as the guide sees it at the bus. No money anywhere. The
 * counts are the server's, never summed on the phone.
 */
@Serializable
internal data class GuideDepartureDto(
    val id: String,
    val assignmentId: String,
    val date: String,
    val dayLabel: String,
    val status: String,
    val startsAt: String,
    val endsAt: String,
    val lastDay: String,
    val departTime: String,
    val returnTime: String? = null,
    val trip: GuideDepartureTripDto,
    val meetingPoint: GuideMeetingPointDto? = null,
    val host: GuideAssignmentHostDto,
    val seatsBooked: Int = 0,
    val bookingsBoarded: Int = 0,
    val seatsBoarded: Int = 0,
    val phonesShownFrom: String,
    val phonesShownUntil: String,
    /** The date's WhatsApp group (MW2-B1); null while the host has set none. */
    val groupLink: GuideGroupLinkDto? = null,
    val bookings: List<GuideTravellerDto> = emptyList(),
    /**
     * Since MK-B1: the bookings grouped by pickup point, in route order (this date's time at each, bookings and seats
     * there; no money). Empty on a trip without pickups.
     */
    val pickups: List<GuideDeparturePickupDto> = emptyList(),
)

/** openapi `HostDeparturePickup` as `GuideDeparture.pickups` carries it (MK-B1): one pickup of the date and who boards there. */
@Serializable
internal data class GuideDeparturePickupDto(
    val pickup: GuidePickupDto,
    val bookings: Int,
    val seats: Int,
)

/** openapi `Pickup` (MK-B1): where the bus stops and when on this date; [dayOffset] 1 when that time is the next day's. */
@Serializable
internal data class GuidePickupDto(
    val id: String,
    val placeName: String? = null,
    val city: String? = null,
    val governorate: String? = null,
    val lat: Double,
    val lng: Double,
    val offsetMinutes: Int,
    val timeLocal: String? = null,
    val position: Int,
    val removed: Boolean? = null,
    val dayOffset: Int? = null,
)

@Serializable
internal data class GuideDepartureTripDto(
    val slug: String,
    val title: String,
    val nights: Int = 0,
)

/**
 * openapi `GuideDeparture.meetingPoint`: a `Place` plus the ticket's [timeLocal], [arriveBy] (only when the date keeps
 * the trip's usual time) and [whereToStand] (the host's meeting instructions, absent when none).
 */
@Serializable
internal data class GuideMeetingPointDto(
    val placeName: String? = null,
    val city: String? = null,
    val governorate: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val timeLocal: String? = null,
    val arriveBy: String? = null,
    val whereToStand: String? = null,
)

/** openapi `GuideDepartureGroupLink`. */
@Serializable
internal data class GuideGroupLinkDto(
    val url: String,
)

/**
 * openapi `GuideDepartureTraveller`: one booking on the bus. [phone] only between `phonesShownFrom` and
 * `phonesShownUntil` (null outside it); [boardedAt] null until boarded and after an undo.
 */
@Serializable
internal data class GuideTravellerDto(
    val ref: String,
    val name: String,
    val phone: String? = null,
    val partySize: Int = 1,
    val boardedAt: String? = null,
    val boardedBy: BoardedByDto? = null,
    val note: String? = null,
    /** Since MK-B1: the pickup it boards at, one of [GuideDepartureDto.pickups]; null on a trip without pickups. */
    val pickupId: String? = null,
)

/** openapi `BoardedBy`: [role] HOST or GUIDE (text: a new role reads as "someone"); [guideName] null for HOST and a gone guide. */
@Serializable
internal data class BoardedByDto(
    val role: String,
    val guideName: String? = null,
) {
    companion object {
        const val HOST = "HOST"
        const val GUIDE = "GUIDE"
    }
}

/** `boardTravellerAsGuide`'s body: exactly one of [qrPayload] (the scanned code's text) and [ref] (typed by hand). */
@Serializable
internal data class GuideBoardRequest(
    val qrPayload: String? = null,
    val ref: String? = null,
)

/** openapi `GuideBoarding`: the host's `Boarding` without `paid`. [booking] and [boardedAt] only with BOARDED / ALREADY_BOARDED. */
@Serializable
internal data class GuideBoardingDto(
    override val result: String,
    override val booking: GuideBoardedBookingDto? = null,
    override val boardedAt: String? = null,
    override val reason: String? = null,
    /** Since MR-B1, with `REVOKED` only: the date (ISO, Cairo) the booking was moved to; absent otherwise. */
    override val movedTo: String? = null,
) : BoardingAnswer<GuideBoardedBookingDto> {
    // The contract's values, read by core:boarding's scan engine (MG-M3); named here too for this module's tests.
    companion object {
        const val BOARDED = BoardingAnswer.BOARDED
        const val ALREADY_BOARDED = BoardingAnswer.ALREADY_BOARDED
        const val WRONG_DEPARTURE = BoardingAnswer.WRONG_DEPARTURE
        const val NOT_VALID = BoardingAnswer.NOT_VALID
        const val REASON_UNREADABLE = BoardingAnswer.REASON_UNREADABLE
        const val REASON_REVOKED = BoardingAnswer.REASON_REVOKED
        const val REASON_NOT_TODAY = BoardingAnswer.REASON_NOT_TODAY
    }
}

/** openapi `GuideBoardedBooking`: never the phone or whether it was paid. */
@Serializable
internal data class GuideBoardedBookingDto(
    override val ref: String,
    override val name: String,
    val partySize: Int = 1,
    val date: String,
    val trip: GuideAssignmentTripDto,
    /** Since MK-B1: where this party boards and the bus's time there that day, so a party at the wrong stop shows. */
    val pickup: GuidePickupDto? = null,
) : BoardedTraveller
