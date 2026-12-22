package eg.seero.feature.booking.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import eg.seero.core.common.phone.PhoneNumbers
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.common.text.codePointLength
import eg.seero.core.datastore.ActiveHoldStore
import eg.seero.core.datastore.StoredHold
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.booking.data.BookingRepository
import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.BookingTripDto
import eg.seero.feature.booking.model.GuestRequest
import eg.seero.feature.booking.model.HeldSeatsDto
import eg.seero.feature.booking.model.NOTE_MAX_LENGTH
import eg.seero.feature.booking.model.PlaceHoldRequest
import eg.seero.feature.booking.navigation.HoldRoute
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

internal data class BookingUiState(
    val trip: BookingTripDto? = null,
    val isLoading: Boolean = true,
    /** The trip itself failed to load: the screen shows the error with a retry. */
    val loadError: AppError? = null,
    /** From `GET /trips/{slug}/departures`; null until it answers, or when it failed. */
    val liveDepartures: List<BookingDepartureDto>? = null,
    val selectedDepartureId: String? = null,
    val partySize: Int = MIN_PARTY_SIZE,
    val guestName: String = "",
    /** As typed (MV-M12): cleaned only to check it ([isPhoneValid]) and to send it ([cleanGuestPhone]). */
    val guestPhone: String = "",
    /**
     * The note to the host (MN-M1), as typed: line breaks and all. Never cut while typing (a cut would take the
     * person's last key back out under the cursor); over [NOTE_MAX_LENGTH] the field says so and the hold waits.
     */
    val note: String = "",
    val isPlacingHold: Boolean = false,
    /** Why the last hold failed; cleared by the next edit. */
    val holdError: AppError? = null,
    /**
     * Set once a hold is placed, until the screen has navigated on ([BookingViewModel.onHeldHandled]).
     * Built from the request that placed the hold, so the phone it carries is the one the hold was
     * made under even if the field is edited while the request is in flight.
     */
    val held: HoldRoute? = null,
    /**
     * [held] is not a new hold but the one this device already had (stored, still live): the hold
     * screen says so instead of a second hold being placed.
     */
    val heldAlready: Boolean = false,
    /** The last hold on this screen ran out (the held-seats screen came back at 00:00). */
    val holdExpired: Boolean = false,
    /**
     * The server takes no hold from this person for a while (`HOLD_BLOCKED`, MB-M1). Kept apart from [holdError],
     * which any edit clears: no edit lifts a block. Gone once its time has passed, which brings the button back.
     */
    val holdBlock: HoldBlock? = null,
    /** The pickup point picked (MK-M1); preselected when the trip has only one, null on a trip with none. */
    val selectedPickupId: String? = null,
    /**
     * The server refused the pickup sent (`PICKUP_UNKNOWN`, `PICKUP_REQUIRED`): the trip's pickups were read again and the
     * bar asks for one anew. Cleared by the next pick.
     */
    val pickupChanged: Boolean = false,
) {
    /** The trip's pickup points (MK-M1), each with its time on the selected date. */
    val pickupChoices: List<PickupChoice>
        get() = trip?.pickupChoices(selectedDeparture).orEmpty()

    /** The pickup the hold names: one of the trip's live pickups, else none. */
    val selectedPickupIdOrNull: String?
        get() = selectedPickupId?.takeIf { id -> trip?.livePickups().orEmpty().any { it.id == id } }

    /** A trip with several pickups needs one picked before the hold (the server says `PICKUP_REQUIRED` otherwise). */
    val needsPickup: Boolean
        get() = trip?.livePickups().orEmpty().size > 1 && selectedPickupIdOrNull == null

    /**
     * The live dates when they have answered, else the trip's own `dates` (the same shape, read with
     * the trip), so a failed departures call still leaves the screen bookable.
     */
    val departures: List<BookingDepartureDto>
        get() = liveDepartures ?: trip?.dates.orEmpty()

    val selectedDeparture: BookingDepartureDto?
        get() = departures.firstOrNull { it.id == selectedDepartureId }

    /** The party limit per booking, from the server's policy (`policy.maxPartySize`). */
    val maxPartySize: Int
        get() = trip?.policy?.maxPartySize?.takeIf { it >= MIN_PARTY_SIZE } ?: FALLBACK_MAX_PARTY_SIZE

    /**
     * The selected date's seats left, when fewer than [maxPartySize]. A hint, not a decision: the
     * hold still decides. It caps the stepper so a party that cannot fit is not sent only to come
     * back as "those seats just went", which would mislead when a smaller party fits.
     */
    val seatsLeftCap: Int?
        get() =
            selectedDeparture
                ?.takeIf { it.isOpen }
                ?.seatsRemaining
                ?.takeIf { it < maxPartySize }
                ?.coerceAtLeast(MIN_PARTY_SIZE)

    /** The stepper's upper bound: the policy's limit or the selected date's seats, whichever is lower. */
    val partyCap: Int get() = seatsLeftCap ?: maxPartySize

    val canDecreaseParty: Boolean get() = partySize > MIN_PARTY_SIZE
    val canIncreaseParty: Boolean get() = partySize < partyCap

    val isNameValid: Boolean
        get() = guestName.isNotBlank() && guestName.trim().length <= NAME_MAX_LENGTH

    /** The contract's `Phone` pattern, so a typo is caught before it costs a seat-hold attempt. */
    val isPhoneValid: Boolean
        get() = PhoneNumbers.isValid(cleanGuestPhone)

    /** The note's length as the server counts it (MN-B1): code points, after trimming. */
    val noteLength: Int
        get() = note.trim().codePointLength()

    val isNoteTooLong: Boolean
        get() = noteLength > NOTE_MAX_LENGTH

    /** The note sent: trimmed, null when nothing is left, so the body leaves it out. */
    val cleanNote: String?
        get() = note.trim().takeIf { it.isNotEmpty() }

    /** The number the hold is made under: digits and a leading `+` only ([PhoneNumbers.clean]). */
    val cleanGuestPhone: String
        get() = PhoneNumbers.clean(guestPhone)

    /**
     * The server checks all of this again and stays the authority; checking here is about not
     * spending a round trip on input that cannot succeed.
     */
    val canPlaceHold: Boolean
        get() =
            !isPlacingHold &&
                holdBlock == null &&
                selectedDeparture?.isOpen == true &&
                partySize in MIN_PARTY_SIZE..partyCap &&
                isNameValid &&
                isPhoneValid &&
                !isNoteTooLong &&
                !needsPickup

    companion object {
        const val MIN_PARTY_SIZE = 1

        /**
         * Only when the trip does not state `policy.maxPartySize`: the handoff's 6. The server
         * answers `VALIDATION_FAILED` for a party over its real limit either way.
         */
        const val FALLBACK_MAX_PARTY_SIZE = 6

        /** `PlaceHoldRequest.guest.name` `maxLength`. */
        const val NAME_MAX_LENGTH = 80
    }
}

