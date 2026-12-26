package eg.seero.core.network

/**
 * Error codes the UI branches on.
 *
 * The first group is exactly the `ApiError.code` enum in `../docs/api/openapi.yaml`
 * (the contract, whose source of truth is `seero-be/docs/api/openapi.yaml`); keep
 * it in step with that enum. A code without a localised message falls back to
 * the generic one (see `AppError.messageRes` in `core:localization`), so listing a code
 * here changes no behaviour on its own.
 *
 * Lives here, with the envelope, because only this module reads the wire format.
 * `core:localization` may not depend on `core:network`, so `messageRes` matches the
 * codes it has copy for as literals; `ErrorCodeMessagesTest` in `feature:booking`
 * (which sees both modules) pins those literals to these constants.
 */
object ApiErrorCodes {
    // ---- From the contract (`ApiError.code`) ----

    const val VALIDATION_FAILED = "VALIDATION_FAILED"
    const val UNAUTHORIZED = "UNAUTHORIZED"
    const val IDENTITY_REQUIRED = "IDENTITY_REQUIRED"
    const val FORBIDDEN = "FORBIDDEN"
    const val NOT_FOUND = "NOT_FOUND"
    const val CONFLICT = "CONFLICT"
    const val METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED"
    const val NOT_ACCEPTABLE = "NOT_ACCEPTABLE"
    const val UNSUPPORTED_MEDIA_TYPE = "UNSUPPORTED_MEDIA_TYPE"

    /** Someone else took the last seats between the list and the hold. */
    const val NO_SEATS_AVAILABLE = "NO_SEATS_AVAILABLE"

    const val DEPARTURE_NOT_OPEN = "DEPARTURE_NOT_OPEN"

    /** The hold expired before checkout completed — send the user back to date + party. */
    const val HOLD_EXPIRED = "HOLD_EXPIRED"

    const val PAYMENT_DECLINED = "PAYMENT_DECLINED"
    const val OTP_INVALID = "OTP_INVALID"
    const val OTP_RATE_LIMITED = "OTP_RATE_LIMITED"
    const val RATE_LIMITED = "RATE_LIMITED"

    /**
     * `placeHold` only (403, since M3-B13): too many of this install's, account's or phone's holds ended unpaid, so no
     * new hold until `retryAfter` seconds have passed. Waiting lists and browsing stay open.
     */
    const val HOLD_BLOCKED = "HOLD_BLOCKED"

    /**
     * 426 (since MU-B1), any call but `getAppConfig`: this build is below its platform's minimum version. The update
     * gate takes over the app (`UpgradeRequiredSignal`); a screen with a stored answer (an offline ticket) keeps it.
     */
    const val UPGRADE_REQUIRED = "UPGRADE_REQUIRED"
    const val INTERNAL_ERROR = "INTERNAL_ERROR"

    // ---- Client-side only: never sent by the backend ----

    /** `success: false` with no code — should not happen, but must not crash. */
    const val UNKNOWN = "UNKNOWN"

    /**
     * The server answered with something that is not the contract's envelope —
     * a proxy's HTML 502, a captive portal, an empty body from a crashed process.
     */
    const val NON_JSON_RESPONSE = "NON_JSON_RESPONSE"
}

/**
 * The `ApiError.reason` values the app acts on (openapi `ApiError.reason`). Branch on the code first; a reason not
 * listed here counts as none.
 */
object ApiErrorReasons {
    /**
     * FORBIDDEN (since M3-B12): the install secret is missing or wrong for this `X-Device-Id`, or the server no longer
     * knows the install. Not a sign-in problem: the tokens are kept, the install registers again.
     */
    const val INSTALL_SECRET_INVALID = "INSTALL_SECRET_INVALID"

    /**
     * CONFLICT on `startPayment` (since 2026-11-19): this hold has started its five payments (declined and abandoned
     * ones count). The booking stays HELD; the only way on is to release it and hold again.
     */
    const val PAYMENT_ATTEMPTS_EXHAUSTED = "PAYMENT_ATTEMPTS_EXHAUSTED"

    /** FORBIDDEN (since M5-B0): the signed-in host is suspended; every host route refuses until staff reinstate them. */
    const val HOST_SUSPENDED = "HOST_SUSPENDED"

    /** CONFLICT (since M5-B2): a host broadcast reaches nobody; nothing was sent or recorded. */
    const val NO_RECIPIENTS = "NO_RECIPIENTS"

    /** CONFLICT (since M5-B6): `undoBoarding` on another day than the departure's (Cairo); not worth retrying. */
    const val BOARDING_UNDO_CLOSED = "BOARDING_UNDO_CLOSED"

    /**
     * CONFLICT (since M5-B3 for a manual booking): the `Idempotency-Key` was used for another request; nothing was
     * recorded by this one. Never retry with this key.
     */
    const val IDEMPOTENCY_KEY_REUSED = "IDEMPOTENCY_KEY_REUSED"

    /** CONFLICT (since M5-B3): `markManualBookingPaid` on a booking made in the app. */
    const val NOT_A_MANUAL_BOOKING = "NOT_A_MANUAL_BOOKING"

