package eg.seero.feature.booking.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import eg.seero.core.designsystem.components.SeatBadge
import eg.seero.core.designsystem.components.SeeroSkeleton
import eg.seero.core.designsystem.components.SeeroSkeletonCircle
import eg.seero.core.designsystem.components.SeeroSkeletonLine
import eg.seero.core.designsystem.components.SeeroStepper
import eg.seero.core.designsystem.components.SeeroTextFields
import eg.seero.core.designsystem.components.rememberSyncedText
import eg.seero.core.designsystem.format.SeeroFormat
import eg.seero.core.designsystem.theme.SeeroBorder
import eg.seero.core.designsystem.theme.SeeroElevation
import eg.seero.core.designsystem.theme.SeeroSize
import eg.seero.core.designsystem.theme.SeeroSpacing
import eg.seero.core.designsystem.theme.SeeroTheme
import eg.seero.core.designsystem.theme.seeroShadow
import eg.seero.core.localization.generated.resources.Res
import eg.seero.core.localization.generated.resources.booking_guest_name
import eg.seero.core.localization.generated.resources.booking_guest_phone
import eg.seero.core.localization.generated.resources.booking_guest_phone_invalid
import eg.seero.core.localization.generated.resources.booking_guest_title
import eg.seero.core.localization.generated.resources.booking_party_count
import eg.seero.core.localization.generated.resources.booking_party_decrease
import eg.seero.core.localization.generated.resources.booking_party_increase
import eg.seero.core.localization.generated.resources.booking_party_max
import eg.seero.core.localization.generated.resources.booking_party_size
import eg.seero.core.localization.generated.resources.booking_seats_left_cap
import eg.seero.core.localization.generated.resources.booking_summary_party
import eg.seero.core.localization.generated.resources.booking_summary_price
import eg.seero.core.localization.generated.resources.booking_summary_total_note
import eg.seero.core.localization.generated.resources.departure_back_on
import eg.seero.core.localization.generated.resources.departure_cancelled
import eg.seero.core.localization.generated.resources.departure_closed
import eg.seero.core.localization.generated.resources.departure_sold_out
import eg.seero.core.localization.generated.resources.departures_pick_a_date
import eg.seero.core.localization.generated.resources.format_pair
import eg.seero.core.localization.generated.resources.trip_dates_empty
import eg.seero.core.network.MoneyDto
import eg.seero.feature.booking.model.BookingDepartureDto
import eg.seero.feature.booking.model.laterReturnDate
import eg.seero.feature.booking.presentation.DateAvailability
import eg.seero.feature.booking.presentation.availability
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * "Pick a date", then one row per date (HANDOFF screen 4): a radio, the date and its `05:00 → 22:00`
 * (always left to right), and a pill with the seats left or why the date cannot be booked. Only an
 * open date can be picked here.
 */
@Composable
internal fun DateRows(
    departures: List<BookingDepartureDto>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        SectionLabel(stringResource(Res.string.departures_pick_a_date))
        if (departures.isEmpty()) {
            Text(
                text = stringResource(Res.string.trip_dates_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = SeeroTheme.colors.onSurfaceSecondary,
            )
        } else {
            Column(modifier = Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                departures.forEach { departure ->
                    DateRow(departure, selected = departure.id == selectedId, onSelect = { onSelect(departure.id) })
                }
            }
        }
    }
}

/**
 * Open: `surface` with `elevation.level1`; selected: `primaryContainer` ringed in `primary`. Any date
 * that cannot be booked sits on muted `surfaceContainer` with a dashed radio (the handoff's sold-out
 * row); its reason is told by the pill (D3): "Sold out" on `track`, "Cancelled" in `error` with the
 * date struck through, "Booking closed" as an outlined pill.
 */
