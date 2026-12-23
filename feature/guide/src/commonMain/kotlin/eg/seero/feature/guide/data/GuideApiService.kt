package eg.seero.feature.guide.data

import eg.seero.core.common.result.AppResult
import eg.seero.core.network.callApi
import eg.seero.core.network.inMemory
import eg.seero.feature.guide.model.AccountPhoneDto
import eg.seero.feature.guide.model.CreateGuideProfileRequest
import eg.seero.feature.guide.model.GuideApplicationDto
import eg.seero.feature.guide.model.GuideApplicationRequest
import eg.seero.feature.guide.model.GuideAssignmentDto
import eg.seero.feature.guide.model.GuideBoardRequest
import eg.seero.feature.guide.model.GuideBoardingDto
import eg.seero.feature.guide.model.GuideDepartureDto
import eg.seero.feature.guide.model.GuideEarningsDto
import eg.seero.feature.guide.model.GuideIdCheckDto
import eg.seero.feature.guide.model.GuidePayoutDto
import eg.seero.feature.guide.model.GuidePayoutRequest
import eg.seero.feature.guide.model.GuideProfileDto
import eg.seero.feature.guide.model.GuideUnavailableDaysRequest
import eg.seero.feature.guide.model.UpdateGuideProfileRequest
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.delete
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLPathPart

/**
 * The guide's own routes (MG-B1, openapi tag `guide`), signed in (core:network's session adds the token). None needs
 * the `GUIDE` role in the token: only a signed-in one.
 */
