package eg.seero.feature.booking.data

import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.database.StoreEpoch
import eg.seero.core.database.StoredTicketCode
import eg.seero.core.network.MoneyDto
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.booking.model.AccountContactDto
import eg.seero.feature.booking.model.AnswerDateChoiceRequest
import eg.seero.feature.booking.model.AppliedPromoDto
import eg.seero.feature.booking.model.BookingCalendarDto
import eg.seero.feature.booking.model.BookingCancellationDto
import eg.seero.feature.booking.model.BookingCancellationQuoteDto
import eg.seero.feature.booking.model.BookingDateChangeOptionsDto
import eg.seero.feature.booking.model.BookingDateChoiceDto
import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.BookingDeparturePlaceDto
import eg.seero.feature.booking.model.BookingDto
import eg.seero.feature.booking.model.BookingGuideDto
import eg.seero.feature.booking.model.BookingHostDto
import eg.seero.feature.booking.model.BookingPolicyDto
import eg.seero.feature.booking.model.BookingReviewDto
import eg.seero.feature.booking.model.BookingTripDto
import eg.seero.feature.booking.model.BookingTripSummaryDto
import eg.seero.feature.booking.model.GuideReportReceiptDto
import eg.seero.feature.booking.model.HeldSeatsDto
import eg.seero.feature.booking.model.PaymentActionDto
import eg.seero.feature.booking.model.PaymentStartedDto
import eg.seero.feature.booking.model.PlaceHoldRequest
import eg.seero.feature.booking.model.PromoPreviewDto
import eg.seero.feature.booking.model.PromoPreviewRequest
import eg.seero.feature.booking.model.ReportBookingGuideRequest
import eg.seero.feature.booking.model.StartPaymentRequest
import eg.seero.feature.booking.model.TicketCodeDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.LocalDate
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Hand-written fake: each call answers from a lambda the test sets, and every hold request and
 * departures read is recorded. Unset calls fail loudly with a generic error.
 */
