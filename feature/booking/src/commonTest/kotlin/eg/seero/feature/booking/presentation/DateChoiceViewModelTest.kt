package eg.seero.feature.booking.presentation

import androidx.lifecycle.ViewModelStore
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.DateChangeFixtures
import eg.seero.feature.booking.data.DateChangeFixtures.OCT_17
import eg.seero.feature.booking.data.DateChangeFixtures.OCT_31
import eg.seero.feature.booking.data.DateChoiceFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.KeptBooking
import eg.seero.feature.booking.model.AnswerDateChoiceRequest
import eg.seero.feature.booking.model.BookingDateChoiceDto
import eg.seero.feature.booking.model.BookingDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The choice when a date has too few bookings (ML-M1): every answer and refusal of `answerMyBookingDateChoice`. */
class DateChoiceViewModelTest {
    private val ref = "BRL-7K4M2X9P"

    /** What the server says now; tests swap it as the server changes. */
    private class Server {
        var choice: AppResult<BookingDateChoiceDto> = AppResult.Success(DateChoiceFixtures.choice())
        var booking: BookingDto = DateChoiceFixtures.asked()
        var answer: suspend Server.(AnswerDateChoiceRequest) -> AppResult<BookingDto> = { AppResult.Success(DateChoiceFixtures.moved()) }
    }

    private fun repository(
        server: Server,
        clock: () -> Instant = { DateChoiceFixtures.BEFORE_DEADLINE },
    ) = FakeBookingRepository(
        bookingByRef = { AppResult.Success(server.booking) },
        dateChoice = { server.choice },
        answerDateChoice = { _, request -> server.answer(server, request) },
        keptBooking = { KeptBooking(DateChoiceFixtures.asked(), DateChoiceFixtures.BEFORE_DEADLINE) },
        ticketClock = clock,
        savedTicket = { codeFor("2026-10-10") },
    ).apply { codeConfirmedAt = BEFORE_THE_ANSWER }

    private fun codeFor(day: String) = BookingFixtures.ticketCode().copy(validFrom = "${day}T00:00:00+03:00")

    private fun api(
        code: String,
        reason: String? = null,
        status: Int = 409,
    ) = AppResult.Failure(AppError.Api(code, message = null, httpStatus = status, reason = reason))

    private fun TestScope.open(
        repository: FakeBookingRepository,
        connectivity: FakeConnectivity = FakeConnectivity(),
    ) = DateChoiceViewModel(ref, repository, connectivity).also { advanceUntilIdle() }

    private fun TestScope.move(
        vm: DateChoiceViewModel,
        to: String = OCT_17,
    ) {
        vm.select(to)
        vm.reviewMove()
        advanceUntilIdle()
        vm.confirmMove()
        advanceUntilIdle()
    }

    private fun TestScope.cancel(vm: DateChoiceViewModel) {
        vm.openCancel()
        vm.confirmCancel()
        advanceUntilIdle()
    }

    @Test
    fun `a move - its free cancellation judged before confirming - then the new ticket's code is read`() =
        runViewModelTest {
            val repo = repository(Server())
            val vm = open(repo)
            assertIs<DateChoicePage.Open>(vm.uiState.value.page)
            vm.select(OCT_17)
            vm.reviewMove()
            advanceUntilIdle()
            val sheet = assertNotNull(vm.uiState.value.moveSheet)
            assertEquals(DateChangeFixtures.DEADLINE, sheet.deadlineAfter)
            assertFalse(sheet.deadlineEnded)
            assertTrue(repo.choiceAnswers.isEmpty(), "nothing is sent before the confirm")

            vm.confirmMove()
            advanceUntilIdle()
            assertEquals(
                listOf(AnswerDateChoiceRequest(DateChangeFixtures.CURRENT, "MOVE", OCT_17, LocalDate(2026, 10, 17))),
                repo.choiceAnswers,
            )
            assertEquals(DateChoicePage.Moved(LocalDate(2026, 10, 17)), vm.uiState.value.page)
            assertNull(vm.uiState.value.moveSheet)
            assertEquals(listOf(ref), repo.ticketReads, "the new code, on the phone before the signal goes")
        }

