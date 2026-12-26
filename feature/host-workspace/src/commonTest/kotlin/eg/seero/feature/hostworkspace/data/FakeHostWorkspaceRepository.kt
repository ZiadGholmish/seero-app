package eg.seero.feature.hostworkspace.data

import eg.seero.core.boarding.BoardingScan
import eg.seero.core.common.result.AppError
import eg.seero.core.common.result.AppResult
import eg.seero.core.network.auth.SessionState
import eg.seero.feature.hostworkspace.model.BoardedBookingDto
import eg.seero.feature.hostworkspace.model.BoardedTripDto
import eg.seero.feature.hostworkspace.model.BoardingDto
import eg.seero.feature.hostworkspace.model.BroadcastReceiptDto
import eg.seero.feature.hostworkspace.model.GroupLinkSendReceiptDto
import eg.seero.feature.hostworkspace.model.HostBalanceNowDto
import eg.seero.feature.hostworkspace.model.HostBookingsCountDto
import eg.seero.feature.hostworkspace.model.HostBroadcastDto
import eg.seero.feature.hostworkspace.model.HostChoiceAnswersDto
import eg.seero.feature.hostworkspace.model.HostCommissionTermsDto
import eg.seero.feature.hostworkspace.model.HostDepartureDto
import eg.seero.feature.hostworkspace.model.HostDepartureStatus
import eg.seero.feature.hostworkspace.model.HostDepartureSummaryDto
import eg.seero.feature.hostworkspace.model.HostDepartureTripDto
import eg.seero.feature.hostworkspace.model.HostEarningsFiguresDto
import eg.seero.feature.hostworkspace.model.HostGroupLinkDto
import eg.seero.feature.hostworkspace.model.HostLoginStateDto
import eg.seero.feature.hostworkspace.model.HostLowBookingsDto
import eg.seero.feature.hostworkspace.model.HostMeDto
import eg.seero.feature.hostworkspace.model.HostMoneyDto
import eg.seero.feature.hostworkspace.model.HostPayoutDepartureDto
import eg.seero.feature.hostworkspace.model.HostPayoutDto
import eg.seero.feature.hostworkspace.model.HostPayoutPageDto
import eg.seero.feature.hostworkspace.model.HostStatementDto
import eg.seero.feature.hostworkspace.model.HostStatementEntryType
import eg.seero.feature.hostworkspace.model.HostStatementGuideFeeDto
import eg.seero.feature.hostworkspace.model.HostStatementLineDto
import eg.seero.feature.hostworkspace.model.HostTravellerDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A hand-written fake: each call answers from its lambda and is recorded, so a test sees what the screen asked for. */
internal class FakeHostWorkspaceRepository(
    initial: SessionState = SessionState.SignedIn(accountName = null, profileComplete = true, providers = emptySet()),
    var signIn: (String, String) -> AppResult<HostSignInOutcome> = { _, _ -> AppResult.Success(HostSignInOutcome.SignedIn) },
    var changePassword: (String, String) -> AppResult<Unit> = { _, _ -> AppResult.Success(Unit) },
    var me: () -> AppResult<HostMeDto> = { AppResult.Success(sampleMe()) },
    var departures: () -> AppResult<List<HostDepartureSummaryDto>> = { AppResult.Success(sampleDepartures()) },
    var departure: (String) -> AppResult<HostDepartureDto> = { AppResult.Success(sampleDeparture()) },
    var broadcast: (String, String) -> AppResult<BroadcastReceiptDto> = { _, _ ->
        AppResult.Success(BroadcastReceiptDto(9, "2026-11-20T18:00:00+02:00", "2026-11-20T18:30:00+02:00"))
    },
    var createManualBooking: (
        String,
        String,
        ManualBooking,
    ) -> AppResult<HostDepartureDto> = { _, _, _ -> AppResult.Success(sampleDeparture()) },
    var markPaid: (String, String) -> AppResult<HostDepartureDto> = { _, _ -> AppResult.Success(sampleDeparture()) },
    var board: (String, String, BoardingScan) -> AppResult<BoardingDto> = { _, _, _ -> AppResult.Success(sampleBoarding()) },
    var undoBoarding: (String, String) -> AppResult<Unit> = { _, _ -> AppResult.Success(Unit) },
    /** Suspending, so a test can hold one month's answer back while another is asked for. */
    var statement: suspend (String?) -> AppResult<HostStatementDto> = { AppResult.Success(sampleStatement(period = it ?: "2026-11")) },
    var payouts: (Int, Int) -> AppResult<HostPayoutPageDto> = { page, size ->
        AppResult.Success(HostPayoutPageDto(if (page == 0) samplePayouts() else emptyList(), page, size, 2, 1))
    },
    var setGroupLink: (String, String) -> AppResult<HostDepartureDto> = { _, url ->
        AppResult.Success(sampleDeparture(groupLink = sampleGroupLink(url = url)))
    },
    var removeGroupLink: (String) -> AppResult<Unit> = { AppResult.Success(Unit) },
    var sendGroupLink: (String, String) -> AppResult<GroupLinkSendReceiptDto> = { _, _ ->
        AppResult.Success(GroupLinkSendReceiptDto(sentTo = 3, alreadySent = 1, unreachable = 0, sentAt = "2026-11-20T18:00:00+02:00"))
    },
) : HostWorkspaceRepository {
    val sessionFlow = MutableStateFlow(initial)
    override val session: StateFlow<SessionState> get() = sessionFlow

    /** Bumped by a test to stand for another host signing in while a request was out. */
    override var currentSignIn: Long = 1L

    /** Set by a test to stand for host mode on the traveller's own sign-in (MGH-M1). */
    override var onAccountSignIn: Boolean = false

    val signIns = mutableListOf<Pair<String, String>>()
    val changes = mutableListOf<Pair<String, String>>()
    val departureReads = mutableListOf<String>()
    val broadcasts = mutableListOf<String>()

    /** (key, booking) of every manual booking sent. */
    val manualBookings = mutableListOf<Pair<String, ManualBooking>>()
    val markedPaid = mutableListOf<String>()

    /** (key, scan) of every scan sent. */
    val boardings = mutableListOf<Pair<String, BoardingScan>>()
    val undone = mutableListOf<String>()
    var signOuts = 0

    /** Every group link saved, every removal, and the key of every send. */
    val groupLinksSaved = mutableListOf<String>()
    var groupLinkRemovals = 0
    val groupLinkSends = mutableListOf<String>()

    /** Every period asked for (null: this month). */
    val statementReads = mutableListOf<String?>()

    /** (page, size) of every payouts page asked for. */
    val payoutReads = mutableListOf<Pair<Int, Int>>()

    override suspend fun loadSession(): SessionState = sessionFlow.value

    override suspend fun signIn(
        email: String,
        password: String,
    ): AppResult<HostSignInOutcome> {
        signIns += email to password
        return signIn.invoke(email, password).also {
            if (it is AppResult.Success && it.data == HostSignInOutcome.SignedIn) signInNow()
        }
    }

    override suspend fun changePassword(
        changeToken: String,
        newPassword: String,
    ): AppResult<Unit> {
        changes += changeToken to newPassword
        return changePassword.invoke(changeToken, newPassword).also { if (it is AppResult.Success) signInNow() }
    }

    override suspend fun signOut() {
        signOuts++
        sessionFlow.value = SessionState.SignedOut
    }

    fun signInNow() {
        sessionFlow.value = SessionState.SignedIn(accountName = null, profileComplete = true, providers = emptySet())
    }

    override suspend fun me(): AppResult<HostMeDto> = me.invoke()

    override suspend fun departures(): AppResult<List<HostDepartureSummaryDto>> = departures.invoke()

    override suspend fun departure(id: String): AppResult<HostDepartureDto> {
        departureReads += id
        return departure.invoke(id)
    }

    /** The pickup each broadcast was sent to (MK-M1), null for everyone, in order. */
    val broadcastPickups = mutableListOf<String?>()

    override suspend fun broadcast(
        departureId: String,
        message: String,
        pickupId: String?,
    ): AppResult<BroadcastReceiptDto> {
        broadcasts += message
        broadcastPickups += pickupId
        return broadcast.invoke(departureId, message)
    }

    override suspend fun createManualBooking(
        departureId: String,
        idempotencyKey: String,
        booking: ManualBooking,
    ): AppResult<HostDepartureDto> {
        manualBookings += idempotencyKey to booking
        return createManualBooking.invoke(departureId, idempotencyKey, booking)
    }

    override suspend fun markPaid(
        departureId: String,
        bookingId: String,
    ): AppResult<HostDepartureDto> {
        markedPaid += bookingId
        return markPaid.invoke(departureId, bookingId)
    }

    override suspend fun board(
        departureId: String,
        idempotencyKey: String,
        scan: BoardingScan,
    ): AppResult<BoardingDto> {
        boardings += idempotencyKey to scan
        return board.invoke(departureId, idempotencyKey, scan)
    }

    override suspend fun undoBoarding(
        departureId: String,
        ref: String,
    ): AppResult<Unit> {
        undone += ref
        return undoBoarding.invoke(departureId, ref)
    }

    override suspend fun setGroupLink(
        departureId: String,
        url: String,
    ): AppResult<HostDepartureDto> {
        groupLinksSaved += url
        return setGroupLink.invoke(departureId, url)
    }

    override suspend fun removeGroupLink(departureId: String): AppResult<Unit> {
        groupLinkRemovals++
        return removeGroupLink.invoke(departureId)
    }

    override suspend fun sendGroupLink(
        departureId: String,
        idempotencyKey: String,
    ): AppResult<GroupLinkSendReceiptDto> {
        groupLinkSends += idempotencyKey
        return sendGroupLink.invoke(departureId, idempotencyKey)
    }

    override suspend fun statement(period: String?): AppResult<HostStatementDto> {
        statementReads += period
        return statement.invoke(period)
    }

    override suspend fun payouts(
        page: Int,
        size: Int,
    ): AppResult<HostPayoutPageDto> {
        payoutReads += page to size
        return payouts.invoke(page, size)
    }
}

