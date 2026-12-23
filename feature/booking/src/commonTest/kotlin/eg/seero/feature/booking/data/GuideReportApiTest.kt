package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.feature.booking.model.GuideReportReason
import eg.seero.feature.booking.model.ReportBookingGuideRequest
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * "Report this guide" (MGV-M1) through the app's real client on a MockEngine: `listMyBookingGuides` and
 * `reportMyBookingGuide`, their paths, the body, and the refusals by code and reason. Payloads built field for field from
 * openapi `BookingGuide`, `ReportBookingGuideRequest` and `GuideReportReceipt` (the contract has no examples for them).
 */
class GuideReportApiTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun repository(
        body: String,
        status: HttpStatusCode = HttpStatusCode.OK,
    ): DefaultBookingRepository {
        val engine =
            MockEngine { request ->
                requests += request
                respond(body, status, headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()))
            }
        val client = apiHttpClient(engine, ApiConfig(BASE_URL, isDebug = false)) { "ar" }
        return DefaultBookingRepository(BookingApiService(client), AuthSession(SignedIn), MemoryTicketCodes(), FakeBookingStore())
    }

    @Test
    fun `reads the date's guides by name - with whether this account reported them`() =
        runTest {
            val result = repository(GUIDES).bookingGuides(REF)

            val sent = requests.single()
            assertEquals(HttpMethod.Get, sent.method)
            assertEquals("/api/v1/me/bookings/$REF/guides", sent.url.encodedPath)
            val guides = (result as AppResult.Success).data
            assertEquals(2, guides.size)
            val (first, second) = guides
            assertEquals("منة حسن", first.name)
            assertFalse(first.reported)
            assertTrue(second.reported)
            assertEquals(null, second.photo)
        }

    @Test
    fun `posts the guide - the reason and the note - and reads the receipt`() =
        runTest {
            val result =
                repository(RECEIPT, HttpStatusCode.Created)
                    .reportGuide(REF, ReportBookingGuideRequest(GUIDE, GuideReportReason.LATE, "Came an hour late."))

            val sent = requests.single()
            assertEquals(HttpMethod.Post, sent.method)
            assertEquals("/api/v1/me/bookings/$REF/guide-reports", sent.url.encodedPath)
            val body = Json.parseToJsonElement((sent.body as TextContent).text).jsonObject
            assertEquals(GUIDE, body["guideId"]?.jsonPrimitive?.content)
            assertEquals("LATE", body["reason"]?.jsonPrimitive?.content)
            assertEquals("Came an hour late.", body["note"]?.jsonPrimitive?.content)
            val receipt = (result as AppResult.Success).data
            assertEquals("OPEN", receipt.status)
            assertEquals(GUIDE, receipt.guideId)
        }

    @Test
    fun `an open report is CONFLICT with its reason`() =
        runTest {
            val result =
                repository(
                    OPEN,
                    HttpStatusCode.Conflict,
                ).reportGuide(REF, ReportBookingGuideRequest(GUIDE, GuideReportReason.OTHER))

            val error = assertIs<AppError.Api>((result as AppResult.Failure).error)
            assertEquals(ApiErrorCodes.CONFLICT, error.code)
            assertEquals(ApiErrorReasons.GUIDE_REPORT_OPEN, error.reason)
        }

    private object SignedIn : SessionStore {
        override suspend fun read(): StoredSession =
            StoredSession(
                tokens =
                    AuthTokens(
                        accessToken = "access",
                        accessTokenExpiresAt = "2099-01-01T00:00:00Z",
                        refreshToken = "refresh",
                        refreshTokenExpiresAt = "2099-01-01T00:00:00Z",
                    ),
            )

        override suspend fun write(session: StoredSession?) = Unit
    }

    private companion object {
        const val BASE_URL = "http://localhost/api/v1/"
        const val REF = "BRL-7K4M2X9P"
        const val GUIDE = "6a1f9c2e-3b4d-4e5f-8a9b-0c1d2e3f4a5b"

        /** openapi `BookingGuideListEnvelope`: one guide with a photo, one already reported (no photo). */
        val GUIDES =
            """
            {"success":true,"data":[
            {"id":"$GUIDE","name":"منة حسن","photo":{"url":"https://cdn.example/g/menna.jpg","width":400,"height":400},"reported":false},
            {"id":"7b2e0d3f-4c5e-4f6a-9b0c-1d2e3f4a5b6c","name":"عمر نبيل","reported":true}
            ],"error":null}
            """.trimIndent()

        /** openapi `GuideReportReceiptEnvelope`. */
        val RECEIPT =
            """
            {"success":true,"data":{"id":"9c3f1e4a-5d6f-4a7b-8c9d-0e1f2a3b4c5d","guideId":"$GUIDE","reason":"LATE",
            "status":"OPEN","createdAt":"2026-10-11T09:00:00Z"},"error":null}
            """.trimIndent()

        const val OPEN =
            """{"success":false,"data":null,"error":{"code":"CONFLICT","reason":"GUIDE_REPORT_OPEN",""" +
                """"message":"Your earlier report is still open."}}"""
    }
}
