package eg.seero.feature.booking.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.network.Connectivity
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.boardingDayOf
import eg.seero.core.localization.unreachable
import eg.seero.core.localization.upgradeRequired
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.booking.data.BookingRepository
import eg.seero.feature.booking.data.KeptBooking
import eg.seero.feature.booking.data.NO_TICKET_CODES
import eg.seero.feature.booking.model.BookingCancellationQuoteDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingGuideDto
import eg.seero.feature.booking.model.BookingOpenChoiceDto
import eg.seero.feature.booking.model.TicketCodeDto
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

internal data class BookingConfirmedUiState(
    val isLoading: Boolean = true,
    /** openapi `Booking` (the contract shape since MV-M4; see [BookingDto]). */
    val booking: BookingDto? = null,
    val error: AppError? = null,
    /** The ticket's boarding QR (M5-M4). Shown without [booking] too: kept on the phone, with the booking not reachable. */
    val boarding: BoardingCode = BoardingCode.None,
    /** Cancelling it (M6-M1): the server's quote for a confirmed booking, else nothing. */
    val cancelOffer: CancelOffer = CancelOffer.None,
    /** The confirm sheet, while open. */
    val cancelSheet: CancelSheet? = null,
    /**
     * [booking] could not be read again (MO-M1): it is the one kept on the phone, current as of this (the server's
     * clock), and the page says so ("Last updated …"); null while it is the server's latest answer.
     */
    val keptSince: Instant? = null,
    /**
     * The platform says the phone has no connection (MO-M3): the offline banner shows where "Last updated" was, and what
     * needs the server (cancel, "Rate your trip") is disabled with its reason. WhatsApp, the calendar and directions stay.
     */
    val offline: Boolean = false,
    /**
     * MK-M1: the pickups the booking may move to (its trip's, with their times on its date), on the details only; null
     * when no change is offered (one pickup, the date closed, the server said it is too late, or not read yet).
     */
    val pickupChoices: List<PickupChoice>? = null,
    /** The "Change pickup" sheet, while open. */
    val pickupSheet: PickupSheet? = null,
    /** MR-M1: whether the details offer "Change date" (the server's options), on a confirmed booking's details only. */
    val dateOffer: DateChangeOffer = DateChangeOffer.None,
    /** The "Change date" sheet, while open. */
    val dateSheet: DateSheet? = null,
    /** MR-M1: the date the booking was just moved to from this page; the ticket says so above its new code. */
    val movedTo: LocalDate? = null,
    /** ML-M1: the choice the traveller may still answer by the server-corrected clock (`Booking.dateChoice`); null otherwise. */
    val openChoice: BookingOpenChoiceDto? = null,
    /** MGV-M1: the guides who worked the booking's date, on the details of a paid booking once its date has ended. */
    val guides: List<BookingGuideDto> = emptyList(),
    /** The "Report <guide>" sheet, while open. */
    val guideReport: GuideReportSheet? = null,
) {
    /**
     * Whether the details show "Change pickup": the trip's choices were read, or (review #4) the phone is offline and the
     * booking is certain to have another pickup to move to, so the entry shows disabled, saying it needs a connection.
     * Opened cold offline the trip cannot be read; a booking at a later stop than the first (`position` > 0) proves the
     * trip has several. One at the first stop proves nothing, and a disabled entry that never works is not shown.
     */
    val pickupOffered: Boolean
        get() =
            pickupChoices != null ||
                (offline && booking?.mayChangePickup == true && (booking.pickup?.position ?: 0) > 0)
}

/** The boarding QR's part of the ticket (M5-M4, openapi `getBookingTicket`). */
internal sealed interface BoardingCode {
    /** No code asked for: the booking is not a ticket for a bus ahead (the screen says why from its status), or unknown. */
    data object None : BoardingCode

    /** A confirmed booking's code is being read. */
    data object Loading : BoardingCode

    /**
     * The code to draw; [saved] when it is the one kept on the phone because the server was not reached. [validOn] is its
     * day while that is still ahead by the server's clock (MO-M2: fetched ahead): the ticket says the day it boards, never
     * that it boards now. Null inside the window. [updateRequired] (MU-M1): the server was reached but refuses this build
     * (426), so the kept code says "update Seero", not "you're offline".
     */
    data class Shown(
        val code: TicketCodeDto,
        val saved: Boolean = false,
        val validOn: LocalDate? = null,
        val updateRequired: Boolean = false,
    ) : BoardingCode

    /** A confirmed booking the server has no code for (409 `TICKET_NOT_AVAILABLE`: its date has passed, say). */
    data object Unavailable : BoardingCode

    /** Not reached, and no code kept for this booking. */
    data class Failed(
        val error: AppError,
    ) : BoardingCode
}

/**
 * The booking's ticket and details. Since M6-M1 also the traveller's own cancel (`cancelBooking`, M6-B10):
 *
 * - A confirmed booking's quote is read with it ([CancelOffer]); a quote that cannot be read shows nothing and never
 *   touches the ticket.
 * - **One `Idempotency-Key` per opening of the confirm sheet**, sent again on every retry of that opening; a clear "no"
 *   (CONFLICT, 4xx) records nothing, and IDEMPOTENCY_KEY_REUSED (the key named another booking) takes a new one.
 * - **No clear answer** (no signal, a server error): the booking is read again. Cancelled → shown as done; otherwise the
 *   sheet says it could not tell and "Try again" sends the same key (the server answers a done cancel with 200 again).
 * - Done: the booking the server answers (with its `cancellation`) replaces the one shown, and the boarding code kept on
 *   the phone is forgotten after any read of it still on its way is stopped, so it cannot be saved again.
 */
