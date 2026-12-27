@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.telegramyou.app.ui.glass

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import com.telegramyou.app.i18n.tr
import com.telegramyou.app.ui.icons.Symbols
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.util.lerp
import com.telegramyou.app.ui.glass.GlassAppearance
import com.telegramyou.app.ui.glass.sizedFor
import com.telegramyou.app.ui.glass.GlassCorners
import com.telegramyou.app.ui.glass.GlassGroup
import com.telegramyou.app.ui.glass.GlassScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * The FAB's closed size. Whatever the size, it morphs into the same 56dp
 * [GlassFabMenuDefaults.CloseButtonSize] circle, anchored to its top-end
 * corner, which is where the items come out of.
 */
enum class GlassFabSize(val containerSize: Dp, val corner: Dp, val iconSize: Dp) {
    Baseline(56.dp, 16.dp, 24.dp),
    Medium(80.dp, 20.dp, 28.dp),
    Large(96.dp, 28.dp, 36.dp),
}

/**
 * Container colors tint the glass; content colors go on top. The FAB's
 * container deepens to [closeContainerColor] as it turns into the close
 * button, like M3's FAB menu.
 */
@Immutable
data class GlassFabMenuColors(
    val fabContainerColor: Color,
    val fabContentColor: Color,
    val closeContainerColor: Color,
    val closeContentColor: Color,
    val itemContainerColor: Color,
    val itemContentColor: Color,
)

object GlassFabMenuDefaults {
    // M3 FAB menu metrics (FabMenuBaselineTokens).
    val CloseButtonSize = 56.dp
    val CloseButtonCorner = CloseButtonSize / 2
    val CloseIconSize = 20.dp
    val ItemHeight = 56.dp
    val ItemCorner = ItemHeight / 2
    val ItemLeadingPadding = 24.dp
    val ItemTrailingPadding = 24.dp
    val ItemIconSize = 24.dp
    val ItemIconLabelSpacing = 8.dp

    /** Close button to the bottom item. */
    val CloseButtonGap = 8.dp

    /** Between items. Tight: anything past 2 * 4dp of merge radius fuses them. */
    val ItemGap = 4.dp

    /**
     * Drives a pressed piece's neighbors. Softer than the press itself, so
     * they lag it: the press squeezes the gap before they give way.
     * Bouncy, so they overshoot when squished, and again coming back on
     * release. Same reactor spring as the media controls.
     */
    val ShoveStiffness = 60f
    const val ShoveDamping = 0.45f

    /**
     * How far a traveling item reaches to blob, at the midpoint of its trip.
     * Same as the media controls: generous, so the beads stay stretched
     * between each other and the close button well into the trip.
     */
    val TravelMergeRadius = 60.dp

    /**
     * The fraction of an item's collapse spent sliding before it starts to
     * shrink, so it's still full-size when it blobs into the close button.
     * Opening, the same remap means it's full-size by 65% of the way out.
     */
    const val ShrinkDelay = 0.35f

    /**
     * The fraction of an item's expansion it travels as a circle before it
     * widens into a pill, the opening counterpart of [ShrinkDelay]. By then
     * the bead has (mostly) pinched off from its neighbors, so the pill
     * unrolls as its own shape instead of smearing the goo sideways.
     */
    const val WidenDelay = 0.6f

    /**
     * The fraction of an item's collapse over which its icon and label fade
     * out: gone before it starts blobbing. Opening, they fade in only over the
     * last 20%, after it's pinched off and widened.
     */
    const val ContentFadeEnd = 0.2f

    /** Delay between consecutive items launching: bottom first out, top first in. */
    const val StaggerDelayMillis = 40L
    const val OpeningDurationMillis = 300

    const val TintAlpha = 0.75f

    /**
     * Sized ([sizedFor]) for the items and close button, the smallest pieces
     * at 56dp. The whole menu merges, so it shares one appearance, and a
     * Medium or Large FAB takes theirs.
     */
    val Appearance = GlassAppearance().sizedFor(ItemHeight)

