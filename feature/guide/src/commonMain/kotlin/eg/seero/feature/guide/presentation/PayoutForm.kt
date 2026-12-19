package eg.seero.feature.guide.presentation

import eg.seero.feature.guide.model.ApplicationLimits
import eg.seero.feature.guide.model.GuidePayoutRequest
import eg.seero.feature.guide.model.PayoutMethod

/**
 * Where Seero pays a guide, as typed (the application's and the payout page's fields). [details] is the full IBAN or
 * InstaPay address: it lives only in this in-memory state (never saved state, never a log; [toString] hides it) and is
 * cleared once sent. The checks are light, the server's are the answer (the IBAN's check digits, InstaPay's format).
 */
internal data class PayoutForm(
    val method: String = PayoutMethod.IBAN,
    val holder: String = "",
    val details: String = "",
) {
    val holderInvalid: Boolean get() = holder.trim().length !in 1..ApplicationLimits.MAX_HOLDER

    val detailsInvalid: Boolean
        get() {
            val value = details.trim()
            if (value.isEmpty() || value.length > ApplicationLimits.MAX_DETAILS) return true
            // An Egyptian IBAN: EG and 27 digits, spaces allowed (openapi `submitMyGuideApplication`).
            return method == PayoutMethod.IBAN && !IBAN.matches(value.filterNot { it.isWhitespace() }.uppercase())
        }

    val valid: Boolean get() = !holderInvalid && !detailsInvalid

    fun toRequest(): GuidePayoutRequest = GuidePayoutRequest(method = method, holderName = holder.trim(), details = details.trim())

    override fun toString(): String = "PayoutForm(method=$method)"

    private companion object {
        val IBAN = Regex("^EG[0-9]{27}$")
    }
}
