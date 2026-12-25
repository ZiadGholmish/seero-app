package eg.seero.feature.tripdetails.presentation

import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eg.seero.core.catalog.data.LikeState
import eg.seero.core.catalog.presentation.media.ViewerMedia
import eg.seero.core.designsystem.components.SeeroErrorView
import eg.seero.core.designsystem.components.SeeroLikeButton
import eg.seero.core.designsystem.components.SeeroLottie
import eg.seero.core.designsystem.components.SeeroNoConnectionView
import eg.seero.core.designsystem.components.SeeroShareButton
import eg.seero.core.designsystem.components.SeeroTopBar
import eg.seero.core.designsystem.components.animateTopBarSurface
import eg.seero.core.designsystem.lifecycle.RefreshesOnReturn
import eg.seero.core.designsystem.platform.rememberShareSheet
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.action_retry
import eg.seero.core.localization.isOffline
import eg.seero.core.localization.isRetryable
import eg.seero.core.localization.localizedMessage
import eg.seero.feature.tripdetails.model.HostDto
import eg.seero.feature.tripdetails.model.TripDetailDto
import eg.seero.feature.tripdetails.presentation.components.TripAvailability
import eg.seero.feature.tripdetails.presentation.components.TripFacts
import eg.seero.feature.tripdetails.presentation.components.TripFactsSkeleton
import eg.seero.feature.tripdetails.presentation.components.TripHeader
import eg.seero.feature.tripdetails.presentation.components.TripHero
import eg.seero.feature.tripdetails.presentation.components.TripHostCard
import eg.seero.feature.tripdetails.presentation.components.TripInclusions
import eg.seero.feature.tripdetails.presentation.components.TripInclusionsSkeleton
import eg.seero.feature.tripdetails.presentation.components.TripItinerary
import eg.seero.feature.tripdetails.presentation.components.TripItinerarySkeleton
import eg.seero.feature.tripdetails.presentation.components.TripPickups
import eg.seero.feature.tripdetails.presentation.components.TripReviews
import eg.seero.feature.tripdetails.presentation.components.TripStickyBar
import eg.seero.feature.tripdetails.presentation.components.TripTitleBlock
import eg.seero.feature.tripdetails.presentation.components.WaitlistPanelState
import eg.seero.feature.tripdetails.presentation.components.carriesPageFields
import eg.seero.feature.tripdetails.presentation.components.factsSource
import eg.seero.feature.tripdetails.presentation.components.shown
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The trip page (HANDOFF screen 3), in the handoff's order: slider, eyebrow, title and deck, facts,
 * included/excluded, the day in order, host and tips, reviews, availability, and the sticky bar.
 *
 * Text first: while the trip loads, whatever the list card already said (title, location, price, duration, its photo,
 * and since MV-B3 the deck and the bus/place cells) is drawn as it will stay, and only what is not known yet shimmers. Opened cold (a shared link), there is no card yet,
 * so the page is all skeleton until the trip arrives.
 *
 * Without jumping (MV-M7): every part still loading is a skeleton of its loaded size (the hero's box, the deck's lines,
 * the facts cells, the date cards, the bar's price line), the sections that follow the facts are in place from the first
 * frame, and those that may turn out empty (host, reviews) reserve nothing and appear far below the fold. The list is
 * keyed by section, so what the reader is looking at stays put when a section above it changes.
 *
 * The page is edge-to-edge: the hero runs under the status bar, the sticky bar takes the navigation-bar inset. The back
 * button and the heart are a pinned top bar over the page (user, 2026-12-18): floating over the photos at first, then,
 * once the hero has scrolled up under it, on the bar's surface with the trip's title, so the way back never scrolls away.
 */
@Suppress(
    // MultipleEmitters counts the push pre-prompt next to the page, but the prompt is a bottom sheet in its own window: the
    // page is still the screen's one layout.
    "MultipleEmitters",
)
@Composable
internal fun TripDetailScreen(
    slug: String,
    onBack: () -> Unit,
    onContinue: (slug: String, departureId: String) -> Unit,
    modifier: Modifier = Modifier,
    onHostClick: ((HostDto) -> Unit)? = null,
    onSeeAllReviews: ((title: String) -> Unit)? = null,
    date: String? = null,
    placeOpened: Boolean = false,
    pushPrompt: (@Composable (onDone: () -> Unit) -> Unit)? = null,
    onSignIn: () -> Unit = {},
    onTravellerClick: ((publicId: String?) -> Unit)? = null,
    viewModel: TripDetailViewModel =
        koinViewModel { parametersOf(slug, TripLink(date?.let(::linkedDate), placeOpened)) },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Back from a booking: the seats left now (PX-M1). The view model knows which returns need it.
    RefreshesOnReturn(viewModel::onReturn)
    // Right after a successful join (M3-M5): the push pre-prompt, until it says it is done.
    if (state.askForPush) {
        if (pushPrompt != null) pushPrompt(viewModel::pushPromptDone) else SideEffect(Unit) { viewModel.pushPromptDone() }
    }
    val error = state.error
    if (error != null && state.trip == null && error.isOffline) {
        // M6-M4: the trip could not be read for want of a network. The bar stays, so the page is never a dead end (iOS
        // has no system Back).
        Column(modifier.fillMaxSize()) {
            SeeroTopBar(props = SeeroTopBar.Props(onBack = onBack))
            SeeroNoConnectionView(onRetry = viewModel::load, modifier = Modifier.weight(1f), ground = SeeroLottie.Ground.Background)
        }
        return
    }
    if (error != null && state.trip == null) {
        Column(modifier.fillMaxSize()) {
            SeeroTopBar(props = SeeroTopBar.Props(onBack = onBack))
            SeeroErrorView(
                message = error.localizedMessage(),
                retryLabel = stringResource(Res.string.action_retry),
                onRetry = if (error.isRetryable) viewModel::load else null,
                modifier = Modifier.weight(1f),
            )
        }
        return
    }
    val form = state.openWaitlist
    val joinedEmail = state.joinedEmail
    val maxPartySize = state.maxPartySize
    // Remembered so an unrelated recomposition hands the band the same instance (it compares by identity).
    val waitlist =
        remember(form, joinedEmail, maxPartySize, viewModel) {
            WaitlistPanelState(
                form = form,
                joinedEmail = joinedEmail,
                maxPartySize = maxPartySize,
                onOpen = viewModel::openWaitlist,
                onEmailChange = viewModel::setWaitlistEmail,
                onDecrease = viewModel::decreaseWaitlistParty,
                onIncrease = viewModel::increaseWaitlistParty,
                onJoin = viewModel::joinWaitlist,
                onDismissError = viewModel::dismissWaitlistError,
            )
        }
    // The hero's heart (MP-M1): a guest's tap opens the sign-in sheet.
    val onLike = remember(viewModel, onSignIn) { { if (!viewModel.toggleLike()) onSignIn() } }
    TripPage(
        state = state,
        onLike = onLike,
        waitlist = waitlist,
        onDatesRevealed = viewModel::datesRevealed,
        onBack = onBack,
        onSelectDeparture = viewModel::selectDeparture,
        onContinue = { departureId ->
            viewModel.leftToBook()
            onContinue(slug, departureId)
        },
        onHostClick = onHostClick,
        onSeeAllReviews = onSeeAllReviews,
        onTravellerClick = onTravellerClick,
        modifier = modifier,
    )
}

/** The page's sections, in order. Their names are the list's item keys. */
internal enum class TripSection { Hero, Title, Facts, Inclusions, Itinerary, Pickups, Host, Reviews, Availability }

@Composable
private fun TripPage(
    state: TripDetailUiState,
    onLike: () -> Unit,
    waitlist: WaitlistPanelState,
    onDatesRevealed: () -> Unit,
    onBack: () -> Unit,
    onSelectDeparture: (String) -> Unit,
    onContinue: (String) -> Unit,
    onHostClick: ((HostDto) -> Unit)?,
    onSeeAllReviews: ((title: String) -> Unit)?,
    onTravellerClick: ((publicId: String?) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val trip = state.trip
    val header = state.header()
    val sections = sectionsFor(trip)
    val preview = state.preview
    // The gallery once the trip is here; until then the card's photo, the gallery's first item (MV-M7).
    val heroItems =
        remember(trip, preview) {
            trip?.galleryMedia() ?: listOfNotNull(preview?.heroImage ?: preview?.cardImage).map { ViewerMedia.Photo(it) }
        }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // The pinned bar's height, status bar included: what the hero must clear before the bar turns solid, and how far a
    // scroll to a section stops short of the top so the section's heading is not under the bar.
    val barHeight = remember { mutableIntStateOf(0) }

    // Whether the reader has moved the page themselves. Read only inside the effect below, so it never recomposes.
    val touched = remember { mutableStateOf(false) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) touched.value = true }
    }

    // Opened on a linked date (M3-M5): the dates, the picked one and its band come into view once, after the trip has
    // landed too (MV-M7): the band is on the page while it loads, but the sections the trip brings above it would push it
    // away again. The dates may land seconds after the page opened: once the reader has scrolled, the page is theirs and
    // is not moved under them.
    val reveal = state.revealDates && trip != null
    // Called after the scroll, which suspends: the latest callback, not the one the effect started with.
    val datesRevealed by rememberUpdatedState(onDatesRevealed)
    LaunchedEffect(reveal) {
        if (reveal) {
            if (!touched.value) listState.scrollTo(sections, TripSection.Availability, barHeight.intValue)
            datesRevealed()
        }
    }

    // How far the hero has scrolled off the top, for its parallax; read only in its draw phase.
    val heroScrolled = remember(listState) { { if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 0 } }
    val heroGone = remember(listState) { { heroUnderBar(listState, barHeight.intValue) } }

    // imePadding: the waiting-list email field sits low on the page; the list shrinks above the
    // keyboard (and the sticky bar rides on it) so the focused field can be scrolled into view.
    Column(modifier = modifier.fillMaxSize().imePadding()) {
        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag(TRIP_PAGE_TAG),
                contentPadding = PaddingValues(bottom = SeeroSpacing.xl),
            ) {
                // One content type per section (M3-M11, Compose audit M1): each draws differently.
                items(sections, key = { it.name }, contentType = { it }) { section ->
                    Section(
                        section,
                        state,
                        header,
                        trip,
                        heroItems,
                        waitlist,
                        heroScrolled,
                        onSelectDeparture,
                        onHostClick,
                        onSeeAllReviews,
                        onTravellerClick,
                    )
                }
            }
            TripTopBar(
                title = header?.title,
                shareUrl = trip?.shareUrl,
                like = state.like,
                onLike = onLike,
                onBack = onBack,
                heroGone = heroGone,
                modifier = Modifier.onSizeChanged { barHeight.intValue = it.height },
            )
        }
        TripStickyBar(
            price = header?.price,
            selected = state.selectedDeparture,
            cta = state.cta,
            ctaEnabled = state.ctaEnabled,
            onCta = {
                val departureId = state.continueDepartureId
                when {
                    // The button is disabled then; a tap that slips through still does nothing (MV-M9).
                    !state.ctaEnabled -> Unit
                    departureId != null -> onContinue(departureId)
                    // "Choose a date" takes the user to the dates rather than doing nothing; while the trip loads it waits,
                    // as the reveal does (the trip's sections would push the band away again).
                    state.cta == TripCta.ChooseDate && trip != null ->
                        scope.launch { listState.scrollTo(sections, TripSection.Availability, barHeight.intValue) }
                }
            },
            modifier = Modifier.testTag(TRIP_STICKY_BAR_TAG),
        )
    }
}

