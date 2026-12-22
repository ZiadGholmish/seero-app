package eg.seero.feature.hostworkspace.data

import eg.seero.core.boarding.BoardingScan
import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.auth.HostSession
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.hostworkspace.model.BoardRequest
import eg.seero.feature.hostworkspace.model.BoardingDto
import eg.seero.feature.hostworkspace.model.BroadcastReceiptDto
import eg.seero.feature.hostworkspace.model.GroupLinkSendReceiptDto
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostDepartureSummaryDto
import eg.seero.feature.hostworkspace.model.HostMeDto
import eg.seero.feature.hostworkspace.model.HostPayoutPageDto
import eg.seero.feature.hostworkspace.model.HostStatementDto
import eg.seero.feature.hostworkspace.model.HostTokensDto
import eg.seero.feature.hostworkspace.model.ManualBookingRequest
import eg.seero.feature.hostworkspace.model.PasswordChangeRequest
import eg.seero.feature.hostworkspace.model.PasswordSignInDto
import eg.seero.feature.hostworkspace.model.PasswordSignInRequest
import kotlinx.coroutines.flow.StateFlow

/** How a password sign-in ended (openapi `PasswordSignIn.outcome`). */
internal sealed interface HostSignInOutcome {
    /** Signed in: the tokens are kept in host mode's own secure item. */
    data object SignedIn : HostSignInOutcome

    /** A new or reset login: nothing is signed in yet; [changeToken] (memory only) opens `changePassword` and nothing else. */
    data class PasswordChangeRequired(
        val changeToken: String,
    ) : HostSignInOutcome
}

/** A manual booking the host enters (`createManualBooking`'s body), as the form has it. */
internal data class ManualBooking(
    val name: String,
    val phone: String,
    val partySize: Int,
    val paid: Boolean,
    val locale: String,
    /** MN-M1: the host's note on it, trimmed; null when there is none (left out of the body). */
    val note: String? = null,
    /** MK-M1: the pickup it boards at; null on a trip with at most one (the server takes the only one). */
    val pickupId: String? = null,
)

/** Host mode's data (M5-M1): the host's own session and the `/api/v1/host/` routes. */
internal interface HostWorkspaceRepository {
    val session: StateFlow<SessionState>

    /** Which host sign-in an answer belongs to (HostSession.currentSignIn): the scanner drops one from an ended sign-in. */
    val currentSignIn: Long

    /**
     * Host mode runs on the traveller's own sign-in, which carries `HOST` (MGH-M1, HostSession.onAccountSignIn): no host
     * sign-in of its own to end, and the password form is never the way back in.
     */
    val onAccountSignIn: Boolean

    suspend fun loadSession(): SessionState

    suspend fun signIn(
        email: String,
        password: String,
    ): AppResult<HostSignInOutcome>

    suspend fun changePassword(
        changeToken: String,
        newPassword: String,
    ): AppResult<Unit>

    /** Ends host mode's sign-in only; the traveller's stays. */
    suspend fun signOut()

    suspend fun me(): AppResult<HostMeDto>

    suspend fun departures(): AppResult<List<HostDepartureSummaryDto>>

    suspend fun departure(id: String): AppResult<HostDepartureDto>

    /** [pickupId] (MK-M1): only the travellers boarding there; null for everyone on the date. */
    suspend fun broadcast(
        departureId: String,
        message: String,
        pickupId: String? = null,
    ): AppResult<BroadcastReceiptDto>

    /**
     * Never retried here: the caller sends the same [idempotencyKey] again only when the host asks (openapi: clients must
     * never retry it automatically, and never with a new key).
     */
    suspend fun createManualBooking(
        departureId: String,
        idempotencyKey: String,
        booking: ManualBooking,
    ): AppResult<HostDepartureDto>

    suspend fun markPaid(
        departureId: String,
        bookingId: String,
    ): AppResult<HostDepartureDto>

