package eg.seero.feature.guide.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.designsystem.components.Overline
import eg.seero.core.designsystem.components.SeeroBadge
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroPrimaryButton
import eg.seero.core.designsystem.components.SeeroSecondaryButton
import eg.seero.core.designsystem.components.SeeroSkeleton
import eg.seero.core.designsystem.components.SeeroSkeletonBlock
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.components.StickyActionBar
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.icon.SeeroIcons
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.generated.resources.guide_boarded_by_a_guide
import eg.seero.core.localization.generated.resources.guide_boarded_by_guide
import eg.seero.core.localization.generated.resources.guide_boarded_by_host
import eg.seero.core.localization.generated.resources.guide_call_host
import eg.seero.core.localization.generated.resources.guide_group_open
import eg.seero.core.localization.generated.resources.guide_group_title
import eg.seero.core.localization.generated.resources.guide_host_title
import eg.seero.core.localization.generated.resources.guide_manifest_empty
import eg.seero.core.localization.generated.resources.guide_manifest_title
import eg.seero.core.localization.generated.resources.guide_meeting_arrive
import eg.seero.core.localization.generated.resources.guide_meeting_none
import eg.seero.core.localization.generated.resources.guide_meeting_title
import eg.seero.core.localization.generated.resources.guide_not_assigned_body
import eg.seero.core.localization.generated.resources.guide_not_assigned_title
import eg.seero.core.localization.generated.resources.guide_phones_hidden
import eg.seero.core.localization.generated.resources.guide_trip_leaves
import eg.seero.core.localization.generated.resources.guide_trip_leaves_back
import eg.seero.core.localization.generated.resources.host_boarded_count
import eg.seero.core.localization.generated.resources.host_call_guest
import eg.seero.core.localization.generated.resources.host_departure_status_cancelled
import eg.seero.core.localization.generated.resources.host_departure_status_completed
import eg.seero.core.localization.generated.resources.host_note_a11y
import eg.seero.core.localization.generated.resources.host_party
import eg.seero.core.localization.generated.resources.host_scan_open
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.guide.data.GuideRefusal
import eg.seero.feature.guide.model.BoardedByDto
import eg.seero.feature.guide.model.GuideDepartureDto
import eg.seero.feature.guide.model.GuideMeetingPointDto
import eg.seero.feature.guide.model.GuideTravellerDto
import eg.seero.feature.guide.presentation.components.CallButton
import eg.seero.feature.guide.presentation.components.GuidePickupHeader
import eg.seero.feature.guide.presentation.components.GuideStateView
import eg.seero.feature.guide.presentation.components.GuideSuspendedView
import eg.seero.feature.guide.presentation.components.GuideTopBar
import eg.seero.feature.guide.presentation.components.cairoTime
import eg.seero.feature.guide.presentation.components.pickupGroups
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * One date the guide accepted (MG-M2): the date and its times, the server's "On board" count, where to stand, the host
 * to call, the date's WhatsApp group, and who is on the bus (boarded or not, and by whom). "Scan tickets" (the step
 * forward, coral) opens the scanner while the date runs. Manifest-lite: never money, never the host's other dates.
 */