@Composable
private fun DateRow(
    departure: BookingDepartureDto,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    val x = SeeroTheme.colors
    val shape = SeeroTheme.shapes.extraLarge
    val availability = departure.availability
    val open = availability == DateAvailability.Open
    val background =
        when {
            open && selected -> c.primaryContainer
            open -> c.surface
            else -> c.surfaceContainer
        }
    val content = if (open) c.onSurface else x.onSurfaceDisabled
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .then(if (open && !selected) Modifier.seeroShadow(SeeroElevation.Level1, shape, x) else Modifier)
                .clip(shape)
                .background(background)
                .then(if (open && selected) Modifier.border(SeeroBorder.selected, c.primary, shape) else Modifier)
                .selectable(selected = selected, enabled = open, role = Role.RadioButton, onClick = onSelect)
                .heightIn(min = SeeroSpacing.minTouch)
                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
    ) {
        Radio(selected = selected, open = open)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs)) {
            Text(
                text = SeeroFormat.date(departure.date),
                style = MaterialTheme.typography.titleMedium,
                color = content,
                textDecoration = if (availability == DateAvailability.Cancelled) TextDecoration.LineThrough else null,
                // Wraps with large text (ML-M1): cut to one line, "Sat 17 Oct" and "Sat 31 Oct" both read "Sat".
            )
            // A multi-day trip (M4-B0b) adds the day it is back, so "05:00 → 22:00" is not read as one day.
            val back = departure.laterReturnDate?.let { stringResource(Res.string.departure_back_on, SeeroFormat.date(it)) }
            val times = timesOf(departure)
            val meta = if (times != null && back != null) stringResource(Res.string.format_pair, times, back) else times ?: back
            meta?.let {
                Text(text = it, style = MaterialTheme.typography.labelMedium, color = if (open) c.onSurfaceVariant else content)
            }
        }
        if (open) SeatBadge(left = departure.seatsRemaining) else ReasonPill(availability)
    }
}

/** `05:00 → 22:00` in a left-to-right isolate; null when the server sent no usable times. */
private fun timesOf(departure: BookingDepartureDto): String? {
    val from = departure.departTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
    val to = departure.returnTime?.let { runCatching { LocalTime.parse(it) }.getOrNull() } ?: return null
    return SeeroFormat.timeRange(from, to)
}

/**
 * The handoff's custom radio: a `primary` ring with an inset dot when picked, dashed when it cannot be. Also the
 * checkout's payment-method rows (M3-M1).
 */
@Composable
internal fun Radio(
    selected: Boolean,
    open: Boolean,
) {
    val c = MaterialTheme.colorScheme
    val shape = SeeroTheme.shapes.full
    val ring = if (selected) c.primary else c.outline
    Box(
        modifier =
            Modifier
                .size(SeeroSize.radio)
                .then(
                    if (open) {
                        Modifier.border(SeeroBorder.selected, ring, shape)
                    } else {
                        // The stroke and its dash are built once per size, not on every draw (Compose audit L8).
                        Modifier.drawWithCache {
                            val width = SeeroBorder.selected.toPx()
                            val stroke =
                                Stroke(
                                    width = width,
                                    pathEffect =
                                        PathEffect.dashPathEffect(
                                            floatArrayOf(
                                                width * DASH,
                                                width * DASH,
                                            ),
                                        ),
                                )
                            val radius = (size.minDimension - width) / 2
                            onDrawBehind { drawCircle(color = c.outline, radius = radius, style = stroke) }
                        }
                    },
                ).padding(SeeroBorder.selected + SeeroBorder.selected),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.fillMaxSize().clip(shape).background(c.primary))
    }
}

/** The dash and the gap of a closed date's radio, in stroke widths. */
private const val DASH = 1.5f

@Composable
private fun ReasonPill(availability: DateAvailability) {
    val c = MaterialTheme.colorScheme
    val x = SeeroTheme.colors
    val shape = SeeroTheme.shapes.full
    val (text, look) =
        when (availability) {
            DateAvailability.Cancelled -> stringResource(Res.string.departure_cancelled) to PillLook(c.errorContainer, c.error)
            DateAvailability.Closed ->
                stringResource(Res.string.departure_closed) to
                    PillLook(null, c.onSurfaceVariant, outline = c.outlineVariant)
            // Open never reaches here (it shows the seat badge); sold out is the muted default.
            DateAvailability.SoldOut, DateAvailability.Open ->
                stringResource(Res.string.departure_sold_out) to
                    PillLook(x.track, x.onSurfaceDisabled)
        }
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = look.content,
        maxLines = 1,
        modifier =
            Modifier
                .clip(shape)
                .then(if (look.background != null) Modifier.background(look.background) else Modifier)
                .then(if (look.outline != null) Modifier.border(SeeroBorder.hairline, look.outline, shape) else Modifier)
                .padding(horizontal = SeeroSpacing.sm, vertical = SeeroSpacing.xs),
    )
}

