package eg.seero.feature.booking.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.network.Connectivity
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.localization.unreachable
import eg.seero.core.network.ApiErrorCodes
import eg.seero.feature.booking.data.BookingRepository
import eg.seero.feature.booking.model.AnswerDateChoiceRequest
import eg.seero.feature.booking.model.BookingDateChoiceDto
import eg.seero.feature.booking.model.BookingDto
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

internal data class DateChoiceUiState(
    val isLoading: Boolean = true,
    val page: DateChoicePage? = null,
    /** The booking the choice is about, for the trip's name, the date it is on and the party; null when it could not be read. */
    val booking: BookingDto? = null,
    /** The choice could not be read: the page is only this and "Try again". */
    val error: AppError? = null,
    /** No connection: nothing is sent, nor kept to send later. */
    val offline: Boolean = false,
    val selectedId: String? = null,
    val notice: DateChoiceNotice? = null,
    /** The confirm step of a move: "Change date"'s own sheet, always at its confirm stage here. */
    val moveSheet: DateSheet? = null,
    val cancelSheet: ChoiceCancelSheet? = null,
) {
    val sending: Boolean get() = moveSheet?.sending == true || cancelSheet?.sending == true
    val sheetOpen: Boolean get() = moveSheet != null || cancelSheet != null
}

/**
 * The choice when a date has too few bookings (ML-M1). One rule for every answer that is not a plain yes: the choice is
 * read again and its state is the page, so the page never says something the server does not.
 *
 * - **A lost response**: read again. Answered as sent → done, and the kept code is forgotten here ([show]), since the
 *   repository never saw the answer. Still open → it was not taken; "Move my booking" sends the same answer (the route is idempotent
 *   by its body, without a key). Not readable → "couldn't tell", and the same answer again is safe.
 * - **Another answer first, time over, not asked**: whatever the choice now reads.
 * - **The date filled, closed or changed**: the dates offered now, the pick kept only if it still stands on its day.
 */
