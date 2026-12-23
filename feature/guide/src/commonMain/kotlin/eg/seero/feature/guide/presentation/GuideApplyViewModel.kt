package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.phone.PhoneNumbers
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
import eg.seero.feature.guide.model.GuideIdCheckDto
import eg.seero.feature.guide.model.GuideIdCheckStatus
import eg.seero.feature.guide.model.SeeroGuideStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A field of the application, by its path in the request (openapi `GuideApplicationRequest`), in the form's order. */
internal enum class ApplyField(
    val path: String,
) {
    Years("experienceYears"),
    Experience("experience"),
    Regions("regions"),
    Holder("payout.holderName"),
    Details("payout.details"),
    ;

    companion object {
        /**
         * The field a refusal's `violations[].field` is about: `regions[2]` is the places, `payout.method` and a bare
         * `payout` the details (the method chooses what they must look like).
         */
        fun of(path: String): ApplyField? =
            when {
                path.startsWith(Regions.path) -> Regions
                path == Holder.path -> Holder
                path.startsWith(PAYOUT_PATH) -> Details
                else -> entries.firstOrNull { it.path == path }
            }

        private const val PAYOUT_PATH = "payout"
    }
}

/** Why a send was refused; shown in the error sheet (ERR-M1) until the guide closes it. */
internal sealed interface ApplyProblem {
    /** CONFLICT `GUIDE_APPLICATION_APPROVED`: staff approved it meanwhile; the page now shows that. */
    data object ApprovedMeanwhile : ApplyProblem

