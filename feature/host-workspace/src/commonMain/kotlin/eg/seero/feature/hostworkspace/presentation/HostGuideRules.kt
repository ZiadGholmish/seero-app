package eg.seero.feature.hostworkspace.presentation

import eg.seero.core.common.phone.PhoneNumbers
import eg.seero.feature.hostworkspace.data.GuideQuery
import eg.seero.feature.hostworkspace.model.GuideAssignmentKind
import eg.seero.feature.hostworkspace.model.GuideAssignmentStatus
import eg.seero.feature.hostworkspace.model.GuideReportReason
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostDepartureStatus
import eg.seero.feature.hostworkspace.model.HostGuideAssignmentDto
import eg.seero.feature.hostworkspace.presentation.components.CAIRO
import eg.seero.feature.hostworkspace.presentation.components.cairoDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/*
 * The rules of a date's guides list (HG-M1), as the web's `guides.ts` (MG-W1) has them, plus the MGP-B1 / MGV-B1
 * additions: what each row shows and offers. Pure, so the view model and its tests share them.
 */

/** A row's status as it stands now: [GuideAssignmentStatus], or `OTHER` for a value this build does not know (ended). */
internal const val GUIDE_STATUS_OTHER = "OTHER"

/**
 * A PENDING request past its `expiresAt` no longer counts on the server at once, but its row reads EXPIRED only when the
 * sweep runs (up to 5 minutes later, MG-B2): shown expired here already, with no Remove.
 */
internal fun HostGuideAssignmentDto.shownStatus(now: Instant): String =
    when {
        status !in GuideAssignmentStatus.KNOWN -> GUIDE_STATUS_OTHER
        status == GuideAssignmentStatus.PENDING &&
            expiresAt
                ?.let(
                    ::parseInstant,
                )?.let { it <= now } == true -> GuideAssignmentStatus.EXPIRED
        else -> status
    }

/** One row of the list, with what it offers. */
internal data class GuideRow(
    val assignment: HostGuideAssignmentDto,
    val shownStatus: String,
    val canRemove: Boolean,
    /** OWN only: a SEERO request is asked again from the Seero guides list, at the rate then. */
    val canAskAgain: Boolean,
    val canRate: Boolean,
    /** The reasons a report may give, empty when it can't be reported. */
    val reportReasons: List<String>,
) {
    /** Pending (not lapsed) or accepted: the guide holds the date. */
    val isLiveRow: Boolean get() = shownStatus == GuideAssignmentStatus.PENDING || shownStatus == GuideAssignmentStatus.ACCEPTED
}

/** What a date's day and times say about it, read once per list. */
internal class DateFacts(
    val open: Boolean,
    val cancelled: Boolean,
    /** The server says the trip is back (`ended`), or it is COMPLETED; from an older server, the last day has passed in Cairo. */
    val ended: Boolean,
    /** When the bus leaves (Cairo), null if the date's times can't be read. */
    val start: Instant?,
    /** The bus has left: the server refuses a removal from then on (DEPARTURE_NOT_OPEN), so none is offered. */
    val started: Boolean = false,
) {
    /**
     * A guide may be asked (or asked again, or picked from the Seero list): the date is open and the bus has not left.
     * The server refuses an ask on a started date with DEPARTURE_NOT_OPEN, so none is offered from then on.
     */
    val canAsk: Boolean get() = open && !started
}

internal fun HostDepartureDto.facts(now: Instant): DateFacts {
    val day = runCatching { LocalDate.parse(date) }.getOrNull()
    val time = runCatching { LocalTime.parse(trip.departTime) }.getOrNull()
    val start = if (day != null && time != null) LocalDateTime(day, time).toInstant(CAIRO) else null
    val today = cairoDate(now)
    // HG-M1 #2: the server's `ended` (MGP-B3) knows a multi-day date's last day and its return time; an older server sends
    // none, and the day after the last day (or the first, without `lastDay`) stands in.
    val lastDay = lastDay?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: day
    return DateFacts(
        open = status == HostDepartureStatus.OPEN,
        cancelled = status == HostDepartureStatus.CANCELLED,
        ended = status == HostDepartureStatus.COMPLETED || (ended ?: (lastDay != null && today > lastDay)),
        start = start,
        started = start != null && now >= start,
    )
}

/**
 * The list as the card shows it: who holds the date first (accepted, then pending), then the history, each group in the
 * server's order (newest first).
 */
internal fun guideRows(
    assignments: List<HostGuideAssignmentDto>,
    facts: DateFacts,
    now: Instant,
): List<GuideRow> {
    // Each guide's latest request on the date (the server lists newest first): only that one may be asked again.
    val latest = assignments.distinctBy { it.guide.id }.map { it.id }.toSet()
    return assignments
        .map { a ->
            val shown = a.shownStatus(now)
            val live = shown == GuideAssignmentStatus.PENDING || shown == GuideAssignmentStatus.ACCEPTED
            GuideRow(
                assignment = a,
                shownStatus = shown,
                canRemove = live && !facts.started,
                canAskAgain = facts.canAsk && !live && a.id in latest && a.kind == GuideAssignmentKind.OWN,
                canRate = shown == GuideAssignmentStatus.ACCEPTED && facts.ended && !facts.cancelled && a.ratingEditable(now),
                reportReasons = reportReasons(a, shown, facts, now),
            )
        }.sortedBy { row ->
            when (row.shownStatus) {
                GuideAssignmentStatus.ACCEPTED -> 0
                GuideAssignmentStatus.PENDING -> 1
                else -> 2
            }
        }
}

