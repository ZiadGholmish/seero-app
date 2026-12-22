package eg.seero.feature.booking.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import eg.seero.core.common.result.AppError
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroFormField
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
import eg.seero.core.localization.generated.resources.account_name_invalid
import eg.seero.core.localization.generated.resources.booking_guest_name
import eg.seero.core.localization.generated.resources.booking_guest_phone
import eg.seero.core.localization.generated.resources.booking_guest_phone_invalid
import eg.seero.core.localization.generated.resources.booking_method_card
import eg.seero.core.localization.generated.resources.booking_method_card_note
import eg.seero.core.localization.generated.resources.booking_method_test
import eg.seero.core.localization.generated.resources.booking_method_test_badge
import eg.seero.core.localization.generated.resources.booking_method_test_note
import eg.seero.core.localization.generated.resources.booking_method_vf
import eg.seero.core.localization.generated.resources.booking_method_vf_note
import eg.seero.core.localization.generated.resources.booking_pay_attempts_exhausted
import eg.seero.core.localization.generated.resources.booking_pay_pickup_gone
import eg.seero.core.localization.generated.resources.booking_pay_price_changed
import eg.seero.core.localization.generated.resources.booking_pay_too_late
import eg.seero.core.localization.generated.resources.booking_pay_with
import eg.seero.core.localization.generated.resources.booking_payer_card_name
import eg.seero.core.localization.generated.resources.booking_payer_card_note
import eg.seero.core.localization.generated.resources.booking_payer_vf_number
import eg.seero.core.localization.generated.resources.error_payment_declined
import eg.seero.core.localization.generated.resources.error_title_payment
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.booking.presentation.PayerForm
import eg.seero.feature.booking.presentation.PaymentMethod
import org.jetbrains.compose.resources.stringResource

/*
 * The checkout's parts (HANDOFF screen 5, M3-M1): "Pay with", the two method rows, and the fields that go with the
 * picked method. Feature-internal: the held-seats screen is their only caller.
 */

/**
 * "Pay with", then one row per offered method ([methods], MV-M4: the server says which): the radio, a tinted icon disc
 * and the method's name over its note. Picked: `primaryContainer` ringed in `primary`, as a picked date row; otherwise
 * `surface` at `elevation.level1`. The disc tints are the prototype's: Vodafone Cash on `tertiaryContainer` in `error`
 * (the brand's red), card on `primaryContainer` in `primary`. Test cash (not in the prototype) is on
 * `secondaryContainer` in `secondary`, with a "Test" badge by its name: it moves no money.
 */
@Composable
internal fun PaymentMethods(
    methods: List<PaymentMethod>,
    selected: PaymentMethod,
    enabled: Boolean,
    onSelect: (PaymentMethod) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        Text(text = stringResource(Res.string.booking_pay_with), style = MaterialTheme.typography.titleMedium)
        Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            // A bounded list (at most three): a plain loop, keyed so a method dropped by a read moves no state.
            methods.forEach { method ->
                key(method) {
                    MethodRow(
                        look = method.look(),
                        selected = selected == method,
                        enabled = enabled,
                        onSelect = { onSelect(method) },
                        testTag = method.testTag,
                    )
                }
            }
        }
    }
}

private class MethodLook(
    val name: String,
    val note: String,
    val icon: SeeroIcons,
    val disc: Color,
    val tint: Color,
    /** A badge by the name: "Test" on test cash. */
    val badge: String? = null,
)

@Composable
private fun PaymentMethod.look(): MethodLook {
    val c = MaterialTheme.colorScheme
    return when (this) {
        PaymentMethod.VodafoneCash ->
            MethodLook(
                name = stringResource(Res.string.booking_method_vf),
                note = stringResource(Res.string.booking_method_vf_note),
                icon = SeeroIcons.Smartphone,
                disc = c.tertiaryContainer,
                tint = c.error,
            )
        PaymentMethod.Card ->
            MethodLook(
                name = stringResource(Res.string.booking_method_card),
                note = stringResource(Res.string.booking_method_card_note),
                icon = SeeroIcons.CreditCard,
                disc = c.primaryContainer,
                tint = c.primary,
            )
        PaymentMethod.TestCash ->
            MethodLook(
                name = stringResource(Res.string.booking_method_test),
                note = stringResource(Res.string.booking_method_test_note),
                icon = SeeroIcons.Payments,
                disc = c.secondaryContainer,
                tint = c.secondary,
                badge = stringResource(Res.string.booking_method_test_badge),
            )
    }
}

private val PaymentMethod.testTag: String
    get() =
        when (this) {
            PaymentMethod.VodafoneCash -> METHOD_VF_TAG
            PaymentMethod.Card -> METHOD_CARD_TAG
            PaymentMethod.TestCash -> METHOD_TEST_CASH_TAG
        }

