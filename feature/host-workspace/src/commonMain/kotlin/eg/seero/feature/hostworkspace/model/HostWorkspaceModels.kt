package eg.seero.feature.hostworkspace.model

import eg.seero.core.boarding.BoardedTraveller
import eg.seero.core.boarding.BoardingAnswer
import kotlinx.serialization.Serializable

/*
 * The host-mode shapes of openapi (M5-B0…M5-B5), field for field. Fields M5-B5 made required (`HostMe`'s profile and
 * login, `HostDepartureTraveller.id`) are nullable here with a default: a server before M5-B5 (seero-be main at the time
 * of M5-M1) leaves them out, and the app must still read its answers. The app hides what needs them when absent.
 */

/** openapi `RefreshTokenIn`: the app always takes its refresh token in the body (cookie mode is the web's). */
internal const val REFRESH_TOKEN_IN_BODY = "BODY"

/** openapi `PasswordSignInRequest`. `refreshTokenIn` is sent explicitly, though `BODY` is the default. */
@Serializable
internal data class PasswordSignInRequest(
    val email: String,
    val password: String,
    val refreshTokenIn: String = REFRESH_TOKEN_IN_BODY,
)

/** openapi `PasswordSignIn`: exactly one of [session] and [passwordChange], as [outcome] says. */
@Serializable
internal data class PasswordSignInDto(
    val outcome: String,
    val session: HostTokensDto? = null,
    val passwordChange: PasswordChangeTicketDto? = null,
) {
    companion object {
        const val SIGNED_IN = "SIGNED_IN"
        const val PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED"
    }
}

/**
 * openapi `Tokens`. [refreshToken] is optional in the contract (a cookie session leaves it out); body mode always sends
 * it, and the repository refuses an answer without one rather than keeping a session it could never refresh.
 */
@Serializable
internal data class HostTokensDto(
    val accessToken: String,
    val accessTokenExpiresAt: String,
    val refreshToken: String? = null,
    val refreshTokenExpiresAt: String,
    val roles: List<String> = emptyList(),
    val serverNow: String? = null,
)

/** openapi `PasswordChangeTicket`: kept in memory only, for `changePassword`. */
@Serializable
internal data class PasswordChangeTicketDto(
    val changeToken: String,
    val expiresAt: String,
)

/** openapi `PasswordChangeRequest`. */
@Serializable
internal data class PasswordChangeRequest(
    val changeToken: String,
    val newPassword: String,
    val refreshTokenIn: String = REFRESH_TOKEN_IN_BODY,
)

/** openapi `HostMe` (`getHostMe`). `avatar` is not read: host mode shows the name's initials. */
@Serializable
internal data class HostMeDto(
    val id: String,
    val slug: String,
    val name: String,
    val email: String,
    val kind: String? = null,
    val role: String? = null,
    val bio: String? = null,
    val phone: String? = null,
    val verified: Boolean? = null,
    val memberSince: String? = null,
    val tripsRun: Int? = null,
    val login: HostLoginStateDto? = null,
)

/** openapi `HostLoginState`. An unknown [status] counts as ACTIVE. */
@Serializable
internal data class HostLoginStateDto(
    val status: String,
    val lockedUntil: String? = null,
    val createdAt: String,
)

/** openapi `HostDepartureSummary` (`listHostDepartures`): one line of the departure picker. */
@Serializable
internal data class HostDepartureSummaryDto(
    val id: String,
    val date: String,
    val dayLabel: String,
    val departTime: String,
    val status: String,
    val tripSlug: String,
    val tripTitle: String,
    val seatsBooked: Int,
    val seatsHeld: Int,
    val capacity: Int,
    /** Since ML-B2: the date has too few bookings, or its travellers were asked; null on every other date. */
    val lowBookings: HostLowBookingsDto? = null,
)

