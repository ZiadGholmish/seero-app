package eg.seero.core.designsystem.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue

/**
 * One still photo from the camera (MGV-M1, the guide's ID photos), the way [PhotoPicker] gives one from the library:
 * the platform's own camera screen (Android's camera app through `ACTION_IMAGE_CAPTURE`, iOS's `UIImagePickerController`),
 * so the app draws no capture UI of its own. Neither platform has a multiplatform camera library from Google.
 */
interface PhotoCamera {
    /** False where there is no camera (an iOS simulator, a camera-less tablet): offer the library only. */
    val available: Boolean

    /** Opens the camera, the front one when [front] (a selfie) where the platform honours it; asks for the permission first. */
    fun take(front: Boolean)
}

/** What the camera gave. */
sealed interface CameraShot {
    /** The photo as [PhotoPicker] gives one: an upright JPEG of at most [PhotoCompression.MAX_EDGE] pixels on its long edge. */
    class Taken(
        val jpeg: ByteArray,
    ) : CameraShot

    /** The person closed the camera without a photo. */
    data object Cancelled : CameraShot

    /** A photo came back that could not be read, or no camera screen could open. */
    data object Failed : CameraShot

    /** The camera permission is refused for good: only the system Settings can allow it (iOS after any refusal). */
    data object Blocked : CameraShot
}

/** The platform's camera screen, opened once the permission is granted ([rememberPhotoCamera] asks for it). */
fun interface StillCapture {
    fun launch(front: Boolean)
}

/**
 * The platform's camera screen. Each photo is compressed like a picked one, off the main thread, and kept nowhere: on
 * Android the camera app writes it to a file in the app's cache, which is deleted as soon as it has been read.
 */
@Composable
expect fun rememberStillCapture(onShot: (CameraShot) -> Unit): StillCapture

/**
 * The camera with its permission: [PhotoCamera.take] opens it at once when the camera is allowed, otherwise asks first and
 * opens it once the answer is yes. A refusal for good says [CameraShot.Blocked] (so the screen can point to Settings or the
 * library); a refusal the platform may ask again says nothing: the next tap asks again.
 */
@Composable
fun rememberPhotoCamera(onShot: (CameraShot) -> Unit): PhotoCamera {
    val latest by rememberUpdatedState(onShot)
    val permission = rememberCameraPermission()
    val capture = rememberStillCapture { latest(it) }
    // The camera asked for while the permission prompt is up: which one, opened once the answer is yes.
    var pending by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(permission.access, pending) {
        val front = pending ?: return@LaunchedEffect
        when (permission.access) {
            CameraAccess.Granted -> {
                pending = null
                capture.launch(front)
            }
            CameraAccess.Blocked -> {
                pending = null
                latest(CameraShot.Blocked)
            }
            // Still waiting for the answer, or refused for now (Android: the next tap asks again and sets this anew).
            CameraAccess.NotAsked, CameraAccess.Denied, CameraAccess.NoCamera -> Unit
        }
    }
    return remember(permission, capture) {
        object : PhotoCamera {
            override val available: Boolean get() = permission.access != CameraAccess.NoCamera

            override fun take(front: Boolean) {
                when (permission.access) {
                    CameraAccess.Granted -> capture.launch(front)
                    CameraAccess.Blocked -> latest(CameraShot.Blocked)
                    CameraAccess.NoCamera -> Unit
                    CameraAccess.NotAsked, CameraAccess.Denied -> {
                        pending = front
                        permission.request()
                    }
                }
            }
        }
    }
}