internal class FakeBookingRepository(
    var tripBySlug: suspend (slug: String) -> AppResult<BookingTripDto> = { unset() },
    var departuresFor: suspend (slug: String) -> AppResult<List<BookingDepartureDto>> = { unset() },
    var placeHold: suspend (request: PlaceHoldRequest) -> AppResult<HeldSeatsDto> = { unset() },
    /** `previewPromoCode` (MPC-M1): not served unless a test asks. */
    var previewPromo: suspend (request: PromoPreviewRequest) -> AppResult<PromoPreviewDto> = { unset() },
    var heldBooking: suspend (ref: String, phone: String) -> AppResult<BookingDto> = { _, _ -> unset() },
    var releaseHold: suspend (ref: String, phone: String) -> AppResult<Unit> = { _, _ -> unset() },
    var bookingByRef: suspend (ref: String) -> AppResult<BookingDto> = { unset() },
    var startPayment: suspend (ref: String, request: StartPaymentRequest) -> AppResult<PaymentStartedDto> = { _, _ -> unset() },
    var abandonPayment: suspend (ref: String) -> AppResult<BookingDto> = { unset() },
    /** The boarding code (M5-M4): the contract's example by default, so a confirmed ticket draws its QR. */
    var ticket: suspend (ref: String) -> AppResult<TicketCodeDto> = { AppResult.Success(BookingFixtures.ticketCode()) },
    /** The code kept on the phone: none by default. */
    var savedTicket: suspend (ref: String) -> TicketCodeDto? = { null },
    /**
     * The server's clock the codes are judged by (MO-M2): noon on the contract example's day by default, inside its
     * window, so a code shows as one to board with unless a test moves the clock.
     */
    var ticketClock: () -> Instant = { BookingFixtures.INSIDE_TICKET_DAY },
    /** The cancellation quote (M6-M1): not served by default, so a ticket shows no cancel unless a test asks. */
    var cancellationQuote: suspend (ref: String) -> AppResult<BookingCancellationQuoteDto> = { unset() },
    var cancel: suspend (ref: String, key: String) -> AppResult<BookingDto> = { _, _ -> unset() },
    /** `changeMyBookingPickup` (MK-M1): not served unless a test asks. */
    var changePickup: suspend (ref: String, pickupId: String) -> AppResult<BookingDto> = { _, _ -> unset() },
    /** `getMyBookingDateChangeOptions` (MR-M1): not served unless a test asks, so no ticket offers "Change date". */
    var dateChangeOptions: suspend (ref: String) -> AppResult<BookingDateChangeOptionsDto> = { unset() },
    /** `changeMyBookingDate` (MR-M1): not served unless a test asks. */
    var changeDate: suspend (ref: String, departureId: String, date: LocalDate?) -> AppResult<BookingDto> = { _, _, _ -> unset() },
    /** `getMyBookingDateChoice` and `answerMyBookingDateChoice` (ML-M1): not served unless a test asks. */
    var dateChoice: suspend (ref: String) -> AppResult<BookingDateChoiceDto> = { unset() },
    var answerDateChoice: suspend (ref: String, request: AnswerDateChoiceRequest) -> AppResult<BookingDto> = { _, _ -> unset() },
    /** The account's `getMe` (MP-M5): none by default, so "Your details" starts empty as before unless a test asks. */
    var accountContact: suspend () -> AccountContactDto? = { null },
    /** `listMyBookingGuides` (MGV-M1): not served unless a test asks, so no ticket offers "Report a guide". */
    var bookingGuides: suspend (ref: String) -> AppResult<List<BookingGuideDto>> = { unset() },
    /** `reportMyBookingGuide` (MGV-M1): not served unless a test asks. */
    var reportGuide: suspend (ref: String, request: ReportBookingGuideRequest) -> AppResult<GuideReportReceiptDto> = { _, _ -> unset() },
    /** The booking kept on the phone (MO-M1): none by default, so the details wait on the server as before. */
    var keptBooking: suspend (ref: String) -> KeptBooking? = { null },
    signedIn: Boolean = true,
    /**
     * A store the codes go through as in [DefaultBookingRepository] (M6-M1 review #1): a code read saves into it, a
     * forget removes from it. None by default.
     */
    private val store: RecordingTicketCodes? = null,
) : BookingRepository {
    /** Signed in by default: most checkout tests are about what happens once paying is allowed. */
    override val session = MutableStateFlow<SessionState>(if (signedIn) SIGNED_IN else SessionState.SignedOut)

    /** Every payment started, in order. */
    val payments = mutableListOf<Pair<String, StartPaymentRequest>>()

    override suspend fun currentSession(): SessionState = session.value

    /** How many times the account was read. */
    var accountReads = 0
        private set

    override suspend fun accountContact(): AccountContactDto? {
        accountReads++
        return if (session.value is SessionState.SignedIn) accountContact.invoke() else null
    }

    /** Every boarding-code read, every offline lookup and every code forgotten, by reference, in order. */
    val ticketReads = mutableListOf<String>()
    val savedTicketReads = mutableListOf<String>()
    val forgottenTickets = mutableListOf<String>()

    override suspend fun ticket(ref: String): AppResult<TicketCodeDto> {
        ticketReads += ref
        val result = ticket.invoke(ref)
        if (store != null && result is AppResult.Success) {
            val code = result.data
            store.saveCode(
                StoredTicketCode(
                    code.ref,
                    code.qrPayload,
                    code.validFrom,
                    code.validUntil,
                    etag = null,
                    Instant.DISTANT_PAST,
                    Duration.ZERO,
                ),
                StoreEpoch(0),
            )
        }
        return result
    }

    override suspend fun savedTicket(ref: String): TicketCodeDto? {
        savedTicketReads += ref
        return savedTicket.invoke(ref)
    }

    /** When the server last confirmed the code [savedTicket] answers (ML-M1). */
    var codeConfirmedAt: Instant = Instant.DISTANT_PAST

    override suspend fun keptCode(ref: String): KeptCode? = savedTicket.invoke(ref)?.let { KeptCode(it, codeConfirmedAt) }

    override suspend fun forgetTicket(ref: String) {
        forgottenTickets += ref
        store?.forgetCode(ref)
    }

    override suspend fun ticketClock(ref: String): Instant = ticketClock.invoke()

    /** Every quote read by reference, and every cancel as `ref to key`, in order. */
    val quoteReads = mutableListOf<String>()
    val cancels = mutableListOf<Pair<String, String>>()

    override suspend fun cancellationQuote(ref: String): AppResult<BookingCancellationQuoteDto> {
        quoteReads += ref
        return cancellationQuote.invoke(ref)
    }

    /** Every pickup change as `ref to pickupId`, in order (MK-M1). */
    val pickupChanges = mutableListOf<Pair<String, String>>()

    override suspend fun changePickup(
        ref: String,
        pickupId: String,
    ): AppResult<BookingDto> {
        pickupChanges += ref to pickupId
        return changePickup.invoke(ref, pickupId)
    }

    /** Every options read and every move as `ref to departureId`, in order (MR-M1). */
    val dateOptionReads = mutableListOf<String>()
    val dateChanges = mutableListOf<Pair<String, String>>()

    /** Every guides read and every report sent (MGV-M1), in order. */
    val guideReads = mutableListOf<String>()
    val guideReports = mutableListOf<Pair<String, ReportBookingGuideRequest>>()

    override suspend fun bookingGuides(ref: String): AppResult<List<BookingGuideDto>> {
        guideReads += ref
        return bookingGuides.invoke(ref)
    }

    override suspend fun reportGuide(
        ref: String,
        request: ReportBookingGuideRequest,
    ): AppResult<GuideReportReceiptDto> {
        guideReports += ref to request
        return reportGuide.invoke(ref, request)
    }

    override suspend fun dateChangeOptions(ref: String): AppResult<BookingDateChangeOptionsDto> {
        dateOptionReads += ref
        return dateChangeOptions.invoke(ref)
    }

    /** Every choice read and every answer sent (ML-M1), in order. */
    val choiceReads = mutableListOf<String>()
    val choiceAnswers = mutableListOf<AnswerDateChoiceRequest>()

    override suspend fun dateChoice(ref: String): AppResult<BookingDateChoiceDto> {
        choiceReads += ref
        return dateChoice.invoke(ref)
    }

    override suspend fun answerDateChoice(
        ref: String,
        request: AnswerDateChoiceRequest,
    ): AppResult<BookingDto> {
        choiceAnswers += request
        return answerDateChoice.invoke(ref, request)
    }

    override suspend fun changeDate(
        ref: String,
        departureId: String,
        date: LocalDate?,
    ): AppResult<BookingDto> {
        dateChanges += ref to departureId
        return changeDate.invoke(ref, departureId, date)
    }

    override suspend fun cancel(
        ref: String,
        idempotencyKey: String,
    ): AppResult<BookingDto> {
        cancels += ref to idempotencyKey
        return cancel.invoke(ref, idempotencyKey)
    }

    override suspend fun startPayment(
        ref: String,
        request: StartPaymentRequest,
    ): AppResult<PaymentStartedDto> {
        payments += ref to request
        return startPayment.invoke(ref, request)
    }

    /** Every payment given up (`abandonPayment`), by reference, in order. */
    val abandons = mutableListOf<String>()

    override suspend fun abandonPayment(ref: String): AppResult<BookingDto> {
        abandons += ref
        return abandonPayment.invoke(ref)
    }

    val holdRequests = mutableListOf<PlaceHoldRequest>()

    /** `ref to phone` of every booking read and every release, in order. */
    val bookingReads = mutableListOf<Pair<String, String>>()
    val releases = mutableListOf<Pair<String, String>>()
    var departureReads = 0
        private set

    override suspend fun tripBySlug(slug: String): AppResult<BookingTripDto> = tripBySlug.invoke(slug)

    override suspend fun departuresFor(slug: String): AppResult<List<BookingDepartureDto>> {
        departureReads++
        return departuresFor.invoke(slug)
    }

    /** Every promo preview asked for, in order (MPC-M1). */
    val previews = mutableListOf<PromoPreviewRequest>()

    override suspend fun previewPromo(request: PromoPreviewRequest): AppResult<PromoPreviewDto> {
        previews += request
        return previewPromo.invoke(request)
    }

    override suspend fun placeHold(request: PlaceHoldRequest): AppResult<HeldSeatsDto> {
        holdRequests += request
        return placeHold.invoke(request)
    }

    override suspend fun bookingByRef(
        ref: String,
        phone: String?,
    ): AppResult<BookingDto> = bookingByRef.invoke(ref)

    override suspend fun keptBooking(ref: String): KeptBooking? = keptBooking.invoke(ref)

    override suspend fun heldBooking(
        ref: String,
        phone: String,
    ): AppResult<BookingDto> {
        bookingReads += ref to phone
        return heldBooking.invoke(ref, phone)
    }

    override suspend fun releaseHold(
        ref: String,
        phone: String,
    ): AppResult<Unit> {
        releases += ref to phone
        return releaseHold.invoke(ref, phone)
    }

    companion object {
        val SIGNED_IN = SessionState.SignedIn(accountName = "Nada Hassan", profileComplete = true, providers = setOf("google"))

        private fun unset(): AppResult.Failure = AppResult.Failure(AppError.Unknown("FakeBookingRepository: call not stubbed"))
    }
}

