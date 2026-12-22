package eg.seero.core.network.auth

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlin.time.Clock

/**
 * Host mode's sign-in (M5-M1): the email-and-password session of a host (openapi `signInWithPassword`, body mode), kept
 * apart from the traveller's [AuthSession] in every way that matters:
 *
 * - its own secure item (core:common's `HostSessionStore`, bound by core:datastore);
 * - its own [AuthSession] instance, so its refreshes are serialised among themselves and a refused or lost host refresh,
 *   or a host 401 nothing could cure, drops the host's tokens only;
 * - its own HTTP client ([HostHttpClient]), whose bearer is the host's: the traveller's token never goes to
 *   the `/api/v1/host/` routes, and the host's never to a traveller route.
 *
 * Signing out of one never touches the other, and the traveller's features keep working while host mode is open.
 * The same [AuthSession] rules apply (see its doc): a body refresh token is single-use, so refreshes are serialised.
 *
 * **One account, both modes (MGH-M1).** A trip guide's host login has no password: the guide's own Apple or Google
 * sign-in opens host mode (openapi `signInWithPassword`, `Tokens.roles`). So when host mode's own sign-in is signed out
 * and the traveller's ([account]) carries `HOST`, host mode runs on the traveller's: [state] is signed in, host mode's
 * client sends the traveller's token, and its refreshes are the traveller's own (one mutex, one single-use refresh token).
 * The host's own password sign-in, when there is one, wins: it was made on purpose for host mode. When a refresh drops
 * `HOST` (staff disabled the passwordless login), [state] turns signed out while the traveller stays signed in.
 */
class HostSession(
    store: SessionStore,
    private val account: AuthSession? = null,
    clock: Clock = Clock.System,
    // Unconfined: the combined state follows both sessions at once, on the thread that changed them; it does no work.
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
) {
    internal val session = AuthSession(store, clock)

    /**
     * Unknown until the secure items are read; then signed in (host mode's own sign-in, else the traveller's carrying
     * `HOST`) or out. [SessionState.SignedIn.accountName] is the host's name on the own sign-in, the account's otherwise.
     */
    val state: StateFlow<SessionState> =
        if (account == null) {
            session.state
        } else {
            combine(session.state, account.state, ::hostState)
                .stateIn(scope, SharingStarted.Eagerly, hostState(session.state.value, account.state.value))
        }

    /**
     * Host mode is on the traveller's own sign-in (MGH-M1), not a password one: there is no host sign-in of its own to
     * end, and leaving host mode is just going back.
     */
    val onAccountSignIn: Boolean
        get() = session.state.value !is SessionState.SignedIn && account.isHost()

    /**
     * Which host sign-in this is right now ([AuthSession.currentSignIn]): changes with every sign-in and sign-out, never
     * with a refresh. The scanner drops an answer that comes back under another one (MG-M3, MG-M2 review #4). Even for
     * the own sign-in, odd for the traveller's, so a switch between the two is a change too.
     */
    val currentSignIn: Long
        get() =
            if (account != null && onAccountSignIn) {
                account.currentSignIn * 2 + 1
            } else {
                session.currentSignIn * 2
            }

    /** The bearer host mode's client sends: the own sign-in's, else the traveller's when it carries `HOST`. */
    internal val bearer: BearerSource =
        object : BearerSource {
            override suspend fun accessTokenForRequest(): String? =
                session.accessTokenForRequest() ?: account?.takeIf { it.load().isHost() }?.accessTokenForRequest()

            // The session that sent the rejected token cures it (review #2): a 401 that comes back after the own sign-in
            // ended is never retried on the account's token, which may be another host's. Neither: nothing to retry with.
            override suspend fun refreshAfterRejection(rejected: String): String? =
                when {
                    session.sentBy(rejected) -> session.refreshAfterRejection(rejected)
                    account?.sentBy(rejected) == true -> account.refreshAfterRejection(rejected)
                    else -> null
                }

            // Keyed by the token, so only the session that sent it can be dropped. On the account's sign-in this signs the
            // traveller out, as the traveller's own client does on a 401 nothing cures. That holds only because a host
            // route answers a token without HOST with 403 FORBIDDEN, never 401 (openapi `adminDisableHostLogin`, BE role
            // check): a host route that said 401 for a missing role would sign a guide out of the whole app.
            override suspend fun dropIfCurrent(rejected: String) {
                session.dropIfCurrent(rejected)
                account?.dropIfCurrent(rejected)
            }
        }

    /**
     * Reads both secure items once (later reads return at once); called once each time host mode opens. While host mode
     * has no password sign-in and the traveller's carries no `HOST` (or its roles are not known: kept before MGH-M1), the
     * traveller's is refreshed once here (review #1): roles change only at a refresh, so a host login staff just put on a
     * guide's account, or enabled again, would otherwise stay out of sight until the access token expires (up to an
     * hour), and the guide would meet a password form their passwordless login cannot use.
     */
    suspend fun load(): SessionState {
        val own = session.load()
        // The traveller's is read too while host mode's own is in: signing out of the own one falls back to it at once.
        val traveller = account?.load()
        if (own !is SessionState.SignedIn && traveller is SessionState.SignedIn && !traveller.isHost) {
            account?.refreshNow()
        }
        return state.value
    }

    /**
     * A successful password sign-in or password change (`refreshTokenIn: BODY`): keeps the host's tokens. [hostName] is
     * what the app shows offline until `getHostMe` answers; null when not known yet.
     */
    suspend fun signedIn(
        tokens: AuthTokens,
        hostName: String? = null,
    ) = session.signedIn(tokens, accountName = hostName, profileComplete = true, providers = emptyList())

    /** The host's name as `getHostMe` last said it; ignored when signed out meanwhile (and on the traveller's sign-in). */
    suspend fun updateName(hostName: String?) =
        session.updateAccount(accountName = hostName, profileComplete = true, providers = emptyList())

    /**
     * Revokes the host's refresh token (best effort) and forgets the host's tokens; the traveller's stay, also when host
     * mode runs on them (MGH-M1): nothing to end then.
     */
    suspend fun signOut() = session.signOut()

    private companion object {
        fun hostState(
            own: SessionState,
            account: SessionState,
        ): SessionState =
            when {
                own is SessionState.SignedIn -> own
                own == SessionState.Unknown -> SessionState.Unknown
                account is SessionState.SignedIn && account.isHost -> account
                account == SessionState.Unknown -> SessionState.Unknown
                else -> SessionState.SignedOut
            }

        fun SessionState.isHost() = (this as? SessionState.SignedIn)?.isHost == true

        fun AuthSession?.isHost() = this?.state?.value?.isHost() == true
    }
}

/**
 * The client host mode's requests go through (M5-M1): the app's JSON, base URL, timeouts and `Accept-Language`, with
 * the host's bearer ([HostSession]) instead of the traveller's. A type of its own, so a feature asks for it by name
 * and the traveller's `HttpClient` stays the only unqualified one. Like the traveller's client, it never retries a
 * request on its own: a manual booking must not be sent twice without the host asking (openapi `createManualBooking`).
 */
class HostHttpClient(
    val client: HttpClient,
)
