package eg.seero.feature.tripdetails.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.catalog.data.JoinedWaitlist
import eg.seero.core.catalog.data.LikeState
import eg.seero.core.catalog.data.TripHearts
import eg.seero.core.catalog.data.TripLikes
import eg.seero.core.catalog.data.WaitlistMemory
import eg.seero.core.catalog.model.TripCardDto
import eg.seero.core.catalog.presentation.collectTripLikes
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.feature.tripdetails.data.TripDetailRepository
import eg.seero.feature.tripdetails.model.DepartureDto
import eg.seero.feature.tripdetails.model.TripDetailDto
import eg.seero.feature.tripdetails.model.WaitlistRequest
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** The sticky bar's button, in the handoff's three states: "Choose a date" → "Continue" → "Sold out". */
internal enum class TripCta { ChooseDate, Continue, SoldOut, NoDates }

internal data class TripDetailUiState(
    /** The list card for this trip, if the user came from the list: text to show while [trip] loads. */
    val preview: TripCardDto? = null,
    val trip: TripDetailDto? = null,
    val isLoading: Boolean = true,
    val error: AppError? = null,
    /** From `GET /trips/{slug}/departures`; null until it answers, or when it failed. */
    val liveDepartures: List<DepartureDto>? = null,
    val liveDeparturesLoading: Boolean = true,
    val selectedDepartureId: String? = null,
    /** The waiting-list form under the sold-out notice; null until "Join the waiting list" is tapped. */
    val waitlist: WaitlistForm? = null,
    /**
     * This trip's dates the device is on the waiting list of, by departure id, with the email they were
     * joined under (said back in the confirmation). Kept per date so another date never reads as
     * joined. Remembered on the device (M4-M5, `WaitlistMemory`), so it survives leaving the page and
     * a restart; a join made now shows at once, before the store has written it.
     */
    val joinedWaitlists: Map<String, String> = emptyMap(),
    /** What a refused join turned out to mean, said in the availability band (the notice may be gone). */
    val waitlistOutcome: WaitlistOutcome? = null,
    /**
     * A waiting-list join just succeeded: the push pre-prompt (M3-M5) is placed until it says it is done
     * ([TripDetailViewModel.pushPromptDone]).
     */
    val askForPush: Boolean = false,
    /** The page opened on a linked date (M3-M5): scroll to the dates once, then [TripDetailViewModel.datesRevealed]. */
    val revealDates: Boolean = false,
    /** Every heart in the app (MP-M1), this trip's among them. */
    val likes: TripLikes = TripLikes.None,
) {
    /**
     * The hero's heart (MP-M1): from the trip once it is here, else from the list card (so it is drawn from the first
     * frame), as [likes] lays this run's taps over them. Null on a cold open until the trip arrives.
     */
    val like: LikeState?
        get() {
            trip?.let { return likes.stateOf(it.slug, it.likeCount, it.likedByMe) }
            return preview?.let(likes::stateOf)
        }

    /**
     * The dates to show: the live list when it has answered, else the trip's own `dates` (the same
     * shape, read with the trip), so a failed departures call still leaves the page bookable.
     */
    val departures: List<DepartureDto>
        get() = liveDepartures ?: trip?.dates.orEmpty()

    /** No date is known yet and one is still on its way: the availability row shimmers. */
    val departuresLoading: Boolean
        get() = departures.isEmpty() && (liveDeparturesLoading || isLoading)

    /**
     * The dates shown are the trip's own copy and the live read is still on its way (MV-M7): the cards are drawn, only
     * their seat counts shimmer (HANDOFF §loading: "live seat counts shimmer"). A failed live read ends it; the trip's
     * counts then stand, as before.
     */
    val seatsLoading: Boolean
        get() = liveDepartures == null && liveDeparturesLoading && departures.isNotEmpty()

    val selectedDeparture: DepartureDto?
        get() = departures.firstOrNull { it.id == selectedDepartureId }

    /**
     * The button follows the selected date; with none picked it reads "Sold out" when nothing can be booked
     * ([nothingBookable]), from the first frame when the list card already says so (MV-M9), else "Choose a date".
     */
    val cta: TripCta
        get() {
            val selected =
                selectedDeparture ?: return when {
                    nothingBookable -> TripCta.SoldOut
                    noDateToPick -> TripCta.NoDates
                    else -> TripCta.ChooseDate
                }
            return if (selected.availability == DateAvailability.Open) TripCta.Continue else TripCta.SoldOut
        }

    /**
     * Whether a tap on the button can do something now (MV-M9): never for "Sold out", and not until the live dates have
     * answered (or failed, leaving the trip's own copy), so it is never enabled and then refused. "Choose a date" also
     * waits for the trip: its tap scrolls to the dates, which the trip's sections would push away again. The button keeps
     * its size while disabled; only its fill changes.
     */
    val ctaEnabled: Boolean
        get() =
            when (cta) {
                TripCta.SoldOut, TripCta.NoDates -> false
                TripCta.Continue -> !liveDeparturesLoading
                TripCta.ChooseDate -> !liveDeparturesLoading && trip != null
            }

    /**
     * No upcoming date can be booked and at least one is sold out: the trip is full (MV-M9). The same rule as the
     * contract's `nextDeparture.soldOut` ("every upcoming open date is full"; cancelled and closed dates do not count),
     * so the page agrees with the trip's card. Read from the best source known so far: the live dates, else the trip's
     * own copy, else the list card's `nextDeparture` (known on the first frame). A trip with no open and no sold-out
     * date (none listed, or all cancelled or closed) is not "sold out": "Choose a date" takes the reader to the band,
     * which says why.
     */
    val nothingBookable: Boolean
        get() {
            liveDepartures?.let { return it.allFull() }
            trip?.let { return if (it.dates.isNotEmpty()) it.dates.allFull() else it.nextDeparture?.soldOut == true }
            return preview?.nextDeparture?.soldOut == true
        }

    /**
     * The trip and its dates have answered and none can be picked (none listed, or all cancelled or closed): the button
     * reads "No dates yet", disabled (Dec 2026). It used to read "Choose a date" and scroll to the band, which says why,
     * but an enabled button with nothing behind it read as broken. The band still explains.
     */
    val noDateToPick: Boolean
        get() = trip != null && !liveDeparturesLoading && departures.none { it.isSelectable() }

    /** The date "Continue" books. Null unless the selected date is bookable, so sold out never continues. */
    val continueDepartureId: String?
        get() = selectedDeparture?.takeIf { it.availability == DateAvailability.Open }?.id

    /**
     * Under a selected sold-out date, the date the notice points to instead: the next bookable one
     * after it, else any bookable one. Null when nothing has seats.
     */
    val alternative: DepartureDto?
        get() {
            val full = selectedDeparture?.takeIf { it.availability == DateAvailability.SoldOut } ?: return null
            val open = departures.filter { it.availability == DateAvailability.Open }
            return open.firstOrNull { it.date > full.date } ?: open.firstOrNull()
        }

    /** The party limit per booking, from the server's policy (`policy.maxPartySize`), else the handoff's 6. */
    val maxPartySize: Int
        get() = trip?.policy?.maxPartySize?.takeIf { it >= MIN_PARTY_SIZE } ?: FALLBACK_MAX_PARTY_SIZE

    /** The form for the selected date, if it is sold out and its form is open. */
    val openWaitlist: WaitlistForm?
        get() = waitlist?.takeIf { it.departureId == selectedDeparture?.takeIf { d -> d.availability == DateAvailability.SoldOut }?.id }

    /** The email the selected date was joined under, if the device is on its waiting list. */
    val joinedEmail: String?
        get() = selectedDepartureId?.let { joinedWaitlists[it] }

    internal companion object {
        const val MIN_PARTY_SIZE = 1

        /** Only when the trip does not state `policy.maxPartySize`: the handoff's 6 (as on date + party). */
        const val FALLBACK_MAX_PARTY_SIZE = 6
    }
}

