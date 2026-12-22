package eg.seero.core.network.auth

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.DeviceIdSource
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.hostApiHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * MGH-M1: one account, both modes. Host mode runs on the traveller's own sign-in when it carries `HOST` (a trip guide's
 * host login has no password), its own password sign-in winning when there is one, and leaves when a refresh drops `HOST`.
 */
class HostSessionTest {
    private class MemoryStore(
        var session: StoredSession? = null,
    ) : SessionStore {
        override suspend fun read() = session

        override suspend fun write(session: StoredSession?) {
            this.session = session
        }
    }

    private fun tokens(
        access: String,
        refresh: String,
    ) = AuthTokens(access, "2099-01-01T00:00:00Z", refresh, "2099-02-01T00:00:00Z")

    private fun traveller(
        roles: List<String>?,
        access: String = "account-a1",
    ) = MemoryStore(StoredSession(tokens(access, "account-r1"), accountName = "Mona", profileComplete = true, roles = roles))

    private fun refreshed(roles: String) =
        """{"success":true,"data":{"accessToken":"account-a2","accessTokenExpiresAt":"2099-01-01T00:00:00Z",""" +
            """"refreshToken":"account-r2","refreshTokenExpiresAt":"2099-02-01T00:00:00Z","roles":$roles}}"""

    private val ok = """{"success":true,"data":{"name":"ok"}}"""
    private val unauthorized = """{"success":false,"error":{"code":"UNAUTHORIZED","message":"no"}}"""
    private val forbidden = """{"success":false,"error":{"code":"FORBIDDEN","message":"no"}}"""

