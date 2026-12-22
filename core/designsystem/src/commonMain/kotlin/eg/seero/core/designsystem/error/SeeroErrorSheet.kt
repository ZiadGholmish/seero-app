package eg.seero.core.designsystem.error

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.error_sheet_fix_these
import eg.seero.core.localization.generated.resources.error_sheet_ok
import org.jetbrains.compose.resources.stringResource

/**
 * The one way a failed action is told (ERR-M1, user 2026-12-22: "all the errors in the system bottom sheet with a nice
 * icon and ask for OK"): a [SeeroBottomSheet] with a soft disc and icon above the title, the plain message, what to fix
 * when the failure names fields ([Props.fixes]), and one OK. A snackbar left in a few seconds and a red line under a
 * form was easy to miss; this stays until it is read.
 *
 * OK is the sheet's way out (its cancel slot, outlined): it takes the keyboard and switch-access focus, and the
 * coral stays for steps forward (design language: coral is the action colour only). Swipe, scrim and Back close it
 * too, all through [Props.onDismiss]. The sheet carries its title as the pane title, so a screen reader announces it
 * as it opens, as it does a dialog.
 *
 * What stays out of it: whole-screen load failures and empty states keep their own views with "Try again", and a
 * field still marks itself; the sheet only names it. Callers: the app-wide error host ([SeeroErrorHost]) and the
 * screens' failed actions.
 */
interface SeeroErrorSheet {
    /** A field to fix: its [label] as the form shows it, and what it should hold ([detail]). */
    @Immutable
    data class Fix(
        val label: String,
        val detail: String,
    )

    @Immutable
    data class Props(
        val error: ErrorText,
        val onDismiss: () -> Unit,
        /** The fields the failure is about, in the form's order; the message is replaced by "Fix these" above them. */
        val fixes: List<Fix> = emptyList(),
        val testTag: String = SEERO_ERROR_SHEET_TAG,
        /** Said instead of [ErrorText.message] when set: a message with a value in it ("Menna is busy that day"). */
        val message: String? = null,
        val tone: Tone = Tone.Problem,
    )

    /**
     * The disc above the title. [Good]: the action did not go through because what it asked for already happened (staff
     * approved the application meanwhile), so it is news, not a fault: a check on the success colour, not the red disc.
     */
    enum class Tone {
        Problem,
        Good,
    }
}

@Composable
fun SeeroErrorSheet(
    modifier: Modifier = Modifier,
    props: SeeroErrorSheet.Props,
) {
    val title = stringResource(props.error.title)
    SeeroBottomSheet(
        modifier = modifier.semantics { paneTitle = title },
        props = sheetProps(title, props),
        header = { ErrorDisc(props) },
    ) { ErrorBody(props) }
}

/** The sheet's inside, without the sheet's window: for screenshot tests. */
@Composable
fun SeeroErrorSheetContent(
    props: SeeroErrorSheet.Props,
    modifier: Modifier = Modifier,
) {
    val title = stringResource(props.error.title)
    SeeroBottomSheetContent(
        props = sheetProps(title, props),
        modifier = modifier.semantics { paneTitle = title },
        header = { ErrorDisc(props) },
    ) { ErrorBody(props) }
}

@Composable
private fun sheetProps(
    title: String,
    props: SeeroErrorSheet.Props,
) = SeeroBottomSheet.Props(
    title = title,
    onDismiss = props.onDismiss,
    cancel =
        SeeroBottomSheet.Action(
            text = stringResource(Res.string.error_sheet_ok),
            onClick = props.onDismiss,
            testTag = SEERO_ERROR_SHEET_OK_TAG,
        ),
)

@Composable
private fun ErrorBody(props: SeeroErrorSheet.Props) {
    val c = MaterialTheme.colorScheme
    Column(
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        // No live region: the sheet is a pane whose title is announced as it opens, and a polite region here made
        // screen readers read the opening twice; the body is read next, as in a dialog.
        modifier = Modifier.fillMaxWidth().testTag(props.testTag),
    ) {
        Text(
            text =
                when {
                    props.fixes.isNotEmpty() -> stringResource(Res.string.error_sheet_fix_these)
                    props.message != null -> props.message
                    else -> stringResource(props.error.message)
                },
            style = MaterialTheme.typography.bodyLarge,
            color = c.onSurfaceVariant,
        )
        props.fixes.forEach { fix -> FixRow(fix) }
    }
}

@Composable
private fun FixRow(fix: SeeroErrorSheet.Fix) {
    val c = MaterialTheme.colorScheme
    Row(
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.medium)
                .background(c.errorContainer)
                .padding(SeeroSpacing.md)
                // One stop per field: its name and what it should hold are read together.
                .semantics(mergeDescendants = true) {},
    ) {
        Icon(
            SeeroIcons.Error.outlined(),
            contentDescription = null,
            tint = c.onErrorContainer,
            modifier = Modifier.size(SeeroSize.iconMedium),
        )
        Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                text = fix.label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = c.onErrorContainer,
            )
            Text(text = fix.detail, style = MaterialTheme.typography.bodyMedium, color = c.onErrorContainer)
        }
    }
}

/**
 * The push pre-prompt's disc ([SeeroSize.sheetDisc]), at the start above the title: soft, not alarming; the cloud when
 * offline, a check for good news ([SeeroErrorSheet.Tone.Good]).
 */
@Composable
private fun ErrorDisc(props: SeeroErrorSheet.Props) {
    val c = MaterialTheme.colorScheme
    val x = SeeroTheme.colors
    val (background, tint, icon) =
        when {
            props.tone == SeeroErrorSheet.Tone.Good -> Triple(x.successContainer, x.onSuccessContainer, SeeroIcons.CheckCircle.filled())
            props.error.offline -> Triple(c.primaryContainer, c.onPrimaryContainer, SeeroIcons.CloudOff.outlined())
            else -> Triple(c.errorContainer, c.onErrorContainer, SeeroIcons.Error.filled())
        }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(SeeroSize.sheetDisc)
                .clip(SeeroTheme.shapes.full)
                .background(background),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(SeeroSize.iconSheet))
    }
}

/** For tests: the sheet's body, and its OK. */
const val SEERO_ERROR_SHEET_TAG = "seero_error_sheet"
const val SEERO_ERROR_SHEET_OK_TAG = "seero_error_sheet_ok"