internal fun apiError(
    code: String,
    status: Int,
    reason: String? = null,
    retryAfter: Long? = null,
) = AppResult.Failure(AppError.Api(code = code, message = "x", httpStatus = status, reason = reason, retryAfterSeconds = retryAfter))

internal fun sampleMe(
    name: String = "أشرف البحر",
    full: Boolean = true,
) = if (full) {
    HostMeDto(
        id = "9a3c1e5b-7d2f-4a6c-8e0b-1d3f5a7c9e2b",
        slug = "ashraf-el-bahr",
        name = name,
        email = "ashraf@example.com",
        kind = "person",
        role = "صاحب القارب، برج البرلس",
        phone = "+201001234567",
        verified = true,
        memberSince = "2026-09-14",
        tripsRun = 37,
        login = HostLoginStateDto(status = "ACTIVE", createdAt = "2026-10-22T11:05:00+03:00"),
    )
} else {
    HostMeDto(id = "9a3c1e5b-7d2f-4a6c-8e0b-1d3f5a7c9e2b", slug = "ashraf-el-bahr", name = name, email = "ashraf@example.com")
}

internal fun sampleDepartures() =
    listOf(
        HostDepartureSummaryDto(
            id = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e",
            date = "2026-11-21",
            dayLabel = "السبت 21 نوفمبر",
            departTime = "05:00",
            status = HostDepartureStatus.OPEN,
            tripSlug = "burullus-dawn-boat",
            tripTitle = "الفجر على بحيرة البرلس",
            seatsBooked = 14,
            seatsHeld = 2,
            capacity = 18,
        ),
        HostDepartureSummaryDto(
            id = "4d2f6b8c-0e3a-4c7b-9d1f-3a5b7c9d1e2f",
            date = "2026-11-28",
            dayLabel = "السبت 28 نوفمبر",
            departTime = "05:00",
            status = HostDepartureStatus.CANCELLED,
            tripSlug = "burullus-dawn-boat",
            tripTitle = "الفجر على بحيرة البرلس",
            seatsBooked = 0,
            seatsHeld = 0,
            capacity = 18,
        ),
    )

