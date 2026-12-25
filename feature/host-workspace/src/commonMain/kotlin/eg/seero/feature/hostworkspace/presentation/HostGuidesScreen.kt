package eg.seero.feature.hostworkspace.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.catalog.presentation.components.InitialAvatar
import eg.seero.core.catalog.presentation.components.Tint
import eg.seero.core.common.locale.AppLanguage
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLoadingView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.error.SeeroErrorSheet
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.localization.ErrorText
import eg.seero.core.localization.currentAppLanguage
import eg.seero.core.localization.errorText
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.error_generic
import eg.seero.core.localization.generated.resources.error_title_not_done
import eg.seero.core.localization.generated.resources.guide_lang_ar
import eg.seero.core.localization.generated.resources.guide_lang_de
import eg.seero.core.localization.generated.resources.guide_lang_en
import eg.seero.core.localization.generated.resources.guide_lang_es
import eg.seero.core.localization.generated.resources.guide_lang_fr
import eg.seero.core.localization.generated.resources.guide_lang_it
import eg.seero.core.localization.generated.resources.guide_lang_ru
import eg.seero.core.localization.generated.resources.guide_lang_zh
import eg.seero.core.localization.generated.resources.host_dismiss
import eg.seero.core.localization.generated.resources.host_guide_accepted_at
import eg.seero.core.localization.generated.resources.host_guide_answer_by
import eg.seero.core.localization.generated.resources.host_guide_ask_again
import eg.seero.core.localization.generated.resources.host_guide_ask_again_for
import eg.seero.core.localization.generated.resources.host_guide_asked_at
import eg.seero.core.localization.generated.resources.host_guide_call
import eg.seero.core.localization.generated.resources.host_guide_declined_at
import eg.seero.core.localization.generated.resources.host_guide_declined_hint
import eg.seero.core.localization.generated.resources.host_guide_expired_at
import eg.seero.core.localization.generated.resources.host_guide_fee_outside
import eg.seero.core.localization.generated.resources.host_guide_fee_through
import eg.seero.core.localization.generated.resources.host_guide_kind_own
import eg.seero.core.localization.generated.resources.host_guide_kind_seero
import eg.seero.core.localization.generated.resources.host_guide_languages
import eg.seero.core.localization.generated.resources.host_guide_no_fee
import eg.seero.core.localization.generated.resources.host_guide_overlap
import eg.seero.core.localization.generated.resources.host_guide_phone_later
import eg.seero.core.localization.generated.resources.host_guide_rate
import eg.seero.core.localization.generated.resources.host_guide_rate_change
import eg.seero.core.localization.generated.resources.host_guide_rate_change_for
import eg.seero.core.localization.generated.resources.host_guide_rate_for
import eg.seero.core.localization.generated.resources.host_guide_remove
import eg.seero.core.localization.generated.resources.host_guide_remove_for
import eg.seero.core.localization.generated.resources.host_guide_removed_at
import eg.seero.core.localization.generated.resources.host_guide_report
import eg.seero.core.localization.generated.resources.host_guide_report_for
import eg.seero.core.localization.generated.resources.host_guide_status_accepted
import eg.seero.core.localization.generated.resources.host_guide_status_declined
import eg.seero.core.localization.generated.resources.host_guide_status_expired
import eg.seero.core.localization.generated.resources.host_guide_status_other
import eg.seero.core.localization.generated.resources.host_guide_status_pending
import eg.seero.core.localization.generated.resources.host_guide_status_removed
import eg.seero.core.localization.generated.resources.host_guide_status_withdrawn
import eg.seero.core.localization.generated.resources.host_guide_withdrew_at
import eg.seero.core.localization.generated.resources.host_guide_your_rating
import eg.seero.core.localization.generated.resources.host_guides_already_assigned
import eg.seero.core.localization.generated.resources.host_guides_ask
import eg.seero.core.localization.generated.resources.host_guides_asked
import eg.seero.core.localization.generated.resources.host_guides_asked_seero
import eg.seero.core.localization.generated.resources.host_guides_closed
import eg.seero.core.localization.generated.resources.host_guides_closed_request
import eg.seero.core.localization.generated.resources.host_guides_fee_rejected
import eg.seero.core.localization.generated.resources.host_guides_guide_gone
import eg.seero.core.localization.generated.resources.host_guides_intro
import eg.seero.core.localization.generated.resources.host_guides_none
import eg.seero.core.localization.generated.resources.host_guides_not_available
import eg.seero.core.localization.generated.resources.host_guides_not_open
import eg.seero.core.localization.generated.resources.host_guides_not_seero
import eg.seero.core.localization.generated.resources.host_guides_price_changed
import eg.seero.core.localization.generated.resources.host_guides_rated
import eg.seero.core.localization.generated.resources.host_guides_rating_locked
import eg.seero.core.localization.generated.resources.host_guides_rating_too_early
import eg.seero.core.localization.generated.resources.host_guides_remove_not_open
import eg.seero.core.localization.generated.resources.host_guides_removed
import eg.seero.core.localization.generated.resources.host_guides_report_open
import eg.seero.core.localization.generated.resources.host_guides_report_too_early
import eg.seero.core.localization.generated.resources.host_guides_reported
import eg.seero.core.localization.generated.resources.host_guides_seero_only
import eg.seero.core.localization.generated.resources.host_guides_started
import eg.seero.core.localization.generated.resources.host_guides_title
import eg.seero.core.localization.generated.resources.host_guides_too_soon
import eg.seero.core.localization.generated.resources.host_guides_too_soon_unknown
import eg.seero.core.localization.generated.resources.host_not_available_body
import eg.seero.core.localization.generated.resources.host_not_available_title
import eg.seero.core.localization.generated.resources.host_suspended_body
import eg.seero.core.localization.generated.resources.host_suspended_title
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.hostworkspace.model.GuideAssignmentKind
import eg.seero.feature.hostworkspace.model.GuideAssignmentStatus
import eg.seero.feature.hostworkspace.model.HostGuideAssignmentDto
import eg.seero.feature.hostworkspace.presentation.components.HostTopBar
import eg.seero.feature.hostworkspace.presentation.components.cairoMoment
import eg.seero.feature.hostworkspace.presentation.components.cairoTime
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The guides of one of the host's dates (HG-M1): who was asked and what each answered, the ones holding the date first,
 * with each one's kind, fee and how it is paid; a call link only when the server gives the guide's number (a Seero guide
 * once they accept); Remove on a pending or accepted one, "Ask again" on an own guide who said no or let it lapse, and
 * after the date Rate and Report. The coral "Ask a guide" opens [AskGuideSheet] while the date is open and the bus has not left.
 */
