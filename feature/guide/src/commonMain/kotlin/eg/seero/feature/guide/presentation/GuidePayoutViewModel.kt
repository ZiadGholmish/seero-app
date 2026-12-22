package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.feature.guide.data.SeeroGuideRepository
import eg.seero.feature.guide.model.GuidePayoutDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal data class GuidePayoutUiState(
    val loading: Boolean = true,
    val loadError: AppError? = null,
    val suspended: Boolean = false,
    /** Masked; null once loaded while the guide has given none. */
    val current: GuidePayoutDto? = null,
    /** The form shows: no details yet, or the guide tapped Change. */
    val editing: Boolean = false,
    val form: PayoutForm = PayoutForm(),
    /** Off until the first Save; then every edit re-checks. */
    val checked: Boolean = false,
    val saving: Boolean = false,
    val failure: AppError? = null,
    /** Fields to fix, shown in the error sheet (ERR-M1) until it is closed: found on Save, or refused by the server. */
    val invalid: List<PayoutField>? = null,
    /**
     * Fields the server refused, marked until changed. A refused value comes with no `violations` (a domain rule), and is
     * taken to be the details: the form checks the name by the server's own bound.
     */
    val refused: Set<PayoutField> = emptySet(),
    /** Saved: the page says so once, in its snackbar. */
    val saved: Boolean = false,
    val signedOut: Boolean = false,
) {
    val holderInvalid: Boolean get() = (checked && form.holderInvalid) || PayoutField.Holder in refused
    val detailsInvalid: Boolean get() = (checked && form.detailsInvalid) || PayoutField.Details in refused

    val invalidFields: List<PayoutField>
        get() = listOfNotNull(PayoutField.Holder.takeIf { holderInvalid }, PayoutField.Details.takeIf { detailsInvalid })
}

/**
 * Where Seero pays the guide (MGP-M1, `getMyGuidePayoutDetails` / `setMyGuidePayoutDetails`): any guide, applied or not,
 * needs them before accepting a request whose fee Seero pays (`GUIDE_PAYOUT_DETAILS_MISSING`). Shown masked only; the
 * full value typed here is sent and forgotten.
 */
internal class GuidePayoutViewModel(
    private val repository: SeeroGuideRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GuidePayoutUiState())
    val uiState: StateFlow<GuidePayoutUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.signedOut.collect { out ->
                if (out) _uiState.update { GuidePayoutUiState(loading = false, signedOut = true) }
            }
        }
        load()
    }

    fun load() {
        if (_uiState.value.signedOut) return
        _uiState.update { it.copy(loading = it.current == null && !it.editing, loadError = null) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = repository.payoutDetails()
            if (signIn != repository.currentSignIn) return@launch
            when (result) {
                is AppResult.Success ->
                    _uiState.update {
                        it.copy(
                            loading = false,
                            suspended = false,
                            current = result.data,
                            // Nothing to show yet: straight to the form.
                            editing = it.editing || result.data == null,
                        )
                    }
                is AppResult.Failure ->
                    _uiState.update {
                        when {
                            result.error.isGuideSuspended -> it.copy(loading = false, suspended = true)
                            it.current != null || it.editing -> it.copy(loading = false)
                            else -> it.copy(loading = false, loadError = result.error)
                        }
                    }
            }
        }
    }

    /** Change: the form starts from the method and name on file, never the details (they only come masked). */
    fun startEditing() =
        _uiState.update { s ->
            val current = s.current
            s.copy(
                editing = true,
                checked = false,
                failure = null,
                refused = emptySet(),
                form = current?.let { PayoutForm(method = it.method, holder = it.holderName) } ?: PayoutForm(),
            )
        }

    /** Cancel (only with details on file): back to the masked card, the typed value dropped. */
    fun cancelEditing() =
        _uiState.update {
            if (it.current != null &&
                !it.saving
            ) {
                it.copy(editing = false, form = PayoutForm(), failure = null, refused = emptySet())
            } else {
                it
            }
        }

    fun setMethod(method: String) = edit(PayoutField.Details) { copy(method = method, details = "") }

    fun setHolder(value: String) = edit(PayoutField.Holder) { copy(holder = value) }

    fun setDetails(value: String) = edit(PayoutField.Details) { copy(details = value) }

    fun save() {
        val before = _uiState.value
        if (before.saving || !before.editing || before.signedOut) return
        _uiState.update { it.copy(checked = true, failure = null, invalid = null) }
        val form = _uiState.value.form
        if (!form.valid) {
            _uiState.update { it.copy(invalid = it.invalidFields) }
            return
        }
        _uiState.update { it.copy(saving = true) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = repository.setPayoutDetails(form.toRequest())
            if (signIn != repository.currentSignIn) return@launch
            when (result) {
                is AppResult.Success ->
                    _uiState.update {
                        it.copy(saving = false, current = result.data, editing = false, form = PayoutForm(), checked = false, saved = true)
                    }
                is AppResult.Failure ->
                    _uiState.update {
                        val api = result.error as? AppError.Api
                        when {
                            result.error.isGuideSuspended -> it.copy(saving = false, suspended = true, form = PayoutForm())
                            // Branch on the code, never the message. No field named: the details (see refused).
                            api?.code == ApiErrorCodes.VALIDATION_FAILED && refusedFields(api) != null -> {
                                val refused = it.refused + checkNotNull(refusedFields(api))
                                it.copy(saving = false, refused = refused, invalid = PayoutField.entries.filter { f -> f in refused })
                            }
                            else -> it.copy(saving = false, failure = result.error)
                        }
                    }
            }
        }
    }

    /**
     * The fields a VALIDATION_FAILED is about: those its `violations` name, or with none (and no `reason`) the details.
     * Null when it names only paths the page has no field for, or carries a `reason` (an unexpected 4xx or a too-large
     * body, not a payout rule): then it is shown as it is. The application page decides the same way.
     */
    private fun refusedFields(api: AppError.Api): List<PayoutField>? =
        if (api.violatedFields.isEmpty()) {
            if (api.reason == null) listOf(PayoutField.Details) else null
        } else {
            api.violatedFields
                .mapNotNull(PayoutField::of)
                .distinct()
                .ifEmpty { null }
        }

    fun savedShown() = _uiState.update { it.copy(saved = false) }

    /** The error sheet was closed. */
    fun dismissProblem() = _uiState.update { it.copy(failure = null, invalid = null) }

    /** An edit to [field] takes back the server's refusal of it. */
    private fun edit(
        field: PayoutField,
        change: PayoutForm.() -> PayoutForm,
    ) = _uiState.update {
        if (it.saving) it else it.copy(form = it.form.change(), failure = null, invalid = null, refused = it.refused - field)
    }
}