private class PillLook(
    val background: Color?,
    val content: Color,
    val outline: Color? = null,
)

/**
 * "How many people", a pill-shaped `surfaceContainer` track holding a white − button, the count and a
 * `primary` + button, then the limit: the selected date's seats left when that is lower than the
 * server's policy (a hint, the hold still decides), else the policy's maximum. Each end disables
 * itself at its bound; the count is announced when it changes.
 */
@Composable
internal fun PartyStepper(
    partySize: Int,
    maxPartySize: Int,
    seatsLeftCap: Int?,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    val c = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        SectionLabel(stringResource(Res.string.booking_party_size))
        SeeroStepper(
            props =
                SeeroStepper.Props(
                    value = partySize,
                    canDecrease = canDecrease,
                    canIncrease = canIncrease,
                    decreaseLabel = stringResource(Res.string.booking_party_decrease),
                    increaseLabel = stringResource(Res.string.booking_party_increase),
                    valueDescription = pluralStringResource(Res.plurals.booking_party_count, partySize, partySize),
                    onDecrease = onDecrease,
                    onIncrease = onIncrease,
                ),
        )
        // The tighter limit is the one worth saying: the date's seats left, else the policy's maximum.
        Text(
            text =
                if (seatsLeftCap != null) {
                    pluralStringResource(Res.plurals.booking_seats_left_cap, seatsLeftCap, seatsLeftCap)
                } else {
                    pluralStringResource(Res.plurals.booking_party_max, maxPartySize, maxPartySize)
                },
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurfaceVariant,
        )
    }
}

/**
 * "Your details": the name and mobile number the hold is made under (`PlaceHoldRequest.guest`). The
 * number is typed and shown left to right in both languages, and flagged once the field is left with
 * something the contract's `Phone` pattern would refuse. Each field stays above the keyboard and the sticky bar
 * ([keepInViewWithKeyboard], GAP-M1).
 */
@Composable
internal fun GuestDetails(
    name: String,
    phone: String,
    phoneValid: Boolean,
    onNameChange: (String) -> Unit,
    onPhoneChange: (String) -> Unit,
    onDone: () -> Unit,
) {
    var phoneFocused by remember { mutableStateOf(false) }
    val phoneError = phone.isNotEmpty() && !phoneValid && !phoneFocused
    // Not the view model's text as is: it comes back a frame late, which threw the cursor on iOS (see SyncedText).
    val nameText = rememberSyncedText(name, onNameChange)
    val phoneText = rememberSyncedText(phone, onPhoneChange)
    Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
        SectionLabel(stringResource(Res.string.booking_guest_title))
        OutlinedTextField(
            value = nameText.value,
            onValueChange = nameText.onValueChange,
            label = { Text(stringResource(Res.string.booking_guest_name)) },
            singleLine = true,
            shape = SeeroTheme.shapes.medium,
            colors = SeeroTextFields.colors(),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().keepInViewWithKeyboard().testTag(NAME_FIELD_TAG),
        )
        OutlinedTextField(
            value = phoneText.value,
            onValueChange = phoneText.onValueChange,
            label = { Text(stringResource(Res.string.booking_guest_phone)) },
            singleLine = true,
            isError = phoneError,
            supportingText = if (phoneError) ({ Text(stringResource(Res.string.booking_guest_phone_invalid)) }) else null,
            // Phone numbers stay left to right inside Arabic, like times.
            textStyle = LocalTextStyle.current.copy(textDirection = TextDirection.Ltr),
            shape = SeeroTheme.shapes.medium,
            colors = SeeroTextFields.colors(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            modifier =
                Modifier.fillMaxWidth().keepInViewWithKeyboard().testTag(PHONE_FIELD_TAG).onFocusChanged {
                    phoneFocused =
                        it.isFocused
                },
        )
    }
}