/** openapi `HostDeparture` (`getHostDeparture`, and the answer to a manual booking or mark-paid): the manifest. */
@Serializable
internal data class HostDepartureDto(
    val id: String,
    val date: String,
    val dayLabel: String,
    val status: String,
    val trip: HostDepartureTripDto,
    val seatsBooked: Int,
    val seatsHeld: Int,
    val capacity: Int,
    val collected: HostMoneyDto,
    val bookings: List<HostTravellerDto>,
    val broadcast: HostBroadcastDto? = null,
    /** Since M5-B6: how many of [bookings] are boarded. Null from a server before it (the count is then not shown). */
    val bookingsBoarded: Int? = null,
    /** Since M5-B6: the seats (people) of the boarded bookings, out of [seatsBooked]; the server's count, never the app's. */
    val seatsBoarded: Int? = null,
    /** Since M6-B11: the date's money from the ledger (every month). Null from an older server: the row is not shown. */
    val money: HostEarningsFiguresDto? = null,
    /** Since MW2-B1: the date's WhatsApp group link (`setGroupLink`); null while it has none, and from an older server. */
    val groupLink: HostGroupLinkDto? = null,
    /**
     * Since MK-B1: the manifest grouped by pickup point, in route order (then any pickup a booking still names that was
     * taken off the trip), each with this date's time there and the server's counts. Empty on a trip without pickups.
     */
    val pickups: List<HostDeparturePickupDto> = emptyList(),
    /** Since MGP-B3: the date's last Cairo day (`date` + the trip's nights). Null from an older server. */
    val lastDay: String? = null,
    /**
     * Since MGP-B3: the trip is back (its return time on [lastDay] has passed), so its guide may be rated and reported.
     * Null from an older server: the app then judges by the day (HostGuideRules).
     */
    val ended: Boolean? = null,
    /** Since ML-B2: the date has too few bookings, or its travellers were asked; null on every other date. */
    val lowBookings: HostLowBookingsDto? = null,
)

/**
 * openapi `HostLowBookings` (ML-B2): a date with too few bookings, in counts only. [state] stays a string: the contract
 * adds values and says to read an unknown one as [HostLowBookingsState.ChoiceSent].
 */
@Serializable
internal data class HostLowBookingsDto(
    val state: String,
    val seatsBooked: Int,
    val minimum: Int,
    /** Once the travellers were asked: until when they may, or could, answer. */
    val answerBy: String? = null,
    /** Once the travellers were asked. */
    val answers: HostChoiceAnswersDto? = null,
) {
    /**
     * Whether the date still sells seats. Asked travellers end that for good, also when staff then run the date for those
     * left, which [answers] tells ([HostLowBookingsState.KeptRunning] alone does not).
     */
    val selling: Boolean
        get() =
            when (HostLowBookingsState.of(state)) {
                HostLowBookingsState.BelowMinimum -> true
                HostLowBookingsState.KeptRunning -> answers == null
                HostLowBookingsState.ChoiceSent, HostLowBookingsState.HandBookedLeft -> false
            }
}

/** openapi `HostChoiceAnswers`: the travellers who booked in the app, by answer. */
@Serializable
internal data class HostChoiceAnswersDto(
    val waiting: HostBookingsCountDto,
    val moved: HostBookingsCountDto,
    val cancelled: HostBookingsCountDto,
)

/** openapi `LowBookingsCount`. */
@Serializable
internal data class HostBookingsCountDto(
    val bookings: Int,
    val seats: Int,
)

internal enum class HostLowBookingsState {
    BelowMinimum,
    KeptRunning,
    ChoiceSent,
    HandBookedLeft,
    ;

    companion object {
        fun of(wire: String): HostLowBookingsState =
            when (wire) {
                "BELOW_MINIMUM" -> BelowMinimum
                "KEPT_RUNNING" -> KeptRunning
                "HAND_BOOKED_LEFT" -> HandBookedLeft
                else -> ChoiceSent
            }
    }
}

/** openapi `HostDeparturePickup` (MK-B1): one pickup point of the date and who boards there. */
@Serializable
internal data class HostDeparturePickupDto(
    val pickup: HostPickupDto,
    val bookings: Int,
    val seats: Int,
)

/**
 * openapi `Pickup` (MK-B1): where the bus stops and when, on this date. [dayOffset] 1: [timeLocal] is on the day after the
 * date (past midnight). [removed]: taken off the trip since (staff moved the bookings on dates to come).
 */