internal fun sampleTravellers() =
    listOf(
        HostTravellerDto("b1", "SEERO-7K2M9QXA", "ندى حسن", "+201066312210", 2, true, "APP", "2026-11-08T21:40:00+02:00"),
        HostTravellerDto(
            "b2",
            "SEERO-3H8N2RTB",
            "مصطفى رجب",
            "01122994471",
            4,
            false,
            HostTravellerDto.SOURCE_MANUAL,
            "2026-11-08T18:02:00+02:00",
        ),
        HostTravellerDto(
            "b3",
            "SEERO-9P4W6YCD",
            "ياسمين وعلي",
            "01277451180",
            2,
            true,
            HostTravellerDto.SOURCE_MANUAL,
            "2026-11-07T13:55:00+02:00",
        ),
        HostTravellerDto("b4", "SEERO-5Q7E3UFG", "—", null, 1, true, "APP", "2026-11-06T22:18:00+02:00"),
    )

internal fun sampleDeparture(
    status: String = HostDepartureStatus.OPEN,
    bookings: List<HostTravellerDto> = sampleTravellers(),
    broadcast: HostBroadcastDto? = null,
    seatsHeld: Int = 2,
    groupLink: HostGroupLinkDto? = null,
    lowBookings: HostLowBookingsDto? = null,
) = HostDepartureDto(
    id = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e",
    date = "2026-11-21",
    dayLabel = "السبت 21 نوفمبر",
    status = status,
    trip = HostDepartureTripDto(slug = "burullus-dawn-boat", title = "الفجر على بحيرة البرلس", departTime = "05:00", returnTime = "22:00"),
    seatsBooked = bookings.sumOf { it.partySize },
    seatsHeld = seatsHeld,
    capacity = 18,
    collected = HostMoneyDto(amount = 6300, amountPiastres = 630000, currency = "EGP"),
    bookings = bookings,
    broadcast = broadcast,
    groupLink = groupLink,
    lowBookings = lowBookings,
)