internal class GuideApiService(
    private val client: HttpClient,
) {
    /** `getMyGuideProfile`: NOT_FOUND while the account has none. */
    suspend fun profile(): AppResult<GuideProfileDto> = callApi { client.get(PATH) }

    /** `getMe`, for the account's phone (GAP-M2). */
    suspend fun me(): AppResult<AccountPhoneDto> = callApi { client.get(ME) }

    /** `createMyGuideProfile` (201). */
    suspend fun create(request: CreateGuideProfileRequest): AppResult<GuideProfileDto> = callApi { client.post(PATH) { setBody(request) } }

    /** `updateMyGuideProfile`: only the fields set in [request] change. */
    suspend fun update(request: UpdateGuideProfileRequest): AppResult<GuideProfileDto> = callApi { client.patch(PATH) { setBody(request) } }

    /**
     * `setMyGuidePhoto`: one `photo` part, a JPEG compressed on the device. The file name is what makes the server read
     * the part as a file rather than a text field. Sent [inMemory]: a streamed form froze iOS (see there).
     */
    suspend fun setPhoto(jpeg: ByteArray): AppResult<GuideProfileDto> =
        callApi {
            val form =
                MultiPartFormDataContent(
                    formData {
                        append(
                            PHOTO_PART,
                            jpeg,
                            Headers.build {
                                append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                                append(HttpHeaders.ContentDisposition, "filename=\"$PHOTO_FILE\"")
                            },
                        )
                    },
                ).inMemory()
            client.put("$PATH/photo") {
                // A photo on a slow mobile link takes longer than a JSON call's limit.
                timeout { requestTimeoutMillis = UPLOAD_TIMEOUT_MILLIS }
                setBody(form)
            }
        }

    /** `removeMyGuidePhoto`. */
    suspend fun removePhoto(): AppResult<GuideProfileDto> = callApi { client.delete("$PATH/photo") }

    /** `setMyGuideUnavailableDays`: the whole new list. */
    suspend fun setUnavailableDays(request: GuideUnavailableDaysRequest): AppResult<GuideProfileDto> =
        callApi { client.put("$PATH/unavailable-days") { setBody(request) } }

    /** `rotateMyGuideInviteCode`. */
    suspend fun rotateInviteCode(): AppResult<GuideProfileDto> = callApi { client.post("$PATH/invite-code") }

    // ---------- Seero guides (MGP-B1, MGP-B2): signed in, with a guide profile ----------

    /** `getMyGuideApplication`: NOT_FOUND while the guide never applied. */
    suspend fun application(): AppResult<GuideApplicationDto> = callApi { client.get(APPLICATION) }

    /** `submitMyGuideApplication`: applies, changes an undecided one, or applies again after a rejection. */
    suspend fun submitApplication(request: GuideApplicationRequest): AppResult<GuideApplicationDto> =
        callApi { client.put(APPLICATION) { setBody(request) } }

    /** `getMyGuideIdCheck` (MGV-B2): NOT_FOUND without a guide profile or while the guide never applied. */
    suspend fun idCheck(): AppResult<GuideIdCheckDto> = callApi { client.get(ID_CHECK) }

    /**
     * `submitMyGuideIdCheck` (MGV-B2): three JPEG parts, `front`, `back` and `selfie`, each compressed on the device far
     * under the server's 10 MB. Each part names a file, so the server reads it as one, not as a text field; sent
     * [inMemory] as [setPhoto] is. The bytes are only in this request: nothing here keeps them.
     */
    suspend fun submitIdCheck(
        front: ByteArray,
        back: ByteArray,
        selfie: ByteArray,
    ): AppResult<GuideIdCheckDto> =
        callApi {
            val form =
                MultiPartFormDataContent(
                    formData {
                        listOf(ID_FRONT to front, ID_BACK to back, ID_SELFIE to selfie).forEach { (part, jpeg) ->
                            append(
                                part,
                                jpeg,
                                Headers.build {
                                    append(HttpHeaders.ContentType, ContentType.Image.JPEG.toString())
                                    append(HttpHeaders.ContentDisposition, "filename=\"$part.jpg\"")
                                },
                            )
                        }
                    },
                ).inMemory()
            client.put(ID_CHECK) {
                timeout { requestTimeoutMillis = ID_UPLOAD_TIMEOUT_MILLIS }
                setBody(form)
            }
        }

    /** `getMyGuidePayoutDetails`, masked: NOT_FOUND while the guide has given none. */
    suspend fun payoutDetails(): AppResult<GuidePayoutDto> = callApi { client.get(PAYOUT) }

    /**
     * `setMyGuidePayoutDetails`: any guide, applied or not (`setMyGuidePayout` refuses a guide who never applied, so the
     * app uses only this one). The body holds the full details; Ktor's logging (debug builds, INFO) prints no bodies.
     */
    suspend fun setPayoutDetails(request: GuidePayoutRequest): AppResult<GuidePayoutDto> =
        callApi { client.put(PAYOUT) { setBody(request) } }

    /** `getMyGuideEarnings`: open to a suspended guide too (it is their money). */
    suspend fun earnings(): AppResult<GuideEarningsDto> = callApi { client.get(EARNINGS) }

    // ---------- guide mode (MG-M2): needs a token with the GUIDE role ----------

    /** `listGuideAssignments`: every assignment, any host's, ordered by when the trip starts. */
    suspend fun assignments(): AppResult<List<GuideAssignmentDto>> = callApi { client.get(ASSIGNMENTS) }

    /** `acceptGuideAssignment`. */
    suspend fun accept(assignmentId: String): AppResult<GuideAssignmentDto> =
        callApi { client.post("$ASSIGNMENTS/${assignmentId.encodeURLPathPart()}/accept") }

    /** `declineGuideAssignment`. */
    suspend fun decline(assignmentId: String): AppResult<GuideAssignmentDto> =
        callApi { client.post("$ASSIGNMENTS/${assignmentId.encodeURLPathPart()}/decline") }

    /** `withdrawGuideAssignment`. */
    suspend fun withdraw(assignmentId: String): AppResult<GuideAssignmentDto> =
        callApi { client.post("$ASSIGNMENTS/${assignmentId.encodeURLPathPart()}/withdraw") }

    /** `getGuideDeparture`: an accepted date's manifest-lite. Online only (offline is M5-M6), so no `If-None-Match`. */
    suspend fun departure(departureId: String): AppResult<GuideDepartureDto> =
        callApi { client.get("$DEPARTURES/${departureId.encodeURLPathPart()}") }

    /** `boardTravellerAsGuide`. [idempotencyKey]: one per scan, the same on a retry of that scan (GuideScanViewModel). */
    suspend fun board(
        departureId: String,
        idempotencyKey: String,
        request: GuideBoardRequest,
    ): AppResult<GuideBoardingDto> =
        callApi {
            client.post("$DEPARTURES/${departureId.encodeURLPathPart()}/board") {
                header(IDEMPOTENCY_KEY, idempotencyKey)
                setBody(request)
            }
        }

    /** `undoBoardingAsGuide`: 204 whether or not it was boarded. [ref] comes from the server's answer, escaped all the same. */
    suspend fun undoBoarding(
        departureId: String,
        ref: String,
    ): AppResult<Unit> = callApi { client.delete("$DEPARTURES/${departureId.encodeURLPathPart()}/board/${ref.encodeURLPathPart()}") }

    companion object {
        const val APPLICATION = "me/guide/application"
        const val ID_CHECK = "me/guide/application/id-check"
        const val ID_FRONT = "front"
        const val ID_BACK = "back"
        const val ID_SELFIE = "selfie"
        const val PAYOUT = "me/guide/payout"
        const val EARNINGS = "me/guide/earnings"
        const val ASSIGNMENTS = "guide/assignments"
        const val DEPARTURES = "guide/departures"
        const val IDEMPOTENCY_KEY = "Idempotency-Key"
        const val ME = "me"
        const val PATH = "me/guide"
        const val PHOTO_PART = "photo"
        const val PHOTO_FILE = "photo.jpg"

        /** One minute: a ~0.5 MB photo at a weak 3G rate, with room to spare. */
        const val UPLOAD_TIMEOUT_MILLIS = 60_000L

        /** Three photos of ~0.5 MB each: three times the one photo's minute. */
        const val ID_UPLOAD_TIMEOUT_MILLIS = 3 * UPLOAD_TIMEOUT_MILLIS
    }
}
