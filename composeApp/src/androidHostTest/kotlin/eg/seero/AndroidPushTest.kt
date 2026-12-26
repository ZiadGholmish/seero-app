package eg.seero

import android.app.Application
import android.content.Intent
import eg.seero.core.common.locale.AppLanguage
import eg.seero.deeplink.AppDeepLinkInbox
import eg.seero.deeplink.DeepLinkDestinations
import eg.seero.deeplink.DeepLinkParser
import eg.seero.deeplink.PushPage
import eg.seero.push.PUSH_ASSIGNMENT_ID
import eg.seero.push.PUSH_DEPARTURE_ID
import eg.seero.push.PUSH_LINK
import eg.seero.push.PUSH_REF
import eg.seero.push.PUSH_TYPE
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * M3-M5 review #5: a tap on a push the system showed in the background reaches MainActivity as the launcher intent
 * with the push's data as string extras ([AndroidPush.openFromExtras]): its link waits in the deep-link inbox, and a
 * "place opened" push opens the trip saying so. An intent without our link is not a push.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class AndroidPushTest {
    private class Opened : DeepLinkDestinations {
        val trips = mutableListOf<Triple<String, String?, Boolean>>()
        override val language = AppLanguage.ARABIC
        override val bookingInProgress = false

        override fun switchLanguage(language: AppLanguage) = Unit

        override fun openTrip(
            slug: String,
            date: String?,
            placeOpened: Boolean,
            promoCode: String?,
        ) {
            trips += Triple(slug, date, placeOpened)
        }

        override fun openCollection(
            slug: String,
            promoCode: String?,
        ) = Unit

        override fun openHost(slug: String) = Unit

        override fun openSearch(
            query: String?,
            category: String?,
        ) = Unit

        override fun openBooking(
            ref: String,
            webUrl: String,
        ) = Unit

        override fun openList() = Unit
    }

    private val parser = DeepLinkParser(host = HOST, allowsHttp = false)

    /** The inbox is one per process: whatever a test left in it is opened (and so dropped) before the next. */
    @After
    fun drainInbox() {
        AppDeepLinkInbox.dispatch(parser, Opened())
        AppDeepLinkInbox.takeHold()
        AppDeepLinkInbox.takeBooking()
        AppDeepLinkInbox.takeAssignment()
        AppDeepLinkInbox.takePage()
    }

    @Test
    fun `a tapped place-opened push opens its trip on that date - saying a place opened`() {
        val tap =
            Intent(Intent.ACTION_MAIN)
                .putExtra(PUSH_LINK, "https://$HOST/t/burullus-dawn?date=2026-10-24")
                .putExtra(PUSH_TYPE, "waitlist_seat_opened")

        assertTrue(AndroidPush.openFromExtras(tap))

        val opened = Opened()
        AppDeepLinkInbox.dispatch(parser, opened)
        assertEquals(listOf<Triple<String, String?, Boolean>>(Triple("burullus-dawn", "2026-10-24", true)), opened.trips)
    }

    @Test
    fun `another push type opens its link without the claim`() {
        AndroidPush.openFromExtras(
            Intent().putExtra(PUSH_LINK, "https://$HOST/t/burullus-dawn?date=2026-10-24").putExtra(PUSH_TYPE, "broadcast"),
        )

        val opened = Opened()
        AppDeepLinkInbox.dispatch(parser, opened)
        assertEquals(listOf<Triple<String, String?, Boolean>>(Triple("burullus-dawn", "2026-10-24", false)), opened.trips)
    }

    @Test
    fun `an intent without our link is not a push`() {
        assertFalse(AndroidPush.openFromExtras(Intent(Intent.ACTION_MAIN)))
        assertNull(AppDeepLinkInbox.pending.value)
    }

    @Test
    fun `a tapped hold reminder opens that hold's seats - not a link`() {
        val tap = Intent(Intent.ACTION_MAIN).putExtra(PUSH_TYPE, "hold_expiring").putExtra(PUSH_REF, "BRL-7K4M2X9P")

        assertTrue(AndroidPush.openFromExtras(tap))

        assertEquals("BRL-7K4M2X9P", AppDeepLinkInbox.takeHold())
        assertNull(AppDeepLinkInbox.pending.value)
    }

    @Test
    fun `a ref on another push type is not a hold to open`() {
        assertFalse(AndroidPush.openFromExtras(Intent().putExtra(PUSH_TYPE, "broadcast").putExtra(PUSH_REF, "BRL-7K4M2X9P")))
        assertNull(AppDeepLinkInbox.pendingHold.value)
    }

    @Test
    fun `a tapped booking push opens that booking's details by reference - not its web ticket link - M6-M1`() {
        listOf("booking_cancelled", "booking_changed", "host_message", "booking_date_changed").forEach { type ->
            val tap =
                Intent(Intent.ACTION_MAIN)
                    .putExtra(PUSH_TYPE, type)
                    .putExtra(PUSH_LINK, "https://$HOST/b/BRL-7K4M2X9P")
                    .putExtra(PUSH_REF, "BRL-7K4M2X9P")

            assertTrue(AndroidPush.openFromExtras(tap))

            assertEquals("BRL-7K4M2X9P", AppDeepLinkInbox.takeBooking(), type)
            assertNull(AppDeepLinkInbox.pending.value, type)
        }
    }

    @Test
    fun `a tapped guide_assignment push opens guide mode's Assignments on it - MG-M2`() {
        val id = "7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d"
        val tap = Intent(Intent.ACTION_MAIN).putExtra(PUSH_TYPE, "guide_assignment").putExtra(PUSH_ASSIGNMENT_ID, id)

        assertTrue(AndroidPush.openFromExtras(tap))

        assertEquals(id, AppDeepLinkInbox.takeAssignment())
        assertNull(AppDeepLinkInbox.pending.value)
    }

    @Test
    fun `an assignment id on another push type opens nothing`() {
        assertFalse(
            AndroidPush.openFromExtras(
                Intent().putExtra(PUSH_TYPE, "broadcast").putExtra(PUSH_ASSIGNMENT_ID, "7b0e2c1a-4d5f-4a8b-9c3d-1e2f3a4b5c6d"),
            ),
        )
        assertNull(AppDeepLinkInbox.pendingAssignment.value)
    }

    @Test
    fun `a tapped date choice push opens the choice - not its web ticket link - ML-M1`() {
        listOf("booking_date_choice", "booking_date_choice_reminder").forEach { type ->
            val tap =
                Intent(Intent.ACTION_MAIN)
                    .putExtra(PUSH_TYPE, type)
                    .putExtra(PUSH_LINK, "https://$HOST/b/BRL-7K4M2X9P")
                    .putExtra(PUSH_REF, "BRL-7K4M2X9P")

            assertTrue(AndroidPush.openFromExtras(tap))

            assertEquals(PushPage.DateChoice("BRL-7K4M2X9P"), AppDeepLinkInbox.takePage(), type)
            assertNull(AppDeepLinkInbox.pending.value, type)
            assertNull(AppDeepLinkInbox.pendingBooking.value, type)
        }
    }

    @Test
    fun `a tapped push about a date opens the host's date or the guide's assignments - ML-M1`() {
        val id = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e"
        val expected = mapOf("host_date_choice_sent" to PushPage.HostDate(id), "crew_date_called_off" to PushPage.GuideAssignments)
        expected.forEach { (type, page) ->
            assertTrue(AndroidPush.openFromExtras(Intent().putExtra(PUSH_TYPE, type).putExtra(PUSH_DEPARTURE_ID, id)))
            assertEquals(page, AppDeepLinkInbox.takePage(), type)
        }
        assertFalse(AndroidPush.openFromExtras(Intent().putExtra(PUSH_TYPE, "from_later").putExtra(PUSH_DEPARTURE_ID, id)))
    }

    private companion object {
        const val HOST = "seero.example"
    }
}