@Composable
internal fun GuideDepartureScreen(
    departureId: String,
    onBack: () -> Unit,
    onScan: () -> Unit,
    onSignedOut: () -> Unit,
    viewModel: GuideDepartureViewModel = koinViewModel(key = "guide_departure_$departureId") { parametersOf(departureId) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val signedOut by rememberUpdatedState(onSignedOut)
    LaunchedEffect(state.signedOut) { if (state.signedOut) signedOut() }
    // Back from the scanner: the boarded marks and the count are the server's, read again.
    RefreshesOnReturn(viewModel::load)
    val uriHandler = LocalUriHandler.current
    GuideDepartureContent(
        state = state,
        actions =
            DepartureActions(
                onBack = onBack,
                onRetry = viewModel::load,
                onScan = onScan,
                onCall = { phone -> runCatching { uriHandler.openUri("tel:$phone") } },
                onOpenGroup = { url -> runCatching { uriHandler.openUri(url) } },
            ),
    )
}

internal class DepartureActions(
    val onBack: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onScan: () -> Unit = {},
    val onCall: (phone: String) -> Unit = {},
    val onOpenGroup: (url: String) -> Unit = {},
)

/** Stateless, for the screenshot tests. */
@Composable
internal fun GuideDepartureContent(
    state: GuideDepartureUiState,
    actions: DepartureActions,
) {
    val departure = state.departure
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars),
    ) {
        GuideTopBar(departure?.trip?.title.orEmpty(), actions.onBack)
        val loadError = state.loadError
        when {
            state.refusal == GuideRefusal.Suspended -> GuideSuspendedView(actions.onRetry, Modifier.weight(1f))
            state.refusal == GuideRefusal.NotAssigned ->
                Box(Modifier.weight(1f).testTag(NOT_ASSIGNED_TAG)) {
                    GuideStateView(
                        title = stringResource(Res.string.guide_not_assigned_title),
                        message = stringResource(Res.string.guide_not_assigned_body),
                        icon = SeeroIcons.Block,
                    )
                }
            state.loading -> DepartureSkeleton(Modifier.weight(1f))
            loadError?.isOffline == true -> SeeroNoConnectionView(onRetry = actions.onRetry, modifier = Modifier.weight(1f))
            loadError != null ->
                Box(Modifier.weight(1f)) {
                    SeeroErrorView(
                        message = loadError.localizedMessage(),
                        retryLabel = stringResource(Res.string.action_retry),
                        onRetry = if (loadError.isRetryable) actions.onRetry else null,
                    )
                }
            departure != null -> {
                Departure(departure, state.phonesHidden, actions, Modifier.weight(1f))
                // Scanning is for a date that runs: a called-off or finished one has nothing to board.
                if (departure.status != CANCELLED && departure.status != COMPLETED) {
                    StickyActionBar {
                        SeeroPrimaryButton(
                            text = stringResource(Res.string.host_scan_open),
                            onClick = actions.onScan,
                            leadingIcon = SeeroIcons.QrCodeScanner.outlined(),
                            modifier = Modifier.weight(1f).testTag(SCAN_TAG),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Departure(
    departure: GuideDepartureDto,
    phonesHidden: Boolean,
    actions: DepartureActions,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding =
            PaddingValues(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xs, bottom = SeeroSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        item(key = HEADER_KEY, contentType = HEADER_KEY) { Header(departure) }
        item(key = MEETING_KEY, contentType = SECTION_TYPE) { Meeting(departure.meetingPoint) }
        item(key = HOST_KEY, contentType = SECTION_TYPE) {
            Section(stringResource(Res.string.guide_host_title)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        departure.host.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    CallButton(
                        phone = departure.host.phone,
                        label = stringResource(Res.string.guide_call_host, departure.host.name),
                        onCall = actions.onCall,
                        modifier = Modifier.testTag(CALL_HOST_TAG),
                    )
                }
            }
        }
        departure.groupLink?.let { link ->
            item(key = GROUP_KEY, contentType = SECTION_TYPE) {
                Section(stringResource(Res.string.guide_group_title)) {
                    SeeroSecondaryButton(
                        props =
                            SeeroSecondaryButton.Props(
                                text = stringResource(Res.string.guide_group_open),
                                onClick = { actions.onOpenGroup(link.url) },
                                testTag = GROUP_TAG,
                            ),
                    )
                }
            }
        }
        item(key = MANIFEST_KEY, contentType = HEADER_KEY) {
            Column(Modifier.padding(top = SeeroSpacing.md), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Overline(stringResource(Res.string.guide_manifest_title), modifier = Modifier.semantics { heading() })
                if (phonesHidden && departure.bookings.isNotEmpty()) {
                    Text(
                        stringResource(Res.string.guide_phones_hidden),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (departure.bookings.isEmpty()) {
                    Text(
                        stringResource(Res.string.guide_manifest_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        val groups = departure.pickupGroups()
        if (groups == null) {
            items(departure.bookings, key = { it.ref }, contentType = { TRAVELLER_TYPE }) { traveller ->
                TravellerRow(traveller, actions.onCall)
            }
        } else {
            // MK-M1: who boards where, stop by stop in route order.
            val date = runCatching { LocalDate.parse(departure.date) }.getOrNull()
            groups.forEach { group ->
                item(key = "$PICKUP_KEY:${group.pickup.pickup.id}", contentType = PICKUP_TYPE) { GuidePickupHeader(group.pickup, date) }
                items(group.travellers, key = { it.ref }, contentType = { TRAVELLER_TYPE }) { traveller ->
                    TravellerRow(traveller, actions.onCall)
                }
            }
        }
    }
}

@Composable
private fun Header(departure: GuideDepartureDto) {
    Column(Modifier.padding(top = SeeroSpacing.xs), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
        statusBadge(departure.status)?.let { SeeroBadge(props = it) }
        Text(
            text = SeeroFormat.date(departure.date),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text =
                departure.returnTime?.let {
                    stringResource(Res.string.guide_trip_leaves_back, SeeroFormat.ltr(departure.departTime), SeeroFormat.ltr(it))
                } ?: stringResource(Res.string.guide_trip_leaves, SeeroFormat.ltr(departure.departTime)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // The server's counts (`seatsBoarded` of `seatsBooked`), never summed on the phone.
        if (departure.seatsBooked > 0) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            ) {
                Icon(
                    SeeroIcons.CheckCircle.filled(),
                    contentDescription = null,
                    tint = SeeroTheme.colors.success,
                    modifier = Modifier.size(SeeroSize.iconMedium),
                )
                Text(
                    text = stringResource(Res.string.host_boarded_count, departure.seatsBoarded, departure.seatsBooked),
                    style = MaterialTheme.typography.labelLarge,
                    color = SeeroTheme.colors.onSuccessContainer,
                    modifier = Modifier.testTag(BOARDED_COUNT_TAG),
                )
            }
        }
    }
}

/** A titled panel on the low surface: the meeting point, the host, the group. */
@Composable
private fun Section(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.md),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Overline(title, modifier = Modifier.semantics { heading() })
        content()
    }
}

/** Where the bus leaves and where to stand, as the travellers' tickets say it. */
@Composable
private fun Meeting(point: GuideMeetingPointDto?) {
    Section(stringResource(Res.string.guide_meeting_title)) {
        if (point == null) {
            Text(
                stringResource(Res.string.guide_meeting_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Section
        }
        val place = listOfNotNull(point.placeName, point.city).filter { it.isNotBlank() }.joinToString(PLACE_SEPARATOR)
        if (place.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Icon(
                    SeeroIcons.Place.outlined(),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(SeeroSize.iconMedium),
                )
                Text(place, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
        point.arriveBy?.let {
            Text(
                stringResource(Res.string.guide_meeting_arrive, SeeroFormat.ltr(it)),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        point.whereToStand?.takeIf { it.isNotBlank() }?.let {
            Text(
                it,
                // The host's own words, in their own direction.
                style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * One booking on the bus: the name, the reference (left to right) and the party, boarded with when and by whom, the phone
 * to call a no-show (only inside the server's window), and the booker's note.
 */
@Composable
private fun TravellerRow(
    traveller: GuideTravellerDto,
    onCall: (String) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.large)
                .background(SeeroTheme.colors.surfaceLow)
                .padding(SeeroSpacing.md)
                .testTag(travellerTag(traveller.ref)),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
                Text(
                    traveller.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    SeeroFormat.ltr(traveller.ref),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                stringResource(Res.string.host_party, traveller.partySize),
                style = MaterialTheme.typography.labelLarge,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        }
        parseInstant(traveller.boardedAt)?.let { at -> Boarded(boardedText(cairoTime(at), traveller.boardedBy)) }
        traveller.note?.takeIf { it.isNotBlank() }?.let { Note(it, traveller.ref) }
        traveller.phone?.let { phone ->
            CallButton(
                phone = phone,
                label = stringResource(Res.string.host_call_guest, traveller.name),
                onCall = onCall,
                modifier = Modifier.testTag(callTag(traveller.ref)),
            )
        }
    }
}

/** "Boarded 05:12 · the host" / "· Mona" / "· a guide" (a guide whose account is gone, or a role this build doesn't know). */
@Composable
private fun boardedText(
    time: String,
    by: BoardedByDto?,
): String {
    val at = SeeroFormat.ltr(time)
    return when {
        by?.role == BoardedByDto.HOST -> stringResource(Res.string.guide_boarded_by_host, at)
        by?.role == BoardedByDto.GUIDE && by.guideName != null -> stringResource(Res.string.guide_boarded_by_guide, at, by.guideName)
        else -> stringResource(Res.string.guide_boarded_by_a_guide, at)
    }
}

/** The boarded mark: a green tick and the words, so it does not rest on the colour alone. */
@Composable
private fun Boarded(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
        modifier =
            Modifier
                .clip(SeeroTheme.shapes.full)
                .background(SeeroTheme.colors.successContainer)
                .padding(horizontal = SeeroSpacing.sm, vertical = SeeroSpacing.xs)
                .semantics(mergeDescendants = true) {},
    ) {
        Icon(
            SeeroIcons.CheckCircle.filled(),
            contentDescription = null,
            tint = SeeroTheme.colors.success,
            modifier = Modifier.size(SeeroSize.iconSmall),
        )
        Text(text = text, style = MaterialTheme.typography.labelMedium, color = SeeroTheme.colors.onSuccessContainer)
    }
}

/** The booker's note (MN): folded to two lines, a tap shows all of it; read out as "Note from the guest". */
@Composable
private fun Note(
    note: String,
    ref: String,
) {
    var expanded by rememberSaveable(ref) { mutableStateOf(false) }
    val described = stringResource(Res.string.host_note_a11y, note)
    Row(
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.sm),
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = SeeroSize.touchTarget)
                .clip(SeeroTheme.shapes.medium)
                .background(MaterialTheme.colorScheme.surface)
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(SeeroSpacing.sm)
                .semantics(mergeDescendants = true) { contentDescription = described },
    ) {
        Icon(
            SeeroIcons.StickyNote.outlined(),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(SeeroSize.iconSmall),
        )
        Text(
            text = note,
            style = MaterialTheme.typography.bodySmall.copy(textDirection = TextDirection.Content),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (expanded) Int.MAX_VALUE else NOTE_COLLAPSED_LINES,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

/** A date that no longer runs says so; an open one needs no badge. */
@Composable
private fun statusBadge(status: String): SeeroBadge.Props? =
    when (status) {
        CANCELLED -> SeeroBadge.Props(stringResource(Res.string.host_departure_status_cancelled), SeeroBadge.Tone.Tertiary)
        COMPLETED -> SeeroBadge.Props(stringResource(Res.string.host_departure_status_completed), SeeroBadge.Tone.Secondary)
        else -> null
    }

@Composable
private fun DepartureSkeleton(modifier: Modifier = Modifier) {
    SeeroSkeleton(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.md),
    ) {
        SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_TITLE_FRACTION))
        SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_LINE_FRACTION))
        repeat(SKELETON_PANELS) {
            SeeroSkeletonBlock(
                modifier = Modifier.fillMaxWidth().height(SeeroSize.stateDisc),
                props = SeeroSkeletonBlock.Props(shape = SeeroTheme.shapes.large),
            )
        }
    }
}

/** openapi `HostDepartureStatus` (OPEN, or a new value: no badge, and the scanner stays). */
private const val CANCELLED = "CANCELLED"
private const val COMPLETED = "COMPLETED"

private const val PLACE_SEPARATOR = " · "
private const val NOTE_COLLAPSED_LINES = 2
private const val SKELETON_TITLE_FRACTION = .5f
private const val SKELETON_LINE_FRACTION = .7f
private const val SKELETON_PANELS = 3
private const val HEADER_KEY = "header"
private const val MEETING_KEY = "meeting"
private const val HOST_KEY = "host"
private const val GROUP_KEY = "group"
private const val MANIFEST_KEY = "manifest"
private const val SECTION_TYPE = "section"
private const val TRAVELLER_TYPE = "traveller"
private const val PICKUP_KEY = "pickup"
private const val PICKUP_TYPE = "pickup"

internal const val SCAN_TAG = "guide_scan"
internal const val NOT_ASSIGNED_TAG = "guide_not_assigned"
internal const val CALL_HOST_TAG = "guide_call_host"
internal const val GROUP_TAG = "guide_group"
internal const val BOARDED_COUNT_TAG = "guide_boarded_count"

internal fun travellerTag(ref: String) = "guide_traveller_$ref"

internal fun callTag(ref: String) = "guide_call_$ref"