/**
 * The price panel (white since M4-M12; the handoff's `surfaceLow`): the per-person price and the party, side by side, and a note that
 * the total comes with the hold. The handoff shows `2 × 450` and a total of 900 here, but the client
 * never multiplies money: before the hold, the contract has no total to show (`HeldSeats.total` is
 * the first), and no booking fee is served in R1, so there is no fee row either.
 */
@Composable
internal fun PriceSummary(
    pricePerPerson: MoneyDto,
    partySize: Int,
) {
    val c = MaterialTheme.colorScheme
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(SeeroTheme.shapes.card)
                // The handoff's `surfaceLow` panel was a tint on a white page; on the off-white page
                // (M4-M12) it would vanish, so it is the white of everything raised off the page.
                .background(MaterialTheme.colorScheme.surface)
                .padding(SeeroSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xs),
    ) {
        SummaryRow(
            label = stringResource(Res.string.booking_summary_price),
            value =
                SeeroFormat.money(
                    pricePerPerson.amount,
                    pricePerPerson.amountPiastres,
                    pricePerPerson.currencyCode,
                    SeeroTheme.locale.isArabic,
                ),
        )
        SummaryRow(
            label = stringResource(Res.string.booking_summary_party),
            value = pluralStringResource(Res.plurals.booking_party_count, partySize, partySize),
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = SeeroSpacing.sm), color = c.outlineVariant)
        Text(
            text = stringResource(Res.string.booking_summary_total_note),
            style = MaterialTheme.typography.bodyMedium,
            color = c.onSurfaceVariant,
        )
    }
}

/** A label and its value on the price panel; also the held-seats screen's party row. */
@Composable
internal fun SummaryRow(
    label: String,
    value: String,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * The form while its trip loads (M3-M14), laid out as [DateRows] and the party section are: the
 * heading's two lines, then "Pick a date" (a fixed label, so text: the text-first rule) over
 * [DATE_ROW_SKELETONS] date rows on their real ground with the radio, date and times shimmering, and
 * the party label. The fields below wait for the trip; a skeleton for them would only be grey bars.
 */
@Composable
internal fun BookingFormSkeleton(modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    val x = SeeroTheme.colors
    val shape = SeeroTheme.shapes.extraLarge
    SeeroSkeleton(
        modifier = modifier.fillMaxWidth().padding(horizontal = SeeroSpacing.gutter, vertical = SeeroSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(SeeroSpacing.xl),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_TITLE_WIDTH))
            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_PRICE_WIDTH))
        }
        Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.md)) {
            SectionLabel(stringResource(Res.string.departures_pick_a_date))
            Column(verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                repeat(DATE_ROW_SKELETONS) {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .seeroShadow(SeeroElevation.Level1, shape, x)
                                .clip(shape)
                                .background(c.surface)
                                .heightIn(min = SeeroSpacing.minTouch)
                                .padding(horizontal = SeeroSpacing.lg, vertical = SeeroSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SeeroSpacing.md),
                    ) {
                        SeeroSkeletonCircle(props = SeeroSkeletonCircle.Props(size = SeeroSize.radio))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SeeroSpacing.sm)) {
                            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_DATE_WIDTH))
                            SeeroSkeletonLine(props = SeeroSkeletonLine.Props(widthFraction = SKELETON_TIMES_WIDTH))
                        }
                    }
                }
            }
        }
        SectionLabel(stringResource(Res.string.booking_party_size))
    }
}

/** Date rows the skeleton shows: about what fits above the fold before the party stepper. */
private const val DATE_ROW_SKELETONS = 3

// The skeleton's line lengths, as shares of their column: the trip's title, its price line, a row's
// date and its times.
private const val SKELETON_TITLE_WIDTH = .7f
private const val SKELETON_PRICE_WIDTH = .5f
private const val SKELETON_DATE_WIDTH = .5f
private const val SKELETON_TIMES_WIDTH = .35f

@Composable
internal fun SectionLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleMedium)
}

/** The phone field, for tests (BookingKeyboardTest measures it against the sticky bar). */
internal const val PHONE_FIELD_TAG = "booking_phone_field"

/** The guest's name (ME-3: the Maestro flows type into it). */
internal const val NAME_FIELD_TAG = "booking_name_field"
