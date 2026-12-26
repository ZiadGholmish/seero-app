package eg.seero.feature.mytrips.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import eg.seero.core.common.error.AppErrorController
import eg.seero.core.common.network.Connectivity
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.mytrips.data.BookingList
import eg.seero.feature.mytrips.data.MyBookingsPagingSource
import eg.seero.feature.mytrips.data.MyTripsApiService
import eg.seero.feature.mytrips.data.MyTripsRepository
import eg.seero.feature.mytrips.data.TripPhotos
import eg.seero.feature.mytrips.data.UpcomingTickets
import eg.seero.feature.mytrips.data.allBookings
import eg.seero.feature.mytrips.model.MyBookingDto
import eg.seero.feature.mytrips.model.MyWaitlistEntryDto
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** A waiting-list join made on this device while signed out; [title] when a card on this device showed it. */
internal data class DeviceJoin(
    val departureId: String,
    val tripSlug: String,
    val title: String?,
    val date: LocalDate,
    val partySize: Int,
)

internal data class MyTripsUiState(
    val session: SessionState = SessionState.Unknown,
    val upcoming: SectionLoad<MyBookingDto> = SectionLoad.Loading,
    val waitlist: SectionLoad<MyWaitlistEntryDto> = SectionLoad.Loading,
    /** Past's `totalItems` from its first page, for the header; null until then or after sign-out. */
    val pastTotal: Long? = null,
    /** A pull-to-refresh is under way: until Upcoming and the waiting list are read again. */
    val refreshing: Boolean = false,
    val deviceJoins: List<DeviceJoin> = emptyList(),
    /**
     * Upcoming's rows could not be read again (MO-M1): those shown are the ones kept on the phone, current as of this
     * (the server's clock); null while they are the server's latest answer, or when nobody can tell how old they are.
     */
    val upcomingKeptSince: Instant? = null,
    /** The same for Past's first page, when the kept rows stand in for it. */
    val pastKeptSince: Instant? = null,
    /**
     * The platform says the phone has no connection (MO-M3): the offline banner shows, and "Rate your trip" (it needs the
     * server) is disabled with its reason.
     */
    val offline: Boolean = false,
    /** ML-M1: the references in Upcoming that wait for the traveller's answer (move or cancel), its time not over. */
    val answerNeeded: Set<String> = emptySet(),
) {
    /** The oldest of the sections shown from the phone after a failed read: "Last updated …"; null when all are current. */
    val keptSince: Instant? get() = listOfNotNull(upcomingKeptSince, pastKeptSince).minOrNull()
}

