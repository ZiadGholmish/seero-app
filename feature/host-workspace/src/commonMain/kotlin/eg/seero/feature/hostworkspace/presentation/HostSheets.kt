package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import eg.seero.core.designsystem.components.SeeroBottomSheet
import eg.seero.core.designsystem.components.SeeroBottomSheetContent
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.designsystem.components.SeeroStepper
import eg.seero.core.designsystem.components.rememberSyncedText
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.host_broadcast_confirm
import eg.seero.core.localization.generated.resources.host_broadcast_confirm_pickup
import eg.seero.core.localization.generated.resources.host_broadcast_confirm_title
import eg.seero.core.localization.generated.resources.host_broadcast_counter
import eg.seero.core.localization.generated.resources.host_broadcast_everyone
import eg.seero.core.localization.generated.resources.host_broadcast_how
import eg.seero.core.localization.generated.resources.host_broadcast_message
import eg.seero.core.localization.generated.resources.host_broadcast_no_recipients
import eg.seero.core.localization.generated.resources.host_broadcast_not_open
import eg.seero.core.localization.generated.resources.host_broadcast_once
import eg.seero.core.localization.generated.resources.host_broadcast_rejected
import eg.seero.core.localization.generated.resources.host_broadcast_required
import eg.seero.core.localization.generated.resources.host_broadcast_send
import eg.seero.core.localization.generated.resources.host_broadcast_title
import eg.seero.core.localization.generated.resources.host_broadcast_to
import eg.seero.core.localization.generated.resources.host_broadcast_too_long
import eg.seero.core.localization.generated.resources.host_broadcast_too_soon
import eg.seero.core.localization.generated.resources.host_broadcast_too_soon_unknown
import eg.seero.core.localization.generated.resources.host_cancel
import eg.seero.core.localization.generated.resources.host_edit
import eg.seero.core.localization.generated.resources.host_manual_add
import eg.seero.core.localization.generated.resources.host_manual_check_list
import eg.seero.core.localization.generated.resources.host_manual_confirm_title
import eg.seero.core.localization.generated.resources.host_manual_fewer
import eg.seero.core.localization.generated.resources.host_manual_intro
import eg.seero.core.localization.generated.resources.host_manual_key_reused
import eg.seero.core.localization.generated.resources.host_manual_locale
import eg.seero.core.localization.generated.resources.host_manual_more
import eg.seero.core.localization.generated.resources.host_manual_name
import eg.seero.core.localization.generated.resources.host_manual_name_missing
import eg.seero.core.localization.generated.resources.host_manual_name_too_long
import eg.seero.core.localization.generated.resources.host_manual_no_seats
import eg.seero.core.localization.generated.resources.host_manual_not_open
import eg.seero.core.localization.generated.resources.host_manual_note
import eg.seero.core.localization.generated.resources.host_manual_note_hint
import eg.seero.core.localization.generated.resources.host_manual_note_review
import eg.seero.core.localization.generated.resources.host_manual_paid
import eg.seero.core.localization.generated.resources.host_manual_paid_hint
import eg.seero.core.localization.generated.resources.host_manual_party
import eg.seero.core.localization.generated.resources.host_manual_phone
import eg.seero.core.localization.generated.resources.host_manual_phone_hint
import eg.seero.core.localization.generated.resources.host_manual_phone_invalid
import eg.seero.core.localization.generated.resources.host_manual_pickup
import eg.seero.core.localization.generated.resources.host_manual_pickup_missing
import eg.seero.core.localization.generated.resources.host_manual_rejected
import eg.seero.core.localization.generated.resources.host_manual_retry_safe
import eg.seero.core.localization.generated.resources.host_manual_review
import eg.seero.core.localization.generated.resources.host_manual_title
import eg.seero.core.localization.generated.resources.host_manual_what
import eg.seero.core.localization.generated.resources.host_mark_paid
import eg.seero.core.localization.generated.resources.host_mark_paid_body
import eg.seero.core.localization.generated.resources.host_mark_paid_title
import eg.seero.core.localization.generated.resources.host_paid
import eg.seero.core.localization.generated.resources.host_pickup_bookings
import eg.seero.core.localization.generated.resources.host_pickup_gone
import eg.seero.core.localization.generated.resources.host_seats_count
import eg.seero.core.localization.generated.resources.host_unpaid
import eg.seero.core.localization.generated.resources.note_counter
import eg.seero.core.localization.generated.resources.note_too_long
import eg.seero.core.localization.generated.resources.settings_language_arabic
import eg.seero.core.localization.generated.resources.settings_language_english
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.hostworkspace.model.HostDeparturePickupDto
import eg.seero.feature.hostworkspace.presentation.components.PickupChoices
import eg.seero.feature.hostworkspace.presentation.components.PickupOption
import eg.seero.feature.hostworkspace.presentation.components.cairoTime
import eg.seero.feature.hostworkspace.presentation.components.pickupLine
import eg.seero.feature.hostworkspace.presentation.components.pickupPlace
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Host mode's sheets (M5-M1; bottom sheets, not dialogs, user decision 2026-10-14). Each is drawn in a real sheet on
 * screen ([inSheet]) or as the sheet's inside for the screenshot tests, which cannot draw a second window.
 */
