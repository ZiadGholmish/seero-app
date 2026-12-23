package eg.seero.core.designsystem.platform

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import co.touchlab.kermit.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * `ACTION_IMAGE_CAPTURE` through AndroidX's `TakePicture`: the camera app writes the full-size photo to a file this app
 * hands it through its FileProvider (declared in :androidApp's manifest, authority `<applicationId>.photocapture`, paths
 * `res/xml/photo_capture_paths.xml`). The file sits in the app's own cache only between the shot and its read: it is
 * compressed like a picked photo and deleted at once, and any left by a process that died meanwhile is deleted before
 * the next shot. Its path survives the activity being recreated while the camera app is in front (rememberSaveable).
 */
@Composable
actual fun rememberStillCapture(onShot: (CameraShot) -> Unit): StillCapture {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val latest by rememberUpdatedState(onShot)
    var shotPath by rememberSaveable { mutableStateOf<String?>(null) }
    val launcher =
        rememberLauncherForActivityResult(TakeStill()) { saved ->
            val path = shotPath ?: return@rememberLauncherForActivityResult
            shotPath = null
            scope.launch {
                val jpeg =
                    withContext(Dispatchers.IO) {
                        val file = File(path)
                        try {
                            if (saved) runCatching { compress(context, Uri.fromFile(file)) }.getOrNull() else null
                        } finally {
                            file.delete()
                        }
                    }
                latest(
                    when {
                        !saved -> CameraShot.Cancelled
                        jpeg == null -> CameraShot.Failed
                        else -> CameraShot.Taken(jpeg)
                    },
                )
            }
        }
    return remember(launcher, context) {
        StillCapture { front ->
            val file = runCatching { newShotFile(context) }.getOrNull()
            if (file == null) {
                latest(CameraShot.Failed)
                return@StillCapture
            }
            shotPath = file.path
            val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
            // A phone with no camera app (a work profile that blocks it) throws here.
            runCatching { launcher.launch(TakeStill.Shot(uri, front)) }.onFailure {
                Logger.withTag(LOG_TAG).w(it) { "No camera app to take the photo" }
                file.delete()
                shotPath = null
                latest(CameraShot.Failed)
            }
        }
    }
}

/** A fresh empty file for the next shot, after deleting any a dead process left behind. */
private fun newShotFile(context: Context): File {
    val dir = File(context.cacheDir, CAPTURE_DIR).apply { mkdirs() }
    dir.listFiles()?.forEach { it.delete() }
    return File.createTempFile(SHOT_PREFIX, SHOT_SUFFIX, dir)
}

/**
 * `TakePicture` with a hint for the front camera. The extras are not part of the platform's API: the stock and most
 * vendor camera apps read them, the others open on their last camera and the person turns it.
 */
private class TakeStill : ActivityResultContract<TakeStill.Shot, Boolean>() {
    class Shot(
        val uri: Uri,
        val front: Boolean,
    )

    private val delegate = ActivityResultContracts.TakePicture()

    override fun createIntent(
        context: Context,
        input: Shot,
    ): Intent =
        delegate.createIntent(context, input.uri).apply {
            if (input.front) {
                putExtra(EXTRA_CAMERA_FACING, FRONT_FACING)
                putExtra(EXTRA_LENS_FACING_FRONT, FRONT_FACING)
                putExtra(EXTRA_USE_FRONT_CAMERA, true)
            }
        }

    override fun parseResult(
        resultCode: Int,
        intent: Intent?,
    ): Boolean = delegate.parseResult(resultCode, intent)
}

private const val AUTHORITY_SUFFIX = ".photocapture"

/** Under the cache dir; `photo_capture_paths.xml` shares this folder only. */
private const val CAPTURE_DIR = "photo-capture"
private const val SHOT_PREFIX = "shot"
private const val SHOT_SUFFIX = ".jpg"
private const val LOG_TAG = "PhotoCamera"

private const val EXTRA_CAMERA_FACING = "android.intent.extras.CAMERA_FACING"
private const val EXTRA_LENS_FACING_FRONT = "android.intent.extras.LENS_FACING_FRONT"
private const val EXTRA_USE_FRONT_CAMERA = "android.intent.extra.USE_FRONT_CAMERA"
private const val FRONT_FACING = 1