/**
 * The seeded dawn trip as this screen reads it: four Saturdays with 6, 2, 0 (sold out) and 11 seats
 * left of 18, 450 EGP, at most 6 per booking. Copy is Arabic because Arabic is what most users see.
 */
internal object BookingFixtures {
    const val SLUG = "burullus-dawn"
    val PRICE = MoneyDto(amount = 450, currencyCode = "EGP")

    fun saturdays(): List<BookingDepartureDto> =
        listOf(6 to "2026-10-10", 2 to "2026-10-17", 0 to "2026-10-24", 11 to "2026-10-31").mapIndexed { i, (left, date) ->
            BookingDepartureDto(
                id = "dep-${i + 1}",
                date = LocalDate.parse(date),
                departTime = "05:00",
                returnTime = "22:00",
                seatsRemaining = left,
                capacity = 18,
                soldOut = left == 0,
                bookable = left > 0,
                unavailableReason = if (left == 0) "SOLD_OUT" else null,
                price = PRICE,
            )
        }

    fun trip(
        title: String = "الفجر على بحيرة البرلس",
        maxPartySize: Int? = 6,
        dates: List<BookingDepartureDto> = saturdays(),
    ) = BookingTripDto(
        slug = SLUG,
        title = title,
        durationLabel = "05:00 → 22:00",
        price = PRICE,
        dates = dates,
        policy = BookingPolicyDto(freeCancellationHours = 72, maxPartySize = maxPartySize),
    )

