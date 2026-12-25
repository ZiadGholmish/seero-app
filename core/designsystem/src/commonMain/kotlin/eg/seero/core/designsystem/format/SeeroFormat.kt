package eg.seero.core.designsystem.format

import androidx.compose.runtime.Composable
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.months_short
import eg.seero.core.localization.generated.resources.weekdays_short
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringArrayResource
import kotlin.math.round

/**
 * Product rules: prices in EGP, 24-hour times, Western digits (0-9) in BOTH languages.
 * Never use platform number/date formatters with the ar locale — they emit ٠١٢٣.
 *
 * The app's only formatter. Money arrives as the contract's `{ amount, amountPiastres, currency }`: exact piastres,
 * plus whole pounds for older apps; the client never does arithmetic on it, so these functions only format.
 */
object SeeroFormat {
    /** `Money.currency` in openapi.yaml is `const: EGP` today. */
    const val EGP = "EGP"
    private const val EGP_ARABIC = "ج.م"

    private const val DIGIT_GROUP = 3
    private const val SECONDS_PER_MINUTE = 60
    private const val TWO_DIGITS = 2

    /** U+2066 LEFT-TO-RIGHT ISOLATE … U+2069 POP DIRECTIONAL ISOLATE. */
    internal const val LTR_ISOLATE = "\u2066"
    internal const val POP_ISOLATE = "\u2069"

    /** `450 EGP` / `450 ج.م`; `6,300 EGP`. */
    fun egp(
        amount: Long,
        arabic: Boolean,
    ): String = money(amount, EGP, arabic)

    /**
     * Formats a whole-pound figure. A currency other than EGP is shown by its code rather than
     * guessed at, so a second currency is visible instead of mislabelled. A contract `Money` goes through the
     * piastre overload below instead (M3-M15), so a fractional price is never shown rounded.
     */
    fun money(
        amount: Long,
        currency: String,
        arabic: Boolean,
    ): String = "${grouped(amount)} ${currencyLabel(currency, arabic)}"

    private fun currencyLabel(
        currency: String,
        arabic: Boolean,
    ): String =
        when {
            currency != EGP -> currency
            arabic -> EGP_ARABIC
            else -> EGP
        }

    /**
     * A contract `Money` to the piastre (M6-M2 for a host's statement; every price, total and refund since M3-M15):
     * `1,250.50 EGP`, `450 EGP` (no `.00`), from [amountPiastres] when the server sent it, else the whole-pound
     * [amount] (a server before M3-B3b). The figure matches the server's `toPoundsLabel` (seero-be `common.format`):
     * Western digits, `,` thousands, two piastre digits only when they are not `00`. The pounds/piastres split is done on the digits, never by arithmetic on the
     * amount. A negative amount (a host who owes Seero) keeps its sign, isolated left to right so an Arabic line cannot
     * move the minus to the other side of the digits.
     */
    fun money(
        amount: Long,
        amountPiastres: Long?,
        currency: String,
        arabic: Boolean,
    ): String {
        val figure =
            if (amountPiastres == null) {
                grouped(amount)
            } else {
                val digits = amountPiastres.toString().removePrefix("-").padStart(PIASTRE_DIGITS + 1, '0')
                val pounds = grouped(digits.dropLast(PIASTRE_DIGITS).toLong())
                val piastres = digits.takeLast(PIASTRE_DIGITS)
                val sign = if (amountPiastres < 0) "-" else ""
                if (piastres == NO_PIASTRES) "$sign$pounds" else "$sign$pounds.$piastres"
            }
        // Only a negative figure needs the isolate: its minus is the one neutral character the bidi algorithm can move.
        val shown = if (figure.startsWith('-')) "$LTR_ISOLATE$figure$POP_ISOLATE" else figure
        return "$shown ${currencyLabel(currency, arabic)}"
    }

