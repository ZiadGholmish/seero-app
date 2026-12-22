package eg.seero.feature.guide.presentation

import eg.seero.core.common.phone.PhoneNumbers
import eg.seero.feature.guide.model.ApplicationLimits
import eg.seero.feature.guide.model.GuidePayoutRequest
import eg.seero.feature.guide.model.PayoutMethod

/** The two payout fields a refusal can be about, in the form's order. */
internal enum class PayoutField {
    Holder,
    Details,
    ;

    companion object {
        /**
         * The field a payout refusal's `violations[].field` names, by its last segment: `holderName` here, and
         * `payout.holderName` once the server names fields from the rules it shares with the application. The method is
         * the details' too, as it decides their shape. Null for a path the page has no field for: the refusal is then
         * shown as it is, as on the application page.
         */
        fun of(path: String): PayoutField? =
            when (path.substringAfterLast('.')) {
                HOLDER -> Holder
                DETAILS, METHOD -> Details
                else -> null
            }

        private const val HOLDER = "holderName"
        private const val DETAILS = "details"
        private const val METHOD = "method"
    }
}

/**
 * Where Seero pays a guide, as typed (the application's and the payout page's fields). [details] is the full IBAN or
 * InstaPay address: it lives only in this in-memory state (never saved state, never a log; [toString] hides it) and is
 * cleared once sent.
 *
 * The checks are the server's own (openapi `submitMyGuideApplication`, seero-be `PayoutDetails`), ERR-M1: an IBAN's
 * check digits and InstaPay's format too, not only its length. The server names no field when it refuses one of these
 * (a domain rule has no `violations`), so a value it would refuse is caught here, where the field can be marked.
 */
internal data class PayoutForm(
    val method: String = PayoutMethod.IBAN,
    val holder: String = "",
    val details: String = "",
) {
    val holderInvalid: Boolean get() = holder.trim().length !in 1..ApplicationLimits.MAX_HOLDER

    val detailsInvalid: Boolean
        get() {
            val value = sentDetails
            if (value.isEmpty() || value.length > ApplicationLimits.MAX_DETAILS) return true
            return when (method) {
                PayoutMethod.IBAN -> !isEgyptianIban(value)
                else -> !isInstaPay(value)
            }
        }

    val valid: Boolean get() = !holderInvalid && !detailsInvalid

    /** Trimmed, with Arabic-Indic digits from an Arabic keyboard as Western ones (the server reads only those). */
    private val sentDetails: String get() = PhoneNumbers.westernDigits(details.trim())

    fun toRequest(): GuidePayoutRequest = GuidePayoutRequest(method = method, holderName = holder.trim(), details = sentDetails)

    override fun toString(): String = "PayoutForm(method=$method)"

    private companion object {
        /** `EG` and 27 digits once spaces and dashes are gone. */
        val IBAN = Regex("^EG[0-9]{27}$")
        val HANDLE = Regex("^[a-z0-9._-]{2,64}@instapay$")
        val SEPARATORS = Regex("[\\s-]")

        /** ISO 13616's check: the first four characters moved to the end, letters as 10–35, the number mod 97 is 1. */
        const val IBAN_MOD = 97
        const val IBAN_REMAINDER = 1
        const val IBAN_PREFIX = 4
        const val LETTER_BASE = 10
        const val DECIMAL = 10

        fun isEgyptianIban(value: String): Boolean {
            val iban = value.replace(SEPARATORS, "").uppercase()
            return IBAN.matches(iban) && checksumHolds(iban)
        }

        /** The number has 31 digits, too long for a Long: its remainder is carried digit by digit instead. */
        fun checksumHolds(iban: String): Boolean {
            val rearranged = iban.substring(IBAN_PREFIX) + iban.take(IBAN_PREFIX)
            var remainder = 0
            rearranged.forEach { c ->
                val digits = if (c.isLetter()) (c - 'A' + LETTER_BASE).toString() else c.toString()
                digits.forEach { d -> remainder = (remainder * DECIMAL + (d - '0')) % IBAN_MOD }
            }
            return remainder == IBAN_REMAINDER
        }

        /** `name@instapay` (any case), or the Egyptian mobile InstaPay is linked to (spaces and dashes allowed). */
        fun isInstaPay(value: String): Boolean =
            HANDLE.matches(value.lowercase()) || PhoneNumbers.isEgyptianMobile(value.replace(SEPARATORS, ""))
    }
}
