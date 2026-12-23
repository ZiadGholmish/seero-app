package eg.seero.feature.guide.presentation

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.ApiErrorCodes
import eg.seero.core.network.ApiErrorReasons
import eg.seero.core.testing.runViewModelTest
import eg.seero.feature.guide.data.FakeGuideRepository
import eg.seero.feature.guide.data.FakeGuideRepository.Companion.profile
import eg.seero.feature.guide.data.FakeSeeroGuideRepository
import eg.seero.feature.guide.data.GuideNotice
import eg.seero.feature.guide.data.SAMPLE_IBAN
import eg.seero.feature.guide.data.apiError
import eg.seero.feature.guide.data.sampleApplication
import eg.seero.feature.guide.data.sampleIdCheck
import eg.seero.feature.guide.data.samplePayout
import eg.seero.feature.guide.model.GuideIdCheckStatus
import eg.seero.feature.guide.model.PayoutMethod
import eg.seero.feature.guide.model.SeeroGuideStatus
import kotlinx.coroutines.test.advanceUntilIdle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * MGP-M1: applying to be a Seero guide (checks, the request sent, the payout details forgotten once sent, an approval
 * that landed meanwhile), the payout page (masked only, the form when there are none), and the earnings (open to a
 * suspended guide, so a refusal is an error, not the suspended page).
 */
class SeeroGuideViewModelsTest {
    private fun applyViewModel(
        repository: FakeSeeroGuideRepository = FakeSeeroGuideRepository(),
        profiles: FakeGuideRepository = FakeGuideRepository(profile()),
    ) = GuideApplyViewModel(repository, profiles)

    private fun GuideApplyViewModel.fill() {
        setYears("6")
        setExperience("  Day trips to Fayoum.  ")
        setRegionDraft("Fayoum")
        addRegion()
        setRegionDraft("Cairo")
        setHolder("Menna Hassan")
        setDetails("EG38 0019 0005 0000 0000 2631 80002")
    }

    @Test
    fun `never applied - an empty form with the profile's languages`() =
        runViewModelTest {
            val vm = applyViewModel()
            advanceUntilIdle()

            val state = vm.uiState.value
            assertFalse(state.loading)
            assertNull(state.application)
            assertEquals(listOf("ar", "en"), state.languages)
            assertEquals("", state.years)
        }

    @Test
    fun `send - checked first - then trimmed with the typed place added - and the details forgotten`() =
        runViewModelTest {
            val repository = FakeSeeroGuideRepository()
            val profiles = FakeGuideRepository(profile())
            val vm = applyViewModel(repository, profiles)
            advanceUntilIdle()

            vm.submit()
            assertTrue(vm.uiState.value.yearsInvalid)
            assertTrue(vm.uiState.value.regionsInvalid)
            assertTrue(vm.uiState.value.detailsInvalid)
            assertEquals(emptyList(), repository.submitted)

            vm.fill()
            vm.submit()
            advanceUntilIdle()

            val sent = repository.submitted.single()
            assertEquals(6, sent.experienceYears)
            assertEquals("Day trips to Fayoum.", sent.experience)
            assertEquals(listOf("Fayoum", "Cairo"), sent.regions)
            assertEquals(PayoutMethod.IBAN, sent.payout.method)
            assertEquals("EG38 0019 0005 0000 0000 2631 80002", sent.payout.details)
            assertTrue(vm.uiState.value.done)
            assertEquals("", vm.uiState.value.payout.details, "the full details leave memory once sent")
            assertEquals(listOf(GuideNotice.Applied), profiles.notices)
        }

    @Test
    fun `a first application goes on to the ID page - a waiting one whose photos are sent does not`() =
        runViewModelTest {
            val first = applyViewModel()
            advanceUntilIdle()
            assertNull(first.uiState.value.idCheck, "no application, no ID check read")
            first.fill()
            first.submit()
            advanceUntilIdle()
            assertTrue(first.uiState.value.done)
            assertTrue(first.uiState.value.idCheckNext)

            val sent =
                FakeSeeroGuideRepository(
                    application = { AppResult.Success(sampleApplication()) },
                    idCheck = { AppResult.Success(sampleIdCheck(GuideIdCheckStatus.SUBMITTED)) },
                )
            val waiting = applyViewModel(sent)
            advanceUntilIdle()
            assertEquals(
                GuideIdCheckStatus.SUBMITTED,
                waiting.uiState.value.idCheck
                    ?.status,
            )
            waiting.fill()
            waiting.submit()
            advanceUntilIdle()
            assertTrue(waiting.uiState.value.done)
            assertFalse(waiting.uiState.value.idCheckNext)
        }

