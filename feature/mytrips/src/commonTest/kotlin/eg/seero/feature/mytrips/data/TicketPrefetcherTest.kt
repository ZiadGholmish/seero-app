package eg.seero.feature.mytrips.data

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.FakeSessionStore
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.feature.mytrips.model.MyBookingDto
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.errors.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * The boarding codes fetched ahead (MO-M2) on the real client and a MockEngine answering as openapi `getBookingTicket`:
 * which bookings are asked for, the tag sent back and a 304 kept, 409/404 dropping a code, a weak line or a rate limit
 * ending the pass, never more than two at once, and nothing kept for an account that left.
 */
class TicketPrefetcherTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val store = MemoryTicketCodes()
    private val sessionStore = FakeSessionStore(SIGNED_IN)
    private var inFlight = 0
    private var mostInFlight = 0

    /** The engine answers on its own threads: the in-flight count is kept under a lock. */
    private val counting = Mutex()

    private fun TestScope.prefetcher(
        clock: Clock = FixedClock(NOW),
        serverAhead: () -> Duration? = { null },
        answer: suspend MockRequestHandleScope.(ref: String) -> HttpResponseData = { ticket(it) },
    ): TicketPrefetcher {
        val engine =
            MockEngine { request ->
                counting.withLock {
                    requests += request
                    inFlight++
                    mostInFlight = maxOf(mostInFlight, inFlight)
                }
                try {
                    answer(
                        request.url.encodedPath
                            .removeSuffix("/ticket")
                            .substringAfterLast("/"),
                    )
                } finally {
                    counting.withLock { inFlight-- }
                }
            }
        val api = MyTripsApiService(apiHttpClient(engine, ApiConfig(TEST_BASE_URL, isDebug = false)) { "ar" })
        return TicketPrefetcher(api, AuthSession(sessionStore), store, scope = backgroundScope, clock = clock, serverAhead = serverAhead)
    }

    @Test
    fun `fetches the CONFIRMED bookings of the next 7 days and keeps each with its tag and clock`() =
        runTest {
            val bookings =
                listOf(
                    booking("BRL-WEEK", "2026-11-26"),
                    booking("BRL-SOON", "2026-11-21"),
                    booking("BRL-LATER", "2026-11-27"),
                    booking("BRL-HELD", "2026-11-20", status = "HELD"),
                )

            assertTrue(prefetcher().prefetch(bookings))

            // Both go out at once (two in parallel) on the engine's own threads, so they may arrive in either order (MO-M3:
            // this assertion was order-sensitive and flaked); which ones are asked for is what is checked here.
            assertEquals(
                setOf("BRL-SOON", "BRL-WEEK"),
                requests
                    .map {
                        it.url.encodedPath
                            .split("/")
                            .dropLast(1)
                            .last()
                    }.toSet(),
            )
            val kept = assertNotNull(store.codes["BRL-SOON"])
            assertEquals("W/\"t-BRL-SOON\"", kept.etag)
            assertEquals(Instant.parse("2026-11-19T10:01:00Z"), kept.checkedAt, "the answer's Date")
            assertEquals(1.minutes, kept.skew)
            assertNull(store.codes["BRL-LATER"], "eight days ahead: the next refresh will have it")
            assertNull(store.codes["BRL-HELD"], "not paid: no code")
        }

    /**
     * MO-M2's "soonest first" under the cap of 10 a pass (MO-M3 review #1), whatever order the requests arrive in: eleven
     * confirmed bookings in the week, listed out of order; the one departing last is the one left for the next pass.
     */
    @Test
    fun `more due than one pass takes - the soonest ten are fetched - the latest waits`() =
        runTest {
            val days = listOf("2026-11-24", "2026-11-19", "2026-11-26", "2026-11-21", "2026-11-18", "2026-11-25")
            val more = listOf("2026-11-22", "2026-11-19", "2026-11-23", "2026-11-25", "2026-11-20")
            val bookings =
                (days + more).mapIndexed { i, day -> booking(if (day == "2026-11-26") "BRL-LAST" else "BRL-$i", day) }

            assertTrue(prefetcher().prefetch(bookings))

            val asked =
                requests
                    .map {
                        it.url.encodedPath
                            .split("/")
                            .dropLast(1)
                            .last()
                    }.toSet()
            assertEquals(bookings.map { it.ref }.toSet() - "BRL-LAST", asked)
            assertNull(store.codes["BRL-LAST"], "the eleventh by day: the next pass has it")
        }

    @Test
    fun `a kept code is asked for with its tag - a 304 makes it current - a new tag replaces it`() =
        runTest {
            store.codes["BRL-A"] = kept("BRL-A")
            store.codes["BRL-B"] = kept("BRL-B", payload = "OLD")
            val prefetcher =
                prefetcher { ref ->
                    if (ref == "BRL-A") respondTicket("", HttpStatusCode.NotModified, "W/\"t-BRL-A\"") else ticket(ref)
                }

            prefetcher.prefetch(listOf(booking("BRL-A", "2026-11-21"), booking("BRL-B", "2026-11-22")))

            assertEquals(listOf("W/\"t-BRL-A\"", "W/\"t-BRL-B\""), requests.map { it.headers[HttpHeaders.IfNoneMatch] })
            assertEquals(listOf("BRL-A"), store.confirmed)
            assertEquals(Instant.parse("2026-11-19T10:01:00Z"), store.codes.getValue("BRL-A").checkedAt)
            assertEquals("AQEB-BRL-B", store.codes.getValue("BRL-B").qrPayload, "re-issued after a refund: the new code")
        }

    /** ML-M1: when a code was confirmed decides whether a move left it behind; the phone's own clock may be hours off. */
    @Test
    fun `an answer without a Date is dated by the server's clock as last known`() =
        runTest {
            store.codes["BRL-A"] = kept("BRL-A").copy(skew = 5.hours)

            prefetcher { respond("", HttpStatusCode.NotModified) }.prefetch(listOf(booking("BRL-A", "2026-11-21")), force = true)

            assertEquals(NOW + 5.hours, store.codes.getValue("BRL-A").checkedAt)
            assertEquals(5.hours, store.codes.getValue("BRL-A").skew)
        }

    @Test
    fun `a code kept without knowing the server's time - confirmed without a Date - is not dated by the phone`() =
        runTest {
            store.codes["BRL-A"] = kept("BRL-A").copy(skew = Duration.ZERO)
            val before = store.codes.getValue("BRL-A").checkedAt

            prefetcher { respond("", HttpStatusCode.NotModified) }.prefetch(listOf(booking("BRL-A", "2026-11-21")), force = true)

            assertEquals(listOf("BRL-A"), store.confirmed)
            assertEquals(before, store.codes.getValue("BRL-A").checkedAt)
        }

    /** ML-M3: a first code dated by a phone running fast would outlive the list that shows its booking moved. */
    @Test
    fun `a first code answered without a Date is dated by the clock the list told - else as long ago`() =
        runTest {
            val headers = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())
            val body =
                """{"success":true,"data":{"qrPayload":"AQEB","ref":"BRL-A","validFrom":"2026-11-21T00:00:00+02:00",""" +
                    """"validUntil":"2026-11-22T00:00:00+02:00"},"error":null}"""
            prefetcher { respond(body, HttpStatusCode.OK, headers) }.prefetch(listOf(booking("BRL-A", "2026-11-21")))
            assertEquals(
                0,
                store.codes
                    .getValue("BRL-A")
                    .checkedAt.epochSeconds,
                "never by the phone's own clock",
            )

            store.codes.clear()
            prefetcher(serverAhead = { (-5).hours }) { respond(body, HttpStatusCode.OK, headers) }
                .prefetch(listOf(booking("BRL-A", "2026-11-21")))

            assertEquals(NOW - 5.hours, store.codes.getValue("BRL-A").checkedAt)
            assertEquals((-5).hours, store.codes.getValue("BRL-A").skew)
        }

    @Test
    fun `409 and 404 drop the kept code - the others are still fetched`() =
        runTest {
            store.codes["BRL-GONE"] = kept("BRL-GONE")
            store.codes["BRL-NOTMINE"] = kept("BRL-NOTMINE")
            val prefetcher =
                prefetcher { ref ->
                    when (ref) {
                        "BRL-GONE" -> respondTicket(NOT_AVAILABLE, HttpStatusCode.Conflict)
                        "BRL-NOTMINE" -> respondTicket(NOT_FOUND, HttpStatusCode.NotFound)
                        else -> ticket(ref)
                    }
                }

            prefetcher.prefetch(
                listOf(booking("BRL-GONE", "2026-11-20"), booking("BRL-NOTMINE", "2026-11-21"), booking("BRL-OK", "2026-11-22")),
            )

            assertNull(store.codes["BRL-GONE"])
            assertNull(store.codes["BRL-NOTMINE"])
            assertNotNull(store.codes["BRL-OK"])
        }

    @Test
    fun `no signal ends the pass - no request after the first that failed`() =
        runTest {
            store.codes["BRL-1"] = kept("BRL-1")
            val prefetcher = prefetcher { throw IOException("no signal") }

            prefetcher.prefetch((1..6).map { booking("BRL-$it", "2026-11-2$it") })

            assertEquals(2, requests.size, "the first pair, then stop")
            assertNotNull(store.codes["BRL-1"], "a failed read keeps the code kept")
        }

    @Test
    fun `a rate limit ends the pass - and no pass runs until Retry-After has passed`() =
        runTest {
            var now = NOW
            val clock = MutableClock { now }
            val prefetcher = prefetcher(clock) { respondTicket(RATE_LIMITED, HttpStatusCode.TooManyRequests) }
            val bookings = (1..4).map { booking("BRL-$it", "2026-11-2$it") }

            prefetcher.prefetch(bookings)
            assertEquals(2, requests.size)

            now += 30.seconds
            assertFalse(prefetcher.prefetch(bookings), "30 s into a 60 s Retry-After")
            assertEquals(2, requests.size)

            now += 1.minutes
            assertTrue(prefetcher.prefetch(bookings))
            assertEquals(4, requests.size)
        }

    @Test
    fun `never more than two requests at once`() =
        runTest {
            val prefetcher =
                prefetcher { ref ->
                    delay(100)
                    ticket(ref)
                }

            prefetcher.prefetch((1..6).map { booking("BRL-$it", "2026-11-2$it") })

            assertEquals(6, requests.size)
            assertEquals(2, mostInFlight)
        }

    @Test
    fun `a code checked a moment ago is not asked for again - unless the traveller pulls to refresh`() =
        runTest {
            store.codes["BRL-A"] = kept("BRL-A", checkedAt = NOW - 5.minutes)
            val prefetcher = prefetcher()
            val bookings = listOf(booking("BRL-A", "2026-11-21"))

            prefetcher.prefetch(bookings)
            assertTrue(requests.isEmpty())

            prefetcher.prefetch(bookings, force = true)
            assertEquals(1, requests.size)
        }

    @Test
    fun `a pass asked for while one runs waits as the one pending pass - the latest bookings - and keeps a pull's force`() =
        runTest {
            store.codes["BRL-B"] = kept("BRL-B", checkedAt = NOW - 5.minutes)
            val gate = CompletableDeferred<Unit>()
            val prefetcher =
                prefetcher { ref ->
                    if (ref == "BRL-A") gate.await()
                    ticket(ref)
                }
            val first = launch { prefetcher.prefetch(listOf(booking("BRL-A", "2026-11-21"))) }
            runCurrent()

            assertFalse(prefetcher.prefetch(listOf(booking("BRL-C", "2026-11-22"))), "pending, not run now")
            assertFalse(prefetcher.prefetch(listOf(booking("BRL-B", "2026-11-22")), force = true), "a pull: replaces it")
            assertFalse(prefetcher.prefetch(listOf(booking("BRL-B", "2026-11-22"))), "a visit: replaces it, the pull's force kept")
            gate.complete(Unit)
            first.join()

            assertEquals(
                listOf("BRL-A", "BRL-B"),
                requests.map {
                    it.url.encodedPath
                        .split("/")
                        .dropLast(1)
                        .last()
                },
            )
            assertEquals("AQEB-BRL-B", store.codes.getValue("BRL-B").qrPayload, "checked a moment ago, asked again: forced")
        }

    @Test
    fun `after a sign-out the next account's pass runs once the last account's ends - and only its codes are kept`() =
        runTest {
            val gate = CompletableDeferred<Unit>()
            val prefetcher =
                prefetcher { ref ->
                    if (ref == "BRL-OLD") gate.await()
                    ticket(ref)
                }
            val last = launch { prefetcher.prefetch(listOf(booking("BRL-OLD", "2026-11-21"))) }
            runCurrent()

            // Signed out (the store's clear) and the next account signed in, its launch pass asked for.
            store.clear()
            assertFalse(prefetcher.prefetch(listOf(booking("BRL-NEW", "2026-11-21"))))
            gate.complete(Unit)
            last.join()

            assertNull(store.codes["BRL-OLD"], "the last account's answer is refused")
            assertNotNull(store.codes["BRL-NEW"], "the next account's pass was not lost")
        }

    @Test
    fun `signed out - nothing is asked for`() =
        runTest {
            sessionStore.session = null

            assertFalse(prefetcher().prefetch(listOf(booking("BRL-A", "2026-11-21"))))

            assertTrue(requests.isEmpty())
        }

    @Test
    fun `a code answered after a sign-out began is not kept for the next account`() =
        runTest {
            val prefetcher =
                prefetcher { ref ->
                    store.clear()
                    ticket(ref)
                }

            prefetcher.prefetch(listOf(booking("BRL-A", "2026-11-21")))

            assertNull(store.codes["BRL-A"])
        }

    private fun booking(
        ref: String,
        date: String,
        status: String = "CONFIRMED",
    ) = MyBookingDto(ref = ref, status = status, date = date, partySize = 2)

    private fun kept(
        ref: String,
        payload: String = "AQEB-$ref",
        checkedAt: Instant = Instant.parse("2026-11-18T08:00:00Z"),
    ) = StoredTicketCode(
        ref,
        payload,
        "2026-11-21T00:00:00+02:00",
        "2026-11-22T00:00:00+02:00",
        etag = "W/\"t-$ref\"",
        checkedAt = checkedAt,
        skew = Duration.ZERO,
    )

    private fun MockRequestHandleScope.ticket(ref: String) =
        respondTicket(
            """
            {"success":true,"data":{"qrPayload":"AQEB-$ref","ref":"$ref","validFrom":"2026-11-21T00:00:00+02:00",
            "validUntil":"2026-11-22T00:00:00+02:00"},"error":null}
            """.trimIndent(),
            HttpStatusCode.OK,
            "W/\"t-$ref\"",
        )

    private fun MockRequestHandleScope.respondTicket(
        body: String,
        status: HttpStatusCode,
        etag: String? = null,
    ): HttpResponseData {
        val headers =
            listOfNotNull(
                HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                HttpHeaders.Date to listOf(SERVER_DATE),
                etag?.let { HttpHeaders.ETag to listOf(it) },
            )
        return respond(body, status, headersOf(*headers.toTypedArray()))
    }

    private class FixedClock(
        private val now: Instant,
    ) : Clock {
        override fun now(): Instant = now
    }

    private class MutableClock(
        private val time: () -> Instant,
    ) : Clock {
        override fun now(): Instant = time()
    }

    private companion object {
        /** 12:00 in Cairo on 2026-11-19: the week ahead runs to the 26th. */
        val NOW: Instant = Instant.parse("2026-11-19T10:00:00Z")

        /** A minute after [NOW]: the server's clock runs ahead of the phone's. */
        const val SERVER_DATE = "Thu, 19 Nov 2026 10:01:00 GMT"

        val SIGNED_IN =
            StoredSession(AuthTokens("access", "2099-01-01T00:00:00Z", "refresh", "2099-01-01T00:00:00Z"), accountName = "Sara")

        const val NOT_AVAILABLE =
            """{"success":false,"data":null,"error":{"code":"CONFLICT","reason":"TICKET_NOT_AVAILABLE","message":"No code."}}"""
        const val NOT_FOUND = """{"success":false,"data":null,"error":{"code":"NOT_FOUND","message":"Booking not found"}}"""
        const val RATE_LIMITED =
            """{"success":false,"data":null,"error":{"code":"RATE_LIMITED","message":"Slow down","retryAfter":60}}"""
    }
}
