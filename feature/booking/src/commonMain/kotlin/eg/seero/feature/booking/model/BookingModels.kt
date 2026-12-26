package eg.seero.feature.booking.model

import eg.seero.core.network.MoneyDto
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/*
 * Wire shapes for the date + party screen, field for field with `../docs/api/openapi.yaml`.
 *
 * This feature reads the trip and its dates itself rather than taking them from `feature:trip-details`:
 * features do not depend on each other, and only the slug and the picked departure id travel through
 * navigation (seero-modularization: "pass ids, let each feature fetch its own").
 *
 * Everything the contract does not mark `required` is nullable with a default, as the backend omits
 * nulls; the JSON parser ignores unknown keys, so an old app keeps working when a field is added.
 */

/**
 * openapi `TripDetail`, only the fields this screen shows: the heading, the per-person price and the
 * party limit. The other fields of the shape are ignored on decode.
 *
 * [nights] (M4-B0b, absent = 0): on a multi-day trip [durationLabel] is words (`2 days · 1 night`),
 * not a time range, so it is not forced left to right.
 */
@Serializable
internal data class BookingTripDto(
    val slug: String,
    val title: String,
    val durationLabel: String? = null,
    val nights: Int = 0,
    val price: MoneyDto,
    val dates: List<BookingDepartureDto> = emptyList(),
    val policy: BookingPolicyDto? = null,
    /**
     * Since MK-B1: the trip's pickup points in route order, each with its usual time. With 2+ the hold needs a
     * `pickupId` (else VALIDATION_FAILED, reason `PICKUP_REQUIRED`); with one the server takes it; empty on a trip with none.
     */
    val pickups: List<PickupDto> = emptyList(),
)

/**
 * openapi `Pickup` (MK-B1): where the bus stops to take travellers and when. [timeLocal] is the departure's start plus
 * [offsetMinutes]: the trip's usual time on `TripDetail`, that date's own on a `Booking`. [dayOffset] 1: [timeLocal] is
 * on the day after the departure's date (a pickup past midnight). [removed]: only on a booking whose pickup was since
 * taken off the trip.
 */