internal class BookingConfirmedViewModel(
    private val ref: String,
    private val repository: BookingRepository,
    /**
     * Whether this page offers the cancel: the booking's details do, the page straight after paying does not, so it does
     * not read the (rate-limited) quote there either (M6-M1 review #4).
     */
    private val offersCancel: Boolean = true,
    private val newKey: () -> String = ::newCancelKey,
    /** Whether the phone is online (MO-M3): the banner, the actions that need the server, the read on reconnect. */
    private val connectivity: Connectivity = Connectivity.AlwaysOnline,
) : ViewModel() {
    private val _uiState = MutableStateFlow(BookingConfirmedUiState(offline = !connectivity.online.value))
    val uiState: StateFlow<BookingConfirmedUiState> = _uiState.asStateFlow()

    /**
     * The "Change date" flow (MR-M1): its own file, as this page's other parts would make the class too large to read.
     * Declared before `init`, which loads the page and so reads the options.
     */
    private val dateChange =
        DateChangeFlow(
            ref = ref,
            repository = repository,
            scope = viewModelScope,
            ui = _uiState,
            refresh = ::refresh,
            moved = ::dateMoved,
        )

    /** "Report this guide" (MGV-M1): its own file, as [dateChange]. Declared before `init`, which loads the page. */
    private val guideReports = GuideReportFlow(ref = ref, repository = repository, scope = viewModelScope, ui = _uiState)

    init {
        load()
        followBoardingWindow()
        followConnectivity()
        followOpenChoice()
    }

    /**
     * ML-M1: "We need your answer" while [BookingDto.dateChoice] is there and its time is not over. A booking kept on the
     * phone may carry a choice long past, so the time is judged by the server-corrected clock, waiting as
     * [followBoardingWindow] does, and again with each change of the code, whose answer is what corrects that clock.
     */
    private fun followOpenChoice() {
        viewModelScope.launch {
            uiState.map { it.booking?.dateChoice to it.boarding }.distinctUntilChanged().collectLatest { (choice, _) ->
                val until = choice?.let { instantOrNull(it.answerBy) }
                var now = if (until != null) repository.ticketClock(ref) else null
                while (true) {
                    val open = choice.takeIf { until == null || now == null || now < until }
                    _uiState.update { it.copy(openChoice = open) }
                    if (open == null || until == null || now == null) return@collectLatest
                    delay((until - now).coerceAtMost(WINDOW_RECHECK))
                    val after = repository.ticketClock(ref)
                    if (after == now) return@collectLatest
                    now = after
                }
            }
        }
    }

    /**
     * MO-M3. The connection gone: a booking on screen is now as old as its last read, which the store knows, and the
     * banner says since when. Back: what is shown from the phone (or the error for want of a signal) is read again
     * (MO-M2 review #8), quietly, as on a return to the screen.
     */
    private fun followConnectivity() {
        viewModelScope.launch {
            connectivity.online.collect { online ->
                val wasOffline = _uiState.value.offline
                _uiState.update { it.copy(offline = !online) }
                val state = _uiState.value
                when {
                    online && wasOffline && (state.keptSince != null || state.error?.unreachable == true) -> refresh()
                    !online && state.booking != null && state.keptSince == null ->
                        repository.keptBooking(ref)?.updatedAt?.let { since ->
                            _uiState.update {
                                if (it.offline &&
                                    it.keptSince == null &&
                                    it.booking != null
                                ) {
                                    it.copy(keptSince = since)
                                } else {
                                    it
                                }
                            }
                        }
                }
            }
        }
    }

    /**
     * A code on screen changes with the clock alone (MO-M2): "valid on <day>" becomes the code to board with when its day
     * starts, and the code goes when its day ends. Waits towards the next of those deadlines by the server-corrected
     * clock, judging the code again after each wait until it has changed: never a counter. Each wait is at most
     * [WINDOW_RECHECK], because a timer counts the phone's uptime (it stops in deep sleep) while the deadline is wall-clock
     * time; a wait that ends early is simply taken again (MO-M2 review #1). A return to the screen judges it at once too
     * ([refresh]).
     */
    private fun followBoardingWindow() {
        viewModelScope.launch {
            uiState.map { it.boarding as? BoardingCode.Shown }.distinctUntilChanged().collectLatest { shown ->
                val change = shown?.let(::nextBoardingChange) ?: return@collectLatest
                var before = repository.ticketClock(ref)
                while (true) {
                    delay((change - before).coerceAtMost(WINDOW_RECHECK))
                    val after = repository.ticketClock(ref)
                    val now = boardingAt(shown.code, shown.saved, after, shown.updateRequired)
                    if (now != shown) {
                        _uiState.update { if (it.boarding == shown) it.copy(boarding = now) else it }
                        return@collectLatest
                    }
                    // A clock that does not move at all cannot reach the deadline (a test's fixed clock); a return to the
                    // screen judges the code again. One set back (a new skew) is simply waited on.
                    if (after == before) return@collectLatest
                    before = after
                }
            }
        }
    }

    /**
     * The code on screen judged again by the server-corrected clock now (MO-M2 review #1): past its day it goes, and a
     * "valid on" whose day has started becomes the code to board with, whether or not the server can be reached.
     */
    private suspend fun rejudgeShownCode() {
        val shown = _uiState.value.boarding as? BoardingCode.Shown ?: return
        val now = shownAt(shown.code, shown.saved, shown.updateRequired)
        if (now != shown) _uiState.update { if (it.boarding == shown) it.copy(boarding = now) else it }
    }

    /** [code] as the ticket shows it now: inside its window, before its day ("valid on"), or over (MO-M2). */
    private suspend fun shownAt(
        code: TicketCodeDto,
        saved: Boolean = false,
        updateRequired: Boolean = false,
    ): BoardingCode = boardingAt(code, saved, repository.ticketClock(ref), updateRequired)

    /** The code kept on the phone, shown because the read failed with [error]: offline, or (MU-M1) this build refused. */
    private suspend fun savedShownAt(
        code: TicketCodeDto,
        error: AppError,
    ): BoardingCode.Shown? = shownAt(code, saved = true, updateRequired = error.upgradeRequired) as? BoardingCode.Shown

    private var refreshJob: Job? = null
    private var quoteJob: Job? = null
    private var cancelJob: Job? = null

    /** The key of the cancel the sheet now open would send; null with the sheet closed. */
    private var cancelKey: String? = null

    /**
     * The booking and its code. Cache-then-network (MO-M1): on the details, with nothing shown yet, the booking kept on the
     * phone shows at once (its code still placeholder) while the server is asked; the server's answer replaces it. Right
     * after paying the server is asked first (the kept booking may be the unpaid hold), the kept one only standing in. If the server cannot
     * be had, the kept booking stays, saying since when ([BookingConfirmedUiState.keptSince]), and its code is the one
     * kept from an earlier visit. Only for no signal or a timeout: any answer from the server (an error, a 404) is shown as it is.
     */
    fun load() {
        refreshJob?.cancel()
        _uiState.update { it.copy(isLoading = true, error = null) }
        refreshJob =
            viewModelScope.launch {
                val kept = if (_uiState.value.booking == null) repository.keptBooking(ref) else null
                // Shown first on the details only: right after paying, the kept booking is the hold before the payment,
                // and the confirmation must not open on "not paid" (it stands in only if the server cannot be had).
                kept?.takeIf { offersCancel && !it.movedSince }?.let(::showKept)
                coroutineScope {
                    // Asked alongside the booking, not after it: at the bus, on a weak signal, every round trip shows.
                    val ticket = async { repository.ticket(ref) }
                    when (val result = repository.bookingByRef(ref)) {
                        is AppResult.Success -> {
                            val before = _uiState.value.booking ?: kept?.booking
                            val boarding =
                                boardingFor(result.data, ticket, shown = null, left = before?.takeIf { it.movedFrom(result.data) })
                            showRead(result.data, boarding)
                        }

                        is AppResult.Failure -> {
                            ticket.cancel()
                            onLoadFailure(result.error, kept)
                        }
                    }
                }
            }
    }

    /**
     * The booking and its code as just read. Moved between the two answers (ML-M3), the code is the later one: the booking is
     * read again, once, and if they still tell different days the code waits for "Try again" rather than show beside it.
     */
    private suspend fun showRead(
        read: BookingDto,
        code: BoardingCode,
    ) {
        var booking = read
        var boarding = code
        if (repository.keptBooking(ref)?.movedSince == true) {
            val again = repository.bookingByRef(ref)
            if (again is AppResult.Success) booking = again.data
            if (repository.keptBooking(ref)?.movedSince == true) {
                boarding = BoardingCode.Failed((again as? AppResult.Failure)?.error ?: AppError.Unknown(null))
            }
        }
        _uiState.update { it.copy(isLoading = false, booking = booking, boarding = boarding, keptSince = null) }
        loadQuote(booking)
        loadPickups(booking)
        loadDateOptions(booking)
        loadGuides(booking)
    }

    /** [load]'s first frame on the details: the kept booking, its code still a placeholder, while the server is asked. */
    private fun showKept(stored: KeptBooking) {
        val placeholder = if (stored.booking.ticketState == TicketState.Confirmed) BoardingCode.Loading else BoardingCode.None
        _uiState.update {
            // Offline (MO-M3) the kept booking says how old it is at once, not after the read fails.
            it.copy(
                isLoading = false,
                booking = stored.booking,
                boarding = placeholder,
                keptSince = if (it.offline) stored.updatedAt else it.keptSince,
            )
        }
    }

    /** [load]'s booking read failed with [error]; [kept] is what [load] found on the phone before asking. */
    private suspend fun onLoadFailure(
        error: AppError,
        kept: KeptBooking?,
    ) {
        if (error.unreachable && showCodeAlone(error)) return
        // My trips may have read the booking on another date while this read was on its way.
        val shown = (_uiState.value.booking ?: kept?.booking)?.let { adoptNewerKept(it) }
        // Only when the server cannot be reached (no signal, too weak to answer), as My trips: a server
        // error, or the server not knowing the booking, is said as such, never covered by the kept copy
        // (right after paying that copy would be the unpaid hold).
        if (shown != null && error.unreachable) {
            // The kept booking stays, never passed off as live; its code as the ticket keeps one.
            val boarding = if (shown.ticketState == TicketState.Confirmed) fallback(error, shown = null) else BoardingCode.None
            val since = repository.keptBooking(ref)?.updatedAt ?: kept?.updatedAt
            _uiState.update { it.copy(isLoading = false, booking = shown, boarding = boarding, keptSince = since) }
            return
        }
        // No signal at the bus: the code kept from an earlier visit still shows, with the reference.
        val saved = if (error.unreachable) repository.savedTicket(ref) else null
        val boarding = saved?.let { savedShownAt(it, error) } ?: BoardingCode.None
        _uiState.update {
            it.copy(
                isLoading = false,
                booking = null,
                error = error,
                boarding = boarding,
                keptSince = null,
            )
        }
    }

    /**
     * ML-M3: the server cannot be reached, and the code kept is for another day than the booking kept or on screen: moved,
     * with only the new code read since. The ticket is then that code with its day and the reference, as when no booking is
     * kept; the booking's old date and bus go. False, and nothing changed, in any other case.
     */
    private suspend fun showCodeAlone(error: AppError): Boolean {
        if (repository.keptBooking(ref)?.movedSince != true) return false
        val code = repository.savedTicket(ref)?.let { savedShownAt(it, error) } ?: return false
        _uiState.update {
            it.copy(
                isLoading = false,
                booking = null,
                error = error,
                boarding = code,
                keptSince = null,
                cancelOffer = CancelOffer.None,
                dateOffer = DateChangeOffer.None,
                pickupChoices = null,
                movedTo = null,
            )
        }
        return true
    }

    /**
     * The screen is back in front (MV-M13: from the review page, the calendar, the app brought forward): the booking is
     * read again quietly, so a review just sent takes "Rate your trip" away and a status that moved shows. No skeleton:
     * the ticket stays as it is until the new read lands, and stays as it was if that read fails. With nothing shown
     * yet (still loading, or an error on screen) it is the full [load] or nothing.
     *
     * The boarding code is read again with it (the contract: re-read it whenever the booking is re-read), so a booking
     * cancelled or moved meanwhile drops its old code; a code on screen stays if only that read fails. A booking shown
     * as no ticket for a bus ahead is read first and its code asked for only if it now is one: no 409 on every return
     * to a past ticket (M5-M4 review #9).
     *
     * This cancels a "Try again" still on its way ([retryBoarding]); if this read then fails, the code's placeholder is
     * not left on screen for good: it becomes the kept code (no signal) or "Try again" (M5-M4 review #1).
     */
    fun refresh() {
        val state = _uiState.value
        if (state.isLoading) return
        val shownBooking = state.booking ?: return load()
        refreshJob?.cancel()
        refreshJob =
            viewModelScope.launch {
                // First, before the server is asked (a weak line can take a whole timeout): back in front after a night in
                // the background, yesterday's code must not stand as boarding now while the read is on its way, or after it
                // fails offline.
                rejudgeShownCode()
                val current = adoptNewerKept(shownBooking)
                dropForgottenCode(current)
                coroutineScope {
                    val early = if (current.ticketState == TicketState.Confirmed) async { repository.ticket(ref) } else null
                    when (val result = repository.bookingByRef(ref)) {
                        is AppResult.Success -> {
                            val boarding =
                                boardingFor(
                                    result.data,
                                    early,
                                    shown = _uiState.value.boarding as? BoardingCode.Shown,
                                    left = current.takeIf { it.movedFrom(result.data) },
                                )
                            showRead(result.data, boarding)
                        }

                        is AppResult.Failure -> {
                            early?.cancel()
                            if (result.error.unreachable && showCodeAlone(result.error)) return@coroutineScope
                            _uiState.value.booking?.let { adoptNewerKept(it) }
                            // Moved, with the new code kept: the one on screen boards nobody, whatever failed.
                            val movedSince = repository.keptBooking(ref)?.movedSince == true
                            if (movedSince || _uiState.value.boarding == BoardingCode.Loading) {
                                val boarding = fallback(result.error, shown = null)
                                _uiState.update { it.copy(boarding = boarding) }
                            }
                            // What stays on screen was not confirmed now: since when it was, as the phone kept it (MO-M1).
                            repository.keptBooking(ref)?.updatedAt?.let { since -> _uiState.update { it.copy(keptSince = since) } }
                        }
                    }
                }
            }
    }

    /**
     * ML-M1: back from the choice page, where the booking was moved or cancelled: the booking kept on the phone is then
     * newer than the one on screen. It takes its place before the server is asked, and the old date's code goes at once,
     * so neither stands if that read fails. Answers the booking now on screen.
     */
    private suspend fun adoptNewerKept(shown: BookingDto): BookingDto {
        val kept = repository.keptBooking(ref)?.booking ?: return shown
        val moved = shown.movedFrom(kept)
        if (!moved && kept.ticketState == shown.ticketState) return shown
        if (!kept.newerThan(shown)) return shown
        val confirmed = kept.ticketState == TicketState.Confirmed
        _uiState.update {
            it.copy(
                booking = kept,
                boarding = if (confirmed) BoardingCode.Loading else BoardingCode.None,
                cancelOffer = CancelOffer.None,
                dateOffer = DateChangeOffer.None,
                pickupChoices = null,
                movedTo = if (moved && confirmed) kept.date else it.movedTo,
            )
        }
        return kept
    }

    /**
     * ML-M1: back from the choice page, which found the booking moved or cancelled but could not read it: the booking kept is
     * still the old one, but its code was forgotten, or My trips has fetched the new one since. The one on screen goes too, or
     * it would stand if this read fails as well.
     * Only for a booking whose traveller was asked; any other keeps its code on screen as before.
     */
    private suspend fun dropForgottenCode(shown: BookingDto) {
        val onScreen = _uiState.value.boarding as? BoardingCode.Shown ?: return
        // A page opened before the travellers were asked does not carry the question; the booking kept since does.
        val asked = shown.dateChoice ?: repository.keptBooking(ref)?.booking?.dateChoice
        if (asked == null || repository.savedTicket(ref) == onScreen.code) return
        _uiState.update { if (it.boarding is BoardingCode.Shown) it.copy(boarding = BoardingCode.Loading) else it }
    }

    /** Read from the server later than [other], by the server's own clock; false when either does not say. */
    private fun BookingDto.newerThan(other: BookingDto): Boolean {
        val at = instantOrNull(serverNow)
        val otherAt = instantOrNull(other.serverNow)
        return at != null && otherAt != null && at > otherAt
    }

    // ---------- changing the pickup (MK-M1) ----------

    private var pickupsJob: Job? = null
    private var pickupChangeJob: Job? = null

    /**
     * The trip's pickups for [booking], read on the details only and only for a booking that may still move. A failed read
     * offers nothing and keeps what was offered; an open sheet is left alone (it has its own choices).
     */
    private fun loadPickups(booking: BookingDto) {
        val slug = booking.trip?.slug
        if (!offersCancel || !booking.mayChangePickup || slug == null) {
            pickupsJob?.cancel()
            _uiState.update { it.copy(pickupChoices = null) }
            return
        }
        if (_uiState.value.pickupSheet != null) return
        pickupsJob?.cancel()
        pickupsJob =
            viewModelScope.launch {
                val trip = (repository.tripBySlug(slug) as? AppResult.Success)?.data ?: return@launch
                _uiState.update { it.copy(pickupChoices = trip.pickupChoicesFor(booking)) }
            }
    }

    /** "Change pickup": the sheet, on the booking's own pickup. Offline it is disabled, never queued (MO-M3). */
    fun openPickupChange() {
        val state = _uiState.value
        val choices = state.pickupChoices ?: return
        if (state.offline || state.pickupSheet != null) return
        _uiState.update { it.copy(pickupSheet = PickupSheet(choices, selectedId = state.booking?.pickup?.id)) }
    }

    fun selectSheetPickup(pickupId: String) = updatePickupSheet { if (it.sending) it else it.copy(selectedId = pickupId, problem = null) }

    /** Back, a swipe, "Keep this pickup": closed unless a change is on its way. */
    fun dismissPickupChange() {
        val sheet = _uiState.value.pickupSheet ?: return
        if (sheet.sending) return
        _uiState.update { it.copy(pickupSheet = null) }
    }

    /**
     * The sheet's confirm: `changeMyBookingPickup`. Done → the booking answered replaces the ticket (and the kept copy, in
     * the repository); the boarding code stays, as it does not name the pickup. Too late → said, and no longer offered.
     * The pickup gone → the choices read again. Anything else → said; sending again is safe.
     */
    fun confirmPickupChange() {
        val state = _uiState.value
        if (state.offline) return
        val sheet = state.pickupSheet ?: return
        val pickupId = sheet.selectedId ?: return
        if (!sheet.canConfirm(state.booking?.pickup?.id)) return
        updatePickupSheet { it.copy(sending = true, problem = null) }
        pickupChangeJob =
            viewModelScope.launch {
                when (val result = repository.changePickup(ref, pickupId)) {
                    is AppResult.Success ->
                        _uiState.update { it.copy(booking = result.data, pickupSheet = null, keptSince = null) }
                    is AppResult.Failure -> pickupChangeFailed(result.error)
                }
            }
    }

    private suspend fun pickupChangeFailed(error: AppError) {
        val api = error as? AppError.Api
        when {
            api?.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.PICKUP_CHANGE_CLOSED -> {
                _uiState.update { it.copy(pickupChoices = null) }
                updatePickupSheet { it.copy(sending = false, problem = PickupProblem.Closed) }
            }
            api?.code == ApiErrorCodes.VALIDATION_FAILED && api.reason == ApiErrorReasons.PICKUP_UNKNOWN -> {
                val booking = _uiState.value.booking
                val trip = booking?.trip?.slug?.let { (repository.tripBySlug(it) as? AppResult.Success)?.data }
                val choices = if (booking != null) trip?.pickupChoicesFor(booking) else null
                _uiState.update { it.copy(pickupChoices = choices ?: it.pickupChoices) }
                updatePickupSheet { sheet ->
                    val fresh = choices ?: sheet.choices
                    sheet.copy(
                        choices = fresh,
                        selectedId = sheet.selectedId?.takeIf { id -> fresh.any { it.id == id } } ?: booking?.pickup?.id,
                        sending = false,
                        problem = PickupProblem.Gone,
                    )
                }
            }
            else -> updatePickupSheet { it.copy(sending = false, problem = PickupProblem.Failed(error)) }
        }
    }

    private fun updatePickupSheet(change: (PickupSheet) -> PickupSheet) {
        _uiState.update { state -> state.pickupSheet?.let { state.copy(pickupSheet = change(it)) } ?: state }
    }

    // ---------- changing the date (MR-M1) ----------

    fun openDateChange() = dateChange.open()

    fun selectSheetDate(departureId: String) = dateChange.select(departureId)

    fun reviewDateChange() = dateChange.review()

    fun backToDatePick() = dateChange.backToPick()

    fun dismissDateChange() = dateChange.dismiss()

    fun confirmDateChange() = dateChange.confirm()

    // ---------- reporting a guide (MGV-M1) ----------

    fun openGuideReport(guideId: String) = guideReports.open(guideId)

    fun selectGuideReportReason(reason: String) = guideReports.selectReason(reason)

    fun setGuideReportNote(note: String) = guideReports.setNote(note)

    fun dismissGuideReport() = guideReports.dismiss()

    fun sendGuideReport() = guideReports.send()

    /** On a booking's details only: right after paying the trip is ahead, and the page is the confirmation. */
    private fun loadGuides(booking: BookingDto) {
        if (offersCancel) guideReports.load(booking)
    }

    /** Only a booking's details offer the move (not the page straight after paying, which never reads the options). */
    private fun loadDateOptions(booking: BookingDto) {
        if (offersCancel) dateChange.loadOptions(booking)
    }

    /**
     * Done: [booking] (the server's answer, or the re-read that found it moved) replaces the ticket. Its code changed, so
     * reads still on their way are stopped **and waited for** before the kept code is forgotten (M6-M1 review #1: a read
     * that already had its answer would save the old code back), and the new code is read afresh, never the one on screen.
     */
    private suspend fun dateMoved(booking: BookingDto) {
        val self = currentCoroutineContext()[Job]
        listOfNotNull(refreshJob, quoteJob, dateChange.optionsJob, pickupsJob).filter { it !== self }.forEach { it.cancelAndJoin() }
        repository.forgetTicket(ref)
        _uiState.update {
            it.copy(
                booking = booking,
                boarding = if (booking.ticketState == TicketState.Confirmed) BoardingCode.Loading else BoardingCode.None,
                keptSince = null,
                dateSheet = null,
                dateOffer = DateChangeOffer.None,
                pickupChoices = null,
                movedTo = booking.date,
            )
        }
        refreshJob =
            viewModelScope.launch {
                val boarding = boardingFor(booking, ticket = null, shown = null)
                _uiState.update { it.copy(boarding = boarding) }
            }
        // The free-cancellation deadline, the pickup times and the moves left all changed with the date.
        loadQuote(booking)
        loadPickups(booking)
        loadDateOptions(booking)
    }

    // ---------- cancelling (M6-M1) ----------

    /** "Cancel booking": the sheet opens on the quote shown, with a new key, and reads the quote again. */
    fun openCancel() {
        val state = _uiState.value
        // Offline the cancel cannot be sent, and is never queued (MO-M3): the button is disabled and says why.
        if (state.offline) return
        val quote = (state.cancelOffer as? CancelOffer.Quoted)?.quote ?: return
        if (!quote.cancellable || state.cancelSheet != null) return
        cancelKey = newKey()
        _uiState.update { it.copy(cancelSheet = CancelSheet(quote = quote)) }
        checkQuote()
    }

    /** The sheet's "Keep booking", Back, a swipe: closed unless a cancel is on its way. */
    fun dismissCancel() {
        val sheet = _uiState.value.cancelSheet ?: return
        if (sheet.sending) return
        cancelKey = null
        quoteJob?.cancel()
        _uiState.update { it.copy(cancelSheet = null) }
        // After "couldn't tell" or a "no", the booking and its quote as they are now (the button may be gone).
        if (sheet.problem == CancelProblem.Unclear || sheet.problem is CancelProblem.Refused) refresh()
    }

    /**
     * The sheet's confirm: the cancel with this opening's key; after a failed quote read, that read again. After "couldn't
     * tell", the quote is read again first, with the key kept (M6-M1 review #5): cancelled meanwhile is done; a quote that
     * changed (the free-cancellation deadline passed) is shown to confirm again; the same quote sends the same cancel.
     */
    fun confirmCancel() {
        // The sheet's confirm is disabled offline (MO-M3); nothing is sent, nor kept to send later.
        if (_uiState.value.offline) return
        val sheet = _uiState.value.cancelSheet ?: return
        if (sheet.problem is CancelProblem.QuoteFailed && !sheet.checking) {
            updateSheet { it.copy(checking = true, problem = null) }
            checkQuote()
            return
        }
        val key = cancelKey ?: return
        if (!sheet.canConfirm) return
        if (sheet.problem == CancelProblem.Unclear) {
            updateSheet { it.copy(checking = true) }
            quoteJob?.cancel()
            quoteJob =
                viewModelScope.launch {
                    when (val result = repository.cancellationQuote(ref)) {
                        is AppResult.Success -> {
                            val fresh = result.data
                            when {
                                fresh.status == STATUS_CANCELLED || !fresh.cancellable -> applyQuote(fresh)
                                fresh.tier != sheet.quote.tier || fresh.suggestedRefund != sheet.quote.suggestedRefund -> applyQuote(fresh)
                                else -> {
                                    updateSheet { it.copy(checking = false) }
                                    send(key)
                                }
                            }
                        }
                        // Still no answer: still "couldn't tell", the same key for the next try.
                        is AppResult.Failure -> updateSheet { it.copy(checking = false, problem = CancelProblem.Unclear) }
                    }
                }
            return
        }
        send(key)
    }

    private fun send(key: String) {
        updateSheet { it.copy(sending = true, problem = null) }
        cancelJob =
            viewModelScope.launch {
                when (val result = repository.cancel(ref, key)) {
                    is AppResult.Success -> cancelled(result.data)
                    is AppResult.Failure -> cancelFailed(result.error)
                }
            }
    }

    /** The open sheet's quote, read again (opening, "Try again" after it failed). */
    private fun checkQuote() {
        quoteJob?.cancel()
        quoteJob =
            viewModelScope.launch {
                when (val result = repository.cancellationQuote(ref)) {
                    is AppResult.Success -> applyQuote(result.data)
                    is AppResult.Failure -> updateSheet { it.copy(checking = false, problem = CancelProblem.QuoteFailed(result.error)) }
                }
            }
    }

    /**
     * A fresh quote in the open sheet. Cancelled meanwhile (staff, another phone, or a cancel whose answer was lost) is
     * shown as done from the booking, not as "can't be cancelled" (M6-M1 review #3); otherwise the sheet takes it, saying
     * why not when the server says no.
     */
    private suspend fun applyQuote(quote: BookingCancellationQuoteDto) {
        if (quote.status == STATUS_CANCELLED) {
            when (val booking = repository.bookingByRef(ref)) {
                is AppResult.Success -> cancelled(booking.data)
                is AppResult.Failure -> {
                    // The booking says it best; with no answer, close and read the page again.
                    cancelKey = null
                    _uiState.update { it.copy(cancelSheet = null, cancelOffer = CancelOffer.None) }
                    refresh()
                }
            }
            return
        }
        _uiState.update { state ->
            state.copy(
                cancelOffer = CancelOffer.Quoted(quote),
                cancelSheet =
                    state.cancelSheet?.copy(
                        quote = quote,
                        checking = false,
                        problem = if (quote.cancellable) null else CancelProblem.Refused(quote.reason),
                    ),
            )
        }
    }

    private suspend fun cancelFailed(error: AppError) {
        val api = error as? AppError.Api
        when {
            error.cancelOutcomeUnclear() -> {
                // It may have gone through: the booking says. Still "sending" meanwhile, so the sheet stays and stays locked.
                when (val reread = repository.bookingByRef(ref)) {
                    is AppResult.Success ->
                        if (reread.data.ticketState == TicketState.Cancelled) {
                            cancelled(reread.data)
                        } else {
                            updateSheet { it.copy(sending = false, problem = CancelProblem.Unclear) }
                        }
                    is AppResult.Failure -> updateSheet { it.copy(sending = false, problem = CancelProblem.Unclear) }
                }
            }
            api?.code == ApiErrorCodes.CONFLICT && api.reason in CANCEL_REFUSALS -> {
                // Nothing changed, and trying again will not help: say why, and show the booking and its quote as they are.
                cancelKey = null
                updateSheet { it.copy(sending = false, problem = CancelProblem.Refused(api.reason)) }
                refresh()
            }
            api?.reason == ApiErrorReasons.IDEMPOTENCY_KEY_REUSED -> {
                // The key named another booking: nothing happened to this one. A new key for the next try.
                cancelKey = newKey()
                updateSheet { it.copy(sending = false, problem = CancelProblem.Failed(error)) }
            }
            else -> updateSheet { it.copy(sending = false, problem = CancelProblem.Failed(error)) }
        }
    }

    /**
     * Done: [booking] (the server's answer, or the re-read that found it cancelled) replaces the ticket. Reads still on
     * their way are stopped **and waited for** first (M6-M1 review #1): a code read that already had its answer has then
     * finished saving it, so the forget, an edit queued after that save, removes it; one that had not is stopped before
     * it saves. The job running this is not waited for (it would wait on itself).
     */
    private suspend fun cancelled(booking: BookingDto) {
        val self = currentCoroutineContext()[Job]
        listOfNotNull(refreshJob, quoteJob).filter { it !== self }.forEach { it.cancelAndJoin() }
        cancelKey = null
        repository.forgetTicket(ref)
        _uiState.update {
            it.copy(
                booking = booking,
                boarding = BoardingCode.None,
                cancelOffer = CancelOffer.None,
                cancelSheet = null,
                keptSince = null,
                pickupChoices = null,
                dateOffer = DateChangeOffer.None,
            )
        }
    }

    /**
     * The quote for [booking]: asked for only for a confirmed one (no other can be cancelled by its traveller); for any
     * other, none. A failed read shows nothing, and keeps a quote already shown.
     */
    private fun loadQuote(booking: BookingDto) {
        if (!offersCancel || booking.ticketState != TicketState.Confirmed) {
            quoteJob?.cancel()
            _uiState.update { it.copy(cancelOffer = CancelOffer.None) }
            return
        }
        // The open sheet reads its own; this one would only race it.
        if (_uiState.value.cancelSheet != null) return
        quoteJob?.cancel()
        quoteJob =
            viewModelScope.launch {
                val result = repository.cancellationQuote(ref)
                if (result is AppResult.Success) _uiState.update { it.copy(cancelOffer = CancelOffer.Quoted(result.data)) }
            }
    }

    private fun updateSheet(change: (CancelSheet) -> CancelSheet) {
        _uiState.update { state -> state.cancelSheet?.let { state.copy(cancelSheet = change(it)) } ?: state }
    }

    /** "Try again" under a code that could not be read: only the code is read again, the ticket stays. */
    fun retryBoarding() {
        val booking = _uiState.value.booking ?: return load()
        refreshJob?.cancel()
        _uiState.update { it.copy(boarding = BoardingCode.Loading) }
        refreshJob =
            viewModelScope.launch {
                coroutineScope {
                    val boarding = boardingFor(booking, ticket = null, shown = null)
                    // The code of a move this page has not read (ML-M3): not beside the old date, but with the booking read again.
                    if (repository.keptBooking(ref)?.movedSince == true) return@coroutineScope refresh()
                    _uiState.update { it.copy(boarding = boarding) }
                }
            }
    }

    /**
     * What the ticket shows for [booking]'s code. Only a confirmed booking whose date stands has one; any other
     * forgets a code kept for it, so a cancelled booking's code never shows offline later. [ticket] is the code's read
     * already on its way, or null to read it now (only for a confirmed booking).
     *
     * [left]: the booking as known before, when [booking] now stands on another date or bus (moved by staff, or from another phone).
     */
    private suspend fun boardingFor(
        booking: BookingDto,
        ticket: Deferred<AppResult<TicketCodeDto>>?,
        shown: BoardingCode.Shown?,
        left: BookingDto? = null,
    ): BoardingCode {
        if (booking.ticketState != TicketState.Confirmed) {
            ticket?.cancel()
            repository.forgetTicket(ref)
            return BoardingCode.None
        }
        return when (val result = ticket?.await() ?: repository.ticket(ref)) {
            is AppResult.Success ->
                // Asked for alongside the booking, a code may be from before the move, and then is not the one kept: once more.
                if (left != null && ticket != null && repository.savedTicket(ref) != result.data) {
                    boardingFor(booking, ticket = null, shown = null, left = left)
                } else {
                    shownAt(result.data)
                }
            is AppResult.Failure ->
                when {
                    // The repository has already forgotten a kept code on these.
                    (result.error as? AppError.Api)?.code in NO_TICKET_CODES -> BoardingCode.Unavailable
                    // MR-M1: its new code could not be read, and the one on screen is the old date's, refused at boarding:
                    // never it. Nor the one kept, unless My trips fetched the new date's ahead (ML-M3).
                    left != null ->
                        if (left.date != booking.date && repository.savedTicket(ref)?.isFor(booking) == true) {
                            fallback(result.error, shown = null)
                        } else {
                            repository.forgetTicket(ref)
                            BoardingCode.Failed(result.error)
                        }
                    shown != null && !shown.saved -> shown
                    else -> fallback(result.error, shown)
                }
        }
    }

    /**
     * The code could not be read ([error]): with no signal the kept one, saying so (never on another failure, where
     * "you're offline" would not be true); else the one on screen, else "Try again".
     */
    private suspend fun fallback(
        error: AppError,
        shown: BoardingCode.Shown?,
    ): BoardingCode {
        val saved = if (error.unreachable) repository.savedTicket(ref)?.let { savedShownAt(it, error) } else null
        return saved ?: shown ?: BoardingCode.Failed(error)
    }
}

/** Whether the code boards on [booking]'s day. */
private fun TicketCodeDto.isFor(booking: BookingDto): Boolean = boardingDayOf(validFrom) == booking.date

/** The longest single wait of the boarding window's follower: the screen catches up within this after a deep sleep. */
private val WINDOW_RECHECK = 1.minutes

/** openapi `BookingCancellationQuote.status` for a booking already cancelled. */
private const val STATUS_CANCELLED = "CANCELLED"

/**
 * Whether [after] (a fresh read) stands on another departure than [this] booking shown or kept before it: moved meanwhile
 * (MR-B1), so a code kept for it is the old departure's. Told by `Booking.departureId` (MPC-B2), which also sees a move
 * between two buses of one date. Only when both carry it: a booking kept on the phone before MPC-B2 (or read from an
 * older server) has none, and "none" against an id is not a move, so the date decides then.
 */
internal fun BookingDto?.movedFrom(after: BookingDto): Boolean {
    if (this == null) return false
    val before = departureId
    val now = after.departureId
    return if (before != null && now != null) before != now else date != after.date
}
