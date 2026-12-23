package eg.seero.feature.guide.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.guide.model.GuideApplicationDto
import eg.seero.feature.guide.model.GuideApplicationRequest
import eg.seero.feature.guide.model.GuideEarningsDto
import eg.seero.feature.guide.model.GuideIdCheckDto
import eg.seero.feature.guide.model.GuidePayoutDto
import eg.seero.feature.guide.model.GuidePayoutRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Being a Seero guide (MGP-M1): the application and staff's decision, where Seero pays the guide, and what Seero charged,
 * paid and owes them. Nothing is kept here (the payout details least of all), so nothing outlives a sign-out; the view
 * models drop an answer whose sign-in changed while it was out, and leave when [signedOut] says so.
 */
internal interface SeeroGuideRepository {
    val signedOut: Flow<Boolean>

    val currentSignIn: Long

    /** The application; a success with null while the guide never applied (NOT_FOUND). */
    suspend fun application(): AppResult<GuideApplicationDto?>

    suspend fun submitApplication(request: GuideApplicationRequest): AppResult<GuideApplicationDto>

    /** The payout details, masked; a success with null while the guide has given none (NOT_FOUND). */
    suspend fun payoutDetails(): AppResult<GuidePayoutDto?>

    suspend fun setPayoutDetails(request: GuidePayoutRequest): AppResult<GuidePayoutDto>

    suspend fun earnings(): AppResult<GuideEarningsDto>

    /** The ID check (MGV-M1); a success with null while the guide never applied (NOT_FOUND). */
    suspend fun idCheck(): AppResult<GuideIdCheckDto?>

    /** The three ID photos, JPEGs; nothing of them is kept here. */
    suspend fun submitIdCheck(
        front: ByteArray,
        back: ByteArray,
        selfie: ByteArray,
    ): AppResult<GuideIdCheckDto>
}

internal class DefaultSeeroGuideRepository(
    private val api: GuideApiService,
    private val session: AuthSession,
) : SeeroGuideRepository {
    override val signedOut: Flow<Boolean> = session.state.map { it is SessionState.SignedOut }

    override val currentSignIn: Long get() = session.currentSignIn

    override suspend fun application() = api.application().notFoundAsNull()

    override suspend fun submitApplication(request: GuideApplicationRequest) = api.submitApplication(request)

    override suspend fun payoutDetails() = api.payoutDetails().notFoundAsNull()

    override suspend fun setPayoutDetails(request: GuidePayoutRequest) = api.setPayoutDetails(request)

    override suspend fun earnings() = api.earnings()

    override suspend fun idCheck() = api.idCheck().notFoundAsNull()

    override suspend fun submitIdCheck(
        front: ByteArray,
        back: ByteArray,
        selfie: ByteArray,
    ) = api.submitIdCheck(front, back, selfie)

    private fun <T : Any> AppResult<T>.notFoundAsNull(): AppResult<T?> =
        when (this) {
            is AppResult.Success -> this
            is AppResult.Failure -> {
                val apiError = error as? AppError.Api
                if (apiError?.code == ApiErrorCodes.NOT_FOUND) AppResult.Success(null) else this
            }
        }
}