    @Test
    fun `refused photos send the guide back to the ID page - an approved guide is never asked`() =
        runViewModelTest {
            val refused =
                FakeSeeroGuideRepository(
                    application = { AppResult.Success(sampleApplication(SeeroGuideStatus.REJECTED, "No licence")) },
                    idCheck = { AppResult.Success(sampleIdCheck(GuideIdCheckStatus.REJECTED, "Blurred")) },
                )
            val vm = applyViewModel(refused)
            advanceUntilIdle()
            vm.fill()
            vm.submit()
            advanceUntilIdle()
            assertTrue(vm.uiState.value.idCheckNext)

            val approved = FakeSeeroGuideRepository(application = { AppResult.Success(sampleApplication(SeeroGuideStatus.APPROVED)) })
            val approvedVm = applyViewModel(approved)
            advanceUntilIdle()
            approvedVm.loadIdCheck()
            advanceUntilIdle()
            assertNull(approvedVm.uiState.value.idCheck)
            assertFalse("idCheck" in approved.calls)
        }

    @Test
    fun `back from the ID page the card reads the check again - a failed read keeps it`() =
        runViewModelTest {
            var check = sampleIdCheck()
            val repository =
                FakeSeeroGuideRepository(
                    application = { AppResult.Success(sampleApplication()) },
                    idCheck = { AppResult.Success(check) },
                )
            val vm = applyViewModel(repository)
            advanceUntilIdle()
            assertEquals(
                GuideIdCheckStatus.NOT_SUBMITTED,
                vm.uiState.value.idCheck
                    ?.status,
            )

            check = sampleIdCheck(GuideIdCheckStatus.SUBMITTED)
            vm.loadIdCheck()
            advanceUntilIdle()
            assertEquals(
                GuideIdCheckStatus.SUBMITTED,
                vm.uiState.value.idCheck
                    ?.status,
            )

            repository.idCheck = { AppResult.Failure(AppError.Network) }
            vm.loadIdCheck()
            advanceUntilIdle()
            assertEquals(
                GuideIdCheckStatus.SUBMITTED,
                vm.uiState.value.idCheck
                    ?.status,
            )
        }

    @Test
    fun `the payout's toString never prints the details`() {
        val form = PayoutForm(method = PayoutMethod.IBAN, holder = "Menna", details = SAMPLE_IBAN)
        assertFalse(form.toString().contains(SAMPLE_IBAN))
        assertFalse(form.toRequest().toString().contains(SAMPLE_IBAN))
    }

