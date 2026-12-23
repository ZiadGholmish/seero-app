package eg.seero.feature.guide.di

import eg.seero.feature.guide.data.DefaultGuideRepository
import eg.seero.feature.guide.data.DefaultGuideWorkRepository
import eg.seero.feature.guide.data.DefaultSeeroGuideRepository
import eg.seero.feature.guide.data.GuideApiService
import eg.seero.feature.guide.data.GuideRepository
import eg.seero.feature.guide.data.GuideSignOut
import eg.seero.feature.guide.data.GuideWorkRepository
import eg.seero.feature.guide.data.SeeroGuideRepository
import eg.seero.feature.guide.presentation.GuideApplyViewModel
import eg.seero.feature.guide.presentation.GuideAssignmentsViewModel
import eg.seero.feature.guide.presentation.GuideDaysViewModel
import eg.seero.feature.guide.presentation.GuideDepartureViewModel
import eg.seero.feature.guide.presentation.GuideEarningsViewModel
import eg.seero.feature.guide.presentation.GuideFormViewModel
import eg.seero.feature.guide.presentation.GuideIdCheckViewModel
import eg.seero.feature.guide.presentation.GuidePayoutViewModel
import eg.seero.feature.guide.presentation.GuideScanViewModel
import eg.seero.feature.guide.presentation.GuideViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** Work as a trip guide (MG-M1), guide mode (MG-M2) and Seero guides (MGP-M1). The `HttpClient` and `AuthSession` come from core:network's module. */
val guideModule =
    module {
        single { GuideApiService(get()) }
        single<GuideRepository> { DefaultGuideRepository(get(), get()) }
        single<GuideSessionCleanup> { GuideSignOut(get(), get()) }
        viewModel { GuideViewModel(get()) }
        viewModel { GuideFormViewModel(get()) }
        viewModel { GuideDaysViewModel(get()) }
        // Guide mode (MG-M2): on the traveller's own sign-in, so no client or session of its own (unlike host mode).
        single<GuideWorkRepository> { DefaultGuideWorkRepository(get(), get()) }
        viewModel { (focusId: String?) -> GuideAssignmentsViewModel(focusId, get()) }
        viewModel { (departureId: String) -> GuideDepartureViewModel(departureId, get()) }
        viewModel { (departureId: String) -> GuideScanViewModel(departureId, get()) }
        // Seero guides (MGP-M1): the application, payout details and earnings, on the same sign-in.
        single<SeeroGuideRepository> { DefaultSeeroGuideRepository(get(), get()) }
        viewModel { GuideApplyViewModel(get(), get()) }
        viewModel { GuidePayoutViewModel(get()) }
        viewModel { GuideEarningsViewModel(get()) }
        // MGV-M1: the ID photos for staff's check, on the same sign-in.
        viewModel { GuideIdCheckViewModel(get()) }
    }
