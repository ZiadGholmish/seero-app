package eg.seero.core.common.auth

import kotlinx.serialization.Serializable

/**
 * Our own tokens (openapi `Tokens`, M3-B1): a JWT access token and an opaque, single-use refresh
 * token, each with its expiry as the server sent it (ISO-8601). Infrastructure, not business: the
 * shape every signed-in request needs, here because both core:network (which sends and refreshes them)
 * and core:datastore (which keeps them in secure storage) need it without depending on each other.
 */
@Serializable
data class AuthTokens(
    val accessToken: String,
    val accessTokenExpiresAt: String,
    val refreshToken: String,
    val refreshTokenExpiresAt: String,
)

/**
 * What the device keeps about a sign-in: the tokens, and the little of the account the app shows
 * without a network (Settings' "signed in as …"): [accountName] (absent until set),
 * [profileComplete] (name and phone both set) and [providers] (`apple`, `google`; `apple` means
 * account deletion re-authenticates with Apple first). Personal data: secure storage only.
 *
 * [accountLocale] is the account's language as the server last said it (openapi `Account.locale`, M3-M21): the
 * language its in-app and push notifications are written in. Kept so a restart can tell, without a request, whether
 * the account still follows the app's language. Null when unknown (a sign-in kept by a build before M3-M21).
 */
@Serializable
data class StoredSession(
    val tokens: AuthTokens,
    val accountName: String? = null,
    val profileComplete: Boolean = false,
    val providers: List<String> = emptyList(),
    val accountLocale: String? = null,
    val roles: List<String>? = null,
)

/** Where [StoredSession] is kept (Keychain on iOS, Keystore-encrypted on Android; core:datastore). */
interface SessionStore {
    suspend fun read(): StoredSession?

    /** Replaces what is stored; null forgets the session. */
    suspend fun write(session: StoredSession?)
}

/**
 * Where host mode's own sign-in is kept (M5-M1): a [SessionStore] of its own (its own Keychain item on iOS, its own
 * Keystore key and preference on Android), never the customer's. A host signs in with the email and password Seero
 * gave them (openapi `signInWithPassword`); that sign-in and the traveller's Apple or Google one live side by side, and
 * ending one never touches the other. A type of its own so the two stores cannot be swapped by a dependency lookup.
 */
interface HostSessionStore : SessionStore

/**
 * A random UUID made once per install (never a hardware id), sent as `X-Device-Id` on sign-in, holds
 * and waiting-list joins (openapi `DeviceId`, M3-B1), so the server can attach this device's anonymous
 * holds and entries to the account it signs in to.
 */
fun interface DeviceIdSource {
    suspend fun deviceId(): String
}
