package eg.seero.feature.booking.presentation

import eg.seero.core.common.auth.AuthTokens
import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.database.ListPage
import eg.seero.core.database.UPCOMING_LIST
import eg.seero.core.database.storedBookingOf
import eg.seero.core.network.ApiConfig
import eg.seero.core.network.apiHttpClient
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingApiService
import eg.seero.feature.booking.data.DefaultBookingRepository
import eg.seero.feature.booking.data.KeptOnPhone
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.toHttpDate
import io.ktor.util.date.GMTDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.LocalDate
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * ML-M3: the booking moved by staff or another phone, as the traveller's phone hears of it: My trips, the details, the code
 * and the choice, each read apart, late or failing, and the ticket then opened with no signal. The real view models and
 * repository on a small server; each sequence with the phone's clock right and hours off, with and without a `Date` header.
 * Whatever the order, a ticket never shows a code beside a day or bus it is not for ([Phone.ticket] checks every state).
 */
class MovedElsewhereTest {
    private class Server(
        val dated: Boolean,
    ) {
        var now: Instant = Instant.parse("2026-10-01T09:00:00Z")
        var bus = "bus-10"
        var day = "2026-10-10"
        var status = "CONFIRMED"

        /** Cairo's in October, by the server's rules. */
        var cairoOffset = "+03:00"
        var asked = false
        var answered: String? = null

        var offline = false
        var bookingDown = false
        var ticketDown = false

        /** The booking answers this much after the code. */
        var bookingTakes = Duration.ZERO
        var ticketTakes = Duration.ZERO

        fun move(day: Int) {
            bus = "bus-$day"
            this.day = "2026-10-$day"
            now += 1.minutes
        }

        fun json(): String =
            """{"ref":"$REF","status":"$status","serverNow":"$now","departureId":"$bus","date":"$day","partySize":2,""" +
                """"total":{"amount":900,"currency":"EGP"}""" +
                (if (asked) ""","dateChoice":{"departureId":"$bus","answerBy":"2026-10-06T18:00:00+03:00"}""" else "") + "}"
    }

    private class Phone(
        val test: TestScope,
        val server: Server,
        val offset: Duration,
    ) {
        val store = KeptOnPhone()

        private val engine =
            MockEngine(
                MockEngineConfig().apply {
                    dispatcher = StandardTestDispatcher(test.testScheduler)
                    addHandler { request ->
                        val path = request.url.encodedPath
                        val ticket = path.endsWith("/ticket")
                        val booking = path.endsWith("/$REF")
                        if (booking && !server.offline) delay(server.bookingTakes)
                        if (ticket && !server.offline) delay(server.ticketTakes)
                        if (server.offline) throw IOException("no signal")
                        val tag = "\"${server.bus}-${server.status}-${server.asked}-$ticket\""
                        val headers =
                            listOfNotNull(
                                HttpHeaders.ContentType to listOf(ContentType.Application.Json.toString()),
                                HttpHeaders.ETag to listOf(tag),
                                HttpHeaders.Date.takeIf { server.dated }?.let {
                                    it to listOf(GMTDate(server.now.toEpochMilliseconds()).toHttpDate())
                                },
                            ).toTypedArray()
                        when {
                            ticket && server.ticketDown -> respondError(HttpStatusCode.ServiceUnavailable)
                            booking && server.bookingDown -> respondError(HttpStatusCode.ServiceUnavailable)
                            (ticket || booking) && request.headers[HttpHeaders.IfNoneMatch] == tag ->
                                respond("", HttpStatusCode.NotModified, headersOf(*headers))
                            ticket -> respond(envelope(code()), HttpStatusCode.OK, headersOf(*headers))
                            booking -> respond(envelope(server.json()), HttpStatusCode.OK, headersOf(*headers))
                            path.endsWith("/date-choice") -> respond(envelope(choice()), HttpStatusCode.OK, headersOf(*headers))
                            else -> respondError(HttpStatusCode.NotFound)
                        }
                    }
                },
            )

        val repository =
            DefaultBookingRepository(
                BookingApiService(apiHttpClient(engine, ApiConfig("http://localhost/api/v1/", isDebug = false)) { "ar" }),
                AuthSession(SignedIn),
                store,
                store,
                clock =
                    object : Clock {
                        override fun now(): Instant = server.now + offset
                    },
            )

        private fun envelope(data: String) = """{"success":true,"data":$data,"error":null}"""

        private fun code() =
            """{"qrPayload":"${server.bus}","ref":"$REF","validFrom":"${server.day}T00:00:00${server.cairoOffset}",""" +
                """"validUntil":"${server.day}T23:59:59${server.cairoOffset}"}"""

        private fun choice() =
            """{"ref":"$REF","departureId":"bus-10","date":"2026-10-10","state":"ANSWERED",""" +
                """"answerBy":"2026-10-06T18:00:00+03:00",${server.answered}}"""

        /** My trips read again: Upcoming kept, and nothing else if [codeFails]. As [ListPage] arriving late when [read] before. */
        suspend fun syncMyTrips(codeFails: Boolean = false) {
            keepList(listPage())
            if (!codeFails) repository.ticket(REF)
            server.now += 5.seconds
        }

        fun listPage(): ListPage {
            val row = assertNotNull(storedBookingOf(Json.parseToJsonElement(server.json()).jsonObject))
            return ListPage(0, listOf(row), "\"list-${server.bus}\"", server.now, totalItems = 1, pages = 1, language = "ar")
        }

        suspend fun keepList(page: ListPage) {
            store.saveListPage(UPCOMING_LIST, page, emptyList(), store.epoch())
        }

        fun open() = BookingConfirmedViewModel(REF, repository).also { settle() }

        /** Long enough for every answer, short of a refresh of any clock. */
        fun settle() {
            test.testScheduler.advanceTimeBy(10.seconds)
            test.runCurrent()
        }

        /** What [vm] shows, checked to be true to itself. */
        fun ticket(vm: BookingConfirmedViewModel): Ticket {
            val state = vm.uiState.value
            val code = (state.boarding as? BoardingCode.Shown)?.code
            val booking = state.booking
            if (code != null && booking != null) {
                assertEquals(booking.departureId, code.qrPayload, "a code beside a booking it is not for (clock $offset)")
            }
            return Ticket(booking?.date?.day, code?.qrPayload)
        }

        /** The ticket opened afresh with no signal. */
        fun offlineTicket(): Ticket {
            val was = server.offline
            server.offline = true
            return ticket(open()).also { server.offline = was }
        }

        suspend fun openOnline(): Ticket = ticket(open()).also { server.now += 5.seconds }
    }

