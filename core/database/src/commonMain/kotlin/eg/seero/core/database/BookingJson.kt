package eg.seero.core.database

import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/*
 * The few fields of an openapi `Booking` the store itself needs, read from the server's JSON so every feature keeps a
 * booking the same way. Everything else stays in the JSON for the features' own DTOs.
 */

/**
 * [booking] (an openapi `Booking` object) as a row to keep: its `ref`, `status`, the day its trip ends (`returnDate`,
 * else `date`) and its trip's `slug`. Null when one of the contract's required fields is missing or `date` is not a day:
 * a row that cannot be pruned is not kept.
 */
fun storedBookingOf(booking: JsonObject): StoredBooking? {
    val ref = booking.string("ref") ?: return null
    val status = booking.string("status") ?: return null
    val lastDay = (booking.string("returnDate") ?: booking.string("date"))?.toLocalDateOrNull() ?: return null
    val slug = (booking["trip"] as? JsonObject)?.string("slug")
    return StoredBooking(ref = ref, status = status, lastDay = lastDay, tripSlug = slug, json = booking.toString())
}

/**
 * The trip text [booking] carries (`trip`: `title`, `cardImage`, and on `getBooking` since MO-B1 `itinerary`), in
 * [language]; null when it names no trip. A list item has no `itinerary`: [TripSnapshot.itineraryJson] is then null and
 * the store keeps the one it has.
 */
fun tripSnapshotOf(
    booking: JsonObject,
    language: String?,
): TripSnapshot? {
    val trip = booking["trip"] as? JsonObject ?: return null
    val slug = trip.string("slug") ?: return null
    return TripSnapshot(
        slug = slug,
        title = trip.string("title"),
        coverJson = (trip["cardImage"] as? JsonObject)?.toString(),
        itineraryJson = (trip["itinerary"] as? JsonArray)?.toString(),
        language = language,
    )
}

private fun JsonObject.string(name: String): String? = (this[name] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

private fun String.toLocalDateOrNull(): LocalDate? =
    try {
        LocalDate.parse(this)
    } catch (_: IllegalArgumentException) {
        null
    }

/**
 * The booking's departure day (`date`, the Cairo calendar day its bus leaves) from [json] (an openapi `Booking`), or null
 * when it has none that parses. A boarding code binds this day (MO-M2): a booking whose day changed has lost its code.
 */
internal fun departureDayOf(json: String): LocalDate? = bookingObject(json)?.string("date")?.toLocalDateOrNull()

/** The departure the booking stands on (`departureId`, MPC-B2), which tells two buses of one day apart; null on an older one. */
internal fun departureIdOf(json: String): String? = bookingObject(json)?.string("departureId")

private fun bookingObject(json: String): JsonObject? =
    try {
        Json.parseToJsonElement(json) as? JsonObject
    } catch (_: SerializationException) {
        null
    }