    @Test
    fun `a cancel shows what the server approved`() =
        runViewModelTest {
            val repo = repository(Server().apply { answer = { AppResult.Success(DateChoiceFixtures.cancelled()) } })
            val vm = open(repo)
            vm.openCancel()
            assertEquals(
                DateChoiceFixtures.REFUND,
                vm.uiState.value.cancelSheet
                    ?.refund,
            )
            vm.confirmCancel()
            advanceUntilIdle()
            assertEquals(listOf(AnswerDateChoiceRequest(DateChangeFixtures.CURRENT, "CANCEL")), repo.choiceAnswers)
            assertEquals(DateChoicePage.Cancelled(DateChoiceFixtures.REFUND), vm.uiState.value.page)
            assertTrue(repo.ticketReads.isEmpty())
        }

    @Test
    fun `a lost response that did arrive - move and cancel - reads as done and the old code goes`() =
        runViewModelTest {
            val moved =
                Server().apply {
                    answer = {
                        choice = AppResult.Success(DateChoiceFixtures.movedChoice())
                        booking = DateChoiceFixtures.moved()
                        AppResult.Failure(AppError.Timeout)
                    }
                }
            val moveRepo = repository(moved)
            val vm = open(moveRepo)
            move(vm)
            assertIs<DateChoicePage.Moved>(vm.uiState.value.page)
            assertNull(vm.uiState.value.notice)
            assertEquals(listOf(ref), moveRepo.forgottenTickets)
            assertEquals(listOf(ref), moveRepo.ticketReads)

            val cancelled =
                Server().apply {
                    answer = {
                        choice = AppResult.Success(DateChoiceFixtures.cancelledChoice())
                        booking = DateChoiceFixtures.cancelled()
                        AppResult.Failure(AppError.Network)
                    }
                }
            val cancelRepo = repository(cancelled)
            val other = open(cancelRepo)
            cancel(other)
            assertEquals(DateChoicePage.Cancelled(DateChoiceFixtures.REFUND), other.uiState.value.page)
            assertEquals(listOf(ref), cancelRepo.forgottenTickets)
        }

    @Test
    fun `a lost response that did not arrive - says so - and the retry is the same answer`() =
        runViewModelTest {
            val server = Server().apply { answer = { AppResult.Failure(AppError.Timeout) } }
            val repo = repository(server)
            val vm = open(repo)
            move(vm)
            assertEquals(
                DateProblem.NotMoved,
                vm.uiState.value.moveSheet
                    ?.problem,
            )

            server.answer = { AppResult.Success(DateChoiceFixtures.moved()) }
            vm.confirmMove()
            advanceUntilIdle()
            assertEquals(2, repo.choiceAnswers.size)
            assertEquals(repo.choiceAnswers[0], repo.choiceAnswers[1])
            assertIs<DateChoicePage.Moved>(vm.uiState.value.page)
        }

    @Test
    fun `no answer and no read - could not tell - closing the sheet reads again`() =
        runViewModelTest {
            val server =
                Server().apply {
                    answer = {
                        choice = AppResult.Failure(AppError.Network)
                        AppResult.Failure(AppError.Network)
                    }
                }
            val vm = open(repository(server))
            cancel(vm)
            assertEquals(
                ChoiceCancelProblem.Unclear,
                vm.uiState.value.cancelSheet
                    ?.problem,
            )
            assertFalse(vm.uiState.value.sending)
            vm.dismissCancel()
            advanceUntilIdle()
            assertNull(vm.uiState.value.page, "never the old choice as if current")
            assertEquals(AppError.Network, vm.uiState.value.error)
        }

    @Test
    fun `a lost response and now asked about another date - the old answer is never sent to it`() =
        runViewModelTest {
            val server =
                Server().apply {
                    answer = {
                        choice = AppResult.Success(DateChoiceFixtures.choice(departureId = "dep-9"))
                        AppResult.Failure(AppError.Timeout)
                    }
                }
            val vm = open(repository(server))
            move(vm)
            assertNull(vm.uiState.value.moveSheet)
            assertEquals("dep-9", assertIs<DateChoicePage.Open>(vm.uiState.value.page).choice.departureId)
            assertEquals(DateChoiceNotice.Date(DateProblem.Stale), vm.uiState.value.notice)
        }