    /** The day of the booking shown and the bus of the code shown. */
    private data class Ticket(
        val day: Int?,
        val code: String?,
    )

    private fun sequence(run: suspend Phone.(Server) -> Unit) =
        runViewModelTest {
            for (dated in listOf(true, false)) {
                for (offset in listOf(Duration.ZERO, 5.hours, (-5).hours)) {
                    val server = Server(dated)
                    Phone(this, server, offset).run(server)
                }
            }
        }

    @Test
    fun `15 - staff move it to another day - My trips alone brings the new ticket offline`() =
        sequence { server ->
            openOnline()
            assertEquals(Ticket(10, "bus-10"), offlineTicket())

            server.move(17)
            assertEquals(Ticket(10, "bus-10"), offlineTicket(), "nobody could know")
            syncMyTrips()
            assertEquals(Ticket(17, "bus-17"), offlineTicket())

            server.move(24)
            syncMyTrips()
            assertEquals(Ticket(24, "bus-24"), offlineTicket(), "moved twice")

            server.move(17)
            syncMyTrips()
            assertEquals(Ticket(17, "bus-17"), offlineTicket(), "and back")
        }

    @Test
    fun `My trips knows of the move but not the code - the new day without a code - never the old one`() =
        sequence { server ->
            openOnline()
            server.move(17)
            syncMyTrips(codeFails = true)
            assertEquals(Ticket(17, null), offlineTicket())
            syncMyTrips()
            assertEquals(Ticket(17, "bus-17"), offlineTicket())
        }

    @Test
    fun `moved to another bus of the day - the old bus's code goes with the list that says so`() =
        sequence { server ->
            openOnline()
            server.bus = "bus-10b"
            server.now += 1.minutes
            syncMyTrips(codeFails = true)
            assertEquals(Ticket(10, null), offlineTicket())
            syncMyTrips()
            assertEquals(Ticket(10, "bus-10b"), offlineTicket())
        }

    /** Symptom 1. */
    @Test
    fun `the details are read and only the code fails - the code My trips fetched stays`() =
        sequence { server ->
            openOnline()
            server.move(17)
            syncMyTrips()
            server.ticketDown = true
            assertEquals(Ticket(17, null), openOnline(), "the server answered with an error: not passed off as no signal")
            assertEquals(Ticket(17, "bus-17"), offlineTicket())
        }

    /** Symptom 1, on a page opened before the move, where only the code of it is known. */
    @Test
    fun `a page open since before the move reads it - only the code fails - the code kept stays`() =
        sequence { server ->
            openOnline()
            val vm = open()
            server.move(17)
            repository.ticket(REF)
            server.now += 5.seconds
            server.ticketDown = true
            vm.refresh()
            settle()
            assertEquals(Ticket(17, null), ticket(vm))
            assertEquals(Ticket(17, "bus-17"), offlineTicket())
        }

