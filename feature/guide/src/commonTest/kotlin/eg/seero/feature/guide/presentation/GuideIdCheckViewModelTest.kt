package eg.seero.feature.guide.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.designsystem.platform.CameraShot
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.guide.data.FakeSeeroGuideRepository
import eg.seero.feature.guide.data.apiError
import eg.seero.feature.guide.data.sampleIdCheck
import eg.seero.feature.guide.model.GuideIdCheckStatus
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MGV-M1: the ID page. The check as the server has it, the three photos from the camera or the library, the send and
 * every refusal by code and reason, and the photos dropped once sent, on a refusal that ends the page, and on sign-out.
 */
class GuideIdCheckViewModelTest {
    private val front = byteArrayOf(1)
    private val back = byteArrayOf(2)
    private val selfie = byteArrayOf(3)

    private fun GuideIdCheckViewModel.addAll() {
        photoPicked(IdSlot.Front, listOf(front), failed = 0)
        cameraShot(IdSlot.Back, CameraShot.Taken(back))
        cameraShot(IdSlot.Selfie, CameraShot.Taken(selfie))
    }

    @Test
    fun `loads the check - nothing uploaded yet - Send waits for all three photos`() =
        runViewModelTest {
            val vm = GuideIdCheckViewModel(FakeSeeroGuideRepository())
            advanceUntilIdle()
            assertEquals(GuideIdCheckStatus.NOT_SUBMITTED, vm.uiState.value.status)
            assertFalse(vm.uiState.value.canSend)

            vm.photoPicked(IdSlot.Front, listOf(front), failed = 0)
            vm.cameraShot(IdSlot.Back, CameraShot.Taken(back))
            assertFalse(vm.uiState.value.canSend)
            vm.cameraShot(IdSlot.Selfie, CameraShot.Taken(selfie))
            assertTrue(vm.uiState.value.canSend)
        }

    @Test
    fun `send - the photos in their parts - done - and they leave the page's memory`() =
        runViewModelTest {
            val repository = FakeSeeroGuideRepository()
            val vm = GuideIdCheckViewModel(repository)
            advanceUntilIdle()
            vm.addAll()

            vm.submit()
            advanceUntilIdle()

            val (sentFront, sentBack, sentSelfie) = repository.idUploads.single()
            assertContentEquals(front, sentFront)
            assertContentEquals(back, sentBack)
            assertContentEquals(selfie, sentSelfie)
            assertTrue(vm.uiState.value.done)
            assertEquals(GuideIdCheckStatus.SUBMITTED, vm.uiState.value.status)
            assertTrue(
                vm.uiState.value.photos
                    .isEmpty(),
            )
        }

    @Test
    fun `a rejected check shows staff's reason and takes new photos - a verified one takes none`() =
        runViewModelTest {
            val rejected =
                GuideIdCheckViewModel(
                    FakeSeeroGuideRepository(idCheck = { AppResult.Success(sampleIdCheck(GuideIdCheckStatus.REJECTED, "Blurred")) }),
                )
            advanceUntilIdle()
            assertEquals(
                "Blurred",
                rejected.uiState.value.check
                    ?.rejectReason,
            )
            assertTrue(rejected.uiState.value.editable)

            val verified =
                GuideIdCheckViewModel(FakeSeeroGuideRepository(idCheck = { AppResult.Success(sampleIdCheck(GuideIdCheckStatus.VERIFIED)) }))
            advanceUntilIdle()
            assertTrue(verified.uiState.value.verified)
            verified.addAll()
            assertTrue(
                verified.uiState.value.photos
                    .isEmpty(),
            )
        }

    @Test
    fun `never applied - the page says to apply first`() =
        runViewModelTest {
            val vm = GuideIdCheckViewModel(FakeSeeroGuideRepository(idCheck = { AppResult.Success(null) }))
            advanceUntilIdle()
            assertTrue(vm.uiState.value.notApplied)
            assertFalse(vm.uiState.value.editable)
        }

