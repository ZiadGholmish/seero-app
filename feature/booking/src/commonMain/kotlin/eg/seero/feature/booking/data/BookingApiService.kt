package eg.seero.feature.booking.data

import eg.seero.core.common.result.AppResult
import eg.seero.core.network.Conditional
import eg.seero.core.network.auth.withInstallSecret
import eg.seero.core.network.callApi
import eg.seero.core.network.callApiConditional
import eg.seero.core.network.ifNoneMatch
import eg.seero.feature.booking.model.AccountContactDto
import eg.seero.feature.booking.model.AnswerDateChoiceRequest
import eg.seero.feature.booking.model.BookingCancellationQuoteDto
import eg.seero.feature.booking.model.BookingDateChangeOptionsDto
import eg.seero.feature.booking.model.BookingDateChoiceDto
import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingGuideDto
import eg.seero.feature.booking.model.BookingTripDto
import eg.seero.feature.booking.model.CancelMyBookingRequest
import eg.seero.feature.booking.model.ChangeBookingDateRequest
import eg.seero.feature.booking.model.ChangePickupRequest
import eg.seero.feature.booking.model.GuideReportReceiptDto
import eg.seero.feature.booking.model.HeldSeatsDto
import eg.seero.feature.booking.model.PaymentStartedDto
import eg.seero.feature.booking.model.PlaceHoldRequest
import eg.seero.feature.booking.model.PromoPreviewDto
import eg.seero.feature.booking.model.PromoPreviewRequest
import eg.seero.feature.booking.model.ReportBookingGuideRequest
import eg.seero.feature.booking.model.StartPaymentRequest
import eg.seero.feature.booking.model.TicketCodeDto
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.JsonObject

