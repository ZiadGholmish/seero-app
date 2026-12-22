package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.phone.MobileProblem
import eg.seero.core.common.phone.PhoneNumbers
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.feature.guide.data.GuideNotice
import eg.seero.feature.guide.data.GuideRepository
import eg.seero.feature.guide.model.CreateGuideProfileRequest
import eg.seero.feature.guide.model.GuideLimits
import eg.seero.feature.guide.model.GuideProfileDto
import eg.seero.feature.guide.model.UpdateGuideProfileRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Why a save was refused, beyond a field the form itself checks. */
internal sealed interface GuideFormProblem {
    /** FORBIDDEN on create: a host's sign-in or a staff account, which are never guides. */
    data object NotAllowed : GuideFormProblem

    /** FORBIDDEN, `GUIDE_SUSPENDED`, on edit. */
    data object Suspended : GuideFormProblem

    data class Failed(
        val error: AppError,
    ) : GuideFormProblem
}

internal data class GuideFormUiState(
    /** The profile is read first when it was not in memory (the process was recreated on this page). */
    val loading: Boolean = false,
    val loadError: AppError? = null,
    /** Editing the profile the account has; creating one otherwise. */
    val editing: Boolean = false,
    val name: String = "",
    /** As typed; normalised only to check and to send. */
    val phone: String = "",
    val city: String = "",
    /** ISO 639-1 codes in the order the guide picked them (the contract keeps that order). */
    val languages: List<String> = emptyList(),
    val bio: String = "",
    /** Off until the first Save; then every edit re-checks ("on Save, then live", as Edit personal info). */
    val checked: Boolean = false,
    val saving: Boolean = false,
    val problem: GuideFormProblem? = null,
    /** Saved (or nothing to save): the page closes. */
    val done: Boolean = false,
) {
    // The server trims and counts UTF-16 units (`String.length`, MG-B1's GuideDetails), so the form counts the same.
    val nameInvalid: Boolean get() = checked && name.trim().length !in 1..GuideLimits.MAX_NAME
    val cityInvalid: Boolean get() = checked && city.trim().length !in 1..GuideLimits.MAX_CITY
    val languagesInvalid: Boolean get() = checked && languages.isEmpty()
    val phoneProblem: MobileProblem? get() = if (checked) PhoneNumbers.mobileProblem(PhoneNumbers.normalizeMobile(phone)) else null
    val digits: Int get() = PhoneNumbers.normalizeMobile(phone).length
    val bioLength: Int get() = bio.trim().length

    /** Shown at once, not only after Save: the counter already says it. */
    val bioTooLong: Boolean get() = bioLength > GuideLimits.MAX_BIO

    /** Save does nothing: a save is under way or done, or it is not known yet whether this is a create or an edit. */
    val busy: Boolean get() = saving || done || !ready

    /** The profile was read (or was in memory), so the form shows. */
    val ready: Boolean get() = !loading && loadError == null

    val valid: Boolean
        get() = !nameInvalid && !cityInvalid && !languagesInvalid && phoneProblem == null && !bioTooLong
}

/**
 * The guide profile's form (MG-M1, PLAN MG Q1): name, WhatsApp number, city, languages and a short bio; no national id.
 * Creates the profile when the account has none (`createMyGuideProfile`), edits it otherwise (`updateMyGuideProfile`,
 * only the fields that changed). The photo is set on the guide page, after the profile exists (the contract's order).
 */