/** ML-B2, ML-B3: a date with too few bookings; [asked] once its travellers were sent the choice. */
internal fun sampleLowBookings(
    state: String,
    asked: Boolean = false,
) = HostLowBookingsDto(
    state = state,
    seatsBooked = 9,
    minimum = 12,
    answerBy = "2026-11-20T20:00:00+02:00".takeIf { asked },
    answers =
        HostChoiceAnswersDto(
            // Only the host's own bookings are left once nobody asked is still to answer.
            waiting = if (state == "HAND_BOOKED_LEFT") HostBookingsCountDto(0, 0) else HostBookingsCountDto(bookings = 2, seats = 5),
            moved = HostBookingsCountDto(bookings = 1, seats = 2),
            cancelled = HostBookingsCountDto(bookings = 1, seats = 1),
        ).takeIf { asked },
)

/** A saved group link (MW2-B1) as the server answers it: canonical, with how many bookings were sent it. */
internal fun sampleGroupLink(
    url: String = SAMPLE_GROUP_LINK,
    sentCount: Int = 1,
) = HostGroupLinkDto(url = url, setAt = "2026-11-19T20:15:00+02:00", sentCount = sentCount)

internal const val SAMPLE_GROUP_LINK = "https://chat.whatsapp.com/AbCdEfGhIjKlMnOpQrStUv"

internal fun sampleBoardedBooking(paid: Boolean = true) =
    BoardedBookingDto(
        ref = "SEERO-7K2M9QXA",
        name = "ندى حسن",
        partySize = 2,
        paid = paid,
        date = "2026-11-21",
        trip = BoardedTripDto(slug = "burullus-dawn-boat", title = "الفجر على بحيرة البرلس"),
    )

