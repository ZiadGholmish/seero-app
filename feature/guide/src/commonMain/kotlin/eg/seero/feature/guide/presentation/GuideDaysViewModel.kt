package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.guide.data.GuideNotice
import eg.seero.feature.guide.data.GuideRepository
import eg.seero.feature.guide.model.GuideLimits
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

internal data class GuideDaysUiState(
    /** Today in Cairo: the first day that can be marked (the contract's calendar is Cairo's). */
    val today: LocalDate,
    /** The last day that can be marked (today + 365, openapi `setMyGuideUnavailableDays`). */
    val lastDay: LocalDate,
    /** The first day of the month on screen. */
    val month: LocalDate,
    val selected: Set<LocalDate> = emptySet(),
    /** The profile was not in memory (the process was recreated): it is read first. */
    val loading: Boolean = false,
    val loadError: AppError? = null,
    val saving: Boolean = false,
    val problem: GuideFormProblem? = null,
    val done: Boolean = false,
) {
    val canGoBack: Boolean get() = month > today.firstOfMonth()
    val canGoForward: Boolean get() = month < lastDay.firstOfMonth()

    fun isSelectable(day: LocalDate): Boolean = day in today..lastDay
}

internal fun LocalDate.firstOfMonth(): LocalDate = LocalDate(year, month, 1)

/**
 * The days the guide can't work (MG-M1, PLAN MG Q5): a month calendar from today (Cairo) to a year ahead, a tap marks
 * or clears a day, Save sends the whole list (`setMyGuideUnavailableDays`). Hosts cannot assign the guide on those days.
 */
internal class GuideDaysViewModel(
    private val repository: GuideRepository,
    private val clock: Clock = Clock.System,
) : ViewModel() {
    private val today = clock.todayIn(CAIRO)
    private var initial: Set<LocalDate> = emptySet()

    private val _uiState =
        MutableStateFlow(
            GuideDaysUiState(
                today = today,
                lastDay = today.plus(DatePeriod(days = GuideLimits.DAYS_AHEAD)),
                month = today.firstOfMonth(),
            ),
        )
    val uiState: StateFlow<GuideDaysUiState> = _uiState.asStateFlow()

    init {
        val profile = repository.current
        if (profile != null) start(profile.unavailableDays) else load()
    }

    /** Reads the profile when it was not in memory; also "Try again". */
    fun load() {
        _uiState.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            val result = repository.load()
            val days = (result as? AppResult.Success)?.data?.unavailableDays
            when {
                days != null -> start(days)
                result is AppResult.Failure -> _uiState.update { it.copy(loading = false, loadError = result.error) }
                // No profile any more: nothing to mark days on.
                else -> _uiState.update { it.copy(loading = false, done = true) }
            }
        }
    }

    // Days already past are dropped (the server drops them too), so they never count as a change.
    private fun start(days: List<LocalDate>) {
        initial = days.filter { it >= today }.toSet()
        _uiState.update { it.copy(loading = false, selected = initial) }
    }

    fun toggle(day: LocalDate) =
        _uiState.update {
            if (!it.isSelectable(day) || it.saving) return@update it
            it.copy(selected = if (day in it.selected) it.selected - day else it.selected + day, problem = null)
        }

    fun clear() = _uiState.update { if (it.saving) it else it.copy(selected = emptySet(), problem = null) }

    fun previousMonth() = _uiState.update { if (it.canGoBack) it.copy(month = it.month.plus(DatePeriod(months = -1))) else it }

    fun nextMonth() = _uiState.update { if (it.canGoForward) it.copy(month = it.month.plus(DatePeriod(months = 1))) else it }

    fun save() {
        val state = _uiState.value
        if (state.saving || state.done || state.loading) return
        if (state.selected == initial) {
            _uiState.update { it.copy(done = true) }
            return
        }
        _uiState.update { it.copy(saving = true, problem = null) }
        // Today again, not the one the page opened with: left open past Cairo's midnight, the page would send yesterday,
        // which the server refuses (review #5).
        val today = clock.todayIn(CAIRO)
        val days = state.selected.filter { it >= today }.sorted()
        viewModelScope.launch {
            when (val result = repository.setUnavailableDays(days)) {
                is AppResult.Success -> {
                    repository.setNotice(GuideNotice.DaysSaved)
                    _uiState.update { it.copy(saving = false, done = true) }
                }
                is AppResult.Failure -> {
                    val error = result.error
                    val problem = if (error.isGuideSuspended) GuideFormProblem.Suspended else GuideFormProblem.Failed(error)
                    _uiState.update { it.copy(saving = false, problem = problem) }
                }
            }
        }
    }

    /** The error sheet was closed (ERR-M1). */
    fun dismissProblem() = _uiState.update { it.copy(problem = null) }

    private companion object {
        val CAIRO = TimeZone.of("Africa/Cairo")
    }
}