@Serializable
internal data class HostPickupDto(
    val id: String,
    val placeName: String? = null,
    val city: String? = null,
    val governorate: String? = null,
    val lat: Double,
    val lng: Double,
    val offsetMinutes: Int,
    val timeLocal: String? = null,
    val position: Int,
    val removed: Boolean? = null,
    val dayOffset: Int? = null,
)

/** openapi `HostDepartureGroupLink` (MW2-B1). [url] is the server's canonical `https://chat.whatsapp.com/<code>`. */
@Serializable
internal data class HostGroupLinkDto(
    val url: String,
    val setAt: String,
    /** How many of the manifest's bookings were sent this link: queued, never "received". */
    val sentCount: Int,
)

/** `setGroupLink`'s body. */
@Serializable
internal data class GroupLinkRequest(
    val url: String,
)

/** openapi `GroupLinkSendReceipt` (`sendGroupLink`), counted in bookings. */
@Serializable
internal data class GroupLinkSendReceiptDto(
    val sentTo: Int,
    val alreadySent: Int,
    val unreachable: Int,
    val sentAt: String,
)

@Serializable
internal data class HostDepartureTripDto(
    val slug: String,
    val title: String,
    val departTime: String,
    val returnTime: String? = null,
)

/** openapi `Money`. Formatted only; never added up on the device. */
@Serializable
internal data class HostMoneyDto(
    val amount: Long,
    val amountPiastres: Long? = null,
    val currency: String,
)

/** openapi `HostDepartureTraveller`. [id] since M5-B5 (what mark-paid names); [phone] null once the guest was erased. */
@Serializable
internal data class HostTravellerDto(
    val id: String? = null,
    val ref: String,
    val name: String,
    val phone: String? = null,
    val partySize: Int,
    val paid: Boolean,
    val source: String,
    val bookedAt: String,
    /** Since M5-B6: when the host marked it boarded; null until then, again after an undo, and from an older server. */
    val boardedAt: String? = null,
    /**
     * Since MW2-B1: when the date's current group link was queued to this booking; null when it was not (yet), for
     * everyone after the link is replaced, and from an older server. Queued, not delivered: the app never says "received".
     */
    val groupLinkSentAt: String? = null,
    /**
     * Since MN-B1: the booker's note to the host, or the host's own on a MANUAL booking; null when none, once the guest
     * deleted their account, and from an older server. Plain text with its line breaks: shown as text, never markup.
     */
    val note: String? = null,
    /** Since MK-B1: the pickup point it boards at, one of [HostDepartureDto.pickups]; null on a trip without pickups. */
    val pickupId: String? = null,
) {
    val manual: Boolean get() = source == SOURCE_MANUAL

    companion object {
        const val SOURCE_MANUAL = "MANUAL"
    }
}

/** openapi `HostDepartureBroadcast`: the date's last broadcast. */
@Serializable
internal data class HostBroadcastDto(
    val lastSentAt: String,
    val recipients: Int,
    val nextAllowedAt: String,
)

/** `broadcastToDeparture`'s body. */
@Serializable
internal data class BroadcastRequest(
    val message: String,
    /** Since MK-B1: only the CONFIRMED travellers boarding at this pickup; left out, everyone on the date. */
    val pickupId: String? = null,
)

/** openapi `HostBroadcastReceipt`. */
@Serializable
internal data class BroadcastReceiptDto(
    val recipients: Int,
    val queuedAt: String,
    val nextAllowedAt: String,
)

/** `createManualBooking`'s body. [locale] is always sent (M5-B3 review #18: a retry must fingerprint the same). */
@Serializable
internal data class ManualBookingRequest(
    val name: String,
    val phone: String,
    val partySize: Int,
    val paid: Boolean,
    val locale: String,
    /**
     * Since MN-B1: the host's note for this booking, trimmed; left out when there is none. Part of what the
     * `Idempotency-Key` stands for, so a retry sends the same one (it is kept in the form until it closes).
     */
    val note: String? = null,
    /** Since MK-B1: where the guest boards; required when the trip has 2+ pickups (`PICKUP_REQUIRED`), else left out. */
    val pickupId: String? = null,
)

