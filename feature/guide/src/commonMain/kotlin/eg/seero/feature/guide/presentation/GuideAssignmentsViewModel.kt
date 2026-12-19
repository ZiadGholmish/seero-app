package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.guide.data.GuideRefusal
import eg.seero.feature.guide.data.GuideWorkRepository
import eg.seero.feature.guide.data.guideRefusal
import eg.seero.feature.guide.model.GuideAssignmentDto
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Instant

/** Where an assignment sits on the page. */
internal enum class AssignmentGroup { Pending, Upcoming, Past }

/** One assignment as the page shows it, judged at [GuideAssignmentsUiState.now]. */
internal data class AssignmentRow(
    val assignment: GuideAssignmentDto,
    val group: AssignmentGroup,
    /**
     * PENDING but past its `expiresAt` (MG-B2: the server's sweep runs every 5 minutes, so it can still read PENDING):
     * greyed out, nothing to answer.
     */
    val lapsed: Boolean,
    /** ACCEPTED, not started, and still before `withdrawUntil`. */
    val canWithdraw: Boolean,
    /** An accepted date the guide can open: the manifest, the host, the scanner. */
    val canOpen: Boolean,
)

/** What a confirm sheet asks before an answer that can't be taken back. */
internal sealed interface AssignmentConfirm {
    val id: String

    data class Decline(
        override val id: String,
    ) : AssignmentConfirm

    data class Withdraw(
        override val id: String,
    ) : AssignmentConfirm
}

/** What the page says once, in its snackbar. */
internal sealed interface AssignmentMessage {
    data object Accepted : AssignmentMessage

    data object Declined : AssignmentMessage

    data object Withdrawn : AssignmentMessage

    /** GUIDE_NOT_AVAILABLE: another date at that time (any host's), or a day marked off. */
    data object NotAvailable : AssignmentMessage

    /** ASSIGNMENT_EXPIRED. */
    data object Expired : AssignmentMessage

    /** ASSIGNMENT_CLOSED: answered elsewhere, withdrawn or removed by the host meanwhile. */
    data object Closed : AssignmentMessage

    /** DEPARTURE_NOT_OPEN: the date was called off, or the trip has started. */
    data object DepartureClosed : AssignmentMessage

    /** WITHDRAW_TOO_LATE: within 24 hours of the trip; the host can remove the guide. */
    data object TooLate : AssignmentMessage

    data class Failed(
        val error: AppError,
    ) : AssignmentMessage
}

internal data class GuideAssignmentsUiState(
    val loading: Boolean = true,
    val loadError: AppError? = null,
    val suspended: Boolean = false,
    val assignments: List<GuideAssignmentDto> = emptyList(),
    /** The moment the rows are judged at: read again on each load and when the next pending request lapses. */
    val now: Instant = Instant.DISTANT_PAST,
    /** The assignment whose answer is out: its buttons wait. */
    val acting: String? = null,
    val confirm: AssignmentConfirm? = null,
    /**
     * The request whose accept was refused for want of payout details (`GUIDE_PAYOUT_DETAILS_MISSING`, MGP-B2): a sheet
     * offers the payout page. The request stays PENDING, so the guide accepts again once back.
     */
    val payoutNeeded: String? = null,
    val message: AssignmentMessage? = null,
    /** The assignment a tapped push named (MG-M2: "Push opens the assignment"): scrolled to and outlined. */
    val focusId: String? = null,
    val signedOut: Boolean = false,
) {
    val rows: List<AssignmentRow> get() = assignments.map { it.toRow(now) }

    val pending: List<AssignmentRow> get() = rows.filter { it.group == AssignmentGroup.Pending }

    val upcoming: List<AssignmentRow> get() = rows.filter { it.group == AssignmentGroup.Upcoming }

    /** The most recent first: the server orders by start, which reads backwards for what is over. */
    val past: List<AssignmentRow> get() = rows.filter { it.group == AssignmentGroup.Past }.asReversed()
}

