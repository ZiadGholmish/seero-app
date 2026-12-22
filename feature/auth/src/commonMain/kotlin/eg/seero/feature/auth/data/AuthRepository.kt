package eg.seero.feature.auth.data

import eg.seero.core.common.account.PersonName
import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.phone.PhoneNumbers
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.auth.model.AccountDto
import eg.seero.feature.auth.model.AuthProvider
import eg.seero.feature.auth.model.DeleteAccountRequest
import eg.seero.feature.auth.model.SignInRequest
import eg.seero.feature.auth.model.UpdateAccountRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The first-sign-in sheet's ask (M3-M0b, handoff §2 "Complete your profile"): what the account already
 * has, to prefill, and the provider it came from ("From your Google account").
 *
 * [askName] / [askPhone] (GAP-M1): the fields the account still lacks; only those are shown, checked and sent. A field
 * the account has is left as it is on the server. [name] / [phone] prefill the asked fields: the account's own when it
 * has one, else what the booking that asked for the sign-in was made under ([ContactHint]). [nameFromAccount]: [name] is
 * the account's (the provider's), which the field says ("From your Google account"); false for a booking's or none.
 */
internal data class ProfilePrompt(
    val name: String,
    val phone: String,
    val provider: String?,
    val askName: Boolean = true,
    val askPhone: Boolean = true,
    val nameFromAccount: Boolean = true,
)

/**
 * GAP-M1 (user 2026-12-18, "ask for name and phone once"): the name and phone already typed for the booking that asked
 * for this sign-in (checkout's payer). A first sign-in's sheet starts its missing fields with them, so nobody types
 * them twice. Never sent anywhere on its own: only what the person saves in the sheet goes to the account.
 */
internal data class ContactHint(
    val name: String?,
    val phone: String?,
) {
    companion object {
        /** Blank parts dropped; the phone only when it is an Egyptian mobile (the sheet's own check). Null when nothing is left. */
        fun of(
            name: String?,
            phone: String?,
        ): ContactHint? {
            val cleanName = name?.let(PersonName::clean)?.takeIf { it.isNotEmpty() }
            val cleanPhone = phone?.let(PhoneNumbers::normalizeMobile)?.takeIf(PhoneNumbers::isEgyptianMobile)
            return if (cleanName == null && cleanPhone == null) null else ContactHint(cleanName, cleanPhone)
        }
    }
}

/** What has been typed in the first-sign-in sheet, as typed (the phone is normalised only to send). */
internal data class ProfileDraft(
    val name: String,
    val phone: String,
)

/** Sign-in, the profile and deletion, each keeping core:network's [AuthSession] in step with the server. */
internal interface AuthRepository {
    val session: StateFlow<SessionState>

    /**
     * Set when a sign-in comes back without a complete profile, until the sheet saves or is left for later.
     * App-wide (this is a Koin single), because the sheet shows over whatever screen the sign-in started
     * from, and that screen may leave the composition the moment the session flips to signed in.
     */
    val profilePrompt: StateFlow<ProfilePrompt?>

    /** Asks for the name and phone over the current screen ([profilePrompt]). */
    fun askForProfile(prompt: ProfilePrompt)

    /** The sheet is done: saved, or left for later (checkout's pay button asks again, GAP-M4). */
    fun closeProfilePrompt()

    /**
     * What has been typed in the open sheet, the one source every sheet shows: on iOS each tab is its own
     * Compose root with its own, long-lived view models, and a tab tapped while the sheet is open moves
     * the sheet to that tab's root, and back (M3-M0b review R2-7, R3-1). Null until something is typed;
     * cleared with the ask.
     */
    val profileDraft: StateFlow<ProfileDraft?>

    fun setProfileDraft(draft: ProfileDraft)

    /**
     * Exchanges the provider's ID token for ours; the session is signed in on success. An incomplete account is asked for
     * what it lacks ([askForProfile]), prefilled from [hint] where the account has nothing.
     */
    suspend fun signIn(
        provider: AuthProvider,
        idToken: String,
        rawNonce: String,
        appleName: String?,
        hint: ContactHint? = null,
    ): AppResult<AccountDto>

