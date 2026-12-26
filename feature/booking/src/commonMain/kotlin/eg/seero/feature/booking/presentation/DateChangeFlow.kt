package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.booking.data.BookingRepository
import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.BookingDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Instant

/**
 * "Change date" on a booking's details (MR-M1): the options read, the two-step sheet and the refusals, on the details'
 * own state ([ui], [BookingConfirmedViewModel]'s one `StateFlow`). Kept out of the view model so it stays readable;
 * the view model's public methods call these. [refresh] reads the page again quietly; [moved] puts the booking answered
 * (or found moved) on the ticket with its new code, stopping the page's reads first.
 */
internal class DateChangeFlow(
    private val ref: String,
    private val repository: BookingRepository,
    private val scope: CoroutineScope,
    private val ui: MutableStateFlow<BookingConfirmedUiState>,
    private val refresh: () -> Unit,
    private val moved: suspend (BookingDto) -> Unit,
) {
    /** The options read under way, for [moved] to stop and wait for before the old code is forgotten. */
    var optionsJob: Job? = null
        private set

    /**
     * Whether [booking] may move, read on the details only and only for a confirmed booking (no other can move, and the
     * route is the account's). A failed read offers nothing and keeps what was offered; an open sheet is left alone (it
     * reads its own after a refusal).
     */
    fun loadOptions(booking: BookingDto) {
        if (booking.ticketState != TicketState.Confirmed) {
            optionsJob?.cancel()
            ui.update { it.copy(dateOffer = DateChangeOffer.None) }
            return
        }
        if (ui.value.dateSheet != null) return
        optionsJob?.cancel()
        optionsJob =
            scope.launch {
                val options = (repository.dateChangeOptions(ref) as? AppResult.Success)?.data ?: return@launch
                ui.update { if (it.dateSheet == null) it.copy(dateOffer = options.offer(booking.dateCalledOff == true)) else it }
            }
    }

    /** "Change date": the sheet on the dates offered, none picked. Offline it is disabled, never queued (MO-M3). */
    fun open() {
        val now = ui.value
        val options = (now.dateOffer as? DateChangeOffer.Open)?.options ?: return
        if (now.offline || now.dateSheet != null) return
        ui.update { it.copy(dateSheet = DateSheet(options)) }
    }

    fun select(departureId: String) =
        updateDateSheet { if (it.sending || it.problem is DateProblem.Refused) it else it.copy(selectedId = departureId, problem = null) }

    /**
     * The picker's "Continue": the confirm step for the date picked. Whether free cancellation would already be over there
     * is judged now by the server-corrected clock, never the phone's own.
     */
    fun review() {
        val sheet = ui.value.dateSheet ?: return
        if (!sheet.canReview || sheet.stage != DateSheetStage.Pick) return
        val pickedId = sheet.selectedId
        scope.launch {
            val now = repository.ticketClock(ref)
            val ended = sheet.deadlineAfter?.let(::instantOrNull)?.let { it <= now } ?: false
            updateDateSheet {
                if (it.selectedId == pickedId && it.stage == DateSheetStage.Pick && !it.sending) {
                    it.copy(stage = DateSheetStage.Confirm, deadlineEnded = ended, problem = null)
                } else {
                    it
                }
            }
        }
    }

    /** The confirm step's "Pick another date": back to the picker, the date still picked. */
    fun backToPick() = updateDateSheet { if (it.sending) it else it.copy(stage = DateSheetStage.Pick, problem = null) }

    /** Back, a swipe, "Keep my date": closed unless a move is on its way. */
    fun dismiss() {
        val sheet = ui.value.dateSheet ?: return
        if (sheet.sending) return
        ui.update { it.copy(dateSheet = null) }
        // After a "no" or no clear answer, the booking and its options as they are now (the entry may go, the date may
        // have moved after all): never the old date passed off as current (MR-W1 review).
        if (sheet.problem is DateProblem.Refused || sheet.problem == DateProblem.Unclear) refresh()
    }

    /**
     * The confirm step's "Move my booking": `changeMyBookingDate` with the date picked, as it was shown. Done → the ticket is
     * the booking answered, with its new code. Sending the same date again (after no clear answer) is safe: the server
     * answers a booking already there unchanged, which reads as done too.
     */
    fun confirm() {
        val now = ui.value
        if (now.offline) return
        val sheet = now.dateSheet ?: return
        val target = sheet.selected ?: return
        if (!sheet.canConfirm) return
        updateDateSheet { it.copy(sending = true, problem = null) }
        scope.launch {
            when (val result = repository.changeDate(ref, target.id, target.date)) {
                is AppResult.Success -> moved(result.data)
                is AppResult.Failure -> dateChangeFailed(result.error, target)
            }
        }
    }

    private suspend fun dateChangeFailed(
        error: AppError,
        target: BookingDepartureDto,
    ) {
        when (val problem = error.dateProblem()) {
            DateProblem.Unclear -> dateChangeUnclear(target)
            DateProblem.Stale, DateProblem.Full -> {
                // The booking and the dates both changed under the sheet, or the date filled: read both again (MR-W1
                // review: re-reading the dates alone left the page's own date stale) and pick again.
                refresh()
                rereadDates(problem)
            }
            is DateProblem.Refused -> {
                refresh()
                if (problem.mayBeTheDate) {
                    // Review #1: CUTOFF_PASSED / DEPARTURE_NOT_OPEN / NOT_FOUND may be about the date picked only: the
                    // options say whether the booking can still move (back to the picker) or not (their reason, "OK" only).
                    rereadDates(DateProblem.Unavailable)
                } else {
                    updateDateSheet { it.copy(sending = false, stage = DateSheetStage.Pick, problem = problem) }
                }
            }
            DateProblem.Unavailable, DateProblem.NotMoved -> Unit
            is DateProblem.Failed -> updateDateSheet { it.copy(sending = false, problem = problem) }
        }
    }

    /**
     * No clear answer: it may have moved. The options say where it stands (`currentDepartureId`, which tells two buses of
     * one date apart, and is read whatever the server's version): on [target] → done, read the booking on its new date. Still on another → it did not move (review
     * #4), "Try again" is safe. No answer again → "couldn't tell", "Try again" sends the same date, and the page is read
     * again on closing.
     */
    private suspend fun dateChangeUnclear(target: BookingDepartureDto) {
        val options = (repository.dateChangeOptions(ref) as? AppResult.Success)?.data
        if (options == null) {
            updateDateSheet { it.copy(sending = false, problem = DateProblem.Unclear) }
            return
        }
        if (options.currentDepartureId != target.id) {
            updateDateSheet { it.copy(sending = false, problem = DateProblem.NotMoved) }
            return
        }
        when (val booking = repository.bookingByRef(ref)) {
            is AppResult.Success -> moved(booking.data)
            is AppResult.Failure -> {
                // Moved, but the booking could not be read: its old code must not stand, and the page reads it again.
                repository.forgetTicket(ref)
                ui.update { it.copy(dateSheet = null, boarding = BoardingCode.Loading, movedTo = target.date) }
                refresh()
            }
        }
    }

    /** The options read again into the open sheet after [problem]; the date picked kept only if still offered on its day. */
    private suspend fun rereadDates(problem: DateProblem) {
        val fresh = (repository.dateChangeOptions(ref) as? AppResult.Success)?.data
        if (fresh == null) {
            updateDateSheet { it.copy(sending = false, stage = DateSheetStage.Pick, problem = problem) }
            return
        }
        val calledOff = ui.value.booking?.dateCalledOff == true
        ui.update { it.copy(dateOffer = fresh.offer(calledOff)) }
        updateDateSheet { sheet ->
            when (val offer = fresh.offer(calledOff)) {
                is DateChangeOffer.Open ->
                    sheet.copy(
                        options = offer.options,
                        selectedId = fresh.keepPicked(sheet.selected),
                        stage = DateSheetStage.Pick,
                        sending = false,
                        problem = problem,
                    )
                // It can no longer move at all (or no date has room now): say why, nothing left to pick.
                DateChangeOffer.NoDates ->
                    sheet.copy(options = fresh, selectedId = null, stage = DateSheetStage.Pick, sending = false, problem = problem)
                is DateChangeOffer.Blocked ->
                    sheet.copy(stage = DateSheetStage.Pick, sending = false, problem = DateProblem.Refused(offer.reason))
                DateChangeOffer.None ->
                    sheet.copy(stage = DateSheetStage.Pick, sending = false, problem = DateProblem.Refused(fresh.reason))
            }
        }
    }

    private fun updateDateSheet(change: (DateSheet) -> DateSheet) {
        ui.update { now -> now.dateSheet?.let { now.copy(dateSheet = change(it)) } ?: now }
    }
}

/** An ISO-8601 instant from the server, or null when it does not parse (then nothing is judged from it). */
internal fun instantOrNull(iso: String): Instant? =
    try {
        Instant.parse(iso)
    } catch (_: IllegalArgumentException) {
        null
    }
