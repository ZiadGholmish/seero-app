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
import eg.seero.feature.guide.data.samplePayout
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
    fun `the payout's toString never prints the details`() {
        val form = PayoutForm(method = PayoutMethod.IBAN, holder = "Menna", details = SAMPLE_IBAN)
        assertFalse(form.toString().contains(SAMPLE_IBAN))
        assertFalse(form.toRequest().toString().contains(SAMPLE_IBAN))
    }

    @Test
    fun `an IBAN that is not EG and 27 digits is refused on the phone - InstaPay only needs a value`() {
        assertTrue(PayoutForm(PayoutMethod.IBAN, "Menna", "EG12").detailsInvalid)
        assertTrue(PayoutForm(PayoutMethod.IBAN, "Menna", "DE89370400440532013000").detailsInvalid)
        assertFalse(PayoutForm(PayoutMethod.IBAN, "Menna", SAMPLE_IBAN.lowercase()).detailsInvalid)
        assertFalse(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "menna@instapay").detailsInvalid)
        assertTrue(PayoutForm(PayoutMethod.INSTAPAY, "Menna", "  ").detailsInvalid)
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
            assertEquals(listOf("application", "submit", "application"), repository.calls)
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
