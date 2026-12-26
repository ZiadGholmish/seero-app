package eg.seero.feature.mytrips.di

import eg.seero.feature.mytrips.data.CoilTripPhotos
import eg.seero.feature.mytrips.data.DefaultMyTripsRepository
import eg.seero.feature.mytrips.data.MyTripsApiService
import eg.seero.feature.mytrips.data.MyTripsRepository
import eg.seero.feature.mytrips.data.TicketPrefetcher
import eg.seero.feature.mytrips.data.TicketsAtLaunch
import eg.seero.feature.mytrips.data.TripPhotos
import eg.seero.feature.mytrips.data.UpcomingTripsCounter
import eg.seero.feature.mytrips.navigation.UpcomingTrips
import eg.seero.feature.mytrips.presentation.MyTripsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.bind
import org.koin.dsl.module

/**
 * My trips. `AuthSession` from core:network; `WaitlistMemory` and `TripCardCache` from
 * core:catalog; the bookings kept for offline use (MO-M1) and their boarding codes (MO-M2) from core:database; the
 * platform's `Connectivity` and Coil's `ImageLoader`/`PlatformContext` from :composeApp's entry points (MO-M3). The tab's
 * badge ([UpcomingTrips], MV-M15) for :composeApp's bars.
 */
val myTripsModule =
    module {
        single { MyTripsApiService(get()) }
        single<MyTripsRepository> {
            DefaultMyTripsRepository(get(), get(), get(), get(), store = get())
        }
        // The codes fetched ahead (MO-M2) run on a scope of their own, so leaving the tab does not stop a pass half-way.
        single {
            TicketPrefetcher(
                get(),
                get(),
                tickets = get(),
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
                serverAhead = get<MyTripsRepository>()::serverAhead,
            )
        }
        // Started by :composeApp at launch: the week's codes before My trips is ever opened.
        // Also on every sign-in and reconnect (MO-M3), with the booked trips' covers loaded onto the disk.
        single {
            TicketsAtLaunch(get(), tickets = get<TicketPrefetcher>(), connectivity = get(), photos = get())
        } bind UpcomingTicketsSync::class
        // The tab's badge (MV-M15), one per app on a scope of its own: counted from the kept Upcoming rows, read again
        // through the launch sync's pass (one reader of Upcoming outside the screen).
        single<UpcomingTrips> {
            UpcomingTripsCounter(
                repository = get(),
                store = get(),
                requestPass = get<TicketsAtLaunch>()::requestPass,
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            )
        }
        // The app's Coil loader and its platform context, both bound by :composeApp (MO-M3).
        single<TripPhotos> { CoilTripPhotos(get(), get()) }
        viewModel {
            MyTripsViewModel(get(), tickets = get<TicketPrefetcher>(), connectivity = get(), errors = get(), photos = get())
        }
    }