/**
 * The page's pinned bar: the floating back, share and heart buttons over the photos (HANDOFF screen 3's order); once
 * the hero has gone up under it ([heroGone]), the bar's surface and the trip's title ease in. It replaces the
 * status-bar strip that used to fade in over the list (M1-M1 review #2): the bar's surface covers the status bar too.
 *
 * Share (MDL-M1) sends the server's [shareUrl] as given, never a link built here; it is drawn once the trip has loaded
 * and carries one, and does not wait for the heart.
 */
@Composable
private fun TripTopBar(
    title: String?,
    shareUrl: String?,
    like: LikeState?,
    onLike: () -> Unit,
    onBack: () -> Unit,
    heroGone: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val gone by remember(heroGone) { derivedStateOf(heroGone) }
    val sharer = rememberShareSheet()
    SeeroTopBar(
        modifier = modifier,
        props = SeeroTopBar.Props(onBack = onBack, title = title, style = SeeroTopBar.Style.OverImage),
        surface = animateTopBarSurface(gone),
        // Neither until the trip has loaded (a cold open); the heart (MP-M1) only once something is known about it.
        actions =
            if (shareUrl != null || like != null) {
                {
                    if (shareUrl != null) {
                        SeeroShareButton(
                            modifier = Modifier.testTag(TRIP_SHARE_TAG),
                            props =
                                SeeroShareButton.Props(
                                    style = SeeroTopBar.Style.OverImage,
                                    onClick = { anchor -> sharer.shareLink(shareUrl, anchor) },
                                ),
                        )
                    }
                    if (like != null) {
                        SeeroLikeButton(
                            props =
                                SeeroLikeButton.Props(
                                    liked = like.liked,
                                    count = like.count,
                                    size = SeeroLikeButton.Size.Hero,
                                    onToggle = onLike,
                                ),
                        )
                    }
                }
            } else {
                null
            },
    )
}