    /**
     * One scan (M5-B6): [scan] is a scanned code or a typed reference (core:boarding's). Never retried here: the caller sends the same
     * [idempotencyKey] again only when the host asks, and a new one for every new scan.
     */
    suspend fun board(
        departureId: String,
        idempotencyKey: String,
        scan: BoardingScan,
    ): AppResult<BoardingDto>

    /** Undoes a mistaken boarding (the departure's day only). */
    suspend fun undoBoarding(
        departureId: String,
        ref: String,
    ): AppResult<Unit>

    /** Saves the date's WhatsApp group link (MW2-B1); sends nothing. Answers the manifest with the link. */
    suspend fun setGroupLink(
        departureId: String,
        url: String,
    ): AppResult<HostDepartureDto>

    /** Removes the date's group link (any status; nothing to undo when it had none). */
    suspend fun removeGroupLink(departureId: String): AppResult<Unit>

    /**
     * Queues the link to every CONFIRMED booking not sent it yet. Never retried here: the caller sends the same
     * [idempotencyKey] again only when the host asks after no answer, and a new one for every new press.
     */
    suspend fun sendGroupLink(
        departureId: String,
        idempotencyKey: String,
    ): AppResult<GroupLinkSendReceiptDto>

    /** The host's statement for a Cairo month `YYYY-MM` ([period] null: this month, as the server counts it). M6-M2. */
    suspend fun statement(period: String?): AppResult<HostStatementDto>

    /** The payouts Seero sent the host, newest first, a page at a time. M6-M2. */
    suspend fun payouts(
        page: Int,
        size: Int,
    ): AppResult<HostPayoutPageDto>
}

internal class DefaultHostWorkspaceRepository(
    private val api: HostWorkspaceApiService,
    private val hostSession: HostSession,
) : HostWorkspaceRepository {
    override val session: StateFlow<SessionState> get() = hostSession.state

    override val currentSignIn: Long get() = hostSession.currentSignIn

    override val onAccountSignIn: Boolean get() = hostSession.onAccountSignIn

    override suspend fun loadSession(): SessionState = hostSession.load()

    override suspend fun signIn(
        email: String,
        password: String,
    ): AppResult<HostSignInOutcome> =
        when (val result = api.signIn(PasswordSignInRequest(email = email.trim(), password = password))) {
            is AppResult.Failure -> result
            is AppResult.Success -> {
                val answer = result.data
                val change = answer.passwordChange
                val tokens = answer.session?.toTokens()
                when {
                    answer.outcome == PasswordSignInDto.PASSWORD_CHANGE_REQUIRED && change != null ->
                        AppResult.Success(HostSignInOutcome.PasswordChangeRequired(change.changeToken))
                    answer.outcome == PasswordSignInDto.SIGNED_IN && tokens != null -> {
                        hostSession.signedIn(tokens)
                        AppResult.Success(HostSignInOutcome.SignedIn)
                    }
                    // An outcome this build does not know, or a session without a refresh token: nothing to keep.
                    else -> AppResult.Failure(AppError.Serialization("Unusable password sign-in answer: ${answer.outcome}"))
                }
            }
        }

    override suspend fun changePassword(
        changeToken: String,
        newPassword: String,
    ): AppResult<Unit> =
        when (val result = api.changePassword(PasswordChangeRequest(changeToken = changeToken, newPassword = newPassword))) {
            is AppResult.Failure -> result
            is AppResult.Success -> {
                val tokens = result.data.toTokens()
                if (tokens == null) {
                    AppResult.Failure(AppError.Serialization("Password changed but no refresh token came back"))
                } else {
                    hostSession.signedIn(tokens)
                    AppResult.Success(Unit)
                }
            }
        }

    override suspend fun signOut() = hostSession.signOut()

    override suspend fun me(): AppResult<HostMeDto> =
        api.me().also { result ->
            if (result is AppResult.Success) hostSession.updateName(result.data.name)
        }

    override suspend fun departures(): AppResult<List<HostDepartureSummaryDto>> = api.departures()

    override suspend fun departure(id: String): AppResult<HostDepartureDto> = api.departure(id)

    override suspend fun broadcast(
        departureId: String,
        message: String,
        pickupId: String?,
    ): AppResult<BroadcastReceiptDto> = api.broadcast(departureId, message, pickupId)

    override suspend fun createManualBooking(
        departureId: String,
        idempotencyKey: String,
        booking: ManualBooking,
    ): AppResult<HostDepartureDto> =
        api.createManualBooking(
            departureId,
            idempotencyKey,
            ManualBookingRequest(
                name = booking.name,
                phone = booking.phone,
                partySize = booking.partySize,
                paid = booking.paid,
                locale = booking.locale,
                note = booking.note,
                pickupId = booking.pickupId,
            ),
        )

    override suspend fun markPaid(
        departureId: String,
        bookingId: String,
    ): AppResult<HostDepartureDto> = api.markPaid(departureId, bookingId)

    override suspend fun board(
        departureId: String,
        idempotencyKey: String,
        scan: BoardingScan,
    ): AppResult<BoardingDto> =
        api.board(
            departureId,
            idempotencyKey,
            when (scan) {
                is BoardingScan.Code -> BoardRequest(qrPayload = scan.payload)
                is BoardingScan.Typed -> BoardRequest(ref = scan.ref)
            },
        )

    override suspend fun undoBoarding(
        departureId: String,
        ref: String,
    ): AppResult<Unit> = api.undoBoarding(departureId, ref)

    override suspend fun setGroupLink(
        departureId: String,
        url: String,
    ): AppResult<HostDepartureDto> = api.setGroupLink(departureId, url)

    override suspend fun removeGroupLink(departureId: String): AppResult<Unit> = api.removeGroupLink(departureId)

    override suspend fun sendGroupLink(
        departureId: String,
        idempotencyKey: String,
    ): AppResult<GroupLinkSendReceiptDto> = api.sendGroupLink(departureId, idempotencyKey)

    override suspend fun statement(period: String?): AppResult<HostStatementDto> = api.statement(period)

    override suspend fun payouts(
        page: Int,
        size: Int,
    ): AppResult<HostPayoutPageDto> = api.payouts(page, size)

    private fun HostTokensDto.toTokens(): AuthTokens? =
        refreshToken?.let { AuthTokens(accessToken, accessTokenExpiresAt, it, refreshTokenExpiresAt) }
}

