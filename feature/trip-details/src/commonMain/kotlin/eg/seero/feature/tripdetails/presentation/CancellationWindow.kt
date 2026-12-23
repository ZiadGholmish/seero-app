package eg.seero.feature.tripdetails.presentation

import eg.seero.feature.tripdetails.model.PolicyDto

/**
 * The free-cancellation window the trip page states (MS-M1), always the server's: staff set it in whole days in the
 * console (MS-B1), so a change there reaches the page with no app release. It is the window for a booking paid now; a
 * paid booking keeps the one it was sold with, and its own pages print that deadline as a date and time.
 */
internal sealed interface CancellationWindow {
    /** 0 days: no free cancellation. */
    data object None : CancellationWindow

    data class Days(
        val days: Int,
    ) : CancellationWindow

    /** An older server's window that is not whole days: said in hours rather than rounded to a promise it isn't. */
    data class Hours(
        val hours: Int,
    ) : CancellationWindow
}

/**
 * [PolicyDto.freeCancellationDays] when the server sends it; an older one (before MS-B1) sends only the hours, read as
 * days when they divide by 24. Null (nothing stated) when neither is there or a value is negative.
 */
internal fun PolicyDto.cancellationWindow(): CancellationWindow? {
    val days = freeCancellationDays
    val hours = freeCancellationHours
    return when {
        days != null -> windowOfDays(days)
        hours == null || hours < 0 -> null
        hours % HOURS_PER_DAY == 0 -> windowOfDays(hours / HOURS_PER_DAY)
        else -> CancellationWindow.Hours(hours)
    }
}

private fun windowOfDays(days: Int): CancellationWindow? =
    when {
        days < 0 -> null
        days == 0 -> CancellationWindow.None
        else -> CancellationWindow.Days(days)
    }

private const val HOURS_PER_DAY = 24
