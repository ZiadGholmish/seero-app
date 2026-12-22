package eg.seero.feature.guide.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import eg.seero.core.designsystem.components.SeeroFilterChip
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.theme.SeeroAlpha
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_back
import eg.seero.core.localization.generated.resources.error_title_generic
import eg.seero.core.localization.generated.resources.guide_days_count
import eg.seero.core.localization.generated.resources.guide_days_marked_a11y
import eg.seero.core.localization.generated.resources.guide_days_next_month
import eg.seero.core.localization.generated.resources.guide_days_none
import eg.seero.core.localization.generated.resources.guide_days_prev_month
import eg.seero.core.localization.generated.resources.guide_lang_ar
import eg.seero.core.localization.generated.resources.guide_lang_de
import eg.seero.core.localization.generated.resources.guide_lang_en
import eg.seero.core.localization.generated.resources.guide_lang_es
import eg.seero.core.localization.generated.resources.guide_lang_fr
import eg.seero.core.localization.generated.resources.guide_lang_it
import eg.seero.core.localization.generated.resources.guide_lang_ru
import eg.seero.core.localization.generated.resources.guide_lang_zh
import eg.seero.core.localization.generated.resources.guide_not_allowed
import eg.seero.core.localization.generated.resources.guide_suspended_body
import eg.seero.core.localization.generated.resources.guide_suspended_title
import eg.seero.core.localization.generated.resources.weekdays_narrow
import eg.seero.feature.guide.presentation.GuideFormProblem
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

/** The guide pages' 64dp top bar: a plain back arrow (auto-mirrored) and the title, as Edit personal info's. */
@Composable
internal fun GuideTopBar(
    title: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = SeeroSize.topBar).padding(horizontal = SeeroSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(SeeroSize.touchTarget)) {
            Icon(
                SeeroIcons.ArrowBack.outlined(),
                contentDescription = stringResource(Res.string.action_back),
                // Set, not inherited: iOS roots have no Scaffold to provide a content colour.
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(SeeroSize.iconNav),
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/**
 * What the error sheet says for a refused profile or days save (ERR-M1), or null with none: a host's or staff account
 * that is never a guide, a paused profile, or the error by its code.
 */
@Composable
internal fun guideProblemSheet(
    problem: GuideFormProblem?,
    onDismiss: () -> Unit,
): SeeroErrorSheet.Props? =
    when (problem) {
        null -> null
        GuideFormProblem.NotAllowed ->
            SeeroErrorSheet.Props(error = ErrorText(Res.string.error_title_generic, Res.string.guide_not_allowed), onDismiss = onDismiss)
        GuideFormProblem.Suspended ->
            SeeroErrorSheet.Props(
                error = ErrorText(Res.string.guide_suspended_title, Res.string.guide_suspended_body),
                onDismiss = onDismiss,
            )
        is GuideFormProblem.Failed -> SeeroErrorSheet.Props(error = problem.error.errorText(), onDismiss = onDismiss)
    }

/** A field's mark under a group with no box of its own (the places), read out at once. */
@Composable
internal fun GuideErrorLine(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive },
    )
}

/**
 * The languages a guide in Egypt is most often asked for, in the order offered. Any other code the profile has (set on
 * the web, say) is offered after them by its code, so it can still be taken out.
 */
internal val OFFERED_LANGUAGES = listOf("ar", "en", "fr", "de", "it", "es", "ru", "zh")

private fun languageNameRes(code: String): StringResource? =
    when (code) {
        "ar" -> Res.string.guide_lang_ar
        "en" -> Res.string.guide_lang_en
        "fr" -> Res.string.guide_lang_fr
        "de" -> Res.string.guide_lang_de
        "it" -> Res.string.guide_lang_it
        "es" -> Res.string.guide_lang_es
        "ru" -> Res.string.guide_lang_ru
        "zh" -> Res.string.guide_lang_zh
        else -> null
    }

/** A language's name in the app's language; a code the app has no name for shows as itself ("NL"). */
@Composable
internal fun languageName(code: String): String = languageNameRes(code)?.let { stringResource(it) } ?: code.uppercase()

/** The languages as chips; a tap adds one at the end or takes it out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LanguageChips(
    selected: List<String>,
    onToggle: (String) -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val codes = OFFERED_LANGUAGES + selected.filterNot { it in OFFERED_LANGUAGES }
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        codes.forEach { code ->
            SeeroFilterChip(
                label = languageName(code),
                selected = code in selected,
                onClick = { if (enabled) onToggle(code) },
                modifier = Modifier.testTag("$LANGUAGE_TAG_PREFIX$code"),
            )
        }
    }
}

/** What the calendar shows and takes; see [GuideCalendar]. */
internal class CalendarMonth(
    /** The first day of the month on screen. */
    val month: LocalDate,
    val today: LocalDate,
    val selected: Set<LocalDate>,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val isSelectable: (LocalDate) -> Boolean,
)