    /** Bouncy out, calm in, as in the media controls. */
    fun expansionSpec(expanding: Boolean, stiffness: Float = Spring.StiffnessVeryLow): AnimationSpec<Float> = spring(
        dampingRatio = if (expanding) Spring.DampingRatioLowBouncy else Spring.DampingRatioNoBouncy,
        stiffness = stiffness,
        visibilityThreshold = 0.0001f,
    )


    /**
     * An Add icon that turns 45° into an X as the FAB becomes the close
     * button. The bounce in [progress] makes it wiggle past the X and settle.
     * Fills whatever size the menu gives it (24dp → 20dp for the baseline FAB).
     */
    val AddToCloseIcon: @Composable (progress: () -> Float) -> Unit = { progress ->
        Icon(
            Symbols.Add,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = 45f * progress() },
        )
    }

    @Composable
    fun primaryColors() = with(MaterialTheme.colorScheme) {
        GlassFabMenuColors(
            fabContainerColor = primaryContainer,
            fabContentColor = onPrimaryContainer,
            closeContainerColor = primary,
            closeContentColor = onPrimary,
            itemContainerColor = primaryContainer,
            itemContentColor = onPrimaryContainer,
        )
    }

    @Composable
    fun secondaryColors() = with(MaterialTheme.colorScheme) {
        GlassFabMenuColors(
            fabContainerColor = secondaryContainer,
            fabContentColor = onSecondaryContainer,
            closeContainerColor = secondary,
            closeContentColor = onSecondary,
            itemContainerColor = secondaryContainer,
            itemContentColor = onSecondaryContainer,
        )
    }

    @Composable
    fun tertiaryColors() = with(MaterialTheme.colorScheme) {
        GlassFabMenuColors(
            fabContainerColor = tertiaryContainer,
            fabContentColor = onTertiaryContainer,
            closeContainerColor = tertiary,
            closeContentColor = onTertiary,
            itemContainerColor = tertiaryContainer,
            itemContentColor = onTertiaryContainer,
        )
    }
}

/** M3 allows 2–6 items. One per expansion driver. */
private const val MaxItems = 6

/**
 * Receiver of [GlassFabMenu]'s content: what a [GlassFabMenuItem] needs from
 * its menu (the shared glass group, its expansion driver, colors).
 */
@Stable
class GlassFabMenuScope internal constructor(
    internal val glassScope: GlassScope,
    internal val group: GlassGroup,
    internal val state: GlassFabMenuState,
    internal val expanded: Boolean,
    internal val onExpandedChange: (Boolean) -> Unit,
    internal val colors: GlassFabMenuColors,
    internal val appearance: GlassAppearance,
    internal val tintAlpha: Float,
    internal val travelMergeRadius: Dp,
)

/** The menu's animation drivers, shared by the menu's layout and its items. */
@Stable
internal class GlassFabMenuState {
    /** 0 = FAB, 1 = close button. Bouncy, so it overshoots past 1 opening. */
    val checkedProgress = Animatable(0f)

    /** Per item, bottom (0) to top: 0 = tucked behind the close button, 1 = in its slot. */
    val expansions = List(MaxItems) { Animatable(0f) }

    /** How many items the layout last measured, for the top-first closing order. */
    var itemCount by mutableIntStateOf(0)

    /** The FAB's size, for how far its press grows. Set by the menu. */
    var fabSize = GlassFabSize.Medium

    /** The FAB's current side, from the FAB's size to the close button's. */
    fun fabLength(): Dp = lerp(fabSize.containerSize, GlassFabMenuDefaults.CloseButtonSize, checkedProgress.value.coerceIn(0f, 1f))

    /**
     * How much taller piece [piece] gets fully pressed ([PressShape]'s
     * scale): the FAB / close button by its side, an item by its height.
     */
    fun pressGrowth(piece: Int): Dp =
        PressShape.growth(if (piece == 0) fabLength() else GlassFabMenuDefaults.ItemHeight)

