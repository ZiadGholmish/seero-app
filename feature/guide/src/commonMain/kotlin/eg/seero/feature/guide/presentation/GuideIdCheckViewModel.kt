package eg.seero.feature.guide.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.platform.CameraShot
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.guide.data.SeeroGuideRepository
import eg.seero.feature.guide.model.GuideIdCheckDto
import eg.seero.feature.guide.model.GuideIdCheckStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The three photos staff compare (openapi `submitMyGuideIdCheck`'s parts), in the page's order. */
internal enum class IdSlot { Front, Back, Selfie }

/**
 * One ID photo, a JPEG in memory only. Not a data class: equality by identity, so a state update never compares the
 * bytes, and its `toString` never prints them.
 */
internal class IdPhoto(
    val jpeg: ByteArray,
)

/** Why a step on the page did not happen; said in the error sheet (ERR-M1) until the guide closes it. */
internal sealed interface IdProblem {
    /** VALIDATION_FAILED (an empty, unreadable or too large photo: 413 is VALIDATION_FAILED too) or UNSUPPORTED_MEDIA_TYPE. */
    data object Unreadable : IdProblem

    /** CONFLICT `GUIDE_ID_ALREADY_VERIFIED`: staff verified the ID meanwhile; news, not a fault. */
    data object VerifiedMeanwhile : IdProblem

    /** A photo picked or taken that the phone could not read. */
    data object PhotoFailed : IdProblem

    /** The camera is refused for good: Settings, or a photo from the library. */
    data object CameraBlocked : IdProblem

    data class Failed(
        val error: AppError,
    ) : IdProblem
}

internal data class GuideIdCheckUiState(
    val loading: Boolean = true,
    val loadError: AppError? = null,
    val suspended: Boolean = false,
    /** NOT_FOUND: no guide profile, or the guide never applied; the page says to apply first. */
    val notApplied: Boolean = false,
    val check: GuideIdCheckDto? = null,
    /** The photos picked or taken so far; only in this state, never on disk, gone once sent or on leaving. */
    val photos: Map<IdSlot, IdPhoto> = emptyMap(),
    val sending: Boolean = false,
    val problem: IdProblem? = null,
    /** Sent: the page closes, and the application page under it shows the check waiting for staff. */
    val done: Boolean = false,
    val signedOut: Boolean = false,
) {
    val status: String? get() = check?.status

    /** Verified: nothing to send any more (the server refuses new photos). */
    val verified: Boolean get() = status == GuideIdCheckStatus.VERIFIED

    /** The photos may be chosen: loaded, applied, not verified, nothing on its way. */
    val editable: Boolean
        get() = !loading && loadError == null && !suspended && !notApplied && !verified && !sending && !done && !signedOut

    val canSend: Boolean get() = editable && IdSlot.entries.all { it in photos }
}

/**
 * The Seero guide's ID check (MGV-M1, `getMyGuideIdCheck` / `submitMyGuideIdCheck`): the national ID card's front and back
 * and a selfie, taken with the camera or chosen from the library, sent together for staff to compare by hand. The
 * check's status and staff's reason come from the server; after a rejection, and while waiting, new photos may be sent.
 *
 * Privacy (MGV-B2): the photos exist only in [GuideIdCheckUiState.photos] (compressed JPEGs, never saved, never put in
 * saved state) until they are sent, the guide signs out, or the page goes.
 */
internal class GuideIdCheckViewModel(
    private val repository: SeeroGuideRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(GuideIdCheckUiState())
    val uiState: StateFlow<GuideIdCheckUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.signedOut.collect { out ->
                // Signed out: the photos go with everything else.
                if (out) _uiState.update { GuideIdCheckUiState(loading = false, signedOut = true) }
            }
        }
        load()
    }

    fun load() {
        if (_uiState.value.signedOut) return
        _uiState.update { it.copy(loading = true, loadError = null) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = repository.idCheck()
            if (signIn != repository.currentSignIn) return@launch
            _uiState.update {
                when (result) {
                    is AppResult.Success ->
                        it.copy(loading = false, suspended = false, notApplied = result.data == null, check = result.data)
                    is AppResult.Failure ->
                        if (result.error.isGuideSuspended) {
                            it.copy(loading = false, suspended = true)
                        } else {
                            it.copy(loading = false, loadError = result.error)
                        }
                }
            }
        }
    }

    /** The library's answer for [slot]: its photo, or (none readable) why not. */
    fun photoPicked(
        slot: IdSlot,
        jpegs: List<ByteArray>,
        failed: Int,
    ) {
        val jpeg = jpegs.firstOrNull()
        when {
            jpeg != null -> setPhoto(slot, jpeg)
            failed > 0 -> _uiState.update { it.copy(problem = IdProblem.PhotoFailed) }
        }
    }

    /** The camera's answer for [slot]. A cancelled camera changes nothing. */
    fun cameraShot(
        slot: IdSlot,
        shot: CameraShot,
    ) {
        when (shot) {
            is CameraShot.Taken -> setPhoto(slot, shot.jpeg)
            CameraShot.Failed -> _uiState.update { it.copy(problem = IdProblem.PhotoFailed) }
            CameraShot.Blocked -> _uiState.update { it.copy(problem = IdProblem.CameraBlocked) }
            CameraShot.Cancelled -> Unit
        }
    }

    private fun setPhoto(
        slot: IdSlot,
        jpeg: ByteArray,
    ) = _uiState.update { if (it.editable) it.copy(photos = it.photos + (slot to IdPhoto(jpeg)), problem = null) else it }

    fun submit() {
        val state = _uiState.value
        if (!state.canSend) return
        val front = state.photos.getValue(IdSlot.Front).jpeg
        val back = state.photos.getValue(IdSlot.Back).jpeg
        val selfie = state.photos.getValue(IdSlot.Selfie).jpeg
        _uiState.update { it.copy(sending = true, problem = null) }
        val signIn = repository.currentSignIn
        viewModelScope.launch {
            val result = repository.submitIdCheck(front, back, selfie)
            if (signIn != repository.currentSignIn) return@launch
            when (result) {
                // Sent: the photos leave the screen's memory at once.
                is AppResult.Success -> _uiState.update { it.copy(sending = false, done = true, check = result.data, photos = emptyMap()) }
                is AppResult.Failure -> failed(result.error)
            }
        }
    }

    private fun failed(error: AppError) {
        val api = error as? AppError.Api
        when {
            error.isGuideSuspended -> _uiState.update { it.copy(sending = false, suspended = true, photos = emptyMap()) }
            api?.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.GUIDE_ID_ALREADY_VERIFIED -> {
                // Nothing more to send: the photos go, and the page shows the check as the server has it.
                _uiState.update { it.copy(sending = false, photos = emptyMap(), problem = IdProblem.VerifiedMeanwhile) }
                load()
            }
            api?.code == ApiErrorCodes.VALIDATION_FAILED || api?.code == ApiErrorCodes.UNSUPPORTED_MEDIA_TYPE ->
                _uiState.update { it.copy(sending = false, problem = IdProblem.Unreadable) }
            // NOT_FOUND: the application is gone (staff, another phone); the page says to apply first.
            api?.code == ApiErrorCodes.NOT_FOUND ->
                _uiState.update { it.copy(sending = false, notApplied = true, photos = emptyMap(), problem = IdProblem.Failed(error)) }
            // Anything else (no signal, RATE_LIMITED, plain CONFLICT on a server without ID storage): said; sending again
            // with the same photos is safe, the server keeps nothing from a refused upload.
            else -> _uiState.update { it.copy(sending = false, problem = IdProblem.Failed(error)) }
        }
    }

    /** The error sheet was closed (OK, a swipe, Back). */
    fun dismissProblem() = _uiState.update { it.copy(problem = null) }

    override fun onCleared() {
        // The page is gone: nothing of the photos outlives it, even while a reference to the state is still held.
        _uiState.update { it.copy(photos = emptyMap()) }
    }
}
