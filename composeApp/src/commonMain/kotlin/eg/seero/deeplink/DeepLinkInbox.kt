package eg.seero.deeplink

import eg.seero.core.common.locale.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * What a [DeepLink] can open. The Home tab's NavHost implements it over its NavController (links open
 * in the Home tab's stack, M4-M8); tests use a fake.
 */
internal interface DeepLinkDestinations {
    /** The language the app shows now. */
    val language: AppLanguage

    /** A booking is under way in the Home tab (date + party, or held seats): see [DeepLinkInbox.dispatch]. */
    val bookingInProgress: Boolean

    /**
     * Stores [language] as the app's language. Every Compose root then redraws in it, and that rebuilds
     * the NavHost asking: so this is all it does, and the link is opened by the rebuilt one.
     */
    fun switchLanguage(language: AppLanguage)

    /**
     * The trip page, with the trip list under it so back goes to the list; on [date] when the link names one, saying a
     * place opened on it when [placeOpened] (a `waitlist_seat_opened` push, M3-M5) and the date is really bookable.
     */
    fun openTrip(
        slug: String,
        date: String? = null,
        placeOpened: Boolean = false,
        promoCode: String? = null,
    )

    /** A campaign's page (MC-M1), placed as [openTrip] places a trip; [promoCode] (MPC-M1) goes to the trips it opens. */
    fun openCollection(
        slug: String,
        promoCode: String? = null,
    )

    /** A host's page (MDL-M2), placed as [openTrip] places a trip. */
    fun openHost(slug: String)

    /**
     * Search (MDL-M2) with [query] in its field and searched; a [category] alone is that category's page. Placed as
     * [openTrip] places a trip.
     */
    fun openSearch(
        query: String?,
        category: String?,
    )

    /**
     * A booking's page (MDL-M2): its ticket when this phone keeps booking [ref] (the signed-in account's, in My trips) or
     * holds its seats, otherwise [webUrl] in the browser. Deciding reads the phone's store, so it finishes later.
     */
    fun openBooking(
        ref: String,
        webUrl: String,
    )

    fun openList()
}

/** What a tapped push about a date with too few bookings opens (ML-M1). */
internal sealed interface PushPage {
    /** The traveller's choice for booking [ref]: move or cancel. */
    data class DateChoice(
        val ref: String,
    ) : PushPage

    /** Host mode's page of the date [departureId]. */
    data class HostDate(
        val departureId: String,
    ) : PushPage

    /** Guide mode's Assignments. */
    data object GuideAssignments : PushPage
}

private val PushPage.wellFormed: Boolean
    get() =
        when (this) {
            is PushPage.DateChoice -> HoldRef.matches(ref)
            is PushPage.HostDate -> PUSH_UUID.matches(departureId)
            PushPage.GuideAssignments -> true
        }

/** Where a linked trip page goes on the back stack. */
internal enum class TripLinkPlacement {
    /** Everything above the trip list is dropped: back from the linked trip is the list. */
    AboveList,

    /** On top of what is open: back returns to it. */
    OnTop,
}

/**
 * A booking under way (date + party, or held seats with a live countdown) is kept under a linked
 * trip rather than dropped with its hold (decided 2026-10-09, M1-M2 review S2): Back from the trip
 * returns to it, and the held-seats screen re-reads its deadline when it shows again.
 */
internal fun tripLinkPlacement(bookingInProgress: Boolean): TripLinkPlacement =
    if (bookingInProgress) TripLinkPlacement.OnTop else TripLinkPlacement.AboveList

/**
 * Holds the latest link the platform delivered until the NavHost can open it.
 *
 * The platform entry points ([offer]) and the NavHost ([dispatch]) run at different times: on a cold
 * start the link arrives before there is a NavHost, and the splash screen has to finish first. A
 * newer link replaces one not yet opened; the user tapped it last.
 *
 * It holds the raw URL, not a parsed [DeepLink], so the entry points need no configuration and can
 * offer a link before the app's dependency graph exists.
 */
