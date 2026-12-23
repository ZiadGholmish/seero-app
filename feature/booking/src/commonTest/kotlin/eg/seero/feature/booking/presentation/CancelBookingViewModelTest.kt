package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.data.RecordingTicketCodes
import eg.seero.feature.booking.model.BookingCancellationQuoteDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.TicketCodeDto
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The traveller's own cancel from the booking's details (M6-M1, `cancelBooking` M6-B10), one test per outcome: the quote
 * offered only on a confirmed booking, one key per opening reused on a retry, an unclear answer settled by reading the
 * booking again, a "no" that changes nothing, and the kept boarding code forgotten once it is done.
 */
class CancelBookingViewModelTest {
    private val ref = "BRL-7K4M2X9P"
    private val confirmed = BookingFixtures.heldBooking(status = "CONFIRMED", method = "card")
    private val cancelled =
        BookingFixtures.heldBooking(status = "CANCELLED", method = "card").copy(cancellation = BookingFixtures.cancellation())

    private var keys = 0

    private fun vm(repository: FakeBookingRepository) = BookingConfirmedViewModel(ref, repository, newKey = { "key-${++keys}" })

    private fun repository(
        booking: () -> AppResult<BookingDto> = { AppResult.Success(confirmed) },
        quote: () -> AppResult<BookingCancellationQuoteDto> = { AppResult.Success(BookingFixtures.quote()) },
        cancel: suspend (String, String) -> AppResult<BookingDto> = { _, _ -> AppResult.Success(cancelled) },
    ) = FakeBookingRepository(bookingByRef = { booking() }, cancellationQuote = { quote() }, cancel = cancel)

    @Test
    fun `a confirmed booking is offered the server's quote - any other none`() =
        runViewModelTest {
            val vm = vm(repository())
            advanceUntilIdle()
            assertEquals(CancelOffer.Quoted(BookingFixtures.quote()), vm.uiState.value.cancelOffer)

            val past = repository(booking = { AppResult.Success(BookingFixtures.heldBooking(status = "COMPLETED")) })
            vm(past)
            advanceUntilIdle()
            assertTrue(past.quoteReads.isEmpty(), "only a confirmed booking can be cancelled by its traveller")
        }

    @Test
    fun `a quote that cannot be read offers nothing and leaves the ticket alone`() =
        runViewModelTest {
            val vm = vm(repository(quote = { AppResult.Failure(AppError.Network) }))
            advanceUntilIdle()

            assertEquals(CancelOffer.None, vm.uiState.value.cancelOffer)
            assertEquals(confirmed, vm.uiState.value.booking)
            assertIs<BoardingCode.Shown>(vm.uiState.value.boarding)
            assertNull(vm.uiState.value.error)
        }

    @Test
    fun `MS-B1b - a booking sold with no free cancellation - the details and the sheet say so - never the payment time as a deadline`() =
        runViewModelTest {
            val noFree = BookingFixtures.quote(tier = "NONE", suggested = 0, freeCancellation = false)
            val vm = vm(repository(quote = { AppResult.Success(noFree) }))
            advanceUntilIdle()

            val offered = assertIs<CancelOffer.Quoted>(vm.uiState.value.cancelOffer).quote
            assertEquals(CancelDeadline.NoFreeCancellation, offered.cancelDeadline)

            vm.openCancel()
            advanceUntilIdle()
            val sheet = assertNotNull(vm.uiState.value.cancelSheet)
            assertEquals(CancelDeadline.NoFreeCancellation, sheet.quote.cancelDeadline)
            assertTrue(sheet.canConfirm, "no free cancellation still lets the traveller cancel, for no refund")
        }

