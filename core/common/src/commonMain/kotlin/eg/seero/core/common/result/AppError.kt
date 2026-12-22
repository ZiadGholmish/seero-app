package eg.seero.core.common.result

/**
 * A failure the UI can act on.
 *
 * [Api.code] is the backend's stable error code — the contract says the code is
 * what clients branch on, never the message (`ApiError` in `../docs/api/openapi.yaml`).
 * The known codes are `ApiErrorCodes` in `core:network`, the module that speaks the wire format.
 * The message is for logs and for the one case where the backend is the only
 * thing that knows how to phrase the problem.
 */
sealed interface AppError {
    /** No route to the server: airplane mode, dead wifi, DNS. Retryable. */
    data object Network : AppError

    /** The server answered, but not in time. Retryable. */
    data object Timeout : AppError

    /**
     * The server answered with `success: false`. [reason] is the contract's `ApiError.reason` (since MA-B9), finer
     * than [code] on the few failures where a client acts on the difference (e.g. `INSTALL_SECRET_INVALID`, M3-M5).
     * Branch on [code] first; an unknown reason counts as none.
     *
     * [retryAfterSeconds] is the contract's `ApiError.retryAfter` (or the `Retry-After` header when the body has none):
     * whole seconds until the same request can succeed, where the server knows it (`HOLD_BLOCKED`, MB-M1). Counted
     * from when the answer arrived, so the caller reads its clock right away.
     *
     * [violatedFields] is the `field` of each of the contract's `ApiError.violations` (VALIDATION_FAILED only, ERR-M1):
     * the request paths the server refused, e.g. `payout.details`, for a form to mark and name. Only the paths: the
     * entries' messages are never parsed or shown. Empty when the failure is not about one field (a domain rule).
     */
    data class Api(
        val code: String,
        val message: String?,
        val httpStatus: Int?,
        val reason: String? = null,
        val retryAfterSeconds: Long? = null,
        val violatedFields: List<String> = emptyList(),
    ) : AppError

    /** The body did not match the contract. Never retryable — it is a bug. */
    data class Serialization(
        val message: String?,
    ) : AppError

    data class Unknown(
        val message: String?,
    ) : AppError
}