    @Test
    fun `answered from another phone - what was chosen shows - and the old code goes`() =
        runViewModelTest {
            val server =
                Server().apply {
                    answer = {
                        choice = AppResult.Success(DateChoiceFixtures.movedChoice(by = "STAFF", to = OCT_31))
                        booking = DateChoiceFixtures.moved().copy(departureId = OCT_31, date = LocalDate(2026, 10, 31))
                        api(ApiErrorCodes.CONFLICT, ApiErrorReasons.LOW_BOOKINGS_ALREADY_ANSWERED)
                    }
                }
            val repo = repository(server)
            val vm = open(repo)
            cancel(vm)
            assertEquals(DateChoicePage.Moved(LocalDate(2026, 10, 31), byStaff = true), vm.uiState.value.page)
            assertEquals(DateChoiceNotice.AlreadyAnswered, vm.uiState.value.notice)
            assertEquals(listOf(ref), repo.forgottenTickets)
        }

    @Test
    fun `answer time over - closed without a refund promises none - and the code still stands`() =
        runViewModelTest {
            val server =
                Server().apply {
                    answer = {
                        choice = AppResult.Success(DateChoiceFixtures.choice(state = "CLOSED", refund = null))
                        booking = DateChoiceFixtures.asked().copy(dateChoice = null)
                        api(ApiErrorCodes.CONFLICT, ApiErrorReasons.LOW_BOOKINGS_ANSWER_CLOSED)
                    }
                }
            val repo = repository(server)
            val vm = open(repo)
            move(vm)
            assertEquals(DateChoicePage.Closed(null), vm.uiState.value.page)
            assertNull(vm.uiState.value.notice)
            assertTrue(repo.forgottenTickets.isEmpty())
        }

    @Test
    fun `seats gone meanwhile - back to the dates offered now - the full one no longer picked`() =
        runViewModelTest {
            val server =
                Server().apply {
                    answer = {
                        choice = AppResult.Success(DateChoiceFixtures.choice(move = DateChangeFixtures.open(ids = listOf(OCT_31))))
                        api(ApiErrorCodes.NO_SEATS_AVAILABLE)
                    }
                }
            val vm = open(repository(server))
            move(vm)
            val state = vm.uiState.value
            assertEquals(DateChoiceNotice.Date(DateProblem.Full), state.notice)
            assertEquals(
                listOf(OCT_31),
                assertIs<DateChoicePage.Open>(state.page)
                    .choice.move
                    ?.dates
                    ?.map { it.id },
            )
            assertNull(state.selectedId)
            assertNull(state.moveSheet)
        }

    @Test
    fun `each other refusal of a move says its own reason over the choice read again`() =
        runViewModelTest {
            val cases =
                mapOf(
                    api(ApiErrorCodes.DEPARTURE_NOT_OPEN) to DateProblem.Unavailable,
                    api(ApiErrorCodes.CONFLICT, ApiErrorReasons.CUTOFF_PASSED) to DateProblem.Unavailable,
                    api(ApiErrorCodes.CONFLICT, ApiErrorReasons.STALE_VERSION) to DateProblem.Stale,
                    api(ApiErrorCodes.VALIDATION_FAILED, ApiErrorReasons.NOT_SAME_TRIP, 400) to DateProblem.Stale,
                    api(ApiErrorCodes.CONFLICT, ApiErrorReasons.PRICE_DIFFERS) to DateProblem.Refused(ApiErrorReasons.PRICE_DIFFERS),
                )
            cases.forEach { (failure, problem) ->
                val repo = repository(Server().apply { answer = { failure } })
                val vm = open(repo)
                move(vm)
                assertEquals(DateChoiceNotice.Date(problem), vm.uiState.value.notice, failure.toString())
                assertEquals(2, repo.choiceReads.size)
            }
        }

    @Test
    fun `too many tries stays in the sheet with its own message - and may be sent again`() =
        runViewModelTest {
            val failure = api(ApiErrorCodes.RATE_LIMITED, status = 429)
            val repo = repository(Server().apply { answer = { failure } })
            val vm = open(repo)
            move(vm)
            val sheet = assertNotNull(vm.uiState.value.moveSheet)
            assertEquals(DateProblem.Failed(failure.error), sheet.problem)
            assertTrue(sheet.canConfirm)
            assertEquals(1, repo.choiceReads.size)
        }

