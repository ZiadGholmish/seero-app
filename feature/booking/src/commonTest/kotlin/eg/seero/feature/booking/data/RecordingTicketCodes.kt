package eg.seero.feature.booking.data

import eg.seero.core.database.StoreEpoch
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.database.TicketCodeStore
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * A boarding-code store whose writes run one at a time like the real one's (M6-M1 review #1; Room's write transactions
 * since MO-M2): edits run one at a time,
 * each written a moment after it starts, and a save once started is written even if its caller is cancelled. It records
 * every save and remove in order, and how many saves were still being written when each remove was asked for.
 */
internal class RecordingTicketCodes : TicketCodeStore {
    val codes = linkedMapOf<String, StoredTicketCode>()

    /** "save REF" / "remove REF", in the order they were written. */
    val log = mutableListOf<String>()

    /** For each remove, the saves still being written when it was asked for. */
    val savesInFlightAtRemove = mutableListOf<Int>()

    private var savesInFlight = 0
    private val edits = Mutex()

    override suspend fun epoch(): StoreEpoch = StoreEpoch(0)

    override suspend fun code(ref: String): StoredTicketCode? = codes[ref]

    override suspend fun saveCode(
        code: StoredTicketCode,
        epoch: StoreEpoch,
    ): Boolean {
        savesInFlight++
        try {
            withContext(NonCancellable) {
                edits.withLock {
                    delay(WRITE_MS)
                    codes[code.ref] = code
                    log += "save ${code.ref}"
                }
            }
        } finally {
            savesInFlight--
        }
        return true
    }

    override suspend fun confirmCode(
        ref: String,
        etag: String?,
        checkedAt: Instant,
        skew: Duration,
        epoch: StoreEpoch,
    ): Boolean = codes.containsKey(ref)

    override suspend fun forgetCode(ref: String) {
        savesInFlightAtRemove += savesInFlight
        edits.withLock {
            codes.remove(ref)
            log += "remove $ref"
        }
    }

    private companion object {
        const val WRITE_MS = 10L
    }
}
