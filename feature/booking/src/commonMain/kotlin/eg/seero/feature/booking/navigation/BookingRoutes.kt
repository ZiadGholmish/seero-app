package eg.seero.feature.booking.navigation

import kotlinx.serialization.Serializable

/**
 * Date + party for one trip. [departureId] is the date picked on the trip page (a UUID string, as
 * the contract has it); it starts selected if it can still be booked.
 */
@Serializable
data class BookingRoute(
    val slug: String,
    val departureId: String,
    /**
     * MPC-M1: a promo code from the link the trip was opened by (`?code=` on `/t/{slug}` or a campaign's `/c/{slug}`): the
     * hold is placed with it, so its use is kept for this booking while the seats are held. Null: none.
     */
    val promoCode: String? = null,
)

/**
 * The held seats, handed over from date + party: everything the next screen needs without reading
 * the booking again.
 *
 * [holdExpiresAt] and [serverNow] are the server's ISO-8601 instants from `HeldSeats`; the countdown
 * (M2-M2) runs against the deadline corrected by the skew between [serverNow] and the device clock.
 * [totalAmount] + [totalCurrency] are the server's total, because the client never computes one; [totalPiastres] is
 * its exact amount (M3-M15), null from a server before M3-B3b (the whole pounds then stand in).
 * [guestPhone] is the guest's proof of ownership: without an account, `GET /bookings/{ref}` and
 * `DELETE /bookings/{ref}/hold` need it.
 *
 * [holdExpiresAt] + [serverNow] must come from the latest server answer: the screen's first deadline
 * is built from them before its own re-read lands, and stays if that re-read fails. A hold reopened
 * later (Home's "Continue your booking" card, or handed back instead of a second hold) passes a
 * fresh pair, and the hold's full length, the progress bar's 100 %, in [holdLengthSeconds], since a
 * fresh pair no longer measures it. Null when the pair is the placement's own (the bar then measures
 * `holdExpiresAt − serverNow`).
 *
 * [paymentMethods] is the server's `HeldSeats.paymentMethods` / `Booking.paymentMethods` (MV-B2), as wire strings, so
 * test cash shows from the first frame where the server takes it; the screen's own read of a HELD booking refreshes it.
 * Null when the server sent none (an older server: card and Vodafone Cash).
 *
 * [note] (MN-M1): the note to the host typed on the date + party step, trimmed, sent again with `startPayment`
 * (`StartPaymentRequest.note`). It matters when that step handed over the hold this device already had: no new hold
 * took the note then. Null (nothing typed, or a hold reopened from elsewhere) leaves the note out, which keeps the
 * hold's own. [pickupId] (MK-M1) travels the same way.
 */
@Serializable
data class HoldRoute(
    val ref: String,
    val holdExpiresAt: String,
    val serverNow: String,
    val totalAmount: Long,
    val totalCurrency: String,
    val guestPhone: String,
    val holdLengthSeconds: Long? = null,
    val paymentMethods: List<String>? = null,
    val totalPiastres: Long? = null,
    val note: String? = null,
    /**
     * MK-M1: the pickup point picked on the date + party step, sent again with `startPayment`
     * (`StartPaymentRequest.pickupId`), as [note] is, for a hold that step handed over without placing it. Null leaves
     * the hold's own pickup.
     */
    val pickupId: String? = null,
    /**
     * MPC-M1: the date the seats are on and how many, which the checkout's live promo preview prices (`previewPromoCode`).
     * A hold reopened from a read takes the read's (`Booking.departureId`, MPC-B2), else the one stored with the hold. Null
     * only when neither has one (an older server, the hold placed on another install): no new code is offered then.
     */
    val departureId: String? = null,
    val partySize: Int? = null,
    /** MPC-M1: the seats before the hold's promo code (`HeldSeats.listTotal`), in [totalCurrency]; null without one. */
    val listTotalAmount: Long? = null,
    val listTotalPiastres: Long? = null,
    /** MPC-M1: the code the hold is priced with (`HeldSeats.promo`) and what it took off, in [totalCurrency]. */
    val promoCode: String? = null,
    val promoDiscountAmount: Long? = null,
    val promoDiscountPiastres: Long? = null,
    /**
     * MPC-M1: a link's code the hold is not priced with: the date + party step handed over a hold it did not place, or
     * the hold refused the code ([offeredPromoRefusal], a `PROMO_*` reason) and was placed without it. The checkout starts
     * with it in its field, saying why when refused.
     */
    val offeredPromoCode: String? = null,
    val offeredPromoRefusal: String? = null,
    /**
     * GAP-M1 (user 2026-12-18, "ask for name and phone once"): the name typed on the date + party step, which with
     * [guestPhone] is the booking's contact and the payer: checkout starts its payer fields with both (editable), and a
     * sign-in at checkout fills the account's missing fields from them. Null for a hold reopened from a read (the
     * customer's `Booking` carries no guest name): the account's name stands in then.
     */
    val guestName: String? = null,
)

/**
 * The held seats by reference only (M3-M7): a tap on the "your hold is about to expire" reminder. Read again before the
 * held seats open, since the reminder carries neither the guest's phone nor a fresh deadline.
 */
@Serializable
data class OpenHoldRoute(
    val ref: String,
)

/**
 * The booking's ticket keys on the booking reference — the thing the user is told to keep, and the thing a "where is
 * my booking" deep link will carry.
 *
 * [details] (MV-M6): opened as a booking to look at (a My trips row, a notification) rather than right after paying.
 * The bar then says "Booking details" and the ticket offers the trip's page instead of "Trips". Whether it offers
 * "Rate your trip" is the booking's own `canReview`, read with it (`getBooking` since MV-B3; MV-M13 took the flag out
 * of the route, where it went stale once the review was sent).
 */
@Serializable
data class BookingConfirmedRoute(
    val ref: String,
    val details: Boolean = false,
)

/** The choice when booking [ref]'s date has too few bookings to run (ML-M1): move to another date, or cancel. */
@Serializable
data class DateChoiceRoute(
    val ref: String,
)
