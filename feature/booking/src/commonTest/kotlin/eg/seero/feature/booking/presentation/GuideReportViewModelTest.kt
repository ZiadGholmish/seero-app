package eg.seero.feature.booking.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.FakeConnectivity
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.booking.data.BookingFixtures
import eg.seero.feature.booking.data.FakeBookingRepository
import eg.seero.feature.booking.model.BookingGuideDto
import eg.seero.feature.booking.model.GuideReportReason
import eg.seero.feature.booking.model.GuideReportReceiptDto
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * "Report this guide" on a booking's details (MGV-M1): when the guides are read, the sheet, the send and every refusal by
 * code and reason, and the list read again after each report.
 */
class GuideReportViewModelTest {
    private val menna = BookingGuideDto(id = "g1", name = "Menna Hassan")
    private val omar = BookingGuideDto(id = "g2", name = "Omar Nabil", reported = true)

    private fun repository(
        status: String = "COMPLETED",
        guides: () -> List<BookingGuideDto> = { listOf(menna, omar) },
    ) = FakeBookingRepository(
        bookingByRef = { AppResult.Success(BookingFixtures.heldBooking(status = status)) },
        bookingGuides = { AppResult.Success(guides()) },
        reportGuide = { _, request -> AppResult.Success(receipt(request.guideId, request.reason)) },
    )

    private fun receipt(
        guideId: String,
        reason: String,
    ) = GuideReportReceiptDto(id = "r1", guideId = guideId, reason = reason, status = "OPEN", createdAt = "2026-10-11T09:00:00Z")

    @Test
    fun `a past paid booking's details read the guides - the confirmation after paying does not`() =
        runViewModelTest {
            val repo = repository()
            val details = BookingConfirmedViewModel(REF, repo)
            advanceUntilIdle()
            assertEquals(listOf(menna, omar), details.uiState.value.guides)

            val paidRepo = repository(status = "CONFIRMED")
            BookingConfirmedViewModel(REF, paidRepo, offersCancel = false)
            advanceUntilIdle()
            assertTrue(paidRepo.guideReads.isEmpty())
        }

    @Test
    fun `an upcoming ticket asks for no guides - nor a booking that is not paid`() =
        runViewModelTest {
            // The day before the booking's 10 October by the server's clock.
            val upcoming = repository(status = "CONFIRMED").apply { ticketClock = { Instant.parse("2026-10-09T10:00:00Z") } }
            BookingConfirmedViewModel(REF, upcoming)
            advanceUntilIdle()
            assertTrue(upcoming.guideReads.isEmpty())

            val cancelled = repository(status = "CANCELLED")
            val vm = BookingConfirmedViewModel(REF, cancelled)
            advanceUntilIdle()
            assertTrue(cancelled.guideReads.isEmpty())
            assertTrue(
                vm.uiState.value.guides
                    .isEmpty(),
            )
        }

    @Test
    fun `a reported guide opens no sheet - another opens it on no reason`() =
        runViewModelTest {
            val vm = BookingConfirmedViewModel(REF, repository())
            advanceUntilIdle()

            vm.openGuideReport(omar.id)
            assertNull(vm.uiState.value.guideReport)

            vm.openGuideReport(menna.id)
            val sheet = assertNotNull(vm.uiState.value.guideReport)
            assertEquals(menna, sheet.guide)
            assertNull(sheet.reason)
            assertTrue(!sheet.canSend, "a reason first")
        }

    @Test
    fun `send - the reason and the trimmed note - closes the sheet - the guide reads as reported - the list is read again`() =
        runViewModelTest {
            var reported = false
            val repo = repository(guides = { listOf(menna.copy(reported = reported), omar) })
            repo.reportGuide = { _, request ->
                reported = true
                AppResult.Success(receipt(request.guideId, request.reason))
            }
            val vm = BookingConfirmedViewModel(REF, repo)
            advanceUntilIdle()
            vm.openGuideReport(menna.id)
            vm.selectGuideReportReason(GuideReportReason.LATE)
            vm.setGuideReportNote("  An hour late.  ")

            vm.sendGuideReport()
            advanceUntilIdle()

            val (ref, request) = repo.guideReports.single()
            assertEquals(REF, ref)
            assertEquals(menna.id, request.guideId)
            assertEquals("LATE", request.reason)
            assertEquals("An hour late.", request.note)
            assertNull(vm.uiState.value.guideReport)
            assertTrue(
                vm.uiState.value.guides
                    .first { it.id == menna.id }
                    .reported,
            )
            assertEquals(2, repo.guideReads.size, "read with the booking, then again after the report")
        }

