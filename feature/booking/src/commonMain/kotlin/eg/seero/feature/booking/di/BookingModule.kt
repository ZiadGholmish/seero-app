package eg.seero.feature.booking.di

import eg.seero.core.datastore.LegacyTicketCodes
import eg.seero.feature.booking.data.BookingApiService
import eg.seero.feature.booking.data.BookingRepository
import eg.seero.feature.booking.data.DefaultBookingRepository
import eg.seero.feature.booking.data.StoredBookingsSignOut
import eg.seero.feature.booking.navigation.HoldRoute
import eg.seero.feature.booking.presentation.BookingConfirmedViewModel
import eg.seero.feature.booking.presentation.BookingViewModel
import eg.seero.feature.booking.presentation.ContinueBookingViewModel
import eg.seero.feature.booking.presentation.DateChoiceViewModel
import eg.seero.feature.booking.presentation.HoldReminderPlanner
import eg.seero.feature.booking.presentation.HoldReminderSchedule
import eg.seero.feature.booking.presentation.HoldViewModel
import eg.seero.feature.booking.presentation.OpenHoldViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val bookingModule =
    module {
        single { BookingApiService(get()) }
        // A booking's details (MO-M1) and its boarding code (M5-M4; with the bookings since MO-M2) kept for offline use are
        // core:database's BookingStore and TicketCodeStore, one store.
        single<BookingRepository> { DefaultBookingRepository(get(), get(), tickets = get(), store = get()) }
        // Started by :composeApp at launch: the kept bookings and their codes (M5-M4 review #2, MO-M1) go the moment nobody
        // is signed in, in one clear; the codes an older version kept in preferences go once.
        single<BookingSessionCleanup> {
            val legacy = get<LegacyTicketCodes>()
            StoredBookingsSignOut(session = get(), store = get(), forgetLegacyCodes = legacy::forget)
        }
        // The hold reminder (M3-M7): one per app, so the placement, the held seats and Home's card share what was
        // scheduled. The platform's scheduler comes from :composeApp's entry points; a graph without one (tests)
        // schedules nothing.
        single<HoldReminderSchedule> { HoldReminderPlanner(reminders = getOrNull<HoldReminders>() ?: NoHoldReminders) }
        // MPC-M1: the third parameter is the link's promo code, null without one.
        viewModel { (slug: String, departureId: String, promoCode: String?) ->
            BookingViewModel(slug, departureId, get(), get(), reminders = get(), promoCode = promoCode)
        }
        // Checkout (M3-M1): the return link comes from :composeApp's entry points; without one none is sent.
        viewModel { (hold: HoldRoute) ->
            HoldViewModel(
                hold,
                get(),
                get(),
                reminders = get(),
                checkout = getOrNull<CheckoutConfig>() ?: CheckoutConfig(),
                connectivity = get(),
            )
        }
        viewModel { ContinueBookingViewModel(get(), get(), reminders = get()) }
        viewModel { (ref: String, offersCancel: Boolean) -> BookingConfirmedViewModel(ref, get(), offersCancel, connectivity = get()) }
        viewModel { (ref: String) -> DateChoiceViewModel(ref, get(), connectivity = get()) }
        viewModel { (ref: String) -> OpenHoldViewModel(ref, get(), get(), errors = get(), reminders = get()) }
    }