    /** CONFLICT (since M5-B3): `markManualBookingPaid` on a manual booking no longer CONFIRMED. */
    const val BOOKING_NOT_CONFIRMED = "BOOKING_NOT_CONFIRMED"

    /**
     * CONFLICT (since M6-B5b; the traveller's own cancel since M6-B10): the departure has started (its Cairo date and
     * time), so the booking is not cancelled. Never worth retrying.
     */
    const val DEPARTURE_STARTED = "DEPARTURE_STARTED"

    /**
     * CONFLICT (since M6-B7; `cancelBooking` since M6-B10): the booking's status allows no cancellation by its traveller
     * (not paid in the app, a payment under way, expired, completed, entered by its host, its date called off).
     */
    const val BOOKING_NOT_CANCELLABLE = "BOOKING_NOT_CANCELLABLE"

    /** CONFLICT (since MW2-B1): `sendGroupLink` on a date with no WhatsApp group link (removed meanwhile); nothing sent. */
    const val NO_GROUP_LINK = "NO_GROUP_LINK"

    /**
     * FORBIDDEN (since MG-B1): staff suspended the signed-in guide, so every guide route (`/api/v1/me/guide` and below)
     * refuses until they unsuspend them. Retrying changes nothing.
     */
    const val GUIDE_SUSPENDED = "GUIDE_SUSPENDED"

    /**
     * CONFLICT (since MG-B2): the guide is asked for or working another date at that time, or marked the day unavailable
     * (`acceptGuideAssignment`). "Not available on these dates"; nothing names the other date.
     */
    const val GUIDE_NOT_AVAILABLE = "GUIDE_NOT_AVAILABLE"

    /** CONFLICT (since MG-B2): a guide's request was not answered in time and no longer counts; the host may ask again. */
    const val ASSIGNMENT_EXPIRED = "ASSIGNMENT_EXPIRED"

    /** CONFLICT (since MG-B2): the assignment is not in a state the action applies to (answered, withdrawn, removed). Reload. */
    const val ASSIGNMENT_CLOSED = "ASSIGNMENT_CLOSED"

    /** CONFLICT (since MG-B2): too close to the trip for the guide to withdraw; ask the host. */
    const val WITHDRAW_TOO_LATE = "WITHDRAW_TOO_LATE"

    /**
     * FORBIDDEN (since MG-B3): the guide has no ACCEPTED assignment on this date (any more). Leave the date's screen and
     * reload the assignments.
     */
    const val GUIDE_NOT_ASSIGNED = "GUIDE_NOT_ASSIGNED"

    /**
     * VALIDATION_FAILED (since MK-B1): the trip has several pickup points and the request named none (`placeHold`,
     * `createManualBooking`). Ask which, then send `pickupId`.
     */
    const val PICKUP_REQUIRED = "PICKUP_REQUIRED"

    /**
     * VALIDATION_FAILED (since MK-B1): `pickupId` is not one of the trip's pickup points now (`placeHold`, `startPayment`,
     * `createManualBooking`, `changeMyBookingPickup`, `broadcastToDeparture`). Read the trip's pickups again.
     */
    const val PICKUP_UNKNOWN = "PICKUP_UNKNOWN"

    /**
     * CONFLICT (since MK-B1, `changeMyBookingPickup`): the date's booking cutoff has passed, the date is not open, or the
     * booking no longer holds its seats. The pickup stays as it was; retrying will not help.
     */
    const val PICKUP_CHANGE_CLOSED = "PICKUP_CHANGE_CLOSED"

    /**
     * CONFLICT (since MR-B1, `changeMyBookingDate`): the booking changed meanwhile, or the date asked for moved to another
     * day since it was shown. Nothing moved: read the booking and its options again.
     */
    const val STALE_VERSION = "STALE_VERSION"

    /** CONFLICT (since MR-B1, `changeMyBookingDate`): the booking's date's, or the new date's, booking cutoff has passed. */
    const val CUTOFF_PASSED = "CUTOFF_PASSED"

    /** CONFLICT (since MR-B1, `changeMyBookingDate`): the trip's seat price is no longer the one the booking paid. */
    const val PRICE_DIFFERS = "PRICE_DIFFERS"

    /** CONFLICT (since MR-B1, `changeMyBookingDate`): the traveller has moved the booking as many times as allowed. */
    const val CHANGE_LIMIT_REACHED = "CHANGE_LIMIT_REACHED"

    /** VALIDATION_FAILED (since MR-B1, `changeMyBookingDate`): the date asked for is not one of the booking's trip's. */
    const val NOT_SAME_TRIP = "NOT_SAME_TRIP"

    /*
     * CONFLICT (since ML-B2, `answerMyBookingDateChoice`): nothing changed. Read the choice again after any of them.
     */

    /** The booking was not asked about that date (or no longer is). */
    const val LOW_BOOKINGS_NO_CHOICE = "LOW_BOOKINGS_NO_CHOICE"

