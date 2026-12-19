package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.guide.data.GuideNotice
import eg.seero.feature.guide.data.GuideRepository
import eg.seero.feature.guide.model.GuideProfileDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the guide page says once, in its snackbar. */
internal sealed interface GuideMessage {
    data object Created : GuideMessage

    data object Saved : GuideMessage

    data object DaysSaved : GuideMessage

    /** MGP-M1: the Seero guide application was sent. */
    data object Applied : GuideMessage

    data object Rotated : GuideMessage

    data object Copied : GuideMessage

    /** A picked photo could not be read on the phone, or the server could not read it or take its format. */
    data object PhotoUnreadable : GuideMessage

    /** Over the server's size limit (413). */
    data object PhotoTooBig : GuideMessage

    data class Failed(
        val error: AppError,
    ) : GuideMessage
}

internal data class GuideUiState(
    val loading: Boolean = true,
    /** The profile could not be read: nothing else to show. */
    val loadError: AppError? = null,
    /** Staff suspended the guide (FORBIDDEN, `GUIDE_SUSPENDED`): every guide route refuses until they lift it. */
    val suspended: Boolean = false,
    /** Null once loaded: the account has no guide profile yet, so the page offers to create one. */
    val profile: GuideProfileDto? = null,
    val photoBusy: Boolean = false,
    val rotating: Boolean = false,
    val message: GuideMessage? = null,
) {
    val hasProfile: Boolean get() = profile != null
}

/** True for the FORBIDDEN every guide route answers a suspended guide with (MG-B1). */
internal val AppError.isGuideSuspended: Boolean
    get() = this is AppError.Api && code == ApiErrorCodes.FORBIDDEN && reason == ApiErrorReasons.GUIDE_SUSPENDED

/**
 * Work as a trip guide (MG-M1): without a profile, what being a guide means and the way to create one; with one, the
 * photo, the invite code (copy, share, a new one), the profile's details and the days the guide can't work. A suspended
 * guide sees only that, and who to contact.
 */
internal class GuideViewModel(
    private val repository: GuideRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GuideUiState())
    val uiState: StateFlow<GuideUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            // The form and the calendar save into the repository; the page follows it, to null too (a sign-out), so an
            // account's profile never stays on screen past its sign-in (review #4b).
            repository.profile.collect { profile -> _uiState.update { it.copy(profile = profile) } }
        }
        viewModelScope.launch {
            repository.notice.collect { notice ->
                if (notice != null) {
                    _uiState.update { it.copy(message = notice.toMessage()) }
                    repository.setNotice(null)
                }
            }
        }
        load()
    }

    /** First read, "Try again", and every return to the page (a save elsewhere, staff suspending meanwhile). */
    fun load() {
        _uiState.update { it.copy(loading = it.profile == null && !it.suspended, loadError = null) }
        viewModelScope.launch {
            when (val result = repository.load()) {
                // The repository's sign-in-keyed copy, not the answer itself (MG-M1 review #9): an answer that lands after
                // a sign-out was not kept there, so it can't bring the last account's profile back.
                is AppResult.Success -> _uiState.update { it.copy(loading = false, suspended = false, profile = repository.current) }
                is AppResult.Failure -> failedToLoad(result.error)
            }
        }
    }

    private fun failedToLoad(error: AppError) =
        _uiState.update {
            when {
                error.isGuideSuspended -> it.copy(loading = false, suspended = true, loadError = null)
                // A failed re-read keeps the profile on screen; only a first read has nothing else to show.
                it.profile != null -> it.copy(loading = false)
                else -> it.copy(loading = false, loadError = error)
            }
        }

    /** The picker's JPEGs ([failed]: photos it could not read). One photo: the first. */
    fun photoPicked(
        jpegs: List<ByteArray>,
        failed: Int,
    ) {
        val jpeg = jpegs.firstOrNull()
        if (jpeg == null) {
            if (failed > 0) _uiState.update { it.copy(message = GuideMessage.PhotoUnreadable) }
            return
        }
        if (_uiState.value.photoBusy) return
        act({ copy(photoBusy = it) }, photo = true) { repository.setPhoto(jpeg) }
    }

    fun removePhoto() {
        if (_uiState.value.photoBusy) return
        act({ copy(photoBusy = it) }, photo = true) { repository.removePhoto() }
    }

    fun rotateInviteCode() {
        if (_uiState.value.rotating) return
        act({ copy(rotating = it) }, success = GuideMessage.Rotated) { repository.rotateInviteCode() }
    }

    /** The screen copied the code to the clipboard. */
    fun copied() = _uiState.update { it.copy(message = GuideMessage.Copied) }

    fun messageShown() = _uiState.update { it.copy(message = null) }

    /** Runs [call] with the [busy] flag up; a suspension turns the page into the suspended one. */
    private fun act(
        busy: GuideUiState.(Boolean) -> GuideUiState,
        success: GuideMessage? = null,
        photo: Boolean = false,
        call: suspend () -> AppResult<GuideProfileDto>,
    ) {
        _uiState.update { it.busy(true) }
        viewModelScope.launch {
            when (val result = call()) {
                is AppResult.Success -> _uiState.update { it.busy(false).copy(profile = repository.current, message = success) }
                is AppResult.Failure -> {
                    val error = result.error
                    _uiState.update {
                        if (error.isGuideSuspended) {
                            it.busy(false).copy(suspended = true)
                        } else {
                            it.busy(false).copy(message = if (photo) error.toPhotoMessage() else GuideMessage.Failed(error))
                        }
                    }
                }
            }
        }
    }

    private fun GuideNotice.toMessage(): GuideMessage =
        when (this) {
            GuideNotice.Created -> GuideMessage.Created
            GuideNotice.Saved -> GuideMessage.Saved
            GuideNotice.DaysSaved -> GuideMessage.DaysSaved
            GuideNotice.Applied -> GuideMessage.Applied
        }

    /** A photo's own failures get their own words (openapi `setMyGuidePhoto`); the rest the shared ones. */
    private fun AppError.toPhotoMessage(): GuideMessage =
        when {
            this is AppError.Api && httpStatus == HTTP_PAYLOAD_TOO_LARGE -> GuideMessage.PhotoTooBig
            this is AppError.Api && (code == ApiErrorCodes.UNSUPPORTED_MEDIA_TYPE || code == ApiErrorCodes.VALIDATION_FAILED) ->
                GuideMessage.PhotoUnreadable
            else -> GuideMessage.Failed(this)
        }

    private companion object {
        /** `setMyGuidePhoto`'s answer to a photo over the limit (code VALIDATION_FAILED). */
        const val HTTP_PAYLOAD_TOO_LARGE = 413
    }
}
