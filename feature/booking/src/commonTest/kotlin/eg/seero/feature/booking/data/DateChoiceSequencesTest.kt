package eg.seero.feature.booking.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.feature.booking.model.BookingDateChoiceDto
import eg.seero.feature.booking.presentation.DateChoicePage
import eg.seero.feature.booking.presentation.outdatesCode
import eg.seero.feature.booking.presentation.pageWith
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.toHttpDate
import io.ktor.util.date.GMTDate
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * ML-M1 review round 2: whole sequences through the real repository against a small server that moves the booking, dates its
 * answers by its own clock and tags each code. Each runs with the phone's clock right and hours off either way. After each,
 * a code the server would refuse must be judged out of date, and one it would board must not.
 */
class DateChoiceSequencesTest {
    /** The server: [now] is its clock, [bus] and [day] where the booking is, [at] when the choice was answered. */
    private class Server {
        var now: Instant = Instant.parse("2026-10-01T09:00:00Z")
        var bus = "bus-1"
        var day = "2026-10-10"
        var at: Instant? = null
        var toBus = ""
        var toDay = ""
        var bookingDown = false
        var dated = true

        fun move(
            bus: String,
            day: String,
        ) {
            this.bus = bus
            this.day = day
        }

        /** The move that answers the choice about bus 1 of 10 Oct. */
        fun answer(
            bus: String,
            day: String,
        ) {
            move(bus, day)
            at = now
            toBus = bus
            toDay = day
        }
    }

    private class Phone(
        val server: Server,
        val offset: Duration,
    ) {
        val codes = MemoryTicketCodes()
        private val engine =
            MockEngine { request ->
                val path = request.url.encodedPath
                val tag = "\"${server.bus}-${server.day}\""
                val headers =
                    listOfNotNull(
                        HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                        HttpHeaders.Date.takeIf { server.dated }?.let {
                            it to listOf(GMTDate(server.now.toEpochMilliseconds()).toHttpDate())
                        },
                        HttpHeaders.ETag.takeIf { path.endsWith("/ticket") }?.let { it to listOf(tag) },
                    ).toTypedArray()
                when {
                    path.endsWith("/date-choice") -> respond(choice(), HttpStatusCode.OK, headersOf(*headers))
                    path.endsWith("/ticket") && request.headers[HttpHeaders.IfNoneMatch] == tag ->
                        respond("", HttpStatusCode.NotModified, headersOf(*headers))
                    path.endsWith("/ticket") -> respond(ticket(), HttpStatusCode.OK, headersOf(*headers))
                    server.bookingDown -> respondError(HttpStatusCode.ServiceUnavailable)
                    else -> respond(booking(), HttpStatusCode.OK, headersOf(*headers))
                }
            }
        val repository =
            DefaultBookingRepository(
                BookingApiService(apiHttpClient(engine, ApiConfig("http://localhost/api/v1/", isDebug = false)) { "ar" }),
                AuthSession(SignedIn),
                codes,
                FakeBookingStore(),
                clock =
                    object : Clock {
                        override fun now(): Instant = server.now + offset
                    },
            )

        private fun ticket() =
            """{"success":true,"data":{"qrPayload":"${server.bus}","ref":"$REF","validFrom":"${server.day}T00:00:00+03:00",""" +
                """"validUntil":"${server.day}T23:59:59+03:00"},"error":null}"""

        private fun booking() =
            """{"success":true,"data":{"ref":"$REF","status":"CONFIRMED","serverNow":"${server.now}","departureId":"${server.bus}",""" +
                """"date":"${server.day}","partySize":2,"total":{"amount":900,"currency":"EGP"}},"error":null}"""

        private fun choice() =
            """{"success":true,"data":{"ref":"$REF","departureId":"bus-1","date":"2026-10-10","state":"ANSWERED",""" +
                """"answerBy":"2026-10-06T18:00:00+03:00","answer":{"kind":"MOVED","by":"STAFF","at":"${server.at}",""" +
                """"toDepartureId":"${server.toBus}","toDate":"${server.toDay}"}},"error":null}"""

        suspend fun openDetails() {
            repository.bookingByRef(REF)
            repository.ticket(REF)
        }

        suspend fun readChoice(): BookingDateChoiceDto = assertIs<AppResult.Success<BookingDateChoiceDto>>(repository.dateChoice(REF)).data

        suspend fun outdated(): Boolean = readChoice().outdatesCode(repository.keptCode(REF))

        suspend fun page(): DateChoicePage = readChoice().pageWith(repository.keptBooking(REF))
    }

