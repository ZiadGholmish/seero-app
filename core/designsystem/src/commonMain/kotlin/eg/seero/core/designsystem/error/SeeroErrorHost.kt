package eg.seero.core.designsystem.error

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import eg.seero.core.localization.ErrorText

/**
 * One message for [SeeroErrorHost]: what the sheet says, and an [id] that tells two messages apart; each id gets its
 * own sheet.
 */
@Immutable
data class SeeroErrorMessage(
    val id: Long,
    val text: ErrorText,
)

/**
 * The app-wide host for errors view models report without a screen of their own to show them (a like that did not
 * save, a pull that did not refresh): mount it once, inside `SeeroTheme` (so it is themed and mirrored), around the
 * navigation host. It shows [message] in the error sheet ([SeeroErrorSheet], ERR-M1: a snackbar until then) and calls
 * [onDismissed] when the person closes it (OK, a swipe, the scrim, Back); the caller then passes the next message.
 *
 * [onDismissed] is *not* called when the host is torn down while showing — a language switch re-keys the composition
 * below `ProvideAppLanguage`, and an Activity recreation rebuilds it. The caller keeps the message, so the new host
 * shows it again, now in the current language. That is the point: the message survives both.
 *
 * [showing] false keeps the message back without dropping it: iOS hosts one Compose root per tab, and only the
 * selected one shows the sheet, so it opens once, over what is on screen.
 *
 * It takes localized *resources* ([ErrorText]), not text and not `AppError`: the design system knows no result
 * types, and the caller (the app root) maps its errors with `AppError.errorText()` from `core:localization`. The text
 * is resolved inside the sheet's composition, so it is always in the current app language.
 */
@Composable
fun SeeroErrorHost(
    message: SeeroErrorMessage?,
    onDismissed: (SeeroErrorMessage) -> Unit,
    modifier: Modifier = Modifier,
    showing: Boolean = true,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        content()
        if (message != null && showing) {
            // A new sheet (and sheet state) per message: Material3 opens a ModalBottomSheet only once per sheet
            // state, and a swipe, scrim tap or Back hides it before calling onDismiss. Reusing it for the next
            // queued message would leave that one hidden (and its invisible scrim eating the next tap).
            key(message.id) {
                SeeroErrorSheet(props = SeeroErrorSheet.Props(error = message.text, onDismiss = { onDismissed(message) }))
            }
        }
    }
}
