package eg.seero.core.network.auth

import co.touchlab.kermit.Logger
import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Whether someone is signed in on this device, and the little the app shows about them offline. */
sealed interface SessionState {
    /** The secure store has not been read yet (the first frames after launch). */
    data object Unknown : SessionState

    data object SignedOut : SessionState

    /**
     * [roles] are the session's roles as the server last issued them (openapi `Tokens.roles`; empty while not known, a
     * sign-in kept before MGH-M1, until its next refresh). They decide which modes the app offers ([isHost], [isGuide]),
     * never what the server allows.
     */
    data class SignedIn(
        val accountName: String?,
        val profileComplete: Boolean,
        val providers: Set<String>,
        val roles: Set<String> = emptySet(),
    ) : SessionState {
        /** The account runs a host (MGH-M1): host mode opens on this sign-in, no password asked. */
        val isHost: Boolean get() = SessionRoles.HOST in roles

        /** The account has a guide profile (MG-B1): guide mode works on this sign-in. */
        val isGuide: Boolean get() = SessionRoles.GUIDE in roles
    }
}

/**
 * The values of openapi `Tokens.roles` the app acts on. Others (CUSTOMER, staff roles, one added later) are kept but
 * change nothing on the device.
 */
object SessionRoles {
    const val HOST = "HOST"
    const val GUIDE = "GUIDE"
}

/**
 * The device's sign-in (M3-M0): our tokens in secure storage ([SessionStore]) and the rules for using
 * them, in one app-wide object (a Koin single) that every request goes through.
 *
 * - Every request carries the access token while one is held ([SeeroAuth]); it is refreshed shortly
 *   before it expires, or once after a 401.
 * - **Refreshes are serialised** ([mutex]): a refresh token is single-use, and sending a used one again
 *   revokes the whole sign-in (openapi `refreshTokens`, M3-B1 review #4). A caller that waited while
 *   another refreshed gets the new token instead of refreshing again.
 * - A refresh that is refused (401 or 400) signs out. So does one whose answer was lost after it was
 *   sent (a timeout, a 5xx, a body that is not ours): the server may already have retired the token, and
 *   only a new sign-in is safe. One made ahead of expiry that never left the device (no connection) keeps
 *   the tokens; the next request tries again, and if that turns out to be a replay the server's 401
 *   signs out the same.
 * - A 401 that a refresh cannot cure drops the tokens (openapi `getMe`: also the answer for a deleted
 *   account): the refresh was refused or lost, could not be sent, or the retry with the new token was
 *   refused again. So "You've been signed out" (the UNAUTHORIZED message) is then true.
 * - A 429 on refresh keeps the tokens: the server refused before reading the token.
 */