    // Presses, bottom (0) to top, and the close button's. Each press drives
    // its own piece; its shove (the same press on a softer spring) drives how
    // far its neighbors have given way.
    val itemPresses = List(MaxItems) { Animatable(0f) }
    val itemShoves = List(MaxItems) { Animatable(0f) }
    val fabPress = Animatable(0f)
    val fabShove = Animatable(0f)

    fun expansionOf(index: Int): Float = expansions.getOrNull(index)?.value ?: 0f

    // Each item's slot and where the layout last placed it, in the menu's
    // coordinates, for hit testing a press that sweeps across the stack.
    val slots = arrayOfNulls<GlassFabMenuItemSlot>(MaxItems)
    val itemBounds = Array(MaxItems) { Rect.Zero }

    /**
     * The item under [position] (menu coordinates), or -1. Inside a gap next
     * to the [current] item it holds on to that one, so sliding between
     * neighbors doesn't flicker through "nothing". The pressed item has also
     * grown into its gaps, which makes it a little sticky on its own.
     */
    fun itemAt(position: Offset, current: Int, gapPx: Float): Int {
        // The current item first, gaps included: where a squeezed gap lets
        // two items overlap, it keeps the press instead of the lower one
        // taking it, reshaping the stack, and maybe handing it back.
        if (current in 0 until itemCount && slots[current]?.enabled == true) {
            val b = itemBounds[current]
            if (Rect(b.left, b.top - gapPx, b.right, b.bottom + gapPx).contains(position)) return current
        }
        for (i in 0 until itemCount) {
            if (slots[i]?.enabled == true && itemBounds[i].contains(position)) return i
        }
        return -1
    }

    /**
     * How presses reshape the stack, in px: the media controls' trade of
     * space, turned vertical. Piece 0 is the close button, piece j > 0 is item
     * j - 1. A pressed piece grows by its press; each neighbor gives up its
     * share of that growth with the press's lagging shove, and until it
     * catches up, the growth eats into the gap between them instead.
     *
     * Returns each piece's height change, and each gap's change (gap j is
     * between pieces j and j + 1). [linked] is false while the menu is
     * closed, so a FAB press doesn't touch the tucked items.
     */
    fun Density.pressDeltas(count: Int, linked: Boolean): Pair<FloatArray, FloatArray> {
        val pieces = count + 1
        // Piece j's neighbor below / above, if it has one.
        fun hasBelow(j: Int) = j > 1 || (j == 1 && linked)
        fun hasAbove(j: Int) = j + 1 < pieces && (j > 0 || linked)
        val growth = FloatArray(pieces) { j -> pressGrowth(j).toPx() }
        // Clamped: only presses take space. Shoves aren't: their dip below
        // 0 on release is the neighbors bouncing back past their size.
        val press = FloatArray(pieces) { j ->
            (if (j == 0) fabPress.value else itemPresses[j - 1].value).coerceAtLeast(0f)
        }
        val shove = FloatArray(pieces) { j -> if (j == 0) fabShove.value else itemShoves[j - 1].value }
        // How much of its growth a piece takes from each neighbor.
        val share = FloatArray(pieces) { j ->
            val neighbors = (if (hasBelow(j)) 1 else 0) + (if (hasAbove(j)) 1 else 0)
            if (neighbors == 0) 0f else growth[j] / neighbors
        }
        val heights = FloatArray(pieces) { j ->
            var h = press[j] * growth[j]
            if (hasBelow(j)) h -= shove[j - 1] * share[j - 1]
            if (hasAbove(j)) h -= shove[j + 1] * share[j + 1]
            h
        }
        val gaps = FloatArray(count) { j ->
            if (!hasAbove(j)) {
                0f
            } else {
                -(press[j] - shove[j]) * share[j] - (press[j + 1] - shove[j + 1]) * share[j + 1]
            }
        }
        return heights to gaps
    }
}

/**
 * Tags an item for the menu's layout. The layout writes the item's [index]
 * (its position in the stack, which the item can't know on its own), and
 * the item picks up its press springs from the menu by it. The rest is what
 * a press sweeping across the stack needs to press and click any item.
 */
