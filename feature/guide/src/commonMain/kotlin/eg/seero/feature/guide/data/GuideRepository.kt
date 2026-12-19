package eg.seero.feature.guide.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.guide.model.CreateGuideProfileRequest
import eg.seero.feature.guide.model.GuideProfileDto
import eg.seero.feature.guide.model.GuideUnavailableDaysRequest
import eg.seero.feature.guide.model.UpdateGuideProfileRequest
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.datetime.LocalDate

/** What a page under the guide page saved, for the guide page to say once it is back on screen. */
internal enum class GuideNotice { Created, Saved, DaysSaved, Applied }

/**
 * The signed-in account's guide profile (MG-B1 routes), kept for the three guide pages: the guide page reads it, the
 * form and the days calendar start from it and write their saves back into it.
 */
internal interface GuideRepository {
    /** The profile as last read or saved; null before the first read, without a profile, and once signed out. */
    val profile: Flow<GuideProfileDto?>

    /** The profile right now (see [profile]): what the form and the calendar start from. */
    val current: GuideProfileDto?

    /**
     * Whether [current] is an answer: a read or a save happened in this process for this sign-in. False after the process
     * was recreated on a page under the guide page, where a null [current] says nothing about whether a profile exists.
     */
    val known: Boolean

    /** The signed-in account's name, to start a new guide profile's name with. */
    val accountName: String?

    /**
     * The signed-in account's phone (`getMe`), to start a new guide profile's WhatsApp number with (GAP-M2); null when
     * the account has none or it could not be read: only a head start, so a failure says nothing.
     */
    suspend fun accountPhone(): String?

    /** Reads the profile; a success with null when the account has none yet (NOT_FOUND). */
    suspend fun load(): AppResult<GuideProfileDto?>

    /**
     * Creates the profile, then refreshes the sign-in so the token carries `GUIDE` (openapi `createMyGuideProfile`:
     * "refresh the session"). The refresh is best effort: the guide's own routes do not need the role, and a refresh
     * that cannot be sent now happens anyway when the access token is next due. CONFLICT (a profile exists already)
     * reads that profile and counts as created.
     */
    suspend fun create(request: CreateGuideProfileRequest): AppResult<GuideProfileDto>

    suspend fun update(request: UpdateGuideProfileRequest): AppResult<GuideProfileDto>

    suspend fun setPhoto(jpeg: ByteArray): AppResult<GuideProfileDto>

    suspend fun removePhoto(): AppResult<GuideProfileDto>

    suspend fun setUnavailableDays(days: List<LocalDate>): AppResult<GuideProfileDto>

    suspend fun rotateInviteCode(): AppResult<GuideProfileDto>

    /** Set by the form and the calendar after a save, until the guide page has said it. */
    val notice: StateFlow<GuideNotice?>

    fun setNotice(notice: GuideNotice?)

    /** Forgets the profile and any notice: called on every sign-out ([GuideSignOut]), so nothing waits for the next account. */
    fun clear()
}

internal class DefaultGuideRepository(
    private val api: GuideApiService,
    private val session: AuthSession,
) : GuideRepository {
    /** The last answer ([profile] null: the account has none) and the sign-in it was read for. */
    private data class Kept(
        val signIn: Long,
        val profile: GuideProfileDto?,
    )

    private val kept = MutableStateFlow<Kept?>(null)

    /**
     * What was kept, if it is this sign-in's (review #1). The key, not only [clear] on sign-out, is what keeps one account's
     * profile from the next: it holds even when the sign-out was not seen (nothing collecting, or a conflated state).
     */
    private fun Kept?.forNow(): Kept? = this?.takeIf { it.signIn == session.currentSignIn && session.state.value is SessionState.SignedIn }

    override val profile: Flow<GuideProfileDto?> =
        // The state as a trigger: a sign-in or sign-out changes what [forNow] answers.
        combine(kept, session.state) { kept, _ -> kept.forNow()?.profile }.distinctUntilChanged()

    override val current: GuideProfileDto? get() = kept.value.forNow()?.profile

    override val known: Boolean get() = kept.value.forNow() != null

    override val accountName: String?
        get() = (session.state.value as? SessionState.SignedIn)?.accountName

    private val _notice = MutableStateFlow<GuideNotice?>(null)
    override val notice: StateFlow<GuideNotice?> = _notice.asStateFlow()

    override fun setNotice(notice: GuideNotice?) {
        _notice.value = notice
    }

    override fun clear() {
        kept.value = null
        _notice.value = null
    }

    override suspend fun accountPhone(): String? = (api.me() as? AppResult.Success)?.data?.phone?.takeIf { it.isNotBlank() }

    override suspend fun load(): AppResult<GuideProfileDto?> {
        val signIn = session.currentSignIn
        val result =
            when (val answer = api.profile()) {
                is AppResult.Success -> answer
                is AppResult.Failure -> {
                    val error = answer.error
                    if (error is AppError.Api && error.code == ApiErrorCodes.NOT_FOUND) AppResult.Success(null) else answer
                }
            }
        if (result is AppResult.Success) keep(signIn, result.data)
        return result
    }

    override suspend fun create(request: CreateGuideProfileRequest): AppResult<GuideProfileDto> {
        val created = kept { api.create(request) }
        val error = (created as? AppResult.Failure)?.error
        // CONFLICT: the account has a profile already (made on another phone, or this create's answer was lost and it
        // was sent again). Read it and carry on as created rather than show an error.
        val result =
            if (error is AppError.Api && error.code == ApiErrorCodes.CONFLICT) {
                (load() as? AppResult.Success)?.data?.let { AppResult.Success(it) } ?: created
            } else {
                created
            }
        if (result is AppResult.Success) session.refreshNow()
        return result
    }

    override suspend fun update(request: UpdateGuideProfileRequest) = kept { api.update(request) }

    override suspend fun setPhoto(jpeg: ByteArray) = kept { api.setPhoto(jpeg) }

    override suspend fun removePhoto() = kept { api.removePhoto() }

    override suspend fun setUnavailableDays(days: List<LocalDate>) = kept { api.setUnavailableDays(GuideUnavailableDaysRequest(days)) }

    override suspend fun rotateInviteCode() = kept { api.rotateInviteCode() }

    /** Runs [call] and keeps its answer for the sign-in it was sent for. */
    private suspend fun kept(call: suspend () -> AppResult<GuideProfileDto>): AppResult<GuideProfileDto> {
        val signIn = session.currentSignIn
        return call().also { if (it is AppResult.Success) keep(signIn, it.data) }
    }

    /** An answer that comes back after the sign-in changed is the previous account's: it is not kept. */
    private fun keep(
        signIn: Long,
        profile: GuideProfileDto?,
    ) {
        if (signIn == session.currentSignIn) kept.value = Kept(signIn, profile)
    }
}