/** Text to [Instant], or null for a value that is not one (never thrown at the screen). */
internal fun parseInstant(value: String?): Instant? = value?.let { runCatching { Instant.parse(it) }.getOrNull() }

internal fun GuideAssignmentDto.toRow(now: Instant): AssignmentRow {
    val ends = parseInstant(departure.endsAt)
    val starts = parseInstant(departure.startsAt)
    val expires = parseInstant(expiresAt)
    val withdrawBy = parseInstant(withdrawUntil)
    val over = ends != null && ends <= now
    val group =
        when {
            status == GuideAssignmentDto.PENDING && !departure.calledOff && !over -> AssignmentGroup.Pending
            status == GuideAssignmentDto.ACCEPTED && !departure.calledOff && !over -> AssignmentGroup.Upcoming
            else -> AssignmentGroup.Past
        }
    val accepted = status == GuideAssignmentDto.ACCEPTED && !departure.calledOff
    return AssignmentRow(
        assignment = this,
        group = group,
        lapsed = group == AssignmentGroup.Pending && expires != null && expires <= now,
        canWithdraw = group == AssignmentGroup.Upcoming && withdrawBy != null && now < withdrawBy && (starts == null || now < starts),
        canOpen = accepted,
    )
}

/**
 * Guide mode's Assignments (MG-M2): requests to answer (accept or decline), the accepted dates to come (open one, or
 * withdraw while there is time), and what is over. One `listGuideAssignments` read, grouped on the phone by status and
 * the server's times. A pending request past its `expiresAt` is greyed out at once, without waiting for the server's
 * sweep (MG-B2 open point): the page wakes when the next one lapses.
 */
