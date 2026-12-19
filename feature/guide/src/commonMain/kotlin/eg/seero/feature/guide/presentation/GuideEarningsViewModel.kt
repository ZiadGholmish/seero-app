package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.feature.guide.data.SeeroGuideRepository
import eg.seero.feature.guide.model.GuideEarningsDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class GuideEarningsUiState(
    val loading: Boolean = true,
    val loadError: AppError? = null,
    val earnings: GuideEarningsDto? = null,
    /** A re-read failed: the last answer stays, with a word that it could not be refreshed. */
    val refreshFailed: AppError? = null,
    val signedOut: Boolean = false,
)

/**
 * The guide's earnings (MGP-M1, `getMyGuideEarnings`): what Seero charged for them, paid them and still owes, the fees
 * one by one and the payouts. All the server's figures, formatted only (rule 6). Open to a suspended guide (it is their
 * money), so a FORBIDDEN here is an error like any other, not the suspended page.
 */
internal class GuideEarningsViewModel(
    private val repository: SeeroGuideRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GuideEarningsUiState())
    val uiState: StateFlow<GuideEarningsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.signedOut.collect { out ->
                if (out) _uiState.update { GuideEarningsUiState(loading = false, signedOut = true) }
            }
        }
        load()
    }

    fun load() {
        if (_uiState.value.signedOut) return
        _uiState.update { it.copy(loading = it.earnings == null, loadError = null, refreshFailed = null) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = repository.earnings()
            if (signIn != repository.currentSignIn) return@launch
            when (result) {
                is AppResult.Success -> _uiState.update { it.copy(loading = false, earnings = result.data) }
                is AppResult.Failure ->
                    _uiState.update {
                        if (it.earnings != null) {
                            it.copy(loading = false, refreshFailed = result.error)
                        } else {
                            it.copy(loading = false, loadError = result.error)
                        }
                    }
            }
        }
    }
}