@Composable
private fun MethodRow(
    look: MethodLook,
    selected: Boolean,
    enabled: Boolean,
    onSelect: () -> Unit,
    testTag: String,
) {
    val c = MaterialTheme.colorScheme
    val x = SeeroTheme.colors
    val shape = SeeroTheme.shapes.extraLarge
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (!selected) Modifier.seeroShadow(SeeroElevation.Level1, shape, x) else Modifier)
                .clip(shape)
                .background(if (selected) c.primaryContainer else c.surface)
                .then(if (selected) Modifier.border(SeeroBorder.selected, c.primary, shape) else Modifier)
                .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
                .testTag(testTag)
                .heightIn(min = SeeroSpacing.minTouch)
                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Radio(selected = selected, open = true)
        Box(
            modifier = Modifier.size(SeeroSize.methodDisc).clip(SeeroTheme.shapes.full).background(look.disc),
            contentAlignment = Alignment.Center,
        ) {
            // Decorative: the name beside it says which method this is.
            Icon(look.icon.filled(), contentDescription = null, tint = look.tint, modifier = Modifier.size(SeeroSize.iconMedium))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                Text(
                    text = look.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.onSurface,
                    modifier = Modifier.weight(1f, fill = false),
                )
                look.badge?.let { SeeroBadge(props = SeeroBadge.Props(text = it, tone = SeeroBadge.Tone.Quaternary)) }
            }
            Text(text = look.note, style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant)
        }
    }
}

/**
 * The fields of the picked method: Vodafone Cash asks the full name and the Vodafone Cash number; card asks the name
 * on the card and a mobile number (the payment needs one; the card itself is typed on the provider's page, said under
 * the fields); test cash asks the full name and a mobile number (the server takes a payer for every method, MV-B2).
 * Numbers stay left to right. Their errors show once a pay tap found them wrong ([showErrors]).
 */
@Composable
internal fun PayerFields(
    method: PaymentMethod,
    payer: PayerForm,
    showErrors: Boolean,
    enabled: Boolean,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    val card = method == PaymentMethod.Card
    val nameLabel =
        when (method) {
            PaymentMethod.Card -> Res.string.booking_payer_card_name
            PaymentMethod.VodafoneCash, PaymentMethod.TestCash -> Res.string.booking_guest_name
        }
    val phoneLabel =
        when (method) {
            PaymentMethod.VodafoneCash -> Res.string.booking_payer_vf_number
            PaymentMethod.Card, PaymentMethod.TestCash -> Res.string.booking_guest_phone
        }
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(nameLabel),
                    value = payer.name,
                    onValueChange = onNameChange,
                    enabled = enabled,
                    error = if (showErrors && !payer.nameValid) stringResource(Res.string.account_name_invalid) else null,
                    keyboard = SeeroFormField.Keyboard.Name,
                    testTag = PAYER_NAME_TAG,
                ),
        )
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(phoneLabel),
                    value = payer.phone,
                    onValueChange = onPhoneChange,
                    enabled = enabled,
                    error = if (showErrors && !payer.phoneValid) stringResource(Res.string.booking_guest_phone_invalid) else null,
                    support = if (card) stringResource(Res.string.booking_payer_card_note) else null,
                    supportIsHelp = card,
                    leftToRight = true,
                    keyboard = SeeroFormField.Keyboard.Phone,
                    imeAction = ImeAction.Done,
                    onImeAction = onDone,
                    testTag = PAYER_PHONE_TAG,
                ),
        )
    }
}

/**
 * The error sheet's words for a payment that did not start (ERR-M1), by code and reason: too little time left, the
 * pickup gone, the price moved (nothing charged), or the error's own.
 */
internal fun paymentErrorText(error: AppError): ErrorText {
    val api = error as? AppError.Api
    return when {
        api?.code == ApiErrorCodes.HOLD_EXPIRED -> ErrorText(Res.string.error_title_payment, Res.string.booking_pay_too_late)
        api?.reason == ApiErrorReasons.PICKUP_UNKNOWN -> ErrorText(Res.string.error_title_payment, Res.string.booking_pay_pickup_gone)
        api?.reason == ApiErrorReasons.PRICE_CHANGED -> ErrorText(Res.string.error_title_payment, Res.string.booking_pay_price_changed)
        api?.code == ApiErrorCodes.PAYMENT_DECLINED -> ErrorText(Res.string.error_title_payment, Res.string.error_payment_declined)
        else -> error.errorText()
    }
}

internal const val PAYMENT_ERROR_SHEET_TAG = "payment_error_sheet"

/**
 * What stays on the page after a failed try (ERR-M1: the failure itself is told in the error sheet, see
 * [paymentErrorText]): no tries are left, or the provider declined it at its page ([declined]). Announced as it
 * appears.
 */
@Composable
internal fun PaymentProblem(
    declined: Boolean,
    attemptsExhausted: Boolean = false,
) {
    val text =
        when {
            // Known from the refusal or from a HELD read without methods: said the same way either way.
            attemptsExhausted -> stringResource(Res.string.booking_pay_attempts_exhausted)
            declined -> stringResource(Res.string.error_payment_declined)
            else -> return
        }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.errorContainer)
                .padding(SeeroSpacing.md)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .testTag(PAYMENT_PROBLEM_TAG),
    )
}

/** For tests. */
internal const val METHOD_VF_TAG = "checkout_method_vf"
internal const val METHOD_CARD_TAG = "checkout_method_card"
internal const val METHOD_TEST_CASH_TAG = "checkout_method_test_cash"
internal const val PAYER_NAME_TAG = "checkout_payer_name"
internal const val PAYER_PHONE_TAG = "checkout_payer_phone"
internal const val PAYMENT_PROBLEM_TAG = "checkout_payment_problem"