    @Test
    fun `never asked - the booking's own page is the answer`() =
        runViewModelTest {
            val vm = open(repository(Server().apply { choice = api(ApiErrorCodes.NOT_FOUND, status = 404) }))
            assertEquals(DateChoicePage.NotAsked, vm.uiState.value.page)
        }

    @Test
    fun `offline nothing is sent - and back online it is read again`() =
        runViewModelTest {
            val connectivity = FakeConnectivity()
            val repo = repository(Server())
            val vm = open(repo, connectivity)
            vm.select(OCT_17)
            connectivity.online.value = false
            advanceUntilIdle()
            vm.reviewMove()
            vm.openCancel()
            advanceUntilIdle()
            assertNull(vm.uiState.value.moveSheet)
            assertNull(vm.uiState.value.cancelSheet)
            connectivity.online.value = true
            advanceUntilIdle()
            assertEquals(2, repo.choiceReads.size)
            assertEquals(OCT_17, vm.uiState.value.selectedId, "the pick stays while still offered")
        }

    @Test
    fun `the time runs out with the page open - it is read again once`() =
        runViewModelTest {
            val server = Server()
            val start = Instant.parse("2026-10-06T17:58:30+03:00")
            val repo = repository(server, clock = { start + currentTime.milliseconds })
            val vm = DateChoiceViewModel(ref, repo)
            runCurrent()
            server.choice = AppResult.Success(DateChoiceFixtures.choice(state = "CLOSED", refund = null))
            advanceTimeBy(1.minutes)
            assertIs<DateChoicePage.Open>(vm.uiState.value.page)
            advanceTimeBy(1.minutes)
            runCurrent()
            assertEquals(DateChoicePage.Closed(null), vm.uiState.value.page)
            advanceUntilIdle()
            assertEquals(2, repo.choiceReads.size)
        }

    // ---------- the code kept on the phone ----------

    /** Opens [choice] with a code confirmed at [confirmedAt] on the phone and the booking unreadable; what was forgotten. */
    private fun TestScope.forgottenWith(
        choice: BookingDateChoiceDto,
        confirmedAt: Instant,
        codeDay: String? = "2026-10-10",
        kept: BookingDto? = DateChoiceFixtures.asked(),
    ): List<String> {
        val repo = repository(Server().apply { this.choice = AppResult.Success(choice) })
        repo.bookingByRef = { AppResult.Failure(AppError.Network) }
        repo.keptBooking = { kept?.let { KeptBooking(it, BEFORE_THE_ANSWER) } }
        repo.savedTicket = { codeDay?.let(::codeFor) }
        repo.codeConfirmedAt = confirmedAt
        open(repo)
        return repo.forgottenTickets
    }

    @Test
    fun `a lost answer that did arrive - the old code is gone before the page says so - even if it is left at once`() =
        runViewModelTest {
            val answered =
                listOf(
                    DateChoiceFixtures.movedChoice() to DateChoicePage.Moved(LocalDate(2026, 10, 17)),
                    DateChoiceFixtures.cancelledChoice() to DateChoicePage.Cancelled(DateChoiceFixtures.REFUND),
                )
            answered.forEach { (after, page) ->
                val server =
                    Server().apply {
                        answer = {
                            choice = AppResult.Success(after)
                            AppResult.Failure(AppError.Timeout)
                        }
                    }
                val repo = repository(server)
                val vm = open(repo)
                val left = ViewModelStore().apply { put("choice", vm) }
                repo.bookingByRef = { awaitCancellation() }
                if (page is DateChoicePage.Moved) move(vm) else cancel(vm)
                assertEquals(page, vm.uiState.value.page)
                left.clear()
                advanceUntilIdle()
                assertEquals(listOf(ref), repo.forgottenTickets)
            }
        }

    @Test
    fun `the code is judged before the booking is read again`() =
        runViewModelTest {
            val repo = repository(Server().apply { choice = AppResult.Success(DateChoiceFixtures.movedChoice()) })
            repo.bookingByRef = {
                assertEquals(listOf(ref), repo.forgottenTickets)
                AppResult.Success(DateChoiceFixtures.moved())
            }
            open(repo)
            assertEquals(listOf(ref), repo.forgottenTickets)
        }