internal class GuideFormViewModel(
    private val repository: GuideRepository,
) : ViewModel() {
    private var existing: GuideProfileDto? = repository.current

    private val _uiState = MutableStateFlow(existing?.let(::editing) ?: GuideFormUiState(name = repository.accountName.orEmpty()))
    val uiState: StateFlow<GuideFormUiState> = _uiState.asStateFlow()

    init {
        // After the process was recreated here, "no profile in memory" does not mean "no profile": read it first, so an
        // edit is never sent as a create (which would meet CONFLICT and drop what was typed).
        if (!repository.known) load()
        if (existing == null) prefillPhone()
    }

    /**
     * GAP-M2: a new profile's WhatsApp number starts from the account's phone (Profile → Personal info), as its name starts
     * from the account's name. Only into an empty field of a new profile, so neither a number typed meanwhile nor a
     * profile read meanwhile is overwritten; a phone that is not an Egyptian mobile (an older account's) is left out
     * rather than shown with an error the guide did not cause.
     */
    private fun prefillPhone() {
        viewModelScope.launch {
            val phone = repository.accountPhone()?.let(PhoneNumbers::normalizeMobile) ?: return@launch
            if (PhoneNumbers.mobileProblem(phone) != null) return@launch
            _uiState.update { if (it.editing || it.phone.isNotBlank()) it else it.copy(phone = phone) }
        }
    }

    /** Reads the profile; also "Try again". */
    fun load() {
        _uiState.update { it.copy(loading = true, loadError = null) }
        viewModelScope.launch {
            when (val result = repository.load()) {
                is AppResult.Success -> {
                    existing = result.data
                    _uiState.update { state -> result.data?.let(::editing) ?: state.copy(loading = false) }
                }
                is AppResult.Failure -> _uiState.update { it.copy(loading = false, loadError = result.error) }
            }
        }
    }

    private fun editing(profile: GuideProfileDto) =
        GuideFormUiState(
            editing = true,
            name = profile.name,
            // Stored as an Egyptian mobile; shown, and checked, in its national form.
            phone = PhoneNumbers.normalizeMobile(profile.phone),
            city = profile.city,
            languages = profile.languages,
            bio = profile.bio.orEmpty(),
        )

    fun setName(name: String) = _uiState.update { it.copy(name = name, problem = null) }

    fun setPhone(phone: String) = _uiState.update { it.copy(phone = phone, problem = null) }

    fun setCity(city: String) = _uiState.update { it.copy(city = city, problem = null) }

    fun setBio(bio: String) = _uiState.update { it.copy(bio = bio, problem = null) }

    /** Adds [code] at the end, or takes it out. */
    fun toggleLanguage(code: String) =
        _uiState.update {
            val languages =
                when {
                    code in it.languages -> it.languages - code
                    it.languages.size >= GuideLimits.MAX_LANGUAGES -> it.languages
                    else -> it.languages + code
                }
            it.copy(languages = languages, problem = null)
        }

    fun save() {
        val state = _uiState.value
        if (state.busy) return
        val checked = state.copy(checked = true)
        _uiState.value = checked
        if (!checked.valid) return
        val before = existing
        if (before == null) create(checked) else update(before, checked)
    }

    private fun create(state: GuideFormUiState) {
        val request =
            CreateGuideProfileRequest(
                name = state.name.trim(),
                phone = PhoneNumbers.normalizeMobile(state.phone),
                city = state.city.trim(),
                languages = state.languages,
                bio = state.bio.trim().ifEmpty { null },
            )
        send(GuideNotice.Created) { repository.create(request) }
    }

    private fun update(
        before: GuideProfileDto,
        state: GuideFormUiState,
    ) {
        val name = state.name.trim()
        val phone = PhoneNumbers.normalizeMobile(state.phone)
        val city = state.city.trim()
        val bio = state.bio.trim()
        val request =
            UpdateGuideProfileRequest(
                name = name.takeIf { it != before.name },
                phone = phone.takeIf { it != PhoneNumbers.normalizeMobile(before.phone) },
                city = city.takeIf { it != before.city },
                languages = state.languages.takeIf { it != before.languages },
                // Empty removes it (openapi `updateMyGuideProfile`).
                bio = bio.takeIf { it != before.bio.orEmpty() },
            )
        if (request == UpdateGuideProfileRequest()) {
            _uiState.update { it.copy(done = true) }
            return
        }
        send(GuideNotice.Saved) { repository.update(request) }
    }

    private fun send(
        notice: GuideNotice,
        call: suspend () -> AppResult<GuideProfileDto>,
    ) {
        _uiState.update { it.copy(saving = true, problem = null) }
        viewModelScope.launch {
            when (val result = call()) {
                is AppResult.Success -> {
                    repository.setNotice(notice)
                    _uiState.update { it.copy(saving = false, done = true) }
                }
                is AppResult.Failure -> _uiState.update { it.copy(saving = false, problem = result.error.toProblem()) }
            }
        }
    }

    /** The error sheet was closed (ERR-M1). */
    fun dismissProblem() = _uiState.update { it.copy(problem = null) }

    private fun AppError.toProblem(): GuideFormProblem =
        when {
            isGuideSuspended -> GuideFormProblem.Suspended
            this is AppError.Api && code == ApiErrorCodes.FORBIDDEN -> GuideFormProblem.NotAllowed
            else -> GuideFormProblem.Failed(this)
        }
}