    /**
     * A percentage as the server sent it, up to two decimals and without a trailing `.0`: `15`, `12.5`, `7.25` (M6-M2:
     * Seero's commission). Western digits, hand-rolled like [rating]. Not money: nothing is computed from it.
     */
    fun percent(value: Double): String {
        val hundredths = round(value * HUNDREDTHS).toLong()
        val whole = hundredths / HUNDREDTHS
        val fraction = (hundredths % HUNDREDTHS).toString().padStart(PIASTRE_DIGITS, '0').trimEnd('0')
        return if (fraction.isEmpty()) whole.toString() else "$whole.$fraction"
    }

    private const val PIASTRE_DIGITS = 2
    private const val NO_PIASTRES = "00"
    private const val HUNDREDTHS = 100

    // Group the digits, not the sign: `-450` must not become `-,450`.
    private fun grouped(amount: Long): String {
        val digits = amount.toString().removePrefix("-")
        val grouped =
            digits
                .reversed()
                .chunked(DIGIT_GROUP)
                .joinToString(",")
                .reversed()
        return if (amount < 0) "-$grouped" else grouped
    }

    /**
     * A count shown as digits (MP-M4: a trip's likes): `12`, `1,234`. Western digits in Arabic too; grouped as [money]
     * groups, so a big count reads as a number rather than a code.
     */
    fun count(n: Int): String = grouped(n.toLong())

    fun time(t: LocalTime): String = "${t.hour.twoDigits()}:${t.minute.twoDigits()}"

    /**
     * `05:00 → 22:00`, wrapped in a left-to-right isolate. Inside an Arabic (RTL) line the bidi
     * algorithm would otherwise lay the two times out as `22:00 → 05:00` — times stay LTR in RTL.
     */
    fun timeRange(
        from: LocalTime,
        to: LocalTime,
    ) = "$LTR_ISOLATE${time(from)} → ${time(to)}$POP_ISOLATE"

    /** Countdown for the 15-minute seat hold: `14:59`. Negative input clamps to `00:00`. */
    fun countdown(secondsLeft: Int): String {
        val s = secondsLeft.coerceAtLeast(0)
        return "${(s / SECONDS_PER_MINUTE).twoDigits()}:${(s % SECONDS_PER_MINUTE).twoDigits()}"
    }

    private fun Int.twoDigits() = toString().padStart(TWO_DIGITS, '0')

    /**
     * A video's running time or play position (MV-M3), as players print it: `0:08`, `1:05`, `1:02:03` past the hour.
     * Negative input clamps to `0:00`. Wrapped in an LTR isolate, so it reads left to right inside Arabic.
     */
    fun duration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        val hours = s / SECONDS_PER_HOUR
        val minutes = (s % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
        val rest = (s % SECONDS_PER_MINUTE).toInt().twoDigits()
        val text = if (hours > 0) "$hours:${minutes.toInt().twoDigits()}:$rest" else "$minutes:$rest"
        return ltr(text)
    }

    private const val SECONDS_PER_HOUR = 3600

    /**
     * "Sat 17 Oct" / "السبت 17 أكتوبر". The day and month words come from `core:localization`
     * (`weekdays_short`, `months_short`), so the composition's language picks them; the digits are
     * Kotlin's, so they stay Western in Arabic.
     */
    @Composable
    fun date(d: LocalDate): String = date(d, dateNames())

    /**
     * [date] of a contract date still in its ISO form ("2026-12-21"); a value that is none is shown as it came.
     *
     * Every day on screen is written here, never taken from the contract's `dayLabel` (PX-M1): the server spells the Arabic
     * weekdays its own way («الاثنين», «الأحد» for «الاتنين», «الحد»), so one date read differently from page to page.
     */
    @Composable
    fun date(iso: String): String = runCatching { LocalDate.parse(iso) }.getOrNull()?.let { date(it) } ?: iso

