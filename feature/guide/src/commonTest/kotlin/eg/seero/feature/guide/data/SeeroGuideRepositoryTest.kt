package eg.seero.feature.guide.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.DeviceIdSource
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.feature.guide.model.GuideApplicationDto
import eg.seero.feature.guide.model.GuideApplicationRequest
import eg.seero.feature.guide.model.GuideAssignmentDto
import eg.seero.feature.guide.model.GuideEarningsDto
import eg.seero.feature.guide.model.GuideIdCheckDto
import eg.seero.feature.guide.model.GuidePayoutDto
import eg.seero.feature.guide.model.GuidePayoutRequest
import eg.seero.feature.guide.model.GuideProfileDto
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Seero guides' routes (MGP-B1, MGP-B2) through the app's real client on a MockEngine, payloads built from the contract's
 * schemas (`GuideApplication`, `GuidePayout`, `GuideEarnings`; openapi has no examples for them): the paths and methods,
 * the bodies, NOT_FOUND read as "none yet", and the new fields on the profile and an assignment.
 */
class SeeroGuideRepositoryTest {
    private class MemoryStore : SessionStore {
        var session: StoredSession? = null

        override suspend fun read() = session

        override suspend fun write(session: StoredSession?) {
            this.session = session
        }
    }

    private val requests = mutableListOf<HttpRequestData>()
    private val bodies = mutableListOf<String>()

    private suspend fun setUp(answer: suspend (HttpRequestData) -> Pair<HttpStatusCode, String>): GuideApiService {
        val session = AuthSession(MemoryStore())
        session.signedIn(TOKENS, accountName = "Menna Hassan", profileComplete = true, providers = listOf("google"))
        val client =
            apiHttpClient(
                engine =
                    MockEngine { request ->
                        requests += request
                        bodies += request.body.toByteArray().decodeToString()
                        val (status, body) = answer(request)
                        respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
                    },
                config = ApiConfig(baseUrl = TEST_BASE_URL, isDebug = false),
                languageTagProvider = { "ar" },
                session = session,
                deviceIds = DeviceIdSource { "device" },
            )
        return GuideApiService(client)
    }

    private suspend fun repository(answer: suspend (HttpRequestData) -> Pair<HttpStatusCode, String>): DefaultSeeroGuideRepository {
        val api = setUp(answer)
        return DefaultSeeroGuideRepository(api, AuthSession(MemoryStore()))
    }

    private val HttpRequestData.call get() = "${method.value} ${url.encodedPath.removePrefix("/api/v1/")}"

    @Test
    fun `the application - read - and sent with its payout`() =
        runTest {
            val repository = repository { HttpStatusCode.OK to APPLICATION }

            val read = assertIs<AppResult.Success<GuideApplicationDto?>>(repository.application()).data
            repository.submitApplication(
                GuideApplicationRequest(6, "Fayoum day trips", listOf("Fayoum"), GuidePayoutRequest("IBAN", "Menna Hassan", SAMPLE_IBAN)),
            )

            assertEquals("REJECTED", read?.status)
            assertEquals("Add a photo of your licence.", read?.rejectReason)
            assertEquals("•••• 0002", read?.payout?.hint)
            assertEquals(listOf("GET me/guide/application", "PUT me/guide/application"), requests.map { it.call })
            val body = Json.parseToJsonElement(bodies[1]).jsonObject
            assertEquals(6, body["experienceYears"]?.jsonPrimitive?.int)
            assertEquals(
                "Fayoum",
                body["regions"]
                    ?.jsonArray
                    ?.single()
                    ?.jsonPrimitive
                    ?.content,
            )
            assertEquals(
                SAMPLE_IBAN,
                body["payout"]
                    ?.jsonObject
                    ?.get("details")
                    ?.jsonPrimitive
                    ?.content,
            )
        }

    @Test
    fun `never applied and no payout details read as none`() =
        runTest {
            val repository = repository { HttpStatusCode.NotFound to error(ApiErrorCodes.NOT_FOUND) }

            assertNull(assertIs<AppResult.Success<GuideApplicationDto?>>(repository.application()).data)
            assertNull(assertIs<AppResult.Success<GuidePayoutDto?>>(repository.payoutDetails()).data)
        }

    @Test
    fun `payout details - read masked - set through the one route any guide may use`() =
        runTest {
            val repository = repository { HttpStatusCode.OK to PAYOUT }

            val read = assertIs<AppResult.Success<GuidePayoutDto?>>(repository.payoutDetails()).data
            repository.setPayoutDetails(GuidePayoutRequest("INSTAPAY", "Menna Hassan", "menna@instapay"))

            assertEquals(GuidePayoutDto("INSTAPAY", "Menna Hassan", "me••••@instapay"), read)
            assertEquals(listOf("GET me/guide/payout", "PUT me/guide/payout"), requests.map { it.call })
            assertEquals(
                "menna@instapay",
                Json
                    .parseToJsonElement(bodies[1])
                    .jsonObject["details"]
                    ?.jsonPrimitive
                    ?.content,
            )
        }

    @Test
    fun `earnings read as sent`() =
        runTest {
            val repository = repository { HttpStatusCode.OK to EARNINGS }

            val earnings = assertIs<AppResult.Success<GuideEarningsDto>>(repository.earnings()).data

            assertEquals("GET me/guide/earnings", requests.single().call)
            assertEquals(120000L, earnings.owed.amountPiastres)
            assertEquals("SEERO", earnings.fees.single().kind)
            assertEquals("VOID", earnings.payouts.single().status)
            assertEquals("BANK", earnings.payouts.single().method)
        }