internal class GlassFabMenuItemSlot {
    var index by mutableIntStateOf(-1)
    val interactionSource = MutableInteractionSource()
    var onClick: () -> Unit = {}

    /** Out and settled enough to press: the menu's open and its label's showing. */
    var enabled = false
}

/**
 * A liquid-glass M3 Expressive FAB menu. A tinted glass FAB morphs into a 56dp
 * circular close button, and the [GlassFabMenuItem]s goo out of its top:
 * each one grows out of the button as a bead, travels up still bridged to
 * the button and the item below it, pinches off, then unrolls toward the
 * leading edge into a labeled pill. Out bottom first on a bouncy spring, in
 * top first on a calm one, where they blob back into the button and shrink
 * away. Every piece shares one [GlassGroup].
 *
 * The menu's size is the fully expanded stack's, so place it with a
 * bottom-end alignment: the FAB stays put and the items grow upward. Items
 * are trailing-aligned and mirror in RTL.
 *
 * @param travelMergeRadius how far an item reaches to blob with its
 * neighbors at the midpoint of its trip out or in.
 */
@Composable
fun GlassScope.GlassFabMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    colors: GlassFabMenuColors = GlassFabMenuDefaults.primaryColors(),
    fabSize: GlassFabSize = GlassFabSize.Medium,
    appearance: GlassAppearance = GlassFabMenuDefaults.Appearance,
    travelMergeRadius: Dp = GlassFabMenuDefaults.TravelMergeRadius,
    tintAlpha: Float = GlassFabMenuDefaults.TintAlpha,
    staggerDelayMillis: Long = GlassFabMenuDefaults.StaggerDelayMillis,
    expansionStiffness: Float = Spring.StiffnessVeryLow,
    reduceMotion: Boolean = false,
    fabIcon: @Composable (progress: () -> Float) -> Unit = GlassFabMenuDefaults.AddToCloseIcon,
    content: @Composable GlassFabMenuScope.() -> Unit,
) {
    val group = remember { GlassGroup(mergeRadius = 0.dp) }
    val state = remember { GlassFabMenuState() }
    SideEffect {
        state.fabSize = fabSize
    }
    val currentOnExpandedChange by rememberUpdatedState(onExpandedChange)
    val stableOnExpandedChange = remember { { value: Boolean -> currentOnExpandedChange(value) } }

    BackHandler(enabled = expanded) { stableOnExpandedChange(false) }

    LaunchedEffect(expanded, reduceMotion) {
        val target = if (expanded) 1f else 0f
        val openingDuration = GlassFabMenuDefaults.OpeningDurationMillis
        val spec = when {
            reduceMotion -> tween(150)
            expanded -> tween(openingDuration)
            else -> GlassFabMenuDefaults.expansionSpec(false, expansionStiffness)
        }
        launch { state.checkedProgress.animateTo(target, spec) }
        val count = state.itemCount
        state.expansions.forEachIndexed { i, expansion ->
            // Bottom first out, top first in.
            val order = if (expanded) i else (count - 1 - i).coerceAtLeast(0)
            // An item already moving changes direction without a stagger.
            val waiting = abs(expansion.value - (1f - target)) < 0.05f
            val stagger = if (waiting && !reduceMotion) order * staggerDelayMillis else 0L
            val delayMillis = if (expanded) stagger.coerceAtMost(openingDuration / 2L) else stagger
            launch {
                if (delayMillis > 0) delay(delayMillis)
                val itemSpec = if (expanded && !reduceMotion) tween(openingDuration - delayMillis.toInt()) else spec
                expansion.animateTo(target, itemSpec)
            }
        }
    }

    val scope = remember(
        this, group, state, expanded, colors, appearance, tintAlpha, travelMergeRadius,
    ) {
        GlassFabMenuScope(
            glassScope = this,
            group = group,
            state = state,
            expanded = expanded,
            onExpandedChange = stableOnExpandedChange,
            colors = colors,
            appearance = appearance,
            tintAlpha = tintAlpha,
            travelMergeRadius = travelMergeRadius,
        )
    }

    Layout(
        modifier = modifier,
        content = {
            scope.content()
            // Last, so its content draws over the tucked items'.
            GlassToggleFab(
                expanded = expanded,
                onClick = { stableOnExpandedChange(!expanded) },
                progress = state.checkedProgress,
                press = state.fabPress,
                shove = state.fabShove,
                // The close button's own height change: its press growth,
                // less what the bottom item's press takes from it.
                heightDelta = { with(state) { pressDeltas(itemCount, expanded).first[0] } },
                fabSize = fabSize,
                colors = colors,
                tintAlpha = tintAlpha,
                group = group,
                appearance = appearance,
                icon = fabIcon,
            )
        },
    ) { measurables, _ ->
        val fab = measurables.last()
        val items = measurables.dropLast(1).take(MaxItems)
        if (state.itemCount != items.size) state.itemCount = items.size

        val itemHeight = GlassFabMenuDefaults.ItemHeight.toPx()
        val itemGap = GlassFabMenuDefaults.ItemGap.toPx()
        val closeGap = GlassFabMenuDefaults.CloseButtonGap.toPx()
        val fabSlot = fabSize.containerSize.roundToPx()

        val fabPlaceable = fab.measure(Constraints.fixed(fabSlot, fabSlot))

        // Each item's resting width hugs its content.
        val fullWidths = items.map { it.maxIntrinsicWidth(itemHeight.roundToInt()).coerceAtLeast(itemHeight.roundToInt()) }
        // Sized to the fully expanded, unpressed stack, so it doesn't resize
        // as items move. Overshoot and presses just place outside it.
        val width = maxOf(fabSlot, fullWidths.maxOrNull() ?: 0)
        val stackHeight = if (items.isEmpty()) {
            0
        } else {
            (closeGap + itemHeight + (items.size - 1) * (itemHeight + itemGap)).roundToInt()
        }
        // The close button sits at the top-end of the FAB's slot, so this is
        // also its (unpressed) top: where tucked items sit, and the stack's floor.
        val fabTop = stackHeight

        val (heightDeltas, gapDeltas) = with(state) { pressDeltas(items.size, expanded) }

        // Each item's top and height in fractional px, stacked up from the
        // close button's (pressed) top with every piece's pressed height and
        // every gap's squeeze, then blended from tucked (e = 0: exactly
        // behind the close button) to its slot (e = 1; past 1 flings it
        // higher). Only rounded at the very end, edge by edge.
        val heights = FloatArray(items.size) { i -> (itemHeight + heightDeltas[i + 1]).coerceAtLeast(0f) }
        val tops = FloatArray(items.size)
        var floor = fabTop - heightDeltas[0] - (closeGap + gapDeltas.getOrElse(0) { 0f })
        for (i in items.indices) {
            val restTop = floor - heights[i]
            floor = restTop - (itemGap + gapDeltas.getOrElse(i + 1) { 0f })
            val e = state.expansions[i].value.coerceAtLeast(0f)
            tops[i] = fabTop + e * (restTop - fabTop)
        }

        val itemPlaceables = items.mapIndexed { i, measurable ->
            val slot = measurable.layoutId as? GlassFabMenuItemSlot
            if (slot != null && slot.index != i) slot.index = i
            state.slots[i] = slot
            val e = state.expansions[i].value
            // Travels as a circle, then unrolls into a pill. Clamped: the
            // bounce overshoots vertically, never wider than the content.
            val widen = ((e - GlassFabMenuDefaults.WidenDelay) / (1f - GlassFabMenuDefaults.WidenDelay))
                .coerceIn(0f, 1f)
            val press = state.itemPresses[i].value.coerceAtLeast(0f)
            // Wider by the same factor its press makes it taller, toward
            // the leading edge (the trailing edge stays put).
            val w = (lerp(itemHeight, fullWidths[i].toFloat(), widen) * PressShape.scale(press)).roundToInt()
            // Rounds this item's edges, not its height: rounding each height
            // on its own and stacking them adds the errors up the stack, so
            // items no press touches would jump a pixel or two as the
            // springs cross their .5s. Edges only move when the item does.
            val h = (round(tops[i] + heights[i]) - round(tops[i])).toInt()
            measurable.measure(Constraints.fixed(w, h))
        }

        for (i in items.size until MaxItems) state.slots[i] = null

        layout(width, fabTop + fabSlot) {
            itemPlaceables.forEachIndexed { i, placeable ->
                val y = round(tops[i]).toInt()
                placeable.placeRelative(width - placeable.width, y)
                // Where it actually landed: placeRelative mirrors x in RTL.
                val left = if (layoutDirection == LayoutDirection.Ltr) width - placeable.width else 0
                state.itemBounds[i] = Rect(
                    left.toFloat(),
                    y.toFloat(),
                    (left + placeable.width).toFloat(),
                    (y + placeable.height).toFloat(),
                )
            }
            // Last, so it's on top for touches while items are tucked behind it.
            fabPlaceable.placeRelative(width - fabSlot, fabTop)
        }
    }
}