    /** openapi `HeldSeats` example values. */
    fun held(partySize: Int = 2) =
        HeldSeatsDto(
            ref = "BRL-7K4M2X9P",
            departureId = "dep-1",
            partySize = partySize,
            pricePerPerson = PRICE,
            total = MoneyDto(amount = 900, currencyCode = "EGP"),
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
            serverNow = "2026-10-09T22:27:30+03:00",
            seatsRemaining = 4,
        )

    /**
     * `GET /bookings/{ref}` for the hold above, as the local api answers it: [status] HELD with the
     * deadline, or (anything else) without one. Times are the server's, with their +03:00 offset.
     */
    fun heldBooking(
        status: String = "HELD",
        holdExpiresAt: String? = "2026-10-09T22:42:30+03:00",
        serverNow: String = "2026-10-09T22:27:30+03:00",
        title: String = "الفجر على بحيرة البرلس",
        dayLabel: String = "السبت 10 أكتوبر",
        city: String = "القاهرة",
        placeName: String = "موقف عبد المنعم رياض",
        returnDate: LocalDate? = null,
        paymentMethods: List<String>? = null,
        method: String? = null,
        whereToStand: String? = null,
        host: BookingHostDto? = null,
        dateCalledOff: Boolean? = null,
        hostPaid: Boolean? = null,
        canReview: Boolean? = null,
        review: BookingReviewDto? = null,
        paymentAttemptsLeft: Int? = null,
        /** MPC-M1: the booking's total; with [promo], after its discount. */
        total: MoneyDto = MoneyDto(amount = 900, currencyCode = "EGP"),
        listTotal: MoneyDto? = null,
        promo: AppliedPromoDto? = null,
        /** MPC-B2: the departure it stands on; null reads as an older server (and a booking kept before it). */
        departureId: String? = null,
    ) = BookingDto(
        ref = "BRL-7K4M2X9P",
        status = status,
        holdExpiresAt = holdExpiresAt.takeIf { status == "HELD" || status == "PAYMENT_PENDING" },
        serverNow = serverNow,
        trip = BookingTripSummaryDto(slug = SLUG, title = title),
        date = LocalDate.parse("2026-10-10"),
        dayLabel = dayLabel,
        departure =
            BookingDeparturePlaceDto(
                placeName = placeName,
                city = city,
                timeLocal = "05:00",
                arriveBy = "04:45",
                whereToStand = whereToStand,
            ),
        returnTime = "22:00",
        returnDate = returnDate,
        partySize = 2,
        total = total,
        listTotal = listTotal.takeIf { promo != null },
        promo = promo,
        departureId = departureId,
        // As the server (MV-B3): what was paid in the app, exactly when the method is there; the same as the total.
        paid = total.takeIf { method != null },
        method = method,
        // As the server: the accepted methods only on a HELD booking (MV-B2).
        paymentMethods = paymentMethods.takeIf { status == "HELD" },
        dateCalledOff = dateCalledOff,
        hostPaid = hostPaid,
        // As the server: the host only on a paid booking (D4).
        host = host.takeIf { status == "CONFIRMED" || status == "COMPLETED" },
        // As the server (MV-B3): the event only on a CONFIRMED booking whose date still runs; times cut to the minute.
        calendar =
            BookingCalendarDto(
                start = "2026-10-10T05:00+03:00",
                end = "2026-10-10T22:00+03:00",
                title = title,
                location = "$placeName، $city",
            ).takeIf { status == "CONFIRMED" && dateCalledOff != true },
        canReview = canReview,
        review = review,
        // As the server (2026-11-19): only while HELD or PAYMENT_PENDING.
        paymentAttemptsLeft = paymentAttemptsLeft.takeIf { status == "HELD" || status == "PAYMENT_PENDING" },
    )

