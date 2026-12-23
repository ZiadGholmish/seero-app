package eg.seero.feature.guide.data

import eg.seero.core.common.result.AppResult
import eg.seero.core.network.MoneyDto
import eg.seero.feature.guide.model.GuideApplicationDto
import eg.seero.feature.guide.model.GuideApplicationRequest
import eg.seero.feature.guide.model.GuideEarningsDto
import eg.seero.feature.guide.model.GuideEarningsFeeDto
import eg.seero.feature.guide.model.GuideEarningsPayoutDto
import eg.seero.feature.guide.model.GuideIdCheckDto
import eg.seero.feature.guide.model.GuideIdCheckStatus
import eg.seero.feature.guide.model.GuidePayoutDto
import eg.seero.feature.guide.model.GuidePayoutRequest
import eg.seero.feature.guide.model.SeeroGuideStatus
import kotlinx.coroutines.flow.MutableStateFlow

/** A hand-written [SeeroGuideRepository]: each call answers from its lambda and is recorded. */
internal class FakeSeeroGuideRepository(
    var application: suspend () -> AppResult<GuideApplicationDto?> = { AppResult.Success(null) },
    var submit: suspend (GuideApplicationRequest) -> AppResult<GuideApplicationDto> = { AppResult.Success(sampleApplication()) },
    var payoutDetails: suspend () -> AppResult<GuidePayoutDto?> = { AppResult.Success(null) },
    var setPayout: suspend (GuidePayoutRequest) -> AppResult<GuidePayoutDto> = { AppResult.Success(samplePayout()) },
    var earnings: suspend () -> AppResult<GuideEarningsDto> = { AppResult.Success(sampleEarnings()) },
    /** MGV-M1: nothing uploaded yet by default. */
    var idCheck: suspend () -> AppResult<GuideIdCheckDto?> = { AppResult.Success(sampleIdCheck()) },
    var submitIdCheck: suspend (front: ByteArray, back: ByteArray, selfie: ByteArray) -> AppResult<GuideIdCheckDto> = { _, _, _ ->
        AppResult.Success(sampleIdCheck(GuideIdCheckStatus.SUBMITTED))
    },
) : SeeroGuideRepository {
    val signedOutState = MutableStateFlow(false)
    override val signedOut = signedOutState
    override var currentSignIn: Long = 1L

    val calls = mutableListOf<String>()
    val submitted = mutableListOf<GuideApplicationRequest>()
    val payoutsSent = mutableListOf<GuidePayoutRequest>()

    override suspend fun application() = application.invoke().also { calls += "application" }

    override suspend fun submitApplication(request: GuideApplicationRequest) =
        submit.invoke(request).also {
            calls += "submit"
            submitted += request
        }

    override suspend fun payoutDetails() = payoutDetails.invoke().also { calls += "payoutDetails" }

    override suspend fun setPayoutDetails(request: GuidePayoutRequest) =
        setPayout.invoke(request).also {
            calls += "setPayout"
            payoutsSent += request
        }

    override suspend fun earnings() = earnings.invoke().also { calls += "earnings" }

    /** The photos of every upload, as `front`, `back`, `selfie`. */
    val idUploads = mutableListOf<List<ByteArray>>()

    override suspend fun idCheck() = idCheck.invoke().also { calls += "idCheck" }

    override suspend fun submitIdCheck(
        front: ByteArray,
        back: ByteArray,
        selfie: ByteArray,
    ) = submitIdCheck.invoke(front, back, selfie).also {
        calls += "submitIdCheck"
        idUploads += listOf(front, back, selfie)
    }
}

internal fun sampleIdCheck(
    status: String = GuideIdCheckStatus.NOT_SUBMITTED,
    rejectReason: String? = null,
) = GuideIdCheckDto(
    status = status,
    submittedAt = if (status == GuideIdCheckStatus.NOT_SUBMITTED) null else "2026-12-15T10:00:00+02:00",
    decidedAt = if (status == GuideIdCheckStatus.VERIFIED || status == GuideIdCheckStatus.REJECTED) "2026-12-16T12:00:00+02:00" else null,
    rejectReason = rejectReason,
)

/** A valid Egyptian IBAN shape (EG + 27 digits); the check digits are the server's to judge. */
internal const val SAMPLE_IBAN = "EG380019000500000000263180002"

internal fun egp(
    pounds: Long,
    piastres: Long = pounds * PIASTRES,
) = MoneyDto(amount = pounds, currencyCode = "EGP", amountPiastres = piastres)

private const val PIASTRES = 100L

internal fun samplePayout(
    method: String = "IBAN",
    hint: String = "•••• 0002",
) = GuidePayoutDto(method = method, holderName = "Menna Hassan", hint = hint)

internal fun sampleApplication(
    status: String = SeeroGuideStatus.APPLIED,
    rejectReason: String? = null,
) = GuideApplicationDto(
    status = status,
    experienceYears = 6,
    experience = "Day trips to Fayoum and Wadi El Rayan, in Arabic and English.",
    regions = listOf("Fayoum", "Cairo"),
    payout = samplePayout(),
    submittedAt = "2026-12-12T10:00:00+02:00",
    reviewedAt = if (status == SeeroGuideStatus.APPLIED) null else "2026-12-14T12:00:00+02:00",
    rejectReason = rejectReason,
)

internal fun sampleEarnings(
    fees: List<GuideEarningsFeeDto> =
        listOf(
            GuideEarningsFeeDto(
                assignmentId = "a2",
                departureId = "d2",
                date = "2026-12-12",
                lastDay = "2026-12-13",
                tripTitle = "Wadi El Rayan overnight",
                kind = "SEERO",
                amount = egp(1200),
                owed = egp(1200),
                chargedAt = "2026-12-13T23:00:00+02:00",
            ),
            GuideEarningsFeeDto(
                assignmentId = "a1",
                departureId = "d1",
                date = "2026-12-05",
                lastDay = "2026-12-05",
                tripTitle = "Burullus at dawn",
                kind = "OWN",
                amount = egp(450, 45050),
                owed = egp(0),
                chargedAt = "2026-12-05T23:00:00+02:00",
                paidByPayoutId = "p1",
            ),
        ),
    payouts: List<GuideEarningsPayoutDto> =
        listOf(
            GuideEarningsPayoutDto(
                id = "p1",
                amount = egp(450, 45050),
                status = "PAID",
                method = "INSTAPAY",
                reference = "IPN-88213",
                paidOn = "2026-12-08",
                paidAt = "2026-12-08T14:00:00+02:00",
            ),
        ),
) = GuideEarningsDto(earned = egp(1650, 165050), paid = egp(450, 45050), owed = egp(1200), fees = fees, payouts = payouts)