@Composable
internal fun HostGuidesScreen(
    departureId: String,
    onBack: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: HostGuidesViewModel = koinViewModel { parametersOf(departureId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    // A guide may have answered while the host was away.
    RefreshesOnReturn(viewModel::reload)
    val uriHandler = LocalUriHandler.current
    val call = remember(uriHandler) { { phone: String -> runCatching { uriHandler.openUri("tel:$phone") } } }

    HostGuidesContent(
        state = state,
        actions =
            HostGuidesActions(
                onBack = onBack,
                onRetry = viewModel::reload,
                onAsk = viewModel::openAsk,
                onCall = { call(it) },
                onRemove = viewModel::openRemove,
                onAskAgain = viewModel::askAgain,
                onRate = viewModel::openRating,
                onReport = viewModel::openReport,
                onDismissNotice = viewModel::dismissNotice,
            ),
    )
    val loaded = state.loaded
    state.ask?.let { sheet ->
        AskGuideSheet(
            sheet = sheet,
            dayLabel = loaded?.let { SeeroFormat.date(it.departure.date) }.orEmpty(),
            onDate =
                loaded
                    ?.rows
                    .orEmpty()
                    .filter { it.isLiveRow }
                    .map { it.assignment.guide.id }
                    .toSet(),
            actions =
                AskGuideActions(
                    onTab = viewModel::onAskTab,
                    onQuery = viewModel::onQuery,
                    onSearch = viewModel::search,
                    onPickOwn = viewModel::pickOwn,
                    onUnpickOwn = viewModel::unpickOwn,
                    onFee = viewModel::onFee,
                    onPaidThroughSeero = viewModel::onPaidThroughSeero,
                    onAskOwn = viewModel::askOwn,
                    onPickOffer = viewModel::pickOffer,
                    onUnpickOffer = viewModel::unpickOffer,
                    onAskSeero = viewModel::askSeero,
                    onRetryOffers = viewModel::retryOffers,
                    onDismiss = viewModel::closeAsk,
                ),
        )
    }
    state.removal?.let { removal ->
        RemoveGuideSheet(
            removal = removal,
            dayLabel = loaded?.let { SeeroFormat.date(it.departure.date) }.orEmpty(),
            onConfirm = viewModel::confirmRemove,
            onDismiss = viewModel::closeRemove,
        )
    }
    state.rating?.let { form ->
        RateGuideSheet(
            form = form,
            actions = RateGuideActions(viewModel::onStars, viewModel::onRatingNote, viewModel::sendRating, viewModel::closeRating),
        )
    }
    state.report?.let { form ->
        ReportGuideSheet(
            form = form,
            actions = ReportGuideActions(viewModel::onReportReason, viewModel::onReportNote, viewModel::sendReport, viewModel::closeReport),
        )
    }
}

internal class HostGuidesActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onAsk: () -> Unit = {},
    val onCall: (String) -> Unit = {},
    val onRemove: (HostGuideAssignmentDto) -> Unit = {},
    val onAskAgain: (HostGuideAssignmentDto) -> Unit = {},
    val onRate: (HostGuideAssignmentDto) -> Unit = {},
    val onReport: (GuideRow) -> Unit = {},
    val onDismissNotice: () -> Unit = {},
)

/** Stateless, for the screenshot tests. */
@Composable
internal fun HostGuidesContent(
    state: HostGuidesUiState,
    actions: HostGuidesActions,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        HostTopBar(
            title = stringResource(Res.string.host_guides_title),
            onBack = actions.onBack,
            subtitle = state.loaded?.let { SeeroFormat.date(it.departure.date) },
        )
        when (val load = state.load) {
            GuidesLoad.Loading -> SeeroLoadingView(Modifier.weight(1f))
            GuidesLoad.NotAvailable ->
                CenteredMessage(
                    stringResource(Res.string.host_not_available_title),
                    stringResource(Res.string.host_not_available_body),
                    Modifier.weight(1f),
                )
            GuidesLoad.Suspended ->
                CenteredMessage(
                    stringResource(Res.string.host_suspended_title),
                    stringResource(Res.string.host_suspended_body),
                    Modifier.weight(1f),
                )
            is GuidesLoad.Failed if load.error.isOffline ->
                SeeroNoConnectionView(onRetry = actions.onRetry, modifier = Modifier.weight(1f))
            is GuidesLoad.Failed ->
                SeeroErrorView(
                    message = load.error.localizedMessage(),
                    retryLabel = stringResource(Res.string.action_retry),
                    onRetry = if (load.error.isRetryable) actions.onRetry else null,
                    modifier = Modifier.weight(1f),
                )
            is GuidesLoad.Loaded -> {
                GuideList(load, state, actions, Modifier.weight(1f))
                if (load.facts.canAsk) AskBar(actions.onAsk)
            }
        }
    }
}

