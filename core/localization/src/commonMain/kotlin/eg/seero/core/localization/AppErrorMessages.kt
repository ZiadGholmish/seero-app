package eg.seero.core.localization

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import eg.seero.core.common.result.AppError
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.error_account_unauthorized
import eg.seero.core.localization.generated.resources.error_departure_not_open
import eg.seero.core.localization.generated.resources.error_generic
import eg.seero.core.localization.generated.resources.error_hold_blocked
import eg.seero.core.localization.generated.resources.error_hold_expired
import eg.seero.core.localization.generated.resources.error_network
import eg.seero.core.localization.generated.resources.error_no_seats_available
import eg.seero.core.localization.generated.resources.error_offline_body
import eg.seero.core.localization.generated.resources.error_offline_title
import eg.seero.core.localization.generated.resources.error_payment_declined
import eg.seero.core.localization.generated.resources.error_rate_limited
import eg.seero.core.localization.generated.resources.error_timeout
import eg.seero.core.localization.generated.resources.error_title_booking
import eg.seero.core.localization.generated.resources.error_title_generic
import eg.seero.core.localization.generated.resources.error_title_payment
import eg.seero.core.localization.generated.resources.error_title_rate_limited
import eg.seero.core.localization.generated.resources.error_title_signed_out
import eg.seero.core.localization.generated.resources.error_title_timeout
import eg.seero.core.localization.generated.resources.error_title_update
import eg.seero.core.localization.generated.resources.error_title_validation
import eg.seero.core.localization.generated.resources.error_upgrade_required
import eg.seero.core.localization.generated.resources.error_validation
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * One place that turns an [AppError] into something a person can read.
 *
 * Branches on the backend's error *code*, never its message — the contract says
 * the code is the stable part. An unmapped code falls back to the generic
 * string rather than showing the user a raw server message.
 *
 * Returns the resource rather than the text so non-composable callers (the
 * app-wide error host) can carry it and resolve it in the current locale.
 *
 * The codes are literals on purpose: their constants (`ApiErrorCodes`) live in
 * `core:network`, which this module may not depend on (seero-modularization graph).
 * `ErrorCodeMessagesTest` in `feature:booking`, which sees both modules, fails if a
 * literal here drifts from its constant.
 */
fun AppError.messageRes(): StringResource =
    when (this) {
        AppError.Network -> Res.string.error_network
        AppError.Timeout -> Res.string.error_timeout
        is AppError.Api ->
            when (code) {
                HOLD_EXPIRED -> Res.string.error_hold_expired
                NO_SEATS_AVAILABLE -> Res.string.error_no_seats_available
                DEPARTURE_NOT_OPEN -> Res.string.error_departure_not_open
                VALIDATION_FAILED -> Res.string.error_validation
                RATE_LIMITED -> Res.string.error_rate_limited
                // The provider refused to start the payment (M3-M1); the hold is kept, another try or method may work.
                PAYMENT_DECLINED -> Res.string.error_payment_declined
                // Holds paused for this account/device (M3-B13 unpaid holds, or by staff MB-B1): the date + party step has its own state with the time left (MB-M1);
                // this line is for any other place the code reaches.
                HOLD_BLOCKED -> Res.string.error_hold_blocked
                // A signed-in request the session could not keep alive (M3-M0): the tokens are dropped.
                UNAUTHORIZED -> Res.string.error_account_unauthorized
                // This build is below its platform's minimum (MU-B1): the update screen covers the app; a line that still
                // shows (a pull over kept rows in My trips) says why nothing new came.
                UPGRADE_REQUIRED -> Res.string.error_upgrade_required
                else -> Res.string.error_generic
            }
        is AppError.Serialization -> Res.string.error_generic
        is AppError.Unknown -> Res.string.error_generic
    }

/**
 * What the error sheet (`SeeroErrorSheet`, core:designsystem; ERR-M1) says: a short [title], the plain [message], and
 * whether the picture is the no-connection one ([offline]). Resources, not text, so the app-wide host can keep one
 * across a language switch and resolve it in the current language. Also built by hand for a failure that is not an
 * [AppError] (a photo the phone cannot read).
 */
@Immutable
data class ErrorText(
    val title: StringResource,
    val message: StringResource,
    val offline: Boolean = false,
)

