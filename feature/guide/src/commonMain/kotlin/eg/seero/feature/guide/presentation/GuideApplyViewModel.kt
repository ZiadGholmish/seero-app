package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.guide.data.GuideNotice
import eg.seero.feature.guide.data.GuideRepository
import eg.seero.feature.guide.data.SeeroGuideRepository
import eg.seero.feature.guide.model.ApplicationLimits
import eg.seero.feature.guide.model.GuideApplicationDto
import eg.seero.feature.guide.model.GuideApplicationRequest
import eg.seero.feature.guide.model.SeeroGuideStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why a send was refused, beyond a field the form itself checks. */
internal sealed interface ApplyProblem {
    /** CONFLICT `GUIDE_APPLICATION_APPROVED`: staff approved it meanwhile; the page now shows that. */
    data object ApprovedMeanwhile : ApplyProblem

    data class Failed(
        val error: AppError,
    ) : ApplyProblem
}

internal data class GuideApplyUiState(
    val loading: Boolean = true,
    val loadError: AppError? = null,
    val suspended: Boolean = false,
    /** Null once loaded: the guide never applied. */
    val application: GuideApplicationDto? = null,
    /** The profile's languages, which are the application's (read only here). */
    val languages: List<String> = emptyList(),
    val years: String = "",
    val experience: String = "",
    val regions: List<String> = emptyList(),
    /** A place typed but not added yet: Send adds it. */
    val regionDraft: String = "",
    val payout: PayoutForm = PayoutForm(),
    /** Off until the first Send; then every edit re-checks. */
    val checked: Boolean = false,
    val saving: Boolean = false,
    val problem: ApplyProblem? = null,
    /** Sent: the page closes and the guide page says so. */
    val done: Boolean = false,
    val signedOut: Boolean = false,
) {
    val status: String? get() = application?.status

    /** Approved: nothing to send any more, only the payout details change (their own page). */
    val approved: Boolean get() = status == SeeroGuideStatus.APPROVED

    val yearsValue: Int? get() = years.trim().toIntOrNull()?.takeIf { it in 0..ApplicationLimits.MAX_YEARS }
    val experienceLength: Int get() = experience.trim().length

    val yearsInvalid: Boolean get() = checked && yearsValue == null
    val experienceInvalid: Boolean get() = (checked && experienceLength == 0) || experienceLength > ApplicationLimits.MAX_EXPERIENCE
    val regionsInvalid: Boolean
        get() = checked && (regions.isEmpty() || regions.size > ApplicationLimits.MAX_REGIONS)
    val holderInvalid: Boolean get() = checked && payout.holderInvalid
    val detailsInvalid: Boolean get() = checked && payout.detailsInvalid

    /** Not while a send is out or done, before the application was read, once approved, or signed out. */
    val canSubmit: Boolean get() = !saving && !done && !loading && !approved && !signedOut

    val canAddRegion: Boolean
        get() = regionDraft.trim().length in 1..ApplicationLimits.MAX_REGION && regions.size < ApplicationLimits.MAX_REGIONS

    val valid: Boolean
        get() = !yearsInvalid && !experienceInvalid && !regionsInvalid && !holderInvalid && !detailsInvalid
}

/**
 * Apply to be a Seero guide (MGP-M1, `submitMyGuideApplication`): years and words about the work, where the guide works,
 * and where Seero pays them. The languages are the profile's. Applies, changes an application staff have not decided,
 * or applies again after a rejection; once approved the page only says so (the payout details have their own page).
 * The contract needs the payout details with every send, so the guide types them again each time (shown masked).
 */
