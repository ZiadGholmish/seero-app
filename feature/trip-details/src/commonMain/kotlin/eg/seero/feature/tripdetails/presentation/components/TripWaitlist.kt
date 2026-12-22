package eg.seero.feature.tripdetails.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDirection
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.components.SeeroStepper
import eg.seero.core.designsystem.components.SeeroTextFields
import eg.seero.core.designsystem.components.rememberSyncedText
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.a11y_busy
import eg.seero.core.localization.generated.resources.error_title_not_done
import eg.seero.core.localization.generated.resources.trip_place_opened
import eg.seero.core.localization.generated.resources.trip_waitlist_date_closed
import eg.seero.core.localization.generated.resources.trip_waitlist_email
import eg.seero.core.localization.generated.resources.trip_waitlist_email_invalid
import eg.seero.core.localization.generated.resources.trip_waitlist_form_note
import eg.seero.core.localization.generated.resources.trip_waitlist_full
import eg.seero.core.localization.generated.resources.trip_waitlist_join
import eg.seero.core.localization.generated.resources.trip_waitlist_joined_body
import eg.seero.core.localization.generated.resources.trip_waitlist_joined_title
import eg.seero.core.localization.generated.resources.trip_waitlist_party_count
import eg.seero.core.localization.generated.resources.trip_waitlist_party_decrease
import eg.seero.core.localization.generated.resources.trip_waitlist_party_increase
import eg.seero.core.localization.generated.resources.trip_waitlist_party_size
import eg.seero.core.localization.generated.resources.trip_waitlist_seats_opened
import eg.seero.core.localization.generated.resources.trip_waitlist_submit
import eg.seero.core.network.ApiErrorCodes
import eg.seero.feature.tripdetails.presentation.TripDetailUiState
import eg.seero.feature.tripdetails.presentation.WaitlistForm
import eg.seero.feature.tripdetails.presentation.WaitlistOutcome
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/*
 * The waiting list under the sold-out notice (PLAN C10, D3: only a SOLD_OUT date has one). The
 * handoff draws just the "Join the waiting list" button; tapping it opens a short form in place
 * (email and party, the contract's `WaitlistRequest`), and a successful join replaces both with a
 * confirmation. Capture only: nothing here promises an automatic seat offer.
 */

/** What the waiting-list part of the notice shows and does. The callbacks are view-model methods. */
@Immutable
internal class WaitlistPanelState(
    /** The open form, or null while only the button shows. */
    val form: WaitlistForm?,
    /**
     * The email the date was joined under, or null when it was not joined. Remembered on the device
     * (M4-M5), so a join from an earlier visit or before a restart counts too.
     */
    val joinedEmail: String?,
    val maxPartySize: Int,
    val onOpen: () -> Unit = {},
    val onEmailChange: (String) -> Unit = {},
    val onDecrease: () -> Unit = {},
    val onIncrease: () -> Unit = {},
    val onJoin: () -> Unit = {},
    val onDismissError: () -> Unit = {},
)

/** The button, the form, or the confirmation, in that order of the user's progress. [fullDate] is "Sat 31 Oct". */
@Composable
internal fun WaitlistPanel(
    fullDate: String,
    panel: WaitlistPanelState,
) {
    val joined = panel.joinedEmail
    val form = panel.form
    when {
        joined != null -> JoinedNote(fullDate, joined)
        form != null -> WaitlistFormFields(form, panel)
        else ->
            NoticeButton(
                text = stringResource(Res.string.trip_waitlist_join),
                icon = SeeroIcons.NotificationsActive.outlined(),
                onClick = panel.onOpen,
            )
    }
}

/**
 * The email, the party, the refusal if any, and "Add me to the list". The email field is typed and
 * shown left to right (an address reads LTR inside Arabic, like a time), on the email keyboard, with
 * no capitalisation or autocorrect to change what was typed, and offered to autofill as an email.
 * It is flagged once left with an address the server's rule refuses (`WaitlistEmail`): the server's
 * own refusal names no field, so this is where the user learns which one is wrong.
 */