@Composable
internal fun HostSheet(
    inSheet: Boolean,
    props: SeeroBottomSheet.Props,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (inSheet) SeeroBottomSheet(props = props, content = content) else SeeroBottomSheetContent(props, content = content)
}

/** MK-M1: the date's pickups for a sheet (its manifest's `pickups`) and the date, for a time past midnight. */
internal class SheetPickups(
    val list: List<HostDeparturePickupDto> = emptyList(),
    val date: LocalDate? = null,
)

internal class BroadcastActions(
    val onMessage: (String) -> Unit = {},
    /** MK-M1: one pickup's travellers, or (null) everyone. */
    val onPickup: (String?) -> Unit = {},
    val onReview: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onSend: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/**
 * The broadcast (M5-B2), in two steps so a message never goes by accident: write it, then read it back with who gets
 * it and send. The date's bookings count is [bookings]; the server reaches its CONFIRMED travellers, one per phone.
 */
@Composable
internal fun BroadcastSheet(
    form: BroadcastForm,
    dayLabel: String,
    bookings: Int,
    actions: BroadcastActions,
    inSheet: Boolean = true,
    pickups: SheetPickups = SheetPickups(),
) {
    val confirming = form.step == BroadcastStep.Confirm
    val props =
        SeeroBottomSheet.Props(
            title = stringResource(if (confirming) Res.string.host_broadcast_confirm_title else Res.string.host_broadcast_title),
            onDismiss = actions.onDismiss,
            actions =
                listOf(
                    if (confirming) {
                        SeeroBottomSheet.Action(
                            stringResource(Res.string.host_broadcast_send),
                            onClick = actions.onSend,
                            loading = form.sending,
                            // Pressing again cannot help until the time comes or the date changes: the server would refuse.
                            enabled = form.problem.allowsResend(),
                            testTag = BROADCAST_SEND_TAG,
                        )
                    } else {
                        SeeroBottomSheet.Action(
                            stringResource(Res.string.host_manual_review),
                            onClick = actions.onReview,
                            testTag = BROADCAST_REVIEW_TAG,
                        )
                    },
                ),
            cancel =
                if (confirming) {
                    SeeroBottomSheet.Action(stringResource(Res.string.host_edit), onClick = actions.onEdit, enabled = !form.sending)
                } else {
                    SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = actions.onDismiss)
                },
            dismissible = !form.sending,
        )
    HostSheet(inSheet, props) {
        if (confirming) {
            Text(
                text = form.message.trim(),
                // The host's own words, in whichever language they wrote: their direction, not the app's.
                style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Content),
                color = MaterialTheme.colorScheme.onSurface,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(
                            SeeroTheme.shapes.large,
                        ).background(SeeroTheme.colors.surfaceLow)
                        .padding(SeeroSpacing.md),
            )
            // MK-M1: to one pickup's travellers, the confirm names it and its own count.
            val to = form.pickupId?.let { id -> pickups.list.firstOrNull { it.pickup.id == id } }
            if (to != null) {
                SheetLine(stringResource(Res.string.host_broadcast_confirm_pickup, pickupPlace(to.pickup), dayLabel, to.bookings))
            } else {
                SheetLine(stringResource(Res.string.host_broadcast_confirm, dayLabel, bookings))
            }
            SheetLine(stringResource(Res.string.host_broadcast_once))
        } else {
            SheetLine(stringResource(Res.string.host_broadcast_how))
            BroadcastAudience(form, bookings, pickups, actions.onPickup)
            MessageField(form, actions.onMessage)
        }
        form.problem?.let { SheetProblem(broadcastProblemText(it)) }
    }
}

