package eg.seero.feature.guide.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.guide.data.FakeGuideWorkRepository
import eg.seero.feature.guide.data.apiError
import eg.seero.feature.guide.data.sampleAssignment
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * MG-M2: the assignments grouped on the phone (pending, upcoming, past), a pending request greyed out the moment its
 * `expiresAt` passes (MG-B2 open point: the server's sweep lags up to 5 minutes), accept and the asked-first decline and
 * withdraw, each refusal in its own words with the list read again, a suspension, and a sign-out that forgets the list.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class GuideAssignmentsViewModelTest {
    private fun TestScope.clock(start: Instant = NOW): Clock =
        object : Clock {
            override fun now(): Instant = start + testScheduler.currentTime.milliseconds
        }

    private fun TestScope.viewModel(
        repository: FakeGuideWorkRepository,
        focusId: String? = null,
        start: Instant = NOW,
    ) = GuideAssignmentsViewModel(focusId, repository, clock(start)).also { runCurrent() }

    @Test
    fun `assignments are grouped - pending - upcoming - past newest first`() =
        runViewModelTest {
            val list =
                listOf(
                    sampleAssignment(
                        id = "old",
                        status = "ACCEPTED",
                        date = "2026-12-01",
                        startsAt = "2026-12-01T05:00:00+02:00",
                        endsAt = "2026-12-01T22:00:00+02:00",
                    ),
                    sampleAssignment(
                        id = "declined",
                        status = "DECLINED",
                        date = "2026-12-05",
                        startsAt = "2026-12-05T05:00:00+02:00",
                        endsAt = "2026-12-05T22:00:00+02:00",
                    ),
                    sampleAssignment(id = "ask"),
                    sampleAssignment(id = "on", status = "ACCEPTED", expiresAt = null),
                    sampleAssignment(id = "off", status = "ACCEPTED", calledOff = true),
                )
            val vm = viewModel(FakeGuideWorkRepository(assignments = { AppResult.Success(list) }))

            val state = vm.uiState.value
            assertFalse(state.loading)
            assertEquals(listOf("ask"), state.pending.map { it.assignment.id })
            assertEquals(listOf("on"), state.upcoming.map { it.assignment.id })
            assertEquals(listOf("off", "declined", "old"), state.past.map { it.assignment.id })
            assertTrue(state.upcoming.single().canOpen)
            assertTrue(state.upcoming.single().canWithdraw)
            assertFalse(state.past.first().canOpen, "a called-off date has nothing to open")
        }

    @Test
    fun `a pending request greys out when its expiresAt passes - before the server's sweep`() =
        runViewModelTest {
            val expires = NOW + 10.minutes
            val vm =
                viewModel(
                    FakeGuideWorkRepository(assignments = { AppResult.Success(listOf(sampleAssignment(expiresAt = expires.toString()))) }),
                )
            assertFalse(
                vm.uiState.value.pending
                    .single()
                    .lapsed,
            )

            advanceTimeBy(10.minutes + 1.milliseconds)
            runCurrent()

            val row =
                vm.uiState.value.pending
                    .single()
            assertTrue(row.lapsed, "still PENDING on the server, but no longer answerable")
        }

    @Test
    fun `withdraw closes at withdrawUntil`() =
        runViewModelTest {
            val vm =
                viewModel(
                    FakeGuideWorkRepository(
                        assignments = {
                            AppResult.Success(
                                listOf(sampleAssignment(status = "ACCEPTED", withdrawUntil = "2026-12-10T09:00:00+02:00")),
                            )
                        },
                    ),
                )
            assertFalse(
                vm.uiState.value.upcoming
                    .single()
                    .canWithdraw,
            )
        }

    @Test
    fun `accept updates the row and says so`() =
        runViewModelTest {
            val repository = FakeGuideWorkRepository(assignments = { AppResult.Success(listOf(sampleAssignment())) })
            val vm = viewModel(repository)

            vm.accept("a1")
            runCurrent()

            assertEquals(AssignmentMessage.Accepted, vm.uiState.value.message)
            assertEquals(
                listOf("a1"),
                vm.uiState.value.upcoming
                    .map { it.assignment.id },
            )
            assertNull(vm.uiState.value.acting)
        }

    @Test
    fun `accept refused - not available - says so and reads the list again`() =
        runViewModelTest {
            val repository =
                FakeGuideWorkRepository(
                    assignments = { AppResult.Success(listOf(sampleAssignment())) },
                    accept = { AppResult.Failure(apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.GUIDE_NOT_AVAILABLE)) },
                )
            val vm = viewModel(repository)

            vm.accept("a1")
            runCurrent()

            assertEquals(AssignmentMessage.NotAvailable, vm.uiState.value.message)
            assertEquals(listOf("assignments", "accept a1", "assignments"), repository.calls)
        }

    @Test
    fun `accept refused for want of payout details - offers the payout page - the request stays as it was`() =
        runViewModelTest {
            val repository =
                FakeGuideWorkRepository(
                    assignments = { AppResult.Success(listOf(sampleAssignment())) },
                    accept = { AppResult.Failure(apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.GUIDE_PAYOUT_DETAILS_MISSING)) },
                )
            val vm = viewModel(repository)

            vm.accept("a1")
            runCurrent()

            val state = vm.uiState.value
            assertEquals("a1", state.payoutNeeded)
            assertNull(state.message, "the sheet says it, not a snackbar")
            assertNull(state.acting)
            assertEquals(listOf("a1"), state.pending.map { it.assignment.id })
            // Nothing changed on the server: no second read.
            assertEquals(listOf("assignments", "accept a1"), repository.calls)

            vm.dismissPayoutNeeded()
            assertNull(vm.uiState.value.payoutNeeded)
        }

    @Test
    fun `each refusal has its own words`() =
        runViewModelTest {
            val cases =
                listOf(
                    apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.ASSIGNMENT_EXPIRED) to AssignmentMessage.Expired,
                    apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.ASSIGNMENT_CLOSED) to AssignmentMessage.Closed,
                    apiError(ApiErrorCodes.DEPARTURE_NOT_OPEN, status = 409) to AssignmentMessage.DepartureClosed,
                    apiError(ApiErrorCodes.NOT_FOUND, status = 404) to AssignmentMessage.Closed,
                )
            cases.forEach { (error, message) ->
                val vm =
                    viewModel(
                        FakeGuideWorkRepository(
                            assignments = { AppResult.Success(listOf(sampleAssignment())) },
                            accept = { AppResult.Failure(error) },
                        ),
                    )
                vm.accept("a1")
                runCurrent()
                assertEquals(message, vm.uiState.value.message, "for $error")
            }
        }

    @Test
    fun `decline is asked first - dismissing sends nothing - confirming declines`() =
        runViewModelTest {
            val repository = FakeGuideWorkRepository(assignments = { AppResult.Success(listOf(sampleAssignment())) })
            val vm = viewModel(repository)

            vm.askDecline("a1")
            assertEquals(AssignmentConfirm.Decline("a1"), vm.uiState.value.confirm)
            vm.dismissConfirm()
            runCurrent()
            assertEquals(listOf("assignments"), repository.calls)

            vm.askDecline("a1")
            vm.confirm()
            runCurrent()

            assertEquals(listOf("assignments", "decline a1"), repository.calls)
            assertEquals(AssignmentMessage.Declined, vm.uiState.value.message)
            assertNull(vm.uiState.value.confirm)
            assertEquals(
                "a1",
                vm.uiState.value.past
                    .single()
                    .assignment.id,
            )
        }

    @Test
    fun `withdraw too late says to call the host`() =
        runViewModelTest {
            val vm =
                viewModel(
                    FakeGuideWorkRepository(
                        assignments = { AppResult.Success(listOf(sampleAssignment(status = "ACCEPTED"))) },
                        withdraw = { AppResult.Failure(apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.WITHDRAW_TOO_LATE)) },
                    ),
                )
            vm.askWithdraw("a1")
            vm.confirm()
            runCurrent()

            assertEquals(AssignmentMessage.TooLate, vm.uiState.value.message)
        }

    @Test
    fun `a suspended guide sees the suspension`() =
        runViewModelTest {
            val vm =
                viewModel(
                    FakeGuideWorkRepository(
                        assignments = { AppResult.Failure(apiError(ApiErrorCodes.FORBIDDEN, ApiErrorReasons.GUIDE_SUSPENDED, 403)) },
                    ),
                )
            assertTrue(vm.uiState.value.suspended)
            assertNull(vm.uiState.value.loadError)
        }

    @Test
    fun `a first read that fails shows the error - a later one keeps the list`() =
        runViewModelTest {
            var fail = true
            val repository =
                FakeGuideWorkRepository(
                    assignments = { if (fail) AppResult.Failure(AppError.Network) else AppResult.Success(listOf(sampleAssignment())) },
                )
            val vm = viewModel(repository)
            assertEquals(AppError.Network, vm.uiState.value.loadError)

            fail = false
            vm.load()
            runCurrent()
            assertEquals(1, vm.uiState.value.assignments.size)

            fail = true
            vm.load()
            runCurrent()
            assertEquals(1, vm.uiState.value.assignments.size)
            assertIs<AssignmentMessage.Failed>(vm.uiState.value.message)
        }

    @Test
    fun `a sign-out forgets the list and leaves - a late answer is dropped`() =
        runViewModelTest {
            val repository = FakeGuideWorkRepository(assignments = { AppResult.Success(listOf(sampleAssignment())) })
            val vm = viewModel(repository)
            assertEquals(1, vm.uiState.value.assignments.size)

            repository.signedOutState.value = true
            repository.currentSignIn = 2
            runCurrent()

            assertTrue(vm.uiState.value.signedOut)
            assertTrue(
                vm.uiState.value.assignments
                    .isEmpty(),
            )
            vm.load()
            runCurrent()
            assertTrue(
                vm.uiState.value.assignments
                    .isEmpty(),
            )
        }

    @Test
    fun `the push's assignment is focused until shown`() =
        runViewModelTest {
            val vm = viewModel(FakeGuideWorkRepository(assignments = { AppResult.Success(listOf(sampleAssignment())) }), focusId = "a1")
            assertEquals("a1", vm.uiState.value.focusId)
            vm.focusShown()
            assertNull(vm.uiState.value.focusId)
        }

    private companion object {
        /** 2026-12-10 12:00 Cairo: the samples' trip is on 20 Dec, its request lapses on 12 Dec. */
        val NOW = Instant.parse("2026-12-10T10:00:00Z")
    }
}
