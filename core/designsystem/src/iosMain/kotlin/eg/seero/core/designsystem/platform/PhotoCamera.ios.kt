package eg.seero.core.designsystem.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.UIKit.UIImage
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerCameraDevice
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.UIKit.UIViewController
import platform.darwin.NSObject

@Composable
actual fun rememberStillCapture(onShot: (CameraShot) -> Unit): StillCapture {
    val host = LocalUIViewController.current
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onShot)
    return remember(host, scope) { IosStillCapture(host, scope) { latest(it) } }
}

/**
 * `UIImagePickerController` on the camera, presented over the Compose root's view controller. The photo comes back in
 * memory (no file); the picker holds its delegate weakly, so this keeps the one it set ([delegate]) while it is open.
 */
private class IosStillCapture(
    private val host: UIViewController,
    private val scope: CoroutineScope,
    private val onShot: (CameraShot) -> Unit,
) : StillCapture {
    private var delegate: CaptureDelegate? = null

    override fun launch(front: Boolean) {
        val source = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
        if (!UIImagePickerController.isSourceTypeAvailable(source)) {
            onShot(CameraShot.Failed)
            return
        }
        val picker = UIImagePickerController()
        picker.sourceType = source
        val device =
            if (front) {
                UIImagePickerControllerCameraDevice.UIImagePickerControllerCameraDeviceFront
            } else {
                UIImagePickerControllerCameraDevice.UIImagePickerControllerCameraDeviceRear
            }
        if (UIImagePickerController.isCameraDeviceAvailable(device)) picker.cameraDevice = device
        val captureDelegate =
            CaptureDelegate { image ->
                delegate = null
                if (image == null) {
                    onShot(CameraShot.Cancelled)
                    return@CaptureDelegate
                }
                scope.launch {
                    val jpeg = withContext(Dispatchers.IO) { runCatching { uprightJpeg(image) }.getOrNull() }
                    onShot(if (jpeg != null) CameraShot.Taken(jpeg) else CameraShot.Failed)
                }
            }
        delegate = captureDelegate
        picker.delegate = captureDelegate
        host.presentViewController(picker, animated = true, completion = null)
    }
}

/** Dismisses the camera and hands back its photo, or null when the person cancelled. */
private class CaptureDelegate(
    private val onDone: (UIImage?) -> Unit,
) : NSObject(),
    UIImagePickerControllerDelegateProtocol,
    UINavigationControllerDelegateProtocol {
    override fun imagePickerController(
        picker: UIImagePickerController,
        didFinishPickingMediaWithInfo: Map<Any?, *>,
    ) {
        picker.dismissViewControllerAnimated(true, completion = null)
        onDone(didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage)
    }

    override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
        picker.dismissViewControllerAnimated(true, completion = null)
        onDone(null)
    }
}