/**
 * My trips (M3-M0; one list since MV-M2). Signed out: a sign-in prompt and the device's own waiting-list joins
 * (shown until sign-in attaches them to the account, M3-B1). Signed in: one list of three sections, Upcoming and the
 * Waiting list each read whole (they are small) and Past paged at the end ([pastBookings]), each loading and failing
 * on its own, so the list never waits on Past.
 *
 * Signing in or out anywhere (Settings, the sheet, a refused refresh) reaches this screen through the
 * session, so it never needs telling.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class MyTripsViewModel(
    private val repository: MyTripsRepository,
    /**
     * The boarding codes of the week ahead, fetched after each Upcoming read (MO-M2) and never waited for: the list and
     * the pull's indicator do not depend on them.
     */
    private val tickets: UpcomingTickets = UpcomingTickets.None,
    /** Whether the phone is online (MO-M3): the banner, and the read again when the connection comes back. */
    private val connectivity: Connectivity = Connectivity.AlwaysOnline,
    /** "No connection" after a pull that could not reach the server (MO-M3), said once by the app's message host. */
    private val errors: AppErrorController = AppErrorController(),
    /** The booked trips' covers loaded onto the disk after each Upcoming read (MO-M3), never waited for. */
    private val photos: TripPhotos = TripPhotos.None,
) : ViewModel() {
    private val _uiState = MutableStateFlow(MyTripsUiState())
    val uiState: StateFlow<MyTripsUiState> = _uiState.asStateFlow()

    /** Upcoming's answers so far: each may correct [MyTripsRepository.serverNow]. */
    private val upcomingReads = MutableStateFlow(0)

    private var upcomingJob: Job? = null
    private var waitlistJob: Job? = null
    private var refreshJob: Job? = null

    /** Past's current source, so a visit or a pull can ask it for a fresh read. */
    private var pastSource: MyBookingsPagingSource? = null

    /** Past while signed in, page by page as the list reaches its end; empty otherwise. */
    val pastBookings: Flow<PagingData<MyBookingDto>> =
        repository.session
            .map { it is SessionState.SignedIn }
            .distinctUntilChanged()
            .flatMapLatest { signedIn ->
                if (!signedIn) {
                    flowOf(PagingData.empty())
                } else {
                    Pager(PAGING) {
                        MyBookingsPagingSource(repository, BookingList.Past, onFirstPage = ::onPastFirstPage).also { pastSource = it }
                    }.flow
                }
            }.cachedIn(viewModelScope)

    init {
        viewModelScope.launch { repository.loadSession() }
        repository.session
            .onEach { session ->
                val wasSignedIn = _uiState.value.session is SessionState.SignedIn
                if (session !is SessionState.SignedIn) {
                    // The account's lists go with its sign-in: the next person on this phone must never see
                    // them, not even while their own read is under way (M3-M0 review #5).
                    upcomingJob?.cancel()
                    waitlistJob?.cancel()
                    refreshJob?.cancel()
                    _uiState.update {
                        it.copy(
                            session = session,
                            upcoming = SectionLoad.Loading,
                            waitlist = SectionLoad.Loading,
                            pastTotal = null,
                            refreshing = false,
                            upcomingKeptSince = null,
                            pastKeptSince = null,
                        )
                    }
                } else {
                    _uiState.update { it.copy(session = session) }
                    if (!wasSignedIn) {
                        loadUpcoming()
                        loadWaitlist()
                    }
                }
            }.launchIn(viewModelScope)
        connectivity.online
            .onEach { online ->
                val wasOffline = _uiState.value.offline
                _uiState.update { it.copy(offline = !online) }
                when {
                    // The connection came back (MO-M3, MO-M2 review #8): what is shown from the phone is read again.
                    online && wasOffline -> refresh()
                    // Gone: rows read a moment ago are now as old as their last read, and say so at once (MO-M1 review #9).
                    !online -> markKeptRows()
                }
            }.launchIn(viewModelScope)
        followOpenChoices()
        repository.deviceJoins
            .onEach { joins ->
                _uiState.update { state ->
                    state.copy(
                        deviceJoins =
                            joins
                                .sortedBy { it.date }
                                .map {
                                    DeviceJoin(
                                        it.departureId,
                                        it.tripSlug,
                                        repository.cachedTitle(it.tripSlug),
                                        it.date,
                                        it.partySize,
                                    )
                                },
                    )
                }
            }.launchIn(viewModelScope)
    }

    /**
     * ML-M1: which rows say "Answer needed". Rows kept on the phone may carry a question long over, so each is judged by
     * the server's clock, and again when the next one ends, or an answer brings that clock with the same rows. A clock that stands still (a test's) is not waited on.
     */
    private fun followOpenChoices() {
        viewModelScope.launch {
            val rows = uiState.map { it.upcoming.openChoices() }.distinctUntilChanged()
            combine(rows, upcomingReads) { choices, _ -> choices }.collectLatest { choices ->
                var now = repository.serverNow()
                while (true) {
                    val open = choices.filterValues { it > now }
                    _uiState.update { it.copy(answerNeeded = open.keys) }
                    val next = open.values.minOrNull() ?: return@collectLatest
                    delay((next - now).coerceAtMost(CHOICE_RECHECK))
                    val after = repository.serverNow()
                    if (after == now) return@collectLatest
                    now = after
                }
            }
        }
    }

    private fun SectionLoad<MyBookingDto>.openChoices(): Map<String, Instant> =
        (this as? SectionLoad.Loaded)
            ?.items
            .orEmpty()
            .mapNotNull { booking ->
                val until = booking.dateChoice?.let { Instant.parseOrNull(it.answerBy) }
                until?.let { booking.ref to it }
            }.toMap()

    /**
     * Each visit after the first (M3-M0 review #11): all three sections are read again, so a hold placed on the
     * booking screen, a review just written or a booking made on another phone shows. What is shown stays until
     * the new read arrives.
     */
    fun refresh() {
        if (_uiState.value.session !is SessionState.SignedIn) return
        reloadAll()
    }

    /**
     * Pull-to-refresh: all three again; the indicator stays until Upcoming and the waiting list are back. With no
     * connection (MO-M3) nothing is asked: the indicator does not turn, the rows stay, and the app says "No connection"
     * once; never an error screen over the rows. A pull whose Upcoming read cannot reach the server says the same.
     */
    fun pullToRefresh() {
        if (_uiState.value.session !is SessionState.SignedIn) return
        if (_uiState.value.offline) {
            errors.show(AppError.Network)
            return
        }
        refreshJob?.cancel()
        _uiState.update { it.copy(refreshing = true) }
        // A pull asks again for the codes checked a moment ago too: the traveller asked for everything fresh.
        reloadAll(forceTickets = true, pulled = true)
        val reads = listOfNotNull(upcomingJob, waitlistJob)
        refreshJob =
            viewModelScope.launch {
                reads.joinAll()
                _uiState.update { it.copy(refreshing = false) }
            }
    }

    /** "Try again" in the Upcoming section: only that section is read again. */
    fun retryUpcoming() = loadUpcoming()

    /** "Try again" in the Waiting list section. */
    fun retryWaitlist() = loadWaitlist()

    private fun reloadAll(
        forceTickets: Boolean = false,
        pulled: Boolean = false,
    ) {
        loadUpcoming(forceTickets, pulled)
        loadWaitlist()
        pastSource?.invalidate()
    }

    private fun onPastFirstPage(
        total: Long,
        keptSince: Instant?,
    ) {
        _uiState.update { it.copy(pastTotal = total, pastKeptSince = keptSince) }
    }

    /**
     * Cache-then-network (MO-M1): with nothing shown yet, the rows kept on the phone show at once (no skeleton when
     * there are some) while the server is asked. Its answer replaces them; if it cannot be had, the rows shown stay and
     * say how old they are ([MyTripsUiState.upcomingKeptSince]), so they are never passed off as live.
     */
    private fun loadUpcoming(
        forceTickets: Boolean = false,
        pulled: Boolean = false,
    ) {
        if (_uiState.value.session !is SessionState.SignedIn) return
        upcomingJob?.cancel()
        // Keep what is shown while re-reading; only a first read (or one after a failure) shows the skeleton.
        if (_uiState.value.upcoming !is SectionLoad.Loaded) _uiState.update { it.copy(upcoming = SectionLoad.Loading) }
        upcomingJob =
            viewModelScope.launch {
                if (_uiState.value.upcoming !is SectionLoad.Loaded) {
                    repository.kept(BookingList.Upcoming)?.let { kept ->
                        _uiState.update {
                            if (it.upcoming is SectionLoad.Loaded) {
                                it
                            } else {
                                it.copy(
                                    upcoming = SectionLoad.Loaded(kept.items),
                                    // Offline, the kept rows say how old they are at once, not after the read fails.
                                    upcomingKeptSince = if (it.offline) kept.updatedAt else it.upcomingKeptSince,
                                )
                            }
                        }
                    }
                }
                when (val result = repository.allBookings(BookingList.Upcoming)) {
                    is AppResult.Success -> {
                        _uiState.update { it.copy(upcoming = SectionLoad.Loaded(result.data), upcomingKeptSince = null) }
                        upcomingReads.update { it + 1 }
                        // On a scope of its own, after the list is shown: the codes never hold the list or the pull up.
                        // A list that changed (a refund re-issues a code without changing its status) asks again for every
                        // code, each with its tag; only an unchanged one (a 304) may skip those checked a moment ago.
                        tickets.refresh(result.data, force = forceTickets || !repository.upcomingUnchanged)
                        photos.keep(result.data)
                    }
                    is AppResult.Failure -> {
                        // Rows still shown are the phone's: when they were last current is the store's to say.
                        val keptSince =
                            if (_uiState.value.upcoming is SectionLoad.Loaded) {
                                repository
                                    .kept(
                                        BookingList.Upcoming,
                                    )?.updatedAt
                            } else {
                                null
                            }
                        _uiState.update {
                            it.copy(upcoming = it.upcoming.after(SectionLoad.Failed(result.error)), upcomingKeptSince = keptSince)
                        }
                        // A pull over rows still shown: they stay, and the reason is said once (MO-M3), as Home does.
                        if (pulled && keptSince != null) errors.show(result.error)
                    }
                }
            }
    }

    /**
     * The connection just went (MO-M3): Upcoming's rows on screen were current as of their last read, which the store
     * knows; the banner says since when. Nothing to do while nothing is shown, or while they already say it.
     */
    private fun markKeptRows() {
        if (_uiState.value.session !is SessionState.SignedIn) return
        if (_uiState.value.upcoming !is SectionLoad.Loaded || _uiState.value.upcomingKeptSince != null) return
        viewModelScope.launch {
            val since = repository.kept(BookingList.Upcoming)?.updatedAt ?: return@launch
            _uiState.update {
                if (it.offline &&
                    it.upcoming is SectionLoad.Loaded &&
                    it.upcomingKeptSince == null
                ) {
                    it.copy(upcomingKeptSince = since)
                } else {
                    it
                }
            }
        }
    }

    private fun loadWaitlist() {
        if (_uiState.value.session !is SessionState.SignedIn) return
        waitlistJob?.cancel()
        if (_uiState.value.waitlist !is SectionLoad.Loaded) _uiState.update { it.copy(waitlist = SectionLoad.Loading) }
        waitlistJob =
            viewModelScope.launch {
                val load =
                    when (val result = repository.waitlist()) {
                        is AppResult.Success -> SectionLoad.Loaded(result.data)
                        is AppResult.Failure -> SectionLoad.Failed(result.error)
                    }
                _uiState.update { it.copy(waitlist = it.waitlist.after(load)) }
            }
    }

    /**
     * A failed re-read keeps the rows shown (offline on a return or a pull), as Past's paged list does; only a first
     * read, or a retry of a failed one, shows the error.
     */
    private fun <T> SectionLoad<T>.after(read: SectionLoad<T>): SectionLoad<T> =
        if (this is SectionLoad.Loaded && read is SectionLoad.Failed) this else read

    private companion object {
        /** A phone that slept, or whose clock was set, is noticed within this. */
        val CHOICE_RECHECK = 1.minutes

        val PAGING =
            PagingConfig(
                pageSize = MyTripsApiService.PAGE_SIZE,
                prefetchDistance = MyTripsApiService.PAGE_SIZE / 2,
                initialLoadSize = MyTripsApiService.PAGE_SIZE,
                enablePlaceholders = false,
            )
    }
}
