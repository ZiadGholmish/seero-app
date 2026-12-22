package eg.seero.core.network

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.fromHttpToGmtDate
import io.ktor.serialization.ContentConvertException
import io.ktor.util.network.UnresolvedAddressException
import io.ktor.utils.io.errors.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlin.time.Instant

/**
 * Runs one API call and turns every outcome into an [AppResult].
 *
 * What this centralises, so no repository repeats it: unwrapping the
 * `{ success, data, error }` envelope, mapping transport failures to a typed
 * [AppError], letting `CancellationException` through so structured concurrency
 * still works, and treating `success: false` as a failure regardless of the
 * HTTP status.
 */
suspend inline fun <reified T> callApi(crossinline block: suspend () -> HttpResponse): AppResult<T> =
    catchingTransport { block().toAppResult<T>() }

/**
 * [callApi] for a read the server may answer `304 Not Modified` (MO-B1: `listMyBookings`, `getBooking`,
 * `getBookingTicket` with `If-None-Match`, see [ifNoneMatch]). A 200 is [Conditional.Fresh] with its body; a 304 is
 * [Conditional.NotModified], no body: the stored answer is still the server's. Both carry the answer's `ETag` and the
 * server's clock from its `Date` header (on a 304 the stored `serverNow` is old; openapi `NotModified`). Every other
 * outcome is what [callApi] makes of it.
 */
suspend inline fun <reified T> callApiConditional(crossinline block: suspend () -> HttpResponse): AppResult<Conditional<T>> =
    catchingTransport {
        val response = block()
        val etag = response.headers[HttpHeaders.ETag]
        val serverTime = response.serverTime()
        // The language this request asked in, from the request itself: a switch while it was on its way does not relabel it.
        val language = response.call.request.headers[HttpHeaders.AcceptLanguage]
        if (response.status == HttpStatusCode.NotModified) {
            AppResult.Success(Conditional.NotModified(etag, serverTime, language))
        } else {
            when (val result = response.toAppResult<T>()) {
                is AppResult.Success -> AppResult.Success(Conditional.Fresh(result.data, etag, serverTime, language))
                is AppResult.Failure -> result
            }
        }
    }

/** A conditional read's answer ([callApiConditional]). */
sealed interface Conditional<out T> {
    /** The answer's `ETag`, to send back as `If-None-Match` next time; null when the server sent none. */
    val etag: String?

    /** The server's clock when it answered (the `Date` header, whole seconds); null when absent or unreadable. */
    val serverTime: Instant?

    /** The `Accept-Language` the request was sent with, the language the answer is in; null when none was sent. */
    val language: String?

    data class Fresh<T>(
        val data: T,
        override val etag: String?,
        override val serverTime: Instant?,
        override val language: String? = null,
    ) : Conditional<T>

    data class NotModified(
        override val etag: String?,
        override val serverTime: Instant?,
        override val language: String? = null,
    ) : Conditional<Nothing>
}

/** Sends [etag] as `If-None-Match` (MO-B1), so an unchanged answer costs a bodiless 304; nothing when there is none. */
fun HttpRequestBuilder.ifNoneMatch(etag: String?) {
    if (!etag.isNullOrBlank()) header(HttpHeaders.IfNoneMatch, etag)
}

/**
 * The contract's JSON settings (unknown keys ignored, absent nulls allowed), the client's own: for a feature that keeps
 * an answer's raw JSON (MO-M1, the bookings kept for offline use) and decodes it with its DTOs, now or later.
 */
val contractJson: Json get() = HttpClientFactory.json

/** [element] as [T], as [callApi] would have decoded it: a shape that does not match is [AppError.Serialization]. */
inline fun <reified T> decodeContract(element: JsonElement): AppResult<T> =
    try {
        AppResult.Success(contractJson.decodeFromJsonElement<T>(element))
    } catch (serialization: SerializationException) {
        AppResult.Failure(AppError.Serialization(serialization.message))
    }

/** [json] (an answer kept earlier) as [T], or null when it no longer decodes (a DTO changed since it was kept). */
inline fun <reified T> decodeKept(json: String): T? =
    try {
        contractJson.decodeFromString<T>(json)
    } catch (_: SerializationException) {
        null
    }