/**
 * `boardTraveller`'s body (M5-B6): exactly one of [qrPayload] (the scanned code's text, as read) and [ref] (typed by
 * hand). The other stays null, and the app's `Json` (`explicitNulls = false`) leaves it out of the body.
 */
@Serializable
internal data class BoardRequest(
    val qrPayload: String? = null,
    val ref: String? = null,
)

/** openapi `Boarding`: a scan's result. [booking] and [boardedAt] only with BOARDED / ALREADY_BOARDED. */
@Serializable
internal data class BoardingDto(
    override val result: String,
    override val booking: BoardedBookingDto? = null,
    override val boardedAt: String? = null,
    override val reason: String? = null,
    /** Since MR-B1, with `REVOKED` only: the date (ISO, Cairo) the booking was moved to; absent otherwise. */
    override val movedTo: String? = null,
) : BoardingAnswer<BoardedBookingDto> {
    // The contract's values, read by core:boarding's scan engine (MG-M3); named here too for this module's tests.
    companion object {
        const val BOARDED = BoardingAnswer.BOARDED
        const val ALREADY_BOARDED = BoardingAnswer.ALREADY_BOARDED
        const val WRONG_DEPARTURE = BoardingAnswer.WRONG_DEPARTURE
        const val NOT_VALID = BoardingAnswer.NOT_VALID

        const val REASON_UNREADABLE = BoardingAnswer.REASON_UNREADABLE
        const val REASON_REVOKED = BoardingAnswer.REASON_REVOKED
        const val REASON_NOT_TODAY = BoardingAnswer.REASON_NOT_TODAY
    }
}

/** openapi `BoardedBooking`: who boarded, as the manifest shows them (never the phone). */
@Serializable
internal data class BoardedBookingDto(
    override val ref: String,
    override val name: String,
    val partySize: Int,
    val paid: Boolean,
    val date: String,
    val trip: BoardedTripDto,
    /** Since MK-B1: where this party boards and the bus's time there that day, so a party at the wrong stop shows. */
    val pickup: HostPickupDto? = null,
) : BoardedTraveller

@Serializable
internal data class BoardedTripDto(
    val slug: String,
    val title: String,
)

/** openapi `HostDepartureStatus`. */
internal object HostDepartureStatus {
    const val OPEN = "OPEN"
    const val CANCELLED = "CANCELLED"
    const val COMPLETED = "COMPLETED"
}

/*
 * Host earnings (M6-B8, M6-B8b, M6-B11): `getHostStatement` and `listHostPayouts`. Every figure is the server's; the app
 * formats it and never adds one to another (rule 6). Fields M6-B11 added are nullable with a default (older servers).
 */

/** openapi `HostEarningsFigures`. [hostShare] since M6-B11 (gross − commission − refunds; below zero for cash alone). */
@Serializable
internal data class HostEarningsFiguresDto(
    val gross: HostMoneyDto,
    val commission: HostMoneyDto,
    val refunds: HostMoneyDto,
    val payouts: HostMoneyDto,
    val net: HostMoneyDto,
    val hostShare: HostMoneyDto? = null,
    /**
     * Since MGP-B2: guide fees paid through Seero charged to the host on the date's last day, out of what Seero owes
     * them (`net` is after them, [hostShare] before). Null from an older server.
     */
    val guideFees: HostMoneyDto? = null,
)

/** openapi `HostBalanceNow`: what Seero owes the host now, whatever the month (negative: the host owes Seero). */
@Serializable
internal data class HostBalanceNowDto(
    val amount: HostMoneyDto,
    val figures: HostEarningsFiguresDto? = null,
    val asOf: String? = null,
)

/** openapi `HostCommissionTerms`: exactly one of [percent] (PERCENT_PER_SEAT) and [fee] (FIXED_PER_BOOKING). */
@Serializable
internal data class HostCommissionTermsDto(
    val type: String,
    val percent: Double? = null,
    val fee: HostMoneyDto? = null,
    val source: String? = null,
    val cashBookings: String? = null,
) {
    companion object {
        /** Despite the name, a percentage of each booking's total (openapi `HostCommissionPlanType`). */
        const val PERCENT_PER_SEAT = "PERCENT_PER_SEAT"
        const val FIXED_PER_BOOKING = "FIXED_PER_BOOKING"
        const val SOURCE_HOST = "HOST"
        const val SOURCE_DEFAULT = "DEFAULT"
        const val CASH_CHARGED = "CHARGED"
        const val CASH_WAIVED = "WAIVED"
    }
}

