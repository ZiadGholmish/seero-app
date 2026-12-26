package eg.seero.feature.mytrips.data

import androidx.paging.PagingSource
import eg.seero.core.catalog.data.TripCardCache
import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.FakeSessionStore
import eg.seero.core.testing.FakeWaitlistJoinsStore
import eg.seero.core.testing.TEST_BASE_URL
import eg.seero.feature.mytrips.data.MyTripsApiServiceTest.Companion.SIGNED_IN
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
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * My trips cache-then-network (MO-M1) on the real client: each page read is kept with its tag and the server's clock,
 * Upcoming's next read asks with the tag and a 304 answers the kept rows, an answer for an account that signed out
 * meanwhile is never kept, and with no signal Past's kept rows stand in, saying since when.
 */
class MyTripsRepositoryTest {
    private val requests = mutableListOf<HttpRequestData>()
    private val store = FakeBookingStore()
    private val sessionStore = FakeSessionStore(SIGNED_IN)

    private fun repository(answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        DefaultMyTripsRepository(
            MyTripsApiService(
                apiHttpClient(
                    engine =
                        MockEngine { request ->
                            requests += request
                            answer(request)
                        },
                    config = ApiConfig(baseUrl = TEST_BASE_URL, isDebug = false),
                    languageTagProvider = { "ar" },
                ),
            ),
            AuthSession(sessionStore),
            WaitlistMemory(FakeWaitlistJoinsStore()),
            TripCardCache(),
            store,
        )

    private fun MockRequestHandleScope.page(
        body: String = UPCOMING_PAGE,
        etag: String = TAG,
    ) = respond(
        body,
        HttpStatusCode.OK,
        headersOf(
            HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
            HttpHeaders.ETag to listOf(etag),
            HttpHeaders.Date to listOf(DATE),
        ),
    )

    @Test
    fun `a page read is kept whole - with its tag - the server's clock - and its trips' text`() =
        runTest {
            val result = repository { page() }.allBookings(BookingList.Upcoming)

            assertEquals(listOf("BRL-7K4M2X9P"), (result as AppResult.Success).data.map { it.ref })
            assertNull(requests.single().headers[HttpHeaders.IfNoneMatch], "nothing kept yet, nothing to match")
            val kept = assertNotNull(store.lists["upcoming"])
            assertEquals(TAG, kept.etag)
            assertEquals(Instant.parse("2026-11-19T10:42:07Z"), kept.fetchedAt)
            assertEquals("ar", kept.language)
            val row = kept.rows.single()
            assertTrue(row.json.contains("\"whereToStand\""), "the server's whole item, not only what My trips shows")
            assertEquals("الفجر على بحيرة البرلس", store.trips["burullus-dawn"]?.title)
        }

    @Test
    fun `the next Upcoming read sends the tag - a 304 answers the kept rows and makes them current`() =
        runTest {
            val first = repository { page() }
            first.allBookings(BookingList.Upcoming)
            assertFalse(first.upcomingUnchanged, "a 200: the list may have changed (MO-M2)")
            requests.clear()

            val second =
                repository {
                    respond("", HttpStatusCode.NotModified, headersOf(HttpHeaders.ETag to listOf(TAG), HttpHeaders.Date to listOf(LATER)))
                }
            val result = second.allBookings(BookingList.Upcoming)
            assertTrue(second.upcomingUnchanged, "a 304: nothing on the list moved")

            assertEquals(TAG, requests.single().headers[HttpHeaders.IfNoneMatch])
            assertEquals(listOf("BRL-7K4M2X9P"), (result as AppResult.Success).data.map { it.ref })
            assertEquals(Instant.parse("2026-11-19T11:00:00Z"), store.lists["upcoming"]?.fetchedAt)
        }

    @Test
    fun `a 304 for kept rows that no longer decode is asked again whole`() =
        runTest {
            repository { page() }.allBookings(BookingList.Upcoming)
            // A row kept by an older build that this one cannot read: the 304 would stand for part of a list.
            val kept = store.lists.getValue("upcoming")
            store.lists["upcoming"] = kept.copy(rows = kept.rows.map { it.copy(json = "{}") })
            var calls = 0
            val repository =
                repository {
                    calls++
                    if (calls == 1) respond("", HttpStatusCode.NotModified) else page()
                }
            requests.clear()

            val result = repository.allBookings(BookingList.Upcoming)

            assertEquals(listOf("BRL-7K4M2X9P"), (result as AppResult.Success).data.map { it.ref })
            assertEquals(TAG, requests.first().headers[HttpHeaders.IfNoneMatch])
            assertNull(requests.last().headers[HttpHeaders.IfNoneMatch], "asked again with no condition")
        }

    @Test
    fun `a long Upcoming is kept once read whole - a later page failing keeps the last complete list`() =
        runTest {
            repository { page() }.allBookings(BookingList.Upcoming)
            val complete = store.lists.getValue("upcoming")

            val failing =
                repository { request ->
                    if (request.url.parameters["page"] == "0") page(TWO_PAGES_FIRST) else throw IOException("signal lost")
                }
            assertIs<AppResult.Failure>(failing.allBookings(BookingList.Upcoming))
            assertEquals(complete, store.lists["upcoming"], "page 0 alone never replaces the list")

            val whole =
                repository { request ->
                    if (request.url.parameters["page"] == "0") page(TWO_PAGES_FIRST) else page(TWO_PAGES_SECOND)
                }
            assertIs<AppResult.Success<*>>(whole.allBookings(BookingList.Upcoming))
            assertEquals(listOf("BRL-P0", "BRL-P1"), store.lists["upcoming"]?.rows?.map { it.ref })
            assertEquals(listOf(2), store.multiPageSaves, "both pages in one save")
        }

    @Test
    fun `an Upcoming longer than the read cap is kept as far as the screen reads it`() =
        runTest {
            val repository =
                repository { request ->
                    val n = request.url.parameters["page"]!!.toInt()
                    val item = """{"ref":"BRL-C$n","status":"CONFIRMED","date":"2026-11-21","partySize":1}"""
                    page("""{"success":true,"data":{"items":[$item],"page":$n,"size":50,"totalItems":7,"totalPages":7}}""")
                }

            val result = repository.allBookings(BookingList.Upcoming)

            assertEquals(WHOLE_LIST_MAX_PAGES, (result as AppResult.Success).data.size)
            assertEquals((0 until WHOLE_LIST_MAX_PAGES).map { "BRL-C$it" }, store.lists["upcoming"]?.rows?.map { it.ref })
        }

    @Test
    fun `an answer that lands after a sign-out is not kept for the next account`() =
        runTest {
            val repository =
                repository {
                    // The account signs out while its list is on the way (the store is cleared on every sign-out).
                    store.clearAccount()
                    page()
                }

            val result = repository.allBookings(BookingList.Upcoming)

            assertIs<AppResult.Success<*>>(result, "the screen still gets its answer; the view model drops it on sign-out")
            assertTrue(store.lists.isEmpty())
            assertTrue(store.trips.isEmpty())
        }

    @Test
    fun `kept rows are the signed-in account's - none signed out - and a broken store fails nothing`() =
        runTest {
            repository { page() }.allBookings(BookingList.Upcoming)
            assertEquals(listOf("BRL-7K4M2X9P"), repository { page() }.kept(BookingList.Upcoming)?.items?.map { it.ref })

            sessionStore.session = null
            assertNull(repository { page() }.kept(BookingList.Upcoming))

            sessionStore.session = SIGNED_IN
            store.failing = true
            val result = repository { page() }.allBookings(BookingList.Upcoming)
            assertEquals(listOf("BRL-7K4M2X9P"), (result as AppResult.Success).data.map { it.ref })
            assertNull(repository { page() }.kept(BookingList.Upcoming))
        }

    @Test
    fun `with no signal Past's kept rows stand in for its first page - saying since when`() =
        runTest {
            repository { page(PAST_PAGE) }.bookings(BookingList.Past, page = 0)
            var heard: Pair<Long, Instant?>? = null
            val source =
                MyBookingsPagingSource(repository { throw IOException("no signal") }, BookingList.Past) { total, since ->
                    heard =
                        total to since
                }

            val loaded = source.load(PagingSource.LoadParams.Refresh(null, loadSize = 20, placeholdersEnabled = false))

            val page = assertIs<PagingSource.LoadResult.Page<Int, *>>(loaded)
            assertEquals(1, page.data.size)
            assertNull(page.nextKey, "the kept rows are all there is offline")
            assertEquals(1L to Instant.parse("2026-11-19T10:42:07Z"), heard)
        }

    @Test
    fun `a 426 refusing this build keeps Past's kept rows - as no signal does`() =
        runTest {
            repository { page(PAST_PAGE) }.bookings(BookingList.Past, page = 0)
            val source =
                MyBookingsPagingSource(
                    repository {
                        respond(
                            UPGRADE_REQUIRED,
                            HttpStatusCode.UpgradeRequired,
                            headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString()),
                        )
                    },
                    BookingList.Past,
                )

            val loaded = source.load(PagingSource.LoadParams.Refresh(null, loadSize = 20, placeholdersEnabled = false))

            // MU-B1: a refused revalidation is no new answer; the stored one stays (offline tickets while blocked).
            assertEquals(1, assertIs<PagingSource.LoadResult.Page<Int, *>>(loaded).data.size)
        }