@Composable
private fun WaitlistFormFields(
    form: WaitlistForm,
    panel: WaitlistPanelState,
) {
    val c = MaterialTheme.colorScheme
    var emailFocused by remember { mutableStateOf(false) }
    val emailError = form.email.isNotBlank() && !form.isEmailValid && !emailFocused
    Column(
        modifier = Modifier.testTag(WAITLIST_FORM_TAG),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Text(
            text = stringResource(Res.string.trip_waitlist_form_note),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onTertiaryContainer,
        )
        // Not the view model's text as is: it comes back a frame late, which threw the cursor on iOS (see SyncedText).
        val email = rememberSyncedText(form.email, panel.onEmailChange)
        OutlinedTextField(
            value = email.value,
            onValueChange = email.onValueChange,
            label = { Text(stringResource(Res.string.trip_waitlist_email)) },
            singleLine = true,
            isError = emailError,
            supportingText = if (emailError) ({ Text(stringResource(Res.string.trip_waitlist_email_invalid)) }) else null,
            // Addresses stay left to right inside Arabic, like times.
            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
            shape = SeeroTheme.shapes.medium,
            // On the coral notice, the handoff's near-white fill already reads as a field.
            colors = SeeroTextFields.colors(SeeroTextFields.Ground.Tint),
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Done,
                ),
            keyboardActions = KeyboardActions(onDone = { panel.onJoin() }),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics { contentType = ContentType.EmailAddress }
                    .testTag(WAITLIST_EMAIL_TAG)
                    .onFocusChanged { emailFocused = it.isFocused },
        )
        PartyRow(form.partySize, panel)
        // A refused join is told in the error sheet (ERR-M1); the form stays as typed for another try.
        form.error?.let { error ->
            SeeroErrorSheet(props = SeeroErrorSheet.Props(error = waitlistErrorText(error), onDismiss = panel.onDismissError))
        }
        NoticeButton(
            text = stringResource(Res.string.trip_waitlist_submit),
            icon = SeeroIcons.NotificationsActive.outlined(),
            enabled = form.isEmailValid,
            loading = form.submitting,
            onClick = panel.onJoin,
        )
    }
}

/**
 * `RATE_LIMITED` on this endpoint means the date's list is full, not "too many tries", so it gets
 * its own sentence; everything else uses the app's message for the code.
 */
internal fun waitlistErrorText(error: AppError): ErrorText =
    if ((error as? AppError.Api)?.code == ApiErrorCodes.RATE_LIMITED) {
        ErrorText(Res.string.error_title_not_done, Res.string.trip_waitlist_full)
    } else {
        error.errorText()
    }

/** "How many people": the label, then − count + on a pill track, bounded 1..[WaitlistPanelState.maxPartySize]. */
@Composable
private fun PartyRow(
    partySize: Int,
    panel: WaitlistPanelState,
) {
    val c = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Text(
            text = stringResource(Res.string.trip_waitlist_party_size),
            style = MaterialTheme.typography.labelLarge,
            color = c.onTertiaryContainer,
            modifier = Modifier.weight(1f),
        )
        SeeroStepper(
            props =
                SeeroStepper.Props(
                    value = partySize,
                    canDecrease = partySize > TripDetailUiState.MIN_PARTY_SIZE,
                    canIncrease = partySize < panel.maxPartySize,
                    decreaseLabel = stringResource(Res.string.trip_waitlist_party_decrease),
                    increaseLabel = stringResource(Res.string.trip_waitlist_party_increase),
                    valueDescription = pluralStringResource(Res.plurals.trip_waitlist_party_count, partySize, partySize),
                    // On the coral notice: a white track, a flat − button.
                    ground = SeeroStepper.Ground.Tint,
                    onDecrease = panel.onDecrease,
                    onIncrease = panel.onIncrease,
                ),
        )
    }
}

