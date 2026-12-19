package eg.seero.feature.guide.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import eg.seero.core.designsystem.components.SeeroFilterChip
import eg.seero.core.designsystem.components.SeeroFormField
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.guide_payout_holder
import eg.seero.core.localization.generated.resources.guide_payout_holder_invalid
import eg.seero.core.localization.generated.resources.guide_payout_iban
import eg.seero.core.localization.generated.resources.guide_payout_iban_help
import eg.seero.core.localization.generated.resources.guide_payout_iban_invalid
import eg.seero.core.localization.generated.resources.guide_payout_instapay
import eg.seero.core.localization.generated.resources.guide_payout_instapay_help
import eg.seero.core.localization.generated.resources.guide_payout_instapay_invalid
import eg.seero.core.localization.generated.resources.guide_payout_method_iban
import eg.seero.core.localization.generated.resources.guide_payout_method_instapay
import eg.seero.core.localization.generated.resources.guide_payout_secure
import eg.seero.feature.guide.model.ApplicationLimits
import eg.seero.feature.guide.model.PayoutMethod
import eg.seero.feature.guide.presentation.PayoutForm
import org.jetbrains.compose.resources.stringResource

/** What the payout fields show and take: the application's and the payout page's. */
internal class PayoutFieldsState(
    val form: PayoutForm,
    val holderInvalid: Boolean,
    val detailsInvalid: Boolean,
    val enabled: Boolean,
)

internal class PayoutFieldsActions(
    val onMethod: (String) -> Unit = {},
    val onHolder: (String) -> Unit = {},
    val onDetails: (String) -> Unit = {},
)

/**
 * Bank account (IBAN) or InstaPay, the name on the account, and the IBAN or InstaPay address. The value reads left to
 * right in Arabic too; it is never shown back once saved (the server returns it masked).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PayoutFields(
    state: PayoutFieldsState,
    actions: PayoutFieldsActions,
    modifier: Modifier = Modifier,
) {
    val form = state.form
    val iban = form.method == PayoutMethod.IBAN
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.gutter)) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        ) {
            SeeroFilterChip(
                label = stringResource(Res.string.guide_payout_method_iban),
                selected = iban,
                onClick = { if (state.enabled) actions.onMethod(PayoutMethod.IBAN) },
                modifier = Modifier.testTag(PAYOUT_IBAN_TAG),
            )
            SeeroFilterChip(
                label = stringResource(Res.string.guide_payout_method_instapay),
                selected = form.method == PayoutMethod.INSTAPAY,
                onClick = { if (state.enabled) actions.onMethod(PayoutMethod.INSTAPAY) },
                modifier = Modifier.testTag(PAYOUT_INSTAPAY_TAG),
            )
        }
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(Res.string.guide_payout_holder),
                    value = form.holder,
                    onValueChange = actions.onHolder,
                    enabled = state.enabled,
                    error =
                        if (state.holderInvalid) {
                            stringResource(
                                Res.string.guide_payout_holder_invalid,
                                ApplicationLimits.MAX_HOLDER,
                            )
                        } else {
                            null
                        },
                    keyboard = SeeroFormField.Keyboard.Name,
                    testTag = PAYOUT_HOLDER_TAG,
                ),
        )
        SeeroFormField(
            props =
                SeeroFormField.Props(
                    label = stringResource(if (iban) Res.string.guide_payout_iban else Res.string.guide_payout_instapay),
                    value = form.details,
                    onValueChange = actions.onDetails,
                    enabled = state.enabled,
                    support = stringResource(if (iban) Res.string.guide_payout_iban_help else Res.string.guide_payout_instapay_help),
                    supportIsHelp = true,
                    error =
                        when {
                            !state.detailsInvalid -> null
                            iban -> stringResource(Res.string.guide_payout_iban_invalid)
                            else -> stringResource(Res.string.guide_payout_instapay_invalid)
                        },
                    leftToRight = true,
                    // An IBAN is letters and digits, an InstaPay address an email-like name: neither autocorrected.
                    keyboard = if (iban) SeeroFormField.Keyboard.Code else SeeroFormField.Keyboard.Email,
                    testTag = PAYOUT_DETAILS_TAG,
                ),
        )
        Text(
            text = stringResource(Res.string.guide_payout_secure),
            style = MaterialTheme.typography.bodySmall,
            color = SeeroTheme.colors.onSurfaceSecondary,
        )
    }
}

internal const val PAYOUT_IBAN_TAG = "guide_payout_iban"
internal const val PAYOUT_INSTAPAY_TAG = "guide_payout_instapay"
internal const val PAYOUT_HOLDER_TAG = "guide_payout_holder"
internal const val PAYOUT_DETAILS_TAG = "guide_payout_details"