/** What a failed host request means for the screen (M5-W1 review: 403 and 404 on host routes read alike). */
internal enum class HostRefusal {
    /** FORBIDDEN with reason HOST_SUSPENDED: every host route refuses until staff reinstate the host. */
    Suspended,

    /** Any other FORBIDDEN, or NOT_FOUND: not this host's, or gone. "Not available", never which. */
    NotAvailable,

    /** Anything else: the error's own message, and a way to try again. */
    Other,
}

internal fun AppError.hostRefusal(): HostRefusal =
    when {
        this !is AppError.Api -> HostRefusal.Other
        code == ApiErrorCodes.FORBIDDEN && reason == ApiErrorReasons.HOST_SUSPENDED -> HostRefusal.Suspended
        code == ApiErrorCodes.FORBIDDEN || code == ApiErrorCodes.NOT_FOUND -> HostRefusal.NotAvailable
        else -> HostRefusal.Other
    }

/**
 * Whether a manual booking attempt ended without telling whether it was recorded: no answer (network, timeout), a
 * server error (5xx, or a body that is not the contract's), or a key already used (M5-W1 review #1: an earlier attempt
 * with this key may have gone through). The manifest is read again and the host asked to check it before adding again.
 */
internal fun AppError.outcomeUnclear(): Boolean =
    when (this) {
        AppError.Network, AppError.Timeout, is AppError.Serialization, is AppError.Unknown -> true
        is AppError.Api ->
            reason == ApiErrorReasons.IDEMPOTENCY_KEY_REUSED ||
                (httpStatus ?: 0) >= SERVER_ERROR_FLOOR ||
                code == ApiErrorCodes.NON_JSON_RESPONSE ||
                code == ApiErrorCodes.UNKNOWN
    }

private const val SERVER_ERROR_FLOOR = 500