/** openapi `HostStatement`: one Cairo month (`period`, `YYYY-MM`) by trip date, plus [balance] and [commission] now. */
@Serializable
internal data class HostStatementDto(
    val period: String,
    val from: String,
    val to: String,
    val opening: HostMoneyDto,
    val lines: List<HostStatementLineDto> = emptyList(),
    /** Since MGP-B2: the month's guide fee lines, apart from [lines] (which always name a booking); with them they make `totals`. */
    val guideFees: List<HostStatementGuideFeeDto> = emptyList(),
    val totals: HostEarningsFiguresDto,
    val closing: HostMoneyDto,
    /** Since M6-B11. */
    val balance: HostBalanceNowDto? = null,
    /** Since M6-B11; null also when Seero does not show hosts their terms. */
    val commission: HostCommissionTermsDto? = null,
)

/** openapi `HostStatementLine`: one money event on one booking. */
@Serializable
internal data class HostStatementLineDto(
    val occurredAt: String,
    val entryType: String,
    val bookingId: String,
    val bookingRef: String? = null,
    val departureId: String,
    val departureDate: String? = null,
    val tripTitle: String? = null,
    val gross: HostMoneyDto,
    val commission: HostMoneyDto,
    val refund: HostMoneyDto,
    val payout: HostMoneyDto,
    val hostAmount: HostMoneyDto,
)

/**
 * openapi `HostStatementGuideFee` (MGP-B2): one "Guide fee" line. GUIDE_FEE: a fee charged on the date's last day
 * ([guideFee]); PAYOUT / PAYOUT_VOIDED: a payout netting it out of the transfer ([payout] negative), or that taken back.
 * `hostAmount` is the server's (− guideFee − payout).
 */
@Serializable
internal data class HostStatementGuideFeeDto(
    val occurredAt: String,
    val entryType: String,
    val assignmentId: String,
    val departureId: String,
    val departureDate: String? = null,
    val tripTitle: String? = null,
    val guideFee: HostMoneyDto,
    val payout: HostMoneyDto,
    val hostAmount: HostMoneyDto,
)

/** openapi `HostStatementEntryType`, as the host's statement has them (a value this build does not know is generic). */
internal object HostStatementEntryType {
    const val COLLECT = "COLLECT"
    const val HOST_COLLECTED = "HOST_COLLECTED"
    const val CANCELLATION = "CANCELLATION"
    const val CANCELLATION_ADJUSTED = "CANCELLATION_ADJUSTED"
    const val AFTER_TRIP_REFUND = "AFTER_TRIP_REFUND"
    const val AFTER_TRIP_REFUND_ADJUSTED = "AFTER_TRIP_REFUND_ADJUSTED"
    const val PAYOUT = "PAYOUT"
    const val PAYOUT_VOIDED = "PAYOUT_VOIDED"

    /** Since MGP-B2, on a guide fee line only. */
    const val GUIDE_FEE = "GUIDE_FEE"
}

/** openapi `HostPayout`: one payout Seero recorded sent. */
@Serializable
internal data class HostPayoutDto(
    val id: String,
    val amount: HostMoneyDto,
    val status: String,
    val method: String,
    val reference: String,
    val paidOn: String,
    val paidAt: String? = null,
    val voidedAt: String? = null,
    val departures: List<HostPayoutDepartureDto> = emptyList(),
) {
    companion object {
        const val PAID = "PAID"
        const val VOID = "VOID"
        const val BANK = "BANK"
        const val INSTAPAY = "INSTAPAY"
    }
}

/** openapi `HostPayoutDeparture`. */
@Serializable
internal data class HostPayoutDepartureDto(
    val id: String,
    val date: String? = null,
    val tripTitle: String? = null,
)

/** openapi `HostPayoutPage`. */
@Serializable
internal data class HostPayoutPageDto(
    val items: List<HostPayoutDto>,
    val page: Int,
    val size: Int,
    val totalItems: Int,
    val totalPages: Int,
)