    /** Symptom 2: a page whose traveller was asked drops a code the phone no longer keeps, so the new one has to be kept. */
    @Test
    fun `asked again on the new date - the new code stays on screen when the traveller comes back offline`() =
        sequence { server ->
            server.asked = true
            openOnline()
            server.move(17)
            server.bookingTakes = 2.seconds
            val vm = open()
            assertNotNull(vm.uiState.value.openChoice)
            assertEquals(Ticket(17, "bus-17"), ticket(vm))

            server.offline = true
            vm.refresh()
            settle()
            assertEquals(Ticket(17, "bus-17"), ticket(vm))
        }

    @Test
    fun `asked - back offline on a page from before the move - My trips has the new date and code since`() =
        sequence { server ->
            server.asked = true
            val vm = open()
            server.asked = false
            server.move(17)
            syncMyTrips()
            server.offline = true
            vm.refresh()
            settle()
            assertEquals(Ticket(17, "bus-17"), ticket(vm))
        }

    /** Symptom 3. */
    @Test
    fun `the choice page names the second move's date when only My trips knows of it`() =
        sequence { server ->
            openOnline()
            server.move(17)
            server.answered =
                """"answer":{"kind":"MOVED","by":"STAFF","at":"${server.now}","toDepartureId":"bus-17","toDate":"2026-10-17"}"""
            server.now += 1.minutes
            openOnline()
            server.move(24)
            syncMyTrips()

            server.bookingDown = true
            val vm = DateChoiceViewModel(REF, repository)
            settle()
            assertEquals(LocalDate(2026, 10, 24), assertIs<DateChoicePage.Moved>(vm.uiState.value.page).date)
            assertEquals(Ticket(24, "bus-24"), offlineTicket())
        }

    /** The two are asked for at once: the code of the move may land while the phone still has the old day. */
    @Test
    fun `the details opened after a move - the code answers first - both are on the phone`() =
        sequence { server ->
            openOnline()
            server.move(17)
            server.bookingTakes = 2.seconds
            assertEquals(Ticket(17, "bus-17"), openOnline())
            assertEquals(Ticket(17, "bus-17"), offlineTicket())
        }

    @Test
    fun `the code alone was read since the move - offline it shows with its day - without the old booking`() =
        sequence { server ->
            openOnline()
            val vm = open()
            server.move(17)
            repository.ticket(REF)
            server.now += 5.seconds
            assertEquals(Ticket(null, "bus-17"), offlineTicket())

            server.offline = true
            vm.refresh()
            settle()
            assertEquals(Ticket(null, "bus-17"), ticket(vm), "also on a page that had the old booking")
            assertEquals(LocalDate(2026, 10, 17), assertIs<BoardingCode.Shown>(vm.uiState.value.boarding).validOn)

            server.offline = false
            vm.refresh()
            settle()
            assertEquals(Ticket(17, "bus-17"), ticket(vm))
        }

    @Test
    fun `the code alone was read since the move - the booking's read fails at the server - the old code does not stay`() =
        sequence { server ->
            val vm = open()
            server.move(17)
            repository.ticket(REF)
            server.bookingDown = true
            vm.refresh()
            settle()
            assertEquals(Ticket(10, null), ticket(vm))
        }

    @Test
    fun `moved while the details are being read - the code from before the move is not shown with the new date`() =
        sequence { server ->
            openOnline()
            for (bus in listOf("bus-17" to 17, "bus-17b" to 17)) {
                server.bookingTakes = 2.seconds
                val vm = BookingConfirmedViewModel(REF, repository)
                test.testScheduler.advanceTimeBy(1.seconds)
                server.move(bus.second)
                server.bus = bus.first
                settle()
                assertEquals(Ticket(17, bus.first), ticket(vm))
                assertEquals(Ticket(17, bus.first), offlineTicket())
            }
        }

    /** The other way round: the booking answered just before the move, its code just after. */
    @Test
    fun `moved between the booking's answer and the code's - the booking is read again - on opening and on return`() =
        sequence { server ->
            server.ticketTakes = 2.seconds
            val vm = BookingConfirmedViewModel(REF, repository)
            test.testScheduler.advanceTimeBy(1.seconds)
            server.move(17)
            settle()
            assertEquals(Ticket(17, "bus-17"), ticket(vm))

            vm.refresh()
            test.testScheduler.advanceTimeBy(1.seconds)
            server.move(24)
            settle()
            assertEquals(Ticket(24, "bus-24"), ticket(vm))
            assertEquals(Ticket(24, "bus-24"), offlineTicket())
        }

    /** The first answer of all is the code's: with no `Date` nothing has told the server's time yet. */
    @Test
    fun `a first code dated by nobody never outlives the list that shows its booking moved`() =
        sequence { server ->
            server.bookingTakes = 2.seconds
            openOnline()
            server.move(17)
            syncMyTrips(codeFails = true)
            assertEquals(Ticket(17, null), offlineTicket())
        }