internal class DeepLinkInbox {
    private val _pending = MutableStateFlow<String?>(null)
    val pending: StateFlow<String?> = _pending.asStateFlow()

    /** The pending link whose `?lang=` was already asked for (see [dispatch]). */
    private var languageAskedFor: String? = null

    /** The pending link a "a place opened" push brought (M3-M5); any other link replacing it clears it. */
    private var placeOpenedFor: String? = null

    private val _pendingHold = MutableStateFlow<String?>(null)

    /**
     * The reference of a hold whose reminder was tapped (M3-M7), until the Home tab's NavHost opens its held seats
     * ([takeHold]). Not a URL: the reminder is the phone's own and has no web page to point at.
     */
    val pendingHold: StateFlow<String?> = _pendingHold.asStateFlow()

    private val _pendingBooking = MutableStateFlow<String?>(null)

    /**
     * The reference of a booking whose push was tapped (M6-M1: cancelled, changed, a host's message), until the Home
     * tab's NavHost opens its details ([takeBooking]). By reference rather than the push's `link` (the web
     * ticket, `/b/{ref}`): a push names a booking of the account's, so it skips the phone-store check a link has (MDL-M2).
     */
    val pendingBooking: StateFlow<String?> = _pendingBooking.asStateFlow()

    private val _pendingAssignment = MutableStateFlow<String?>(null)

    /**
     * The id of a guide assignment whose `guide_assignment` push was tapped (MG-M2), until the Home tab's NavHost opens
     * guide mode's Assignments on it ([takeAssignment]). The push carries no link: the app has the page, the web none.
     */
    val pendingAssignment: StateFlow<String?> = _pendingAssignment.asStateFlow()

    private val _pendingPage = MutableStateFlow<PushPage?>(null)

    /** The page of a tapped push about a date with too few bookings (ML-M1), until the Home tab's NavHost opens it ([takePage]). */
    val pendingPage: StateFlow<PushPage?> = _pendingPage.asStateFlow()

    /** [placeOpened]: tapped on a `waitlist_seat_opened` push (M3-M5), rather than opened from a page or an email. */
    fun offer(
        url: String,
        placeOpened: Boolean = false,
    ) {
        placeOpenedFor = url.takeIf { placeOpened }
        // The last tap wins, whichever kind it was.
        _pendingHold.value = null
        _pendingBooking.value = null
        _pendingAssignment.value = null
        _pendingPage.value = null
        _pending.value = url
    }

    /** A tap on a hold's reminder (M3-M7). A [ref] that is not a booking reference's shape is ignored. */
    fun offerHold(ref: String) {
        if (!HoldRef.matches(ref)) return
        _pending.value = null
        placeOpenedFor = null
        _pendingBooking.value = null
        _pendingAssignment.value = null
        _pendingPage.value = null
        _pendingHold.value = ref
    }

    /** A tap on a booking's push (M6-M1). A [ref] that is not a booking reference's shape is ignored. */
    fun offerBooking(ref: String) {
        if (!HoldRef.matches(ref)) return
        _pending.value = null
        placeOpenedFor = null
        _pendingHold.value = null
        _pendingAssignment.value = null
        _pendingPage.value = null
        _pendingBooking.value = ref
    }

    /** A tap on a `guide_assignment` push (MG-M2). An [id] that is not a UUID's shape is ignored. */
    fun offerAssignment(id: String) {
        if (!PUSH_UUID.matches(id)) return
        _pending.value = null
        placeOpenedFor = null
        _pendingHold.value = null
        _pendingBooking.value = null
        _pendingPage.value = null
        _pendingAssignment.value = id
    }

    /** A tap on a push that opens [page] (ML-M1). One whose reference or id has not its shape is ignored, as for the others. */
    fun offerPage(page: PushPage) {
        if (!page.wellFormed) return
        _pending.value = null
        placeOpenedFor = null
        _pendingHold.value = null
        _pendingBooking.value = null
        _pendingAssignment.value = null
        _pendingPage.value = page
    }

