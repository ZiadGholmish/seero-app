package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.DateChangeFixtures
import eg.seero.feature.booking.data.DateChangeFixtures.CURRENT
import eg.seero.feature.booking.data.DateChangeFixtures.OCT_17
import eg.seero.feature.booking.data.DateChangeFixtures.OCT_31
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.KeptBooking
import eg.seero.feature.booking.model.BookingDateChangeOptionsDto
import eg.seero.feature.booking.model.BookingDto
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * "Change date" on a booking's details (MR-M1, `getMyBookingDateChangeOptions` + `changeMyBookingDate`): offered from the
 * server's options, hidden or explained when not allowed, the move replacing the ticket and its code, and each refusal
 * read the way MR-W1's review asked (STALE re-reads the booking too, a lost answer is checked before the old date shows).
 */
class ChangeDateViewModelTest {
    private val ref = "BRL-7K4M2X9P"

    /** A repository whose booking and options are what the server says now; tests swap them as the server changes. */
    private class Server {
        var booking: BookingDto = DateChangeFixtures.booked()
        var options: AppResult<BookingDateChangeOptionsDto> = AppResult.Success(DateChangeFixtures.open())
        var bookingReads = 0
    }

    private fun repository(
        server: Server = Server(),
        change: suspend (String, String, LocalDate?) -> AppResult<BookingDto> = { _, _, _ ->
            AppResult.Success(DateChangeFixtures.moved())
        },
    ) = FakeBookingRepository(
        bookingByRef = {
            server.bookingReads++
            AppResult.Success(server.booking)
        },
        dateChangeOptions = { server.options },
        changeDate = change,
    )

    private fun details(
        repository: FakeBookingRepository,
        connectivity: FakeConnectivity = FakeConnectivity(),
    ) = BookingConfirmedViewModel(ref, repository, offersCancel = true, connectivity = connectivity)

    private fun failure(
        code: String,
        status: Int,
        reason: String? = null,
    ): AppResult.Failure = AppResult.Failure(AppError.Api(code, message = null, httpStatus = status, reason = reason))

    /** Opens the sheet, picks [id], and goes on to the confirm step. */
    private fun BookingConfirmedViewModel.pickAndReview(id: String = OCT_17) {
        openDateChange()
        selectSheetDate(id)
        reviewDateChange()
    }

    @Test
    fun `the details offer the dates the server gives - not right after paying - not for an unpaid booking`() =
        runViewModelTest {
            val repo = repository()
            val vm = details(repo)
            advanceUntilIdle()
            val offer = assertIs<DateChangeOffer.Open>(vm.uiState.value.dateOffer)
            assertEquals(listOf(OCT_17, OCT_31), offer.options.dates.map { it.id })

            val paidRepo = repository()
            BookingConfirmedViewModel(ref, paidRepo, offersCancel = false)
            advanceUntilIdle()
            assertTrue(paidRepo.dateOptionReads.isEmpty(), "the page straight after paying does not ask")

            val held = Server().apply { booking = BookingFixtures.heldBooking() }
            val heldRepo = repository(held)
            details(heldRepo)
            advanceUntilIdle()
            assertTrue(heldRepo.dateOptionReads.isEmpty(), "only a confirmed booking can move")
        }

    @Test
    fun `not allowed - the reason shows - except where the ticket already says it`() {
        fun blocked(reason: String) = DateChangeFixtures.blocked(reason).offer()
        assertEquals(DateChangeOffer.Blocked(ApiErrorReasons.CUTOFF_PASSED), blocked(ApiErrorReasons.CUTOFF_PASSED))
        assertEquals(DateChangeOffer.Blocked(ApiErrorReasons.CHANGE_LIMIT_REACHED), blocked(ApiErrorReasons.CHANGE_LIMIT_REACHED))
        assertEquals(DateChangeOffer.Blocked(ApiErrorReasons.PRICE_DIFFERS), blocked(ApiErrorReasons.PRICE_DIFFERS))
        // Its header says "not paid" / "cancelled", or the ticket says its date was called off.
        assertEquals(DateChangeOffer.None, blocked(ApiErrorReasons.BOOKING_NOT_CONFIRMED))
        // Review #2: "called off" is on the ticket; the trip off sale (its date still on) is not, so the reason shows.
        assertEquals(DateChangeOffer.None, DateChangeFixtures.blocked(ApiErrorCodes.DEPARTURE_NOT_OPEN).offer(calledOff = true))
        assertEquals(DateChangeOffer.Blocked(ApiErrorCodes.DEPARTURE_NOT_OPEN), blocked(ApiErrorCodes.DEPARTURE_NOT_OPEN))
        // The contract: treat a block this build does not know as "cannot move".
        assertEquals(DateChangeOffer.Blocked("A_BLOCK_FROM_LATER"), blocked("A_BLOCK_FROM_LATER"))
        assertEquals(DateChangeOffer.NoDates, DateChangeFixtures.open(ids = emptyList()).offer())
    }