/**
 * The handoff's waiting-list button: a `surface` pill with `error` text and a bell, lifted a little.
 * Not the coral button: that is the page's step forward (the sticky bar's), and this is a side path.
 * [loading] shows a spinner in the icon's place and announces "busy", as the primary button does.
 */
@Composable
private fun NoticeButton(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    val c = MaterialTheme.colorScheme
    val x = SeeroTheme.colors
    val shape = SeeroTheme.shapes.full
    val active = enabled || loading
    val content = if (active) c.error else x.onSurfaceDisabled
    val busy = stringResource(Res.string.a11y_busy)
    Row(
        modifier =
            Modifier
                .heightIn(min = SeeroSpacing.minTouch)
                .then(if (active) Modifier.seeroShadow(SeeroElevation.Level1, shape, x) else Modifier)
                .clip(shape)
                .background(if (active) c.surface else x.track)
                .clickable(enabled = enabled && !loading, role = Role.Button, onClick = onClick)
                .then(if (loading) Modifier.semantics { stateDescription = busy } else Modifier)
                .padding(horizontal = SeeroSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(SeeroSize.iconSmall), color = content, strokeWidth = SeeroBorder.selected)
        } else {
            Icon(imageVector = icon, contentDescription = null, tint = content, modifier = Modifier.size(SeeroSize.iconSmall))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = content)
    }
}

/** After a join: a tick and "You're on the waiting list", with the date and the email it was made under. */
@Composable
private fun JoinedNote(
    fullDate: String,
    email: String,
) {
    val c = MaterialTheme.colorScheme
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(c.surface)
                .padding(SeeroSpacing.md)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        // The tick is drawn in once (M3-M8b): the join just went through, or it is the date's note on a later
        // visit. Decorative: the title beside it says it.
        SeeroLottie(
            modifier = Modifier.width(SeeroSize.lottieInline),
            props = SeeroLottie.Props(SeeroLottie.Animation.SuccessCheck),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                text = stringResource(Res.string.trip_waitlist_joined_title),
                style = MaterialTheme.typography.labelLarge,
                color = c.onSurface,
            )
            Text(
                text = stringResource(Res.string.trip_waitlist_joined_body, fullDate, SeeroFormat.ltr(email)),
                style = MaterialTheme.typography.bodyMedium,
                color = c.onSurfaceVariant,
            )
        }
    }
}

/**
 * Said in the availability band after a refused join, outside the notice (which the re-read may have
 * removed): seats opened up on the date (it is now bookable), or the date closed.
 */
@Composable
internal fun WaitlistOutcomeNote(
    outcome: WaitlistOutcome,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    val date = SeeroFormat.date(outcome.date)
    val (text, icon, tint) =
        when (outcome.kind) {
            WaitlistOutcome.Kind.SeatsOpened ->
                Triple(stringResource(Res.string.trip_waitlist_seats_opened, date), SeeroIcons.EventSeat, SeeroTheme.colors.success)
            WaitlistOutcome.Kind.PlaceOpened ->
                Triple(stringResource(Res.string.trip_place_opened, date), SeeroIcons.EventSeat, SeeroTheme.colors.success)
            WaitlistOutcome.Kind.DateClosed ->
                Triple(
                    stringResource(Res.string.trip_waitlist_date_closed, date),
                    SeeroIcons.EventBusy,
                    c.error,
                )
        }
    OutcomeRow(text, icon, tint, modifier)
}

@Composable
private fun OutcomeRow(
    text: String,
    icon: SeeroIcons,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surface)
                .padding(SeeroSpacing.md)
                .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Icon(icon.filled(), contentDescription = null, tint = tint, modifier = Modifier.size(SeeroSize.iconMedium))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** For tests: the open form and its email field. */
internal const val WAITLIST_FORM_TAG = "waitlist_form"
internal const val WAITLIST_EMAIL_TAG = "waitlist_email"