    /**
     * The sign-in screen opened already signed in with an incomplete profile: asks for what the account lacks, read from
     * the server (`getMe`), as [missingProfilePrompt] decides. Runs on the repository's app-lifetime scope, not the
     * caller's: that screen finishes and is popped on its first frame, which would cancel a read of its own (GAP-M1 R2-1).
     * Also checkout's pay tap with the profile incomplete (GAP-M4, through [eg.seero.feature.auth.navigation.MissingProfileAsk]).
     * A read that says the profile is complete updates the session instead of asking.
     */
    fun askForMissingProfile(hint: ContactHint?)

    /** Null leaves that field out of the request, so the server keeps what it has (openapi `UpdateAccountRequest`). */
    suspend fun updateProfile(
        name: String?,
        phone: String?,
    ): AppResult<AccountDto>

    /** Deletes the account; the session is forgotten on success. */
    suspend fun deleteAccount(appleAuthorizationCode: String?): AppResult<Unit>
}

internal class DefaultAuthRepository(
    private val api: AuthApiService,
    private val authSession: AuthSession,
    /**
     * App lifetime, as this single's: [askForMissingProfile] outlives the screen that asks (GAP-M1 R2-1). Main, immediate
     * (GAP-M1 R3-1): the last check before the ask and the ask itself run on the thread the sheet closes on after a
     * sign-out, so the two cannot interleave and leave the sheet over a signed-out app.
     */
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : AuthRepository {
    override val session: StateFlow<SessionState> = authSession.state

    private val prompt = MutableStateFlow<ProfilePrompt?>(null)
    override val profilePrompt: StateFlow<ProfilePrompt?> = prompt.asStateFlow()

    private val draft = MutableStateFlow<ProfileDraft?>(null)
    override val profileDraft: StateFlow<ProfileDraft?> = draft.asStateFlow()

    override fun setProfileDraft(draft: ProfileDraft) {
        if (prompt.value != null) this.draft.value = draft
    }

    override fun askForProfile(prompt: ProfilePrompt) {
        draft.value = null
        this.prompt.value = prompt
    }

    override fun closeProfilePrompt() {
        draft.value = null
        prompt.value = null
    }

    override suspend fun signIn(
        provider: AuthProvider,
        idToken: String,
        rawNonce: String,
        appleName: String?,
        hint: ContactHint?,
    ): AppResult<AccountDto> =
        when (val result = api.signIn(provider, SignInRequest(idToken = idToken, nonce = rawNonce, name = appleName))) {
            is AppResult.Success -> {
                val signIn = result.data
                authSession.signedIn(
                    tokens = AuthTokens(signIn.accessToken, signIn.accessTokenExpiresAt, signIn.refreshToken, signIn.refreshTokenExpiresAt),
                    accountName = signIn.account.name,
                    profileComplete = signIn.account.profileComplete,
                    providers = signIn.account.providers,
                    // The account's language (M3-M21): core:network's AccountLocaleSync tells it the app's if they differ.
                    locale = signIn.account.locale,
                    // MGH-M1: HOST opens host mode on this sign-in (a guide's passwordless host login), GUIDE guide mode.
                    roles = signIn.roles,
                )
                if (!signIn.account.profileComplete) askForProfile(signIn.account.profilePrompt(hint))
                AppResult.Success(signIn.account)
            }
            is AppResult.Failure -> result
        }

    override fun askForMissingProfile(hint: ContactHint?) {
        scope.launch {
            // GAP-M4 R1-1: the account read is about the sign-in it was sent for. A sign-out and another account's
            // sign-in during it make its answer someone else's: neither written into the session nor asked.
            val forSignIn = authSession.signInGeneration()
            val ask = missingProfilePrompt(session, hint) { readMe(forSignIn) } ?: return@launch
            if (authSession.signInGeneration() == forSignIn) askForProfile(ask)
        }
    }

    /**
     * `getMe`, keeping the session in step when it says the profile is complete (GAP-M1 R3-2): finished on another
     * device, or a session stored before it was. Checkout waits for the session's `profileComplete` to pay (GAP-M4), so
     * left stale, each pay tap would ask, find nothing to ask, and pay nothing. Written only into [forSignIn]'s session.
     */
    private suspend fun readMe(forSignIn: Long): AppResult<AccountDto> =
        api.me().also { result ->
            val account = (result as? AppResult.Success)?.data ?: return@also
            val stale = (session.value as? SessionState.SignedIn)?.profileComplete == false
            if (account.profileComplete && stale) {
                authSession.updateAccount(account.name, account.profileComplete, account.providers, account.locale, forSignIn)
            }
        }

    override suspend fun updateProfile(
        name: String?,
        phone: String?,
    ): AppResult<AccountDto> =
        when (val result = api.updateMe(UpdateAccountRequest(name = name, phone = phone))) {
            is AppResult.Success -> {
                val account = result.data
                authSession.updateAccount(account.name, account.profileComplete, account.providers, account.locale)
                result
            }
            is AppResult.Failure -> result
        }

    override suspend fun deleteAccount(appleAuthorizationCode: String?): AppResult<Unit> =
        when (val result = api.deleteMe(DeleteAccountRequest(appleAuthorizationCode))) {
            is AppResult.Success -> {
                // The server revoked every refresh token; nothing is left to sign out of.
                authSession.clear()
                result
            }
            is AppResult.Failure -> result
        }
}

/** Asks for what the account lacks; the account's own values win over the booking's [hint]. */
internal fun AccountDto.profilePrompt(hint: ContactHint?): ProfilePrompt {
    val accountName = name?.takeIf { it.isNotBlank() }
    val accountPhone = phone?.takeIf { it.isNotBlank() }
    // Incomplete with both set should not happen (`profileComplete` is "name and phone are both set"); if the server says
    // so anyway, both are shown, as before GAP-M1, rather than an empty sheet.
    val askBoth = accountName != null && accountPhone != null
    return ProfilePrompt(
        name = accountName ?: hint?.name.orEmpty(),
        phone = accountPhone ?: hint?.phone.orEmpty(),
        provider = providers.firstOrNull(),
        askName = askBoth || accountName == null,
        askPhone = askBoth || accountPhone == null,
        nameFromAccount = accountName != null,
    )
}

/**
 * What to ask an account that is signed in with an incomplete profile, after a sign-in it did not make here (GAP-M1
 * review #2, R2-1, R2-2): read from the account itself ([read], `getMe`), so a field the account has is neither asked nor
 * overwritten with the booking's. Null when there is nothing to ask: not signed in, or complete, before or after the read
 * (a sign-out meanwhile, or another sheet saved); or the read was refused, which drops the tokens of an account that is
 * gone, so no ask shows over a signed-out app. Any other failure (no network) leaves the session's view ([promptFor]).
 */
internal suspend fun missingProfilePrompt(
    session: StateFlow<SessionState>,
    hint: ContactHint?,
    read: suspend () -> AppResult<AccountDto>,
): ProfilePrompt? {
    if (session.value.incomplete() == null) return null
    val account = read()
    val now = session.value.incomplete() ?: return null
    return when (account) {
        is AppResult.Success -> account.data.takeUnless { it.profileComplete }?.profilePrompt(hint)
        is AppResult.Failure -> now.takeUnless { account.error.isAuthFailure() }?.promptFor(hint)
    }
}

private fun SessionState.incomplete(): SessionState.SignedIn? = (this as? SessionState.SignedIn)?.takeUnless { it.profileComplete }

private fun AppError.isAuthFailure(): Boolean =
    this is AppError.Api && (code == ApiErrorCodes.UNAUTHORIZED || httpStatus == HTTP_UNAUTHORIZED)

private const val HTTP_UNAUTHORIZED = 401

/**
 * The ask for an incomplete account known only from the session (`getMe` did not answer), which carries the name but not
 * the phone: with a name, only the phone is missing; without one, the phone is not known either, so both are asked. The
 * phone is never prefilled with the booking's here: the account may have one, which Save would then overwrite unseen.
 */
private fun SessionState.SignedIn.promptFor(hint: ContactHint?): ProfilePrompt {
    val name = accountName?.takeIf { it.isNotBlank() }
    return ProfilePrompt(
        name = name ?: hint?.name.orEmpty(),
        phone = "",
        provider = providers.firstOrNull(),
        askName = name == null,
        askPhone = true,
        nameFromAccount = name != null,
    )
}