    /** openapi `getBookingTicket`'s 200 example (M5-B6): a 147-character signed code. */
    const val QR_PAYLOAD =
        "AQEBmafCWx58PZ8AGis8TV5vAZmnwlsefD2fAAAAAADQAQAAAAFrAMLgawIUYEQUjDt0gtw18VtKx3xr1kvZJNuOvhCt4xY1pyfySN5sOxaWPx" +
            "bUkmMbAUmwZlQiHeXhL0jlbpQivNhRY4uvvQg"

    /** Noon in Cairo on [ticketCode]'s day: inside its window (MO-M2). */
    val INSIDE_TICKET_DAY: Instant = Instant.parse("2026-11-21T10:00:00Z")

    /** Two days before [ticketCode]'s day: fetched ahead, it is "valid on" that day (MO-M2). */
    val BEFORE_TICKET_DAY: Instant = Instant.parse("2026-11-19T10:00:00Z")

    fun ticketCode(ref: String = "BRL-7K4M2X9P") =
        TicketCodeDto(
            qrPayload = QR_PAYLOAD,
            ref = ref,
            validFrom = "2026-11-21T00:00:00+02:00",
            validUntil = "2026-11-22T00:00:00+02:00",
        )

    /**
     * openapi `BookingCancellationQuote` (M6-B10; the contract has no example, so field for field from the schema): the
     * fixture's paid 900 EGP booking, all of it back until 72 hours before its 05:00 departure on 10 Oct (Cairo).
     * [freeCancellation] null is an older server (no flag); false is MS-B1b's booking sold with no free cancellation, whose
     * `fullRefundUntil` is then the payment time (as the server sends it).
     */
    fun quote(
        cancellable: Boolean = true,
        tier: String = "FULL",
        suggested: Long = 900,
        reason: String? = null,
        freeCancellation: Boolean? = null,
    ) = BookingCancellationQuoteDto(
        ref = "BRL-7K4M2X9P",
        status = "CONFIRMED",
        tier = tier,
        paid = MoneyDto(amount = 900, currencyCode = "EGP"),
        suggestedRefund = MoneyDto(amount = suggested, currencyCode = "EGP"),
        fullRefundUntil = if (freeCancellation == false) PAID_AT else "2026-10-07T05:00:00+03:00",
        cancellable = cancellable,
        reason = reason,
        freeCancellation = freeCancellation,
    )