    @Test
    fun `the signal goes while the details are being read - what My trips brought meanwhile shows`() =
        sequence { server ->
            val open = open()
            for ((day, vm) in listOf(17 to { open.also { it.refresh() } }, 24 to { BookingConfirmedViewModel(REF, repository) })) {
                server.offline = false
                server.bookingTakes = 2.seconds
                val page = vm()
                test.testScheduler.advanceTimeBy(1.seconds)
                server.move(day)
                syncMyTrips()
                server.offline = true
                settle()
                assertEquals(Ticket(day, "bus-$day"), ticket(page))
            }
        }

    /** The booking kept says "moved" of a code that is already the later move's. */
    @Test
    fun `the choice page reads the booking of a second move - only its code fails - the one kept stays`() =
        sequence { server ->
            openOnline()
            server.move(17)
            server.answered =
                """"answer":{"kind":"MOVED","by":"STAFF","at":"${server.now}","toDepartureId":"bus-17","toDate":"2026-10-17"}"""
            server.move(24)
            repository.ticket(REF)
            server.now += 5.seconds
            server.ticketDown = true
            DateChoiceViewModel(REF, repository)
            settle()
            assertEquals(Ticket(24, "bus-24"), offlineTicket())
        }

    @Test
    fun `moved between the booking and a retry of its code - the booking is read again with it`() =
        sequence { server ->
            openOnline()
            server.ticketDown = true
            store.forgetCode(REF)
            val vm = open()
            assertEquals(Ticket(10, null), ticket(vm))
            server.ticketDown = false
            server.move(17)
            vm.retryBoarding()
            settle()
            assertEquals(Ticket(17, "bus-17"), ticket(vm))
        }

    @Test
    fun `a My trips answer from before the move arrives late - the details and the new code stay`() =
        sequence { server ->
            openOnline()
            val late = listPage()
            server.move(17)
            openOnline()
            keepList(late)
            assertEquals(Ticket(17, "bus-17"), offlineTicket())
        }

    /**
     * A phone whose time zone rules predate Egypt's summer time is an hour behind the server's offset: to it, the day starts
     * at 23:00 the evening before. A test cannot take the phone's rules away, so the server is put that hour ahead instead.
     */
    @Test
    fun `a phone without Egypt's summer time - the code is for the day the server wrote - before and after a move`() =
        sequence { server ->
            server.cairoOffset = "+04:00"
            openOnline()
            syncMyTrips()
            server.now += 5.seconds
            repository.ticket(REF)
            assertEquals(Ticket(10, "bus-10"), offlineTicket())
            server.offline = true
            val shown = assertIs<BoardingCode.Shown>(open().uiState.value.boarding)
            assertEquals(LocalDate(2026, 10, 10), shown.validOn)
            server.offline = false

            val vm = open()
            server.move(17)
            repository.ticket(REF)
            server.now += 5.seconds
            server.ticketDown = true
            vm.refresh()
            settle()
            assertEquals(Ticket(17, "bus-17"), offlineTicket(), "the new day's code outlives a failed read")
        }

    @Test
    fun `cancelled on another phone - My trips says so - no code offline - and none comes back`() =
        sequence { server ->
            openOnline()
            val code = assertNotNull(store.code(REF))
            server.status = "CANCELLED"
            server.now += 1.minutes
            syncMyTrips(codeFails = true)
            assertEquals(Ticket(10, null), offlineTicket())
            assertFalse(store.saveCode(code.copy(checkedAt = server.now), store.epoch()))
            assertNull(store.code(REF))
        }

    @Test
    fun `another account signs in - nothing of the first is left - and its late answers are refused`() =
        sequence { server ->
            openOnline()
            server.move(17)
            val epoch = store.epoch()
            val code = assertNotNull(store.code(REF))
            store.clearAccount()
            assertFalse(store.saveCode(code, epoch))
            assertEquals(Ticket(null, null), offlineTicket())
        }

    @Test
    fun `not moved - My trips read after the details - the details still show`() =
        sequence { server ->
            openOnline()
            val details = assertNotNull(store.detail(REF))
            server.now += 1.hours
            syncMyTrips()
            assertEquals(details, store.detail(REF))
            assertTrue(repository.keptBooking(REF)?.movedSince == false)
            assertEquals(Ticket(10, "bus-10"), offlineTicket())
            server.now += 100.milliseconds
        }

    private object SignedIn : SessionStore {
        override suspend fun read(): StoredSession =
            StoredSession(AuthTokens("access", "2099-01-01T00:00:00Z", "refresh", "2099-01-01T00:00:00Z"))

        override suspend fun write(session: StoredSession?) = Unit
    }

    private companion object {
        const val REF = "BRL-7K4M2X9P"
    }
}