    @Test
    fun `a server error on Past is an error - kept rows stand in for no signal only`() =
        runTest {
            repository { page(PAST_PAGE) }.bookings(BookingList.Past, page = 0)
            val source = MyBookingsPagingSource(repository { respond("", HttpStatusCode.ServiceUnavailable) }, BookingList.Past)

            val loaded = source.load(PagingSource.LoadParams.Refresh(null, loadSize = 20, placeholdersEnabled = false))

            assertIs<PagingSource.LoadResult.Error<Int, *>>(loaded)
        }

    @Test
    fun `an open question is read and kept - and now is the server's - ML-M1`() =
        runTest {
            val asked =
                UPCOMING_PAGE.replace(
                    """"partySize":2""",
                    """"partySize":2,"dateChoice":{"departureId":"d-1","answerBy":"2026-11-19T20:00:00+02:00","later":1}""",
                )
            val repository = repository { page(asked) }
            val rows = (repository.allBookings(BookingList.Upcoming) as AppResult.Success).data

            assertEquals("2026-11-19T20:00:00+02:00", rows.single().dateChoice?.answerBy)
            assertEquals(
                "2026-11-19T20:00:00+02:00",
                repository
                    .kept(BookingList.Upcoming)
                    ?.items
                    ?.single()
                    ?.dateChoice
                    ?.answerBy,
            )
            val ahead = repository.serverNow() - Instant.parse("2026-11-19T10:42:07Z")
            assertTrue(ahead.absoluteValue < 1.minutes, "the answer's Date, whatever the phone's clock says: $ahead")
        }

