package eg.seero.push

import eg.seero.deeplink.AppDeepLinkInbox
import eg.seero.deeplink.PushPage
import eg.seero.feature.booking.di.HoldReminder

/**
 * A tap on one of our pushes (M3-M5), from Android's notification intent or iOS's notification delegate, with the
 * push's string data (openapi `registerDevice`, "Push payload"): its `link` opens like any App Link / Universal Link,
 * in the Home tab; a `waitlist_seat_opened` push also says a place opened on the date, once the page has checked it is
 * still open; a hold reminder ([ref], M3-M7) opens that hold's seats; a booking's push (cancelled, changed, a host's
 * message: [BOOKING_PUSH_TYPES], M6-M1) opens that booking's details by [ref]; a guide's `guide_assignment` push
 * (MG-M2) opens guide mode's Assignments on [assignmentId]; the pushes about a date with too few bookings (ML-M1) open
 * the page [pushPage] names. A push without a `link` (a broadcast that points nowhere)
 * just opens the app.
 */
internal fun openPush(
    link: String?,
    type: String?,
    ref: String? = null,
    assignmentId: String? = null,
    departureId: String? = null,
) {
    val inbox = AppDeepLinkInbox
    // By type, ahead of any link: the choice's push also carries the web ticket's (`/b/{ref}`).
    val page = pushPage(type, ref, departureId)
    when {
        page != null -> inbox.offerPage(page)
        // A host asked the guide to work a date (MG-B2 `guide_assignment`, MG-M2): guide mode's Assignments, on that
        // request. The push has no link (the web has no such page).
        type == TYPE_GUIDE_ASSIGNMENT && !assignmentId.isNullOrBlank() -> inbox.offerAssignment(assignmentId)
        // The hold reminder (M3-M7; the phone's own, or a server `hold_expiring` push carrying the same keys): its held
        // seats, by reference, ahead of any link.
        type == HoldReminder.TYPE && !ref.isNullOrBlank() -> inbox.offerHold(ref)
        // Its `link` is the web ticket (`/b/{ref}`), which is no app link: the details read the booking by its reference.
        type in BOOKING_PUSH_TYPES && !ref.isNullOrBlank() -> inbox.offerBooking(ref)
        !link.isNullOrBlank() -> inbox.offer(link, placeOpened = type == TYPE_SEAT_OPENED)
    }
}

/** openapi `registerDevice`'s push `type` for "a host asked you to guide a date" (MG-B2), with `assignmentId`. */
internal const val TYPE_GUIDE_ASSIGNMENT = "guide_assignment"

/**
 * The push's `assignmentId` when its [type] is `guide_assignment`; null otherwise, so an id on any other push is never
 * passed on. Android keeps it on the tap's intent with this.
 */
internal fun assignmentToOpen(
    type: String?,
    assignmentId: String?,
): String? = assignmentId?.takeIf { type == TYPE_GUIDE_ASSIGNMENT }

/** openapi `registerDevice`'s push `type` for "a place opened". */
internal const val TYPE_SEAT_OPENED = "waitlist_seat_opened"

/**
 * openapi `registerDevice`'s push types that carry a booking's `ref` and say "open `getBooking`": a booking cancelled
 * (by staff or with its date) and a booking changed (M6-B3), a host's message to the date's travellers (M5-B2), and since
 * MR-M1 a booking moved to another date (MR-B1; the details read it and its new code, replacing the one kept).
 */
internal val BOOKING_PUSH_TYPES = setOf("booking_cancelled", "booking_changed", "host_message", "booking_date_changed")

/**
 * The push's `ref` when its [type] is one a tap opens by reference (a hold reminder, a booking's push); null otherwise,
 * so a reference on any other push is never passed on. Android keeps it on the tap's intent with this.
 */
internal fun refToOpen(
    type: String?,
    ref: String?,
): String? = ref?.takeIf { type == HoldReminder.TYPE || type in BOOKING_PUSH_TYPES || type in DATE_CHOICE_PUSH_TYPES }

/** openapi `registerDevice` (ML-B3): too few booked the date, so its traveller is asked, and reminded, to move or cancel. */
internal val DATE_CHOICE_PUSH_TYPES = setOf("booking_date_choice", "booking_date_choice_reminder")

/** openapi `registerDevice` (ML-B1, ML-B3): to a host's devices, about one of their dates with too few bookings. */
internal val HOST_DATE_PUSH_TYPES =
    setOf(
        "host_date_below_minimum",
        "host_date_kept_running",
        "host_date_choice_sent",
        "host_date_hand_booked_left",
        "host_date_run_anyway",
        "host_date_called_off",
    )

/** openapi `registerDevice` (ML-B3): to a guide's devices, a date they were to work is called off. */
private const val TYPE_CREW_DATE_CALLED_OFF = "crew_date_called_off"

/** The push's `departureId` when its [type] is one a tap opens a date by (ML-M1); null otherwise, as [refToOpen]. */
internal fun departureToOpen(
    type: String?,
    departureId: String?,
): String? = departureId?.takeIf { type in HOST_DATE_PUSH_TYPES || type == TYPE_CREW_DATE_CALLED_OFF }

/** The page a push about a date with too few bookings opens (ML-M1); null for every other push. */
internal fun pushPage(
    type: String?,
    ref: String?,
    departureId: String?,
): PushPage? =
    when (type) {
        in DATE_CHOICE_PUSH_TYPES -> ref?.let(PushPage::DateChoice)
        in HOST_DATE_PUSH_TYPES -> departureId?.let(PushPage::HostDate)
        // It names no assignment, and the guide's own page of the date is gone with it: the list has it among the past ones.
        TYPE_CREW_DATE_CALLED_OFF -> PushPage.GuideAssignments
        else -> null
    }

/** The push data keys a tap reads (openapi `registerDevice`, "Push payload"). */
internal const val PUSH_LINK = "link"
internal const val PUSH_TYPE = "type"

/** A `guide_assignment` push's assignment id (MG-B2). */
internal const val PUSH_ASSIGNMENT_ID = "assignmentId"

/** The date of a host's or a guide's push (ML-B1, ML-B3). */
internal const val PUSH_DEPARTURE_ID = "departureId"

/** A hold reminder's booking reference (M3-M7). */
internal const val PUSH_REF = HoldReminder.REF_KEY