internal class CalendarActions(
    val onToggle: (LocalDate) -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
)

/**
 * One month, weeks starting on Saturday (Egypt's week, in both languages). A marked day is a filled `primary` disc;
 * today has a `primary` ring; days before today or past the last markable one are muted and take no tap. The month
 * changes with the arrows, which auto-mirror: "previous" points to the reading start.
 */
@Composable
internal fun GuideCalendar(
    month: CalendarMonth,
    actions: CalendarActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
        MonthHeader(month, actions)
        val weekdayNames = stringArrayResource(Res.array.weekdays_narrow)
        Row(Modifier.fillMaxWidth()) {
            WEEK_ORDER.forEach { day ->
                Text(
                    text = weekdayNames.getOrNull(day.ordinal).orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = SeeroTheme.colors.onSurfaceSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        monthWeeks(month.month).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { day ->
                    if (day == null) {
                        Spacer(Modifier.weight(1f).aspectRatio(1f))
                    } else {
                        DayCell(day, month, actions.onToggle, Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthHeader(
    month: CalendarMonth,
    actions: CalendarActions,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        MonthArrow(SeeroIcons.ArrowBack, Res.string.guide_days_prev_month, month.canGoBack, actions.onPrevious, PREVIOUS_MONTH_TAG)
        Text(
            text = SeeroFormat.monthYear(month.month),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        MonthArrow(SeeroIcons.ArrowForward, Res.string.guide_days_next_month, month.canGoForward, actions.onNext, NEXT_MONTH_TAG)
    }
}

@Composable
private fun MonthArrow(
    icon: SeeroIcons,
    label: StringResource,
    enabled: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(SeeroSize.touchTarget).testTag(tag)) {
        Icon(
            icon.outlined(),
            contentDescription = stringResource(label),
            tint =
                if (enabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(
                        alpha = SeeroAlpha.stale,
                    )
                },
            modifier = Modifier.size(SeeroSize.iconNav),
        )
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    month: CalendarMonth,
    onToggle: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = MaterialTheme.colorScheme
    val marked = day in month.selected
    val selectable = month.isSelectable(day)
    val label = SeeroFormat.date(day)
    val description = if (marked) stringResource(Res.string.guide_days_marked_a11y, label) else label
    val ring = if (day == month.today && !marked) Modifier.border(SeeroBorder.selected, c.primary, SeeroTheme.shapes.full) else Modifier
    Box(
        modifier =
            modifier
                .aspectRatio(1f)
                .padding(SeeroSpacing.xs / 2)
                .clip(SeeroTheme.shapes.full)
                .then(ring)
                .background(if (marked) c.primary else c.surface)
                .toggleable(value = marked, enabled = selectable, role = Role.Checkbox, onValueChange = { onToggle(day) })
                .semantics { contentDescription = description }
                .testTag("$DAY_TAG_PREFIX$day"),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            // Western digits in both languages (SeeroFormat's rule): the number is Kotlin's.
            text = day.day.toString(),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (marked) FontWeight.Bold else FontWeight.Normal),
            color =
                when {
                    marked -> c.onPrimary
                    selectable -> c.onSurface
                    else -> c.onSurfaceVariant.copy(alpha = SeeroAlpha.stale)
                },
        )
    }
}

/** Saturday first. */
private val WEEK_ORDER =
    listOf(
        DayOfWeek.SATURDAY,
        DayOfWeek.SUNDAY,
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
    )

/** [first]'s month as weeks of seven, Saturday first; null where a week reaches into the month before or after. */
internal fun monthWeeks(first: LocalDate): List<List<LocalDate?>> {
    val last = first.plus(DatePeriod(months = 1)).minus(DatePeriod(days = 1))
    val lead = WEEK_ORDER.indexOf(first.dayOfWeek)
    val days: List<LocalDate?> = List(lead) { null } + (1..last.day).map { LocalDate(first.year, first.month, it) }
    return days.chunked(WEEK_ORDER.size).map { week -> week + List(WEEK_ORDER.size - week.size) { null } }
}

internal const val LANGUAGE_TAG_PREFIX = "guide_language_"
internal const val DAY_TAG_PREFIX = "guide_day_"
internal const val PREVIOUS_MONTH_TAG = "guide_previous_month"
internal const val NEXT_MONTH_TAG = "guide_next_month"

/** "None marked" or "3 days": the days row on the guide page and the calendar's count say it the same way. */
@Composable
internal fun daysCountText(count: Int): String =
    if (count == 0) stringResource(Res.string.guide_days_none) else pluralStringResource(Res.plurals.guide_days_count, count, count)