    private fun MockRequestHandleScope.json(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): HttpResponseData = respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))

    private val HttpRequestData.path get() = url.encodedPath.removePrefix("/api/v1/")
    private val HttpRequestData.bearer get() = headers[HttpHeaders.Authorization]

    private val config = ApiConfig(baseUrl = "http://test/api/v1/", isDebug = false)

    /** Both clients over one engine, wired as the Koin module wires them: each session reaches the server through its own. */
    private class Clients(
        val traveller: HttpClient,
        val host: HttpClient,
    )

    private fun clients(
        account: AuthSession,
        host: HostSession,
        handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
    ): Clients {
        val engine = MockEngine { request -> handler(request) }
        return Clients(
            traveller = apiHttpClient(engine, config, account, DeviceIdSource { "device" }) { "ar" },
            host = hostApiHttpClient(engine, config, host) { "ar" },
        )
    }

    @Test
    fun `a sign-in carrying HOST opens host mode with no password - the host client sends the account's token`() =
        runTest {
            val account = AuthSession(traveller(roles = listOf("CUSTOMER", "GUIDE", "HOST")))
            val host = HostSession(MemoryStore(), account)
            val bearers = mutableListOf<String?>()
            val clients =
                clients(account, host) { request ->
                    bearers += request.bearer
                    json(ok)
                }

            val state = assertIs<SessionState.SignedIn>(host.load())
            assertTrue(host.onAccountSignIn)
            assertEquals("Mona", state.accountName)
            clients.host.get("host/me")

            assertEquals(listOf<String?>("Bearer account-a1"), bearers)
        }

    @Test
    fun `a sign-in without HOST leaves host mode signed out - its client sends no token`() =
        runTest {
            val account = AuthSession(traveller(roles = listOf("CUSTOMER", "GUIDE")))
            val host = HostSession(MemoryStore(), account)
            val hostCalls = mutableListOf<String?>()
            val clients =
                clients(account, host) { request ->
                    if (request.path == "auth/refresh") {
                        json(refreshed("""["CUSTOMER","GUIDE"]"""))
                    } else {
                        hostCalls += request.bearer
                        json(ok)
                    }
                }

            assertEquals(SessionState.SignedOut, host.load())
            assertFalse(host.onAccountSignIn)
            clients.host.get("host/me")

            assertEquals(listOf<String?>(null), hostCalls)
            assertIs<SessionState.SignedIn>(account.state.value, "the traveller stays signed in")
        }

    @Test
    fun `host mode's own password sign-in wins over the account's HOST`() =
        runTest {
            val account = AuthSession(traveller(roles = listOf("CUSTOMER", "GUIDE", "HOST")))
            val host = HostSession(MemoryStore(StoredSession(tokens("host-a1", "host-r1"), accountName = "Nile Trips")), account)
            val bearers = mutableListOf<String?>()
            val clients =
                clients(account, host) { request ->
                    bearers += request.bearer
                    json(ok)
                }

            assertEquals("Nile Trips", assertIs<SessionState.SignedIn>(host.load()).accountName)
            assertFalse(host.onAccountSignIn)
            clients.host.get("host/me")
            assertEquals(listOf<String?>("Bearer host-a1"), bearers)

            // Signing out of host mode's own sign-in falls back to the account's, which is a host too: still one sign-in.
            val before = host.currentSignIn
            host.signOut()
            assertTrue(host.onAccountSignIn)
            assertIs<SessionState.SignedIn>(host.state.value)
            assertTrue(before != host.currentSignIn, "another sign-in for the scanner")
            assertIs<SessionState.SignedIn>(account.state.value, "the traveller's sign-in was not touched")
        }

    @Test
    fun `a refresh that drops HOST ends host mode only - the traveller stays signed in`() =
        runTest {
            val store = traveller(roles = listOf("CUSTOMER", "GUIDE", "HOST"))
            val account = AuthSession(store)
            val host = HostSession(MemoryStore(), account)
            val clients =
                clients(account, host) { request ->
                    when {
                        request.path == "auth/refresh" -> json(refreshed("""["CUSTOMER","GUIDE"]"""))
                        // Staff disabled the passwordless host login: every token carrying HOST stops working at once.
                        request.bearer == "Bearer account-a1" -> json(unauthorized, HttpStatusCode.Unauthorized)
                        else -> json(forbidden, HttpStatusCode.Forbidden)
                    }
                }
            assertIs<SessionState.SignedIn>(host.load())

            val answer = clients.host.get("host/departures")

            assertEquals(HttpStatusCode.Forbidden, answer.status)
            assertEquals(SessionState.SignedOut, host.state.value)
            assertFalse(host.onAccountSignIn)
            val traveller = assertIs<SessionState.SignedIn>(account.state.value)
            assertTrue(traveller.isGuide && !traveller.isHost, "guide mode goes on: ${traveller.roles}")
            assertEquals(listOf("CUSTOMER", "GUIDE"), store.session?.roles)
        }

    /**
     * Review #1: staff put a passwordless host login on a guide who is already signed in (or enabled it again). The
     * session's roles are known and lack HOST; opening host mode refreshes once, so it opens on this sign-in at once
     * instead of a password form the login cannot use, until the access token expires.
     */
    @Test
    fun `a host login granted after sign-in opens host mode the first time it is opened`() =
        runTest {
            val account = AuthSession(traveller(roles = listOf("CUSTOMER", "GUIDE")))
            val host = HostSession(MemoryStore(), account)
            val refreshes = mutableListOf<String>()
            clients(account, host) { request ->
                refreshes += request.path
                json(refreshed("""["CUSTOMER","GUIDE","HOST"]"""))
            }
            account.load()
            assertFalse(assertIs<SessionState.SignedIn>(account.state.value).isHost, "before host mode opens: still the old roles")

            assertIs<SessionState.SignedIn>(host.load())
            assertTrue(host.onAccountSignIn)

            // Open again: HOST is there now, so nothing more is asked.
            host.load()
            assertEquals(listOf("auth/refresh"), refreshes)
        }

    @Test
    fun `a refresh that brings HOST opens host mode while it is open`() =
        runTest {
            val account = AuthSession(traveller(roles = listOf("CUSTOMER", "GUIDE")))
            val host = HostSession(MemoryStore(), account)
            var roles = """["CUSTOMER","GUIDE"]"""
            clients(account, host) { json(refreshed(roles)) }
            assertEquals(SessionState.SignedOut, host.load())

            roles = """["CUSTOMER","GUIDE","HOST"]"""
            account.refreshNow()

            assertIs<SessionState.SignedIn>(host.state.value)
            assertTrue(host.onAccountSignIn)
        }

    /**
     * Review #2: a request went out on the password host's token, that sign-in ended while it was out, and the 401 came
     * back after. It is never retried on the account's token, which may be another host's.
     */
    @Test
    fun `a 401 to an ended password sign-in is not retried on the account's token`() =
        runTest {
            val account = AuthSession(traveller(roles = listOf("CUSTOMER", "GUIDE", "HOST")))
            val host = HostSession(MemoryStore(StoredSession(tokens("host-a1", "host-r1"), accountName = "Nile Trips")), account)
            val hostCalls = mutableListOf<String?>()
            val clients =
                clients(account, host) { request ->
                    when (request.path) {
                        "auth/sign-out" -> respond("", HttpStatusCode.NoContent)
                        else -> {
                            hostCalls += request.bearer
                            if (request.bearer == "Bearer host-a1") host.signOut()
                            json(unauthorized, HttpStatusCode.Unauthorized)
                        }
                    }
                }
            host.load()

            val answer = clients.host.get("host/departures")

            assertEquals(HttpStatusCode.Unauthorized, answer.status)
            assertEquals(listOf<String?>("Bearer host-a1"), hostCalls, "no retry on the account's token")
            assertIs<SessionState.SignedIn>(account.state.value, "the traveller's sign-in is not dropped by it")
        }

    @Test
    fun `a sign-in kept before roles were stored is refreshed once when host mode opens`() =
        runTest {
            val account = AuthSession(traveller(roles = null))
            val host = HostSession(MemoryStore(), account)
            val refreshes = mutableListOf<String>()
            clients(account, host) { request ->
                refreshes += request.path
                json(refreshed("""["CUSTOMER","GUIDE","HOST"]"""))
            }

            assertIs<SessionState.SignedIn>(host.load())
            host.load()

            assertEquals(listOf("auth/refresh"), refreshes, "once: the roles are known after it")
            assertTrue(host.onAccountSignIn)
        }

    @Test
    fun `the roles of a sign-in are kept and survive an account update`() =
        runTest {
            val store = MemoryStore()
            val account = AuthSession(store)

            account.signedIn(
                tokens("a1", "r1"),
                "Mona",
                profileComplete = false,
                providers = listOf("google"),
                roles = listOf("GUIDE", "HOST"),
            )
            account.updateAccount("Mona Adel", profileComplete = true, providers = listOf("google"))

            val state = assertIs<SessionState.SignedIn>(account.state.value)
            assertTrue(state.isHost && state.isGuide)
            assertEquals(listOf("GUIDE", "HOST"), store.session?.roles)
        }
}