/**
 * A menu item: a 56dp glass pill with an icon and a label, hugging its
 * content. It comes out of the close button as a circle and unrolls into
 * the pill. Pressed, it works like a media controls button turned vertical:
 * it squishes toward [PressShape]'s corner and scales up uniformly, wider
 * toward the leading edge and taller by taking the room from its neighbors
 * above and below (the close button included), which squish to make it. It grows
 * ahead of them giving way, so it squeezes the gaps without merging into
 * them, then they bounce back on release.
 *
 * A press can sweep: slide from one item onto another and the press moves
 * with you, and releasing clicks whichever item is under your finger then
 * (or nothing, off the items).
 */
@Composable
fun GlassFabMenuScope.GlassFabMenuItem(
    onClick: () -> Unit,
    text: @Composable () -> Unit,
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val slot = remember { GlassFabMenuItemSlot() }
    val index = slot.index
    val e = state.expansionOf(index)
    val collapse = 1f - e
    val shrink = ((collapse - GlassFabMenuDefaults.ShrinkDelay) / (1f - GlassFabMenuDefaults.ShrinkDelay))
        .coerceIn(0f, 1f)
    val contentAlpha = (1f - collapse / GlassFabMenuDefaults.ContentFadeEnd).coerceIn(0f, 1f)
    // Swells mid-trip only, so the bead stays bridged to the button and the
    // item below while it travels, and pinches off before it lands.
    val travel = (4f * e * collapse).coerceIn(0f, 1f)
    val out = expanded && contentAlpha > 0f

    val interactionSource = slot.interactionSource
    val pressed by interactionSource.collectIsPressedAsState()
    val currentOnClick by rememberUpdatedState(onClick)
    SideEffect {
        slot.onClick = { currentOnClick() }
        slot.enabled = out
    }
    val haptics = LocalHapticFeedback.current
    // Until the layout has placed it, it has no springs of its own: it's
    // tucked and disabled then anyway.
    val unplaced = remember { Animatable(0f) }
    PressSpring(
        interactionSource = interactionSource,
        press = state.itemPresses.getOrNull(index) ?: unplaced,
        spatialSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        shove = state.itemShoves.getOrNull(index),
        shoveSpec = spring(GlassFabMenuDefaults.ShoveDamping, GlassFabMenuDefaults.ShoveStiffness),
    )
    val squish by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    )
    val count = state.itemCount
    val isTop = index == count - 1
    // Touch goes through the sweep below instead of clickable, so give
    // screen readers and switch access the click directly.
    val semantics = if (!out) {
        Modifier.clearAndSetSemantics {}
    } else {
        Modifier.semantics {
            role = Role.Button
            onClick {
                currentOnClick()
                true
            }
            // Lets screen reader users close the menu from its far end, as
            // in the M3 sample.
            if (isTop) {
                customActions = listOf(
                    CustomAccessibilityAction(tr("Close menu", "Закрыть меню")) {
                        onExpandedChange(false)
                        true
                    },
                )
            }
        }
    }

    with(glassScope) {
        Box(
            modifier = modifier
                .layoutId(slot)
                .glass(
                    corners = GlassCorners(lerp(GlassFabMenuDefaults.ItemCorner, PressShape.corner(GlassFabMenuDefaults.ItemHeight), squish)),
                    tint = colors.itemContainerColor.copy(alpha = tintAlpha),
                    group = group,
                    scale = 1f - shrink,
                    appearance = appearance,
                    mergeRadius = travelMergeRadius * travel,
                )
                // After .glass, so it fades the content drawn on the glass.
                .graphicsLayer { alpha = contentAlpha }
                .then(semantics)
                // No ripple: the shape morph, resize and blobbing are the
                // indication, driven through the slot's interaction source.
                .pointerInput(slot, state) { sweepPress(slot, state, haptics) },
            contentAlignment = Alignment.CenterEnd,
        ) {
            CompositionLocalProvider(
                LocalContentColor provides colors.itemContentColor,
                LocalTextStyle provides MaterialTheme.typography.titleMedium,
            ) {
                // Measured unbounded and kept trailing: while the glass is
                // still a circle, the content spills past its leading edge
                // (faded out) instead of getting squashed.
                Row(
                    modifier = Modifier
                        .wrapContentWidth(Alignment.End, unbounded = true)
                        .padding(
                            start = GlassFabMenuDefaults.ItemLeadingPadding,
                            end = GlassFabMenuDefaults.ItemTrailingPadding,
                        ),
                    horizontalArrangement = Arrangement.spacedBy(GlassFabMenuDefaults.ItemIconLabelSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(GlassFabMenuDefaults.ItemIconSize), contentAlignment = Alignment.Center) {
                        icon()
                    }
                    text()
                }
            }
        }
    }
}

