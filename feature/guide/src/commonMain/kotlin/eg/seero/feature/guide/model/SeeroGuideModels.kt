package eg.seero.feature.guide.model

import eg.seero.core.network.MoneyDto
import kotlinx.serialization.Serializable

/*
 * Seero guides (MGP-B1 applications, MGP-B2 payout details and earnings), as the guide sees them. Every amount is the
 * server's: the app formats it and never adds one to another (rule 6). Enumerations are text, so a value newer than
 * this build reads as a generic one instead of failing the parse.
 */

/** openapi `SeeroGuideStatus`. */
internal object SeeroGuideStatus {
    const val APPLIED = "APPLIED"
    const val APPROVED = "APPROVED"
    const val REJECTED = "REJECTED"
}

/** openapi `GuideIdCheckStatus` (MGV-B2). */
internal object GuideIdCheckStatus {
    const val NOT_SUBMITTED = "NOT_SUBMITTED"
    const val SUBMITTED = "SUBMITTED"
    const val VERIFIED = "VERIFIED"
    const val REJECTED = "REJECTED"
}

/**
 * openapi `GuideIdCheck` (MGV-B2): the guide's ID check as the guide sees it; never the photos, who decided or the ID's
 * digits. [status] is text, so a state newer than this build reads as "being checked".
 */
@Serializable
internal data class GuideIdCheckDto(
    val status: String,
    /** The last upload; absent while NOT_SUBMITTED. */
    val submittedAt: String? = null,
    /** When staff verified or rejected it. */
    val decidedAt: String? = null,
    /** REJECTED only: why, from staff. */
    val rejectReason: String? = null,
)

/** openapi `PayoutMethod`: where Seero pays a guide (not `HostPayoutMethod`, which names how a payout was sent). */
internal object PayoutMethod {
    const val IBAN = "IBAN"
    const val INSTAPAY = "INSTAPAY"
}

/** openapi `HostPayoutMethod`, as `GuideEarningsPayout.method` carries it: how a payout was sent. */
internal object SentPayoutMethod {
    const val BANK = "BANK"
    const val INSTAPAY = "INSTAPAY"
}

/** openapi `GuidePayoutStatus`. */
internal object GuidePayoutStatus {
    const val PAID = "PAID"
    const val VOID = "VOID"
}

/** openapi `GuideAssignmentKind`. */
internal object GuideAssignmentKind {
    const val OWN = "OWN"
    const val SEERO = "SEERO"
}

/**
 * openapi `GuidePayoutRequest`. [details] is the full IBAN or InstaPay address: it only ever travels in this body, is
 * never kept on the phone after the save, never logged, and never put in an error message.
 */
@Serializable
internal data class GuidePayoutRequest(
    val method: String,
    val holderName: String,
    val details: String,
) {
    // A data class would print the IBAN in a log or a crash report; this one never does.
    override fun toString(): String = "GuidePayoutRequest(method=$method)"
}

/** openapi `GuidePayout`: where Seero pays the guide, masked ([hint], e.g. `•••• 1234`); never the full value. */
@Serializable
internal data class GuidePayoutDto(
    val method: String,
    val holderName: String,
    val hint: String,
)

/** openapi `GuideApplicationRequest`. */
@Serializable
internal data class GuideApplicationRequest(
    val experienceYears: Int,
    val experience: String,
    val regions: List<String>,
    val payout: GuidePayoutRequest,
)

/** openapi `GuideApplication`. [rejectReason] REJECTED only; [reviewedAt] once staff decided. */
@Serializable
internal data class GuideApplicationDto(
    val status: String,
    val experienceYears: Int,
    val experience: String,
    val regions: List<String> = emptyList(),
    val payout: GuidePayoutDto,
    val submittedAt: String,
    val reviewedAt: String? = null,
    val rejectReason: String? = null,
)

/** openapi `GuideEarnings`: `owed` = `earned` − `paid`, all the server's. */
@Serializable
internal data class GuideEarningsDto(
    val earned: MoneyDto,
    val paid: MoneyDto,
    val owed: MoneyDto,
    val fees: List<GuideEarningsFeeDto> = emptyList(),
    val payouts: List<GuideEarningsPayoutDto> = emptyList(),
)

/** openapi `GuideEarningsFee`: one fee Seero charged for the guide, on the date's [lastDay]. [owed] zero once paid. */
@Serializable
internal data class GuideEarningsFeeDto(
    val assignmentId: String,
    val departureId: String,
    val date: String,
    val lastDay: String,
    val tripTitle: String? = null,
    val kind: String,
    val amount: MoneyDto,
    val owed: MoneyDto,
    val chargedAt: String,
    val paidByPayoutId: String? = null,
)

/** openapi `GuideEarningsPayout`: one payout Seero sent the guide (VOID: taken back). */
@Serializable
internal data class GuideEarningsPayoutDto(
    val id: String,
    val amount: MoneyDto,
    val status: String,
    val method: String,
    val reference: String,
    val paidOn: String,
    val paidAt: String,
    val voidedAt: String? = null,
)

/** The contract's limits on an application (openapi `GuideApplicationRequest`, `GuidePayoutRequest`). */
internal object ApplicationLimits {
    const val MAX_YEARS = 60
    const val MAX_EXPERIENCE = 1000
    const val MAX_REGIONS = 10
    const val MAX_REGION = 60
    const val MAX_HOLDER = 80
    const val MAX_DETAILS = 100
}