    /** ML-M3: the list's time decides whether it or a booking's details are believed, so never the phone's own clock's. */
    @Test
    fun `answers without a Date - the list is dated by its bookings - a 304 by the clock they told - else not anew`() =
        runTest {
            val body =
                headersOf(HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()), HttpHeaders.ETag to listOf(TAG))
            var unchanged = false
            val repository =
                repository {
                    if (unchanged) respond("", HttpStatusCode.NotModified) else respond(UPCOMING_PAGE, HttpStatusCode.OK, body)
                }
            val told = Instant.parse("2026-11-19T10:42:07Z")
            repository.allBookings(BookingList.Upcoming)
            assertEquals(told, store.lists["upcoming"]?.fetchedAt)

            unchanged = true
            repository.allBookings(BookingList.Upcoming)
            val since = assertNotNull(store.lists["upcoming"]).fetchedAt - told
            assertTrue(since.absoluteValue < 1.minutes, "$since")

            store.lists["upcoming"] = store.lists.getValue("upcoming").copy(fetchedAt = told)
            repository { respond("", HttpStatusCode.NotModified) }.allBookings(BookingList.Upcoming)
            assertEquals(told, store.lists["upcoming"]?.fetchedAt, "a new process knows no server time yet")
        }

    private companion object {
        const val TAG = "W/\"Xq3b6l0pV8m2c9Q1rT7kZw\""
        const val DATE = "Thu, 19 Nov 2026 10:42:07 GMT"

        // openapi components.responses.UpgradeRequired's example.
        const val UPGRADE_REQUIRED =
            """{"success":false,"data":null,"error":{"code":"UPGRADE_REQUIRED","message":"Update the app to continue.",""" +
                """"storeUrl":"https://play.google.com/store/apps/details?id=eg.seero.app"}}"""
        const val LATER = "Thu, 19 Nov 2026 11:00:00 GMT"

        /** openapi `listMyBookings` with one `Booking` as getBooking would carry it (meeting point, host). */
        const val UPCOMING_PAGE =
            """{"success":true,"data":{"items":[{"ref":"BRL-7K4M2X9P","status":"CONFIRMED","serverNow":"2026-11-19T12:42:07+02:00",""" +
                """"trip":{"slug":"burullus-dawn","title":"الفجر على بحيرة البرلس"},"date":"2026-11-21","dayLabel":"السبت 21 نوفمبر",""" +
                """"departure":{"name":"Ramses Hilton","timeLocal":"05:00","whereToStand":"Bus bay behind the hotel"},""" +
                """"partySize":2,"total":{"amount":900,"currency":"EGP"},"host":{"name":"Ashraf","phone":"+201001234567"}}],""" +
                """"page":0,"size":50,"totalItems":1,"totalPages":1}}"""

        const val TWO_PAGES_FIRST =
            """{"success":true,"data":{"items":[{"ref":"BRL-P0","status":"CONFIRMED","serverNow":"2026-11-19T12:42:07+02:00",""" +
                """"date":"2026-11-21","partySize":1}],"page":0,"size":50,"totalItems":2,"totalPages":2}}"""

        const val TWO_PAGES_SECOND =
            """{"success":true,"data":{"items":[{"ref":"BRL-P1","status":"CONFIRMED","serverNow":"2026-11-19T12:42:07+02:00",""" +
                """"date":"2026-11-28","partySize":1}],"page":1,"size":50,"totalItems":2,"totalPages":2}}"""

        const val PAST_PAGE =
            """{"success":true,"data":{"items":[{"ref":"BRL-2A4B6C8D","status":"COMPLETED","serverNow":"2026-11-19T12:42:07+02:00",""" +
                """"date":"2026-11-12","partySize":3}],"page":0,"size":20,"totalItems":1,"totalPages":1}}"""
    }
}