    private fun sequence(run: suspend Phone.(Server) -> Unit) =
        runTest {
            listOf(Duration.ZERO, 5.hours, (-5).hours).forEach { offset ->
                val server = Server()
                Phone(server, offset).run(server)
            }
        }

    @Test
    fun `moved by staff to another bus of the day - the old code goes - the one fetched since stays`() =
        sequence { server ->
            openDetails()
            server.now += 10.minutes
            server.answer("bus-2", "2026-10-10")
            server.now += 10.minutes
            assertTrue(outdated())

            // As My trips does: the code alone, with the details still on bus 1.
            repository.ticket(REF)
            assertEquals("bus-2", codes.codes[REF]?.qrPayload)
            assertFalse(outdated())
        }

    @Test
    fun `answered on another phone - seen here days later - and moved a second time since`() =
        sequence { server ->
            openDetails()
            server.now += 10.minutes
            server.answer("bus-17", "2026-10-17")
            server.now += 48.hours
            server.bookingDown = true
            assertTrue(outdated())
            assertEquals(DateChoicePage.Moved(LocalDate(2026, 10, 17), byStaff = true), page())

            server.bookingDown = false
            openDetails()
            assertFalse(outdated())
            server.now += 1.hours
            server.move("bus-31", "2026-10-31")
            openDetails()
            server.bookingDown = true
            assertFalse(outdated())
            assertEquals(DateChoicePage.Moved(LocalDate(2026, 10, 31)), page())
        }

    @Test
    fun `the phone two moves behind - its code goes - and its date is not named`() =
        sequence { server ->
            server.move("bus-0", "2026-10-03")
            openDetails()
            server.now += 1.hours
            server.move("bus-1", "2026-10-10")
            server.now += 1.hours
            server.answer("bus-17", "2026-10-17")
            server.now += 1.minutes
            server.bookingDown = true
            assertTrue(outdated())
            assertEquals(DateChoicePage.Moved(LocalDate(2026, 10, 17), byStaff = true), page())
        }

    @Test
    fun `the old code confirmed again right before the move still goes`() =
        sequence { server ->
            openDetails()
            server.now += 3.hours
            repository.ticket(REF)
            assertEquals(1, codes.confirmed.size, "a 304")
            server.now += 2.minutes
            server.answer("bus-2", "2026-10-10")
            assertTrue(outdated())
        }

    @Test
    fun `the new code read in the answer's own second stays - an old one of the same day is replaced by the next read`() =
        sequence { server ->
            server.now += 200.milliseconds
            openDetails()
            server.now += 300.milliseconds
            server.answer("bus-2", "2026-10-10")
            server.now += 200.milliseconds
            assertFalse(outdated(), "it may be the new one")
            repository.ticket(REF)
            assertEquals("bus-2", codes.codes[REF]?.qrPayload)
            assertFalse(outdated())
        }

    /** The phone's clock alone would be hours off: the server's is taken from the last answer that had one. */
    @Test
    fun `a code answered without a Date is dated by the server's clock as last known`() =
        sequence { server ->
            openDetails()
            server.now += 10.minutes
            server.answer("bus-2", "2026-10-10")
            server.dated = false
            server.now += 10.minutes
            assertTrue(outdated())
            repository.ticket(REF)
            assertFalse(outdated())
            assertEquals(server.now.epochSeconds, codes.codes[REF]?.checkedAt?.epochSeconds)
        }

    @Test
    fun `signed out no kept code is told`() =
        runTest {
            val phone = Phone(Server(), Duration.ZERO)
            phone.openDetails()
            val client = apiHttpClient(MockEngine { respondError(HttpStatusCode.NotFound) }, ApiConfig("http://localhost/", false)) { "ar" }
            val signedOut = DefaultBookingRepository(BookingApiService(client), AuthSession(SignedOut), phone.codes, FakeBookingStore())
            assertNull(signedOut.keptCode(REF))
        }

    private object SignedIn : SessionStore {
        override suspend fun read(): StoredSession =
            StoredSession(AuthTokens("access", "2099-01-01T00:00:00Z", "refresh", "2099-01-01T00:00:00Z"))

        override suspend fun write(session: StoredSession?) = Unit
    }

    private object SignedOut : SessionStore {
        override suspend fun read(): StoredSession? = null

        override suspend fun write(session: StoredSession?) = Unit
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
    }
}