/** No date is bookable and at least one is sold out (the contract's `nextDeparture.soldOut` rule). */
private fun List<DepartureDto>.allFull(): Boolean =
    none { it.availability == DateAvailability.Open } && any { it.availability == DateAvailability.SoldOut }

/**
 * The waiting-list form for one sold-out date ([departureId]): the email and party to put on its
 * list. [email] is as typed (the field owns its cursor); it is trimmed when sent. [error] is a
 * refusal the form can recover from (list full, bad details, no network).
 */
internal data class WaitlistForm(
    val departureId: String,
    val email: String = "",
    val partySize: Int = TripDetailUiState.MIN_PARTY_SIZE,
    val submitting: Boolean = false,
    val error: AppError? = null,
) {
    /** The server's own rule ([WaitlistEmail]), so a typo is caught before the request. */
    val isEmailValid: Boolean
        get() = WaitlistEmail.isValid(email)
}

/**
 * A join the server refused because the date is no longer what the page showed, after which the
 * dates are read again: [SeatsOpened] (`CONFLICT`: the date has seats, book it instead) or
 * [DateClosed] (`DEPARTURE_NOT_OPEN` / `NOT_FOUND`: cancelled, past its cutoff, or gone).
 */
internal data class WaitlistOutcome(
    val departureId: String,
    val date: LocalDate,
    val kind: Kind,
) {
    enum class Kind {
        SeatsOpened,
        DateClosed,

        /** Opened from a "a place opened" push (M3-M5), and the fresh dates show the date bookable. */
        PlaceOpened,
    }
}

