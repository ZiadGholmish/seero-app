package eg.seero.feature.booking.presentation

import eg.seero.core.database.boardingDayOf
import eg.seero.feature.booking.model.TicketCodeDto
import kotlin.time.Instant

/**
 * Where [code] stands at [serverNow] (the server-corrected clock, MO-M2), by openapi `TicketCode`'s window: it boards only
 * while `validFrom ≤ now < validUntil`. Before its day it is still shown, saying the day it boards ([BoardingCode.Shown]
 * with `validOn`), never as boarding now; from `validUntil` it boards nobody and is not shown ([BoardingCode.Unavailable]).
 * A window that does not parse is shown as the server sent it: the server only serves a code inside or before its day.
 */
internal fun boardingAt(
    code: TicketCodeDto,
    saved: Boolean,
    serverNow: Instant,
    // MU-M1: a kept code shown because this build was refused keeps saying so as its window moves on.
    updateRequired: Boolean = false,
): BoardingCode {
    val from = parse(code.validFrom)
    val until = parse(code.validUntil)
    return when {
        until != null && serverNow >= until -> BoardingCode.Unavailable
        from != null && serverNow < from ->
            BoardingCode.Shown(
                code,
                saved,
                validOn = boardingDayOf(code.validFrom),
                updateRequired = updateRequired,
            )
        else -> BoardingCode.Shown(code, saved, updateRequired = updateRequired)
    }
}

/**
 * The next moment [shown] changes by the clock alone: its day starting (`validFrom`, while it says "valid on"), or ending
 * (`validUntil`); null when its window does not parse.
 */
internal fun nextBoardingChange(shown: BoardingCode.Shown): Instant? =
    if (shown.validOn != null) parse(shown.code.validFrom) else parse(shown.code.validUntil)

private fun parse(text: String): Instant? =
    try {
        Instant.parse(text)
    } catch (_: IllegalArgumentException) {
        null
    }