    /** Review rounds 1 and 2: whatever booking is kept beside it, a code is as old as the server's last word on it. */
    @Test
    fun `a move leaves behind the codes confirmed before it - and no other - whatever booking is kept`() =
        runViewModelTest {
            val asked = DateChoiceFixtures.asked()
            val moved = DateChoiceFixtures.moved()
            val thirdOct = asked.copy(departureId = "dep-0", date = LocalDate(2026, 10, 3))
            val again = moved.copy(departureId = OCT_31, date = LocalDate(2026, 10, 31))
            val choice = DateChoiceFixtures.movedChoice()
            listOf(asked, asked.copy(departureId = null), moved, thirdOct, again, null).forEach { kept ->
                assertEquals(listOf(ref), forgottenWith(choice, BEFORE_THE_ANSWER, kept = kept), "old beside $kept")
                assertEquals(listOf(ref), forgottenWith(choice, BEFORE_THE_ANSWER, "2026-10-03", kept), "older beside $kept")
                // The new code of another bus of the day asked about, of the answer's date, and of a second move.
                listOf("2026-10-10", "2026-10-17", "2026-10-31").forEach { day ->
                    assertTrue(forgottenWith(choice, AFTER_THE_ANSWER, day, kept).isEmpty(), "good code of $day beside $kept")
                }
            }
            assertTrue(forgottenWith(choice, BEFORE_THE_ANSWER, codeDay = null).isEmpty(), "nothing to forget")
        }

    /** The `Date` header has whole seconds: a code read 0.3 s after an answer at .7 carries a time 0.7 s before it. */
    @Test
    fun `in the answer's own second a code stays - unless its day proves it old`() =
        runViewModelTest {
            val at = Instant.parse("2026-10-05T12:00:00+03:00")
            val answer = assertNotNull(DateChoiceFixtures.movedChoice().answer).copy(at = "2026-10-05T12:00:00.700+03:00")
            val choice = DateChoiceFixtures.movedChoice().copy(answer = answer)
            val sameDay = choice.copy(answer = answer.copy(toDepartureId = "dep-bus-2", toDate = choice.date))
            assertTrue(forgottenWith(choice, at, "2026-10-17").isEmpty())
            assertEquals(listOf(ref), forgottenWith(choice, at, "2026-10-10"))
            assertTrue(forgottenWith(sameDay, at, "2026-10-10").isEmpty(), "either bus's: kept")
            assertEquals(listOf(ref), forgottenWith(sameDay, at - 1.seconds, "2026-10-10"))
            assertTrue(forgottenWith(sameDay, at + 1.seconds, "2026-10-10").isEmpty())

            // An answer without a readable time: only the day can tell.
            val untimed = choice.copy(answer = answer.copy(at = "soon"))
            assertEquals(listOf(ref), forgottenWith(untimed, AFTER_THE_ANSWER, "2026-10-10"))
            assertTrue(forgottenWith(untimed, BEFORE_THE_ANSWER, "2026-10-17").isEmpty())
        }

    @Test
    fun `a cancelled booking's code goes whenever it was confirmed - one that may still stand keeps its own`() =
        runViewModelTest {
            assertEquals(listOf(ref), forgottenWith(DateChoiceFixtures.cancelledChoice(), AFTER_THE_ANSWER))
            assertEquals(listOf(ref), forgottenWith(DateChoiceFixtures.choice(state = "CLOSED"), AFTER_THE_ANSWER))
            assertTrue(forgottenWith(DateChoiceFixtures.choice(state = "CLOSED", refund = null), BEFORE_THE_ANSWER).isEmpty())
            assertTrue(forgottenWith(DateChoiceFixtures.choice(state = "PAUSED"), BEFORE_THE_ANSWER).isEmpty())
            assertTrue(forgottenWith(DateChoiceFixtures.choice(), BEFORE_THE_ANSWER).isEmpty())
        }

