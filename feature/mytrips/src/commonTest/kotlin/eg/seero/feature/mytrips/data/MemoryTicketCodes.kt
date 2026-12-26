package eg.seero.feature.mytrips.data

import eg.seero.core.database.StoreEpoch
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.database.TicketCodeStore
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The boarding codes kept on the phone (core:database's store, MO-M2) as a map, with the store's epoch rule: [clear] (the
 * account's clear) bumps it, and a write with an older one is refused, as the real store does.
 */
internal class MemoryTicketCodes : TicketCodeStore {
    val codes = linkedMapOf<String, StoredTicketCode>()
    private var epoch = 0L

    /** Every 304 confirmed, by reference. */
    val confirmed = mutableListOf<String>()

    override suspend fun epoch(): StoreEpoch = StoreEpoch(epoch)

    override suspend fun code(ref: String): StoredTicketCode? = codes[ref]

    override suspend fun saveCode(
        code: StoredTicketCode,
        epoch: StoreEpoch,
    ): Boolean {
        if (epoch.value != this.epoch) return false
        codes[code.ref] = code
        return true
    }

    override suspend fun confirmCode(
        ref: String,
        etag: String?,
        checkedAt: Instant,
        skew: Duration,
        epoch: StoreEpoch,
    ): Boolean {
        val kept = codes[ref]?.takeIf { it.etag == etag } ?: return false
        if (epoch.value != this.epoch) return false
        codes[ref] = kept.copy(checkedAt = checkedAt, skew = skew)
        confirmed += ref
        return true
    }

    override suspend fun forgetCode(ref: String) {
        codes.remove(ref)
    }

    /** The account's clear ([eg.seero.core.database.BookingStore.clearAccount] drops the codes with the bookings). */
    fun clear() {
        codes.clear()
        epoch++
    }
}
