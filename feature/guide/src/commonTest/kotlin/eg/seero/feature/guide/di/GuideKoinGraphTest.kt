package eg.seero.feature.guide.di

import eg.seero.core.common.auth.SessionStore
import eg.seero.core.common.auth.StoredSession
import eg.seero.core.network.auth.AuthSession
import eg.seero.core.testing.runKoinGraphTest
import eg.seero.feature.guide.presentation.GuideApplyViewModel
import eg.seero.feature.guide.presentation.GuideAssignmentsViewModel
import eg.seero.feature.guide.presentation.GuideDaysViewModel
import eg.seero.feature.guide.presentation.GuideDepartureViewModel
import eg.seero.feature.guide.presentation.GuideEarningsViewModel
import eg.seero.feature.guide.presentation.GuideFormViewModel
import eg.seero.feature.guide.presentation.GuidePayoutViewModel
import eg.seero.feature.guide.presentation.GuideScanViewModel
import eg.seero.feature.guide.presentation.GuideViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpStatusCode
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.test.Test

/** The Koin graph the guide pages run on: `guideModule` with only what core:network provides stubbed. */
class GuideKoinGraphTest {
    @Test
    fun `every guide binding resolves`() =
        runKoinGraphTest(
            listOf(
                guideModule,
                module {
                    single { AuthSession(NoSessionStore) }
                    // The guide routes; the page's first read gets a 404 here (no profile yet).
                    single { HttpClient(MockEngine { respondError(HttpStatusCode.NotFound) }) }
                },
            ),
        ) { koin ->
            koin.get<GuideViewModel>()
            koin.get<GuideFormViewModel>()
            koin.get<GuideDaysViewModel>()
            // Guide mode (MG-M2), with their route arguments.
            koin.get<GuideAssignmentsViewModel> { parametersOf(null) }
            koin.get<GuideAssignmentsViewModel> { parametersOf("7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d") }
            koin.get<GuideDepartureViewModel> { parametersOf("3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e") }
            koin.get<GuideScanViewModel> { parametersOf("3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e") }
            // Seero guides (MGP-M1).
            koin.get<GuideApplyViewModel>()
            koin.get<GuidePayoutViewModel>()
            koin.get<GuideEarningsViewModel>()
        }
}

private object NoSessionStore : SessionStore {
    override suspend fun read(): StoredSession? = null

    override suspend fun write(session: StoredSession?) = Unit
}