internal class BookingApiService(
    private val client: HttpClient,
) {
    /** `getTrip`: the heading, price and party limit of the date + party screen. */
    suspend fun tripBySlug(slug: String): AppResult<BookingTripDto> =
        callApi {
            client.get("trips/$slug")
        }

    /** `listTripDepartures`: the dates with live seat counts (display hints only). */
    suspend fun departuresFor(slug: String): AppResult<List<BookingDepartureDto>> =
        callApi {
            client.get("trips/$slug/departures")
        }

    /**
     * `placeHold`: claims seats. Can fail even against a departure that looked bookable a second ago:
     * the backend claims seats with a single conditional update, so whoever loses that race gets
     * `NO_SEATS_AVAILABLE` rather than an oversold boat.
     */
    suspend fun placeHold(request: PlaceHoldRequest): AppResult<HeldSeatsDto> =
        callApi {
            client.post("bookings") {
                // So a signed-in account can claim this device's anonymous hold (M3-B1), and with the install's secret
                // (M3-B13a, openapi `HoldInstallSecret`) so a lapse counts against this install only when it proves it.
                withInstallSecret()
                setBody(request)
            }
        }

    /**
     * `previewPromoCode` (MPC-B1): what a hold with this code would charge, or why the code does not apply (a 200 either
     * way). Public and rate-limited per device (RATE_LIMITED), so the checkout asks only for a code worth asking about.
     */
    suspend fun previewPromo(request: PromoPreviewRequest): AppResult<PromoPreviewDto> =
        callApi {
            client.post("promo/preview") { setBody(request) }
        }

    /**
     * A reference alone is not enough to read someone's booking. A guest who never made an account
     * proves ownership with [phone]; a signed-in customer proves it with the token the client sends.
     */
    suspend fun bookingByRef(
        ref: String,
        phone: String? = null,
    ): AppResult<BookingDto> =
        callApi {
            client.get("bookings/$ref") {
                phone?.let { parameter("phone", it) }
            }
        }

    /**
     * `getBooking` for the signed-in account's own booking (its token, which the client adds), as the server sent it
     * (openapi `Booking`), so the phone keeps it whole for offline use (MO-M1). [etag] is the one kept with it: the
     * server answers 304 while nothing it shows has changed (MO-B1).
     */
    suspend fun bookingAnswer(
        ref: String,
        etag: String?,
    ): AppResult<Conditional<JsonObject>> =
        callApiConditional {
            client.get("bookings/$ref") { ifNoneMatch(etag) }
        }

    /**
     * `getBookingTicket` (M5-B6): the booking's boarding QR. Ownership as for [bookingByRef]: the signed-in customer's
     * token, which the client adds. 409 `TICKET_NOT_AVAILABLE` when the booking has none (not confirmed, past, called
     * off); 404 as for an unknown reference. [etag] is the kept code's tag (MO-M2): the server answers 304 while the code
     * is unchanged, and the answer's `Date` is the server's clock the code's window is judged by.
     */
    suspend fun ticket(
        ref: String,
        etag: String? = null,
    ): AppResult<Conditional<TicketCodeDto>> =
        callApiConditional {
            client.get("bookings/$ref/ticket") { ifNoneMatch(etag) }
        }

    /**
     * `getBookingCancellationQuote` (M6-B10): whether the booking can be cancelled now and what that gives back. Changes
     * nothing. Ownership as for [bookingByRef]; the details send the account's token alone.
     */
    suspend fun cancellationQuote(ref: String): AppResult<BookingCancellationQuoteDto> =
        callApi {
            client.get("bookings/$ref/cancellation-quote")
        }

    /**
     * `cancelBooking` (M6-B10): the traveller cancels their paid booking; answers the booking with its `cancellation`, also
     * on a retry and for a booking already cancelled. [idempotencyKey] is one per cancel the traveller confirms, the same
     * on every retry of it. [phone] is a guest's proof of ownership, in the body (never the URL); with none, no body.
     */
    suspend fun cancel(
        ref: String,
        idempotencyKey: String,
        phone: String? = null,
    ): AppResult<Conditional<JsonObject>> =
        // Conditional only for what it carries besides the body: the booking as the server sent it, kept whole for
        // offline use, and the language it was asked in (MO-M1). A POST is never answered 304.
        callApiConditional {
            client.post("bookings/$ref/cancel") {
                header(IDEMPOTENCY_KEY, idempotencyKey)
                phone?.let { setBody(CancelMyBookingRequest(phone = it)) }
            }
        }

    /**
     * `changeMyBookingPickup` (MK-B1): moves the signed-in account's booking to another of its trip's pickups, until the
     * date's booking cutoff; answers the booking as `getBooking` reads it, kept whole for offline use as [cancel]'s is.
     * CONFLICT `PICKUP_CHANGE_CLOSED` once it can no longer change; VALIDATION_FAILED `PICKUP_UNKNOWN` for a pickup that
     * is not the trip's now.
     */
    suspend fun changePickup(
        ref: String,
        pickupId: String,
    ): AppResult<Conditional<JsonObject>> =
        callApiConditional {
            client.patch("me/bookings/$ref/pickup") { setBody(ChangePickupRequest(pickupId)) }
        }

    /**
     * `listMyBookingGuides` (MGV-B1): the guides who worked [ref]'s date, once it has ended (an empty list before, and when
     * none did), each with `reported`. FORBIDDEN unless the booking is paid on a date not called off.
     */
    suspend fun bookingGuides(ref: String): AppResult<List<BookingGuideDto>> =
        callApi {
            client.get("me/bookings/${ref.encodeURLPathPart()}/guides")
        }

    /**
     * `reportMyBookingGuide` (MGV-B1, 201): a reason and an optional note about one of [bookingGuides], read by staff only;
     * the guide is never told who reported. CONFLICT `GUIDE_REPORT_TOO_EARLY` / `GUIDE_REPORT_OPEN`, NOT_FOUND for a guide
     * who did not work the date, RATE_LIMITED.
     */
    suspend fun reportGuide(
        ref: String,
        request: ReportBookingGuideRequest,
    ): AppResult<GuideReportReceiptDto> =
        callApi {
            client.post("me/bookings/${ref.encodeURLPathPart()}/guide-reports") { setBody(request) }
        }

    /**
     * `getMyBookingDateChangeOptions` (MR-B1): whether the signed-in account's booking may move to another date of its trip
     * now, and to which (with seats for the whole party, at the price it paid). Changes nothing.
     */
    suspend fun dateChangeOptions(ref: String): AppResult<BookingDateChangeOptionsDto> =
        callApi {
            client.get("me/bookings/$ref/change-date/options")
        }

    /**
     * `changeMyBookingDate` (MR-B1): moves the signed-in account's paid booking to another date of its trip; answers the
     * booking as `getBooking` reads it on its new date, kept whole for offline use as [cancel]'s is. Its boarding code
     * changes with it. Asking for the date it is already on answers it unchanged.
     */
    suspend fun changeDate(
        ref: String,
        request: ChangeBookingDateRequest,
    ): AppResult<Conditional<JsonObject>> =
        callApiConditional {
            client.post("me/bookings/$ref/change-date") { setBody(request) }
        }

    /** `getMyBookingDateChoice` (ML-B2): the choice when the booking's date has too few bookings; NOT_FOUND when never asked. */
    suspend fun dateChoice(ref: String): AppResult<BookingDateChoiceDto> =
        callApi {
            client.get("me/bookings/${ref.encodeURLPathPart()}/date-choice")
        }

    /**
     * `answerMyBookingDateChoice` (ML-B2): moves the booking or cancels it with everything back; answers the booking, kept
     * whole for offline use as [changeDate]'s is. Idempotent without a key: the same body again changes nothing.
     */
    suspend fun answerDateChoice(
        ref: String,
        request: AnswerDateChoiceRequest,
    ): AppResult<Conditional<JsonObject>> =
        callApiConditional {
            client.post("me/bookings/${ref.encodeURLPathPart()}/date-choice") { setBody(request) }
        }

    /**
     * `getBooking` as the held-seats screen reads it: the fresh `holdExpiresAt` + `serverNow` the
     * countdown re-syncs from, and the trip summary. [phone] proves a guest's ownership; Ktor encodes
     * its `+` as `%2B` (a bare `+` in a query decodes as a space).
     */
    suspend fun heldBooking(
        ref: String,
        phone: String,
    ): AppResult<BookingDto> =
        callApi {
            client.get("bookings/$ref") { parameter("phone", phone) }
        }

    /** `releaseHold`: 204 on success (also when already released or expired), `CONFLICT` once payment started. */
    suspend fun releaseHold(
        ref: String,
        phone: String,
    ): AppResult<Unit> =
        callApi {
            client.delete("bookings/$ref/hold") { parameter("phone", phone) }
        }

    /**
     * `startPayment` (M3-B2): needs the customer's token, which the client adds while signed in. Answers the hosted
     * checkout to open (`REDIRECT`) or nothing to open (`WALLET_PENDING`); either way the outcome comes by polling
     * [heldBooking]. `PAYMENT_DECLINED` and a 500 leave the booking HELD, so the person may try again.
     */
    suspend fun startPayment(
        ref: String,
        request: StartPaymentRequest,
    ): AppResult<PaymentStartedDto> =
        callApi {
            client.post("bookings/$ref/payments") { setBody(request) }
        }

    /**
     * `abandonPayment` (2026-11-19): give up the payment under way to pay another way (PAYMENT_PENDING back to HELD).
     * Needs the customer's token, which the client adds; no body and no `Idempotency-Key` (idempotent by result: an
     * already-HELD booking answers 200 too). Answers the booking as [heldBooking] reads it, with its `paymentMethods` and
     * unchanged `holdExpiresAt`. CONFLICT when it is already paid; HOLD_EXPIRED when under a minute is left or it lapsed.
     */
    suspend fun abandonPayment(ref: String): AppResult<BookingDto> =
        callApi {
            client.post("bookings/$ref/payments/abandon")
        }

    /** `getMe` (MP-M5): the signed-in account's name and phone, which "Your details" starts with. Read only. */
    suspend fun me(): AppResult<AccountContactDto> = callApi { client.get("me") }

    private companion object {
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
    }
}
