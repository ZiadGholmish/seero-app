package eg.seero.core.database.room

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface BookingDao {
    // ---------- lists ----------

    @Query("SELECT * FROM booking_summary WHERE owner = :owner AND list = :list ORDER BY position")
    suspend fun summaries(
        owner: String,
        list: String,
    ): List<BookingSummaryEntity>

    /** [summaries] again after every write to the table (MV-M15: the My trips tab's badge follows the kept list). */
    @Query("SELECT * FROM booking_summary WHERE owner = :owner AND list = :list ORDER BY position")
    fun observeSummaries(
        owner: String,
        list: String,
    ): Flow<List<BookingSummaryEntity>>

    /** [ref]'s row; the one of the list confirmed last when both lists have it (a trip moved from the past to a day ahead). */
    @Query(
        "SELECT s.* FROM booking_summary s JOIN booking_list l ON l.owner = s.owner AND l.list = s.list " +
            "WHERE s.owner = :owner AND s.ref = :ref ORDER BY l.fetchedAtMillis DESC LIMIT 1",
    )
    suspend fun summary(
        owner: String,
        ref: String,
    ): BookingSummaryEntity?

    @Query("SELECT MAX(position) FROM booking_summary WHERE owner = :owner AND list = :list")
    suspend fun lastPosition(
        owner: String,
        list: String,
    ): Int?

    /** A newer answer for [ref] (its details, a cancel) replaces its row in every list, in place. */
    @Query(
        "UPDATE booking_summary SET status = :status, lastDay = :lastDay, tripSlug = :tripSlug, json = :json " +
            "WHERE owner = :owner AND ref = :ref",
    )
    suspend fun updateSummaries(
        owner: String,
        ref: String,
        status: String,
        lastDay: String,
        tripSlug: String?,
        json: String,
    )

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSummaries(rows: List<BookingSummaryEntity>)

    @Query("DELETE FROM booking_summary WHERE owner = :owner AND list = :list")
    suspend fun deleteSummaries(
        owner: String,
        list: String,
    )

    @Query("SELECT * FROM booking_list WHERE owner = :owner AND list = :list")
    suspend fun listState(
        owner: String,
        list: String,
    ): BookingListEntity?

    @Upsert
    suspend fun upsertListState(state: BookingListEntity)

    @Query("UPDATE booking_list SET fetchedAtMillis = :fetchedAtMillis WHERE owner = :owner AND list = :list")
    suspend fun touchList(
        owner: String,
        list: String,
        fetchedAtMillis: Long,
    ): Int

    /** The lists showing [ref] no longer hold what their tag names, so the next read must not be answered 304 (ML-M3). */
    @Query(
        "UPDATE booking_list SET etag = NULL " +
            "WHERE owner = :owner AND list IN (SELECT list FROM booking_summary WHERE owner = :owner AND ref = :ref)",
    )
    suspend fun forgetListTags(
        owner: String,
        ref: String,
    )

    // ---------- details ----------

    @Query("SELECT * FROM booking_detail WHERE owner = :owner AND ref = :ref")
    suspend fun detail(
        owner: String,
        ref: String,
    ): BookingDetailEntity?

    @Upsert
    suspend fun upsertDetail(detail: BookingDetailEntity)

    @Query("UPDATE booking_detail SET fetchedAtMillis = :fetchedAtMillis WHERE owner = :owner AND ref = :ref")
    suspend fun touchDetail(
        owner: String,
        ref: String,
        fetchedAtMillis: Long,
    ): Int

    @Query("DELETE FROM booking_detail WHERE owner = :owner AND ref = :ref")
    suspend fun deleteDetail(
        owner: String,
        ref: String,
    )

    @Query("DELETE FROM booking_summary WHERE owner = :owner AND ref = :ref")
    suspend fun deleteSummary(
        owner: String,
        ref: String,
    )

    // ---------- trips ----------

    @Query("SELECT * FROM trip_snapshot WHERE owner = :owner AND slug = :slug")
    suspend fun trip(
        owner: String,
        slug: String,
    ): TripSnapshotEntity?

    @Upsert
    suspend fun upsertTrip(trip: TripSnapshotEntity)

    // ---------- boarding codes (MO-M2) ----------

    @Query("SELECT * FROM ticket_code WHERE owner = :owner AND ref = :ref")
    suspend fun code(
        owner: String,
        ref: String,
    ): TicketCodeEntity?

    @Query("SELECT * FROM ticket_code WHERE owner = :owner")
    suspend fun codes(owner: String): List<TicketCodeEntity>

    @Upsert
    suspend fun upsertCode(code: TicketCodeEntity)

    @Query(
        "UPDATE ticket_code SET checkedAtMillis = :checkedAtMillis, skewMillis = :skewMillis " +
            "WHERE owner = :owner AND ref = :ref AND etag IS :etag",
    )
    suspend fun touchCode(
        owner: String,
        ref: String,
        etag: String?,
        checkedAtMillis: Long,
        skewMillis: Long,
    ): Int

    @Query("DELETE FROM ticket_code WHERE owner = :owner AND ref = :ref")
    suspend fun deleteCode(
        owner: String,
        ref: String,
    )

    /**
     * Upcoming read whole lists every CONFIRMED booking still ahead: a code for none of [refs] is a booking cancelled or
     * moved away meanwhile. A code the server answered after that list ([before]) is newer than it and stays.
     */
    @Query("DELETE FROM ticket_code WHERE owner = :owner AND ref NOT IN (:refs) AND checkedAtMillis < :before")
    suspend fun deleteCodesNotIn(
        owner: String,
        refs: List<String>,
        before: Long,
    )

    @Query("DELETE FROM ticket_code WHERE owner = :owner")
    suspend fun deleteAllCodes(owner: String)

    /** A code whose day is over by the server's clock (the phone's [nowMillis] corrected by the skew kept with it). */
    @Query("DELETE FROM ticket_code WHERE validUntilMillis <= :nowMillis + skewMillis")
    suspend fun pruneCodes(nowMillis: Long)

    // ---------- clearing, pruning ----------

    @Query("DELETE FROM booking_summary WHERE owner = :owner")
    suspend fun deleteAllSummaries(owner: String)

    @Query("DELETE FROM booking_list WHERE owner = :owner")
    suspend fun deleteAllListStates(owner: String)

    @Query("DELETE FROM booking_detail WHERE owner = :owner")
    suspend fun deleteAllDetails(owner: String)

    @Query("DELETE FROM trip_snapshot WHERE owner = :owner")
    suspend fun deleteAllTrips(owner: String)

    @Query("DELETE FROM booking_summary WHERE lastDay < :before")
    suspend fun pruneSummaries(before: String)

    @Query("DELETE FROM booking_detail WHERE lastDay < :before")
    suspend fun pruneDetails(before: String)

    @Query(
        """
        DELETE FROM trip_snapshot WHERE NOT EXISTS (
            SELECT 1 FROM booking_summary s WHERE s.owner = trip_snapshot.owner AND s.tripSlug = trip_snapshot.slug
        ) AND NOT EXISTS (
            SELECT 1 FROM booking_detail d WHERE d.owner = trip_snapshot.owner AND d.tripSlug = trip_snapshot.slug
        )
        """,
    )
    suspend fun pruneOrphanTrips()

    // ---------- epoch ----------

    @Query("SELECT epoch FROM store_epoch WHERE id = $EPOCH_ROW")
    suspend fun epoch(): Long?

    @Upsert
    suspend fun setEpoch(row: StoreEpochEntity)
}