    @Test
    fun `verified meanwhile - good news in the sheet - the photos go - the check is read again`() =
        runViewModelTest {
            var verified = false
            val repository =
                FakeSeeroGuideRepository(
                    idCheck = {
                        AppResult.Success(
                            sampleIdCheck(if (verified) GuideIdCheckStatus.VERIFIED else GuideIdCheckStatus.SUBMITTED),
                        )
                    },
                    submitIdCheck = { _, _, _ ->
                        verified = true
                        AppResult.Failure(apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.GUIDE_ID_ALREADY_VERIFIED))
                    },
                )
            val vm = GuideIdCheckViewModel(repository)
            advanceUntilIdle()
            vm.addAll()

            vm.submit()
            advanceUntilIdle()

            assertEquals(IdProblem.VerifiedMeanwhile, vm.uiState.value.problem)
            assertTrue(
                vm.uiState.value.photos
                    .isEmpty(),
            )
            assertTrue(vm.uiState.value.verified)
            assertEquals(listOf("idCheck", "submitIdCheck", "idCheck"), repository.calls)
        }

    @Test
    fun `an unreadable or unsupported photo says take it again - the photos stay to change one`() =
        runViewModelTest {
            listOf(ApiErrorCodes.VALIDATION_FAILED, ApiErrorCodes.UNSUPPORTED_MEDIA_TYPE).forEach { code ->
                val repository = FakeSeeroGuideRepository(submitIdCheck = { _, _, _ -> AppResult.Failure(apiError(code, status = 413)) })
                val vm = GuideIdCheckViewModel(repository)
                advanceUntilIdle()
                vm.addAll()
                vm.submit()
                advanceUntilIdle()

                assertEquals(IdProblem.Unreadable, vm.uiState.value.problem)
                assertEquals(3, vm.uiState.value.photos.size)
                assertFalse(vm.uiState.value.sending)
            }
        }

    @Test
    fun `no signal or an unmapped code - the error in the sheet - sending again is allowed`() =
        runViewModelTest {
            val repository = FakeSeeroGuideRepository(submitIdCheck = { _, _, _ -> AppResult.Failure(AppError.Network) })
            val vm = GuideIdCheckViewModel(repository)
            advanceUntilIdle()
            vm.addAll()
            vm.submit()
            advanceUntilIdle()

            assertEquals(AppError.Network, assertIs<IdProblem.Failed>(vm.uiState.value.problem).error)
            assertTrue(vm.uiState.value.canSend)
            vm.dismissProblem()
            assertNull(vm.uiState.value.problem)
        }

    @Test
    fun `a suspended guide sees the suspended page`() =
        runViewModelTest {
            val vm =
                GuideIdCheckViewModel(
                    FakeSeeroGuideRepository(
                        idCheck = { AppResult.Failure(apiError(ApiErrorCodes.FORBIDDEN, ApiErrorReasons.GUIDE_SUSPENDED, 403)) },
                    ),
                )
            advanceUntilIdle()
            assertTrue(vm.uiState.value.suspended)
        }

    @Test
    fun `a photo the phone cannot read - a refused camera - say so - a cancelled camera says nothing`() =
        runViewModelTest {
            val vm = GuideIdCheckViewModel(FakeSeeroGuideRepository())
            advanceUntilIdle()

            vm.photoPicked(IdSlot.Front, emptyList(), failed = 1)
            assertEquals(IdProblem.PhotoFailed, vm.uiState.value.problem)
            vm.dismissProblem()

            vm.cameraShot(IdSlot.Back, CameraShot.Blocked)
            assertEquals(IdProblem.CameraBlocked, vm.uiState.value.problem)
            vm.dismissProblem()

            vm.cameraShot(IdSlot.Selfie, CameraShot.Cancelled)
            assertNull(vm.uiState.value.problem)
            assertTrue(
                vm.uiState.value.photos
                    .isEmpty(),
            )
        }

    @Test
    fun `a sign-out drops the photos with everything else`() =
        runViewModelTest {
            val repository = FakeSeeroGuideRepository()
            val vm = GuideIdCheckViewModel(repository)
            advanceUntilIdle()
            vm.addAll()

            repository.signedOutState.value = true
            advanceUntilIdle()

            assertTrue(vm.uiState.value.signedOut)
            assertTrue(
                vm.uiState.value.photos
                    .isEmpty(),
            )
        }
}