class AuthSession(
    private val store: SessionStore,
    private val clock: Clock = Clock.System,
) {
    private val mutex = Mutex()
    private var loaded = false
    private var current: StoredSession? = null

    /** The access token the last refresh replaced: a 401 to it is still this sign-in's to cure ([sentBy]). */
    private var replacedAccessToken: String? = null

    private val _state = MutableStateFlow<SessionState>(SessionState.Unknown)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val knownAccountLocale = MutableStateFlow<String?>(null)

    /**
     * The signed-in account's language as the server last said it (`Account.locale`), null when signed out or not known
     * yet (M3-M21). Apart from [state] on purpose: what screens show does not change with it.
     */
    internal val accountLocale: StateFlow<String?> = knownAccountLocale.asStateFlow()

    private val generationState = MutableStateFlow(0L)

    /**
     * Which sign-in this is (M3-M21 review #1): bumped by every sign-in and every sign-out, so an answer to a request made
     * for one sign-in is not taken for the next one's. Not the tokens: a refresh during the request rotates them.
     */
    private var generation: Long
        // A StateFlow underneath only so [currentSignIn] may read it from any thread without the mutex.
        get() = generationState.value
        set(value) {
            generationState.value = value
        }

    /**
     * Which sign-in this is right now (MG-M1 review #1): changes with every sign-in and every sign-out, never with a
     * refresh. For a cache kept per account in memory: one written under another value is the previous account's, even
     * when nothing watched [state] while the accounts changed.
     */
    val currentSignIn: Long get() = generationState.value

    /** The server side of refresh and sign-out; set by the HTTP client factory, which owns the client. */
    internal var remote: SessionRemote? = null

    /** Reads the secure store once; later calls return at once. */
    suspend fun load(): SessionState =
        mutex.withLock {
            ensureLoaded()
            _state.value
        }

    /**
     * A successful sign-in (`signInWithProvider`): keeps the tokens and the account summary, its [locale] and the session's
     * [roles] (MGH-M1; null when the answer did not say) included.
     */
    suspend fun signedIn(
        tokens: AuthTokens,
        accountName: String?,
        profileComplete: Boolean,
        providers: List<String>,
        locale: String? = null,
        roles: List<String>? = null,
    ) = mutex.withLock {
        loaded = true
        generation++
        replacedAccessToken = null
        save(StoredSession(tokens, accountName, profileComplete, providers, accountLocale = locale, roles = roles))
    }

    /**
     * A fresh read or update of the account (`getMe`, `updateMe`); ignored when signed out meanwhile. A null [locale]
     * keeps the one kept. [forSignIn] (from [signInGeneration], taken before the request): ignored too when that sign-in
     * has ended meanwhile, so one account's answer is never written onto the next account's session (GAP-M4 R1-1).
     */
    suspend fun updateAccount(
        accountName: String?,
        profileComplete: Boolean,
        providers: List<String>,
        locale: String? = null,
        forSignIn: Long? = null,
    ) = mutex.withLock {
        ensureLoaded()
        if (forSignIn != null && forSignIn != generation) return@withLock
        current?.let {
            save(
                it.copy(
                    accountName = accountName,
                    profileComplete = profileComplete,
                    providers = providers,
                    accountLocale = locale ?: it.accountLocale,
                ),
            )
        }
    }

    /**
     * The sign-in a request is about to be made for; hand it back to [updateAccountLocale] or [updateAccount] with the
     * answer. Every sign-in and every way out counts up, so a changed value means the answer is another sign-in's.
     */
    suspend fun signInGeneration(): Long =
        mutex.withLock {
            ensureLoaded()
            generation
        }

    /**
     * The account's language after `updateMe` set it (M3-M21). Ignored when the sign-in it was asked for ([forSignIn],
     * from [signInGeneration]) has ended meanwhile: written into the next account's session, it would stand for that
     * account's own language, which then would never be sent (review #1).
     */
    internal suspend fun updateAccountLocale(
        locale: String,
        forSignIn: Long,
    ) = mutex.withLock {
        ensureLoaded()
        if (forSignIn != generation) return@withLock
        current?.let { save(it.copy(accountLocale = locale)) }
    }

    /**
     * Signs out: asks the server to revoke the refresh token (best effort: openapi `signOut` is
     * idempotent and the access token simply expires), then forgets both tokens on the device whatever
     * the answer, so sign-out always works offline too.
     */
    suspend fun signOut() {
        val refreshToken =
            mutex.withLock {
                ensureLoaded()
                current?.tokens?.refreshToken.also { save(null) }
            } ?: return
        try {
            remote?.revoke(refreshToken)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w(e) { "Sign-out not confirmed by the server; the token is forgotten here anyway" }
        }
    }

    /** Forgets the sign-in without telling the server (after `deleteMe`, which revoked everything). */
    suspend fun clear() =
        mutex.withLock {
            loaded = true
            save(null)
        }

    /**
     * Refreshes the tokens now, before they are due (MG-M1): after a change to the account's roles, which the access token
     * carries (`createMyGuideProfile` gives the account `GUIDE`; openapi: "refresh the session"). Best effort and under
     * the same rules as every refresh: a refresh that cannot be sent keeps the tokens (the next due refresh brings the
     * role), a refused or lost one signs out. Nothing happens while signed out. Returns whether new tokens were stored.
     */
    suspend fun refreshNow(): Boolean =
        mutex.withLock {
            ensureLoaded()
            val before = current?.tokens?.accessToken ?: return@withLock false
            val after = refreshLocked(before)
            after != null && after != before
        }

    /** The access token to send, refreshed first when it is about to expire; null when signed out. */
    internal suspend fun accessTokenForRequest(): String? =
        mutex.withLock {
            ensureLoaded()
            val session = current ?: return@withLock null
            when {
                session.tokens.refreshTokenExpiresAt.hasPassed(margin = 0.seconds) -> {
                    save(null)
                    null
                }
                session.tokens.accessTokenExpiresAt.hasPassed(margin = REFRESH_MARGIN) -> refreshLocked(session.tokens.accessToken)
                else -> session.tokens.accessToken
            }
        }

    /**
     * After a 401 to a request sent with [rejected]: the token to retry with, or null when there is none
     * (signed out now, or the same token: the refresh could not reach the server).
     */
    internal suspend fun refreshAfterRejection(rejected: String): String? =
        mutex.withLock {
            ensureLoaded()
            refreshLocked(rejected)?.takeUnless { it == rejected }
        }

    /**
     * Forgets the sign-in if [rejected] is still its access token: a 401 nothing could cure. Keyed, so a
     * late 401 to an old token cannot sign out a session that has been refreshed (or signed in) since.
     */
    internal suspend fun dropIfCurrent(rejected: String) =
        mutex.withLock {
            ensureLoaded()
            if (current?.tokens?.accessToken == rejected) save(null)
        }

    /**
     * Whether [token] is this sign-in's access token, now or the one the last refresh replaced (MGH-M1 review #2): host
     * mode's client, which may send either of two sessions' tokens, asks the one that sent a rejected token to cure it.
     */
    internal suspend fun sentBy(token: String): Boolean =
        mutex.withLock {
            ensureLoaded()
            val now = current?.tokens?.accessToken
            now != null && (token == now || token == replacedAccessToken)
        }

    /** Holding [mutex]. [seen] is the access token the caller has; a different one means a refresh already ran. */
    private suspend fun refreshLocked(seen: String): String? {
        val session = current ?: return null
        if (session.tokens.accessToken != seen) return session.tokens.accessToken
        val remote = remote ?: return session.tokens.accessToken
        return when (val outcome = remote.refresh(session.tokens.refreshToken)) {
            is RefreshOutcome.Refreshed -> {
                replacedAccessToken = session.tokens.accessToken
                // The roles come again with every refresh (MGH-M1): a HOST staff took away leaves here, host mode with it.
                save(session.copy(tokens = outcome.tokens, roles = outcome.roles ?: session.roles))
                outcome.tokens.accessToken
            }
            RefreshOutcome.Rejected, RefreshOutcome.Lost -> {
                save(null)
                null
            }
            RefreshOutcome.NotSent -> session.tokens.accessToken
        }
    }

    private suspend fun ensureLoaded() {
        if (loaded) return
        current =
            try {
                store.read()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.w(e) { "Stored sign-in not readable; signed out: ${e.message}" }
                null
            }
        loaded = true
        // The locale first, so a listener to both never sees a sign-in with the previous one's locale.
        knownAccountLocale.value = current?.accountLocale
        _state.value = current.toState()
    }

    /** Memory first (so a failed write still takes effect for this run), then the secure store. */
    private suspend fun save(session: StoredSession?) {
        // Every way out (sign-out, deletion, a refused refresh, a 401 nothing could cure) ends this sign-in.
        if (session == null) {
            generation++
            replacedAccessToken = null
        }
        current = session
        knownAccountLocale.value = session?.accountLocale
        _state.value = session.toState()
        try {
            store.write(session)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.w(e) { "Sign-in not written to secure storage: ${e.message}" }
        }
    }

    private fun String.hasPassed(margin: kotlin.time.Duration): Boolean {
        // An expiry that does not parse is left to the server to judge (a 401 then refreshes).
        val at = runCatching { Instant.parse(this) }.getOrNull() ?: return false
        return clock.now() >= at - margin
    }

    private fun StoredSession?.toState(): SessionState =
        if (this == null) {
            SessionState.SignedOut
        } else {
            SessionState.SignedIn(accountName, profileComplete, providers.toSet(), roles.orEmpty().toSet())
        }

    private companion object {
        /** Refresh this long before the access token's expiry, so a request in flight does not carry a dying one. */
        val REFRESH_MARGIN = 30.seconds
        val log = Logger.withTag("AuthSession")
    }
}

/** How a refresh ended, as [AuthSession] needs to know it. */
internal sealed interface RefreshOutcome {
    data class Refreshed(
        val tokens: AuthTokens,
        /** The new token's roles; null when the answer had none to give (kept as they were then). */
        val roles: List<String>? = null,
    ) : RefreshOutcome

    /** The server refused the token (401/400): it is retired, revoked or unknown. */
    data object Rejected : RefreshOutcome

    /** Sent, but no usable answer came back: the token may already be retired. */
    data object Lost : RefreshOutcome

    /** It never reached the server (no connection): the token is still good. */
    data object NotSent : RefreshOutcome
}

internal interface SessionRemote {
    suspend fun refresh(refreshToken: String): RefreshOutcome

    suspend fun revoke(refreshToken: String)
}
