package eg.seero.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroAlpha
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.a11y_hide_password
import eg.seero.core.localization.generated.resources.a11y_show_password
import org.jetbrains.compose.resources.stringResource

/**
 * A labelled form field as the account handoff draws it (M3-M0b, §2 Edit personal info and the
 * first-sign-in sheet): the label above, a 56dp box on `surface` with a 1dp `outline` (2dp `primary` while
 * focused, 2dp `error` with an error), an optional leading icon and trailing counter, and one line under it.
 *
 * The line under it is either a quiet note ([Props.support], `onSurfaceVariant`, with an info icon when
 * it is help) or the error ([Props.error]): `onErrorContainer` text (not `error`, 3.9:1 at this size)
 * announced at once (`liveRegion = Assertive`, the prototype's `role=alert`).
 *
 * [Props.readOnly] is the locked email: `surfaceContainer` fill, a lock, muted text, no border.
 * [Props.enabled] false is the saving state: 60% opacity, no input. [Props.leftToRight] keeps a phone
 * number left to right inside Arabic, as the prototype's `dir=ltr` box does, counter included. The counter is
 * always drawn count first ("0 / 1000"), in Arabic too.
 *
 * [Props.minLines] over 1 (MN-M1, a note to the host) makes it a box of several lines that grows with its text: the
 * text and the placeholder wrap from the top, the counter sits at the bottom end, and the keyboard's return key starts
 * a new line (pass `ImeAction.Default`).
 *
 * Callers: feature:auth's first-sign-in sheet, feature:settings' Edit personal info, feature:host-workspace's sign-in,
 * manual booking (M5-M1) and its note (MN-M1), feature:booking's note to the host (MN-M1).
 */
interface SeeroFormField {
    /**
     * [Email] and [Password] since M5-M1 (host sign-in): no autocorrect or capitals, and the platform's keyboards.
     * [Code] since M5-M5 (a booking reference typed by the host): Latin letters and digits in capitals, no autocorrect.
     * [Url] since MW2-M1 (a WhatsApp group invite link): the platform's URL keyboard, no autocorrect or capitals.
     * [Decimal] since HG-M2 (a guide's fee in pounds): digits with a decimal mark; the phone pad on iOS has none.
     */
    enum class Keyboard { Name, Phone, Text, Email, Password, Code, Url, Decimal }

    @Immutable
    data class Props(
        val label: String,
        val value: String,
        val onValueChange: (String) -> Unit = {},
        val enabled: Boolean = true,
        val readOnly: Boolean = false,
        val leadingIcon: SeeroIcons? = null,
        val placeholder: String? = null,
        /** E.g. "11/11", at the box's end. */
        val counter: String? = null,
        /** A note under the box; with [supportIsHelp] it has the info icon in front. */
        val support: String? = null,
        val supportIsHelp: Boolean = false,
        /** Replaces [support] while set. */
        val error: String? = null,
        val leftToRight: Boolean = false,
        val keyboard: Keyboard = Keyboard.Text,
        val imeAction: ImeAction = ImeAction.Next,
        val onImeAction: () -> Unit = {},
        val testTag: String? = null,
        /** Since M5-M1: the value is drawn as dots (a password) while true. */
        val concealed: Boolean = false,
        /**
         * Since M5-M1: when set, an eye button at the box's end shows or hides a password ([concealed]), read out as
         * "Show password" / "Hide password".
         */
        val onToggleConcealed: (() -> Unit)? = null,
        /** Since MN-M1: more than 1 makes it a multi-line box at least this many lines tall (see the class comment). */
        val minLines: Int = 1,
    ) {
        val multiline: Boolean get() = minLines > 1
    }
}