/** Whether the hero has scrolled up under the pinned bar (of [barHeight] pixels), or off the page. */
private fun heroUnderBar(
    listState: LazyListState,
    barHeight: Int,
): Boolean {
    val first = listState.layoutInfo.visibleItemsInfo.firstOrNull() ?: return false
    return first.index > 0 || first.size - listState.firstVisibleItemScrollOffset <= barHeight
}

private suspend fun LazyListState.scrollTo(
    sections: List<TripSection>,
    section: TripSection,
    barHeight: Int,
) {
    val index = sections.indexOf(section)
    // Stopped short by the pinned bar's height, so the section starts under the bar, not behind it.
    if (index >= 0) animateScrollToItem(index, -barHeight)
}

/**
 * Sections the trip has data for. While it loads, the sections nearly every trip has, in their places (MV-M7), so the
 * ones that land are not inserted above what is on screen: included, the day and the dates. Host and reviews may be
 * empty, so they reserve nothing; they come in after the day, far below the fold.
 */
private fun sectionsFor(trip: TripDetailDto?): List<TripSection> =
    buildList {
        add(TripSection.Hero)
        add(TripSection.Title)
        add(TripSection.Facts)
        if (trip == null) {
            add(TripSection.Inclusions)
            add(TripSection.Itinerary)
            add(TripSection.Availability)
            return@buildList
        }
        if (trip.included.isNotEmpty() || trip.excluded.isNotEmpty()) add(TripSection.Inclusions)
        if (trip.itinerary.isNotEmpty()) add(TripSection.Itinerary)
        // MK-M1: a trip with several pickup points lists them (one is the facts grid's departure cell already).
        if (trip.pickups.shown.isNotEmpty()) add(TripSection.Pickups)
        if (trip.host != null || trip.tips.isNotEmpty()) add(TripSection.Host)
        val reviews = trip.reviews
        if (reviews != null && (reviews.items.isNotEmpty() || reviews.average != null)) add(TripSection.Reviews)
        add(TripSection.Availability)
    }