    @Test
    fun `a blank note is sent as none - one over the limit cannot be sent`() =
        runViewModelTest {
            val repo = repository()
            val vm = BookingConfirmedViewModel(REF, repo)
            advanceUntilIdle()
            vm.openGuideReport(menna.id)
            vm.selectGuideReportReason(GuideReportReason.OTHER)
            vm.setGuideReportNote("x".repeat(GuideReportReason.NOTE_MAX + 1))
            assertTrue(
                vm.uiState.value.guideReport!!
                    .noteTooLong,
            )
            vm.sendGuideReport()
            advanceUntilIdle()
            assertTrue(repo.guideReports.isEmpty())

            vm.setGuideReportNote("   ")
            vm.sendGuideReport()
            advanceUntilIdle()
            assertNull(
                repo.guideReports
                    .single()
                    .second.note,
            )
        }

    @Test
    fun `refusals are said inside the sheet by code and reason - and the list is read again`() =
        runViewModelTest {
            val cases =
                listOf(
                    apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.GUIDE_REPORT_OPEN) to GuideReportProblem.AlreadyOpen,
                    apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.GUIDE_REPORT_TOO_EARLY) to GuideReportProblem.TooEarly,
                    apiError(ApiErrorCodes.NOT_FOUND) to GuideReportProblem.NotAllowed,
                    apiError(ApiErrorCodes.FORBIDDEN) to GuideReportProblem.NotAllowed,
                )
            cases.forEach { (error, expected) ->
                val repo = repository()
                repo.reportGuide = { _, _ -> AppResult.Failure(error) }
                val vm = BookingConfirmedViewModel(REF, repo)
                advanceUntilIdle()
                vm.openGuideReport(menna.id)
                vm.selectGuideReportReason(GuideReportReason.SAFETY)

                vm.sendGuideReport()
                advanceUntilIdle()

                val sheet = assertNotNull(vm.uiState.value.guideReport, "the sheet stays: the refusal is said in it")
                assertEquals(expected, sheet.problem)
                assertTrue(!sheet.sending)
                assertEquals(2, repo.guideReads.size)
            }
        }

    @Test
    fun `an unmapped code or no signal is shown as the error - the server's message never`() =
        runViewModelTest {
            val repo = repository()
            repo.reportGuide = { _, _ -> AppResult.Failure(AppError.Network) }
            val vm = BookingConfirmedViewModel(REF, repo)
            advanceUntilIdle()
            vm.openGuideReport(menna.id)
            vm.selectGuideReportReason(GuideReportReason.NO_SHOW)
            vm.sendGuideReport()
            advanceUntilIdle()

            assertEquals(
                AppError.Network,
                assertIs<GuideReportProblem.Failed>(
                    vm.uiState.value.guideReport
                        ?.problem,
                ).error,
            )
        }

    @Test
    fun `offline the sheet neither opens nor sends`() =
        runViewModelTest {
            val connectivity = FakeConnectivity(online = true)
            val repo = repository()
            val vm = BookingConfirmedViewModel(REF, repo, connectivity = connectivity)
            advanceUntilIdle()
            vm.openGuideReport(menna.id)
            vm.selectGuideReportReason(GuideReportReason.LATE)
            connectivity.goOffline()
            advanceUntilIdle()

            vm.sendGuideReport()
            advanceUntilIdle()
            assertTrue(repo.guideReports.isEmpty())

            vm.dismissGuideReport()
            vm.openGuideReport(menna.id)
            assertNull(vm.uiState.value.guideReport)
        }

    @Test
    fun `a failed read of the guides offers none`() =
        runViewModelTest {
            val repo = repository()
            repo.bookingGuides = { AppResult.Failure(AppError.Network) }
            val vm = BookingConfirmedViewModel(REF, repo)
            advanceUntilIdle()
            assertTrue(
                vm.uiState.value.guides
                    .isEmpty(),
            )
            assertNotNull(vm.uiState.value.booking, "the ticket is not touched")
        }

    private fun apiError(
        code: String,
        reason: String? = null,
    ) = AppError.Api(code = code, message = "server words", httpStatus = HTTP_CONFLICT, reason = reason)

    private companion object {
        const val REF = "BRL-7K4M2X9P"
        const val HTTP_CONFLICT = 409
    }
}