internal class DateChoiceViewModel(
    private val ref: String,
    private val repository: BookingRepository,
    private val connectivity: Connectivity = Connectivity.AlwaysOnline,
) : ViewModel() {
    private val _uiState = MutableStateFlow(DateChoiceUiState(offline = !connectivity.online.value))
    val uiState: StateFlow<DateChoiceUiState> = _uiState.asStateFlow()

    private var readJob: Job? = null
    private var deadlineJob: Job? = null

    init {
        load()
        viewModelScope.launch {
            connectivity.online.collect { online ->
                val wasOffline = _uiState.value.offline
                _uiState.update { it.copy(offline = !online) }
                if (online && wasOffline) {
                    if (_uiState.value.error?.unreachable == true) load() else refresh()
                }
            }
        }
    }

    fun load() {
        readJob?.cancel()
        // The time running out meanwhile would replace this read with a quiet one, whose failure leaves the skeleton standing.
        deadlineJob?.cancel()
        _uiState.update { it.copy(isLoading = true, error = null) }
        readJob = viewModelScope.launch { read(notice = _uiState.value.notice, quiet = false) }
    }

    /**
     * Back in front: read again without a skeleton. An answer on its way, or a sheet being read, is left alone. With an error
     * on screen it is the full [load]: signed out, this is the way back from signing in.
     */
    fun refresh() {
        val state = _uiState.value
        if (state.isLoading || state.sending || state.sheetOpen) return
        if (state.error != null) return load()
        if (state.page !is DateChoicePage.Open) return
        reread()
    }

    private fun reread() {
        readJob?.cancel()
        readJob = viewModelScope.launch { read(notice = _uiState.value.notice, quiet = true) }
    }

    fun select(departureId: String) {
        _uiState.update { it.copy(selectedId = departureId, notice = null) }
    }

    /** "Continue": what moving to the picked date means, to confirm. The deadline is judged by the server-corrected clock. */
    fun reviewMove() {
        val state = _uiState.value
        val options = (state.page as? DateChoicePage.Open)?.choice?.move ?: return
        val sheet = DateSheet(options = options, selectedId = state.selectedId, stage = DateSheetStage.Confirm)
        if (state.offline || sheet.selected == null) return
        viewModelScope.launch {
            val now = repository.ticketClock(ref)
            val ended = sheet.deadlineAfter?.let(::instantOrNull)?.let { it <= now } ?: false
            _uiState.update {
                if (it.selectedId == sheet.selectedId && it.page == state.page && !it.sheetOpen) {
                    it.copy(moveSheet = sheet.copy(deadlineEnded = ended), notice = null)
                } else {
                    it
                }
            }
        }
    }

    fun dismissMove() {
        val sheet = _uiState.value.moveSheet ?: return
        if (sheet.sending) return
        _uiState.update { it.copy(moveSheet = null) }
        // It may have moved after all: never leave the old page standing as current.
        if (sheet.problem == DateProblem.Unclear) load()
    }

    fun confirmMove() {
        val state = _uiState.value
        val choice = (state.page as? DateChoicePage.Open)?.choice ?: return
        val sheet = state.moveSheet ?: return
        val target = sheet.selected ?: return
        if (state.offline || !sheet.canConfirm) return
        _uiState.update { it.copy(moveSheet = sheet.copy(sending = true, problem = null)) }
        send(AnswerDateChoiceRequest(choice.departureId, AnswerDateChoiceRequest.MOVE, target.id, target.date))
    }

    fun openCancel() {
        val state = _uiState.value
        val choice = (state.page as? DateChoicePage.Open)?.choice ?: return
        if (state.offline || state.moveSheet != null || state.cancelSheet != null) return
        _uiState.update { it.copy(cancelSheet = ChoiceCancelSheet(choice.refund), notice = null) }
    }

    fun dismissCancel() {
        val sheet = _uiState.value.cancelSheet ?: return
        if (sheet.sending) return
        _uiState.update { it.copy(cancelSheet = null) }
        if (sheet.problem == ChoiceCancelProblem.Unclear) load()
    }

    fun confirmCancel() {
        val state = _uiState.value
        val choice = (state.page as? DateChoicePage.Open)?.choice ?: return
        val sheet = state.cancelSheet ?: return
        if (state.offline || sheet.sending) return
        _uiState.update { it.copy(cancelSheet = sheet.copy(sending = true, problem = null)) }
        send(AnswerDateChoiceRequest(choice.departureId, AnswerDateChoiceRequest.CANCEL))
    }

    private fun send(request: AnswerDateChoiceRequest) {
        // A read on its way would land on top of the answer.
        readJob?.cancel()
        deadlineJob?.cancel()
        viewModelScope.launch {
            when (val result = repository.answerDateChoice(ref, request)) {
                is AppResult.Success -> {
                    val booking = result.data
                    _uiState.update { it.settled(booking.answeredPage(), booking) }
                    keepNewCode(booking)
                }
                is AppResult.Failure -> refused(result.error, request)
            }
        }
    }

    private suspend fun refused(
        error: AppError,
        request: AnswerDateChoiceRequest,
    ) {
        if (error.cancelOutcomeUnclear()) return unclear(request)
        // The sheet has no way to sign in; the page does. The choice is read again, and picked again, after it.
        if (error.signedOut) return failed(error, notice = null)
        val notice = error.choiceNotice(request)
        if (notice == null) {
            stay(DateProblem.Failed(error), ChoiceCancelProblem.Failed(error))
        } else {
            read(notice = notice, quiet = false)
        }
    }

    private suspend fun unclear(request: AnswerDateChoiceRequest) {
        val choice =
            when (val read = repository.dateChoice(ref)) {
                is AppResult.Success -> read.data
                is AppResult.Failure -> return stay(DateProblem.Unclear, ChoiceCancelProblem.Unclear)
            }
        val open = choice.page() is DateChoicePage.Open
        when {
            // The same question, still open: not taken. The sheet stays, and confirming sends the same answer again.
            open && choice.departureId == request.departureId -> stay(DateProblem.NotMoved, ChoiceCancelProblem.NotCancelled)
            choice.answeredWith(request) -> show(choice, notice = null)
            else ->
                show(
                    choice,
                    notice =
                        when (choice.page()) {
                            // Asked about another date now: a new question, never the old answer sent to it.
                            is DateChoicePage.Open -> DateChoiceNotice.Date(DateProblem.Stale)
                            is DateChoicePage.Moved, is DateChoicePage.Cancelled -> DateChoiceNotice.AlreadyAnswered
                            else -> null
                        },
                )
        }
    }

    /** The sheet open stays open, saying why, ready to send again; the time to answer, not watched while sending, is again. */
    private fun stay(
        move: DateProblem,
        cancel: ChoiceCancelProblem,
    ) {
        _uiState.update {
            it.copy(
                moveSheet = it.moveSheet?.copy(sending = false, problem = move),
                cancelSheet = it.cancelSheet?.copy(sending = false, problem = cancel),
            )
        }
        (_uiState.value.page as? DateChoicePage.Open)?.let { watchDeadline(it.choice) }
    }

    /** What was shown was just refused or never read: an error with its way out, not the old choice. */
    private fun failed(
        error: AppError,
        notice: DateChoiceNotice?,
    ) {
        _uiState.update {
            it.copy(isLoading = false, page = null, error = error, notice = notice, moveSheet = null, cancelSheet = null)
        }
    }

    /** The choice read again, as the page. [quiet]: a page already shown stays if the read fails. */
    private suspend fun read(
        notice: DateChoiceNotice?,
        quiet: Boolean,
    ) {
        when (val result = repository.dateChoice(ref)) {
            is AppResult.Success -> show(result.data, notice)
            is AppResult.Failure -> {
                val notAsked = (result.error as? AppError.Api)?.code == ApiErrorCodes.NOT_FOUND
                when {
                    notAsked -> _uiState.update { it.settled(DateChoicePage.NotAsked, it.booking) }
                    // Signed out nothing here can be answered any more: said at once, with the way to sign in.
                    quiet && !result.error.signedOut -> Unit
                    else -> failed(result.error, notice)
                }
            }
        }
    }

    /**
     * [choice] as the page. A settled one first forgets the kept code it leaves out of date ([outdatesCode]), before the page
     * says so and before anything else is read: leaving the page, a failed read or the app being killed can then no longer
     * leave the old code beside the old booking.
     */
    private suspend fun show(
        choice: BookingDateChoiceDto,
        notice: DateChoiceNotice?,
    ) {
        val forgotten = choice.outdatesCode(repository.keptCode(ref))
        if (forgotten) repository.forgetTicket(ref)

        val kept = repository.keptBooking(ref)
        val before = kept?.booking ?: _uiState.value.booking
        val page = choice.pageWith(kept)
        _uiState.update { now ->
            if (page is DateChoicePage.Open) {
                now.opened(page, before, notice)
            } else {
                now.settled(page, before, notice.takeIf { it == DateChoiceNotice.AlreadyAnswered })
            }
        }
        if (page is DateChoicePage.Open) watchDeadline(choice) else deadlineJob?.cancel()

        // The booking only names the trip, or (once settled) replaces the ticket kept on the phone.
        val fresh = (repository.bookingByRef(ref) as? AppResult.Success)?.data ?: return
        _uiState.update { if (it.page == page) it.copy(page = page.withDateOf(fresh, choice), booking = fresh) else it }
        if (page is DateChoicePage.Open) return
        // A code newer than the booking kept is already the later move's: what that booking says does not count against it.
        val left = fresh.leftUntold(before.takeUnless { kept?.movedSince == true }, choice)
        if (left && !forgotten) repository.forgetTicket(ref)
        if (left || forgotten || page is DateChoicePage.Moved) keepNewCode(fresh)
    }

    /** The new date's code, read now so that it is on the phone if the signal goes before the ticket is opened. */
    private suspend fun keepNewCode(booking: BookingDto) {
        if (booking.ticketState == TicketState.Confirmed) repository.ticket(ref)
    }

    /**
     * The time to answer running out while the page is open: the choice is read again then, once. Waits are short, as the
     * boarding window's: a timer does not count the phone's sleep. A deadline already past is the server's to call.
     */
    private fun watchDeadline(choice: BookingDateChoiceDto) {
        deadlineJob?.cancel()
        val until = instantOrNull(choice.answerBy) ?: return
        deadlineJob =
            viewModelScope.launch {
                var now = repository.ticketClock(ref)
                if (now >= until) return@launch
                while (now < until) {
                    delay((until - now).coerceIn(Duration.ZERO, DEADLINE_RECHECK))
                    val after = repository.ticketClock(ref)
                    // A clock that does not move never gets there (a test's).
                    if (after == now) return@launch
                    now = after
                }
                if (!_uiState.value.sending) reread()
            }
    }

    /** The dates offered now; the one picked before stays picked only if it still stands on its day. */
    private fun DateChoiceUiState.opened(
        page: DateChoicePage.Open,
        booking: BookingDto?,
        notice: DateChoiceNotice?,
    ): DateChoiceUiState {
        val offered = (this.page as? DateChoicePage.Open)?.choice?.move?.dates
        val picked = offered?.firstOrNull { it.id == selectedId }
        return copy(
            isLoading = false,
            page = page,
            booking = booking,
            error = null,
            notice = notice,
            selectedId =
                page.choice.move
                    ?.takeIf { it.allowed }
                    ?.keepPicked(picked),
            moveSheet = null,
            cancelSheet = null,
        )
    }

    private fun DateChoiceUiState.settled(
        page: DateChoicePage,
        booking: BookingDto?,
        notice: DateChoiceNotice? = null,
    ) = copy(
        isLoading = false,
        page = page,
        booking = booking,
        error = null,
        notice = notice,
        selectedId = null,
        moveSheet = null,
        cancelSheet = null,
    )
}

private val DEADLINE_RECHECK = 1.minutes