    @Test
    fun `the profile's seeroStatus and an assignment's fee read`() =
        runTest {
            val json = Json { ignoreUnknownKeys = true }

            val profile = json.decodeFromString<GuideProfileDto>(PROFILE)
            val assignment = json.decodeFromString<GuideAssignmentDto>(ASSIGNMENT)
            val older = json.decodeFromString<GuideAssignmentDto>(ASSIGNMENT.replace(MGP_FIELDS, ""))

            assertEquals("APPROVED", profile.seeroStatus)
            assertEquals("SEERO", assignment.kind)
            assertEquals(120000L, assignment.fee?.amountPiastres)
            assertTrue(assignment.paidThroughSeero)
            assertNull(older.fee, "an older server sends none")
        }

    @Test
    fun `the ID check - read - three named JPEG parts sent in memory - never applied reads as none`() =
        runTest {
            val repository = repository { HttpStatusCode.OK to ID_CHECK }

            val read = assertIs<AppResult.Success<GuideIdCheckDto?>>(repository.idCheck()).data
            repository.submitIdCheck(byteArrayOf(1), byteArrayOf(2), byteArrayOf(3))

            assertEquals("REJECTED", read?.status)
            assertEquals("The back is blurred.", read?.rejectReason)
            assertEquals(listOf("GET me/guide/application/id-check", "PUT me/guide/application/id-check"), requests.map { it.call })
            val upload = requests[1]
            assertTrue(assertNotNull(upload.body.contentType).match(ContentType.MultiPart.FormData))
            // In memory, not streamed, as the guide's photo (core:network's inMemory).
            assertIs<OutgoingContent.ByteArrayContent>(upload.body)
            val parts = bodies[1].split("Content-Disposition:").drop(1)
            assertEquals(3, parts.size)
            listOf("front", "back", "selfie").zip(parts).forEach { (name, part) ->
                assertTrue("name=$name" in part, part)
                assertTrue("filename=\"$name.jpg\"" in part, part)
                assertTrue("Content-Type: image/jpeg" in part, part)
            }
        }

    @Test
    fun `an ID check before applying reads as none`() =
        runTest {
            val repository = repository { HttpStatusCode.NotFound to error(ApiErrorCodes.NOT_FOUND) }

            assertNull(assertIs<AppResult.Success<GuideIdCheckDto?>>(repository.idCheck()).data)
        }

    private fun error(code: String) = """{"success":false,"data":null,"error":{"code":"$code","message":"…"}}"""

    private companion object {
        val TOKENS = AuthTokens("at", "2099-10-13T10:15:00+03:00", "rt", "2099-11-12T10:00:00+03:00")

        const val MONEY_1200 = """{"amount":1200,"amountPiastres":120000,"currency":"EGP"}"""

        const val APPLICATION =
            """{"success":true,"data":{"status":"REJECTED","experienceYears":6,"experience":"Fayoum day trips",""" +
                """"regions":["Fayoum","Cairo"],"payout":{"method":"IBAN","holderName":"Menna Hassan","hint":"•••• 0002"},""" +
                """"submittedAt":"2026-12-12T10:00:00+02:00","reviewedAt":"2026-12-14T12:00:00+02:00",""" +
                """"rejectReason":"Add a photo of your licence."},"error":null}"""

        /** openapi `GuideIdCheckEnvelope` (the contract has no example). */
        const val ID_CHECK =
            """{"success":true,"data":{"status":"REJECTED","submittedAt":"2026-12-15T10:00:00+02:00",""" +
                """"decidedAt":"2026-12-16T12:00:00+02:00","rejectReason":"The back is blurred."},"error":null}"""

        const val PAYOUT =
            """{"success":true,"data":{"method":"INSTAPAY","holderName":"Menna Hassan","hint":"me••••@instapay"},"error":null}"""

        const val EARNINGS =
            """{"success":true,"data":{"earned":$MONEY_1200,"paid":{"amount":0,"amountPiastres":0,"currency":"EGP"},""" +
                """"owed":$MONEY_1200,"fees":[{"assignmentId":"a2","departureId":"d2","date":"2026-12-12","lastDay":"2026-12-13",""" +
                """"tripTitle":"Wadi El Rayan overnight","kind":"SEERO","amount":$MONEY_1200,"owed":$MONEY_1200,""" +
                """"chargedAt":"2026-12-13T23:00:00+02:00"}],"payouts":[{"id":"p1","amount":$MONEY_1200,"status":"VOID",""" +
                """"method":"BANK","reference":"FT-1","paidOn":"2026-12-08","paidAt":"2026-12-08T14:00:00+02:00",""" +
                """"voidedAt":"2026-12-09T09:00:00+02:00"}]},"error":null}"""

        const val PROFILE =
            """{"id":"g1","name":"Menna Hassan","phone":"01012345678","city":"Alexandria","languages":["ar"],""" +
                """"inviteCode":"K7Q2MX","unavailableDays":[],"createdAt":"2026-12-08T10:00:00Z","seeroStatus":"APPROVED"}"""

        const val MGP_FIELDS = ""","kind":"SEERO","fee":$MONEY_1200,"paidThroughSeero":true"""

        const val ASSIGNMENT =
            """{"id":"a1","status":"PENDING","departure":{"id":"d1","date":"2026-12-20","lastDay":"2026-12-21",""" +
                """"startsAt":"2026-12-20T05:00:00+02:00","endsAt":"2026-12-21T22:00:00+02:00","calledOff":false},""" +
                """"trip":{"slug":"rayan","title":"Wadi El Rayan"},"host":{"name":"Ashraf","phone":"+201001234567"},""" +
                """"assignedAt":"2026-12-10T10:00:00+02:00","withdrawUntil":"2026-12-19T05:00:00+02:00"$MGP_FIELDS}"""
    }
}