/**
 * A press that starts on [start] and can sweep across the stack. Whichever
 * item is under the finger is pressed (through its interaction source, so it
 * gets the same grow, squish and shove as a tap); moving onto another item
 * cancels the old press and starts a new one, with a haptic tick. Releasing
 * clicks the item under the finger, if any. The item the gesture started on
 * keeps receiving its pointer events wherever the finger goes, so it tracks
 * the whole sweep.
 */
private suspend fun PointerInputScope.sweepPress(
    start: GlassFabMenuItemSlot,
    state: GlassFabMenuState,
    haptics: HapticFeedback,
) {
    val gapPx = GlassFabMenuDefaults.ItemGap.toPx()
    awaitEachGesture {
        val down = awaitFirstDown()
        val startIndex = start.index
        if (startIndex !in 0 until state.itemCount || !start.enabled) return@awaitEachGesture
        down.consume()

        var active = startIndex
        var press = PressInteraction.Press(down.position)
        start.interactionSource.tryEmit(press)

        fun release(click: Boolean) {
            val slot = state.slots.getOrNull(active) ?: return
            if (click) {
                slot.interactionSource.tryEmit(PressInteraction.Release(press))
                if (slot.enabled) slot.onClick()
            } else {
                slot.interactionSource.tryEmit(PressInteraction.Cancel(press))
            }
        }

        try {
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    release(click = false)
                    break
                }
                if (!change.pressed) {
                    if (active >= 0) release(click = true)
                    break
                }
                change.consume()

                // This node's local position, moved into the menu's space by
                // where the starting item currently sits.
                val position = state.itemBounds[startIndex].topLeft + change.position
                val hit = state.itemAt(position, active, gapPx)
                if (hit != active) {
                    if (active >= 0) release(click = false)
                    active = hit
                    val slot = state.slots.getOrNull(hit)
                    if (slot != null) {
                        press = PressInteraction.Press(position - state.itemBounds[hit].topLeft)
                        slot.interactionSource.tryEmit(press)
                        haptics.performHapticFeedback(HapticFeedbackType.VirtualKey)
                    }
                }
            }
        } catch (e: Throwable) {
            // E.g. the pointer input was reset mid-sweep: don't leave an item pressed.
            if (active >= 0) release(click = false)
            throw e
        }
    }
}