    /** Another answer was given first, by the traveller (another phone) or by staff for them. */
    const val LOW_BOOKINGS_ALREADY_ANSWERED = "LOW_BOOKINGS_ALREADY_ANSWERED"

    /** The time to answer (`answerBy`) is over. */
    const val LOW_BOOKINGS_ANSWER_CLOSED = "LOW_BOOKINGS_ANSWER_CLOSED"

    /*
     * CONFLICT (since MPC-B1, `placeHold`, `startPayment`): the promo code does not price this booking, the same values
     * as `PromoPreview.refusal`. Show the reason under the code; book without it or try another. Nothing was charged,
     * and on `placeHold` no seat was claimed.
     */

    /** No such code. */
    const val PROMO_UNKNOWN = "PROMO_UNKNOWN"

    /** Past its last Cairo day. */
    const val PROMO_EXPIRED = "PROMO_EXPIRED"

    /** Before its first Cairo day. */
    const val PROMO_NOT_STARTED = "PROMO_NOT_STARTED"

    /** Staff paused it. */
    const val PROMO_PAUSED = "PROMO_PAUSED"

    /** Its uses are all taken (also: the last use went to someone else while the hold was being placed). */
    const val PROMO_EXHAUSTED = "PROMO_EXHAUSTED"

    /** Not for this trip, or nothing to take off. */
    const val PROMO_NOT_APPLICABLE = "PROMO_NOT_APPLICABLE"

    /** This account has used it as often as it may. */
    const val PROMO_ALREADY_USED = "PROMO_ALREADY_USED"

    /** Every `PROMO_*` refusal above, for "is this a promo refusal" checks. */
    val PROMO_REFUSALS: Set<String> =
        setOf(PROMO_UNKNOWN, PROMO_EXPIRED, PROMO_NOT_STARTED, PROMO_PAUSED, PROMO_EXHAUSTED, PROMO_NOT_APPLICABLE, PROMO_ALREADY_USED)

    /**
     * CONFLICT (since MPC-B1, `startPayment`): the booking's price changed between the check before payment and its
     * start (the code was edited or used up meanwhile). Nothing was charged; read the booking and start again.
     * Also (since MGP-B1, `assignDepartureGuide` with `kind: SEERO`): the Seero guide's day rate is not the one the host
     * was shown; nothing was asked. Read the Seero guides again.
     */
    const val PRICE_CHANGED = "PRICE_CHANGED"

    /** CONFLICT (since MG-B2, `assignDepartureGuide`): the guide is already pending or accepted on this date. */
    const val GUIDE_ALREADY_ASSIGNED = "GUIDE_ALREADY_ASSIGNED"

    /**
     * CONFLICT (since MGP-B1, `assignDepartureGuide` OWN): an approved Seero guide this host never had as their own, and
     * no current invite code of theirs was sent. Ask them as a Seero guide, or with the code they give.
     */
    const val GUIDE_SEERO_ONLY = "GUIDE_SEERO_ONLY"

    /** CONFLICT (since MGP-B1, `assignDepartureGuide` SEERO): the guide is not (any more) an approved Seero guide with a rate. */
    const val GUIDE_NOT_SEERO = "GUIDE_NOT_SEERO"

    /** CONFLICT (since MGP-B1, `rateGuideAssignment`): the date has not ended yet. */
    const val RATING_TOO_EARLY = "RATING_TOO_EARLY"

    /** CONFLICT (since MGP-B1, `rateGuideAssignment`): past the rating's `editableUntil`; it stays as it is. */
    const val RATING_LOCKED = "RATING_LOCKED"

    /**
     * CONFLICT (since MGV-B1, `reportGuideAssignment`, `reportMyBookingGuide`): before the date ends (or, for a guide who
     * left late, starts).
     */
    const val GUIDE_REPORT_TOO_EARLY = "GUIDE_REPORT_TOO_EARLY"

    /**
     * CONFLICT (since MGV-B1, `reportGuideAssignment`, `reportMyBookingGuide`): this reporter's earlier report about the
     * guide on this date is still open with staff.
     */
    const val GUIDE_REPORT_OPEN = "GUIDE_REPORT_OPEN"

    /**
     * CONFLICT (since MGP-B2, `acceptGuideAssignment`): Seero pays this request's fee and the guide has given no payout
     * details yet (`setMyGuidePayoutDetails`). The request stays PENDING: give them, then accept again.
     */
    const val GUIDE_PAYOUT_DETAILS_MISSING = "GUIDE_PAYOUT_DETAILS_MISSING"

    /**
     * CONFLICT (since MGP-B1, `submitMyGuideApplication`): the application is approved already; only the payout details
     * change now.
     */
    const val GUIDE_APPLICATION_APPROVED = "GUIDE_APPLICATION_APPROVED"

    /** CONFLICT (since MGV-B2, `submitMyGuideIdCheck`): the guide's ID is verified already, so no new photos are taken. */
    const val GUIDE_ID_ALREADY_VERIFIED = "GUIDE_ID_ALREADY_VERIFIED"
}