    @Test
    fun `a blocked booking shows why on its details`() =
        runViewModelTest {
            val server = Server().apply { options = AppResult.Success(DateChangeFixtures.blocked(ApiErrorReasons.CUTOFF_PASSED)) }
            val vm = details(repository(server))
            advanceUntilIdle()
            assertEquals(DateChangeOffer.Blocked(ApiErrorReasons.CUTOFF_PASSED), vm.uiState.value.dateOffer)
            vm.openDateChange()
            assertNull(vm.uiState.value.dateSheet, "nothing to open")
        }

    @Test
    fun `options that cannot be read offer nothing`() =
        runViewModelTest {
            val server = Server().apply { options = AppResult.Failure(AppError.Network) }
            val vm = details(repository(server))
            advanceUntilIdle()
            assertEquals(DateChangeOffer.None, vm.uiState.value.dateOffer)
        }

    @Test
    fun `pick then confirm - the deadline after the move is the server's for that date - judged by the server's clock`() =
        runViewModelTest {
            val repo = repository().apply { ticketClock = { Instant.parse("2026-10-01T10:00:00Z") } }
            val vm = details(repo)
            advanceUntilIdle()

            vm.openDateChange()
            val opened = assertNotNull(vm.uiState.value.dateSheet)
            assertNull(opened.selectedId, "no date picked at first")
            assertFalse(opened.canReview)
            vm.selectSheetDate(OCT_31)
            vm.reviewDateChange()
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.dateSheet)
            assertEquals(DateSheetStage.Confirm, sheet.stage)
            assertEquals(DateChangeFixtures.DEADLINE, sheet.deadlineAfter)
            assertFalse(sheet.deadlineEnded, "1 Oct is before 7 Oct")