    /** Fields to fix: found by the form on Send, or refused by the server (VALIDATION_FAILED). In the form's order. */
    data class Invalid(
        val fields: List<ApplyField>,
    ) : ApplyProblem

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
    /**
     * Fields the server refused (ERR-M1), marked until the guide changes them. The server names a field only for a
     * broken shape; a payout value it refuses comes with no `violations`, and is taken to be the payout details: the
     * form checks every other field by the server's own bounds, so those are the one value it can still refuse.
     */
    val refused: Set<ApplyField> = emptySet(),
    /** Sent: the page closes and the guide page says so. */
    val done: Boolean = false,
    val signedOut: Boolean = false,
    /**
     * MGV-M1: the ID check, read with an application staff have not approved (an approved guide is not asked: guides
     * approved before MGV-B2 read NOT_SUBMITTED). Null before it is read, when the read failed, or once approved.
     */
    val idCheck: GuideIdCheckDto? = null,
    /** Set with [done]: the ID photos are still to send (none yet, or refused), so the ID page opens next. */
    val idCheckNext: Boolean = false,
) {
    val status: String? get() = application?.status

    /** Approved: nothing to send any more, only the payout details change (their own page). */
    val approved: Boolean get() = status == SeeroGuideStatus.APPROVED

    val yearsValue: Int? get() = years.trim().toIntOrNull()?.takeIf { it in 0..ApplicationLimits.MAX_YEARS }
    val experienceLength: Int get() = experience.trim().length

    val yearsInvalid: Boolean get() = (checked && yearsValue == null) || ApplyField.Years in refused
    val experienceInvalid: Boolean
        get() =
            (checked && experienceLength == 0) ||
                experienceLength > ApplicationLimits.MAX_EXPERIENCE ||
                ApplyField.Experience in refused
    val regionsInvalid: Boolean
        get() = (checked && (regions.isEmpty() || regions.size > ApplicationLimits.MAX_REGIONS)) || ApplyField.Regions in refused
    val holderInvalid: Boolean get() = (checked && payout.holderInvalid) || ApplyField.Holder in refused
    val detailsInvalid: Boolean get() = (checked && payout.detailsInvalid) || ApplyField.Details in refused

    /** The fields marked now, in the form's order: what the error sheet names. */
    val invalidFields: List<ApplyField>
        get() =
            listOfNotNull(
                ApplyField.Years.takeIf { yearsInvalid },
                ApplyField.Experience.takeIf { experienceInvalid },
                ApplyField.Regions.takeIf { regionsInvalid },
                ApplyField.Holder.takeIf { holderInvalid },
                ApplyField.Details.takeIf { detailsInvalid },
            )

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
                is AppResult.Success -> {
                    _uiState.update { it.loaded(result.data) }
                    loadIdCheck()
                }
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

    /**
     * MGV-M1: the ID check of an application not approved yet. Also on every return to the page (back from the ID page).
     * A failed read keeps what was shown: the card is a hint, the ID page reads its own.
     */
    fun loadIdCheck() {
        val state = _uiState.value
        if (state.approved) {
            _uiState.update { it.copy(idCheck = null) }
            return
        }
        if (state.signedOut || state.loading || state.application == null) return
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = repository.idCheck()
            if (signIn != repository.currentSignIn) return@launch
            if (result is AppResult.Success) _uiState.update { if (it.approved) it else it.copy(idCheck = result.data) }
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
        edit(ApplyField.Years) {
            copy(
                years =
                    PhoneNumbers
                        .westernDigits(value)
                        .filter { it in '0'..'9' }
                        .take(YEARS_DIGITS),
            )
        }

    fun setExperience(value: String) = edit(ApplyField.Experience) { copy(experience = value) }

    fun setRegionDraft(value: String) = edit { copy(regionDraft = value.take(ApplicationLimits.MAX_REGION)) }

    /** Adds the typed place; the same place in any case is not added twice (the server drops such duplicates too). */
    fun addRegion() =
        edit(ApplyField.Regions) {
            val region = regionDraft.trim()
            when {
                !canAddRegion -> this
                regions.any { it.equals(region, ignoreCase = true) } -> copy(regionDraft = "")
                else -> copy(regions = regions + region, regionDraft = "")
            }
        }

    fun removeRegion(region: String) = edit(ApplyField.Regions) { copy(regions = regions - region) }

    fun setMethod(method: String) = edit(ApplyField.Details) { copy(payout = payout.copy(method = method, details = "")) }

    fun setHolder(value: String) = edit(ApplyField.Holder) { copy(payout = payout.copy(holder = value)) }

    fun setDetails(value: String) = edit(ApplyField.Details) { copy(payout = payout.copy(details = value)) }

    fun submit() {
        val before = _uiState.value
        if (!before.canSubmit) return
        // A place typed but not added counts: "Send" should not lose it.
        if (before.regionDraft.isNotBlank()) addRegion()
        _uiState.update { it.copy(checked = true, problem = null) }
        val state = _uiState.value
        val years = state.yearsValue
        if (!state.valid || years == null) {
            // Named in the sheet too: the field may be out of view under the keyboard or the sticky Send.
            _uiState.update { it.copy(problem = ApplyProblem.Invalid(it.invalidFields)) }
            return
        }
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
                        // MGV-M1: staff approve only after checking the ID, so a first application (no check read yet)
                        // or one whose photos are still due goes on to the ID page.
                        val idStatus = it.idCheck?.status ?: GuideIdCheckStatus.NOT_SUBMITTED
                        it.copy(
                            saving = false,
                            done = true,
                            idCheckNext =
                                result.data.status != SeeroGuideStatus.APPROVED && idStatus in ID_PHOTOS_DUE,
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
            api?.code == ApiErrorCodes.VALIDATION_FAILED && fieldsOf(api) != null -> {
                // Branch on the code; the server's message is never read. No field named: the payout details (see refused).
                val fields = checkNotNull(fieldsOf(api))
                _uiState.update {
                    val refused = it.refused + fields
                    it.copy(
                        saving = false,
                        refused = refused,
                        problem =
                            ApplyProblem.Invalid(
                                ApplyField.entries.filter { f ->
                                    f in refused
                                },
                            ),
                    )
                }
            }
            else -> _uiState.update { it.copy(saving = false, problem = ApplyProblem.Failed(error)) }
        }
    }

    /**
     * The form's fields a VALIDATION_FAILED is about: those its `violations` name, or with none the payout details (see
     * [GuideApplyUiState.refused]). Null when it names only paths the form has no field for, or names none but has a
     * `reason` (the server's mapping of an unexpected 4xx or a too-large body, not a payout rule): then it is shown as
     * it is.
     */
    private fun fieldsOf(api: AppError.Api): List<ApplyField>? =
        if (api.violatedFields.isEmpty()) {
            if (api.reason == null) listOf(ApplyField.Details) else null
        } else {
            api.violatedFields
                .mapNotNull(ApplyField::of)
                .distinct()
                .ifEmpty { null }
        }

    /** The error sheet was closed (OK, a swipe, Back). */
    fun dismissProblem() = _uiState.update { it.copy(problem = null) }

    /** An edit to [field] takes back the server's refusal of it: the value is not the one refused any more. */
    private fun edit(
        field: ApplyField? = null,
        change: GuideApplyUiState.() -> GuideApplyUiState,
    ) = _uiState.update {
        if (it.saving || it.done) it else it.change().copy(problem = null, refused = it.refused - setOfNotNull(field))
    }

    private companion object {
        /** 0–60: two digits are enough. */
        const val YEARS_DIGITS = 2

        /** The ID check states that still wait for the guide's photos. */
        val ID_PHOTOS_DUE = setOf(GuideIdCheckStatus.NOT_SUBMITTED, GuideIdCheckStatus.REJECTED)
    }
}