internal class GuideAssignmentsViewModel(
    focusId: String?,
    private val repository: GuideWorkRepository,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GuideAssignmentsUiState(now = clock.now(), focusId = focusId))
    val uiState: StateFlow<GuideAssignmentsUiState> = _uiState.asStateFlow()

    private var lapseWatch: Job? = null

    init {
        viewModelScope.launch {
            repository.signedOut.collect { out ->
                // Signed out: forget what was shown (hosts' phones, trips) and leave the page.
                if (out) _uiState.update { GuideAssignmentsUiState(loading = false, now = it.now, signedOut = true) }
            }
        }
        load()
    }

    /** First read, "Try again", a return to the page, and after every answer. */
    fun load() {
        if (_uiState.value.signedOut) return
        _uiState.update { it.copy(loading = it.assignments.isEmpty() && !it.suspended, loadError = null, now = clock.now()) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = repository.assignments()
            if (signIn != repository.currentSignIn) return@launch
            when (result) {
                is AppResult.Success -> {
                    _uiState.update { it.copy(loading = false, suspended = false, assignments = result.data, now = clock.now()) }
                    watchLapses()
                }
                is AppResult.Failure ->
                    _uiState.update {
                        when {
                            result.error.guideRefusal() == GuideRefusal.Suspended -> it.copy(loading = false, suspended = true)
                            // A failed re-read keeps the list on screen.
                            it.assignments.isNotEmpty() -> it.copy(loading = false, message = AssignmentMessage.Failed(result.error))
                            else -> it.copy(loading = false, loadError = result.error)
                        }
                    }
            }
        }
    }

    fun accept(id: String) = answer(id, AssignmentMessage.Accepted) { repository.accept(id) }

    /** Decline and withdraw are asked first: neither can be taken back. */
    fun askDecline(id: String) = _uiState.update { if (it.acting == null) it.copy(confirm = AssignmentConfirm.Decline(id)) else it }

    fun askWithdraw(id: String) = _uiState.update { if (it.acting == null) it.copy(confirm = AssignmentConfirm.Withdraw(id)) else it }

    fun dismissConfirm() = _uiState.update { it.copy(confirm = null) }

    /** The payout sheet closed, either way (its action opens the payout page). */
    fun dismissPayoutNeeded() = _uiState.update { it.copy(payoutNeeded = null) }

    fun confirm() {
        val confirm = _uiState.value.confirm ?: return
        _uiState.update { it.copy(confirm = null) }
        when (confirm) {
            is AssignmentConfirm.Decline -> answer(confirm.id, AssignmentMessage.Declined) { repository.decline(confirm.id) }
            is AssignmentConfirm.Withdraw -> answer(confirm.id, AssignmentMessage.Withdrawn) { repository.withdraw(confirm.id) }
        }
    }

    fun messageShown() = _uiState.update { it.copy(message = null) }

    /** The push's assignment was shown: a later reload does not scroll back to it. */
    fun focusShown() = _uiState.update { it.copy(focusId = null) }

    private fun answer(
        id: String,
        success: AssignmentMessage,
        call: suspend () -> AppResult<GuideAssignmentDto>,
    ) {
        val state = _uiState.value
        if (state.acting != null || state.signedOut) return
        _uiState.update { it.copy(acting = id) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = call()
            if (signIn != repository.currentSignIn) return@launch
            when (result) {
                is AppResult.Success ->
                    _uiState.update { s ->
                        s.copy(
                            acting = null,
                            message = success,
                            assignments = s.assignments.map { if (it.id == result.data.id) result.data else it },
                            now = clock.now(),
                        )
                    }
                is AppResult.Failure -> {
                    val error = result.error
                    if (error.guideRefusal() == GuideRefusal.Suspended) {
                        _uiState.update { it.copy(acting = null, suspended = true) }
                        return@launch
                    }
                    if (error is AppError.Api && error.reason == ApiErrorReasons.GUIDE_PAYOUT_DETAILS_MISSING) {
                        // Nothing changed on the request: no reload, only the way to the payout page.
                        _uiState.update { it.copy(acting = null, payoutNeeded = id) }
                        return@launch
                    }
                    _uiState.update { it.copy(acting = null, message = error.toMessage()) }
                    // The list is stale whenever the server refused for the assignment's state: read it again.
                    if (error is AppError.Api && (error.code == ApiErrorCodes.CONFLICT || error.code == ApiErrorCodes.DEPARTURE_NOT_OPEN)) {
                        load()
                        return@launch
                    }
                    if (error is AppError.Api && error.code == ApiErrorCodes.NOT_FOUND) load()
                }
            }
        }
    }

    /** Wakes the page when the next pending request lapses, so it greys out on time. */
    private fun watchLapses() {
        lapseWatch?.cancel()
        val now = clock.now()
        val next =
            _uiState.value.assignments
                .asSequence()
                .filter { it.status == GuideAssignmentDto.PENDING }
                .mapNotNull { parseInstant(it.expiresAt) }
                .filter { it > now }
                .minOrNull() ?: return
        lapseWatch =
            viewModelScope.launch {
                delay(next - now)
                _uiState.update { it.copy(now = clock.now()) }
                watchLapses()
            }
    }

    private fun AppError.toMessage(): AssignmentMessage {
        val api = this as? AppError.Api ?: return AssignmentMessage.Failed(this)
        return when {
            api.code == ApiErrorCodes.DEPARTURE_NOT_OPEN -> AssignmentMessage.DepartureClosed
            api.reason == ApiErrorReasons.GUIDE_NOT_AVAILABLE -> AssignmentMessage.NotAvailable
            api.reason == ApiErrorReasons.ASSIGNMENT_EXPIRED -> AssignmentMessage.Expired
            api.reason == ApiErrorReasons.ASSIGNMENT_CLOSED -> AssignmentMessage.Closed
            api.reason == ApiErrorReasons.WITHDRAW_TOO_LATE -> AssignmentMessage.TooLate
            // NOT_FOUND: not the guide's (any more); the reload shows what is.
            api.code == ApiErrorCodes.NOT_FOUND -> AssignmentMessage.Closed
            else -> AssignmentMessage.Failed(this)
        }
    }
}