    /** "Sat" / "السبت": the first line of a date card. */
    @Composable
    fun weekday(d: LocalDate): String = weekday(d, dateNames())

    /** "17 Oct" / "17 أكتوبر": the second line of a date card. */
    @Composable
    fun dayMonth(d: LocalDate): String = dayMonth(d, dateNames())

    /** "21 Sep 2026" / "21 سبتمبر 2026": a review's date. */
    @Composable
    fun dayMonthYear(d: LocalDate): String = dayMonthYear(d, dateNames())

    /** "Sep 2026" / "سبتمبر 2026": when a host joined (M4-M10), where the day says nothing. */
    @Composable
    fun monthYear(d: LocalDate): String = monthYear(d, dateNames())

    // Pure cores, so the arithmetic is tested without a composition. Both languages put the parts in
    // the same order (weekday, day, month, year), so the order lives here and only the words are
    // translated. Until the arrays load (compose-resources reads them asynchronously on some
    // platforms) the names are empty, and the ISO date is shown rather than an index failure.
    internal fun date(
        d: LocalDate,
        names: DateNames,
    ): String = if (names.isComplete) "${weekday(d, names)} ${dayMonth(d, names)}" else d.toString()

    internal fun weekday(
        d: LocalDate,
        names: DateNames,
    ): String = names.weekdays.getOrNull(d.dayOfWeek.ordinal) ?: d.toString()

    /**
     * The day and its month are joined by a no-break space, so a line that wraps never leaves the
     * month alone on the next line ("… الحد 11" / "أكتوبر", M4-M1a review #11). The weekday may still
     * wrap away from them: it reads fine on its own.
     */
    internal fun dayMonth(
        d: LocalDate,
        names: DateNames,
    ): String = names.months.getOrNull(d.monthNumber - 1)?.let { "${d.dayOfMonth}$NO_BREAK_SPACE$it" } ?: d.toString()

    internal fun dayMonthYear(
        d: LocalDate,
        names: DateNames,
    ): String = if (names.isComplete) "${dayMonth(d, names)} ${d.year}" else d.toString()

    /** Joined by a no-break space, like [dayMonth], so the year never wraps away from its month. */
    internal fun monthYear(
        d: LocalDate,
        names: DateNames,
    ): String =
        names.months
            .getOrNull(d.monthNumber - 1)
            ?.takeIf { names.isComplete }
            ?.let { "$it$NO_BREAK_SPACE${d.year}" } ?: d.toString()

    /** Weekday names Monday first (ISO order), month names January first. */
    internal data class DateNames(
        val weekdays: List<String>,
        val months: List<String>,
    ) {
        val isComplete get() = weekdays.size == DAYS_IN_WEEK && months.size == MONTHS_IN_YEAR
    }

    @Composable
    private fun dateNames() =
        DateNames(
            weekdays = stringArrayResource(Res.array.weekdays_short),
            months = stringArrayResource(Res.array.months_short),
        )

    private const val DAYS_IN_WEEK = 7
    private const val NO_BREAK_SPACE = '\u00A0'
    private const val MONTHS_IN_YEAR = 12

    /**
     * A review average with one decimal: `4.8`, `5.0`. Hand-rolled, like [money], because a platform
     * formatter in Arabic would print `٤٫٨`.
     */
    fun rating(value: Double): String {
        val tenths = round(value * TENTHS).toLong()
        return "${tenths / TENTHS}.${tenths % TENTHS}"
    }

    private const val TENTHS = 10

    /**
     * Wraps server text that must read left to right inside an Arabic line, e.g. the trip's
     * `durationLabel` "05:00 → 22:00": the same isolates as [timeRange], for times that arrive
     * already formatted.
     */
    fun ltr(text: String): String = "$LTR_ISOLATE$text$POP_ISOLATE"

    /** Booking reference, e.g. BHR-7K4Q. Uppercase, no 0/O or 1/I so it survives being read aloud. */
    const val REF_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
}
