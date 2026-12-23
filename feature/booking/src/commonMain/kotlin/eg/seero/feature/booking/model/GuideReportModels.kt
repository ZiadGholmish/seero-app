package eg.seero.feature.booking.model

import kotlinx.serialization.Serializable

/*
 * "Report this guide" from a booking's details (MGV-M1): openapi `listMyBookingGuides` and `reportMyBookingGuide`
 * (MGV-B1), field for field. Fields not required by the contract are nullable with defaults.
 */

/** openapi `BookingGuide`: a guide who worked the traveller's date, by name; never a phone. */
@Serializable
internal data class BookingGuideDto(
    val id: String,
    val name: String,
    val photo: BookingImageDto? = null,
    /** This account has an OPEN report about the guide on this date: another one waits until staff decided it. */
    val reported: Boolean = false,
)

/** openapi `ReportBookingGuideRequest`. */
@Serializable
internal data class ReportBookingGuideRequest(
    val guideId: String,
    val reason: String,
    /** Optional; blank is none. Read by staff only. */
    val note: String? = null,
)

/** openapi `GuideReportReceipt`: what the traveller is told after filing; staff's decision is never shown. */
@Serializable
internal data class GuideReportReceiptDto(
    val id: String,
    val guideId: String,
    val reason: String,
    val status: String,
    val createdAt: String,
)

/** openapi `GuideReportReason`, in the order the sheet lists them. A string on the wire, as every enum here. */
internal object GuideReportReason {
    const val NO_SHOW = "NO_SHOW"
    const val LATE = "LATE"
    const val BEHAVIOUR = "BEHAVIOUR"
    const val SAFETY = "SAFETY"
    const val OTHER = "OTHER"

    val ALL = listOf(NO_SHOW, LATE, BEHAVIOUR, SAFETY, OTHER)

    /** openapi `ReportBookingGuideRequest.note.maxLength`. */
    const val NOTE_MAX = 1000
}