/**
 * The one place transport failures become an [AppResult] ([callApi], [callApiConditional]): typed [AppError]s for the
 * network, a timeout and a body that is not the contract, and `CancellationException` let through so structured
 * concurrency still works.
 */
@PublishedApi
internal inline fun <R> catchingTransport(block: () -> AppResult<R>): AppResult<R> =
    try {
        block()
    } catch (cancellation: CancellationException) {
        // Never swallowed: a cancelled coroutine must stay cancelled.
        throw cancellation
    } catch (serialization: SerializationException) {
        // The body did not match the contract. Never retryable — it is a bug.
        AppResult.Failure(AppError.Serialization(serialization.message))
    } catch (_: UnresolvedAddressException) {
        AppResult.Failure(AppError.Network)
    } catch (_: HttpRequestTimeoutException) {
        AppResult.Failure(AppError.Timeout)
    } catch (_: IOException) {
        AppResult.Failure(AppError.Network)
    }

/**
 * The response as the contract reads it: `204 No Content` (e.g. `releaseHold`) is a success for Unit callers; the
 * `{ success, data, error }` envelope otherwise, `success: false` a failure whatever the HTTP status.
 */
@PublishedApi
internal suspend inline fun <reified T> HttpResponse.toAppResult(): AppResult<T> {
    val response = this
    // `204 No Content` has no envelope to decode, and no Content-Type either, so it would otherwise read as
    // NON_JSON_RESPONSE: a success reported as a failure.
    val envelope: ApiEnvelope<T>? =
        if (response.status == HttpStatusCode.NoContent) null else response.decodeEnvelopeOrNull()

    return when {
        response.status == HttpStatusCode.NoContent && Unit is T -> AppResult.Success(Unit as T)

        envelope == null ->
            // Not JSON at all: a proxy's HTML 502, a captive portal, an
            // empty body from a crashed server. There is no error code to
            // report, so the status is all the UI gets.
            AppResult.Failure(
                AppError.Api(
                    code = ApiErrorCodes.NON_JSON_RESPONSE,
                    message = null,
                    httpStatus = response.status.value,
                ),
            )

        envelope.success && envelope.data != null -> AppResult.Success(envelope.data)

        // A successful envelope with no data (`ApiResponse.ok(null)`). Only Unit callers can
        // accept it.
        envelope.success && Unit is T -> AppResult.Success(Unit as T)

        else ->
            AppResult.Failure(
                AppError.Api(
                    code = envelope.error?.code ?: ApiErrorCodes.UNKNOWN,
                    message = envelope.error?.message,
                    httpStatus = response.status.value,
                    reason = envelope.error?.reason,
                    // The body's figure first; the header says the same (openapi `HoldBlocked`), for a body without it.
                    // Either one ≤ 0 breaks the contract (at least 1) and is dropped, not shown as "in 1 minute".
                    retryAfterSeconds =
                        envelope.error?.retryAfter?.takeIf { it > 0 }
                            ?: response.headers[HttpHeaders.RetryAfter]?.toLongOrNull()?.takeIf { it > 0 },
                    violatedFields =
                        envelope.error
                            ?.violations
                            .orEmpty()
                            .map { it.field }
                            .distinct(),
                ),
            )
    }
}

/** The `Date` header as an instant (HTTP-date, RFC 1123), or null when it is missing or not one. */
@PublishedApi
internal fun HttpResponse.serverTime(): Instant? =
    headers[HttpHeaders.Date]?.let { raw ->
        try {
            Instant.fromEpochMilliseconds(raw.fromHttpToGmtDate().timestamp)
        } catch (_: IllegalStateException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

/**
 * Reads the envelope, or null when the body is not the contract's JSON.
 *
 * Ktor wraps a `SerializationException` in a [ContentConvertException] and
 * raises [NoTransformationFoundException] when the body is not JSON at all;
 * neither is an `IOException`, so both would otherwise escape [callApi] and
 * crash the caller.
 */
@PublishedApi
internal suspend inline fun <reified T> HttpResponse.decodeEnvelopeOrNull(): ApiEnvelope<T>? =
    try {
        body<ApiEnvelope<T>>()
    } catch (_: NoTransformationFoundException) {
        null
    } catch (convert: ContentConvertException) {
        throw SerializationException(convert.message, convert)
    }
