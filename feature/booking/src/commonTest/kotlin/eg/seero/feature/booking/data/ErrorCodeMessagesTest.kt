package eg.seero.feature.booking.data

import eg.seero.core.common.result.AppError
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.error_account_unauthorized
import eg.seero.core.localization.generated.resources.error_departure_not_open
import eg.seero.core.localization.generated.resources.error_hold_blocked
import eg.seero.core.localization.generated.resources.error_hold_expired
import eg.seero.core.localization.generated.resources.error_no_seats_available
import eg.seero.core.localization.generated.resources.error_offline_title
import eg.seero.core.localization.generated.resources.error_payment_declined
import eg.seero.core.localization.generated.resources.error_rate_limited
import eg.seero.core.localization.generated.resources.error_title_booking
import eg.seero.core.localization.generated.resources.error_title_generic
import eg.seero.core.localization.generated.resources.error_title_payment
import eg.seero.core.localization.generated.resources.error_title_rate_limited
import eg.seero.core.localization.generated.resources.error_title_signed_out
import eg.seero.core.localization.generated.resources.error_title_update
import eg.seero.core.localization.generated.resources.error_title_validation
import eg.seero.core.localization.generated.resources.error_upgrade_required
import eg.seero.core.localization.generated.resources.error_validation
import eg.seero.core.localization.messageRes
import eg.seero.core.localization.titleRes
import eg.seero.core.localization.unreachable
import eg.seero.core.network.ApiErrorCodes
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `core:localization` matches error codes as literals, because it may not depend on
 * `core:network`, which owns [ApiErrorCodes]. This module sees both, and booking is where
 * these codes come from, so the literals are pinned to the constants here. Every literal
 * `messageRes` matches needs a line in this test.
 */
class ErrorCodeMessagesTest {
    private fun api(code: String) = AppError.Api(code = code, message = null, httpStatus = 409)

    @Test
    fun `the codes booking handles have their own copy`() {
        assertEquals(Res.string.error_hold_expired, api(ApiErrorCodes.HOLD_EXPIRED).messageRes())
        assertEquals(Res.string.error_no_seats_available, api(ApiErrorCodes.NO_SEATS_AVAILABLE).messageRes())
        assertEquals(Res.string.error_departure_not_open, api(ApiErrorCodes.DEPARTURE_NOT_OPEN).messageRes())
        assertEquals(Res.string.error_validation, api(ApiErrorCodes.VALIDATION_FAILED).messageRes())
        assertEquals(Res.string.error_rate_limited, api(ApiErrorCodes.RATE_LIMITED).messageRes())
        assertEquals(Res.string.error_account_unauthorized, api(ApiErrorCodes.UNAUTHORIZED).messageRes())
        assertEquals(Res.string.error_payment_declined, api(ApiErrorCodes.PAYMENT_DECLINED).messageRes())
        assertEquals(Res.string.error_hold_blocked, api(ApiErrorCodes.HOLD_BLOCKED).messageRes())
        assertEquals(Res.string.error_upgrade_required, api(ApiErrorCodes.UPGRADE_REQUIRED).messageRes())
    }

    /** ERR-M1: the error sheet's title, by the same literals. */
    @Test
    fun `the codes have their sheet titles`() {
        assertEquals(Res.string.error_title_booking, api(ApiErrorCodes.HOLD_EXPIRED).titleRes())
        assertEquals(Res.string.error_title_booking, api(ApiErrorCodes.NO_SEATS_AVAILABLE).titleRes())
        assertEquals(Res.string.error_title_booking, api(ApiErrorCodes.DEPARTURE_NOT_OPEN).titleRes())
        assertEquals(Res.string.error_title_booking, api(ApiErrorCodes.HOLD_BLOCKED).titleRes())
        assertEquals(Res.string.error_title_validation, api(ApiErrorCodes.VALIDATION_FAILED).titleRes())
        assertEquals(Res.string.error_title_rate_limited, api(ApiErrorCodes.RATE_LIMITED).titleRes())
        assertEquals(Res.string.error_title_signed_out, api(ApiErrorCodes.UNAUTHORIZED).titleRes())
        assertEquals(Res.string.error_title_payment, api(ApiErrorCodes.PAYMENT_DECLINED).titleRes())
        assertEquals(Res.string.error_title_update, api(ApiErrorCodes.UPGRADE_REQUIRED).titleRes())
        // An unknown code: the generic title and message, never the server's text.
        assertEquals(Res.string.error_title_generic, api("SOMETHING_NEW").titleRes())
        assertEquals(Res.string.error_offline_title, AppError.Network.errorText().title)
        assertEquals(true, AppError.Network.errorText().offline)
        assertEquals(false, AppError.Timeout.errorText().offline)
    }

    @Test
    fun `a refused build keeps the stored booking and ticket - as no signal does`() {
        // MU-B1: a 426 on a revalidation is no new answer; the kept ticket stays reachable while the app is blocked.
        assertEquals(true, api(ApiErrorCodes.UPGRADE_REQUIRED).unreachable)
        assertEquals(false, api(ApiErrorCodes.NOT_FOUND).unreachable)
    }
}
