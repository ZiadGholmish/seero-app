package eg.seero.deeplink

import eg.seero.core.common.locale.AppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeepLinkInboxTest {
    private val parser = DeepLinkParser(host = "seero.eg", allowsHttp = false)
    private val inbox = DeepLinkInbox()
    private val opened = RecordingDestinations()

    @Test
    fun `a tapped hold reminder waits for the NavHost and is taken once`() {
        inbox.offerHold("BRL-7K4M2X9P")

        assertEquals("BRL-7K4M2X9P", inbox.takeHold())
        assertNull(inbox.takeHold())
    }

    @Test
    fun `the last tap wins - a link replaces a pending hold and a hold a pending link`() {
        inbox.offerHold("BRL-7K4M2X9P")
        inbox.offer("https://seero.eg/t/burullus-dawn")
        assertNull(inbox.pendingHold.value)

        inbox.offerHold("BRL-7K4M2X9P")
        assertNull(inbox.pending.value)
        assertEquals("BRL-7K4M2X9P", inbox.pendingHold.value)
    }

    @Test
    fun `a ref that is not a booking reference's shape is ignored`() {
        inbox.offerHold("../../etc")
        inbox.offerHold("")

        assertNull(inbox.pendingHold.value)
    }

    @Test
    fun `a tapped booking push waits for the NavHost and is taken once - M6-M1`() {
        inbox.offerBooking("BRL-7K4M2X9P")

        assertEquals("BRL-7K4M2X9P", inbox.takeBooking())
        assertNull(inbox.takeBooking())
    }

    @Test
    fun `a tapped guide assignment push waits for the NavHost and is taken once - only a UUID - MG-M2`() {
        inbox.offerAssignment("not-an-id")
        assertNull(inbox.pendingAssignment.value)

        inbox.offerAssignment("7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d")
        assertEquals("7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d", inbox.takeAssignment())
        assertNull(inbox.takeAssignment())

        inbox.offerAssignment("7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d")
        inbox.offerBooking("BRL-7K4M2X9P")
        assertNull(inbox.pendingAssignment.value, "the last tap wins")
    }

    @Test
    fun `a tapped too-few-bookings push waits for the NavHost - is taken once - and the last tap wins - ML-M1`() {
        val date = PushPage.HostDate("3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e")
        inbox.offerPage(PushPage.DateChoice("not a ref/.."))
        inbox.offerPage(PushPage.HostDate("not-an-id"))
        assertNull(inbox.pendingPage.value)

        inbox.offerBooking("BRL-7K4M2X9P")
        inbox.offerPage(date)
        assertNull(inbox.pendingBooking.value)
        assertEquals(date, inbox.takePage())
        assertNull(inbox.takePage())

        listOf<() -> Unit>(
            { inbox.offer("https://seero.eg/t/burullus-dawn") },
            { inbox.offerHold("BRL-7K4M2X9P") },
            { inbox.offerBooking("BRL-7K4M2X9P") },
            { inbox.offerAssignment("7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d") },
        ).forEach { later ->
            inbox.offerPage(PushPage.GuideAssignments)
            later()
            assertNull(inbox.pendingPage.value)
        }
    }

    @Test
    fun `the last tap wins between a booking - a hold and a link`() {
        inbox.offerBooking("BRL-7K4M2X9P")
        inbox.offerHold("BRL-OTHER001")
        assertNull(inbox.pendingBooking.value)

        inbox.offerBooking("BRL-7K4M2X9P")
        assertNull(inbox.pendingHold.value)
        assertEquals("BRL-7K4M2X9P", inbox.pendingBooking.value)

        inbox.offer("https://seero.eg/t/burullus-dawn")
        assertNull(inbox.pendingBooking.value)

        inbox.offerBooking("BRL-7K4M2X9P")
        assertNull(inbox.pending.value)
    }

    @Test
    fun `a booking ref that is not a reference's shape is ignored`() {
        inbox.offerBooking("../../etc")
        inbox.offerBooking("")

        assertNull(inbox.pendingBooking.value)
    }

    @Test
    fun `a trip link opens the trip once`() {
        inbox.offer("https://seero.eg/t/burullus-dawn")

        inbox.dispatch(parser, opened)
        inbox.dispatch(parser, opened)

        assertEquals(listOf("trip:burullus-dawn"), opened.calls)
        assertNull(inbox.pending.value)
    }

    @Test
    fun `host - search and booking links open their pages - MDL-M2`() {
        listOf(
            "https://seero.eg/h/burullus-travels",
            "https://seero.eg/s?q=lake+birds&category=on_the_boat",
            "seero://s?category=on_the_boat",
            "https://seero.eg/b/brl-7k4m2x9p",
            "seero://b/BRL-7K4M2X9P",
        ).forEach {
            inbox.offer(it)
            inbox.dispatch(parser, opened)
        }

        assertEquals(
            listOf(
                "host:burullus-travels",
                "search:lake birds/on_the_boat",
                "search:null/on_the_boat",
                "booking:BRL-7K4M2X9P@https://seero.eg/b/BRL-7K4M2X9P",
                "booking:BRL-7K4M2X9P@https://seero.eg/b/BRL-7K4M2X9P",
            ),
            opened.calls,
        )
    }

    @Test
    fun `a host or search link in the other language switches it first - MDL-M2`() {
        inbox.offer("https://seero.eg/h/burullus-travels?lang=en")
        inbox.dispatch(parser, opened)
        opened.language = AppLanguage.ENGLISH
        inbox.dispatch(parser, opened)

        opened.language = AppLanguage.ARABIC
        inbox.offer("seero://s?q=felucca&lang=en")
        inbox.dispatch(parser, opened)
        opened.language = AppLanguage.ENGLISH
        inbox.dispatch(parser, opened)

        assertEquals(listOf("language:en", "host:burullus-travels", "language:en", "search:felucca/null"), opened.calls)
    }

    @Test
    fun `a link waits in the inbox until it is dispatched as on a cold start behind splash`() {
        inbox.offer("https://seero.eg/t/burullus-dawn")

        assertEquals("https://seero.eg/t/burullus-dawn", inbox.pending.value)
        assertTrue(opened.calls.isEmpty())
    }

    @Test
    fun `an unknown link opens the list`() {
        inbox.offer("https://seero.eg/x/BHR-7K2Q")

        inbox.dispatch(parser, opened)

        assertEquals(listOf("list"), opened.calls)
    }

    @Test
    fun `a newer link replaces one not yet opened`() {
        inbox.offer("https://seero.eg/t/first")
        inbox.offer("https://seero.eg/t/second")

        inbox.dispatch(parser, opened)

        assertEquals(listOf("trip:second"), opened.calls)
    }

    @Test
    fun `the same link tapped again after it was opened opens again on a warm start`() {
        inbox.offer("https://seero.eg/t/burullus-dawn")
        inbox.dispatch(parser, opened)
        inbox.offer("https://seero.eg/t/burullus-dawn")
        inbox.dispatch(parser, opened)

        assertEquals(listOf("trip:burullus-dawn", "trip:burullus-dawn"), opened.calls)
    }

    @Test
    fun `nothing pending opens nothing`() {
        inbox.dispatch(parser, opened)

        assertTrue(opened.calls.isEmpty())
    }

    // ---- ?lang= (M4-M8) ----

    @Test
    fun `a link in the other language switches the language first - and stays pending for the rebuilt NavHost`() {
        inbox.offer("https://seero.eg/t/burullus-dawn?lang=en")

        inbox.dispatch(parser, opened)

        assertEquals(listOf("language:en"), opened.calls)
        assertEquals("https://seero.eg/t/burullus-dawn?lang=en", inbox.pending.value)

        // The switch rebuilt the NavHost, now in English; it dispatches again.
        opened.language = AppLanguage.ENGLISH
        inbox.dispatch(parser, opened)

        assertEquals(listOf("language:en", "trip:burullus-dawn"), opened.calls)
        assertNull(inbox.pending.value)
    }

    @Test
    fun `a link in the language already shown opens at once`() {
        opened.language = AppLanguage.ENGLISH
        inbox.offer("https://seero.eg/t/burullus-dawn?lang=en")

        inbox.dispatch(parser, opened)

        assertEquals(listOf("trip:burullus-dawn"), opened.calls)
    }

    @Test
    fun `a link with no lang leaves the language alone`() {
        opened.language = AppLanguage.ENGLISH
        inbox.offer("https://seero.eg/t/burullus-dawn")

        inbox.dispatch(parser, opened)

        assertEquals(listOf("trip:burullus-dawn"), opened.calls)
    }

    @Test
    fun `a language switch that never lands does not hold the link - the second pass opens it`() {
        inbox.offer("https://seero.eg/t/burullus-dawn?lang=en")

        inbox.dispatch(parser, opened)
        // Still Arabic (the write failed): the next dispatch opens the trip anyway, and asks only once.
        inbox.dispatch(parser, opened)

        assertEquals(listOf("language:en", "trip:burullus-dawn"), opened.calls)
        assertNull(inbox.pending.value)
    }

    @Test
    fun `with a booking under way a link in the other language opens at once - in the reader's language`() {
        opened.bookingInProgress = true
        inbox.offer("https://seero.eg/t/burullus-dawn?lang=en")

        inbox.dispatch(parser, opened)

        // No switch: it would rebuild the NavHost and drop the booking the trip goes on top of.
        assertEquals(listOf("trip:burullus-dawn"), opened.calls)
        assertNull(inbox.pending.value)
    }

    @Test
    fun `the same link with lang tapped again later asks for its language again`() {
        inbox.offer("https://seero.eg/t/burullus-dawn?lang=en")
        inbox.dispatch(parser, opened)
        inbox.dispatch(parser, opened)

        // The reader switched back to Arabic in Settings, then tapped the same link again.
        inbox.offer("https://seero.eg/t/burullus-dawn?lang=en")
        inbox.dispatch(parser, opened)

        assertEquals(listOf("language:en", "trip:burullus-dawn", "language:en"), opened.calls)
    }

    @Test
    fun `a linked trip goes on top of a booking under way and above the list otherwise`() {
        assertEquals(TripLinkPlacement.OnTop, tripLinkPlacement(bookingInProgress = true))
        assertEquals(TripLinkPlacement.AboveList, tripLinkPlacement(bookingInProgress = false))
    }

    @Test
    fun `a place-opened push opens the trip on its date and says so - M3-M5`() {
        val inbox = DeepLinkInbox()
        val destinations = RecordingDestinations()

        inbox.offer("https://seero.eg/t/burullus-dawn?date=2026-10-24", placeOpened = true)
        inbox.dispatch(parser, destinations)

        assertEquals(listOf("trip:burullus-dawn@2026-10-24:place-opened"), destinations.calls)
    }

    @Test
    fun `the email's link opens the same date without claiming a place - and a newer link drops the push's claim`() {
        val inbox = DeepLinkInbox()
        val destinations = RecordingDestinations()

        inbox.offer("https://seero.eg/t/burullus-dawn?date=2026-10-24", placeOpened = true)
        inbox.offer("https://seero.eg/t/burullus-dawn?date=2026-10-31")
        inbox.dispatch(parser, destinations)

        assertEquals(listOf("trip:burullus-dawn@2026-10-31"), destinations.calls)
    }

    @Test
    fun `a push whose link names no date claims nothing`() {
        val inbox = DeepLinkInbox()
        val destinations = RecordingDestinations()

        inbox.offer("https://seero.eg/t/burullus-dawn", placeOpened = true)
        inbox.dispatch(parser, destinations)

        assertEquals(listOf("trip:burullus-dawn"), destinations.calls)
    }

    @Test
    fun `a campaign link opens its page - MC-M1 - and never switches the language`() {
        val inbox = DeepLinkInbox()
        val destinations = RecordingDestinations().apply { language = AppLanguage.ENGLISH }

        inbox.offer("https://seero.eg/c/all-in-trips?lang=ar")
        inbox.dispatch(parser, destinations)

        assertEquals(listOf("collection:all-in-trips"), destinations.calls)
        assertNull(inbox.pending.value)
    }

    @Test
    fun `a push whose link is a campaign link opens it like any link`() {
        val inbox = DeepLinkInbox()
        val destinations = RecordingDestinations()

        inbox.offer("https://seero.eg/c/all-in-trips", placeOpened = true)
        inbox.dispatch(parser, destinations)

        assertEquals(listOf("collection:all-in-trips"), destinations.calls)
    }

    @Test
    fun `a link's promo code is handed on with the trip or the campaign`() {
        // MPC-M1: the code rides to the trip page (and from there to the hold), or to the campaign's page.
        inbox.offer("https://seero.eg/t/burullus-dawn?code=summer25")
        inbox.dispatch(parser, opened)
        inbox.offer("https://seero.eg/c/all-in-trips?code=EID10")
        inbox.dispatch(parser, opened)

        assertEquals(listOf("trip:burullus-dawn#SUMMER25", "collection:all-in-trips#EID10"), opened.calls)
    }

    private class RecordingDestinations : DeepLinkDestinations {
        val calls = mutableListOf<String>()

        override var language: AppLanguage = AppLanguage.ARABIC

        override var bookingInProgress: Boolean = false

        override fun switchLanguage(language: AppLanguage) {
            calls += "language:${language.tag}"
        }

        override fun openTrip(
            slug: String,
            date: String?,
            placeOpened: Boolean,
            promoCode: String?,
        ) {
            calls += "trip:$slug" + (date?.let { "@$it" } ?: "") + (if (placeOpened) ":place-opened" else "") +
                (promoCode?.let { "#$it" } ?: "")
        }

        override fun openCollection(
            slug: String,
            promoCode: String?,
        ) {
            calls += "collection:$slug" + (promoCode?.let { "#$it" } ?: "")
        }

        override fun openHost(slug: String) {
            calls += "host:$slug"
        }

        override fun openSearch(
            query: String?,
            category: String?,
        ) {
            calls += "search:$query/$category"
        }

        override fun openBooking(
            ref: String,
            webUrl: String,
        ) {
            calls += "booking:$ref@$webUrl"
        }

        override fun openList() {
            calls += "list"
        }
    }
}