    /** ERR-M1: the server's own rules (seero-be `PayoutDetails`), so a value it would refuse is marked on the phone. */
    @Test
    fun `the payout details are checked by the server's rules - an IBAN's check digits and InstaPay's format`() {
        assertTrue(PayoutForm(PayoutMethod.IBAN, "Menna", "EG12").detailsInvalid)
        assertTrue(PayoutForm(PayoutMethod.IBAN, "Menna", "DE89370400440532013000").detailsInvalid)
        assertFalse(PayoutForm(PayoutMethod.IBAN, "Menna", SAMPLE_IBAN.lowercase()).detailsInvalid)
        assertFalse(PayoutForm(PayoutMethod.IBAN, "Menna", "EG38-0019-0005 0000 0000 2631 80002").detailsInvalid)
        // EG and 27 digits, but one digit typed wrong: the check digits do not hold.
        assertTrue(PayoutForm(PayoutMethod.IBAN, "Menna", "EG380019000500000000263180003").detailsInvalid)
        assertFalse(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "menna@instapay").detailsInvalid)
        assertFalse(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "Menna.H@InstaPay").detailsInvalid)
        assertFalse(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "010 1234 5678").detailsInvalid)
        assertFalse(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "٠١٠١٢٣٤٥٦٧٨").detailsInvalid)
        assertTrue(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "menna").detailsInvalid)
        assertTrue(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "menna@gmail.com").detailsInvalid)
        assertTrue(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "0191234567").detailsInvalid)
        assertTrue(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "  ").detailsInvalid)
        // Arabic-Indic digits are sent as Western ones, the only ones the server reads.
        assertEquals("01012345678", PayoutForm(PayoutMethod.INSTAPAY, "Menna", " ٠١٠١٢٣٤٥٦٧٨ ").toRequest().details)
    }

    @Test
    fun `a send with fields to fix names them in the sheet - in the form's order`() =
        runViewModelTest {
            val vm = applyViewModel()
            advanceUntilIdle()

            vm.submit()

            assertEquals(
                ApplyProblem.Invalid(
                    listOf(ApplyField.Years, ApplyField.Experience, ApplyField.Regions, ApplyField.Holder, ApplyField.Details),
                ),
                vm.uiState.value.problem,
            )
            vm.dismissProblem()
            assertNull(vm.uiState.value.problem)
            assertTrue(vm.uiState.value.detailsInvalid, "closing the sheet keeps the fields marked")
        }

    /** The dev incident (2026-12-22): VALIDATION_FAILED with no `violations` is the payout details, named and marked. */
    @Test
    fun `a validation refusal naming no field marks the payout details until they change`() =
        runViewModelTest {
            val vm =
                applyViewModel(
                    FakeSeeroGuideRepository(submit = { AppResult.Failure(apiError(ApiErrorCodes.VALIDATION_FAILED, status = 400)) }),
                )
            advanceUntilIdle()
            vm.fill()

            vm.submit()
            advanceUntilIdle()

            assertEquals(ApplyProblem.Invalid(listOf(ApplyField.Details)), vm.uiState.value.problem)
            assertTrue(vm.uiState.value.detailsInvalid)
            assertFalse(vm.uiState.value.holderInvalid)

            vm.dismissProblem()
            vm.setHolder("Menna H.")
            assertTrue(vm.uiState.value.detailsInvalid, "another field's edit leaves the refusal")
            vm.setDetails(SAMPLE_IBAN)
            assertFalse(vm.uiState.value.detailsInvalid)
        }

    @Test
    fun `a validation refusal with violations marks the fields it names`() =
        runViewModelTest {
            val error =
                AppError.Api(
                    code = ApiErrorCodes.VALIDATION_FAILED,
                    message = null,
                    httpStatus = 400,
                    violatedFields = listOf("regions[1]", "payout.holderName"),
                )
            val vm = applyViewModel(FakeSeeroGuideRepository(submit = { AppResult.Failure(error) }))
            advanceUntilIdle()
            vm.fill()

            vm.submit()
            advanceUntilIdle()

            assertEquals(ApplyProblem.Invalid(listOf(ApplyField.Regions, ApplyField.Holder)), vm.uiState.value.problem)
            assertTrue(vm.uiState.value.regionsInvalid)
            assertTrue(vm.uiState.value.holderInvalid)
            assertFalse(vm.uiState.value.detailsInvalid)
        }

    @Test
    fun `a validation refusal naming only fields the form has not is shown as it is - no field blamed`() =
        runViewModelTest {
            val error = AppError.Api(ApiErrorCodes.VALIDATION_FAILED, null, 400, violatedFields = listOf("languages"))
            val vm = applyViewModel(FakeSeeroGuideRepository(submit = { AppResult.Failure(error) }))
            advanceUntilIdle()
            vm.fill()

            vm.submit()
            advanceUntilIdle()

            assertEquals(ApplyProblem.Failed(error), vm.uiState.value.problem)
            assertFalse(vm.uiState.value.detailsInvalid)
        }

    @Test
    fun `payout page - a validation refusal names the details - another error is shown as it is`() =
        runViewModelTest {
            var answer: AppResult<eg.seero.feature.guide.model.GuidePayoutDto> =
                AppResult.Failure(
                    apiError(ApiErrorCodes.VALIDATION_FAILED, status = 400),
                )
            val vm = GuidePayoutViewModel(FakeSeeroGuideRepository(setPayout = { answer }))
            advanceUntilIdle()
            vm.setHolder("Menna Hassan")
            vm.setDetails(SAMPLE_IBAN)

            vm.save()
            advanceUntilIdle()
            assertEquals(listOf(PayoutField.Details), vm.uiState.value.invalid)
            assertTrue(vm.uiState.value.detailsInvalid)

            vm.dismissProblem()
            vm.setDetails(SAMPLE_IBAN)
            answer = AppResult.Failure(AppError.Network)
            vm.save()
            advanceUntilIdle()
            assertNull(vm.uiState.value.invalid)
            assertEquals(AppError.Network, vm.uiState.value.failure)
            vm.dismissProblem()
            assertNull(vm.uiState.value.failure)
        }

    @Test
    fun `a validation refusal with a reason and no violations is shown as it is - the payout details are not blamed`() =
        runViewModelTest {
            // The server's mapping of an unexpected 4xx or a 413: VALIDATION_FAILED with a reason, not a payout rule.
            val error = apiError(ApiErrorCodes.VALIDATION_FAILED, reason = TOO_LARGE_REASON, status = 413)
            val vm = applyViewModel(FakeSeeroGuideRepository(submit = { AppResult.Failure(error) }))
            advanceUntilIdle()
            vm.fill()

            vm.submit()
            advanceUntilIdle()

            assertEquals(ApplyProblem.Failed(error), vm.uiState.value.problem)
            assertFalse(vm.uiState.value.detailsInvalid)
        }

    @Test
    fun `payout page - a refusal with a reason or naming only paths it has no field for is shown as it is`() =
        runViewModelTest {
            val withReason = apiError(ApiErrorCodes.VALIDATION_FAILED, reason = TOO_LARGE_REASON, status = 413)
            val unknownPath = AppError.Api(ApiErrorCodes.VALIDATION_FAILED, null, 400, violatedFields = listOf("currency"))
            var answer: AppResult<eg.seero.feature.guide.model.GuidePayoutDto> = AppResult.Failure(withReason)
            val vm = GuidePayoutViewModel(FakeSeeroGuideRepository(setPayout = { answer }))
            advanceUntilIdle()
            vm.setHolder("Menna Hassan")
            vm.setDetails(SAMPLE_IBAN)

            vm.save()
            advanceUntilIdle()
            assertEquals(withReason, vm.uiState.value.failure)
            assertNull(vm.uiState.value.invalid)
            assertFalse(vm.uiState.value.detailsInvalid)

            vm.dismissProblem()
            answer = AppResult.Failure(unknownPath)
            vm.save()
            advanceUntilIdle()
            assertEquals(unknownPath, vm.uiState.value.failure)
            assertNull(vm.uiState.value.invalid)
            assertFalse(vm.uiState.value.detailsInvalid)
        }

    @Test
    fun `payout page - a refusal naming its fields marks those`() =
        runViewModelTest {
            val error = AppError.Api(ApiErrorCodes.VALIDATION_FAILED, null, 400, violatedFields = listOf("holderName", "payout.details"))
            val vm = GuidePayoutViewModel(FakeSeeroGuideRepository(setPayout = { AppResult.Failure(error) }))
            advanceUntilIdle()
            vm.setHolder("Menna Hassan")
            vm.setDetails(SAMPLE_IBAN)

            vm.save()
            advanceUntilIdle()

            assertEquals(listOf(PayoutField.Holder, PayoutField.Details), vm.uiState.value.invalid)
            assertNull(vm.uiState.value.failure)
        }

    @Test
    fun `Arabic-Indic digits in an IBAN are sent as Western digits`() =
        runViewModelTest {
            var sent: eg.seero.feature.guide.model.GuidePayoutRequest? = null
            val vm =
                GuidePayoutViewModel(
                    FakeSeeroGuideRepository(setPayout = { request ->
                        sent = request
                        AppResult.Failure(AppError.Network)
                    }),
                )
            advanceUntilIdle()
            vm.setHolder("Menna Hassan")
            vm.setDetails(SAMPLE_IBAN.map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString(""))

            vm.save()
            advanceUntilIdle()

            assertEquals(SAMPLE_IBAN, sent?.details)
        }

    @Test
    fun `a waiting application fills the form - never the payout details`() =
        runViewModelTest {
            val vm = applyViewModel(FakeSeeroGuideRepository(application = { AppResult.Success(sampleApplication()) }))
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals("6", state.years)
            assertEquals(listOf("Fayoum", "Cairo"), state.regions)
            assertEquals("Menna Hassan", state.payout.holder)
            assertEquals("", state.payout.details)
            assertFalse(state.approved)
        }

    @Test
    fun `approved meanwhile - says so and reads the application again`() =
        runViewModelTest {
            var approved = false
            val repository =
                FakeSeeroGuideRepository(
                    application = {
                        AppResult.Success(if (approved) sampleApplication(SeeroGuideStatus.APPROVED) else sampleApplication())
                    },
                    submit = {
                        approved = true
                        AppResult.Failure(apiError(ApiErrorCodes.CONFLICT, ApiErrorReasons.GUIDE_APPLICATION_APPROVED))
                    },
                )
            val vm = applyViewModel(repository)
            advanceUntilIdle()
            vm.fill()

            vm.submit()
            advanceUntilIdle()

            assertEquals(ApplyProblem.ApprovedMeanwhile, vm.uiState.value.problem)
            assertTrue(vm.uiState.value.approved)
            // MGV-M1: the ID check is read with the waiting application, not once it is approved.
            assertEquals(listOf("application", "idCheck", "submit", "application"), repository.calls)
            assertEquals("", vm.uiState.value.payout.details)
        }

    @Test
    fun `a plain refusal keeps the form and shows the error`() =
        runViewModelTest {
            val error = apiError(ApiErrorCodes.CONFLICT)
            val vm = applyViewModel(FakeSeeroGuideRepository(submit = { AppResult.Failure(error) }))
            advanceUntilIdle()
            vm.fill()

            vm.submit()
            advanceUntilIdle()

            assertEquals(ApplyProblem.Failed(error), vm.uiState.value.problem)
            assertFalse(vm.uiState.value.done)
        }

    @Test
    fun `years typed with Arabic-Indic digits read as Western ones`() =
        runViewModelTest {
            val vm = applyViewModel()
            advanceUntilIdle()
            vm.setYears("١٢ سنة")

            assertEquals("12", vm.uiState.value.years)
        }

    @Test
    fun `a place is not added twice in any case`() =
        runViewModelTest {
            val vm = applyViewModel()
            advanceUntilIdle()
            vm.setRegionDraft("Fayoum")
            vm.addRegion()
            vm.setRegionDraft("fayoum")
            vm.addRegion()

            assertEquals(listOf("Fayoum"), vm.uiState.value.regions)
        }

    @Test
    fun `payout - none yet opens the form - a save shows the masked answer and forgets the details`() =
        runViewModelTest {
            val repository = FakeSeeroGuideRepository()
            val vm = GuidePayoutViewModel(repository)
            advanceUntilIdle()
            assertTrue(vm.uiState.value.editing)
            assertNull(vm.uiState.value.current)

            vm.setMethod(PayoutMethod.INSTAPAY)
            vm.setHolder("Menna Hassan")
            vm.setDetails("menna@instapay")
            vm.save()
            advanceUntilIdle()

            assertEquals("menna@instapay", repository.payoutsSent.single().details)
            val state = vm.uiState.value
            assertEquals(samplePayout(), state.current)
            assertFalse(state.editing)
            assertTrue(state.saved)
            assertEquals("", state.form.details)
        }

    @Test
    fun `payout - details on file show masked - change starts from the method and name only`() =
        runViewModelTest {
            val vm = GuidePayoutViewModel(FakeSeeroGuideRepository(payoutDetails = { AppResult.Success(samplePayout()) }))
            advanceUntilIdle()
            assertFalse(vm.uiState.value.editing)

            vm.startEditing()
            assertEquals("Menna Hassan", vm.uiState.value.form.holder)
            assertEquals("", vm.uiState.value.form.details)

            vm.setDetails(SAMPLE_IBAN)
            vm.cancelEditing()
            assertFalse(vm.uiState.value.editing)
            assertEquals("", vm.uiState.value.form.details)
        }

    @Test
    fun `payout - a suspension shows the suspended page`() =
        runViewModelTest {
            val vm =
                GuidePayoutViewModel(
                    FakeSeeroGuideRepository(
                        payoutDetails = { AppResult.Failure(apiError(ApiErrorCodes.FORBIDDEN, ApiErrorReasons.GUIDE_SUSPENDED, 403)) },
                    ),
                )
            advanceUntilIdle()

            assertTrue(vm.uiState.value.suspended)
        }

    @Test
    fun `earnings - read as sent - a refusal is an error - a sign-out forgets them`() =
        runViewModelTest {
            val repository = FakeSeeroGuideRepository()
            val vm = GuideEarningsViewModel(repository)
            advanceUntilIdle()
            assertEquals(
                2,
                vm.uiState.value.earnings
                    ?.fees
                    ?.size,
            )

            repository.signedOutState.value = true
            advanceUntilIdle()
            assertNull(vm.uiState.value.earnings)
            assertTrue(vm.uiState.value.signedOut)

            val refused =
                GuideEarningsViewModel(
                    FakeSeeroGuideRepository(earnings = { AppResult.Failure(apiError(ApiErrorCodes.FORBIDDEN, status = 403)) }),
                )
            advanceUntilIdle()
            assertIs<AppError.Api>(refused.uiState.value.loadError)
        }
}

/** Any reason the server puts on a VALIDATION_FAILED it maps from another failure (a 413, an unexpected 4xx). */
private const val TOO_LARGE_REASON = "PAYLOAD_TOO_LARGE"
