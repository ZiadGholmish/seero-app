package eg.seero.feature.tripdetails.model

import eg.seero.core.catalog.model.BadgeDto
import eg.seero.core.catalog.model.DeparturePointDto
import eg.seero.core.catalog.model.DestinationDto
import eg.seero.core.catalog.model.ImageDto
import eg.seero.core.catalog.model.ImageVariantDto
import eg.seero.core.catalog.model.LocationDto
import eg.seero.core.catalog.model.NextDepartureDto
import eg.seero.core.catalog.model.RatingDto
import eg.seero.core.catalog.model.ReviewDto
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.network.MoneyDto
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/*
 * Wire shapes for `/api/v1/trips`, field for field with `../docs/api/openapi.yaml`.
 *
 * The trip page is [TripDetailDto] (`TripDetail`) and [DepartureDto] (`Departure`, also
 * `GET /trips/{slug}/departures`). Joining a sold-out date's
 * waiting list sends a [WaitlistRequest]. The list's own shapes (`TripPage`, `TripCard`, `Facet`, …)
 * are core:catalog's, shared with Home and the map (M4-M1c).
 *
 * The backend omits null fields, so everything the contract does not mark `required` is nullable
 * with a default here. When the backend adds a field, add it the same way: the JSON parser ignores
 * unknown keys, so an old app keeps working, and a non-nullable addition would break it instead.
 */

/**
 * openapi `TripDetail`: the [TripCardDto] fields (the contract's `allOf` merges them flat) plus the
 * trip page. [shareUrl] (M1-B5) is what the page's Share button sends, as given (MDL-M1); [dates] are the same `Departure`
 * shape as the departures endpoint. [returnLabel] (M4-B0b) is "Back Fri 22:00" on a
 * multi-day trip, absent on a day trip; not shown, the facts grid writes it from the dates (PX-M1).
 * [likeCount] / [likedByMe] (MP-B1) as on [TripCardDto]: 0 and null from an older server, [likedByMe] null for a guest.
 */
@Serializable
internal data class TripDetailDto(
    val slug: String,
    val title: String,
    val subtitle: String? = null,
    val durationLabel: String,
    val durationMinutes: Int? = null,
    val nights: Int = 0,
    val price: MoneyDto,
    val categories: List<String> = emptyList(),
    val heroImage: ImageDto? = null,
    val cardImage: ImageDto? = null,
    val nextDeparture: NextDepartureDto? = null,
    val badge: BadgeDto? = null,
    val rating: RatingDto? = null,
    val location: LocationDto? = null,
    val deck: String? = null,
    val returnLabel: String? = null,
    val departure: DeparturePointDto? = null,
    val destination: DestinationDto? = null,
    val included: List<String> = emptyList(),
    val excluded: List<String> = emptyList(),
    val itinerary: List<ItineraryStopDto> = emptyList(),
    val host: HostDto? = null,
    val tips: List<TipDto> = emptyList(),
    val reviews: ReviewsDto? = null,
    val dates: List<DepartureDto> = emptyList(),
    val policy: PolicyDto? = null,
    val gallery: List<ImageDto> = emptyList(),
    val og: OpenGraphDto? = null,
    val shareUrl: String? = null,
    val media: List<TripMediaDto>? = null,
    val likeCount: Int = 0,
    val likedByMe: Boolean? = null,
    /**
     * Since MK-B1: the trip's pickup points in route order, each with its usual time (the first is [departure]'s place).
     * Empty on a trip with none, and from an older server.
     */
    val pickups: List<TripPickupDto> = emptyList(),
)

/**
 * openapi `Pickup` (MK-B1): where the bus stops to take travellers, and its usual time there ([timeLocal], the trip's
 * usual start plus [offsetMinutes]). [dayOffset] 1: that time is on the day after the departure's date.
 */
