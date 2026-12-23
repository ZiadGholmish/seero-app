package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.MoneyDto
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The traveller's own cancel (M6-M1, openapi `getBookingCancellationQuote` and `cancelBooking`, M6-B10) through the app's
 * real client on a MockEngine, and what [DefaultBookingRepository] does with the boarding code kept on the phone.
 * The contract gives these routes no examples: the payloads are built field for field from its schemas.
 */
class CancelBookingApiTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val store = MemoryTicketCodes()
    private val kept = FakeBookingStore()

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
        return DefaultBookingRepository(BookingApiService(client), AuthSession(SignedIn), store, kept)
    }

    @Test
    fun `reads the quote - a GET with no phone - and decodes it`() =
        runTest {
            val result = repository(QUOTE).cancellationQuote(REF)

            val sent = requests.single()
            assertEquals(HttpMethod.Get, sent.method)
            assertEquals("/api/v1/bookings/$REF/cancellation-quote", sent.url.encodedPath)
            assertNull(sent.url.parameters["phone"], "the details prove ownership with the account's token")
            assertEquals(BookingFixtures.quote(), (result as AppResult.Success).data)
        }

    @Test
    fun `a quote from an older server - no freeCancellation flag - reads as having free cancellation`() =
        runTest {
            val quote = (repository(QUOTE).cancellationQuote(REF) as AppResult.Success).data

            assertNull(quote.freeCancellation)
            assertEquals(false, quote.noFreeCancellation)
        }

    @Test
    fun `MS-B1b - a quote with freeCancellation false decodes - the instant still required - read as no free cancellation`() =
        runTest {
            val quote = (repository(QUOTE_NO_FREE).cancellationQuote(REF) as AppResult.Success).data

            assertEquals(BookingFixtures.quote(tier = "NONE", suggested = 0, freeCancellation = false), quote)
            assertTrue(quote.noFreeCancellation)
        }

    @Test
    fun `MS-B1b - freeCancellation true reads as having free cancellation`() =
        runTest {
            val payload = QUOTE.replace("\"cancellable\":true", "\"cancellable\":true,\"freeCancellation\":true")
            val quote = (repository(payload).cancellationQuote(REF) as AppResult.Success).data

            assertEquals(true, quote.freeCancellation)
            assertEquals(false, quote.noFreeCancellation)
        }

    @Test
    fun `a quote saying no carries its reason`() =
        runTest {
            val result = repository(QUOTE_STARTED).cancellationQuote(REF)

            val quote = (result as AppResult.Success).data
            assertEquals(false, quote.cancellable)
            assertEquals(ApiErrorReasons.DEPARTURE_STARTED, quote.reason)
        }

    @Test
    fun `cancels with the Idempotency-Key and no body - decodes the cancelled booking - and forgets the kept code`() =
        runTest {
            store.codes[REF] = STORED

            val result = repository(CANCELLED).cancel(REF, KEY)

            val sent = requests.single()
            assertEquals(HttpMethod.Post, sent.method)
            assertEquals("/api/v1/bookings/$REF/cancel", sent.url.encodedPath)
            assertEquals(KEY, sent.headers["Idempotency-Key"])
            assertNull(sent.url.parameters["phone"], "a phone goes in the body, never the URL")
            assertTrue(sent.body is OutgoingContent.NoContent, "no phone to prove: no body")
            val booking = (result as AppResult.Success).data
            assertEquals("CANCELLED", booking.status)
            assertEquals(
                BookingFixtures.cancellation(refundStatus = "SUBMITTED"),
                booking.cancellation,
            )
            assertEquals(MoneyDto(900, "EGP"), booking.cancellation?.refund)
            assertNull(store.codes[REF], "the server stopped the code at once; the phone must not show it")
        }

    @Test
    fun `a refused cancel is the contract's code and reason - and keeps the code`() =
        runTest {
            store.codes[REF] = STORED

            val result = repository(REFUSED, HttpStatusCode.Conflict).cancel(REF, KEY)

            val error = assertIs<AppError.Api>((result as AppResult.Failure).error)
            assertEquals(ApiErrorCodes.CONFLICT, error.code)
            assertEquals(ApiErrorReasons.BOOKING_NOT_CANCELLABLE, error.reason)
            assertEquals(STORED, store.codes[REF], "nothing changed: the booking still has its ticket")
        }

    @Test
    fun `a staff refund paid back by hand reads with no expectedBy`() =
        runTest {
            val result = repository(CANCELLED_BY_STAFF).cancel(REF, KEY)

            val cancellation = (result as AppResult.Success).data.cancellation
            assertEquals(BookingFixtures.cancellation(refundStatus = "REQUESTED", expectedBy = null, initiator = "STAFF"), cancellation)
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
        const val KEY = "0b7d3e8a-4c1f-4e2a-9d5b-6f8e7a9c0d1e"

        val STORED =
            StoredTicketCode(
                ref = REF,
                qrPayload = BookingFixtures.QR_PAYLOAD,
                validFrom = "2026-11-21T00:00:00+02:00",
                validUntil = "2026-11-22T00:00:00+02:00",
                etag = "W/\"t\"",
                checkedAt = Instant.parse("2026-11-19T10:00:00Z"),
                skew = Duration.ZERO,
            )

        /** openapi `BookingCancellationQuote`: a paid booking, all back until 72 h before it leaves. */
        val QUOTE =
            """
            {"success":true,"data":{"ref":"BRL-7K4M2X9P","status":"CONFIRMED","tier":"FULL",
            "paid":{"amount":900,"currency":"EGP"},"suggestedRefund":{"amount":900,"currency":"EGP"},
            "fullRefundUntil":"2026-10-07T05:00:00+03:00","cancellable":true},"error":null}
            """.trimIndent()

        /** MS-B1b: sold with no free cancellation (a 0-day window); `fullRefundUntil` is the payment time, already past. */
        val QUOTE_NO_FREE =
            """
            {"success":true,"data":{"ref":"BRL-7K4M2X9P","status":"CONFIRMED","tier":"NONE",
            "paid":{"amount":900,"currency":"EGP"},"suggestedRefund":{"amount":0,"currency":"EGP"},
            "fullRefundUntil":"2026-10-01T09:30:00+03:00","cancellable":true,"freeCancellation":false},"error":null}
            """.trimIndent()

        val QUOTE_STARTED =
            """
            {"success":true,"data":{"ref":"BRL-7K4M2X9P","status":"CONFIRMED","tier":"NONE",
            "paid":{"amount":900,"currency":"EGP"},"suggestedRefund":{"amount":0,"currency":"EGP"},
            "fullRefundUntil":"2026-10-07T05:00:00+03:00","cancellable":false,"reason":"DEPARTURE_STARTED"},"error":null}
            """.trimIndent()

        /** openapi `Booking` with `cancellation`: cancelled by its traveller, a card refund the provider took. */
        val CANCELLED =
            """
            {"success":true,"data":{"ref":"BRL-7K4M2X9P","status":"CANCELLED","serverNow":"2026-10-05T12:00:01+03:00",
            "date":"2026-10-10","partySize":2,"total":{"amount":900,"currency":"EGP"},"paid":{"amount":900,"currency":"EGP"},
            "method":"card","cancellation":{"cancelledAt":"2026-10-05T12:00:00+03:00","initiator":"CUSTOMER",
            "refund":{"amount":900,"currency":"EGP"},"refundStatus":"SUBMITTED","expectedBy":"2026-10-15T00:00:00+03:00"}},
            "error":null}
            """.trimIndent()

        /** Staff cancelled a Vodafone Cash booking: they pay it back by hand, so no date yet. */
        val CANCELLED_BY_STAFF =
            """
            {"success":true,"data":{"ref":"BRL-7K4M2X9P","status":"CANCELLED","serverNow":"2026-10-05T12:00:01+03:00",
            "date":"2026-10-10","partySize":2,"total":{"amount":900,"currency":"EGP"},"paid":{"amount":900,"currency":"EGP"},
            "method":"vodafone_cash","cancellation":{"cancelledAt":"2026-10-05T12:00:00+03:00","initiator":"STAFF",
            "refund":{"amount":900,"currency":"EGP"},"refundStatus":"REQUESTED"}},"error":null}
            """.trimIndent()

        const val REFUSED =
            """{"success":false,"data":null,"error":{"code":"CONFLICT","reason":"BOOKING_NOT_CANCELLABLE",""" +
                """"message":"This booking can't be cancelled."}}"""
    }
}
