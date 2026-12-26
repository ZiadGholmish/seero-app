package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.feature.booking.model.AnswerDateChoiceRequest
import eg.seero.feature.booking.presentation.DateChoicePage
import eg.seero.feature.booking.presentation.page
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * `getMyBookingDateChoice` and `answerMyBookingDateChoice` (ML-M1) through the app's real client on a MockEngine: routes,
 * bodies, the choice decoded with values this build does not know, and the booking answered kept for the offline ticket
 * with the old code forgotten. Payloads field for field from openapi (which has no examples for them).
 */
class DateChoiceApiTest {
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
        val client = apiHttpClient(engine, ApiConfig("http://localhost/api/v1/", isDebug = false)) { "ar" }
        return DefaultBookingRepository(BookingApiService(client), AuthSession(SignedIn), codes, kept)
    }

    private suspend fun keepOldCode() =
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

    @Test
    fun `reads an open choice - until when - where to - what comes back`() =
        runTest {
            val choice = (repository(OPEN).dateChoice(REF) as AppResult.Success).data

            assertEquals(HttpMethod.Get, requests.single().method)
            assertEquals("/api/v1/me/bookings/$REF/date-choice", requests.single().url.encodedPath)
            assertIs<DateChoicePage.Open>(choice.page())
            assertEquals("2026-10-06T18:00:00+03:00", choice.answerBy)
            assertEquals(listOf(TARGET), choice.move?.dates?.map { it.id })
            assertNull(choice.move?.changesLeft, "not counted")
            assertEquals(900, choice.refund?.amount)
        }

    @Test
    fun `a state - an answer and a person from a later server decode - and read as unknown`() =
        runTest {
            val state = (repository(choice("PAUSED")).dateChoice(REF) as AppResult.Success).data
            assertEquals(DateChoicePage.Unknown, state.page())
            val kind = """"answer":{"kind":"SWAPPED","by":"ROBOT","at":"2026-10-05T12:00:00+03:00"}"""
            val answer = (repository(choice("ANSWERED", kind)).dateChoice(REF) as AppResult.Success).data
            assertEquals(DateChoicePage.Unknown, answer.page())
            val by = """"answer":{"kind":"MOVED","by":"ROBOT","at":"2026-10-05T12:00:00+03:00","toDate":"2026-10-17"}"""
            val moved = (repository(choice("ANSWERED", by)).dateChoice(REF) as AppResult.Success).data
            assertEquals(DateChoicePage.Moved(LocalDate(2026, 10, 17), byStaff = false), moved.page())
        }

    @Test
    fun `a move names the date asked about and the new one - its answer is kept - the old code goes - no key is sent`() =
        runTest {
            keepOldCode()
            val request = AnswerDateChoiceRequest(CURRENT, AnswerDateChoiceRequest.MOVE, TARGET, LocalDate(2026, 10, 17))
            val result = repository(booking("CONFIRMED", "2026-10-17")).answerDateChoice(REF, request)

            val sent = requests.single()
            assertEquals(HttpMethod.Post, sent.method)
            assertEquals("/api/v1/me/bookings/$REF/date-choice", sent.url.encodedPath)
            assertEquals(
                """{"departureId":"$CURRENT","answer":"MOVE","toDepartureId":"$TARGET","toDate":"2026-10-17"}""",
                (sent.body as TextContent).text,
            )
            assertNull(sent.headers["Idempotency-Key"])
            assertEquals(LocalDate(2026, 10, 17), (result as AppResult.Success).data.date)
            assertTrue(
                assertNotNull(kept.details[REF])
                    .booking.json
                    .toString()
                    .contains("2026-10-17"),
            )
            assertNull(codes.codes[REF])
        }

    @Test
    fun `a cancel names only the date asked about - and forgets the code`() =
        runTest {
            keepOldCode()
            repository(
                booking("CANCELLED", "2026-10-10"),
            ).answerDateChoice(REF, AnswerDateChoiceRequest(CURRENT, AnswerDateChoiceRequest.CANCEL))

            assertEquals("""{"departureId":"$CURRENT","answer":"CANCEL"}""", (requests.single().body as TextContent).text)
            assertNull(codes.codes[REF])
            assertNotNull(kept.details[REF])
        }

    @Test
    fun `a refusal keeps its reason - and the kept code`() =
        runTest {
            keepOldCode()
            val body =
                """{"success":false,"data":null,"error":{"code":"CONFLICT","reason":"LOW_BOOKINGS_ALREADY_ANSWERED","message":"x"}}"""
            val result =
                repository(body, HttpStatusCode.Conflict)
                    .answerDateChoice(REF, AnswerDateChoiceRequest(CURRENT, AnswerDateChoiceRequest.CANCEL))

            assertEquals(ApiErrorReasons.LOW_BOOKINGS_ALREADY_ANSWERED, assertIs<AppError.Api>((result as AppResult.Failure).error).reason)
            assertNotNull(codes.codes[REF])
        }

    @Test
    fun `a booking says its answer is awaited - and one without a choice reads as before`() =
        runTest {
            val open = """"dateChoice":{"departureId":"$CURRENT","answerBy":"2026-10-06T18:00:00+03:00"},"""
            val asked = (repository(booking("CONFIRMED", "2026-10-10", open)).bookingByRef(REF) as AppResult.Success).data
            assertEquals("2026-10-06T18:00:00+03:00", asked.dateChoice?.answerBy)
            assertNull((repository(booking("CONFIRMED", "2026-10-10")).bookingByRef(REF) as AppResult.Success).data.dateChoice)
        }

    private object SignedIn : SessionStore {
        override suspend fun read(): StoredSession =
            StoredSession(AuthTokens("access", "2099-01-01T00:00:00Z", "refresh", "2099-01-01T00:00:00Z"))

        override suspend fun write(session: StoredSession?) = Unit
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
        const val CURRENT = "0199c3a0-5eed-7000-8000-000000000001"
        const val TARGET = "0199c3a0-5eed-7000-8000-000000000002"

        val OPEN =
            """
            {"success":true,"data":{"ref":"$REF","departureId":"$CURRENT","date":"2026-10-10","state":"OPEN",
            "answerBy":"2026-10-06T18:00:00+03:00","refund":{"amount":900,"currency":"EGP"},
            "move":{"allowed":true,"currentDepartureId":"$CURRENT",
            "dates":[{"id":"$TARGET","date":"2026-10-17","departTime":"05:00","returnTime":"22:00",
            "seatsRemaining":6,"capacity":18,"soldOut":false,"bookable":true,"price":{"amount":450,"currency":"EGP"}}],
            "freeCancellationUntil":"2026-10-07T05:00:00+03:00",
            "freeCancellationUntilAfter":[{"departureId":"$TARGET","freeCancellationUntil":"2026-10-07T05:00:00+03:00"}]}},
            "error":null}
            """.trimIndent()

        fun choice(
            state: String,
            answer: String? = null,
        ) = """{"success":true,"data":{"ref":"$REF","departureId":"$CURRENT","date":"2026-10-10","state":"$state",""" +
            """"answerBy":"2026-10-06T18:00:00+03:00"${answer?.let { ",$it" }.orEmpty()}},"error":null}"""

        fun booking(
            status: String,
            date: String,
            extra: String = "",
        ) = """{"success":true,"data":{"ref":"$REF","status":"$status","serverNow":"2026-10-05T12:00:01+03:00",$extra""" +
            """"date":"$date","partySize":2,"total":{"amount":900,"currency":"EGP"}},"error":null}"""
    }
}