/**
 * The FAB that turns into the close button. Its layout size stays the FAB
 * slot; the glass inside shrinks to the 56dp circle anchored top-end, deepens
 * its tint, and turns its icon. Pressed, it works like an item: squishes
 * toward [PressShape]'s corner and scales up a little, upward and toward the
 * leading edge, taking the room from the bottom item while open.
 * Pressing the bottom item squishes it.
 */
@Composable
private fun GlassScope.GlassToggleFab(
    expanded: Boolean,
    onClick: () -> Unit,
    progress: Animatable<Float, *>,
    press: Animatable<Float, *>,
    shove: Animatable<Float, *>,
    heightDelta: Density.() -> Float,
    fabSize: GlassFabSize,
    colors: GlassFabMenuColors,
    tintAlpha: Float,
    group: GlassGroup,
    appearance: GlassAppearance,
    icon: @Composable (progress: () -> Float) -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    PressSpring(
        interactionSource = interactionSource,
        press = press,
        spatialSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
        shove = shove,
        shoveSpec = spring(GlassFabMenuDefaults.ShoveDamping, GlassFabMenuDefaults.ShoveStiffness),
    )
    val squish by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
    )

    val p = progress.value
    val pc = p.coerceIn(0f, 1f)
    // Unclamped: the opening bounce carries the corner (and size) a little
    // past the circle and back. The shader clamps radii to a stadium.
    val restCorner = lerp(fabSize.corner, GlassFabMenuDefaults.CloseButtonCorner, p)
    val pressedCorner = PressShape.corner(lerp(fabSize.containerSize, GlassFabMenuDefaults.CloseButtonSize, pc))
    val corner = lerp(restCorner, pressedCorner, squish)
    val tint = lerp(colors.fabContainerColor, colors.closeContainerColor, pc).copy(alpha = tintAlpha)
    val contentColor = lerp(colors.fabContentColor, colors.closeContentColor, pc)
    val label = tr("Compose", "Написать")
    val stateLabel = if (expanded) tr("Expanded", "Развёрнуто") else tr("Collapsed", "Свёрнуто")

    Box(
        modifier = Modifier
            .layout { measurable, constraints ->
                val slot = fabSize.containerSize.roundToPx()
                val size = lerp(fabSize.containerSize.toPx(), GlassFabMenuDefaults.CloseButtonSize.toPx(), progress.value)
                    .coerceAtLeast(0f)
                // Taller when pressed, shorter when the bottom item's press
                // squishes it; wider toward the leading edge when pressed.
                // Its bottom and trailing edges stay put.
                val delta = heightDelta()
                val w = size * PressShape.scale(press.value)
                // Rounds edges, not sizes, so the fixed bottom and trailing
                // edges never wobble a pixel as the other two move.
                val top = round(-delta).toInt()
                val bottom = round(size).toInt()
                val left = round(slot - w).toInt()
                val placeable = measurable.measure(
                    Constraints.fixed(slot - left, (bottom - top).coerceAtLeast(0)),
                )
                layout(slot, slot) {
                    // Anchored top-end.
                    placeable.placeRelative(x = left, y = top)
                }
            }
            .glass(
                corners = GlassCorners(corner),
                tint = tint,
                group = group,
                appearance = appearance,
            )
            .semantics {
                contentDescription = label
                stateDescription = stateLabel
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Box(
                Modifier.layout { measurable, _ ->
                    val s = lerp(fabSize.iconSize, GlassFabMenuDefaults.CloseIconSize, progress.value.coerceIn(0f, 1f))
                        .roundToPx()
                    val placeable = measurable.measure(Constraints.fixed(s, s))
                    layout(s, s) { placeable.place(0, 0) }
                },
            ) {
                icon { progress.value }
            }
        }
    }
}