@Composable
fun SeeroFormField(
    modifier: Modifier = Modifier,
    props: SeeroFormField.Props,
) {
    val c = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val shape = SeeroTheme.shapes.medium
    val (borderWidth, borderColor) =
        when {
            props.readOnly -> SeeroBorder.hairline to c.surfaceContainer
            props.error != null -> SeeroBorder.selected to c.error
            focused -> SeeroBorder.selected to c.primary
            else -> SeeroBorder.hairline to c.outline
        }
    val textColor = if (props.readOnly) c.onSurfaceVariant else c.onSurface
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FIELD_GAP.dp)) {
        Text(
            text = props.label,
            style = MaterialTheme.typography.labelLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
        val direction = if (props.leftToRight) LayoutDirection.Ltr else LocalLayoutDirection.current
        // Not the String overload: a view model hands the text back a frame late (see SyncedText).
        val text = rememberSyncedText(props.value, props.onValueChange)
        CompositionLocalProvider(LocalLayoutDirection provides direction) {
            BasicTextField(
                value = text.value,
                onValueChange = text.onValueChange,
                enabled = props.enabled && !props.readOnly,
                readOnly = props.readOnly,
                singleLine = !props.multiline,
                minLines = props.minLines,
                interactionSource = interaction,
                cursorBrush = SolidColor(c.primary),
                textStyle = props.textStyle().copy(color = textColor),
                keyboardOptions = props.keyboard.options(props.imeAction),
                visualTransformation = if (props.concealed) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardActions = KeyboardActions(onAny = { props.onImeAction() }),
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .then(if (props.enabled) Modifier else Modifier.alpha(SeeroAlpha.disabledField))
                        .semantics {
                            contentDescription = props.label
                            props.error?.let { error(it) }
                        }.then(props.testTag?.let { Modifier.testTag(it) } ?: Modifier),
                decorationBox = { inner ->
                    Row(
                        // Several lines read from the top; one line sits in the middle of the box.
                        verticalAlignment = if (props.multiline) Alignment.Top else Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
                        modifier =
                            Modifier
                                .heightIn(min = SeeroSize.formField)
                                .clip(shape)
                                .background(if (props.readOnly) c.surfaceContainer else c.surface)
                                .border(borderWidth, borderColor, shape)
                                .padding(horizontal = SeeroSpacing.lg)
                                .then(if (props.multiline) Modifier.padding(vertical = SeeroSpacing.md) else Modifier),
                    ) {
                        props.leadingIcon?.let {
                            Icon(
                                it.outlined(),
                                contentDescription = null,
                                tint = c.onSurfaceVariant,
                                modifier = Modifier.size(SeeroSize.iconLarge),
                            )
                        }
                        Box(Modifier.weight(1f)) {
                            if (text.value.isEmpty() && props.placeholder != null) {
                                Text(
                                    text = props.placeholder,
                                    style = if (props.multiline) props.textStyle() else MaterialTheme.typography.titleMedium,
                                    color = SeeroTheme.colors.onSurfaceDisabled,
                                    // A multi-line box has the room for a longer hint ("Kids, preferences…").
                                    maxLines = if (props.multiline) Int.MAX_VALUE else 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            inner()
                        }
                        props.onToggleConcealed?.let { toggle ->
                            val reveal =
                                stringResource(if (props.concealed) Res.string.a11y_show_password else Res.string.a11y_hide_password)
                            IconButton(onClick = toggle, enabled = props.enabled, modifier = Modifier.size(SeeroSize.touchTarget)) {
                                Icon(
                                    (if (props.concealed) SeeroIcons.Visibility else SeeroIcons.VisibilityOff).outlined(),
                                    contentDescription = reveal,
                                    tint = c.onSurfaceVariant,
                                    modifier = Modifier.size(SeeroSize.iconLarge),
                                )
                            }
                        }
                        props.counter?.let {
                            Text(
                                // "0 / 1000" in a left-to-right isolate: in an Arabic line the spaces round the slash are
                                // neutral, take the line's right-to-left direction, and swap the two numbers ("1000 / 0").
                                // The isolate keeps the counter at the box's end but reads it count first (RTL-M1).
                                text = SeeroFormat.ltr(it),
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = if (props.error != null) c.onErrorContainer else c.onSurfaceVariant,
                                // Under the text of a multi-line box, out of the way of its first line.
                                modifier = if (props.multiline) Modifier.align(Alignment.Bottom) else Modifier,
                            )
                        }
                    }
                },
            )
        }
        val error = props.error
        when {
            error != null ->
                FieldNote(
                    error,
                    SeeroIcons.Error,
                    c.onErrorContainer,
                    Modifier.semantics {
                        liveRegion =
                            LiveRegionMode.Assertive
                    },
                )
            props.support != null -> FieldNote(props.support, if (props.supportIsHelp) SeeroIcons.Info else null, c.onSurfaceVariant)
        }
    }
}

@Composable
private fun FieldNote(
    text: String,
    icon: SeeroIcons?,
    color: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        icon?.let { Icon(it.outlined(), contentDescription = null, tint = color, modifier = Modifier.size(SeeroSize.iconSmall)) }
        Text(text = text, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), color = color)
    }
}

/** One line is the account sheet's bold field text; several lines (a note) read as body text. */
@Composable
private fun SeeroFormField.Props.textStyle(): TextStyle =
    if (multiline) {
        MaterialTheme.typography.bodyLarge
    } else {
        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
    }

private fun SeeroFormField.Keyboard.options(ime: ImeAction): KeyboardOptions =
    when (this) {
        SeeroFormField.Keyboard.Name -> KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ime)
        SeeroFormField.Keyboard.Phone -> KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ime)
        SeeroFormField.Keyboard.Text -> KeyboardOptions(imeAction = ime)
        SeeroFormField.Keyboard.Decimal -> KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ime)
        SeeroFormField.Keyboard.Email ->
            KeyboardOptions(
                keyboardType = KeyboardType.Email,
                autoCorrectEnabled = false,
                capitalization = KeyboardCapitalization.None,
                imeAction = ime,
            )
        SeeroFormField.Keyboard.Code ->
            KeyboardOptions(
                keyboardType = KeyboardType.Ascii,
                autoCorrectEnabled = false,
                capitalization = KeyboardCapitalization.Characters,
                imeAction = ime,
            )
        SeeroFormField.Keyboard.Password ->
            KeyboardOptions(
                keyboardType = KeyboardType.Password,
                autoCorrectEnabled = false,
                imeAction = ime,
            )
        SeeroFormField.Keyboard.Url ->
            KeyboardOptions(
                keyboardType = KeyboardType.Uri,
                autoCorrectEnabled = false,
                capitalization = KeyboardCapitalization.None,
                imeAction = ime,
            )
    }

/** The prototype's 6px between the label, the box and the line under it. */
private const val FIELD_GAP = 6