/** No rating yet, or one still inside its `editableUntil`. */
private fun HostGuideAssignmentDto.ratingEditable(now: Instant): Boolean =
    rating?.let { r -> parseInstant(r.editableUntil)?.let { now < it } ?: false } ?: true

/**
 * MGV-B1: the guide of an ACCEPTED row once the date has ended (any reason); a guide who left an accepted date late (removed
 * by the host or withdrew at most [LATE_LEAVE_WINDOW] before the start), once it has started, for NO_SHOW or LATE only.
 */
private fun reportReasons(
    a: HostGuideAssignmentDto,
    shown: String,
    facts: DateFacts,
    now: Instant,
): List<String> {
    if (facts.cancelled) return emptyList()
    return when (shown) {
        GuideAssignmentStatus.ACCEPTED -> if (facts.ended) GuideReportReason.ALL else emptyList()
        GuideAssignmentStatus.WITHDRAWN, GuideAssignmentStatus.REMOVED -> {
            val start = facts.start ?: return emptyList()
            val ended = a.endedAt?.let(::parseInstant) ?: return emptyList()
            val wasAccepted = a.respondedAt != null
            if (wasAccepted && now >= start && ended >= start - LATE_LEAVE_WINDOW) {
                GuideReportReason.LATE_LEAVE
            } else {
                emptyList()
            }
        }
        else -> emptyList()
    }
}

/** MGV-B1 `guide.report.late-leave-window`. */
private val LATE_LEAVE_WINDOW = 24.hours

// ---------- what the host types ----------

/** Why the search field can't be looked up. */
internal enum class GuideQueryProblem { Required, Invalid }

/**
 * What the host typed, read as exactly one of `lookupGuide`'s parameters (the web's `readGuideSearch`): an Egyptian
 * mobile number, or an invite code (any case, spaces and a dash allowed). Anything else is refused before a lookup is
 * spent (the route is rate-limited per host).
 */
internal fun readGuideQuery(raw: String): Result<GuideQuery> {
    val text = raw.trim()
    if (text.isEmpty()) return Result.failure(GuideQueryError(GuideQueryProblem.Required))
    val phone = PhoneNumbers.normalizeMobile(text)
    if (PhoneNumbers.isEgyptianMobile(phone)) return Result.success(GuideQuery.Phone(phone))
    val code =
        text
            .map(::westernDigit)
            .filterNot { it.isWhitespace() || it == '-' }
            .joinToString("")
            .uppercase()
    if (INVITE_CODE.matches(code)) return Result.success(GuideQuery.Code(code))
    return Result.failure(GuideQueryError(GuideQueryProblem.Invalid))
}

internal class GuideQueryError(
    val problem: GuideQueryProblem,
) : IllegalArgumentException(problem.name)

/** A guide's invite code (`GuideProfile.inviteCode`): six of 2-9 and A-Z without I and O. */
private val INVITE_CODE = Regex("^[2-9A-HJ-NP-Z]{6}$")

/**
 * The fee the host typed, in piastres (the contract's `feePiastres`): Western or Arabic-Indic digits, pounds with up to
 * two decimals after a `.` or `,` (or the Arabic decimal mark). Null when blank (no fee). This reads input; no amount
 * the server sent is ever computed on (rule 7). [Result.failure] when it is not an amount, or is zero.
 */
internal fun readFeePiastres(raw: String): Result<Long?> {
    val text =
        raw
            .trim()
            .map(::westernDigit)
            .joinToString("")
            .replace(ARABIC_DECIMAL, '.')
            .replace(',', '.')
    if (text.isEmpty()) return Result.success(null)
    val match = FEE.matchEntire(text) ?: return Result.failure(IllegalArgumentException("not an amount"))
    val pounds = match.groupValues[1].toLong()
    val piastres =
        match.groupValues[2]
            .padEnd(PIASTRE_DIGITS, '0')
            .ifEmpty { "00" }
            .toLong()
    val total = pounds * PIASTRES_PER_POUND + piastres
    return if (total < 1) Result.failure(IllegalArgumentException("zero")) else Result.success(total)
}

/** Up to 7 digits of pounds (far above any day's fee; the server checks its own maximum). */
private val FEE = Regex("^([0-9]{1,7})(?:\\.([0-9]{1,2}))?$")
private const val PIASTRE_DIGITS = 2
private const val PIASTRES_PER_POUND = 100L
private const val ARABIC_DECIMAL = '٫'

private fun westernDigit(c: Char): Char =
    when (c) {
        in '٠'..'٩' -> '0' + (c - '٠')
        in '۰'..'۹' -> '0' + (c - '۰')
        else -> c
    }
