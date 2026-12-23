package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.common.text.codePointLength
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.feature.booking.data.BookingRepository
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingGuideDto
import eg.seero.feature.booking.model.GuideReportReason
import eg.seero.feature.booking.model.ReportBookingGuideRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** "Report <guide>" while open (MGV-M1): the guide, the reason picked, the note, and a refusal said inside the sheet. */
internal data class GuideReportSheet(
    val guide: BookingGuideDto,
    val reason: String? = null,
    val note: String = "",
    val sending: Boolean = false,
    val problem: GuideReportProblem? = null,
) {
    /** In characters as a person counts them (an emoji is one), as the server's limit is meant. */
    val noteLength: Int get() = note.trim().codePointLength()
    val noteTooLong: Boolean get() = noteLength > GuideReportReason.NOTE_MAX
    val canSend: Boolean get() = reason != null && !noteTooLong && !sending
}

/** Why a report did not go, from the error's code and reason only. */
internal sealed interface GuideReportProblem {
    /** CONFLICT `GUIDE_REPORT_TOO_EARLY`: the date has not ended yet (a multi-day trip still on, say). */
    data object TooEarly : GuideReportProblem

    /** CONFLICT `GUIDE_REPORT_OPEN`: this account's earlier report about the guide on this date is still with staff. */
    data object AlreadyOpen : GuideReportProblem

    /** NOT_FOUND / FORBIDDEN: the guide did not work this date, or the booking cannot report one (not paid, called off). */
    data object NotAllowed : GuideReportProblem

    data class Failed(
        val error: AppError,
    ) : GuideReportProblem
}

/**
 * "Report this guide" on a booking's details (MGV-M1, `listMyBookingGuides` + `reportMyBookingGuide`), on the details' own
 * state ([ui], [BookingConfirmedViewModel]'s one `StateFlow`), kept out of the view model as [DateChangeFlow] is.
 *
 * The guides are read only for a paid booking whose date (its last day) is today or past by the server-corrected clock:
 * the server answers an empty list before the date ends, so asking for an upcoming ticket would only add a round trip on
 * the way to the bus. A read that fails offers nothing and keeps what was offered. They are read again with the booking
 * and after every report, sent or refused, so `reported` follows the server.
 */
internal class GuideReportFlow(
    private val ref: String,
    private val repository: BookingRepository,
    private val scope: CoroutineScope,
    private val ui: MutableStateFlow<BookingConfirmedUiState>,
) {
    private var readJob: Job? = null
    private var sendJob: Job? = null

    /** The booking the list was last asked for, to read it again after a report. */
    private var booking: BookingDto? = null

    fun load(booking: BookingDto) {
        this.booking = booking
        if (booking.ticketState !in REPORTABLE) {
            readJob?.cancel()
            ui.update { it.copy(guides = emptyList()) }
            return
        }
        readJob?.cancel()
        readJob =
            scope.launch {
                val today = repository.ticketClock(ref).toLocalDateTime(CAIRO).date
                if (booking.ticketState == TicketState.Confirmed && (booking.returnDate ?: booking.date) > today) {
                    ui.update { it.copy(guides = emptyList()) }
                    return@launch
                }
                val guides = (repository.bookingGuides(ref) as? AppResult.Success)?.data ?: return@launch
                ui.update { it.copy(guides = guides) }
            }
    }

    /** "Report <name>": the sheet for one guide not reported yet. Offline it is disabled, never queued (MO-M3). */
    fun open(guideId: String) {
        val state = ui.value
        if (state.offline || state.guideReport != null) return
        val guide = state.guides.firstOrNull { it.id == guideId && !it.reported } ?: return
        ui.update { it.copy(guideReport = GuideReportSheet(guide)) }
    }

    fun selectReason(reason: String) = updateSheet { if (it.sending) it else it.copy(reason = reason, problem = null) }

    fun setNote(note: String) = updateSheet { if (it.sending) it else it.copy(note = note, problem = null) }

    /** Back, a swipe, Cancel: closed unless a report is on its way. */
    fun dismiss() {
        val sheet = ui.value.guideReport ?: return
        if (sheet.sending) return
        ui.update { it.copy(guideReport = null) }
    }

    fun send() {
        val state = ui.value
        if (state.offline) return
        val sheet = state.guideReport ?: return
        val reason = sheet.reason ?: return
        if (!sheet.canSend) return
        updateSheet { it.copy(sending = true, problem = null) }
        val request = ReportBookingGuideRequest(sheet.guide.id, reason, sheet.note.trim().ifEmpty { null })
        sendJob =
            scope.launch {
                when (val result = repository.reportGuide(ref, request)) {
                    // Filed: the server said so, so the guide reads as reported at once, before the list is read again.
                    is AppResult.Success ->
                        ui.update { s ->
                            s.copy(
                                guideReport = null,
                                guides = s.guides.map { if (it.id == sheet.guide.id) it.copy(reported = true) else it },
                            )
                        }
                    is AppResult.Failure -> updateSheet { it.copy(sending = false, problem = problemOf(result.error)) }
                }
                // Sent or refused, the server's list is the truth (an earlier report may be open, or the guide gone).
                booking?.let(::load)
            }
    }

    private fun problemOf(error: AppError): GuideReportProblem {
        val api = error as? AppError.Api ?: return GuideReportProblem.Failed(error)
        return when {
            api.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.GUIDE_REPORT_TOO_EARLY -> GuideReportProblem.TooEarly
            api.code == ApiErrorCodes.CONFLICT && api.reason == ApiErrorReasons.GUIDE_REPORT_OPEN -> GuideReportProblem.AlreadyOpen
            api.code == ApiErrorCodes.NOT_FOUND || api.code == ApiErrorCodes.FORBIDDEN -> GuideReportProblem.NotAllowed
            else -> GuideReportProblem.Failed(error)
        }
    }

    private fun updateSheet(change: (GuideReportSheet) -> GuideReportSheet) {
        ui.update { state -> state.guideReport?.let { state.copy(guideReport = change(it)) } ?: state }
    }

    private companion object {
        /** Only a paid booking may report the guide of its date (`listMyBookingGuides` refuses any other). */
        val REPORTABLE = setOf(TicketState.Confirmed, TicketState.Completed)
        val CAIRO = TimeZone.of("Africa/Cairo")
    }
}
