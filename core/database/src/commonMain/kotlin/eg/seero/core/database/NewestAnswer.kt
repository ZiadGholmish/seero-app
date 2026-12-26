package eg.seero.core.database

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Instant

/*
 * Which of the answers kept about one booking to believe (ML-M3). Its details, its My trips row and its boarding code are
 * read apart, so staff or another phone moving it leaves them telling different things. Each carries when the server last
 * confirmed it: **where they contradict each other the later one is right**, and an older answer never hides, replaces or
 * removes a newer one. `Date` headers have whole seconds, so seconds are compared; within one second the times do not tell,
 * and the details win over the row, a booking over a code. Pure functions, so the features' in-memory stores follow the
 * same rule in their tests.
 */

/**
 * The booking to show: its [details] (they say more), unless its My trips [row] was confirmed later and has it on another
 * bus or day, or no longer (or only now) a ticket.
 */
fun newestBooking(
    details: StoredDetail?,
    row: StoredDetail?,
): StoredDetail? =
    when {
        details == null -> row
        row == null || !details.booking.contradicts(row.booking) -> details
        else -> latestAnswer(details, row)
    }

/** The last word on the booking, whether or not the two agree: what a code is judged by. */
fun latestAnswer(
    details: StoredDetail?,
    row: StoredDetail?,
): StoredDetail? =
    when {
        details == null -> row
        row == null -> details
        else -> if (row.fetchedAt.epochSeconds > details.fetchedAt.epochSeconds) row else details
    }

/** Whether the two put the booking on different buses or days, or only one of them has it as a ticket. */
internal fun StoredBooking.contradicts(other: StoredBooking): Boolean {
    if (onAnotherBusThan(other)) return true
    val day = departureDayOf(json)
    val otherDay = departureDayOf(other.json)
    if (day != null && otherDay != null && day != otherDay) return true
    // A trip that has run is no contradiction: its details still say the most about it.
    return (status == CONFIRMED) != (other.status == CONFIRMED) && COMPLETED !in setOf(status, other.status)
}

/** Told by `departureId` only when both have one: a booking kept before MPC-B2 has none, which is not a move. */
private fun StoredBooking.onAnotherBusThan(other: StoredBooking): Boolean {
    val bus = departureIdOf(json)
    val otherBus = departureIdOf(other.json)
    return bus != null && otherBus != null && bus != otherBus
}

/**
 * Whether the booking as kept says this code boards nobody (any more): it is no ticket, or it stands on another day by an
 * answer not older than the code. A code confirmed later than both is newer than the move they do not know of.
 */
fun StoredTicketCode.outdatedBy(
    details: StoredDetail?,
    row: StoredDetail?,
): Boolean {
    val booking = latestAnswer(details, row) ?: return false
    if (booking.booking.status != CONFIRMED) return true
    val bookedDay = departureDayOf(booking.booking.json)
    return bookedDay != null && day != null && bookedDay != day && !confirmedAfter(booking.fetchedAt)
}

/**
 * Whether the booking went from the bus of [before] to that of [after], another one of the same day, since this code was
 * confirmed. The codes of both look alike (a move to another day shows in the code's [day], [outdatedBy]), so only the
 * change itself tells; a code confirmed between the two answers may be either's, and goes: it is fetched again, while the
 * wrong one would be refused at the bus.
 */
fun StoredTicketCode.leftOnAnotherBus(
    before: StoredDetail?,
    after: StoredDetail?,
): Boolean =
    before != null &&
        after != null &&
        before.booking.onAnotherBusThan(after.booking) &&
        departureDayOf(before.booking.json) == departureDayOf(after.booking.json) &&
        !confirmedAfter(after.fetchedAt)

/** The Cairo day it boards on; null when `validFrom` does not parse. */
val StoredTicketCode.day: LocalDate?
    get() = boardingDayOf(validFrom)

/**
 * The day a code boards on, as written in its [validFrom], which the server sends with Cairo's own offset. Not worked out
 * from the instant: a phone whose time zone rules predate Egypt's summer time would get the day before.
 */
fun boardingDayOf(validFrom: String): LocalDate? = instantOrNull(validFrom)?.let { LocalDate.parse(validFrom.substringBefore('T')) }

/**
 * When a code just answered was confirmed: [serverTime] (its `Date`), else the phone's [now] corrected by the [skew] an
 * answer told. With neither, as the one [kept], else long ago: a time guessed from the phone's clock alone, hours fast,
 * would beat every real answer.
 */
fun codeConfirmedAt(
    serverTime: Instant?,
    now: Instant,
    skew: Duration?,
    kept: StoredTicketCode?,
): Instant = serverTime ?: skew?.let { now + it } ?: kept?.checkedAt ?: Instant.fromEpochMilliseconds(0)

/** [StoredTicketCode.skew] if an answer told it: exactly zero is what a code kept without knowing has. */
val StoredTicketCode.knownSkew: Duration?
    get() = skew.takeIf { it != Duration.ZERO }

internal fun StoredTicketCode.confirmedAfter(at: Instant): Boolean = checkedAt.epochSeconds > at.epochSeconds

internal fun instantOrNull(text: String): Instant? =
    try {
        Instant.parse(text)
    } catch (_: IllegalArgumentException) {
        null
    }

/** openapi `Booking.status` of a paid booking with a bus ahead: the only one with a boarding code. */
internal const val CONFIRMED = "CONFIRMED"

/** openapi `Booking.status` of a paid booking whose trip has run. */
private const val COMPLETED = "COMPLETED"

/** The trips' calendar (openapi: dates are Cairo days), so a day does not move with the phone. */
internal val TRIPS_TIME_ZONE = TimeZone.of("Africa/Cairo")