            vm.backToDatePick()
            repo.ticketClock = { Instant.parse("2026-10-08T10:00:00Z") }
            vm.reviewDateChange()
            advanceUntilIdle()
            assertTrue(assertNotNull(vm.uiState.value.dateSheet).deadlineEnded, "8 Oct is past it: said as ended")
        }

    @Test
    fun `MS-B1b - a booking sold with no free cancellation - the confirm step says so - the payment time is no deadline`() =
        runViewModelTest {
            val server = Server().apply { options = AppResult.Success(DateChangeFixtures.open(freeCancellation = false)) }
            val vm = details(repository(server).apply { ticketClock = { Instant.parse("2026-10-02T10:00:00Z") } })
            advanceUntilIdle()

            vm.openDateChange()
            assertTrue(assertNotNull(vm.uiState.value.dateSheet).noFreeCancellation, "the picker's sheet knows it from the options")
            vm.pickAndReview(OCT_31)
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.dateSheet)
            assertEquals(DateSheetStage.Confirm, sheet.stage)
            assertTrue(sheet.noFreeCancellation)
            assertTrue(sheet.canConfirm, "no free cancellation does not stop a move")
        }

    @Test
    fun `an older server's options - no flag - keep the deadline after the move`() =
        runViewModelTest {
            val vm = details(repository())
            advanceUntilIdle()

            vm.pickAndReview()
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.dateSheet)
            assertFalse(sheet.noFreeCancellation)
            assertEquals(DateChangeFixtures.DEADLINE, sheet.deadlineAfter)
        }

    @Test
    fun `a move replaces the ticket - its old code forgotten and the new one read - and the options read again`() =
        runViewModelTest {
            val server = Server()
            val sent = mutableListOf<Pair<String, LocalDate?>>()
            val repo =
                repository(server) { _, id, date ->
                    sent += id to date
                    server.booking = DateChangeFixtures.moved()
                    server.options =
                        AppResult.Success(DateChangeFixtures.open(changesLeft = 1, current = OCT_17, ids = listOf(CURRENT, OCT_31)))
                    AppResult.Success(server.booking)
                }
            val vm = details(repo)
            advanceUntilIdle()
            val ticketReadsBefore = repo.ticketReads.size

            vm.pickAndReview()
            advanceUntilIdle()
            vm.confirmDateChange()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals<List<Pair<String, LocalDate?>>>(
                listOf(OCT_17 to LocalDate(2026, 10, 17)),
                sent,
                "the date picked, as it was shown",
            )
            assertNull(state.dateSheet)
            assertEquals(LocalDate(2026, 10, 17), state.booking?.date)
            assertEquals(LocalDate(2026, 10, 17), state.movedTo)
            assertTrue(ref in repo.forgottenTickets, "the old code boards nobody: never shown offline")
            assertEquals(ticketReadsBefore + 1, repo.ticketReads.size, "the new code is read")
            assertIs<BoardingCode.Shown>(state.boarding)
            val offer = assertIs<DateChangeOffer.Open>(state.dateOffer)
            assertEquals(1, offer.options.changesLeft)
        }

    @Test
    fun `STALE_VERSION - the booking and the dates are both read again - the date picked kept while still on its day`() =
        runViewModelTest {
            val server = Server()
            val repo = repository(server) { _, _, _ -> failure(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.STALE_VERSION) }
            val vm = details(repo)
            advanceUntilIdle()
            vm.pickAndReview()
            advanceUntilIdle()
            val readsBefore = server.bookingReads
            val optionReadsBefore = repo.dateOptionReads.size

            vm.confirmDateChange()
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.dateSheet)
            assertEquals(DateProblem.Stale, sheet.problem)
            assertEquals(DateSheetStage.Pick, sheet.stage, "checked and confirmed again")
            assertEquals(OCT_17, sheet.selectedId)
            assertTrue(server.bookingReads > readsBefore, "MR-W1 review: the booking itself is read again too")
            assertTrue(repo.dateOptionReads.size > optionReadsBefore)
        }

    @Test
    fun `STALE_VERSION - a date moved to another day is no longer picked`() =
        runViewModelTest {
            val server = Server()
            val repo =
                repository(server) { _, _, _ ->
                    val moved =
                        DateChangeFixtures.open().let { o ->
                            o.copy(
                                dates =
                                    o.dates.map {
                                        if (it.id ==
                                            OCT_17
                                        ) {
                                            it.copy(date = LocalDate(2026, 10, 18))
                                        } else {
                                            it
                                        }
                                    },
                            )
                        }
                    server.options = AppResult.Success(moved)
                    failure(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.STALE_VERSION)
                }
            val vm = details(repo)
            advanceUntilIdle()
            vm.pickAndReview()
            advanceUntilIdle()
            vm.confirmDateChange()
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.dateSheet)
            assertNull(sheet.selectedId, "picked again")
            assertEquals(
                LocalDate(2026, 10, 18),
                sheet.options.dates
                    .first { it.id == OCT_17 }
                    .date,
            )
        }

    @Test
    fun `NO_SEATS_AVAILABLE - the dates read again - a date gone is unpicked`() =
        runViewModelTest {
            val server = Server()
            val repo =
                repository(server) { _, _, _ ->
                    server.options = AppResult.Success(DateChangeFixtures.open(ids = listOf(OCT_31)))
                    failure(ApiErrorCodes.NO_SEATS_AVAILABLE, 409)
                }
            val vm = details(repo)
            advanceUntilIdle()
            vm.pickAndReview()
            advanceUntilIdle()
            vm.confirmDateChange()
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.dateSheet)
            assertEquals(DateProblem.Full, sheet.problem)
            assertNull(sheet.selectedId)
            assertEquals(listOf(OCT_31), sheet.options.dates.map { it.id })
        }

    @Test
    fun `a refusal no other date changes - said with the options' reason - and closing reads the page again`() =
        runViewModelTest {
            listOf(
                failure(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.CUTOFF_PASSED) to ApiErrorReasons.CUTOFF_PASSED,
                failure(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.CHANGE_LIMIT_REACHED) to ApiErrorReasons.CHANGE_LIMIT_REACHED,
                failure(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.PRICE_DIFFERS) to ApiErrorReasons.PRICE_DIFFERS,
                failure(ApiErrorCodes.DEPARTURE_NOT_OPEN, 409) to ApiErrorCodes.DEPARTURE_NOT_OPEN,
                failure(ApiErrorCodes.NOT_FOUND, 404) to null,
            ).forEach { (refusal, reason) ->
                val server = Server()
                val repo =
                    repository(server) { _, _, _ ->
                        // What the page reads afterwards: it can no longer move.
                        server.options = AppResult.Success(DateChangeFixtures.blocked(ApiErrorReasons.CUTOFF_PASSED))
                        refusal
                    }
                val vm = details(repo)
                advanceUntilIdle()
                vm.pickAndReview()
                advanceUntilIdle()
                vm.confirmDateChange()
                advanceUntilIdle()

                // A refusal that may be about the date picked says what the options say about the booking (review #1).
                val expected =
                    if (reason == ApiErrorReasons.CHANGE_LIMIT_REACHED || reason == ApiErrorReasons.PRICE_DIFFERS) {
                        DateProblem.Refused(reason)
                    } else {
                        DateProblem.Refused(ApiErrorReasons.CUTOFF_PASSED)
                    }
                val sheet = assertNotNull(vm.uiState.value.dateSheet)
                assertEquals(expected, sheet.problem, "$reason")
                assertFalse(sheet.canConfirm)
                vm.selectSheetDate(OCT_31)
                assertEquals(
                    expected,
                    vm.uiState.value.dateSheet
                        ?.problem,
                    "nothing left to pick",
                )

                vm.dismissDateChange()
                advanceUntilIdle()
                assertNull(vm.uiState.value.dateSheet)
                assertIs<DateChangeOffer.Blocked>(vm.uiState.value.dateOffer, "the entry gives way to the reason")
            }
        }

    @Test
    fun `no clear answer - the options say it moved - done`() =
        runViewModelTest {
            val server = Server()
            val repo =
                repository(server) { _, _, _ ->
                    // It went through; the answer was lost.
                    server.booking = DateChangeFixtures.moved()
                    server.options = AppResult.Success(DateChangeFixtures.open(current = OCT_17, ids = listOf(CURRENT)))
                    AppResult.Failure(AppError.Timeout)
                }
            val vm = details(repo)
            advanceUntilIdle()
            vm.pickAndReview()
            advanceUntilIdle()
            vm.confirmDateChange()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertNull(state.dateSheet)
            assertEquals(LocalDate(2026, 10, 17), state.booking?.date)
            assertEquals(LocalDate(2026, 10, 17), state.movedTo)
            assertTrue(ref in repo.forgottenTickets)
        }

    @Test
    fun `no clear answer - the options show its old date - it did not move - trying again sends the same date and reads as done`() =
        runViewModelTest {
            val server = Server()
            var calls = 0
            val repo =
                repository(server) { _, _, _ ->
                    calls++
                    if (calls == 1) {
                        AppResult.Failure(AppError.Network)
                    } else {
                        // The server answers a booking already on that date unchanged (`changed` false on the console's
                        // route): to the traveller it is moved all the same.
                        server.booking = DateChangeFixtures.moved()
                        AppResult.Success(server.booking)
                    }
                }
            val vm = details(repo)
            advanceUntilIdle()
            vm.pickAndReview()
            advanceUntilIdle()
            vm.confirmDateChange()
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.dateSheet)
            assertEquals(DateProblem.NotMoved, sheet.problem, "review #4: the options answered, so it is known")
            assertTrue(sheet.canConfirm, "trying again is safe")
            assertEquals(
                LocalDate(2026, 10, 10),
                vm.uiState.value.booking
                    ?.date,
            )

            vm.confirmDateChange()
            advanceUntilIdle()
            assertEquals(listOf(ref to OCT_17, ref to OCT_17), repo.dateChanges)
            assertNull(vm.uiState.value.dateSheet)
            assertEquals(LocalDate(2026, 10, 17), vm.uiState.value.movedTo)
        }

    @Test
    fun `no clear answer - closing the sheet reads the booking again before the old date stands`() =
        runViewModelTest {
            val server = Server()
            val repo =
                repository(server) { _, _, _ ->
                    // The signal went with the answer: the options cannot be read either.
                    server.options = AppResult.Failure(AppError.Network)
                    AppResult.Failure(AppError.Network)
                }
            val vm = details(repo)
            advanceUntilIdle()
            vm.pickAndReview()
            advanceUntilIdle()
            vm.confirmDateChange()
            advanceUntilIdle()
            assertEquals(
                DateProblem.Unclear,
                vm.uiState.value.dateSheet
                    ?.problem,
                "nothing known: couldn't tell",
            )
            server.options = AppResult.Success(DateChangeFixtures.open())
            val reads = server.bookingReads

            vm.dismissDateChange()
            advanceUntilIdle()
            assertTrue(server.bookingReads > reads)
        }

    @Test
    fun `any other refusal - its own message - the move may be sent again`() =
        runViewModelTest {
            val repo = repository { _, _, _ -> failure(ApiErrorCodes.RATE_LIMITED, 429) }
            val vm = details(repo)
            advanceUntilIdle()
            vm.pickAndReview()
            advanceUntilIdle()
            vm.confirmDateChange()
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.dateSheet)
            assertIs<DateProblem.Failed>(sheet.problem)
            assertTrue(sheet.canConfirm)
        }

    @Test
    fun `offline - the sheet does not open and nothing is sent`() =
        runViewModelTest {
            val connectivity = FakeConnectivity()
            val repo = repository()
            val vm = details(repo, connectivity)
            advanceUntilIdle()
            connectivity.goOffline()
            advanceUntilIdle()

            vm.openDateChange()
            assertNull(vm.uiState.value.dateSheet)
            assertIs<DateChangeOffer.Open>(vm.uiState.value.dateOffer, "still shown, disabled, saying it needs a connection")
            assertTrue(repo.dateChanges.isEmpty())
        }

    @Test
    fun `a busy sheet stays - Back and a swipe wait for the answer`() =
        runViewModelTest {
            val repo = repository()
            val vm = details(repo)
            advanceUntilIdle()
            vm.pickAndReview()
            advanceUntilIdle()
            vm.confirmDateChange()
            // The move is on its way (not run yet).
            vm.dismissDateChange()
            vm.backToDatePick()
            assertEquals(
                DateSheetStage.Confirm,
                vm.uiState.value.dateSheet
                    ?.stage,
            )
            assertTrue(
                vm.uiState.value.dateSheet
                    ?.sending == true,
            )
            advanceUntilIdle()
            assertNull(vm.uiState.value.dateSheet)
        }

    @Test
    fun `moved elsewhere - the new code cannot be read - the old date's kept code never shows`() =
        runViewModelTest {
            // Staff moved it; the push opens the details: the phone kept the booking on 10 Oct with its code.
            val server = Server().apply { booking = DateChangeFixtures.moved() }
            val repo =
                repository(server).apply {
                    keptBooking = { KeptBooking(DateChangeFixtures.booked(), Instant.parse("2026-10-05T09:00:00Z")) }
                    savedTicket = { BookingFixtures.ticketCode() }
                    ticket = { AppResult.Failure(AppError.Timeout) }
                }
            val vm = details(repo)
            advanceUntilIdle()

            assertEquals(
                LocalDate(2026, 10, 17),
                vm.uiState.value.booking
                    ?.date,
            )
            assertIs<BoardingCode.Failed>(vm.uiState.value.boarding)
            assertTrue(ref in repo.forgottenTickets)
        }

    @Test
    fun `not moved - a code that cannot be read still falls back to the kept one`() =
        runViewModelTest {
            val repo =
                repository().apply {
                    keptBooking = { KeptBooking(DateChangeFixtures.booked(), Instant.parse("2026-10-05T09:00:00Z")) }
                    savedTicket = { BookingFixtures.ticketCode() }
                    ticket = { AppResult.Failure(AppError.Timeout) }
                }
            val vm = details(repo)
            advanceUntilIdle()
            assertIs<BoardingCode.Shown>(vm.uiState.value.boarding)
        }

    @Test
    fun `moved to the other bus of the same date - told by the departure id - the old bus's kept code never shows`() =
        runViewModelTest {
            // MPC-M2: a morning and an evening bus on 10 Oct; staff moved the booking to the evening one (Booking.departureId).
            val server = Server().apply { booking = DateChangeFixtures.booked().copy(departureId = "dep-evening") }
            val repo =
                repository(server).apply {
                    keptBooking =
                        { KeptBooking(DateChangeFixtures.booked().copy(departureId = CURRENT), Instant.parse("2026-10-05T09:00:00Z")) }
                    savedTicket = { BookingFixtures.ticketCode() }
                    ticket = { AppResult.Failure(AppError.Timeout) }
                }
            val vm = details(repo)
            advanceUntilIdle()

            assertIs<BoardingCode.Failed>(vm.uiState.value.boarding)
            assertTrue(ref in repo.forgottenTickets)
        }

    @Test
    fun `a booking kept before departure ids - read now with one on its date - has not moved`() =
        runViewModelTest {
            // Kept raw before MPC-B2 (no departureId): no id against an id is not a move, so the date decides.
            listOf(CURRENT, null).forEach { keptId ->
                val server = Server().apply { booking = DateChangeFixtures.booked().copy(departureId = CURRENT) }
                val repo =
                    repository(server).apply {
                        keptBooking =
                            { KeptBooking(DateChangeFixtures.booked().copy(departureId = keptId), Instant.parse("2026-10-05T09:00:00Z")) }
                        savedTicket = { BookingFixtures.ticketCode() }
                        ticket = { AppResult.Failure(AppError.Timeout) }
                    }
                val vm = details(repo)
                advanceUntilIdle()
                assertIs<BoardingCode.Shown>(vm.uiState.value.boarding, "kept with $keptId")
                assertFalse(ref in repo.forgottenTickets)
            }
        }

    @Test
    fun `a refusal about the date picked only - back to the picker - the date gone unpicked - the booking still movable`() =
        runViewModelTest {
            listOf(
                failure(ApiErrorCodes.CONFLICT, 409, ApiErrorReasons.CUTOFF_PASSED),
                failure(ApiErrorCodes.DEPARTURE_NOT_OPEN, 409),
                failure(ApiErrorCodes.NOT_FOUND, 404),
            ).forEach { refusal ->
                val server = Server()
                val repo =
                    repository(server) { _, _, _ ->
                        // 17 Oct closed (or was called off) between the options and the confirm; 31 Oct is still open.
                        server.options = AppResult.Success(DateChangeFixtures.open(ids = listOf(OCT_31)))
                        refusal
                    }
                val vm = details(repo)
                advanceUntilIdle()
                vm.pickAndReview()
                advanceUntilIdle()
                vm.confirmDateChange()
                advanceUntilIdle()

                val sheet = assertNotNull(vm.uiState.value.dateSheet, "$refusal")
                assertEquals(DateProblem.Unavailable, sheet.problem, "$refusal")
                assertEquals(DateSheetStage.Pick, sheet.stage)
                assertNull(sheet.selectedId, "the date refused is no longer offered")
                assertEquals(listOf(OCT_31), sheet.options.dates.map { it.id })
                assertIs<DateChangeOffer.Open>(vm.uiState.value.dateOffer, "the entry stays: it can still move")

                vm.selectSheetDate(OCT_31)
                assertTrue(assertNotNull(vm.uiState.value.dateSheet).canReview, "another date can be picked")
            }
        }
}