/**
 * What a trip link asked for beyond the trip (M3-M5): the [date] to open on (`?date=`) and whether it came from a
 * "a place opened" push ([placeOpened]). Empty for a tap in a list.
 */
internal data class TripLink(
    val date: LocalDate? = null,
    val placeOpened: Boolean = false,
)

/**
 * A date can be picked when it can be booked, or when it is sold out: picking a full date shows the
 * sold-out notice (HANDOFF screen 3). A cancelled or closed date is shown with its reason on the card
 * but cannot be picked: there is no notice or waitlist for it (D3: only sold-out dates get one).
 */
internal fun DepartureDto.isSelectable(): Boolean =
    when (availability) {
        DateAvailability.Open, DateAvailability.SoldOut -> true
        DateAvailability.Cancelled, DateAvailability.Closed -> false
    }

/**
 * [waitlists] is the device's memory of waiting-list joins (M4-M5): read for this trip's dates, kept
 * in step with what the server's dates say (see [reconcileJoins]), and written on a successful join.
 */
internal class TripDetailViewModel(
    private val slug: String,
    private val repository: TripDetailRepository,
    private val waitlists: WaitlistMemory,
    private val link: TripLink = TripLink(),
    // The hearts (MP-M1): the app's TripLikeStore; none in tests that do not look at them.
    private val hearts: TripHearts = TripHearts.None,
) : ViewModel() {
    private val _uiState = MutableStateFlow(TripDetailUiState(preview = repository.cachedCard(slug)))
    val uiState: StateFlow<TripDetailUiState> = _uiState.asStateFlow()

    /** The linked date is applied once, to the first fresh read of the dates (M3-M5). */
    private var linkApplied = link.date == null

    /** The signed-in account's email (M3-M5); null signed out or until it is read. */
    private var accountEmail: String? = null

    /**
     * The one read of [accountEmail], started when the waiting-list form first opens (M3-M5 review #4): most visits
     * never show the form, and each would cost a `GET /me` otherwise.
     */
    private var accountEmailRead: Job? = null

    /**
     * The person went on to book a date (PX-M1): this view model waits under the booking on the back stack, and the seats
     * it shows are from before. Set until the dates have been read again.
     */
    private var seatsOutdated = false

    init {
        collectTripLikes(hearts) { likes -> _uiState.update { it.copy(likes = likes) } }
        viewModelScope.launch {
            waitlists.joins.collect { joins ->
                val today = waitlists.today()
                val mine = joins.filter { it.tripSlug == slug && it.date >= today }.associate { it.departureId to it.email }
                _uiState.update { it.copy(joinedWaitlists = mine) }
            }
        }
        load()
    }

    /**
     * Two independent reads, each landing on its own: the trip renders as soon as it arrives, and
     * the date cards (live seat counts) fill in when theirs does. Once the dates are known, the
     * stored joins are checked against them, once per load.
     */
    fun load() {
        _uiState.update { it.copy(isLoading = true, error = null, liveDeparturesLoading = true) }
        val tripRead =
            viewModelScope.launch {
                when (val trip = repository.tripBySlug(slug)) {
                    is AppResult.Success -> {
                        // A fresh read: its heart becomes every screen's (the card this page was opened from included).
                        hearts.seen(trip.data.slug, trip.data.likeCount, trip.data.likedByMe)
                        _uiState.update { it.copy(isLoading = false, trip = trip.data).keepingSelection() }
                    }
                    is AppResult.Failure ->
                        _uiState.update { it.copy(isLoading = false, error = trip.error) }
                }
            }
        viewModelScope.launch {
            val live = (repository.departuresFor(slug) as? AppResult.Success)?.data
            // A failure is not an error screen: the trip's own `dates` stand in (see `departures`).
            _uiState.update { it.copy(liveDeparturesLoading = false, liveDepartures = live).keepingSelection() }
            applyLink(live)
            // The live list when it answered, else the trip's own copy once that has: both are every
            // upcoming date (the contract lists them all from today on). Neither: nothing is known, so
            // nothing is dropped.
            val dates = live ?: tripRead.join().let { _uiState.value.trip?.dates }
            // A failed live read waited for the trip: its own dates can place the linked date now.
            applyLink(live)
            if (dates != null) reconcileJoins(dates)
        }
    }

    /** "Continue": the booking flow opens over this page, and may take seats of a date shown here. */
    fun leftToBook() {
        seatsOutdated = true
    }

    /**
     * The page is in front again. After a booking its dates are read again, seats and all; back from anywhere else (the
     * host, the reviews, the app reopened) nothing is. Quiet: the dates shown stay until the answer lands, and a failed
     * read keeps them (not the trip's own, older copy) and is tried again on the next return.
     */
    fun onReturn() {
        if (!seatsOutdated) return
        seatsOutdated = false
        viewModelScope.launch {
            when (val live = repository.departuresFor(slug)) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(liveDepartures = live.data).keepingSelection() }
                    reconcileJoins(live.data)
                }
                is AppResult.Failure -> seatsOutdated = true
            }
        }
    }

    /**
     * Keeps the stored joins of this trip in step with a fresh read of its [dates] (M4-M5):
     * - a date still sold out keeps its join;
     * - a date bookable again drops it, and the band says "Seats just opened up" for it, once: the
     *   join is gone, so the next visit says nothing;
     * - a date cancelled, closed (past its cutoff) or no longer listed drops it silently: there is no
     *   list left to be on (`joinWaitlist` answers DEPARTURE_NOT_OPEN / NOT_FOUND for it), and both
     *   reads list every upcoming date, so "not listed" means gone. Silent by product decision
     *   (Ziad, 2026-10-10): the date card already shows "Cancelled" / "Booking closed".
     * If two stored dates reopened at once, only the first gets the message (the band shows one
     * outcome); both joins are dropped.
     * Only this trip's joins are judged against its dates: another trip's are not in this list. Any
     * trip's passed dates are dropped too ([WaitlistMemory.forgetPassed]).
     */
    private suspend fun reconcileJoins(dates: List<DepartureDto>) {
        waitlists.forgetPassed()
        val byId = dates.associateBy { it.id }
        val mine = waitlists.joins.first().filter { it.tripSlug == slug }
        val reopened = mine.firstNotNullOfOrNull { join -> byId[join.departureId]?.takeIf { it.availability == DateAvailability.Open } }
        val dropped = mine.filterNot { byId[it.departureId]?.availability == DateAvailability.SoldOut }
        waitlists.forget(dropped.mapTo(mutableSetOf(), JoinedWaitlist::departureId))
        if (reopened != null) {
            _uiState.update {
                // A push's "A place opened" (M3-M5) already says it, for the date the person came for.
                if (it.waitlistOutcome?.kind == WaitlistOutcome.Kind.PlaceOpened) {
                    it
                } else {
                    it.copy(waitlistOutcome = WaitlistOutcome(reopened.id, reopened.date, WaitlistOutcome.Kind.SeatsOpened))
                }
            }
        }
    }

    /**
     * Opens the page on the linked date (M3-M5), once, from the first read of the dates: picked when it can be
     * (bookable or sold out), and said to be open again ("A place opened — book now") only when the push said so
     * *and* the [live] read shows it bookable (seat counts are hints: by the tap the place may be gone, and then the
     * sold-out notice shows instead). A failed live read picks from the trip's own copy and claims nothing.
     */
    private fun applyLink(live: List<DepartureDto>?) {
        if (linkApplied) return
        val state = _uiState.value
        if (live == null && state.trip == null) return
        linkApplied = true
        val linked = state.departures.firstOrNull { it.date == link.date && it.isSelectable() } ?: return
        val opened = link.placeOpened && live?.firstOrNull { it.id == linked.id }?.availability == DateAvailability.Open
        _uiState.update {
            it.copy(
                selectedDepartureId = linked.id,
                waitlist = null,
                waitlistOutcome = if (opened) WaitlistOutcome(linked.id, linked.date, WaitlistOutcome.Kind.PlaceOpened) else null,
                revealDates = true,
            )
        }
    }

    /** A tap on the hero's heart; false for a guest, whom the screen offers the sign-in sheet (MP-M1). */
    fun toggleLike(): Boolean {
        val shown = _uiState.value.like ?: return true
        return hearts.toggle(slug, shown)
    }

    /** The page has scrolled to the linked date. */
    fun datesRevealed() {
        _uiState.update { it.copy(revealDates = false) }
    }

    /** The push pre-prompt was answered, or was not needed (M3-M5). */
    fun pushPromptDone() {
        _uiState.update { it.copy(askForPush = false) }
    }

    /**
     * Tapping the selected date again clears it; a date that cannot be picked is ignored. A new pick
     * drops the waiting-list form and the last join's outcome: both were about the old date.
     */
    fun selectDeparture(departureId: String) {
        _uiState.update { state ->
            val departure = state.departures.firstOrNull { it.id == departureId }
            when {
                departure == null || !departure.isSelectable() -> state
                state.selectedDepartureId == departureId -> state.copy(selectedDepartureId = null).withoutWaitlistForm()
                else -> state.copy(selectedDepartureId = departureId).withoutWaitlistForm()
            }
        }
    }

    /** "Join the waiting list" on the sold-out notice: opens the form for the selected sold-out date. */
    fun openWaitlist() {
        _uiState.update { state ->
            val full = state.selectedDeparture?.takeIf { it.availability == DateAvailability.SoldOut } ?: return@update state
            when {
                // Already on its list: the notice says so instead of offering the form again.
                full.id in state.joinedWaitlists -> state
                state.waitlist?.departureId == full.id -> state
                // Signed in: the account's email, which the person can still change (M3-M5).
                else -> state.copy(waitlist = WaitlistForm(full.id, email = accountEmail.orEmpty()))
            }
        }
        if (_uiState.value.waitlist != null) readAccountEmailOnce()
    }

    private fun readAccountEmailOnce() {
        if (accountEmailRead != null) return
        accountEmailRead =
            viewModelScope.launch {
                accountEmail = repository.accountEmail()
                // The form opened before the email arrived is filled now, unless something was typed meanwhile.
                accountEmail?.let { email -> updateForm { form -> if (form.email.isEmpty()) form.copy(email = email) else form } }
            }
    }

    /**
     * Kept as typed, nothing filtered: rewriting the text under the user's cursor fights the keyboard,
     * and the inline check ([WaitlistForm.isEmailValid]) says what is wrong instead.
     */
    fun setWaitlistEmail(email: String) {
        updateForm { it.copy(email = email, error = null) }
    }

    /** The error sheet was closed (ERR-M1): the form stays as typed. */
    fun dismissWaitlistError() {
        updateForm { it.copy(error = null) }
    }

    fun increaseWaitlistParty() {
        val max = _uiState.value.maxPartySize
        updateForm { it.copy(partySize = (it.partySize + 1).coerceAtMost(max), error = null) }
    }

    fun decreaseWaitlistParty() {
        updateForm { it.copy(partySize = (it.partySize - 1).coerceAtLeast(TripDetailUiState.MIN_PARTY_SIZE), error = null) }
    }

    /**
     * Sends the form. Branches on the error code only:
     * - `CONFLICT` (the date has seats again), `DEPARTURE_NOT_OPEN` / `NOT_FOUND` (cancelled, closed or
     *   gone): the date is no longer what the page showed, so the dates are read again and the band
     *   says what the fresh read shows ([outcomeAfterReread]);
     * - anything else (`RATE_LIMITED` = this date's list is full, `VALIDATION_FAILED`, network): stays
     *   on the form, which shows it.
     * Seat counts are hints, so a refusal is expected, never a crash.
     */
    fun joinWaitlist() {
        val state = _uiState.value
        val form = state.openWaitlist ?: return
        val full = state.selectedDeparture ?: return
        if (form.submitting || !form.isEmailValid) return
        val email = WaitlistEmail.normalised(form.email)
        updateForm { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val result = repository.joinWaitlist(form.departureId, WaitlistRequest(email = email, partySize = form.partySize))
            when (result) {
                is AppResult.Success -> {
                    _uiState.update {
                        it.copy(
                            joinedWaitlists = it.joinedWaitlists + (form.departureId to email),
                            waitlist = it.waitlist?.takeUnless { open -> open.departureId == form.departureId },
                            // The moment a push permission has an obvious reason (handoff §3).
                            askForPush = true,
                        )
                    }
                    waitlists.remember(form.departureId, slug, full.date, form.partySize, email)
                }
                is AppResult.Failure ->
                    when ((result.error as? AppError.Api)?.code) {
                        ApiErrorCodes.CONFLICT, ApiErrorCodes.DEPARTURE_NOT_OPEN, ApiErrorCodes.NOT_FOUND ->
                            outcomeAfterReread(form.departureId, full.date, result.error)
                        else -> updateForm(form.departureId) { it.copy(submitting = false, error = result.error) }
                    }
            }
        }
    }

    /**
     * Reads the dates again after a refusal that says the date changed, and only then says how: the
     * band claims "seats opened up" only when the fresh read shows the date bookable, and "can't be
     * booked" only when it shows it cancelled, closed or gone. If the read fails, or still shows the
     * date sold out, nothing is claimed: the form stays, showing [refusal] (a neutral "try again" for
     * `CONFLICT`), and the dates already shown are kept rather than the trip's own, older copy.
     */
    private suspend fun outcomeAfterReread(
        departureId: String,
        date: LocalDate,
        refusal: AppError,
    ) {
        val live = (repository.departuresFor(slug) as? AppResult.Success)?.data
        val fresh = live?.firstOrNull { it.id == departureId }
        val kind =
            when {
                live == null -> null
                fresh == null -> WaitlistOutcome.Kind.DateClosed
                else ->
                    when (fresh.availability) {
                        DateAvailability.Open -> WaitlistOutcome.Kind.SeatsOpened
                        DateAvailability.Cancelled, DateAvailability.Closed -> WaitlistOutcome.Kind.DateClosed
                        DateAvailability.SoldOut -> null
                    }
            }
        _uiState.update { state ->
            val reread = if (live != null) state.copy(liveDepartures = live).keepingSelection() else state
            if (kind == null) {
                val form = reread.waitlist?.takeIf { it.departureId == departureId }
                reread.copy(waitlist = form?.copy(submitting = false, error = refusal) ?: reread.waitlist)
            } else {
                reread.copy(
                    waitlist = reread.waitlist?.takeUnless { it.departureId == departureId },
                    // Only while the date joined from is still the one picked (checked before the
                    // re-read, which may drop a now-closed selection): a late answer must not bring
                    // the old date's message back after the user moved to another (M2-M3 review #8).
                    waitlistOutcome =
                        if (state.selectedDepartureId == departureId) WaitlistOutcome(departureId, date, kind) else reread.waitlistOutcome,
                )
            }
        }
        // The date has seats or is gone: an older join for it (from another visit) means nothing now.
        if (kind != null) waitlists.forget(setOf(departureId))
    }

    /** Applies [change] to the open form, if it is still for [departureId] (the user may have moved on). */
    private fun updateForm(
        departureId: String? = null,
        change: (WaitlistForm) -> WaitlistForm,
    ) {
        _uiState.update { state ->
            val form = state.waitlist ?: return@update state
            if (departureId != null && form.departureId != departureId) state else state.copy(waitlist = change(form))
        }
    }

    private fun TripDetailUiState.withoutWaitlistForm() = copy(waitlist = null, waitlistOutcome = null)

    /** After a refresh, a selection whose date is gone (or no longer pickable) is dropped. */
    private fun TripDetailUiState.keepingSelection(): TripDetailUiState {
        val selected = selectedDepartureId ?: return this
        val stillThere = departures.any { it.id == selected && it.isSelectable() }
        return if (stillThere) this else copy(selectedDepartureId = null)
    }
}