/**
 * Date + party (HANDOFF screen 4): pick one of the trip's dates, the party size and the lead
 * contact, then place the seat hold (its length is the server's policy).
 *
 * [departureId] is the date picked on the trip page; it starts selected if it can still be booked.
 *
 * Signed in, "Your details" starts with the account's name and phone (MP-M5); a guest's starts empty. Either way the
 * fields are the hold's lead contact only: editing them never changes the account.
 *
 * [promoCode] (MPC-M1) is a shared link's code: the hold is placed with it, so its use is reserved for this booking while
 * the seats are held. A code the server refuses (CONFLICT `PROMO_*`, before any seat is claimed) must not cost the
 * person their seats: the hold is placed again at once without it, and the checkout shows the code with the reason.
 */
internal class BookingViewModel(
    private val slug: String,
    departureId: String,
    private val repository: BookingRepository,
    private val activeHold: ActiveHoldStore,
    private val clock: Clock = Clock.System,
    /** The "about to expire" reminder (M3-M7): scheduled with the hold, gone with a stored hold found over. */
    private val reminders: HoldReminderSchedule = NoHoldReminderSchedule,
    promoCode: String? = null,
) : ViewModel() {
    /** The link's code (MPC-M1), until the server refuses it: a later hold from this screen goes without it. */
    private var promoToSend: String? = promoCode?.trim()?.takeIf { it.isNotEmpty() }

    private val _uiState = MutableStateFlow(BookingUiState(selectedDepartureId = departureId))
    val uiState: StateFlow<BookingUiState> = _uiState.asStateFlow()

    /** Keeps [BookingUiState.holdBlock]'s "in 5 hours" current and lifts the block when its time is up. */
    private var blockTicker: Job? = null

    /**
     * The person has typed in (or cleared) the field (MP-M5): the account's details, however late they arrive, never
     * replace it. A blank check would not do: it would refill a field the person emptied on purpose.
     */
    private var nameTyped = false
    private var phoneTyped = false

    /** The field still holds the account's details, untouched: a sign-out takes them off again (they are its PII). */
    private var nameFromAccount = false
    private var phoneFromAccount = false

    init {
        load()
        viewModelScope.launch { followAccount() }
    }

    /** The trip and its live dates, each landing on its own. */
    fun load() {
        _uiState.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            when (val trip = repository.tripBySlug(slug)) {
                is AppResult.Success ->
                    _uiState.update {
                        it
                            .copy(isLoading = false, trip = trip.data)
                            .withValidParty()
                            .keepingSelection()
                            .withValidPickup()
                    }
                is AppResult.Failure ->
                    _uiState.update { it.copy(isLoading = false, loadError = trip.error) }
            }
        }
        refreshDepartures()
    }

    /** Only a date that can be booked is picked; tapping another moves the selection. */
    fun selectDeparture(departureId: String) {
        _uiState.update { state ->
            val departure = state.departures.firstOrNull { it.id == departureId }
            if (departure?.isOpen == true) {
                state.copy(selectedDepartureId = departureId, holdError = null, holdExpired = false).withValidParty()
            } else {
                state
            }
        }
    }

    /** A pickup point (MK-M1); only one of the trip's own is taken. */
    fun selectPickup(pickupId: String) {
        _uiState.update { state ->
            if (state.trip
                    ?.livePickups()
                    .orEmpty()
                    .none { it.id == pickupId }
            ) {
                state
            } else {
                state.copy(selectedPickupId = pickupId, pickupChanged = false, holdError = null)
            }
        }
    }

    fun increaseParty() = _uiState.update { it.copy(partySize = (it.partySize + 1).coerceAtMost(it.partyCap), holdError = null) }

    fun decreaseParty() =
        _uiState.update {
            it.copy(partySize = (it.partySize - 1).coerceAtLeast(BookingUiState.MIN_PARTY_SIZE), holdError = null)
        }

    fun setGuestName(name: String) {
        nameTyped = true
        nameFromAccount = false
        _uiState.update { it.copy(guestName = name.take(BookingUiState.NAME_MAX_LENGTH), holdError = null) }
    }

    /**
     * Keeps exactly what was typed (MV-M12): cleaning on every key took a typed space or dash back out of the
     * field under the cursor. "010 1234 5678" and "+20 10…" are both cleaned to what the contract's `Phone`
     * pattern accepts only when checked and sent ([BookingUiState.cleanGuestPhone]).
     */
    fun setGuestPhone(phone: String) {
        phoneTyped = true
        phoneFromAccount = false
        _uiState.update { it.copy(guestPhone = phone, holdError = null) }
    }

    /** The note to the host (MN-M1): kept as typed; checked and trimmed only when sent. */
    fun setNote(note: String) = _uiState.update { it.copy(note = note, holdError = null) }

    /**
     * Signed in → the account's name and phone into the fields not typed in; signed out → the account's details off
     * again. Follows a sign-in or sign-out made while the form is open (from the Profile tab). [collectLatest] drops an
     * account read still in flight when the sign-in ends, so the last account's details cannot land after it.
     * Runs beside [load]: the form never waits for the account.
     */
    private suspend fun followAccount() {
        repository.session
            .filter { it !is SessionState.Unknown }
            .map { it is SessionState.SignedIn }
            .distinctUntilChanged()
            .collectLatest { signedIn -> if (signedIn) fillFromAccount() else forgetAccountDetails() }
    }

    private suspend fun fillFromAccount() {
        val account = repository.accountContact() ?: return
        val name =
            account.name
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.take(BookingUiState.NAME_MAX_LENGTH)
        // The national form Profile's edit shows ("01090880757", also for a "+20…" kept): the field's check takes both.
        val phone = account.phone?.let(PhoneNumbers::normalizeMobile)?.takeIf { it.isNotEmpty() }
        val fillName = name != null && !nameTyped
        val fillPhone = phone != null && !phoneTyped
        if (fillName) nameFromAccount = true
        if (fillPhone) phoneFromAccount = true
        _uiState.update {
            it.copy(
                guestName = if (fillName && name != null) name else it.guestName,
                guestPhone = if (fillPhone && phone != null) phone else it.guestPhone,
            )
        }
    }

    private fun forgetAccountDetails() {
        val clearName = nameFromAccount
        val clearPhone = phoneFromAccount
        nameFromAccount = false
        phoneFromAccount = false
        if (!clearName && !clearPhone) return
        _uiState.update {
            it.copy(
                guestName = if (clearName) "" else it.guestName,
                guestPhone = if (clearPhone) "" else it.guestPhone,
            )
        }
    }

    fun placeHold() {
        val state = _uiState.value
        val departure = state.selectedDeparture
        if (!state.canPlaceHold || departure == null) return
        _uiState.update { it.copy(isPlacingHold = true, holdError = null, holdExpired = false) }

        val request =
            PlaceHoldRequest(
                departureId = departure.id,
                partySize = state.partySize,
                guest = GuestRequest(name = state.guestName.trim(), phone = state.cleanGuestPhone),
                note = state.cleanNote,
                pickupId = state.selectedPickupIdOrNull,
                promoCode = promoToSend,
            )
        viewModelScope.launch {
            // One hold at a time. The back stack guards this within a session (navigateToBooking);
            // after a restart, or once a link reset the stack, only the stored hold knows.
            when (val existing = liveStoredHold()) {
                is StoredHoldCheck.Live -> {
                    // No hold is placed, so nothing took the note: the checkout sends it with the payment (MN-M1). Nor the
                    // link's code (MPC-M1): the checkout offers it, unless the hold is already priced with it.
                    val route = existing.route
                    val offered = request.promoCode?.takeUnless { it.equals(route.promoCode, ignoreCase = true) }
                    _uiState.update {
                        it.copy(
                            isPlacingHold = false,
                            held =
                                route.copy(
                                    note = request.note,
                                    pickupId = request.pickupId,
                                    offeredPromoCode = offered,
                                    // GAP-M1: what was just typed, for the checkout's payer fields.
                                    guestName = request.guest.name,
                                ),
                            heldAlready = true,
                        )
                    }
                    return@launch
                }
                is StoredHoldCheck.Unknown -> {
                    _uiState.update { it.copy(isPlacingHold = false, holdError = existing.error) }
                    return@launch
                }
                StoredHoldCheck.None -> Unit
            }
            place(request)
        }
    }

    /**
     * `placeHold`. [refusedPromo] is the code (and its `PROMO_*` reason) a first try was refused for: this try goes without
     * it, and the checkout says why it is not applied.
     */
    private suspend fun place(
        request: PlaceHoldRequest,
        refusedPromo: Pair<String, String>? = null,
    ) {
        when (val result = repository.placeHold(request)) {
            is AppResult.Success -> {
                val seats = result.data
                val receivedAt = clock.now()
                val route = holdRouteOf(seats, request, refusedPromo)
                // Stored before the hold screen opens, so there is never a live hold on screen
                // that a restart would forget.
                // MPC-M1: with its departure, so the hold reopened from here can still price a promo code.
                val stored =
                    storeHold(StoredHold(seats.ref, request.guest.phone, seats.holdExpiresAt, seats.serverNow, route.departureId))
                // Only a stored hold gets a reminder: its tap reads the hold back with the stored phone, and
                // without one would have to say the seats were released while they are still held.
                val deadline = HoldDeadline.from(seats.holdExpiresAt, seats.serverNow, receivedAt)
                if (stored && deadline != null) {
                    reminders.onHeld(seats.ref, deadline, _uiState.value.trip?.title, request.partySize)
                }
                _uiState.update { it.copy(isPlacingHold = false, held = route, heldAlready = false) }
            }

            is AppResult.Failure -> {
                val block = result.error.asHoldBlocked()
                if (block != null) {
                    onHoldBlocked(block.retryAfterSeconds)
                    return
                }
                if (result.error.isPickupRefused()) {
                    onPickupRefused()
                    return
                }
                // MPC-M1: the link's code does not apply; nothing was claimed. The seats are what the person asked for,
                // so they are held without it at once, and the checkout shows the code with the reason.
                val refusal = result.error.promoRefusal()
                val code = request.promoCode
                if (refusal != null && code != null) {
                    promoToSend = null
                    place(request.copy(promoCode = null), refusedPromo = code to refusal)
                    return
                }
                _uiState.update { it.copy(isPlacingHold = false, holdError = result.error) }
                // The seat counts on screen were wrong (someone else took the seats, or booking
                // closed): re-read them rather than let the user try the same date again blind.
                if (result.error.isStaleDates()) refreshDepartures()
            }
        }
    }

    /** What the held seats screen opens with: the server's answer, and what this request sent that checkout sends again. */
    private fun holdRouteOf(
        seats: HeldSeatsDto,
        request: PlaceHoldRequest,
        refusedPromo: Pair<String, String>?,
    ) = HoldRoute(
        ref = seats.ref,
        holdExpiresAt = seats.holdExpiresAt,
        serverNow = seats.serverNow,
        totalAmount = seats.total.amount,
        totalCurrency = seats.total.currencyCode,
        totalPiastres = seats.total.amountPiastres,
        guestPhone = request.guest.phone,
        paymentMethods = seats.paymentMethods,
        note = request.note,
        // MK-M1 (review #6): this hold took the pickup itself, so checkout sends none; sending it again could only fail
        // (PICKUP_UNKNOWN) if staff took it off meanwhile, after they had already moved this hold.
        pickupId = null,
        // MPC-M1: what the checkout's live promo preview prices, and the hold's own code as the server priced it.
        departureId = seats.departureId ?: request.departureId,
        partySize = seats.partySize ?: request.partySize,
        listTotalAmount = seats.promo?.let { seats.listTotal?.amount },
        listTotalPiastres = seats.promo?.let { seats.listTotal?.amountPiastres },
        promoCode = seats.promo?.code,
        promoDiscountAmount = seats.promo?.discount?.amount,
        promoDiscountPiastres = seats.promo?.discount?.amountPiastres,
        offeredPromoCode = refusedPromo?.first,
        offeredPromoRefusal = refusedPromo?.second,
        // GAP-M1: the contact typed here is the payer too; checkout starts with it.
        guestName = request.guest.name,
    )

    /**
     * The pickup sent is not one of the trip's now (staff changed the list since it was read), or the trip gained a second
     * one: the trip is read again, a refused pick dropped (an only pickup is picked again), and the bar asks for one.
     */
    private suspend fun onPickupRefused() {
        _uiState.update { it.copy(isPlacingHold = false, holdError = null, selectedPickupId = null, pickupChanged = true) }
        val trip = (repository.tripBySlug(slug) as? AppResult.Success)?.data
        _uiState.update { state -> (if (trip != null) state.copy(trip = trip) else state).withValidPickup() }
    }

    /**
     * `retryAfter` counts from when the answer arrived, so the deadline is the device's clock read now plus it (the
     * device clock is all there is to count against: the error carries no `serverNow`). The ticker re-reads the clock
     * each time rather than counting down, so a backgrounded app is right when it comes back.
     */
    private fun onHoldBlocked(retryAfterSeconds: Long?) {
        val receivedAt = clock.now()
        val until = retryAfterSeconds?.let { receivedAt + it.seconds }
        val block = HoldBlock(until = until, left = retryAfterSeconds?.seconds?.toBlockTimeLeft())
        _uiState.update { it.copy(isPlacingHold = false, holdError = null, holdBlock = block) }
        blockTicker?.cancel()
        if (until == null) return
        blockTicker =
            viewModelScope.launch {
                while (true) {
                    val left = until - clock.now()
                    if (!left.isPositive()) {
                        _uiState.update { it.copy(holdBlock = null) }
                        break
                    }
                    _uiState.update { it.copy(holdBlock = HoldBlock(until, left.toBlockTimeLeft())) }
                    delay(left.coerceAtMost(BLOCK_TICK))
                }
            }
    }

    /**
     * A failed local write (a full disk) must not cost the user a hold the server already gave them:
     * they still go on to it; it just will not survive a restart.
     */
    private suspend fun storeHold(hold: StoredHold): Boolean =
        try {
            activeHold.save(hold)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failed: Exception) {
            Logger.withTag(LOG_TAG).w(failed) { "Could not store the hold; Home will not offer to continue it" }
            false
        }

    /**
     * The stored hold, read again: still held → hand over to it; over (or unknown to the server) →
     * forget it and go on; no answer → do not place a second hold blind, say why.
     */
    private suspend fun liveStoredHold(): StoredHoldCheck {
        val stored = activeHold.hold.first() ?: return StoredHoldCheck.None
        return when (val read = repository.heldBooking(stored.ref, stored.guestPhone)) {
            is AppResult.Success -> {
                val booking = read.data
                // The same "still held" rule as Home's card and the hold screen.
                val holdExpiresAt = booking.holdExpiresAt
                val deadline = booking.liveDeadline(clock.now())
                if (holdExpiresAt != null && deadline != null) {
                    // A live read: the reminder follows the fresh deadline (M3-M7), none while paying (M3-M1).
                    reminders.onLiveRead(stored.ref, booking, deadline)
                    // The fresh pair, just read: the hold screen's countdown is right from its
                    // first frame even if its own re-read fails.
                    StoredHoldCheck.Live(reopenedHold(stored, booking, holdExpiresAt))
                } else {
                    activeHold.clear(stored.ref)
                    reminders.onEnded(stored.ref)
                    StoredHoldCheck.None
                }
            }
            is AppResult.Failure ->
                if (read.error.isNotFound()) {
                    activeHold.clear(stored.ref)
                    reminders.onEnded(stored.ref)
                    StoredHoldCheck.None
                } else {
                    StoredHoldCheck.Unknown(read.error)
                }
        }
    }

    private sealed interface StoredHoldCheck {
        data object None : StoredHoldCheck

        data class Live(
            val route: HoldRoute,
        ) : StoredHoldCheck

        data class Unknown(
            val error: AppError,
        ) : StoredHoldCheck
    }

    /** The error sheet for a refused hold was closed (ERR-M1); the dates were already read again where stale. */
    fun dismissHoldError() = _uiState.update { it.copy(holdError = null) }

    /** The screen has moved on to the held seats; going back here must not navigate again. */
    fun onHeldHandled() = _uiState.update { it.copy(held = null, heldAlready = false) }

    /**
     * Back from the held seats: released by the user, or run out ([expired]). Either way the seats
     * went back on sale, so the counts on screen are stale and are read again.
     */
    fun onHoldEnded(expired: Boolean) {
        _uiState.update { it.copy(holdExpired = expired, holdError = null) }
        refreshDepartures()
    }

    private fun refreshDepartures() {
        viewModelScope.launch {
            val live = (repository.departuresFor(slug) as? AppResult.Success)?.data
            // A failure is not an error screen: the last list, or the trip's own dates, stand in.
            _uiState.update { it.copy(liveDepartures = live ?: it.liveDepartures).keepingSelection() }
        }
    }

    /** A selection whose date is gone or can no longer be booked is dropped, never silently kept. */
    private fun BookingUiState.keepingSelection(): BookingUiState {
        val selected = selectedDepartureId ?: return this
        // Until a list with dates has answered there is nothing to check the selection against (and a
        // selection that matches no date selects nothing: see `selectedDeparture`).
        if (departures.isEmpty()) return this
        val stillOpen = departures.any { it.id == selected && it.isOpen }
        return if (stillOpen) withValidParty() else copy(selectedDepartureId = null)
    }

    /**
     * A party chosen before the policy arrived, or before a fresh seat count, may be over the cap;
     * the stepper's note says why it went down.
     */
    private fun BookingUiState.withValidParty(): BookingUiState =
        copy(partySize = partySize.coerceIn(BookingUiState.MIN_PARTY_SIZE, partyCap))

    /** A pick that is not (any more) one of the trip's is dropped; a trip's only pickup is picked for the person. */
    private fun BookingUiState.withValidPickup(): BookingUiState {
        val pickups = trip?.livePickups().orEmpty()
        val kept = selectedPickupId?.takeIf { id -> pickups.any { it.id == id } }
        return copy(selectedPickupId = kept ?: pickups.singleOrNull()?.id)
    }

    private fun AppError.isPickupRefused(): Boolean =
        this is AppError.Api &&
            code == ApiErrorCodes.VALIDATION_FAILED &&
            (reason == ApiErrorReasons.PICKUP_UNKNOWN || reason == ApiErrorReasons.PICKUP_REQUIRED)

    private fun AppError.asHoldBlocked(): AppError.Api? = (this as? AppError.Api)?.takeIf { it.code == ApiErrorCodes.HOLD_BLOCKED }

    private fun AppError.isStaleDates(): Boolean =
        this is AppError.Api && (code == ApiErrorCodes.NO_SEATS_AVAILABLE || code == ApiErrorCodes.DEPARTURE_NOT_OPEN)
}

private const val LOG_TAG = "booking"

/** How often a block's "in 40 minutes" is said again: the smallest unit it is said in. */
private val BLOCK_TICK = 1.minutes