internal fun sampleBoarding(
    result: String = BoardingDto.BOARDED,
    reason: String? = null,
    paid: Boolean = true,
) = if (result == BoardingDto.BOARDED || result == BoardingDto.ALREADY_BOARDED) {
    BoardingDto(result = result, booking = sampleBoardedBooking(paid), boardedAt = "2026-11-21T05:12:40+02:00")
} else {
    BoardingDto(result = result, reason = reason)
}

/** EGP in piastres, as the server sends it (`amount` rounded half up to the pound, the contract's rule). */
internal fun egp(piastres: Long): HostMoneyDto {
    val half = if (piastres < 0) -50 else 50
    return HostMoneyDto(amount = (piastres + half) / 100, amountPiastres = piastres, currency = "EGP")
}

internal fun sampleFigures(
    gross: Long = 1_800_00,
    commission: Long = 270_00,
    refunds: Long = 450_00,
    payouts: Long = 1_000_00,
    net: Long = 80_00,
    hostShare: Long? = 1_080_00,
    guideFees: Long? = null,
) = HostEarningsFiguresDto(
    gross = egp(gross),
    commission = egp(commission),
    refunds = egp(refunds),
    payouts = egp(payouts),
    net = egp(net),
    hostShare = hostShare?.let(::egp),
    guideFees = guideFees?.let(::egp),
)

/** MGP-B2: a Seero guide's fee charged on the date's last day, then taken out of the payout that covered the date. */
internal fun sampleGuideFees() =
    listOf(
        HostStatementGuideFeeDto(
            occurredAt = "2026-11-21T23:00:00+02:00",
            entryType = HostStatementEntryType.GUIDE_FEE,
            assignmentId = "4a6c8e0b-2d4f-4b6d-8f0a-1c3e5a7b9d2f",
            departureId = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e",
            departureDate = "2026-11-21",
            tripTitle = "الفجر على بحيرة البرلس",
            guideFee = egp(600_00),
            payout = egp(0),
            hostAmount = egp(-600_00),
        ),
        HostStatementGuideFeeDto(
            occurredAt = "2026-11-25T11:00:00+02:00",
            entryType = HostStatementEntryType.PAYOUT,
            assignmentId = "4a6c8e0b-2d4f-4b6d-8f0a-1c3e5a7b9d2f",
            departureId = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e",
            departureDate = "2026-11-21",
            tripTitle = "الفجر على بحيرة البرلس",
            guideFee = egp(0),
            payout = egp(-600_00),
            hostAmount = egp(600_00),
        ),
    )

internal fun percentTerms() =
    HostCommissionTermsDto(
        type = HostCommissionTermsDto.PERCENT_PER_SEAT,
        percent = 15.0,
        source = "DEFAULT",
        cashBookings = HostCommissionTermsDto.CASH_CHARGED,
    )

internal fun fixedTerms() =
    HostCommissionTermsDto(
        type = HostCommissionTermsDto.FIXED_PER_BOOKING,
        fee = egp(50_00),
        source = HostCommissionTermsDto.SOURCE_HOST,
        cashBookings = HostCommissionTermsDto.CASH_WAIVED,
    )

