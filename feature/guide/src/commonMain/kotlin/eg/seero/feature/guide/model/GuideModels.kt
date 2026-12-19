package eg.seero.feature.guide.model

import eg.seero.core.catalog.model.ImageDto
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * openapi `GuideProfile` (MG-B1): the signed-in account's guide profile. [phone] is the WhatsApp number hosts reach the
 * guide on; [bio] and [photo] are absent when none; [inviteCode] is the six characters hosts find the guide by;
 * [unavailableDays] are Cairo dates from today on, ascending.
 */
@Serializable
internal data class GuideProfileDto(
    val id: String,
    val name: String,
    val phone: String,
    val city: String,
    val languages: List<String> = emptyList(),
    val bio: String? = null,
    val photo: ImageDto? = null,
    val inviteCode: String,
    val unavailableDays: List<LocalDate> = emptyList(),
    val createdAt: String,
    /** Since MGP-B1: the Seero guide application's state ([SeeroGuideStatus]); null when the guide never applied. */
    val seeroStatus: String? = null,
)

/** openapi `CreateGuideProfileRequest`: [bio] left out (null) when the guide wrote none. */
@Serializable
internal data class CreateGuideProfileRequest(
    val name: String,
    val phone: String,
    val city: String,
    val languages: List<String>,
    val bio: String? = null,
)

/**
 * openapi `UpdateGuideProfileRequest`: absent (null) fields stay as they are on the server (the client's JSON drops
 * nulls, `explicitNulls = false`); an empty [bio] removes it.
 */
@Serializable
internal data class UpdateGuideProfileRequest(
    val name: String? = null,
    val phone: String? = null,
    val city: String? = null,
    val languages: List<String>? = null,
    val bio: String? = null,
)

/** openapi `GuideUnavailableDaysRequest`: the whole new list; empty clears it. */
@Serializable
internal data class GuideUnavailableDaysRequest(
    val days: List<LocalDate>,
)

/** The contract's limits on a guide profile (openapi `CreateGuideProfileRequest`, `GuideLanguages`). */
internal object GuideLimits {
    const val MAX_NAME = 80
    const val MAX_CITY = 80
    const val MAX_BIO = 500
    const val MAX_LANGUAGES = 10

    /** How far ahead a day can be marked (openapi `setMyGuideUnavailableDays`: today up to 365 days ahead). */
    const val DAYS_AHEAD = 365
}

/**
 * openapi `Account` (`getMe`), only the phone (GAP-M2): a new guide profile's WhatsApp number starts from it. Its own copy,
 * as feature:booking and feature:settings have theirs: a feature never imports another's types. Absent until set.
 */
@Serializable
internal data class AccountPhoneDto(
    val phone: String? = null,
)