    /** The details kept say bus 1, the code My trips fetched is bus 2's; then the booking is read, but its code is not. */
    @Test
    fun `moved to another bus of the day by staff - the new code outlives the old details - also once the booking is read`() =
        runViewModelTest {
            val bus2 = DateChoiceFixtures.asked().copy(departureId = "dep-bus-2", dateChoice = null)
            val choice =
                DateChoiceFixtures.movedChoice(by = "STAFF").let {
                    it.copy(answer = it.answer?.copy(toDepartureId = "dep-bus-2", toDate = it.date))
                }
            val repo =
                repository(
                    Server().apply {
                        this.choice = AppResult.Success(choice)
                        booking = bus2
                    },
                )
            repo.codeConfirmedAt = AFTER_THE_ANSWER
            repo.ticket = { AppResult.Failure(AppError.Network) }
            open(repo)
            assertTrue(repo.forgottenTickets.isEmpty())
            assertEquals(listOf(ref), repo.ticketReads)

            // Moved once more, which the choice does not know: a code this phone cannot place goes.
            repo.bookingByRef = { AppResult.Success(bus2.copy(departureId = "dep-bus-3")) }
            open(repo)
            assertEquals(listOf(ref), repo.forgottenTickets)
        }

    @Test
    fun `a booking kept from before the answer never names the date`() =
        runViewModelTest {
            val thirdOct = DateChoiceFixtures.asked().copy(departureId = "dep-0", date = LocalDate(2026, 10, 3), dateChoice = null)
            val repo = repository(Server().apply { choice = AppResult.Success(DateChoiceFixtures.movedChoice()) })
            repo.bookingByRef = { AppResult.Failure(AppError.Network) }
            repo.keptBooking = { KeptBooking(thirdOct, BEFORE_THE_ANSWER) }
            assertEquals(DateChoicePage.Moved(LocalDate(2026, 10, 17)), open(repo).uiState.value.page)
            assertEquals(listOf(ref), repo.forgottenTickets)
        }

    @Test
    fun `moved again since the answer - the page names the date the booking is on - not by whom`() =
        runViewModelTest {
            val again = DateChoiceFixtures.moved().copy(departureId = OCT_31, date = LocalDate(2026, 10, 31))
            val server =
                Server().apply {
                    choice = AppResult.Success(DateChoiceFixtures.movedChoice(by = "STAFF"))
                    booking = again
                }
            val repo = repository(server)
            assertEquals(DateChoicePage.Moved(LocalDate(2026, 10, 31)), open(repo).uiState.value.page)

            repo.bookingByRef = { AppResult.Failure(AppError.Network) }
            assertEquals(
                DateChoicePage.Moved(LocalDate(2026, 10, 17), byStaff = true),
                open(repo).uiState.value.page,
                "never the date asked about, which the phone still has",
            )
            repo.keptBooking = { KeptBooking(again, AFTER_THE_ANSWER) }
            assertEquals(DateChoicePage.Moved(LocalDate(2026, 10, 31)), open(repo).uiState.value.page)
        }

    // ---------- signed out ----------

    @Test
    fun `signed out - on opening and on answering - and back from signing in it is read again`() =
        runViewModelTest {
            val out = api(ApiErrorCodes.UNAUTHORIZED, status = 401)
            val server = Server().apply { choice = out }
            val vm = open(repository(server))
            assertTrue(assertNotNull(vm.uiState.value.error).signedOut)
            server.choice = AppResult.Success(DateChoiceFixtures.choice())
            vm.refresh()
            advanceUntilIdle()
            assertIs<DateChoicePage.Open>(vm.uiState.value.page)
            assertNull(vm.uiState.value.error)

            server.answer = { out }
            move(vm)
            assertNull(vm.uiState.value.moveSheet, "the page offers the sign-in, the sheet cannot")
            assertTrue(assertNotNull(vm.uiState.value.error).signedOut)
            vm.refresh()
            advanceUntilIdle()
            assertIs<DateChoicePage.Open>(vm.uiState.value.page)

            server.choice = out
            vm.refresh()
            advanceUntilIdle()
            assertTrue(assertNotNull(vm.uiState.value.error).signedOut, "found on coming back")
        }

    // ---------- the guards ----------

    @Test
    fun `gone offline with a sheet open - confirming sends nothing`() =
        runViewModelTest {
            val connectivity = FakeConnectivity()
            val repo = repository(Server())
            val moving = open(repo, connectivity)
            moving.select(OCT_17)
            moving.reviewMove()
            val cancelling = open(repo, connectivity)
            cancelling.openCancel()
            connectivity.online.value = false
            advanceUntilIdle()
            assertNotNull(moving.uiState.value.moveSheet)
            assertNotNull(cancelling.uiState.value.cancelSheet)
            moving.confirmMove()
            cancelling.confirmCancel()
            advanceUntilIdle()
            assertTrue(repo.choiceAnswers.isEmpty())
        }

