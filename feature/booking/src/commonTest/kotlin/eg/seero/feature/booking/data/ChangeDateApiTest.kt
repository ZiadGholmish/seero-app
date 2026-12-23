package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.StoredBooking
import eg.seero.core.database.StoredList
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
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
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * `getMyBookingDateChangeOptions` and `changeMyBookingDate` (MR-M1) through the app's real client on a MockEngine: the
 * routes and the body, the options decoded (an unknown block kept as a string), the moved booking kept for the offline
 * ticket and the old boarding code forgotten, and a refusal keeping everything as it was. Payloads field for field from
 * openapi `BookingDateChangeOptions`, `Booking` and `ChangeBookingDateRequest` (the contract has no examples for them).
 */
class ChangeDateApiTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val kept = FakeBookingStore()
    private val codes = MemoryTicketCodes()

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
        return DefaultBookingRepository(BookingApiService(client), AuthSession(SignedIn), codes, kept)
    }

    private suspend fun keepOldCode() {
        codes.saveCode(
            StoredTicketCode(
                REF,
                "old-code",
                "2026-10-10T00:00:00+03:00",
                "2026-10-11T00:00:00+03:00",
                "\"v1\"",
                Instant.DISTANT_PAST,
                Duration.ZERO,
            ),
            codes.epoch(),
        )
    }

    @Test
    fun `reads the options - the dates as the picker shows them - each deadline by its date`() =
        runTest {
            val options = (repository(OPTIONS).dateChangeOptions(REF) as AppResult.Success).data

            val sent = requests.single()
            assertEquals(HttpMethod.Get, sent.method)
            assertEquals("/api/v1/me/bookings/$REF/change-date/options", sent.url.encodedPath)
            assertTrue(options.allowed)
            assertEquals(2, options.changesLeft)
            assertEquals(CURRENT, options.currentDepartureId)
            assertEquals(listOf(TARGET), options.dates.map { it.id })
            assertEquals(LocalDate(2026, 10, 17), options.dates.single().date)
            assertEquals(TARGET, options.freeCancellationUntilAfter.single().departureId)
        }

    @Test
    fun `options from an older server - no freeCancellation flag - read as having free cancellation`() =
        runTest {
            val options = (repository(OPTIONS).dateChangeOptions(REF) as AppResult.Success).data
            assertNull(options.freeCancellation)
            assertFalse(options.noFreeCancellation)
        }

    @Test
    fun `MS-B1b - options with freeCancellation false decode - every instant still there - read as no free cancellation`() =
        runTest {
            val options = (repository(OPTIONS_NO_FREE).dateChangeOptions(REF) as AppResult.Success).data
            assertEquals(false, options.freeCancellation)
            assertTrue(options.noFreeCancellation)
            assertEquals(PAID_AT, options.freeCancellationUntil)
            assertEquals(listOf(PAID_AT), options.freeCancellationUntilAfter.map { it.freeCancellationUntil })
        }

    @Test
    fun `a block this build does not know still decodes - read as cannot move`() =
        runTest {
            val options = (repository(BLOCKED_LATER).dateChangeOptions(REF) as AppResult.Success).data
            assertEquals(false, options.allowed)
            assertEquals("A_BLOCK_FROM_LATER", options.reason)
            assertTrue(options.dates.isEmpty())
        }

    @Test
    fun `posts the date - decodes the moved booking - keeps it - and forgets the old code`() =
        runTest {
            keepOldCode()
            // My trips' upcoming list keeps the booking on its old date (MO-M1).
            kept.lists[UPCOMING] =
                StoredList(
                    rows = listOf(StoredBooking(REF, "CONFIRMED", LocalDate(2026, 10, 10), "burullus-dawn", OLD_ROW)),
                    etag = null,
                    fetchedAt = Instant.DISTANT_PAST,
                    totalItems = 1,
                    pages = 1,
                    language = "ar",
                )
            val result = repository(MOVED).changeDate(REF, TARGET, LocalDate(2026, 10, 17))

            val sent = requests.single()
            assertEquals(HttpMethod.Post, sent.method)
            assertEquals("/api/v1/me/bookings/$REF/change-date", sent.url.encodedPath)
            assertEquals("""{"departureId":"$TARGET","date":"2026-10-17"}""", (sent.body as TextContent).text)
            assertEquals(LocalDate(2026, 10, 17), (result as AppResult.Success).data.date)
            // MPC-B2: the departure it stands on now, the one moved to.
            assertEquals(TARGET, result.data.departureId)
            val stored = assertNotNull(kept.details[REF], "the offline ticket must show the new date")
            assertTrue(
                stored.booking.json
                    .toString()
                    .contains("2026-10-17"),
            )
            assertNull(codes.codes[REF], "the old code is refused at boarding: it must not show offline")
            // Review #3: the My trips row offline is the moved booking too, never the old date.
            val row =
                kept.lists
                    .getValue(UPCOMING)
                    .rows
                    .single()
            assertEquals(LocalDate(2026, 10, 17), row.lastDay)
            assertTrue(row.json.contains("2026-10-17"))
        }

    @Test
    fun `a refusal is CONFLICT with its reason - keeps nothing - and the old code stays`() =
        runTest {
            keepOldCode()
            val result = repository(STALE, HttpStatusCode.Conflict).changeDate(REF, TARGET, LocalDate(2026, 10, 17))

            val error = assertIs<AppError.Api>((result as AppResult.Failure).error)
            assertEquals(ApiErrorCodes.CONFLICT, error.code)
            assertEquals(ApiErrorReasons.STALE_VERSION, error.reason)
            assertTrue(kept.details.isEmpty())
            assertNotNull(codes.codes[REF], "nothing moved")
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
        const val UPCOMING = "upcoming"
        const val OLD_ROW = """{"ref":"$REF","date":"2026-10-10"}"""
        const val CURRENT = "0199c3a0-5eed-7000-8000-000000000001"
        const val TARGET = "0199c3a0-5eed-7000-8000-000000000002"

        val OPTIONS =
            """
            {"success":true,"data":{"allowed":true,"changesLeft":2,"currentDepartureId":"$CURRENT",
            "dates":[{"id":"$TARGET","date":"2026-10-17","dayLabel":"السبت 17 أكتوبر","departTime":"05:00","returnTime":"22:00",
            "seatsRemaining":6,"capacity":18,"soldOut":false,"bookable":true,"price":{"amount":450,"currency":"EGP"}}],
            "freeCancellationUntil":"2026-10-07T05:00:00+03:00",
            "freeCancellationUntilAfter":[{"departureId":"$TARGET","freeCancellationUntil":"2026-10-07T05:00:00+03:00"}]},
            "error":null}
            """.trimIndent()

        /** MS-B1b: sold with no free cancellation; each instant is the payment time, not a deadline. */
        const val PAID_AT = "2026-10-01T09:30:00+03:00"
        val OPTIONS_NO_FREE =
            """
            {"success":true,"data":{"allowed":true,"changesLeft":2,"currentDepartureId":"$CURRENT",
            "dates":[{"id":"$TARGET","date":"2026-10-17","dayLabel":"السبت 17 أكتوبر","departTime":"05:00","returnTime":"22:00",
            "seatsRemaining":6,"capacity":18,"soldOut":false,"bookable":true,"price":{"amount":450,"currency":"EGP"}}],
            "freeCancellationUntil":"$PAID_AT",
            "freeCancellationUntilAfter":[{"departureId":"$TARGET","freeCancellationUntil":"$PAID_AT"}],
            "freeCancellation":false},
            "error":null}
            """.trimIndent()

        val BLOCKED_LATER =
            """
            {"success":true,"data":{"allowed":false,"reason":"A_BLOCK_FROM_LATER","changesLeft":1,"currentDepartureId":"$CURRENT",
            "dates":[],"freeCancellationUntil":"2026-10-07T05:00:00+03:00","freeCancellationUntilAfter":[]},"error":null}
            """.trimIndent()

        /** openapi `Booking` on its new date, as `changeMyBookingDate` answers it (with `departureId` since MPC-B2). */
        val MOVED =
            """
            {"success":true,"data":{"ref":"BRL-7K4M2X9P","status":"CONFIRMED","serverNow":"2026-10-05T12:00:01+03:00",
            "trip":{"slug":"burullus-dawn","title":"الفجر على بحيرة البرلس"},
            "date":"2026-10-17","partySize":2,"total":{"amount":900,"currency":"EGP"},
            "departure":{"placeName":"موقف عبد المنعم رياض","city":"القاهرة","timeLocal":"05:00"},
            "departureId":"$TARGET","groupLink":"https://chat.whatsapp.com/NewDateGroup"},"error":null}
            """.trimIndent()

        const val STALE =
            """{"success":false,"data":null,"error":{"code":"CONFLICT","reason":"STALE_VERSION",""" +
                """"message":"The booking changed meanwhile."}}"""
    }
}