@Serializable
internal data class PickupDto(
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

/**
 * openapi `DeparturePickupTime` (MK-B1), on `getTrip`'s `dates` only: when the bus is at [pickupId] on that date.
 * `listTripDepartures` does not carry it, so the screen looks a date's times up in the trip's own dates first.
 */
@Serializable
internal data class DeparturePickupTimeDto(
    val pickupId: String,
    val timeLocal: String,
    val dayOffset: Int? = null,
)

/** openapi `ChangePickupRequest` (`changeMyBookingPickup`, MK-B1). */
@Serializable
internal data class ChangePickupRequest(
    val pickupId: String,
)

/**
 * openapi `BookingDateChangeOptions` (`getMyBookingDateChangeOptions`, MR-B1): whether the signed-in traveller's booking
 * may move to another date of its trip now, and to which. [reason] is the contract's `DateChangeBlock` as a string, so a
 * value added later cannot fail the decode (it reads as "cannot move"). [dates] are `Departure`s at the price the booking
 * paid, empty when not [allowed]. [freeCancellationUntilAfter] has one entry per date, matched by its departure id.
 * [freeCancellation] (MS-B1b, always sent since; absent from an older server = true): false when the booking was sold with
 * no free cancellation (a 0-day window), wherever it moves. The instants are then the moment it was paid, already past,
 * not deadlines: the sheet says "no free cancellation" instead ([noFreeCancellation]).
 */
@Serializable
internal data class BookingDateChangeOptionsDto(
    val allowed: Boolean,
    val reason: String? = null,
    val changesLeft: Int? = null,
    val currentDepartureId: String,
    val dates: List<BookingDepartureDto> = emptyList(),
    val freeCancellationUntil: String,
    val freeCancellationUntilAfter: List<DateChangeDeadlineDto> = emptyList(),
    val freeCancellation: Boolean? = null,
) {
    /** Only the server's explicit false: an older server leaves the flag out and every booking then has its deadline. */
    val noFreeCancellation: Boolean get() = freeCancellation == false
}

/** openapi `DateChangeDeadline` (MR-B1): an offered date and the free-cancellation deadline the booking would have there. */
@Serializable
internal data class DateChangeDeadlineDto(
    val departureId: String,
    val freeCancellationUntil: String,
)

/**
 * openapi `ChangeBookingDateRequest` (`changeMyBookingDate`, MR-B1). [date] is the day the picker showed for
 * [departureId], so a date moved to another day since is refused (CONFLICT `STALE_VERSION`) rather than taken.
 */
@Serializable
internal data class ChangeBookingDateRequest(
    val departureId: String,
    val date: LocalDate? = null,
)

/** openapi `BookingOpenChoice` (`Booking.dateChoice`, ML-B2): the date asked about, and until when it may be answered. */
@Serializable
internal data class BookingOpenChoiceDto(
    val departureId: String,
    val answerBy: String,
)

/**
 * openapi `BookingDateChoice` (`getMyBookingDateChoice`, ML-B2): the traveller's choice when their date has too few
 * bookings to run. [state] (`OPEN`, `ANSWERED`, `CLOSED`) is a string, so a value added later cannot fail the decode.
 * [move] is only there while OPEN: where the booking may move, with the rules of [BookingDateChangeOptionsDto] but not
 * counted nor limited. [refund] is what cancelling gives back while OPEN, and what was approved once the booking is
 * cancelled. CLOSED without a [refund]: nothing was cancelled (yet), and the app must not say it will be.
 */
@Serializable
internal data class BookingDateChoiceDto(
    val ref: String,
    val departureId: String,
    val date: LocalDate,
    val state: String,
    val answerBy: String,
    val move: BookingDateChangeOptionsDto? = null,
    val refund: MoneyDto? = null,
    val answer: BookingDateChoiceAnswerDto? = null,
)

/** openapi `BookingDateChoiceAnswer` (ML-B2). [kind] (`MOVED`, `CANCELLED`) and [by] (`TRAVELLER`, `STAFF`) are strings, as above. */
@Serializable
internal data class BookingDateChoiceAnswerDto(
    val kind: String,
    val by: String,
    val at: String,
    val toDepartureId: String? = null,
    val toDate: LocalDate? = null,
)

/**
 * openapi `AnswerDateChoiceRequest` (`answerMyBookingDateChoice`, ML-B2). [departureId] is the date **asked about**, not the
 * new one. [toDepartureId] and [toDate] only with `MOVE` (the server refuses them on `CANCEL`); [toDate] is the day the
 * picker showed, as [ChangeBookingDateRequest.date]. The route has no idempotency key: the same body again is the retry.
 */
@Serializable
internal data class AnswerDateChoiceRequest(
    val departureId: String,
    val answer: String,
    val toDepartureId: String? = null,
    val toDate: LocalDate? = null,
) {
    companion object {
        const val MOVE = "MOVE"
        const val CANCEL = "CANCEL"
    }
}

/**
 * openapi `TripDetail.policy`. [maxPartySize] is the stepper's upper bound (`policy.maxPartySize`). The free-cancellation
 * window ([freeCancellationDays] since MS-B1, [freeCancellationHours] before) is decoded but not shown here: the trip page
 * states it, and a paid booking's own deadline comes as an instant (`fullRefundUntil`, `freeCancellationUntil`).
 */
@Serializable
internal data class BookingPolicyDto(
    val freeCancellationHours: Int? = null,
    val maxPartySize: Int? = null,
    val freeCancellationDays: Int? = null,
)

/**
 * openapi `Departure` (`GET /trips/{slug}/departures`). [id] is a UUID string. [departTime] and
 * [returnTime] are "HH:mm" Cairo time; [returnTime] is on [returnDate], a later day on a multi-day
 * trip (M4-B0b; absent from older servers). [seatsRemaining] is a display hint only: the hold is the
 * authoritative check and can still answer `NO_SEATS_AVAILABLE`.
 *
 * [unavailableReason] (`SOLD_OUT`, `CANCELLED`, `CLOSED`, absent when bookable) is a string, not an
 * enum, so a reason added to the contract later cannot fail the decode; see `DateAvailability`.
 */
@Serializable
internal data class BookingDepartureDto(
    val id: String,
    val date: LocalDate,
    val dayLabel: String? = null,
    val departTime: String? = null,
    val returnTime: String? = null,
    val returnDate: LocalDate? = null,
    val seatsRemaining: Int,
    val capacity: Int,
    val soldOut: Boolean,
    val bookable: Boolean,
    val unavailableReason: String? = null,
    val price: MoneyDto,
    /** Since MK-B1, on `getTrip`'s `dates` only (absent from `listTripDepartures`): each pickup's time on this date. */
    val pickupTimes: List<DeparturePickupTimeDto>? = null,
)

/**
 * openapi `PlaceHoldRequest`. [note] since MN-B1: the booker's note to the host, trimmed, null (left out of the body)
 * when blank; at most [NOTE_MAX_LENGTH] code points, else VALIDATION_FAILED before any seat is claimed.
 */
@Serializable
internal data class PlaceHoldRequest(
    val departureId: String,
    val partySize: Int,
    val guest: GuestRequest,
    val note: String? = null,
    /** Since MK-B1: where the party boards, one of the trip's pickups; required when it has 2+, left out when it has none. */
    val pickupId: String? = null,
    /**
     * Since MPC-B1: a promo code (a shared link's `?code=`, MPC-M1): the hold is priced with it and its use reserved while
     * held. One that does not apply is CONFLICT with a `PROMO_*` reason before any seat is claimed. Left out when none.
     */
    val promoCode: String? = null,
)

/** openapi `PlaceHoldRequest.note` / `StartPaymentRequest.note` `maxLength`, counted in Unicode code points (MN-B1). */
internal const val NOTE_MAX_LENGTH = 500

/**
 * The lead contact. A booking can be made without an account (someone opens a shared link and books
 * cold), so the name and phone travel with the request rather than coming from a session.
 *
 * [locale] is left out: the contract defaults it to the request's `Accept-Language`, which is already
 * the app's stored language.
 */
@Serializable
internal data class GuestRequest(
    val name: String,
    val phone: String,
    val locale: String? = null,
)

/**
 * openapi `HeldSeats`: seats held, not yet paid for.
 *
 * [holdExpiresAt] is the server's deadline and [serverNow] the server's clock when it answered; the
 * countdown (M2-M2) runs against the first, corrected by the skew between the second and the device.
 * [total] is the server's sum: the client never multiplies a price by a party size. [fee] is not
 * served in R1.
 */
@Serializable
internal data class HeldSeatsDto(
    val ref: String,
    val departureId: String? = null,
    val partySize: Int? = null,
    val pricePerPerson: MoneyDto? = null,
    val fee: MoneyDto? = null,
    val total: MoneyDto,
    val holdExpiresAt: String,
    val serverNow: String,
    val seatsRemaining: Int? = null,
    /**
     * Since MV-B2: the methods `startPayment` takes now (`card`, `vodafone_cash`, `test_cash` where the server takes
     * it). Strings, not an enum, so a method added later cannot fail the decode; unknown ones are dropped when read
     * (`PaymentMethod.offered`). Absent (an older server): card and Vodafone Cash.
     */
    val paymentMethods: List<String>? = null,
    /** Since MPC-B1: the seats before any promo code; equals [total] without one. */
    val listTotal: MoneyDto? = null,
    /** Since MPC-B1: the code the hold is priced with; absent without one. */
    val promo: AppliedPromoDto? = null,
)

/**
 * openapi `Booking` (`GET /bookings/{ref}`), read by the held-seats screen to re-sync its countdown
 * and to show the trip summary, by Home's "Continue your booking" card, and since MV-M4 by the
 * confirmation screen (which until then decoded a Java-era flat shape that the contract's `Booking`
 * never matched, so a paid booking ended on its error view: M3-M1 review #7).
 *
 * Named for the contract's schema since MV-M5 (it was `HeldBookingDto`, from when only the held-seats screen read it).
 *
 * **A partial copy of the contract's `Booking`, on purpose:** only the fields these screens read.
 * Left out: `Place.lat`/`lng` and `Image.variants` (unknown keys are ignored on decode, so the full payload still
 * parses). `paid`, `calendar`, `canReview` and `review` are read since MV-M13 (served since MV-B3). Whoever needs one of them adds it here, nullable with a default, field-for-field with
 * `openapi.yaml`.
 *
 * [status] is a string, not an enum: anything other than `HELD` / `PAYMENT_PENDING` means the seats
 * are no longer held for this booking, and a status added later must not fail the decode. A released
 * hold reads `CANCELLED`; one past its deadline reads `EXPIRED` with no [holdExpiresAt].
 */
@Serializable
internal data class BookingDto(
    val ref: String,
    val status: String,
    val holdExpiresAt: String? = null,
    val serverNow: String,
    val trip: BookingTripSummaryDto? = null,
    val date: LocalDate,
    val dayLabel: String? = null,
    val departure: BookingDeparturePlaceDto? = null,
    val returnTime: String? = null,
    val returnDate: LocalDate? = null,
    val partySize: Int,
    val total: MoneyDto,
    /**
     * Since MV-B3: what was paid in the app for this booking, present exactly when [method] is (absent while unpaid and
     * on a booking the host entered). The ticket's "Paid" row shows it; refunds are not taken off it.
     */
    val paid: MoneyDto? = null,
    /** Since MV-B2: how it was paid (`card`, `vodafone_cash`, `test_cash`); absent while unpaid. A string, as [status]. */
    val method: String? = null,
    /** Since MV-B2, only while HELD: as [HeldSeatsDto.paymentMethods], for a hold reopened or read again. */
    val paymentMethods: List<String>? = null,
    /**
     * Since 2026-11-19, while HELD or PAYMENT_PENDING: how many more payments this hold may start (the server's cap is 5,
     * declined and abandoned ones included). 0: none, only releasing the seats and holding again goes on. Absent (an
     * older server, or another status): no cap known.
     */
    val paymentAttemptsLeft: Int? = null,
    /** Since M6-B3: the date itself was called off, whatever [status] says; the ticket says so rather than "cancelled". */
    val dateCalledOff: Boolean? = null,
    /**
     * Since M5-B3, on a booking the host entered only: true when the guest paid the host, false when they still owe the
     * host [total] (the ticket then must not say "Paid"). Absent on an app booking.
     */
    val hostPaid: Boolean? = null,
    /** Only on a paid booking (CONFIRMED, COMPLETED): D4, the host's phone is shown once paid. */
    val host: BookingHostDto? = null,
    /** Since MV-B3, only on a CONFIRMED booking whose date still runs: the event "Add to calendar" creates. */
    val calendar: BookingCalendarDto? = null,
    /**
     * Since MV-B3 on `getBooking`, only for the booking's own signed-in account (absent when opened by phone alone or
     * by another account): the booking may be reviewed now. With no [review], the details offer "Rate your trip".
     */
    val canReview: Boolean? = null,
    /** Since MV-B3 on `getBooking` wherever [canReview] is served: the review written for this booking, if any. */
    val review: BookingReviewDto? = null,
    /**
     * Since M6-B10 on `getBooking` and `cancelBooking` (not on `listMyBookings`): how a CANCELLED booking was cancelled
     * and what it gets back. Absent on every other status, and on a hold its traveller released.
     */
    val cancellation: BookingCancellationDto? = null,
    /**
     * Since MW2-B1, on `getBooking` and `listMyBookings`: the host's WhatsApp group of the date
     * (`https://chat.whatsapp.com/…`), only on a CONFIRMED booking whose date still runs; the ticket's "Join the trip
     * group". Kept with the booking on the phone (the raw answer is stored), so it opens offline too.
     */
    val groupLink: String? = null,
    /**
     * Since MN-B1, on `getBooking` and `listMyBookings`: the note the booker wrote to the host, as stored (trimmed, line
     * breaks kept), on every status; absent when none. The ticket shows it. Kept with the booking on the phone (the raw
     * answer is stored), so it shows offline too.
     */
    val note: String? = null,
    /**
     * Since MK-B1, on every answer that is a `Booking`: where it boards and when the bus is there on its date ([departure]
     * shows the same place and time). Absent on a trip without pickup points. Kept with the booking on the phone (the raw
     * answer is stored), so the ticket shows it offline, and replaced by `changeMyBookingPickup`'s answer.
     */
    val pickup: PickupDto? = null,
    /**
     * Since MPC-B2, on every answer that is a `Booking`: the departure it stands on now (`HeldSeats.departureId`,
     * `listTripDepartures`' `id`). Tells two buses of one date apart, changes when the booking moves to another date, and
     * lets a hold reopened from this read preview a code. Absent from an older server and from a booking kept on the phone
     * before it (the raw answer is stored): readers fall back to the date then.
     */
    val departureId: String? = null,
    /** Since MPC-B1: the seats before the promo code; present only with [promo]. */
    val listTotal: MoneyDto? = null,
    /**
     * Since MPC-B1: the code the booking is priced with (the receipt's discount line); [total] is after it. Absent without
     * one, and on a hold that lapsed or was released. Kept with the booking on the phone (the raw answer is stored), so
     * the ticket shows the discount offline too.
     */
    val promo: AppliedPromoDto? = null,
    /**
     * Since ML-B2, on every answer that is a `Booking`: its date has too few bookings and the traveller may still answer
     * whether to move or cancel ([BookingDateChoiceDto]). Absent once answered, after `answerBy` and on every other
     * booking. Kept with the booking on the phone, so a reader judges `answerBy` by the server's clock.
     */
    val dateChoice: BookingOpenChoiceDto? = null,
)

/**
 * openapi `AppliedPromo` (MPC-B1): the code a booking is priced with and what it took off. The contract never says who
 * pays for it.
 */
@Serializable
internal data class AppliedPromoDto(
    val code: String,
    val discount: MoneyDto,
)

/** openapi `PromoPreviewRequest` (`previewPromoCode`, MPC-B1). [code] as typed: the server ignores case and spaces. */
@Serializable
internal data class PromoPreviewRequest(
    val code: String,
    val departureId: String,
    val partySize: Int,
)

/**
 * openapi `PromoPreview` (MPC-B1): what a hold with [code] would charge now. A refusal is a 200 with [applies] false and
 * [refusal] set (the contract's `PromoRefusal`, a string so a value added later cannot fail the decode); [discount] is
 * zero then. Reserves nothing: a code that applies now may be used up by the time it is used.
 */
@Serializable
internal data class PromoPreviewDto(
    val code: String,
    val applies: Boolean,
    val refusal: String? = null,
    val listTotal: MoneyDto,
    val discount: MoneyDto,
    val total: MoneyDto,
)

/**
 * openapi `BookingCancellation` (M6-B10). [initiator] (`CUSTOMER`, `STAFF`, `DEPARTURE_CALLED_OFF`; an unknown one reads
 * as STAFF) and [refundStatus] (`REQUESTED`, `SUBMITTED`, `SUCCEEDED`, `FAILED`; absent when [refund] is 0) are strings,
 * so a value added later cannot fail the decode. [cancelledAt] and [expectedBy] are ISO-8601 instants with Cairo's offset;
 * [expectedBy] is absent while staff have yet to pay the refund back by hand, and after a failure. [refund] is the
 * server's approved amount, only ever formatted.
 */
@Serializable
internal data class BookingCancellationDto(
    val cancelledAt: String,
    val initiator: String,
    val refund: MoneyDto,
    val refundStatus: String? = null,
    val expectedBy: String? = null,
)

/**
 * openapi `BookingCancellationQuote` (`getBookingCancellationQuote`, M6-B10): what cancelling now would give back.
 * [tier] (`FULL`, `NONE`, `CALLED_OFF`, `NOT_PAID`) and [reason] (`DEPARTURE_STARTED`, `BOOKING_NOT_CANCELLABLE`, absent
 * when [cancellable] or already cancelled) are strings, as [BookingDto.status]. [suggestedRefund] and [paid] are the
 * server's money; [fullRefundUntil] an ISO-8601 instant (Cairo offset). The app never works a refund out itself.
 * [freeCancellation] (MS-B1b, always sent since; absent from an older server = true): false when the booking was sold with
 * no free cancellation (a 0-day window). The tier is then never `FULL`, and [fullRefundUntil] is the moment it was paid,
 * not a deadline: the line says "no free cancellation" instead ([noFreeCancellation]).
 */
@Serializable
internal data class BookingCancellationQuoteDto(
    val ref: String,
    val status: String,
    val tier: String,
    val paid: MoneyDto,
    val suggestedRefund: MoneyDto,
    val fullRefundUntil: String,
    val cancellable: Boolean,
    val reason: String? = null,
    val freeCancellation: Boolean? = null,
) {
    /** Only the server's explicit false: an older server leaves the flag out and every booking then has its deadline. */
    val noFreeCancellation: Boolean get() = freeCancellation == false
}

/**
 * openapi `CancelMyBookingRequest` (M6-B10): the guest's proof of ownership when no customer token is sent. The details
 * read bookings by the account's token alone (an app-paid booking is always an account's: paying needs sign-in), so the
 * app sends no body today; kept to mirror the contract.
 */
@Serializable
internal data class CancelMyBookingRequest(
    val phone: String? = null,
)

/**
 * openapi `Booking.calendar` (MV-B3): the web ticket's `.ics` event as fields. [start] and [end] are ISO-8601 date-times
 * with Cairo's offset (`2026-11-27T06:00:00+02:00`, cut to the minute); [end] is absent when the return time is not known, and the event is
 * then the moment the bus leaves. [title] is localised (else the booking's ref); [location] is where the bus leaves.
 */
@Serializable
internal data class BookingCalendarDto(
    val start: String,
    val end: String? = null,
    val title: String,
    val location: String? = null,
)

/**
 * openapi `Booking.review` (MV-B3 on `getBooking`): the review written for this booking. Only its presence is read (a
 * reviewed booking offers no "Rate your trip"); [status] is the contract's `MyReviewStatus`, kept as a string.
 */
@Serializable
internal data class BookingReviewDto(
    val id: String,
    val status: String,
    val canEdit: Boolean = false,
)

/** "Rate your trip" on a booking's details (MV-M13): My trips' own rule, now that `getBooking` serves the fields. */
internal val BookingDto.rateable: Boolean get() = canReview == true && review == null

/** openapi `Booking.host`. [phone] is openapi `Phone` (Western digits, shown as sent); [whatsappUrl] opens a chat with the host. */
@Serializable
internal data class BookingHostDto(
    val name: String? = null,
    val phone: String? = null,
    val whatsappUrl: String? = null,
)

/**
 * openapi `Booking.trip`. [itinerary] since MO-B1, on `getBooking` (and the routes answering as it does) only: the trip's
 * day in the request's language, whatever the trip's status now, so the details have it with no signal (MO-M1 keeps it).
 */
@Serializable
internal data class BookingTripSummaryDto(
    val slug: String? = null,
    val title: String? = null,
    val cardImage: BookingImageDto? = null,
    val itinerary: List<BookingItineraryStopDto>? = null,
)

/**
 * openapi `ItineraryStop` (MO-B1 on `Booking.trip`). [kind] (`transit`, `meal`, `activity`) is a string, so a kind added
 * later cannot fail the decode; [time] is "HH:mm" Cairo time.
 */
@Serializable
internal data class BookingItineraryStopDto(
    val time: String? = null,
    val text: String? = null,
    val icon: String? = null,
    val kind: String? = null,
    val approximate: Boolean? = null,
)

/** openapi `Image`, the fields this screen draws: the photo and its LQIP placeholder. */
@Serializable
internal data class BookingImageDto(
    val url: String,
    val width: Int,
    val height: Int,
    val alt: String? = null,
    val lqip: String? = null,
)

/** openapi `Booking.departure`: a `Place` plus the local departure time. [lat]/[lng] (the `Place`'s) for directions, MO-M3. */
@Serializable
internal data class BookingDeparturePlaceDto(
    val placeName: String? = null,
    val city: String? = null,
    val governorate: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val timeLocal: String? = null,
    val arriveBy: String? = null,
    val whereToStand: String? = null,
)

/** The day this date is back when that is later than the day it leaves (a multi-day trip), else null. */
internal val BookingDepartureDto.laterReturnDate: LocalDate? get() = returnDate?.takeIf { it > date }

/**
 * The same for a booking. `Booking` carries no `nights`, so a multi-day booking is one whose
 * [BookingDto.returnDate] is after its [BookingDto.date].
 */
internal val BookingDto.laterReturnDate: LocalDate? get() = returnDate?.takeIf { it > date }

/**
 * openapi `StartPaymentRequest` (`startPayment`, M3-B2). [method] is the contract's lower-case wire value (`card`,
 * `vodafone_cash`, and since MV-B2 `test_cash`). [payer] is required for every method, test cash included. [returnUrl] is where the hosted checkout sends the browser back to (the app's own link, which the
 * server must allow); left out, the provider's default page. [guestPhone] is the phone the hold was made under: it
 * proves a hold not yet on the signed-in account is this person's, in the body so it never reaches access logs.
 */
@Serializable
internal data class StartPaymentRequest(
    val method: String,
    val payer: PayerRequest,
    val returnUrl: String? = null,
    val guestPhone: String? = null,
    /**
     * Since MN-B1: the booker's note to the host, replacing the hold's (a blank one clears it); left out, the hold's is
     * kept. Sent with the note typed on the date + party step when that step handed over a hold it did not place
     * (`HoldRoute.note`), and the same again on a retry.
     */
    val note: String? = null,
    /**
     * Since MK-B1: the pickup chosen on the date + party step, replacing the hold's; left out, the hold's is kept. Sent as
     * [note] is, for a hold that step handed over without placing it (`HoldRoute.pickupId`).
     */
    val pickupId: String? = null,
    /**
     * Since MPC-B1: a promo code given at checkout. Another code than the hold's replaces it, a blank one takes the code
     * off, left out (or the hold's own) keeps it. Priced before the provider is asked, so the provider charges the
     * discounted amount; refusals are CONFLICT with a `PROMO_*` reason, or `PRICE_CHANGED`.
     */
    val promoCode: String? = null,
)

/** openapi `StartPaymentRequest.payer`: who pays. [phone] is the Vodafone Cash number when paying with it. */
@Serializable
internal data class PayerRequest(
    val name: String,
    val phone: String,
)

/**
 * openapi `PaymentStarted`. The booking is PAYMENT_PENDING from now on; the payment's outcome arrives by webhook, so
 * the app polls `getBooking`. [holdExpiresAt] is the deadline the customer already sees, unchanged.
 */
@Serializable
internal data class PaymentStartedDto(
    val paymentId: String,
    val action: PaymentActionDto,
    val holdExpiresAt: String,
)

/**
 * openapi `PaymentStarted.action`. [type] is a string, not an enum, so an action added to the contract later cannot
 * fail the decode: `REDIRECT` opens [url] (the hosted checkout), `WALLET_PENDING` has nothing to open, `CONFIRMED`
 * (MV-B2, test cash) means the booking is already paid (nothing to open, nothing to poll), anything else is treated as
 * nothing to open.
 */
@Serializable
internal data class PaymentActionDto(
    val type: String,
    val url: String? = null,
)

/**
 * openapi `TicketCode` (`getBookingTicket`, M5-B6): the booking's boarding QR. [qrPayload] is drawn as it is (byte
 * mode) and opaque to the app; [ref] is shown as text under it. [validFrom] / [validUntil] bound the departure's Cairo
 * day (ISO-8601 with the Cairo offset): a code kept for offline use is shown only until [validUntil].
 */
@Serializable
internal data class TicketCodeDto(
    val qrPayload: String,
    val ref: String,
    val validFrom: String,
    val validUntil: String,
)

/**
 * openapi `Account` (`getMe`), only the two fields "Your details" starts with for a signed-in person (MP-M5): the name
 * and phone Profile → Personal info shows. Its own copy, as feature:settings and feature:trip-details have theirs: a
 * feature never imports another's types. Both absent until the account sets them.
 */
@Serializable
internal data class AccountContactDto(
    val name: String? = null,
    val phone: String? = null,
)