    @Test
    fun `an answer on its way - the sheet does not close - and is not sent twice`() =
        runViewModelTest {
            val answered = CompletableDeferred<Unit>()
            val server =
                Server().apply {
                    answer = {
                        answered.await()
                        AppResult.Success(DateChoiceFixtures.moved())
                    }
                }
            val moveRepo = repository(server)
            val moving = open(moveRepo)
            move(moving)
            moving.dismissMove()
            moving.confirmMove()
            advanceUntilIdle()
            assertEquals(
                true,
                moving.uiState.value.moveSheet
                    ?.sending,
            )
            assertEquals(1, moveRepo.choiceAnswers.size)

            val cancelRepo = repository(server)
            val cancelling = open(cancelRepo)
            cancel(cancelling)
            cancelling.dismissCancel()
            cancelling.confirmCancel()
            advanceUntilIdle()
            assertEquals(
                true,
                cancelling.uiState.value.cancelSheet
                    ?.sending,
            )
            assertEquals(1, cancelRepo.choiceAnswers.size)
            answered.complete(Unit)
            advanceUntilIdle()
        }

    @Test
    fun `an answer that did not go through - the time running out is still watched`() =
        runViewModelTest {
            val start = Instant.parse("2026-10-06T17:58:30+03:00")
            val server = Server().apply { answer = { api(ApiErrorCodes.RATE_LIMITED, status = 429) } }
            val vm = DateChoiceViewModel(ref, repository(server, clock = { start + currentTime.milliseconds }))
            runCurrent()
            vm.openCancel()
            vm.confirmCancel()
            runCurrent()
            assertNotNull(vm.uiState.value.cancelSheet)
            server.choice = AppResult.Success(DateChoiceFixtures.choice(state = "CLOSED", refund = null))
            advanceTimeBy(2.minutes)
            runCurrent()
            assertEquals(DateChoicePage.Closed(null), vm.uiState.value.page)
        }

    @Test
    fun `the time running out during a full read does not leave the skeleton standing`() =
        runViewModelTest {
            val start = Instant.parse("2026-10-06T17:58:30+03:00")
            val server = Server()
            server.answer = {
                choice = AppResult.Failure(AppError.Network)
                AppResult.Failure(AppError.Network)
            }
            val repo = repository(server, clock = { start + currentTime.milliseconds })
            val vm = DateChoiceViewModel(ref, repo)
            runCurrent()
            vm.openCancel()
            vm.confirmCancel()
            runCurrent()
            val answered = CompletableDeferred<Unit>()
            repo.dateChoice = {
                answered.await()
                AppResult.Failure(AppError.Network)
            }
            vm.dismissCancel()
            advanceTimeBy(5.minutes)
            assertTrue(vm.uiState.value.isLoading)
            answered.complete(Unit)
            advanceUntilIdle()
            assertFalse(vm.uiState.value.isLoading)
            assertEquals(AppError.Network, vm.uiState.value.error)
        }

    // ---------- the ticket ----------