/**
 * The sheet's words for this error: [titleRes] over [messageRes], both picked by code, never by the server's message.
 * Offline, the message is what to check (the title already says "No connection").
 */
fun AppError.errorText(): ErrorText =
    ErrorText(
        title = titleRes(),
        message = if (isOffline) Res.string.error_offline_body else messageRes(),
        offline = isOffline,
    )

/**
 * The sheet's title: what happened, in a few words, grouped by what the person can do about it (wait, fix a field,
 * pick again, pay again). An unknown code gets the generic one, as [messageRes] does.
 */
fun AppError.titleRes(): StringResource =
    when (this) {
        AppError.Network -> Res.string.error_offline_title
        AppError.Timeout -> Res.string.error_title_timeout
        is AppError.Api ->
            when (code) {
                VALIDATION_FAILED -> Res.string.error_title_validation
                HOLD_EXPIRED, NO_SEATS_AVAILABLE, DEPARTURE_NOT_OPEN, HOLD_BLOCKED -> Res.string.error_title_booking
                PAYMENT_DECLINED -> Res.string.error_title_payment
                RATE_LIMITED -> Res.string.error_title_rate_limited
                UNAUTHORIZED -> Res.string.error_title_signed_out
                UPGRADE_REQUIRED -> Res.string.error_title_update
                else -> Res.string.error_title_generic
            }
        is AppError.Serialization, is AppError.Unknown -> Res.string.error_title_generic
    }

// Mirrors core:network's ApiErrorCodes; see messageRes. Every literal added here needs a
// matching line in feature:booking's ErrorCodeMessagesTest, or it is not pinned.
private const val HOLD_EXPIRED = "HOLD_EXPIRED"
private const val NO_SEATS_AVAILABLE = "NO_SEATS_AVAILABLE"
private const val DEPARTURE_NOT_OPEN = "DEPARTURE_NOT_OPEN"
private const val VALIDATION_FAILED = "VALIDATION_FAILED"
private const val RATE_LIMITED = "RATE_LIMITED"
private const val UNAUTHORIZED = "UNAUTHORIZED"
private const val PAYMENT_DECLINED = "PAYMENT_DECLINED"
private const val HOLD_BLOCKED = "HOLD_BLOCKED"
private const val UPGRADE_REQUIRED = "UPGRADE_REQUIRED"

/** [messageRes], resolved in the composition's language. */
@Composable
fun AppError.localizedMessage(): String = stringResource(messageRes())

/** 5xx is the server's problem and may pass; 4xx is this request's and will not. */
private const val SERVER_ERROR_FLOOR = 500

/**
 * No route to the server (M6-M4): the screens show the no-connection state (`SeeroNoConnectionView`) for this one
 * and their plain error for everything else. A timeout is not included: the server was reached, or the line is
 * too slow to say, and "check your Wi-Fi" would send the person looking for the wrong thing.
 */
val AppError.isOffline: Boolean
    get() = this == AppError.Network

/**
 * The server could not be reached in time: no route ([isOffline]) or a timeout (a line too weak to answer). What data
 * kept on the phone stands in for (MO-M1: My trips' rows, a booking's details, its saved boarding code). Unlike
 * [isOffline] it includes a timeout: the screen keeps what it has rather than saying "check your Wi-Fi".
 *
 * Also the server refusing this build (426 `UPGRADE_REQUIRED`, MU-B1): it answers nothing new until the app is updated,
 * and the contract says a refused revalidation keeps the stored answer, so the offline ticket stays reachable while the
 * update screen covers the rest of the app.
 */
val AppError.unreachable: Boolean
    get() = this == AppError.Network || this == AppError.Timeout || upgradeRequired

/**
 * The server refused this build (426 `UPGRADE_REQUIRED`, MU-B1): a kept answer shown for it says "update Seero", never
 * "you're offline", which would send the traveller to check a connection that works.
 */
val AppError.upgradeRequired: Boolean
    get() = this is AppError.Api && code == UPGRADE_REQUIRED

/** Retrying a contract mismatch just fails again; retrying a dead network does not. */
val AppError.isRetryable: Boolean
    get() =
        when (this) {
            AppError.Network, AppError.Timeout -> true
            is AppError.Api -> {
                val status = httpStatus
                status == null || status >= SERVER_ERROR_FLOOR
            }
            is AppError.Serialization -> false
            is AppError.Unknown -> true
        }