internal class GuideApplyViewModel(
    private val repository: SeeroGuideRepository,
    private val profiles: GuideRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GuideApplyUiState())
    val uiState: StateFlow<GuideApplyUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.signedOut.collect { out ->
                // Signed out: the payout details typed so far go with the rest.
                if (out) _uiState.update { GuideApplyUiState(loading = false, signedOut = true) }
            }
        }
        load()
    }

    fun load() {
        if (_uiState.value.signedOut) return
        _uiState.update { it.copy(loading = true, loadError = null) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            // The languages come from the profile; read it when the process was recreated on this page.
            if (!profiles.known) profiles.load()
            val result = repository.application()
            if (signIn != repository.currentSignIn) return@launch
            when (result) {
                is AppResult.Success -> _uiState.update { it.loaded(result.data) }
                is AppResult.Failure ->
                    _uiState.update {
                        if (result.error.isGuideSuspended) {
                            it.copy(loading = false, suspended = true)
                        } else {
                            it.copy(loading = false, loadError = result.error)
                        }
                    }
            }
        }
    }

    /** The form starts from the application as sent (the payout's method and name; never its details, which come masked). */
    private fun GuideApplyUiState.loaded(application: GuideApplicationDto?) =
        copy(
            loading = false,
            suspended = false,
            application = application,
            languages = profiles.current?.languages.orEmpty(),
            years = application?.experienceYears?.toString() ?: years,
            experience = application?.experience ?: experience,
            regions = application?.regions ?: regions,
            payout =
                application?.payout?.let { PayoutForm(method = it.method, holder = it.holderName) }
                    ?: payout,
        )

    /** Arabic-Indic digits from an Arabic keyboard read as Western ones (the app shows Western digits only). */
    fun setYears(value: String) =
        edit {
            copy(
                years =
                    value
                        .map(::westernDigit)
                        .filter { it in '0'..'9' }
                        .joinToString("")
                        .take(YEARS_DIGITS),
            )
        }

    fun setExperience(value: String) = edit { copy(experience = value) }

    fun setRegionDraft(value: String) = edit { copy(regionDraft = value.take(ApplicationLimits.MAX_REGION)) }

    /** Adds the typed place; the same place in any case is not added twice (the server drops such duplicates too). */
    fun addRegion() =
        edit {
            val region = regionDraft.trim()
            when {
                !canAddRegion -> this
                regions.any { it.equals(region, ignoreCase = true) } -> copy(regionDraft = "")
                else -> copy(regions = regions + region, regionDraft = "")
            }
        }

    fun removeRegion(region: String) = edit { copy(regions = regions - region) }

    fun setMethod(method: String) = edit { copy(payout = payout.copy(method = method, details = "")) }

    fun setHolder(value: String) = edit { copy(payout = payout.copy(holder = value)) }

    fun setDetails(value: String) = edit { copy(payout = payout.copy(details = value)) }

    fun submit() {
        val before = _uiState.value
        if (!before.canSubmit) return
        // A place typed but not added counts: "Send" should not lose it.
        if (before.regionDraft.isNotBlank()) addRegion()
        _uiState.update { it.copy(checked = true, problem = null) }
        val state = _uiState.value
        val years = state.yearsValue
        if (!state.valid || years == null) return
        val request =
            GuideApplicationRequest(
                experienceYears = years,
                experience = state.experience.trim(),
                regions = state.regions,
                payout = state.payout.toRequest(),
            )
        _uiState.update { it.copy(saving = true) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = repository.submitApplication(request)
            if (signIn != repository.currentSignIn) return@launch
            when (result) {
                is AppResult.Success -> {
                    profiles.setNotice(GuideNotice.Applied)
                    // The details leave the screen's memory as soon as they are sent.
                    _uiState.update {
                        it.copy(
                            saving = false,
                            done = true,
                            application = result.data,
                            payout = it.payout.copy(details = ""),
                        )
                    }
                }
                is AppResult.Failure -> failed(result.error)
            }
        }
    }

    private fun failed(error: AppError) {
        val api = error as? AppError.Api
        when {
            error.isGuideSuspended -> _uiState.update { it.copy(saving = false, suspended = true) }
            api?.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.GUIDE_APPLICATION_APPROVED -> {
                _uiState.update { it.copy(saving = false, problem = ApplyProblem.ApprovedMeanwhile, payout = it.payout.copy(details = "")) }
                load()
            }
            else -> _uiState.update { it.copy(saving = false, problem = ApplyProblem.Failed(error)) }
        }
    }

    private fun edit(change: GuideApplyUiState.() -> GuideApplyUiState) =
        _uiState.update { if (it.saving || it.done) it else it.change().copy(problem = null) }

    private companion object {
        /** 0–60: two digits are enough. */
        const val YEARS_DIGITS = 2
    }
}

private fun westernDigit(c: Char): Char =
    when (c) {
        in '٠'..'٩' -> '0' + (c - '٠')
        in '۰'..'۹' -> '0' + (c - '۰')
        else -> c
    }