    /** Back (not "Open my booking") from a page that could not read the booking: the ticket under it is still the old one. */
    @Test
    fun `back on the ticket after its code was forgotten - with no signal it does not stand on screen`() =
        runViewModelTest {
            suspend fun back(
                kept: BookingDto,
                forgotten: Boolean,
                keptSince: BookingDto = kept,
                newCode: String? = null,
            ): BoardingCode {
                val code =
                    BookingFixtures.ticketCode().copy(
                        validFrom = "2026-10-10T00:00:00+03:00",
                        validUntil = "2026-10-11T00:00:00+03:00",
                    )
                val repo = repository(Server().apply { booking = kept })
                repo.ticket = { AppResult.Success(code) }
                repo.savedTicket = { code }
                repo.keptBooking = { KeptBooking(kept, DateChoiceFixtures.BEFORE_DEADLINE) }
                val vm = BookingConfirmedViewModel(ref, repo, offersCancel = true)
                advanceUntilIdle()
                assertIs<BoardingCode.Shown>(vm.uiState.value.boarding)
                if (forgotten) repo.savedTicket = { newCode?.let { code.copy(qrPayload = it) } }
                repo.keptBooking = { KeptBooking(keptSince, DateChoiceFixtures.BEFORE_DEADLINE) }
                repo.bookingByRef = { AppResult.Failure(AppError.Network) }
                repo.ticket = { AppResult.Failure(AppError.Network) }
                vm.refresh()
                advanceUntilIdle()
                return vm.uiState.value.boarding
            }
            assertIs<BoardingCode.Failed>(back(DateChoiceFixtures.asked(), forgotten = true))
            val before = DateChoiceFixtures.asked().copy(dateChoice = null)
            assertIs<BoardingCode.Failed>(back(before, forgotten = true, keptSince = DateChoiceFixtures.asked()), "opened before the ask")
            assertIs<BoardingCode.Shown>(back(DateChoiceFixtures.asked(), forgotten = false))
            val replaced = back(DateChoiceFixtures.asked(), forgotten = true, newCode = "BUS-2")
            assertEquals("BUS-2", assertIs<BoardingCode.Shown>(replaced).code.qrPayload, "fetched by My trips since: that one")
            assertIs<BoardingCode.Shown>(back(DateChoiceFixtures.asked().copy(dateChoice = null), forgotten = true), "not asked: as before")
        }

    @Test
    fun `the ticket says an answer is awaited - until its time is over by the server's clock`() =
        runViewModelTest {
            suspend fun details(now: Instant): BookingConfirmedUiState {
                val vm = BookingConfirmedViewModel(ref, repository(Server(), clock = { now }), offersCancel = true)
                advanceUntilIdle()
                return vm.uiState.value
            }
            assertNotNull(details(DateChoiceFixtures.BEFORE_DEADLINE).openChoice)
            val late = details(DateChoiceFixtures.AFTER_DEADLINE)
            assertNull(late.openChoice)
            assertNotNull(late.booking)
        }

    /** The booking may come before the code, whose answer is what tells the server's time. */
    @Test
    fun `a phone running fast does not hide the open question once the code's answer told the time`() =
        runViewModelTest {
            var now = DateChoiceFixtures.AFTER_DEADLINE
            val repo = repository(Server(), clock = { now })
            val ticket = repo.ticket
            val answered = CompletableDeferred<Unit>()
            repo.ticket = {
                answered.await()
                now = DateChoiceFixtures.BEFORE_DEADLINE
                ticket(it)
            }
            val vm = BookingConfirmedViewModel(ref, repo, offersCancel = true)
            runCurrent()
            assertNull(vm.uiState.value.openChoice)

            answered.complete(Unit)
            advanceUntilIdle()
            assertNotNull(vm.uiState.value.openChoice)
        }

    @Test
    fun `back on the ticket after a move with no signal - the new date - never the old code`() =
        runViewModelTest {
            val server = Server()
            var kept = DateChoiceFixtures.asked()
            val repo = repository(server)
            repo.keptBooking = { KeptBooking(kept, DateChoiceFixtures.BEFORE_DEADLINE) }
            val vm = BookingConfirmedViewModel(ref, repo, offersCancel = true)
            advanceUntilIdle()
            assertEquals(
                LocalDate(2026, 10, 10),
                vm.uiState.value.booking
                    ?.date,
            )

            kept = DateChoiceFixtures.moved()
            repo.savedTicket = { null }
            repo.bookingByRef = { AppResult.Failure(AppError.Network) }
            repo.ticket = { AppResult.Failure(AppError.Network) }
            vm.refresh()
            advanceUntilIdle()
            val state = vm.uiState.value
            assertEquals(LocalDate(2026, 10, 17), state.booking?.date)
            assertEquals(LocalDate(2026, 10, 17), state.movedTo)
            assertIs<BoardingCode.Failed>(state.boarding)
            assertNull(state.openChoice)
        }

    private companion object {
        /** Around [DateChoiceFixtures.movedChoice]'s answer, by the server's clock. */
        val BEFORE_THE_ANSWER: Instant = Instant.parse("2026-10-05T11:00:00+03:00")
        val AFTER_THE_ANSWER: Instant = Instant.parse("2026-10-05T13:00:00+03:00")
    }
}