internal fun sampleLines() =
    listOf(
        HostStatementLineDto(
            occurredAt = "2026-11-10T18:42:07+02:00",
            entryType = HostStatementEntryType.COLLECT,
            bookingId = "6e2b4d8f-1a3c-4e5b-9d7f-2c4e6a8b0d1f",
            bookingRef = "SEERO-7K2M9QXA",
            departureId = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e",
            departureDate = "2026-11-21",
            tripTitle = "الفجر على بحيرة البرلس",
            gross = egp(1_800_00),
            commission = egp(270_00),
            refund = egp(0),
            payout = egp(0),
            hostAmount = egp(1_530_00),
        ),
        HostStatementLineDto(
            occurredAt = "2026-11-12T09:15:00+02:00",
            entryType = HostStatementEntryType.HOST_COLLECTED,
            bookingId = "7f3c5e9a-2b4d-4f6c-8e0a-3d5f7b9c1e2a",
            bookingRef = "SEERO-3H8N2RTB",
            departureId = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e",
            departureDate = "2026-11-21",
            tripTitle = "الفجر على بحيرة البرلس",
            gross = egp(0),
            commission = egp(202_50),
            refund = egp(0),
            payout = egp(0),
            hostAmount = egp(-202_50),
        ),
        HostStatementLineDto(
            occurredAt = "2026-11-14T11:00:00+02:00",
            entryType = HostStatementEntryType.PAYOUT,
            bookingId = "8a4d6f0b-3c5e-4a7d-9f1b-4e6a8c0d2f3b",
            bookingRef = "SEERO-9P4W6YCD",
            departureId = "5e3a7c9d-1f4b-4d8c-0e2a-4b6c8d0e2f4a",
            departureDate = "2026-11-07",
            tripTitle = "الفجر على بحيرة البرلس",
            gross = egp(0),
            commission = egp(0),
            refund = egp(0),
            payout = egp(1_000_00),
            hostAmount = egp(-1_000_00),
        ),
        HostStatementLineDto(
            occurredAt = "2026-11-15T10:00:00+02:00",
            entryType = "SOMETHING_NEW",
            bookingId = "9b5e7a1c-4d6f-4b8e-0a2c-5f7b9d1e3a4c",
            departureId = "3c1e5a7b-9d2f-4b6a-8c0e-2f4a6b8c0d1e",
            departureDate = "2026-11-21",
            gross = egp(0),
            commission = egp(0),
            refund = egp(0),
            payout = egp(0),
            hostAmount = egp(0),
        ),
    )

internal fun sampleStatement(
    period: String = "2026-11",
    lines: List<HostStatementLineDto> = sampleLines(),
    balance: Long = 1_727_50,
    commission: HostCommissionTermsDto? = percentTerms(),
    // The sample lines added up, as the server would have: 1,800 paid, 270 + 202.50 commission, 1,000 sent.
    totals: HostEarningsFiguresDto =
        sampleFigures(commission = 472_50, refunds = 0, net = 327_50, hostShare = 1_327_50),
    opening: Long = 1_400_00,
    closing: Long = 1_727_50,
    guideFees: List<HostStatementGuideFeeDto> = emptyList(),
) = HostStatementDto(
    period = period,
    from = "$period-01",
    to = "$period-30",
    opening = egp(opening),
    lines = lines,
    guideFees = guideFees,
    totals = totals,
    closing = egp(closing),
    balance = HostBalanceNowDto(amount = egp(balance), figures = sampleFigures(net = balance), asOf = "2026-11-18T14:05:00+02:00"),
    commission = commission,
)

internal fun samplePayouts() =
    listOf(
        HostPayoutDto(
            id = "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f",
            amount = egp(1_000_00),
            status = HostPayoutDto.PAID,
            method = HostPayoutDto.INSTAPAY,
            reference = "IP-2611-48213",
            paidOn = "2026-11-14",
            paidAt = "2026-11-14T11:00:00+02:00",
            departures =
                listOf(HostPayoutDepartureDto("5e3a7c9d-1f4b-4d8c-0e2a-4b6c8d0e2f4a", "2026-11-07", "الفجر على بحيرة البرلس")),
        ),
        HostPayoutDto(
            id = "d2e3f4a5-b6c7-4d8e-9f0a-1b2c3d4e5f6a",
            amount = egp(2_250_50),
            status = HostPayoutDto.VOID,
            method = HostPayoutDto.BANK,
            reference = "FT26103198765",
            paidOn = "2026-10-31",
            paidAt = "2026-10-31T16:20:00+02:00",
            voidedAt = "2026-11-02T10:05:00+02:00",
            departures =
                listOf(HostPayoutDepartureDto("6f4b8d0e-2a5c-4e9d-1f3b-5c7d9e1f3a5b", "2026-10-24", "الفجر على بحيرة البرلس")),
        ),
    )
