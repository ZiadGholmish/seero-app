package eg.seero.feature.hostworkspace.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.auth.HostSession
import eg.seero.core.network.auth.SessionState
import eg.seero.core.network.hostApiHttpClient
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.feature.hostworkspace.model.HostCommissionTermsDto
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostPayoutDto
import eg.seero.feature.hostworkspace.model.HostPayoutPageDto
import eg.seero.feature.hostworkspace.model.HostStatementDto
import eg.seero.feature.hostworkspace.model.HostStatementEntryType
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M5-M1: host mode's requests through the real host client (core:network's `hostApiHttpClient`) on a MockEngine, with
 * the contract's example payloads: body-mode sign-in (never `X-Requested-With`), the forced change, the host's bearer,
 * a manual booking's key and language, and answers from a server before M5-B5.
 */
class HostWorkspaceApiServiceTest {
    private class MemoryStore(
        var session: StoredSession? = null,
    ) : SessionStore {
        override suspend fun read() = session

        override suspend fun write(session: StoredSession?) {
            this.session = session
        }
    }

    private data class Sent(
        val path: String,
        val headers: Map<String, String?>,
        val body: String,
    )

    private fun HttpRequestData.sent() =
        Sent(
            url.encodedPath,
            listOf(
                HttpHeaders.Authorization,
                "X-Requested-With",
                "Idempotency-Key",
                HttpHeaders.AcceptLanguage,
            ).associateWith { headers[it] },
            (body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty(),
        )

    private fun service(
        store: MemoryStore,
        answer: (HttpRequestData) -> Pair<HttpStatusCode, String>,
    ): Triple<HostWorkspaceRepository, HostSession, MutableList<Sent>> {
        val sent = mutableListOf<Sent>()
        val engine =
            MockEngine { request ->
                sent += request.sent()
                val (status, body) = answer(request)
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        val session = HostSession(store)
        val client = hostApiHttpClient(engine, ApiConfig(baseUrl = TEST_BASE_URL, isDebug = false), session) { "ar" }
        return Triple(DefaultHostWorkspaceRepository(HostWorkspaceApiService(client), session), session, sent)
    }

    private fun json(body: String) = Json.parseToJsonElement(body).jsonObject

    @Test
    fun `a sign-in takes the refresh token in the body and keeps it in host modes store`() =
        runTest {
            val store = MemoryStore()
            val (repository, session, sent) = service(store) { HttpStatusCode.OK to SIGNED_IN }
            val result = repository.signIn(" ashraf@example.com ", "one-time")

            assertEquals(AppResult.Success(HostSignInOutcome.SignedIn), result)
            val request = sent.single()
            assertEquals("/api/v1/auth/password", request.path)
            assertNull(request.headers["X-Requested-With"], "cookie mode needs this header; the app never sends it")
            assertNull(request.headers[HttpHeaders.Authorization])
            val body = json(request.body)
            assertEquals("BODY", body["refreshTokenIn"]?.jsonPrimitive?.content)
            assertEquals("ashraf@example.com", body["email"]?.jsonPrimitive?.content)
            assertEquals("host-refresh", store.session?.tokens?.refreshToken)
            assertIs<SessionState.SignedIn>(session.state.value)
        }

    @Test
    fun `a new login gets its change token and nothing is kept until the change`() =
        runTest {
            val store = MemoryStore()
            val (repository, _, sent) =
                service(store) { request ->
                    if (request.url.encodedPath.endsWith("/change")) {
                        HttpStatusCode.OK to TOKENS_ENVELOPE
                    } else {
                        HttpStatusCode.OK to
                            CHANGE_REQUIRED
                    }
                }
            val outcome = repository.signIn("ashraf@example.com", "one-time")
            assertEquals(AppResult.Success(HostSignInOutcome.PasswordChangeRequired("change-token-1")), outcome)
            assertNull(store.session)

            assertEquals(AppResult.Success(Unit), repository.changePassword("change-token-1", "a-long-new-password"))
            val change = sent.last()
            assertEquals("/api/v1/auth/password/change", change.path)
            assertNull(change.headers[HttpHeaders.Authorization], "the change token goes in the body, never as a bearer")
            assertEquals("change-token-1", json(change.body)["changeToken"]?.jsonPrimitive?.content)
            assertEquals("BODY", json(change.body)["refreshTokenIn"]?.jsonPrimitive?.content)
            assertEquals("host-refresh", store.session?.tokens?.refreshToken)
        }

    @Test
    fun `a signed-in session without a refresh token is not kept`() =
        runTest {
            val store = MemoryStore()
            val (repository, _, _) = service(store) { HttpStatusCode.OK to SIGNED_IN.replace(""""refreshToken":"host-refresh",""", "") }
            assertTrue(repository.signIn("a@b.c", "p") is AppResult.Failure)
            assertNull(store.session)
        }

    @Test
    fun `host routes carry the hosts bearer - and a manual booking its key and the guests language`() =
        runTest {
            val store = MemoryStore(signedIn())
            val (repository, _, sent) = service(store) { HttpStatusCode.Created to MANIFEST }
            val result = repository.createManualBooking("dep-1", "key-123", ManualBooking("Karim", "01044127739", 2, false, "en"))

            val manifest = (result as AppResult.Success).data
            assertEquals(2, manifest.bookings.size)
            val request = sent.single()
            assertEquals("/api/v1/host/departures/dep-1/manual-bookings", request.path)
            assertEquals("Bearer host-access", request.headers[HttpHeaders.Authorization])
            assertEquals("key-123", request.headers["Idempotency-Key"])
            assertEquals("ar", request.headers[HttpHeaders.AcceptLanguage])
            assertEquals("en", json(request.body)["locale"]?.jsonPrimitive?.content)
        }

    @Test
    fun `a manual booking carries the host's note - left out when there is none - and the manifest reads notes`() =
        runTest {
            // MN-B1: `createManualBooking`'s `note`; `HostDepartureTraveller.note`, null for none and from an older server.
            val withNote =
                MANIFEST.replace(
                    """"bookedAt":"2026-11-10T18:42:07+02:00"}""",
                    """"bookedAt":"2026-11-10T18:42:07+02:00","note":"Two kids\nVegetarian"}""",
                )
            val (repository, _, sent) = service(MemoryStore(signedIn())) { HttpStatusCode.Created to withNote }
            val result =
                repository.createManualBooking("dep-1", "key-1", ManualBooking("Karim", "01044127739", 2, false, "en", note = "Kids"))
            repository.createManualBooking("dep-1", "key-2", ManualBooking("Karim", "01044127739", 2, false, "en"))

            assertEquals("Kids", json(sent.first().body)["note"]?.jsonPrimitive?.content)
            assertFalse("note" in json(sent.last().body))
            val bookings = (result as AppResult.Success).data.bookings
            assertEquals("Two kids\nVegetarian", bookings.first().note)
            assertNull(bookings.last().note)
        }

    @Test
    fun `the manifest parses - held seats - a last broadcast and an erased guest included`() =
        runTest {
            val (repository, _, _) = service(MemoryStore(signedIn())) { HttpStatusCode.OK to MANIFEST }
            val manifest = (repository.departure("dep-1") as AppResult.Success).data
            assertEquals(6300, manifest.collected.amount)
            assertEquals("2026-11-20T18:30:00+02:00", manifest.broadcast?.nextAllowedAt)
            assertNull(manifest.bookings.last().phone)
            assertTrue(manifest.bookings.last().manual)
        }

    @Test
    fun `a date's low bookings read in counts - absent on every other date - ML-B2`() =
        runTest {
            val low =
                """"lowBookings":{"state":"CHOICE_SENT","seatsBooked":9,"minimum":12,"answerBy":"2026-11-20T20:00:00+02:00",""" +
                    """"answers":{"waiting":{"bookings":2,"seats":5},"moved":{"bookings":1,"seats":2},""" +
                    """"cancelled":{"bookings":1,"seats":1}}},"""
            val (asked, _, _) =
                service(
                    MemoryStore(signedIn()),
                ) { HttpStatusCode.OK to MANIFEST.replaceFirst(""""bookings":[""", low + """"bookings":[""") }
            assertEquals(
                sampleLowBookings("CHOICE_SENT", asked = true),
                (asked.departure("dep-1") as AppResult.Success).data.lowBookings,
            )
            val (other, _, _) = service(MemoryStore(signedIn())) { HttpStatusCode.OK to MANIFEST }
            assertNull((other.departure("dep-1") as AppResult.Success).data.lowBookings)
        }

    @Test
    fun `answers from a server before M5-B5 still read - no profile - no traveller id`() =
        runTest {
            val (repository, _, _) =
                service(MemoryStore(signedIn())) { request ->
                    if (request.url.encodedPath.endsWith("/me")) {
                        HttpStatusCode.OK to
                            """{"success":true,"data":{"id":"h1","slug":"ashraf","name":"Ashraf","email":"a@b.c"},"error":null}"""
                    } else {
                        HttpStatusCode.OK to MANIFEST.replace(""""id":"b1",""", "").replace(""""id":"b2",""", "")
                    }
                }
            val me = (repository.me() as AppResult.Success).data
            assertNull(me.login)
            val manifest = (repository.departure("dep-1") as AppResult.Success).data
            assertTrue(manifest.bookings.all { it.id == null })
        }

    @Test
    fun `a host 401 that no refresh cures signs host mode out`() =
        runTest {
            val store = MemoryStore(signedIn())
            val (repository, session, _) = service(store) { HttpStatusCode.Unauthorized to UNAUTHORIZED }
            assertTrue(repository.departures() is AppResult.Failure)
            assertNull(store.session)
            assertIs<SessionState.SignedOut>(session.state.value)
        }

    // ---------- M6-M2: earnings ----------

    @Test
    fun `the statement asks for a month only when given one - and reads balance - terms - lines to the piastre`() =
        runTest {
            val periods = mutableListOf<String?>()
            val (repository, _, sent) =
                service(MemoryStore(signedIn())) { request ->
                    periods += request.url.parameters["period"]
                    HttpStatusCode.OK to STATEMENT
                }
            val thisMonth = assertIs<AppResult.Success<HostStatementDto>>(repository.statement(null)).data
            repository.statement("2026-10")
            assertEquals(listOf(null, "2026-10"), periods)
            assertEquals("/api/v1/host/statement", sent.first().path)
            assertEquals("Bearer host-access", sent.first().headers[HttpHeaders.Authorization])

            assertEquals("2026-11", thisMonth.period)
            assertEquals(14750L, thisMonth.balance?.amount?.amountPiastres)
            assertEquals(
                114750L,
                thisMonth.balance
                    ?.figures
                    ?.hostShare
                    ?.amountPiastres,
            )
            val terms = assertNotNull(thisMonth.commission)
            assertEquals(HostCommissionTermsDto.PERCENT_PER_SEAT, terms.type)
            assertEquals(15.0, terms.percent)
            assertNull(terms.fee)
            assertEquals(HostCommissionTermsDto.CASH_CHARGED, terms.cashBookings)
            val line = thisMonth.lines.single()
            assertEquals("SEERO-7K2M9QXA", line.bookingRef)
            assertEquals("2026-11-21", line.departureDate)
            assertEquals(-20250L, line.hostAmount.amountPiastres)
        }

    @Test
    fun `a statement from a server before M6-B11 still reads - no balance - no terms - no host share`() =
        runTest {
            val (repository, _, _) = service(MemoryStore(signedIn())) { HttpStatusCode.OK to STATEMENT_BEFORE_M6_B11 }
            val statement = assertIs<AppResult.Success<HostStatementDto>>(repository.statement(null)).data
            assertNull(statement.balance)
            assertNull(statement.commission)
            assertNull(statement.totals.hostShare)
            assertTrue(statement.lines.isEmpty())
        }

    @Test
    fun `guide fees read - their own lines and the month's figure - MGP-B2`() =
        runTest {
            val (repository, _, _) = service(MemoryStore(signedIn())) { HttpStatusCode.OK to STATEMENT_GUIDE_FEES }
            val statement = assertIs<AppResult.Success<HostStatementDto>>(repository.statement(null)).data

            assertEquals(60000L, statement.totals.guideFees?.amountPiastres)
            assertEquals(listOf(HostStatementEntryType.GUIDE_FEE, HostStatementEntryType.PAYOUT), statement.guideFees.map { it.entryType })
            val fee = statement.guideFees.first()
            assertEquals("4a6c8e0b-2d4f-4b6d-8f0a-1c3e5a7b9d2f", fee.assignmentId)
            assertEquals(60000L, fee.guideFee.amountPiastres)
            assertEquals(-60000L, fee.hostAmount.amountPiastres)
            assertEquals(
                -60000L,
                statement.guideFees
                    .last()
                    .payout.amountPiastres,
            )
        }

    @Test
    fun `fixed terms carry a fee and no percent`() =
        runTest {
            val (repository, _, _) = service(MemoryStore(signedIn())) { HttpStatusCode.OK to STATEMENT_FIXED }
            val terms = assertNotNull(assertIs<AppResult.Success<HostStatementDto>>(repository.statement(null)).data.commission)
            assertEquals(HostCommissionTermsDto.FIXED_PER_BOOKING, terms.type)
            assertNull(terms.percent)
            assertEquals(5000L, terms.fee?.amountPiastres)
            assertEquals(HostCommissionTermsDto.SOURCE_HOST, terms.source)
        }

    @Test
    fun `payouts are asked by page and size and a VOID one reads with when it was taken back`() =
        runTest {
            val asked = mutableListOf<Pair<String?, String?>>()
            val (repository, _, sent) =
                service(MemoryStore(signedIn())) { request ->
                    asked += request.url.parameters["page"] to request.url.parameters["size"]
                    HttpStatusCode.OK to PAYOUTS
                }
            val page = assertIs<AppResult.Success<HostPayoutPageDto>>(repository.payouts(page = 1, size = 20)).data
            assertEquals("/api/v1/host/payouts", sent.single().path)
            assertEquals(listOf<Pair<String?, String?>>("1" to "20"), asked)
            assertEquals(listOf(HostPayoutDto.PAID, HostPayoutDto.VOID), page.items.map { it.status })
            val void = page.items[1]
            assertEquals("2026-11-02T10:05:00+02:00", void.voidedAt)
            assertEquals(HostPayoutDto.BANK, void.method)
            assertEquals("2026-10-24", void.departures.single().date)
            assertNull(page.items[0].voidedAt)
        }

    @Test
    fun `the manifests money from M6-B11 reads - and a manifest without it still does`() =
        runTest {
            val (repository, _, _) = service(MemoryStore(signedIn())) { HttpStatusCode.OK to MANIFEST_WITH_MONEY }
            val money = assertIs<AppResult.Success<HostDepartureDto>>(repository.departure("dep-1")).data.money
            assertEquals(-13500L, money?.hostShare?.amountPiastres)

            val (older, _, _) = service(MemoryStore(signedIn())) { HttpStatusCode.OK to MANIFEST }
            assertNull(assertIs<AppResult.Success<HostDepartureDto>>(older.departure("dep-1")).data.money)
        }

    private fun signedIn() = StoredSession(AuthTokens("host-access", "2099-01-01T00:00:00Z", "host-refresh-0", "2099-02-01T00:00:00Z"))

    private companion object {
        const val TOKENS =
            """{"accessToken":"host-access","accessTokenExpiresAt":"2099-01-01T00:00:00Z","refreshToken":"host-refresh",""" +
                """"refreshTokenExpiresAt":"2099-02-01T00:00:00Z","roles":["HOST"],"serverNow":"2026-11-20T10:00:00Z"}"""
        const val SIGNED_IN = """{"success":true,"data":{"outcome":"SIGNED_IN","session":$TOKENS},"error":null}"""
        const val CHANGE_REQUIRED =
            """{"success":true,"data":{"outcome":"PASSWORD_CHANGE_REQUIRED","passwordChange":""" +
                """{"changeToken":"change-token-1","expiresAt":"2026-11-20T10:10:00Z"}},"error":null}"""
        val TOKENS_ENVELOPE = """{"success":true,"data":$TOKENS,"error":null}"""
        const val UNAUTHORIZED = """{"success":false,"data":null,"error":{"code":"UNAUTHORIZED","message":"x"}}"""
        const val MANIFEST =
            """{"success":true,"data":{"id":"dep-1","date":"2026-11-21","dayLabel":"Sat 21 Nov","status":"OPEN",""" +
                """"trip":{"slug":"burullus-dawn-boat","title":"Dawn on Lake Burullus","departTime":"05:00","returnTime":null},""" +
                """"seatsBooked":3,"seatsHeld":2,"capacity":18,"collected":{"amount":6300,"amountPiastres":630000,"currency":"EGP"},""" +
                """"bookings":[{"id":"b1","ref":"SEERO-7K2M9QXA","name":"Mona Adel","phone":"+201001234567","partySize":2,"paid":true,""" +
                """"source":"APP","bookedAt":"2026-11-10T18:42:07+02:00"},{"id":"b2","ref":"SEERO-3H8N2RTB","name":"—","phone":null,""" +
                """"partySize":1,"paid":false,"source":"MANUAL","bookedAt":"2026-11-09T10:00:00+02:00"}],""" +
                """"broadcast":{"lastSentAt":"2026-11-20T18:00:00+02:00","recipients":9,""" +
                """"nextAllowedAt":"2026-11-20T18:30:00+02:00"}},"error":null}"""

        // openapi `HostEarningsFigures` / `HostBalanceNow` / `HostCommissionTerms` examples, in a `HostStatement`.
        const val FIGURES =
            """{"gross":{"amount":1800,"amountPiastres":180000,"currency":"EGP"},""" +
                """"commission":{"amount":203,"amountPiastres":20250,"currency":"EGP"},""" +
                """"refunds":{"amount":450,"amountPiastres":45000,"currency":"EGP"},""" +
                """"payouts":{"amount":1000,"amountPiastres":100000,"currency":"EGP"},""" +
                """"net":{"amount":148,"amountPiastres":14750,"currency":"EGP"},""" +
                """"hostShare":{"amount":1148,"amountPiastres":114750,"currency":"EGP"}}"""
        const val ZERO = """{"amount":0,"amountPiastres":0,"currency":"EGP"}"""
        const val LINE =
            """{"occurredAt":"2026-11-12T09:15:00+02:00","entryType":"HOST_COLLECTED",""" +
                """"bookingId":"7f3c5e9a-2b4d-4f6c-8e0a-3d5f7b9c1e2a","bookingRef":"SEERO-7K2M9QXA",""" +
                """"departureId":"3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e","departureDate":"2026-11-21",""" +
                """"tripTitle":"Dawn boat on Lake Burullus","gross":$ZERO,""" +
                """"commission":{"amount":203,"amountPiastres":20250,"currency":"EGP"},"refund":$ZERO,"payout":$ZERO,""" +
                """"hostAmount":{"amount":-203,"amountPiastres":-20250,"currency":"EGP"}}"""
        const val STATEMENT_HEAD =
            """{"success":true,"data":{"period":"2026-11","from":"2026-11-01","to":"2026-11-30",""" +
                """"opening":{"amount":0,"amountPiastres":0,"currency":"EGP"},"""
        const val STATEMENT =
            STATEMENT_HEAD + """"lines":[$LINE],"totals":$FIGURES,""" +
                """"closing":{"amount":148,"amountPiastres":14750,"currency":"EGP"},""" +
                """"balance":{"amount":{"amount":148,"amountPiastres":14750,"currency":"EGP"},"figures":$FIGURES,""" +
                """"asOf":"2026-11-18T14:05:00+02:00"},""" +
                """"commission":{"type":"PERCENT_PER_SEAT","percent":15,"fee":null,"source":"DEFAULT","cashBookings":"CHARGED"}},""" +
                """"error":null}"""
        const val STATEMENT_FIXED =
            STATEMENT_HEAD + """"lines":[],"totals":$FIGURES,"closing":$ZERO,""" +
                """"balance":{"amount":$ZERO,"figures":$FIGURES,"asOf":"2026-11-18T14:05:00+02:00"},""" +
                """"commission":{"type":"FIXED_PER_BOOKING","percent":null,""" +
                """"fee":{"amount":50,"amountPiastres":5000,"currency":"EGP"},"source":"HOST","cashBookings":"WAIVED"}},""" +
                """"error":null}"""
        const val FEE_600 = """{"amount":600,"amountPiastres":60000,"currency":"EGP"}"""
        const val MINUS_600 = """{"amount":-600,"amountPiastres":-60000,"currency":"EGP"}"""

        // openapi `HostStatementGuideFee` (MGP-B2): a fee charged on the date's last day, then netted out of a payout.
        const val GUIDE_FEE_LINES =
            """[{"occurredAt":"2026-11-21T23:00:00+02:00","entryType":"GUIDE_FEE",""" +
                """"assignmentId":"4a6c8e0b-2d4f-4b6d-8f0a-1c3e5a7b9d2f","departureId":"3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e",""" +
                """"departureDate":"2026-11-21","tripTitle":"Dawn boat on Lake Burullus","guideFee":$FEE_600,"payout":$ZERO,""" +
                """"hostAmount":$MINUS_600},""" +
                """{"occurredAt":"2026-11-25T11:00:00+02:00","entryType":"PAYOUT",""" +
                """"assignmentId":"4a6c8e0b-2d4f-4b6d-8f0a-1c3e5a7b9d2f","departureId":"3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e",""" +
                """"guideFee":$ZERO,"payout":$MINUS_600,"hostAmount":$FEE_600}]"""
        const val STATEMENT_GUIDE_FEES =
            STATEMENT_HEAD + """"lines":[],"guideFees":$GUIDE_FEE_LINES,"totals":{"gross":$ZERO,"commission":$ZERO,""" +
                """"refunds":$ZERO,"payouts":$ZERO,"net":$MINUS_600,"hostShare":$ZERO,"guideFees":$FEE_600},""" +
                """"closing":$MINUS_600},"error":null}"""
        const val STATEMENT_BEFORE_M6_B11 =
            STATEMENT_HEAD + """"lines":[],"totals":{"gross":$ZERO,"commission":$ZERO,"refunds":$ZERO,"payouts":$ZERO,""" +
                """"net":$ZERO},"closing":$ZERO},"error":null}"""
        const val PAYOUTS =
            """{"success":true,"data":{"items":[""" +
                """{"id":"c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f","amount":{"amount":1000,"amountPiastres":100000,"currency":"EGP"},""" +
                """"status":"PAID","method":"INSTAPAY","reference":"IP-2611-48213","paidOn":"2026-11-14",""" +
                """"paidAt":"2026-11-14T11:00:00+02:00","departures":[{"id":"5e3a7c9d-1f4b-4d8c-0e2a-4b6c8d0e2f4a",""" +
                """"date":"2026-11-07","tripTitle":"Dawn boat on Lake Burullus"}]},""" +
                """{"id":"d2e3f4a5-b6c7-4d8e-9f0a-1b2c3d4e5f6a","amount":{"amount":2251,"amountPiastres":225050,"currency":"EGP"},""" +
                """"status":"VOID","method":"BANK","reference":"FT26103198765","paidOn":"2026-10-31",""" +
                """"paidAt":"2026-10-31T16:20:00+02:00","voidedAt":"2026-11-02T10:05:00+02:00",""" +
                """"departures":[{"id":"6f4b8d0e-2a5c-4e9d-1f3b-5c7d9e1f3a5b","date":"2026-10-24"}]}],""" +
                """"page":1,"size":20,"totalItems":22,"totalPages":2},"error":null}"""
        val MANIFEST_WITH_MONEY =
            MANIFEST.replace(
                ""","broadcast":""",
                ""","money":{"gross":$ZERO,"commission":{"amount":135,"amountPiastres":13500,"currency":"EGP"},""" +
                    """"refunds":$ZERO,"payouts":$ZERO,"net":{"amount":-135,"amountPiastres":-13500,"currency":"EGP"},""" +
                    """"hostShare":{"amount":-135,"amountPiastres":-13500,"currency":"EGP"}},"broadcast":""",
            )
    }
}