@Composable
private fun GuideList(
    load: GuidesLoad.Loaded,
    state: HostGuidesUiState,
    actions: HostGuidesActions,
    modifier: Modifier = Modifier,
) {
    val arabic = currentAppLanguage == AppLanguage.ARABIC
    // A refused ask, removal or rating is told in the error sheet (ERR-M1); a done one stays a banner in the list.
    state.problem?.let { problem ->
        SeeroErrorSheet(
            props =
                SeeroErrorSheet.Props(
                    error = guideProblemTitle(problem),
                    message = guideProblemText(problem),
                    onDismiss = actions.onDismissNotice,
                    testTag = GUIDES_PROBLEM_TAG,
                ),
        )
    }
    LazyColumn(
        modifier = modifier.fillMaxWidth().testTag(GUIDES_LIST_TAG),
        contentPadding =
            PaddingValues(
                start = SeeroSpacing.gutter,
                end = SeeroSpacing.gutter,
                top = SeeroSpacing.xs,
                bottom = SeeroSpacing.xl,
            ),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        item(key = KEY_INTRO, contentType = KEY_INTRO) {
            Text(
                stringResource(Res.string.host_guides_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        }
        state.notice?.let { notice ->
            item(
                key = KEY_NOTICE,
                contentType = KEY_NOTICE,
            ) { Banner(noticeText(notice), warning = false, onDismiss = actions.onDismissNotice) }
        }
        if (!load.facts.canAsk) {
            item(key = KEY_CLOSED, contentType = KEY_CLOSED) {
                Text(
                    stringResource(if (load.facts.open) Res.string.host_guides_started else Res.string.host_guides_closed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(GUIDES_CLOSED_TAG),
                )
            }
        }
        if (load.rows.isEmpty()) {
            item(key = KEY_NONE, contentType = KEY_NONE) {
                Text(
                    stringResource(Res.string.host_guides_none),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = SeeroSpacing.xl).testTag(GUIDES_NONE_TAG),
                )
            }
        }
        items(load.rows, key = { it.assignment.id }, contentType = { KEY_ROW }) { row ->
            GuideRowCard(row, arabic, actions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GuideRowCard(
    row: GuideRow,
    arabic: Boolean,
    actions: HostGuidesActions,
) {
    val a = row.assignment
    val guide = a.guide
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.lg)
                .testTag(guideRowTag(a.id)),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md), verticalAlignment = Alignment.Top) {
            InitialAvatar(name = guide.name, tint = Tint.Teal, size = SeeroSize.avatarSmall, image = guide.photo?.url)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Text(
                    guide.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    guideLine(guide.city, guide.languages, arabic),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SeeroBadge(props = guideStatusBadge(row.shownStatus))
        }
        SeeroBadge(
            props =
                SeeroBadge.Props(
                    stringResource(
                        if (a.kind ==
                            GuideAssignmentKind.SEERO
                        ) {
                            Res.string.host_guide_kind_seero
                        } else {
                            Res.string.host_guide_kind_own
                        },
                    ),
                    tone = if (a.kind == GuideAssignmentKind.SEERO) SeeroBadge.Tone.Quaternary else SeeroBadge.Tone.Secondary,
                ),
        )
        Text(whenLine(a, row.shownStatus), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(feeLine(a, arabic), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
        a.rating?.let { rating ->
            Text(
                stringResource(Res.string.host_guide_your_rating, rating.stars),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        // The web's "declined" line, on the guide's latest answer only (that is the one offering "Ask again").
        if (row.shownStatus == GuideAssignmentStatus.DECLINED && row.canAskAgain) {
            Text(
                stringResource(Res.string.host_guide_declined_hint, guide.name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(SeeroTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .padding(SeeroSpacing.sm),
            )
        }
        if (a.overlap) {
            Text(
                stringResource(Res.string.host_guide_overlap, guide.name),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(SeeroTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.errorContainer)
                        .padding(SeeroSpacing.sm),
            )
        }
        // A Seero guide's number reaches the host only once they accept (MGP-B1): until then say so, never a dead call link.
        val phone = guide.phone
        if (phone == null && a.kind == GuideAssignmentKind.SEERO && row.shownStatus == GuideAssignmentStatus.PENDING) {
            Text(
                stringResource(Res.string.host_guide_phone_later),
                style = MaterialTheme.typography.bodySmall,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        }
        RowActions(row, phone, actions)
    }
}

/**
 * What the row offers: call (only with a number), rate, report, ask again, remove. Each action is read out with the guide's
 * name (the web's `aria-label`s): with several cards on screen, "Remove" alone doesn't say whom.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowActions(
    row: GuideRow,
    phone: String?,
    actions: HostGuidesActions,
) {
    val a = row.assignment
    val name = a.guide.name
    FlowRow(horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        if (phone != null) {
            RowAction(stringResource(Res.string.host_guide_call, SeeroFormat.ltr(phone)), callTag(a.id)) { actions.onCall(phone) }
        }
        if (row.canRate) {
            val changing = a.rating != null
            RowAction(
                text = stringResource(if (changing) Res.string.host_guide_rate_change else Res.string.host_guide_rate),
                tag = rateTag(a.id),
                description = stringResource(if (changing) Res.string.host_guide_rate_change_for else Res.string.host_guide_rate_for, name),
            ) { actions.onRate(a) }
        }
        if (row.reportReasons.isNotEmpty()) {
            RowAction(
                text = stringResource(Res.string.host_guide_report),
                tag = reportTag(a.id),
                description = stringResource(Res.string.host_guide_report_for, name),
            ) { actions.onReport(row) }
        }
        if (row.canAskAgain) {
            RowAction(
                text = stringResource(Res.string.host_guide_ask_again),
                tag = askAgainTag(a.id),
                description = stringResource(Res.string.host_guide_ask_again_for, name),
            ) { actions.onAskAgain(a) }
        }
        if (row.canRemove) {
            RowAction(
                text = stringResource(Res.string.host_guide_remove),
                tag = removeTag(a.id),
                description = stringResource(Res.string.host_guide_remove_for, name),
                danger = true,
            ) { actions.onRemove(a) }
        }
    }
}

/** [description]: what a screen reader says instead of [text]; null reads [text]. */
@Composable
private fun RowAction(
    text: String,
    tag: String,
    description: String? = null,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        modifier =
            Modifier
                .heightIn(min = SeeroSize.touchTarget)
                .testTag(tag)
                .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
internal fun guideLine(
    city: String,
    languages: List<String>,
    arabic: Boolean,
): String {
    if (languages.isEmpty()) return city
    val names = languages.map { languageName(it) }.joinToString(if (arabic) ARABIC_LIST_SEPARATOR else LIST_SEPARATOR)
    return "$city · ${stringResource(Res.string.host_guide_languages, names)}"
}

/** A language's name in the app's language (the guide profile's list); another code shows as itself. */
@Composable
private fun languageName(code: String): String {
    val res: StringResource? =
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
    return res?.let { stringResource(it) } ?: code.uppercase()
}

@Composable
private fun guideStatusBadge(shown: String): SeeroBadge.Props =
    when (shown) {
        GuideAssignmentStatus.ACCEPTED -> SeeroBadge.Props(stringResource(Res.string.host_guide_status_accepted), SeeroBadge.Tone.Success)
        GuideAssignmentStatus.PENDING -> SeeroBadge.Props(stringResource(Res.string.host_guide_status_pending), SeeroBadge.Tone.Primary)
        GuideAssignmentStatus.DECLINED -> SeeroBadge.Props(stringResource(Res.string.host_guide_status_declined), SeeroBadge.Tone.Error)
        GuideAssignmentStatus.WITHDRAWN -> SeeroBadge.Props(stringResource(Res.string.host_guide_status_withdrawn), SeeroBadge.Tone.Error)
        GuideAssignmentStatus.REMOVED -> SeeroBadge.Props(stringResource(Res.string.host_guide_status_removed), SeeroBadge.Tone.Secondary)
        GuideAssignmentStatus.EXPIRED -> SeeroBadge.Props(stringResource(Res.string.host_guide_status_expired), SeeroBadge.Tone.Secondary)
        else -> SeeroBadge.Props(stringResource(Res.string.host_guide_status_other), SeeroBadge.Tone.Secondary)
    }

/** When it happened, in the words of its status (the web's `assignmentWhen`), in Cairo time. */
@Composable
private fun whenLine(
    a: HostGuideAssignmentDto,
    shown: String,
): String {
    val asked = a.assignedAt
    val at: @Composable (String?) -> String = { value -> moment(value ?: asked) }
    return when (shown) {
        GuideAssignmentStatus.PENDING ->
            a.expiresAt?.let { stringResource(Res.string.host_guide_answer_by, at(it)) }
                ?: stringResource(Res.string.host_guide_asked_at, at(null))
        GuideAssignmentStatus.ACCEPTED -> stringResource(Res.string.host_guide_accepted_at, at(a.respondedAt))
        GuideAssignmentStatus.DECLINED -> stringResource(Res.string.host_guide_declined_at, at(a.respondedAt))
        GuideAssignmentStatus.WITHDRAWN -> stringResource(Res.string.host_guide_withdrew_at, at(a.endedAt))
        GuideAssignmentStatus.REMOVED -> stringResource(Res.string.host_guide_removed_at, at(a.endedAt))
        GuideAssignmentStatus.EXPIRED -> stringResource(Res.string.host_guide_expired_at, at(a.expiresAt ?: a.endedAt))
        else -> stringResource(Res.string.host_guide_asked_at, at(null))
    }
}

/** A server time as "21 Nov, 18:42" in Cairo; shown as sent if it can't be read (it always can). */
@Composable
private fun moment(value: String): String = parseInstant(value)?.let { cairoMoment(it) } ?: value

/** The fee as the server sent it (rule 7), and whether Seero pays it. */
@Composable
private fun feeLine(
    a: HostGuideAssignmentDto,
    arabic: Boolean,
): String {
    val fee = a.fee ?: return stringResource(Res.string.host_guide_no_fee)
    return stringResource(
        if (a.paidThroughSeero) Res.string.host_guide_fee_through else Res.string.host_guide_fee_outside,
        money(fee, arabic),
    )
}

@Composable
private fun noticeText(notice: GuidesNotice): String =
    when (notice) {
        is GuidesNotice.Asked ->
            stringResource(if (notice.seero) Res.string.host_guides_asked_seero else Res.string.host_guides_asked, notice.name)
        is GuidesNotice.Removed -> stringResource(Res.string.host_guides_removed, notice.name)
        is GuidesNotice.Rated -> stringResource(Res.string.host_guides_rated, notice.name)
        is GuidesNotice.Reported -> stringResource(Res.string.host_guides_reported, notice.name)
    }

/** The sheet's title and the offline picture for [problem]; its words are [guideProblemText]. */
private fun guideProblemTitle(problem: GuideProblem): ErrorText =
    if (problem is GuideProblem.Other) {
        problem.error.errorText()
    } else {
        ErrorText(Res.string.error_title_not_done, Res.string.error_generic)
    }

/** Every refusal in words, from its code and reason only (rule 5); anything else is the error's localised message. */
@Composable
internal fun guideProblemText(problem: GuideProblem): String =
    when (problem) {
        is GuideProblem.NotAvailable -> stringResource(Res.string.host_guides_not_available, problem.name)
        is GuideProblem.AlreadyAssigned -> stringResource(Res.string.host_guides_already_assigned, problem.name)
        GuideProblem.GuideGone -> stringResource(Res.string.host_guides_guide_gone)
        GuideProblem.NotOpen -> stringResource(Res.string.host_guides_not_open)
        GuideProblem.RemoveNotOpen -> stringResource(Res.string.host_guides_remove_not_open)
        is GuideProblem.SeeroOnly -> stringResource(Res.string.host_guides_seero_only, problem.name)
        is GuideProblem.NotSeero -> stringResource(Res.string.host_guides_not_seero, problem.name)
        is GuideProblem.PriceChanged -> stringResource(Res.string.host_guides_price_changed, problem.name)
        GuideProblem.FeeRejected -> stringResource(Res.string.host_guides_fee_rejected)
        GuideProblem.RatingTooEarly -> stringResource(Res.string.host_guides_rating_too_early)
        GuideProblem.RatingLocked -> stringResource(Res.string.host_guides_rating_locked)
        GuideProblem.ReportTooEarly -> stringResource(Res.string.host_guides_report_too_early)
        GuideProblem.ReportOpen -> stringResource(Res.string.host_guides_report_open)
        GuideProblem.Closed -> stringResource(Res.string.host_guides_closed_request)
        is GuideProblem.TooSoon ->
            problem.at?.let { stringResource(Res.string.host_guides_too_soon, SeeroFormat.ltr(cairoTime(it))) }
                ?: stringResource(Res.string.host_guides_too_soon_unknown)
        is GuideProblem.Other -> problem.error.localizedMessage()
    }

@Composable
private fun Banner(
    text: String,
    warning: Boolean,
    onDismiss: () -> Unit,
) {
    val container = if (warning) MaterialTheme.colorScheme.errorContainer else SeeroTheme.colors.successContainer
    val content = if (warning) MaterialTheme.colorScheme.onErrorContainer else SeeroTheme.colors.onSuccessContainer
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(container)
                .padding(start = SeeroSpacing.md, top = SeeroSpacing.xs, bottom = SeeroSpacing.xs)
                .semantics { liveRegion = if (warning) LiveRegionMode.Assertive else LiveRegionMode.Polite }
                .testTag(if (warning) GUIDES_PROBLEM_TAG else GUIDES_NOTICE_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
    ) {
        Icon(
            (if (warning) SeeroIcons.Info else SeeroIcons.CheckCircle).outlined(),
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(SeeroSize.iconMedium),
        )
        Text(text, style = MaterialTheme.typography.bodyMedium, color = content, modifier = Modifier.weight(1f))
        IconButton(onClick = onDismiss, modifier = Modifier.size(SeeroSize.touchTarget)) {
            Icon(
                SeeroIcons.Close.outlined(),
                contentDescription = stringResource(Res.string.host_dismiss),
                tint = content,
                modifier = Modifier.size(SeeroSize.iconMedium),
            )
        }
    }
}

/** The sticky foot: the screen's one coral step. */
@Composable
private fun AskBar(onAsk: () -> Unit) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .seeroShadow(SeeroElevation.Sticky, RectangleShape, SeeroTheme.colors)
                .background(SeeroTheme.colors.surfaceTranslucent)
                .navigationBarsPadding()
                .padding(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.md),
    ) {
        SeeroPrimaryButton(
            text = stringResource(Res.string.host_guides_ask),
            onClick = onAsk,
            leadingIcon = SeeroIcons.Add.outlined(),
            modifier = Modifier.fillMaxWidth().testTag(GUIDES_ASK_TAG),
        )
    }
}

@Composable
private fun CenteredMessage(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            SeeroIcons.EventBusy.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(SeeroSize.iconState),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(body, style = MaterialTheme.typography.bodyLarge, color = SeeroTheme.colors.onSurfaceSecondary, textAlign = TextAlign.Center)
    }
}

internal fun guideRowTag(id: String) = "host_guide_row_$id"

internal fun callTag(id: String) = "host_guide_call_$id"

internal fun rateTag(id: String) = "host_guide_rate_$id"

internal fun reportTag(id: String) = "host_guide_report_$id"

internal fun askAgainTag(id: String) = "host_guide_ask_again_$id"

internal fun removeTag(id: String) = "host_guide_remove_$id"

internal const val GUIDES_LIST_TAG = "host_guides_list"
internal const val GUIDES_ASK_TAG = "host_guides_ask"
internal const val GUIDES_NOTICE_TAG = "host_guides_notice"
internal const val GUIDES_PROBLEM_TAG = "host_guides_problem"
internal const val GUIDES_CLOSED_TAG = "host_guides_closed"
internal const val GUIDES_NONE_TAG = "host_guides_none"
private const val LIST_SEPARATOR = ", "
private const val ARABIC_LIST_SEPARATOR = "، "
private const val KEY_INTRO = "intro"
private const val KEY_NOTICE = "notice"
private const val KEY_CLOSED = "closed"
private const val KEY_NONE = "none"
private const val KEY_ROW = "row"