    @Test
    fun `opening reads the quote again before it can be confirmed`() =
        runViewModelTest {
            var quote = BookingFixtures.quote()
            val repository = repository(quote = { AppResult.Success(quote) })
            val vm = vm(repository)
            advanceUntilIdle()

            // The free-cancellation deadline passed while the page was open: the sheet shows the server's new answer.
            quote = BookingFixtures.quote(tier = "NONE", suggested = 0)
            vm.openCancel()
            assertTrue(assertNotNull(vm.uiState.value.cancelSheet).checking)
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.cancelSheet)
            assertEquals(quote, sheet.quote)
            assertTrue(sheet.canConfirm)
            assertEquals(2, repository.quoteReads.size)
        }

    @Test
    fun `confirmed - the server's booking is shown and the kept code forgotten`() =
        runViewModelTest {
            val repository = repository()
            val vm = vm(repository)
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(cancelled, state.booking)
            assertNull(state.cancelSheet)
            assertEquals(CancelOffer.None, state.cancelOffer)
            assertEquals(BoardingCode.None, state.boarding)
            assertEquals(listOf(ref to "key-1"), repository.cancels)
            assertTrue(ref in repository.forgottenTickets)
        }

    /**
     * M6-M1 review #1: a code read (a return to the page) gets its answer while the cancel is on its way, and starts saving
     * the code. The cancel's done waits for that read to finish before it forgets, so the forget is written after the
     * save, and the store holds no code for the cancelled booking.
     */
    @Test
    fun `a code read answering during the cancel is waited for - the forget is written after its save - no code kept`() =
        runViewModelTest {
            val store = RecordingTicketCodes()
            val late = CompletableDeferred<AppResult<TicketCodeDto>>()
            var reads = 0
            val repository =
                FakeBookingRepository(
                    bookingByRef = { AppResult.Success(confirmed) },
                    cancellationQuote = { AppResult.Success(BookingFixtures.quote()) },
                    ticket = { if (++reads == 1) AppResult.Success(BookingFixtures.ticketCode()) else late.await() },
                    cancel = { _, _ ->
                        // The page's code read gets its answer now and starts saving it, before the cancel's own answer.
                        late.complete(AppResult.Success(BookingFixtures.ticketCode()))
                        yield()
                        AppResult.Success(cancelled)
                    },
                    store = store,
                )
            val vm = vm(repository)
            advanceUntilIdle()

            vm.refresh() // a return to the page: its code read hangs until the cancel
            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()

            assertNull(store.codes[ref], "a cancelled booking's code is not kept on the phone")
            assertEquals("remove $ref", store.log.last(), "the forget is written last")
            assertEquals(0, store.savesInFlightAtRemove.last(), "the code read had finished saving before the forget")
            assertEquals(BoardingCode.None, vm.uiState.value.boarding)
            assertEquals(cancelled, vm.uiState.value.booking)
        }

    @Test
    fun `no clear answer - the booking says it was cancelled - shown as done`() =
        runViewModelTest {
            var booking: BookingDto = confirmed
            val repository =
                repository(booking = { AppResult.Success(booking) }, cancel = { _, _ ->
                    booking = cancelled // it went through; the answer was lost
                    AppResult.Failure(AppError.Timeout)
                })
            val vm = vm(repository)
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()

            assertEquals(cancelled, vm.uiState.value.booking)
            assertNull(vm.uiState.value.cancelSheet)
            assertTrue(ref in repository.forgottenTickets)
        }

    @Test
    fun `no clear answer - still confirmed - says so and Try again sends the same key`() =
        runViewModelTest {
            var answer: AppResult<BookingDto> = AppResult.Failure(AppError.Network)
            val repository = repository(cancel = { _, _ -> answer })
            val vm = vm(repository)
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()
            val sheet = assertNotNull(vm.uiState.value.cancelSheet)
            assertEquals(CancelProblem.Unclear, sheet.problem)
            assertTrue(sheet.canConfirm)

            answer = AppResult.Success(cancelled)
            vm.confirmCancel()
            advanceUntilIdle()

            assertEquals(listOf(ref to "key-1", ref to "key-1"), repository.cancels)
            assertEquals(cancelled, vm.uiState.value.booking)
        }

    @Test
    fun `a server error is no clear answer either`() =
        runViewModelTest {
            val error = AppError.Api(code = ApiErrorCodes.INTERNAL_ERROR, message = null, httpStatus = 500)
            val vm = vm(repository(cancel = { _, _ -> AppResult.Failure(error) }))
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()

            assertEquals(
                CancelProblem.Unclear,
                vm.uiState.value.cancelSheet
                    ?.problem,
            )
        }

    @Test
    fun `the departure started - nothing changed - says why and reads the booking again on close`() =
        runViewModelTest {
            val started = refusal(ApiErrorReasons.DEPARTURE_STARTED)
            val repository = repository(cancel = { _, _ -> AppResult.Failure(started) })
            val vm = vm(repository)
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()

            val sheet = assertNotNull(vm.uiState.value.cancelSheet)
            assertEquals(CancelProblem.Refused(ApiErrorReasons.DEPARTURE_STARTED), sheet.problem)
            assertTrue(!sheet.canConfirm, "a no is final: nothing left to confirm")
            assertEquals(confirmed, vm.uiState.value.booking)

            val quotesBefore = repository.quoteReads.size
            vm.dismissCancel()
            advanceUntilIdle()
            assertNull(vm.uiState.value.cancelSheet)
            assertTrue(repository.quoteReads.size > quotesBefore, "the button follows the server's quote again")
        }

    @Test
    fun `not cancellable - the same`() =
        runViewModelTest {
            val vm = vm(repository(cancel = { _, _ -> AppResult.Failure(refusal(ApiErrorReasons.BOOKING_NOT_CANCELLABLE)) }))
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()

            assertEquals(
                CancelProblem.Refused(ApiErrorReasons.BOOKING_NOT_CANCELLABLE),
                vm.uiState.value.cancelSheet
                    ?.problem,
            )
        }

    @Test
    fun `the fresh quote says no - the sheet says why and sends nothing`() =
        runViewModelTest {
            var quote = BookingFixtures.quote()
            val repository = repository(quote = { AppResult.Success(quote) })
            val vm = vm(repository)
            advanceUntilIdle()

            quote = BookingFixtures.quote(cancellable = false, tier = "NONE", suggested = 0, reason = ApiErrorReasons.DEPARTURE_STARTED)
            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()

            assertEquals(
                CancelProblem.Refused(ApiErrorReasons.DEPARTURE_STARTED),
                vm.uiState.value.cancelSheet
                    ?.problem,
            )
            assertTrue(repository.cancels.isEmpty())
        }

    @Test
    fun `the fresh quote cannot be read - Try again reads it - never sends on the old one`() =
        runViewModelTest {
            var quote: AppResult<BookingCancellationQuoteDto> = AppResult.Success(BookingFixtures.quote())
            val repository = repository(quote = { quote })
            val vm = vm(repository)
            advanceUntilIdle()

            quote = AppResult.Failure(AppError.Network)
            vm.openCancel()
            advanceUntilIdle()
            assertIs<CancelProblem.QuoteFailed>(
                vm.uiState.value.cancelSheet
                    ?.problem,
            )

            quote = AppResult.Success(BookingFixtures.quote())
            vm.confirmCancel()
            advanceUntilIdle()

            assertTrue(repository.cancels.isEmpty(), "the press read the quote again; it sent no cancel")
            assertNull(
                vm.uiState.value.cancelSheet
                    ?.problem,
            )
            assertTrue(assertNotNull(vm.uiState.value.cancelSheet).canConfirm)
        }

    @Test
    fun `the key named another booking - nothing happened - the next try takes a new key`() =
        runViewModelTest {
            var first = true
            val repository =
                repository(cancel = { _, _ ->
                    if (first) {
                        first = false
                        AppResult.Failure(refusal(ApiErrorReasons.IDEMPOTENCY_KEY_REUSED))
                    } else {
                        AppResult.Success(cancelled)
                    }
                })
            val vm = vm(repository)
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()
            assertIs<CancelProblem.Failed>(
                vm.uiState.value.cancelSheet
                    ?.problem,
            )
            vm.confirmCancel()
            advanceUntilIdle()

            assertEquals(listOf(ref to "key-1", ref to "key-2"), repository.cancels)
            assertEquals(cancelled, vm.uiState.value.booking)
        }

    @Test
    fun `too many tries - its own message - the same key next time`() =
        runViewModelTest {
            val limited = AppError.Api(code = ApiErrorCodes.RATE_LIMITED, message = null, httpStatus = 429)
            var answer: AppResult<BookingDto> = AppResult.Failure(limited)
            val repository = repository(cancel = { _, _ -> answer })
            val vm = vm(repository)
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()
            assertEquals(
                CancelProblem.Failed(limited),
                vm.uiState.value.cancelSheet
                    ?.problem,
            )

            answer = AppResult.Success(cancelled)
            vm.confirmCancel()
            advanceUntilIdle()
            assertEquals(listOf(ref to "key-1", ref to "key-1"), repository.cancels)
        }

    @Test
    fun `each opening has its own key - closing drops it`() =
        runViewModelTest {
            val repository = repository(cancel = { _, _ -> AppResult.Failure(AppError.Api(ApiErrorCodes.RATE_LIMITED, null, 429)) })
            val vm = vm(repository)
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()
            vm.dismissCancel()
            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()

            assertEquals(listOf(ref to "key-1", ref to "key-2"), repository.cancels)
        }

    @Test
    fun `the sheet stays while the cancel is on its way`() =
        runViewModelTest {
            val answer = CompletableDeferred<AppResult<BookingDto>>()
            val vm = vm(repository(cancel = { _, _ -> answer.await() }))
            advanceUntilIdle()

            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()
            vm.dismissCancel()
            assertTrue(assertNotNull(vm.uiState.value.cancelSheet).sending, "no swipe away mid-cancel")

            answer.complete(AppResult.Success(cancelled))
            advanceUntilIdle()
            assertNull(vm.uiState.value.cancelSheet)
        }

    @Test
    fun `no cancel is offered on a quote that says no - opening does nothing`() =
        runViewModelTest {
            val no = BookingFixtures.quote(cancellable = false, reason = ApiErrorReasons.BOOKING_NOT_CANCELLABLE)
            val vm = vm(repository(quote = { AppResult.Success(no) }))
            advanceUntilIdle()

            vm.openCancel()
            assertNull(vm.uiState.value.cancelSheet)
        }

    /** Review #4: the page straight after paying offers no cancel, so it does not read the rate-limited quote. */
    @Test
    fun `the just-paid page reads no quote`() =
        runViewModelTest {
            val repository = repository()
            val vm = BookingConfirmedViewModel(ref, repository, offersCancel = false)
            advanceUntilIdle()

            assertTrue(repository.quoteReads.isEmpty())
            assertEquals(CancelOffer.None, vm.uiState.value.cancelOffer)
        }

    /** Review #3: cancelled meanwhile (staff, another phone): the sheet's fresh quote says so, and it is shown as done. */
    @Test
    fun `cancelled meanwhile - the fresh quote says so - shown as done - not as cannot be cancelled`() =
        runViewModelTest {
            var quote = BookingFixtures.quote()
            var booking: BookingDto = confirmed
            val repository = repository(booking = { AppResult.Success(booking) }, quote = { AppResult.Success(quote) })
            val vm = vm(repository)
            advanceUntilIdle()

            quote = BookingFixtures.quote(cancellable = false).copy(status = "CANCELLED")
            booking = cancelled
            vm.openCancel()
            advanceUntilIdle()

            assertNull(vm.uiState.value.cancelSheet)
            assertEquals(cancelled, vm.uiState.value.booking)
            assertTrue(repository.cancels.isEmpty())
            assertTrue(ref in repository.forgottenTickets)
        }

    /** Review #5: after "couldn't tell" the quote is read again; it changed (the deadline passed), so it is shown first. */
    @Test
    fun `try again after no clear answer - a changed quote is shown to confirm again - with the same key`() =
        runViewModelTest {
            var quote = BookingFixtures.quote()
            var answer: AppResult<BookingDto> = AppResult.Failure(AppError.Network)
            val repository = repository(quote = { AppResult.Success(quote) }, cancel = { _, _ -> answer })
            val vm = vm(repository)
            advanceUntilIdle()
            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()
            assertEquals(
                CancelProblem.Unclear,
                vm.uiState.value.cancelSheet
                    ?.problem,
            )

            quote = BookingFixtures.quote(tier = "NONE", suggested = 0)
            vm.confirmCancel()
            advanceUntilIdle()
            val sheet = assertNotNull(vm.uiState.value.cancelSheet)
            assertEquals(quote, sheet.quote, "the new refund is shown before anything is sent")
            assertNull(sheet.problem)
            assertEquals(1, repository.cancels.size)

            answer = AppResult.Success(cancelled)
            vm.confirmCancel()
            advanceUntilIdle()
            assertEquals(listOf(ref to "key-1", ref to "key-1"), repository.cancels)
        }

    /** Review #5: the retry's fresh quote says it was cancelled after all (the lost answer was a yes): done, no resend. */
    @Test
    fun `try again after no clear answer - the quote says cancelled - done without sending again`() =
        runViewModelTest {
            var quote = BookingFixtures.quote()
            var booking: BookingDto = confirmed
            val repository =
                repository(
                    booking = { AppResult.Success(booking) },
                    quote = { AppResult.Success(quote) },
                    cancel = { _, _ -> AppResult.Failure(AppError.Network) },
                )
            val vm = vm(repository)
            advanceUntilIdle()
            vm.openCancel()
            advanceUntilIdle()
            vm.confirmCancel()
            advanceUntilIdle()

            // The re-read right after the lost answer still saw it confirmed; by the retry the server has it cancelled.
            quote = BookingFixtures.quote(cancellable = false).copy(status = "CANCELLED")
            booking = cancelled
            vm.confirmCancel()
            advanceUntilIdle()

            assertEquals(1, repository.cancels.size)
            assertEquals(cancelled, vm.uiState.value.booking)
            assertNull(vm.uiState.value.cancelSheet)
        }

    private fun refusal(reason: String) = AppError.Api(code = ApiErrorCodes.CONFLICT, message = null, httpStatus = 409, reason = reason)
}