    /** The pending page, exactly once (as [takeHold]). */
    fun takePage(): PushPage? {
        val page = _pendingPage.value ?: return null
        return page.takeIf { _pendingPage.compareAndSet(page, null) }
    }

    /** The pending assignment, exactly once (as [takeHold]). */
    fun takeAssignment(): String? {
        val id = _pendingAssignment.value ?: return null
        return id.takeIf { _pendingAssignment.compareAndSet(id, null) }
    }

    /** The pending booking, exactly once (as [takeHold]). */
    fun takeBooking(): String? {
        val ref = _pendingBooking.value ?: return null
        return ref.takeIf { _pendingBooking.compareAndSet(ref, null) }
    }

    /** The pending hold, exactly once; compareAndSet, so a tap arriving meanwhile stays for the next call. */
    fun takeHold(): String? {
        val ref = _pendingHold.value ?: return null
        return ref.takeIf { _pendingHold.compareAndSet(ref, null) }
    }

    /**
     * Opens the pending link, if any, exactly once.
     *
     * A trip, host or search link in another language than the app's (`?lang=`, M4-M8; MDL-M2) first switches the language and
     * stays pending: the switch rebuilds the NavHost, so a trip opened now would be thrown away with it.
     * The rebuilt NavHost dispatches again and opens it. That second pass opens the link whatever the
     * language then is, so a write that failed (or never arrived) cannot hold the link forever.
     *
     * With a booking under way the language is not switched at all (M4-M8 review #3): the switch would
     * rebuild the NavHost and throw away the date + party step the linked trip is meant to sit on top
     * of (M1-M2 S2). The trip opens on top, in the reader's language; the link's language is skipped,
     * not saved for later. A switch that does happen is kept, like a pick in Settings.
     */
    fun dispatch(
        parser: DeepLinkParser,
        destinations: DeepLinkDestinations,
    ) {
        val url = _pending.value ?: return
        val link = parser.parse(url)
        val wanted = link.language
        val asksAnotherLanguage = wanted != null && wanted != destinations.language && languageAskedFor != url
        if (asksAnotherLanguage && !destinations.bookingInProgress) {
            languageAskedFor = url
            destinations.switchLanguage(wanted)
            return
        }
        // compareAndSet, so a link offered while this one is being opened is kept for the next dispatch.
        if (!_pending.compareAndSet(url, null)) return
        languageAskedFor = null
        val placeOpened = placeOpenedFor == url
        placeOpenedFor = null
        when (link) {
            is DeepLink.Trip ->
                destinations.openTrip(link.slug, link.date, placeOpened = placeOpened && link.date != null, promoCode = link.promoCode)
            is DeepLink.Collection -> destinations.openCollection(link.slug, link.promoCode)
            is DeepLink.Host -> destinations.openHost(link.slug)
            is DeepLink.Search -> destinations.openSearch(link.query, link.category)
            is DeepLink.Booking -> destinations.openBooking(link.ref, link.webUrl)
            DeepLink.Unknown -> destinations.openList()
        }
    }
}

/**
 * A booking reference (`BRL-7K4M2X9P`, openapi `HeldSeats.ref`) loosely: letters, digits and dashes. The tap's extras
 * reach an exported activity, so anything else is not passed on; the held seats then check it is this device's hold.
 */
private val HoldRef = Regex("^[A-Za-z0-9-]{1,64}$")

/** A guide assignment's or a date's id (openapi `format: uuid`): anything else in a push is not passed on. */
private val PUSH_UUID = Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

/**
 * The one inbox per process. The OS delivers links to the process (Activity intent, SwiftUI
 * `onOpenURL`), and on iOS that can happen before Koin has started, so this is not a Koin binding.
 */
internal val AppDeepLinkInbox = DeepLinkInbox()