@Composable
private fun Section(
    section: TripSection,
    state: TripDetailUiState,
    header: TripHeader?,
    trip: TripDetailDto?,
    heroItems: List<ViewerMedia>,
    waitlist: WaitlistPanelState,
    heroScrolled: () -> Int,
    onSelectDeparture: (String) -> Unit,
    onHostClick: ((HostDto) -> Unit)?,
    onSeeAllReviews: ((title: String) -> Unit)?,
    onTravellerClick: ((publicId: String?) -> Unit)?,
) {
    val padded = Modifier.padding(start = SeeroSpacing.gutter, end = SeeroSpacing.gutter, top = SeeroSpacing.xl)
    when (section) {
        TripSection.Hero -> TripHero(items = heroItems, loading = trip == null, scrolled = heroScrolled)

        TripSection.Title -> {
            // A card from an MV-B3 server carries the deck (MV-M13): drawn as text from the first frame, nothing reserved.
            val preview = state.preview
            TripTitleBlock(
                header = header,
                deck = if (trip != null) trip.deck else preview?.deck,
                deckPending = trip == null && preview?.carriesPageFields != true,
                modifier = padded,
            )
        }

        TripSection.Facts -> {
            val preview = state.preview
            when {
                trip != null -> TripFacts(trip.factsSource(), padded)
                preview != null -> TripFacts(preview.factsSource(), padded)
                else -> TripFactsSkeleton(padded)
            }
        }

        TripSection.Inclusions ->
            if (trip != null) TripInclusions(trip.included, trip.excluded, padded) else TripInclusionsSkeleton(padded)

        TripSection.Itinerary -> if (trip != null) TripItinerary(trip.itinerary, padded) else TripItinerarySkeleton(padded)

        TripSection.Pickups -> trip?.let { TripPickups(it.pickups.shown, padded) }

        TripSection.Host -> trip?.let { TripHostCard(it.host, it.tips, padded, onHostClick) }

        TripSection.Reviews ->
            trip?.reviews?.let { reviews ->
                TripReviews(
                    reviews,
                    padded,
                    onSeeAll = onSeeAllReviews?.let { open -> { open(trip.title) } },
                    onAuthorClick = onTravellerClick,
                )
            }

        TripSection.Availability ->
            TripAvailability(
                departures = state.departures,
                loading = state.departuresLoading,
                selected = state.selectedDeparture,
                alternative = state.alternative,
                policy = trip?.policy,
                waitlist = waitlist,
                waitlistOutcome = state.waitlistOutcome,
                onSelect = onSelectDeparture,
                modifier = Modifier.padding(top = SeeroSpacing.xxl),
                joinedIds = state.joinedWaitlists.keys,
                seatsLoading = state.seatsLoading,
                policyPending = trip == null,
            )
    }
}

/** The trip's own fields once loaded, else the list card's; null for a cold open. */
private fun TripDetailUiState.header(): TripHeader? {
    trip?.let { return TripHeader(it.title, it.subtitle, it.price, it.rating) }
    return preview?.let { TripHeader(it.title, it.subtitle, it.price, it.rating) }
}

/** Lets screenshot tests scroll the page to a section by key. */
internal const val TRIP_PAGE_TAG = "trip_page"

/** The sticky bar, for the keyboard test (the waiting-list email field must stay above it). */
internal const val TRIP_STICKY_BAR_TAG = "trip_sticky_bar"

/** The bar's Share button (MDL-M1). */
internal const val TRIP_SHARE_TAG = "trip_share"

/** A link's `?date=` (`YYYY-MM-DD`); anything else is no date, and the page opens with none picked. */
private fun linkedDate(text: String): LocalDate? =
    try {
        LocalDate.parse(text)
    } catch (_: IllegalArgumentException) {
        null
    }