@Serializable
internal data class TripPickupDto(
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
 * openapi `TripMedia` (M5-B4; drawn since MV-M3): one item of [TripDetailDto.media], the whole gallery, photos and videos
 * in the back-office's order. Flat, as the contract has it: a `photo` is an `Image` ([url] its original, [variants]); a
 * `video` is a progressive MP4 at [url], [width] × [height] as displayed, [durationSeconds] long, shown as [poster] until
 * it plays ([lqip] is the poster's). [kind] is kept as a string: a kind this build does not know is skipped, as the
 * contract asks. `media` is absent from servers before M5-B4, and then the page falls back to `gallery`.
 */
@Serializable
internal data class TripMediaDto(
    val kind: String,
    val url: String,
    val width: Int,
    val height: Int,
    val alt: String? = null,
    val lqip: String? = null,
    val variants: List<ImageVariantDto> = emptyList(),
    val durationSeconds: Int? = null,
    val poster: ImageDto? = null,
)

/**
 * One stop of the day. [time] is "HH:mm"; [approximate] means the client prints it as approximate.
 * [icon] is a Material Symbols name and [kind] the contract's lowercase `transit`/`meal`/`activity`,
 * both kept as strings so a new value falls back instead of failing the page.
 */
@Serializable
internal data class ItineraryStopDto(
    val time: String? = null,
    val text: String? = null,
    val icon: String? = null,
    val kind: String? = null,
    val approximate: Boolean = false,
)

/**
 * The host card. [name] is what is shown. [avatar] may be absent (a host without one), so the card
 * falls back to the initial. The public page carries no phone number: that is only on a paid booking
 * (product decision D4).
 *
 * [slug] opens the host's page (M4-M10, `getHost`); absent from servers before M4-B7, and then the card
 * is not tappable. [kind] is the contract's `HostKind` as a string, read as feature:host's
 * `HostProfileDto.kind` is (an unknown value is a person).
 */
@Serializable
internal data class HostDto(
    val slug: String? = null,
    val kind: String? = null,
    val name: String? = null,
    val avatar: ImageDto? = null,
    val role: String? = null,
    val tripsRun: Int? = null,
    val verified: Boolean = false,
)

/** A host tip. [key] is the contract's lowercase `bring`/`best_time`/`look_out`/`know`. */
@Serializable
internal data class TipDto(
    val key: String? = null,
    val title: String? = null,
    val body: String? = null,
)

/**
 * The trip's rating summary and a preview of the reviews under it. Since M4-B10 the server derives
 * [average] and [count] from the trip's review rows (before, they were authored and could exceed the
 * real list); a trip with no reviews has no [average] and a [count] of 0. The full list
 * (`listReviews?trip=`) carries its own summary.
 */
@Serializable
internal data class ReviewsDto(
    val average: Double? = null,
    val count: Int? = null,
    val items: List<ReviewDto> = emptyList(),
)

/**
 * The rules the booking engine applies, stated on the page (openapi `TripDetail.policy`). Every
 * seat is charged the trip's price whatever the passenger's age (product decision D1), so there is no
 * child rule to state. Since MS-B1 staff set the free-cancellation window in days in the console
 * ([freeCancellationDays], 0 = none); [freeCancellationHours] is the same window × 24, all an older server sends.
 */
@Serializable
internal data class PolicyDto(
    val freeCancellationHours: Int? = null,
    val maxPartySize: Int? = null,
    val freeCancellationDays: Int? = null,
)

/** Link-preview fields; the app does not render them. */
@Serializable
internal data class OpenGraphDto(
    val image: ImageDto? = null,
    val title: String? = null,
    val description: String? = null,
)

/**
 * openapi `Departure`: one date and the seat inventory of record. [id] is a UUID string. [departTime]
 * and [returnTime] are "HH:mm" Cairo time; [returnTime] falls on [returnDate], which is [date] on a
 * day trip and later on a multi-day one (M4-B0b; absent from older servers). [dayLabel] is the server's localised "Sat 10 Oct"; the
 * date card formats [date] itself because it shows the day and the date on two lines.
 *
 * [seatsRemaining] is a display hint only. It is read at list time and can be stale by the time
 * the user taps; the authoritative check is the conditional update the backend runs when placing a
 * hold, which is why a hold can still fail with `NO_SEATS_AVAILABLE` against a date that looked
 * bookable. [bookable] is false when sold out, cancelled or past the cutoff.
 *
 * [unavailableReason] says why a date cannot be booked (`SOLD_OUT`, `CANCELLED`, `CLOSED`) and is
 * absent when it can. It is a string, not an enum, because the contract may add a reason and an
 * unknown enum value would fail the whole page's decode; see `DateAvailability` for how it is read.
 */
@Serializable
internal data class DepartureDto(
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
)

/**
 * openapi `WaitlistRequest` (`POST /departures/{departureId}/waitlist`, `joinWaitlist`): an email and a
 * party size for a sold-out date (D3: only `SOLD_OUT` has a list). [email] replaced `phone` in M4-B9; it is
 * sent trimmed and checked against the server's rule first (`WaitlistEmail`).
 *
 * [locale] is left out (null is not sent): the contract defaults it to the request's
 * `Accept-Language`, which is already the app's stored language.
 */
@Serializable
internal data class WaitlistRequest(
    val email: String,
    val partySize: Int,
    val locale: String? = null,
)

/**
 * openapi `Account` (`getMe`), only the field the trip page uses: the email a signed-in person's waiting-list form is
 * prefilled with (M3-M5). Its own copy, as feature:settings has one: a feature never imports another's types.
 * Absent when the provider gave none (Apple may not).
 */
@Serializable
internal data class AccountEmailDto(
    val email: String? = null,
)

/** True for a trip that stays away overnight: its duration label is words, not a time range. */
internal val TripDetailDto.isMultiDay: Boolean get() = nights > 0

/** The day this date is back, when that is a later day than it leaves (a multi-day trip); else null. */
internal val DepartureDto.laterReturnDate: LocalDate? get() = returnDate?.takeIf { it > date }