    /** When the fixture's booking was paid: what MS-B1b sends in place of a deadline when there is no free cancellation. */
    const val PAID_AT = "2026-10-01T09:30:00+03:00"

    /** openapi `BookingCancellation` (M6-B10, from the schema): cancelled by its traveller, the refund as given. */
    fun cancellation(
        refund: Long = 900,
        refundStatus: String? = "REQUESTED",
        expectedBy: String? = "2026-10-15T00:00:00+03:00",
        initiator: String = "CUSTOMER",
    ) = BookingCancellationDto(
        cancelledAt = "2026-10-05T12:00:00+03:00",
        initiator = initiator,
        refund = MoneyDto(amount = refund, currencyCode = "EGP"),
        refundStatus = refundStatus,
        expectedBy = expectedBy,
    )

    /** openapi `Booking.host` as the local api sends it (seeded host). */
    fun host(name: String = "أشرف البحر") = BookingHostDto(name = name, phone = "+201065124477", whatsappUrl = "https://wa.me/201065124477")

    /** What a local or dev server takes (MV-B2): the two real methods, then test cash. Its order, card first. */
    val WITH_TEST_CASH = listOf("card", "vodafone_cash", "test_cash")

    /** openapi `PaymentStarted` with `action.type` CONFIRMED: test cash, the booking already paid (MV-B2). */
    fun testCashConfirmed() =
        PaymentStartedDto(
            paymentId = "0199c3a0-5eed-7000-8000-00000000a002",
            action = PaymentActionDto(type = "CONFIRMED"),
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
        )

    /** openapi `PaymentStarted`: the fake provider's hosted checkout (`REDIRECT`), or [walletPending]. */
    fun paymentStarted(walletPending: Boolean = false) =
        PaymentStartedDto(
            paymentId = "0199c3a0-5eed-7000-8000-00000000a001",
            action =
                if (walletPending) {
                    PaymentActionDto(type = "WALLET_PENDING")
                } else {
                    PaymentActionDto(type = "REDIRECT", url = "http://localhost:8084/fake-checkout/fake-0199c3a0")
                },
            holdExpiresAt = "2026-10-09T22:42:30+03:00",
        )
}