/**
 * MK-M1: who the message goes to on a trip with several pickups: everyone, or one pickup's travellers. A pickup nobody
 * boards at is offered but disabled: the server would answer NO_RECIPIENTS.
 */
@Composable
private fun BroadcastAudience(
    form: BroadcastForm,
    bookings: Int,
    pickups: SheetPickups,
    onPickup: (String?) -> Unit,
) {
    if (pickups.list.size < 2) return
    val everyone =
        PickupOption(
            id = null,
            title = stringResource(Res.string.host_broadcast_everyone),
            detail = pluralStringResource(Res.plurals.host_pickup_bookings, bookings, bookings),
        )
    val options =
        listOf(everyone) +
            pickups.list.map {
                PickupOption(
                    id = it.pickup.id,
                    title = pickupLine(it.pickup, pickups.date),
                    detail = pluralStringResource(Res.plurals.host_pickup_bookings, it.bookings, it.bookings),
                    enabled = it.bookings > 0,
                )
            }
    PickupChoices(
        label = stringResource(Res.string.host_broadcast_to),
        options = options,
        selectedId = form.pickupId,
        onSelect = onPickup,
        enabled = !form.sending,
    )
}

/** A multi-line message box with its counter, drawn like the review page's text box. */
@Composable
private fun MessageField(
    form: BroadcastForm,
    onMessage: (String) -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val length = form.message.trim().length
    val tooLong = length > HostDepartureViewModel.BROADCAST_MAX
    val label = stringResource(Res.string.host_broadcast_message)
    val shape = SeeroTheme.shapes.medium
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = SeeroTheme.colors.onSurfaceSecondary)
        // Not the view model's text as is: it comes back a frame late, which threw the cursor on iOS (see SyncedText).
        val message = rememberSyncedText(form.message, onMessage)
        BasicTextField(
            value = message.value,
            onValueChange = message.onValueChange,
            enabled = !form.sending,
            minLines = MESSAGE_MIN_LINES,
            maxLines = MESSAGE_MAX_LINES,
            cursorBrush = SolidColor(c.primary),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface, textDirection = TextDirection.Content),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .semantics {
                        contentDescription = label
                        if (tooLong) error(label)
                    }.testTag(BROADCAST_MESSAGE_TAG),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .clip(shape)
                        .background(c.surface)
                        .border(if (tooLong) SeeroBorder.selected else SeeroBorder.hairline, if (tooLong) c.error else c.outline, shape)
                        .padding(SeeroSpacing.lg),
                ) { inner() }
            },
        )
        Text(
            // Isolated left to right, or in Arabic the spaces round the slash swap the numbers ("600 / 72"), RTL-M1.
            text = SeeroFormat.ltr(stringResource(Res.string.host_broadcast_counter, length, HostDepartureViewModel.BROADCAST_MAX)),
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = if (tooLong) c.onErrorContainer else c.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private fun BroadcastProblem?.allowsResend(): Boolean =
    this !is BroadcastProblem.TooSoon && this != BroadcastProblem.NotOpen && this != BroadcastProblem.NoRecipients

@Composable
private fun broadcastProblemText(problem: BroadcastProblem): String =
    when (problem) {
        BroadcastProblem.Required -> stringResource(Res.string.host_broadcast_required)
        BroadcastProblem.TooLong -> stringResource(Res.string.host_broadcast_too_long, HostDepartureViewModel.BROADCAST_MAX)
        is BroadcastProblem.TooSoon ->
            problem.at?.let { stringResource(Res.string.host_broadcast_too_soon, SeeroFormat.ltr(cairoTime(it))) }
                ?: stringResource(Res.string.host_broadcast_too_soon_unknown)
        BroadcastProblem.NoRecipients -> stringResource(Res.string.host_broadcast_no_recipients)
        BroadcastProblem.NotOpen -> stringResource(Res.string.host_broadcast_not_open)
        BroadcastProblem.Rejected -> stringResource(Res.string.host_broadcast_rejected, HostDepartureViewModel.BROADCAST_MAX)
        BroadcastProblem.PickupGone -> stringResource(Res.string.host_pickup_gone)
        is BroadcastProblem.Other -> problem.error.localizedMessage()
    }

internal class ManualActions(
    val onName: (String) -> Unit = {},
    val onPhone: (String) -> Unit = {},
    val onParty: (Int) -> Unit = {},
    val onPaid: (Boolean) -> Unit = {},
    val onLocale: (String) -> Unit = {},
    val onNote: (String) -> Unit = {},
    /** MK-M1: where the guest boards. */
    val onPickup: (String) -> Unit = {},
    val onReview: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onAdd: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/**
 * A manual booking (M5-B3): a booking the host took outside the app. Filled in, read back, then added; one
 * `Idempotency-Key` per opening (the view model's). After IDEMPOTENCY_KEY_REUSED only "Check the list" is offered.
 */
@Composable
internal fun ManualBookingSheet(
    form: ManualForm,
    dayLabel: String,
    actions: ManualActions,
    inSheet: Boolean = true,
    pickups: SheetPickups = SheetPickups(),
) {
    val reviewing = form.step == ManualStep.Review
    val primary =
        when {
            !form.canAdd ->
                SeeroBottomSheet.Action(
                    stringResource(Res.string.host_manual_check_list),
                    onClick = actions.onDismiss,
                    testTag = MANUAL_CHECK_LIST_TAG,
                )
            reviewing ->
                SeeroBottomSheet.Action(
                    stringResource(Res.string.host_manual_add),
                    onClick = actions.onAdd,
                    loading = form.sending,
                    testTag = MANUAL_ADD_TAG,
                )
            else ->
                SeeroBottomSheet.Action(
                    stringResource(Res.string.host_manual_review),
                    onClick = actions.onReview,
                    testTag = MANUAL_REVIEW_TAG,
                )
        }
    val cancel =
        when {
            !form.canAdd -> null
            reviewing -> SeeroBottomSheet.Action(stringResource(Res.string.host_edit), onClick = actions.onEdit, enabled = !form.sending)
            else -> SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = actions.onDismiss)
        }
    val props =
        SeeroBottomSheet.Props(
            title = stringResource(if (reviewing) Res.string.host_manual_confirm_title else Res.string.host_manual_title),
            onDismiss = actions.onDismiss,
            actions = listOf(primary),
            cancel = cancel,
            dismissible = !form.sending,
        )
    HostSheet(inSheet, props) {
        if (reviewing) ManualReview(form, pickups) else ManualFields(form, dayLabel, actions, pickups)
        form.problem?.let { SheetProblem(manualProblemText(it)) }
    }
}

@Composable
private fun ColumnScope.ManualFields(
    form: ManualForm,
    dayLabel: String,
    actions: ManualActions,
    pickups: SheetPickups,
) {
    SheetLine(stringResource(Res.string.host_manual_intro, dayLabel))
    SeeroFormField(
        props =
            SeeroFormField.Props(
                label = stringResource(Res.string.host_manual_name),
                value = form.name,
                onValueChange = actions.onName,
                enabled = !form.sending,
                error =
                    when {
                        !form.checked -> null
                        form.nameMissing -> stringResource(Res.string.host_manual_name_missing)
                        form.nameTooLong -> stringResource(Res.string.host_manual_name_too_long, ManualForm.NAME_MAX)
                        else -> null
                    },
                keyboard = SeeroFormField.Keyboard.Name,
                testTag = MANUAL_NAME_TAG,
            ),
    )
    SeeroFormField(
        props =
            SeeroFormField.Props(
                label = stringResource(Res.string.host_manual_phone),
                value = form.phone,
                onValueChange = actions.onPhone,
                enabled = !form.sending,
                leadingIcon = SeeroIcons.Smartphone,
                support = stringResource(Res.string.host_manual_phone_hint),
                supportIsHelp = true,
                error = if (form.checked && form.phoneInvalid) stringResource(Res.string.host_manual_phone_invalid) else null,
                leftToRight = true,
                keyboard = SeeroFormField.Keyboard.Phone,
                imeAction = ImeAction.Done,
                testTag = MANUAL_PHONE_TAG,
            ),
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Text(
            text = stringResource(Res.string.host_manual_party),
            style = MaterialTheme.typography.labelLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
            modifier = Modifier.weight(1f),
        )
        SeeroStepper(
            props =
                SeeroStepper.Props(
                    value = form.partySize,
                    canDecrease = form.partySize > 1 && !form.sending,
                    canIncrease = form.partySize < ManualForm.PARTY_MAX && !form.sending,
                    decreaseLabel = stringResource(Res.string.host_manual_fewer),
                    increaseLabel = stringResource(Res.string.host_manual_more),
                    valueDescription = pluralStringResource(Res.plurals.host_seats_count, form.partySize, form.partySize),
                    onDecrease = { actions.onParty(form.partySize - 1) },
                    onIncrease = { actions.onParty(form.partySize + 1) },
                ),
        )
    }
    // MK-M1: where the guest boards, on a trip with several pickups (the server takes an only one by itself).
    if (pickups.list.size > 1) {
        PickupChoices(
            label = stringResource(Res.string.host_manual_pickup),
            options = pickups.list.map { PickupOption(id = it.pickup.id, title = pickupLine(it.pickup, pickups.date)) },
            selectedId = form.pickupId,
            onSelect = { id -> id?.let(actions.onPickup) },
            enabled = !form.sending,
            error = if (form.checked && form.pickupMissing) stringResource(Res.string.host_manual_pickup_missing) else null,
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SeeroSize.touchTarget)
                .toggleable(value = form.paid, enabled = !form.sending, role = Role.Switch, onValueChange = actions.onPaid)
                .testTag(MANUAL_PAID_TAG),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                stringResource(Res.string.host_manual_paid),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                stringResource(Res.string.host_manual_paid_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = form.paid, onCheckedChange = null, enabled = !form.sending)
    }
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        Text(
            stringResource(Res.string.host_manual_locale),
            style = MaterialTheme.typography.labelLarge,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            GUEST_LOCALES.forEachIndexed { index, (tag, name) ->
                SegmentedButton(
                    selected = form.locale == tag,
                    onClick = { actions.onLocale(tag) },
                    enabled = !form.sending,
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = GUEST_LOCALES.size),
                    colors =
                        SegmentedButtonDefaults.colors(
                            activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            inactiveContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                    modifier = Modifier.heightIn(min = SeeroSize.touchTarget),
                ) { Text(stringResource(name), style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
    // MN-M1: what the guest asked for; the manifest shows it on the guest's row, as a booker's note.
    SeeroFormField(
        props =
            SeeroFormField.Props(
                label = stringResource(Res.string.host_manual_note),
                value = form.note,
                onValueChange = actions.onNote,
                enabled = !form.sending,
                placeholder = stringResource(Res.string.host_manual_note_hint),
                counter = stringResource(Res.string.note_counter, form.noteLength, ManualForm.NOTE_MAX),
                error = if (form.noteTooLong) stringResource(Res.string.note_too_long, ManualForm.NOTE_MAX) else null,
                imeAction = ImeAction.Default,
                minLines = MANUAL_NOTE_LINES,
                testTag = MANUAL_NOTE_TAG,
            ),
    )
}

@Composable
private fun ColumnScope.ManualReview(
    form: ManualForm,
    pickups: SheetPickups,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.md),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        ReviewFact(stringResource(Res.string.host_manual_name), form.name.trim())
        ReviewFact(stringResource(Res.string.host_manual_phone), SeeroFormat.ltr(form.normalizedPhone))
        ReviewFact(
            stringResource(Res.string.host_manual_party),
            pluralStringResource(Res.plurals.host_seats_count, form.partySize, form.partySize),
        )
        form.pickupId
            ?.let { id -> pickups.list.firstOrNull { it.pickup.id == id } }
            ?.let { ReviewFact(stringResource(Res.string.host_manual_pickup), pickupLine(it.pickup, pickups.date)) }
        ReviewFact(
            stringResource(Res.string.host_manual_paid),
            stringResource(if (form.paid) Res.string.host_paid else Res.string.host_unpaid),
        )
        val language = GUEST_LOCALES.firstOrNull { it.first == form.locale }?.second
        language?.let { ReviewFact(stringResource(Res.string.host_manual_locale), stringResource(it)) }
        // A note is up to 500 characters: under the facts, the panel's whole width, not squeezed into a half.
        form.cleanNote?.let { note ->
            Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Text(
                    stringResource(Res.string.host_manual_note_review),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    note,
                    style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag(MANUAL_NOTE_REVIEW_TAG),
                )
            }
        }
    }
    SheetLine(stringResource(Res.string.host_manual_what))
}

@Composable
private fun ReviewFact(
    label: String,
    value: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun manualProblemText(problem: ManualProblem): String =
    when (problem) {
        ManualProblem.NoSeats -> stringResource(Res.string.host_manual_no_seats)
        ManualProblem.NotOpen -> stringResource(Res.string.host_manual_not_open)
        ManualProblem.Rejected -> stringResource(Res.string.host_manual_rejected)
        ManualProblem.RetrySafe -> stringResource(Res.string.host_manual_retry_safe)
        ManualProblem.KeyReused -> stringResource(Res.string.host_manual_key_reused)
        ManualProblem.PickupGone -> stringResource(Res.string.host_pickup_gone)
        is ManualProblem.Other -> problem.error.localizedMessage()
    }

internal class MarkPaidActions(
    val onConfirm: () -> Unit = {},
    val onDismiss: () -> Unit = {},
)

/** Recording that a manual booking's guest has now paid the host (`markManualBookingPaid`): Seero's commission is then due. */
@Composable
internal fun MarkPaidSheet(
    form: MarkPaidForm,
    actions: MarkPaidActions,
    inSheet: Boolean = true,
) {
    val props =
        SeeroBottomSheet.Props(
            title = stringResource(Res.string.host_mark_paid_title),
            onDismiss = actions.onDismiss,
            actions =
                listOf(
                    SeeroBottomSheet.Action(
                        stringResource(Res.string.host_mark_paid),
                        onClick = actions.onConfirm,
                        loading = form.sending,
                        testTag = MARK_PAID_CONFIRM_TAG,
                    ),
                ),
            cancel = SeeroBottomSheet.Action(stringResource(Res.string.host_cancel), onClick = actions.onDismiss, enabled = !form.sending),
            dismissible = !form.sending,
        )
    HostSheet(inSheet, props) {
        SheetLine(stringResource(Res.string.host_mark_paid_body, form.name, SeeroFormat.ltr(form.ref)))
        form.error?.let { SheetProblem(it.localizedMessage()) }
    }
}

@Composable
internal fun SheetLine(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = SeeroTheme.colors.onSurfaceSecondary)
}

@Composable
internal fun SheetProblem(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(SeeroSpacing.md)
                .semantics { liveRegion = LiveRegionMode.Assertive },
    )
}

/** The guest's language for messages about the booking: Arabic first, as everywhere. */
private val GUEST_LOCALES =
    listOf(
        "ar" to Res.string.settings_language_arabic,
        "en" to Res.string.settings_language_english,
    )

private const val MESSAGE_MIN_LINES = 4
private const val MESSAGE_MAX_LINES = 8

/** The manual booking's note box (MN-M1): room for a line or two before it grows. */
private const val MANUAL_NOTE_LINES = 3

internal const val BROADCAST_MESSAGE_TAG = "host_broadcast_message"
internal const val BROADCAST_REVIEW_TAG = "host_broadcast_review"
internal const val BROADCAST_SEND_TAG = "host_broadcast_send"
internal const val MANUAL_NAME_TAG = "host_manual_name"
internal const val MANUAL_PHONE_TAG = "host_manual_phone"
internal const val MANUAL_PAID_TAG = "host_manual_paid"
internal const val MANUAL_NOTE_TAG = "host_manual_note"
internal const val MANUAL_NOTE_REVIEW_TAG = "host_manual_note_review"
internal const val MANUAL_REVIEW_TAG = "host_manual_review"
internal const val MANUAL_ADD_TAG = "host_manual_add"
internal const val MANUAL_CHECK_LIST_TAG = "host_manual_check_list"
internal const val MARK_PAID_CONFIRM_TAG = "host_mark_paid_confirm"
