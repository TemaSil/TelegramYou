package com.telegramyou.app.ui.glass

import android.graphics.RuntimeShader
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.LayoutAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.floor

/**
 * One glass shape as the shader sees it: a rounded rect in scope pixels, with
 * its corners resolved to physical (left/right) corners.
 * `tint`'s alpha is the tint's strength (0 = clear glass), its rgb the color
 * mixed into the refracted backdrop.
 */
internal data class GlassBounds(
    val center: Offset,
    val halfSize: Size,
    val cornerRadii: GlassCornerRadii,
    val tint: Color = Color.Transparent,
    val mergeRadius: Float = 0f,
)

internal data class GlassScopeElement(
    val scope: GlassScopeImpl,
    val appearance: GlassAppearance,
    val topBlurHeight: Dp,
) : ModifierNodeElement<GlassScopeNode>() {
    override fun create() = GlassScopeNode(scope, appearance, topBlurHeight)

    override fun update(node: GlassScopeNode) = node.update(scope, appearance, topBlurHeight)
}

/**
 * The [GlassScope]'s root. Draws, in order:
 * 1. the scope's content, captured as the backdrop (glass elements draw
 *    nothing in place, so they aren't in it);
 * 2. per batch (a [GlassGroup], or a lone element): the batch's glass, then
 *    each member's content layer on top.
 */
internal class GlassScopeNode(
    private var scope: GlassScopeImpl,
    private var appearance: GlassAppearance,
    private var topBlurHeight: Dp,
) : Modifier.Node(),
    DrawModifierNode,
    LayoutAwareModifierNode,
    CompositionLocalConsumerModifierNode {

    private var coordinates: LayoutCoordinates? = null
    private var backdrop: GlassBackdrop? = null
    private var topBlurSurface: GlassBackdrop.Surface? = null
    private var topBlur: GlassTopBlur? = null
    private val renderers = mutableMapOf<Any, GlassBatchRenderer>()

    override fun onAttach() {
        scope.root = this
    }

    override fun onDetach() {
        if (scope.root === this) scope.root = null
        coordinates = null
        renderers.values.forEach { it.release() }
        renderers.clear()
        topBlurSurface?.release()
        topBlurSurface = null
        topBlur = null
        backdrop?.release()
        backdrop = null
    }

    fun update(scope: GlassScopeImpl, appearance: GlassAppearance, topBlurHeight: Dp) {
        if (scope !== this.scope) {
            if (this.scope.root === this) this.scope.root = null
            this.scope = scope
            scope.root = this
        }
        this.appearance = appearance
        this.topBlurHeight = topBlurHeight
        invalidateDraw()
    }

    override fun onPlaced(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
    }

    suspend fun menuSnapshot(): androidx.compose.ui.graphics.ImageBitmap? = backdrop?.snapshot()

    fun screenOrigin(): Offset? =
        coordinates?.takeIf { it.isAttached }?.positionOnScreen()?.takeIf { it.isSpecified }

    override fun ContentDrawScope.draw() {
        val backdrop = backdrop
            ?: createGlassBackdrop(currentValueOf(LocalGraphicsContext)).also { backdrop = it }
        with(backdrop) { drawScopeContent() }

        val blurHeight = topBlurHeight.roundToPx().coerceIn(0, size.height.toInt())
        if (blurHeight > 0 && size.width >= 1f) {
            val surface = topBlurSurface ?: backdrop.createSurface().also { topBlurSurface = it }
            val blur = topBlur ?: GlassTopBlur().also { topBlur = it }
            with(surface) {
                // Capture a little below the fade so the last blurred pixels can sample real content.
                val radius = 22.dp.toPx()
                val height = (blurHeight + ceil(radius).toInt()).coerceAtMost(size.height.toInt())
                val width = size.width.toInt()
                draw(
                    IntRect(0, 0, width, height),
                    blur.effect(width.toFloat(), height.toFloat(), blurHeight.toFloat(), radius)
                )
            }
        }

        val root = coordinates?.takeIf { it.isAttached } ?: return
        val batches = batchElements(root)
        val scopeBounds = IntRect(0, 0, ceil(size.width).toInt(), ceil(size.height).toInt())

        for (batch in batches) {
            val renderer = renderers.getOrPut(batch.key) { GlassBatchRenderer(backdrop.createSurface()) }
            // A group's members share one shader, so its first member's
            // appearance stands for the whole batch.
            val batchAppearance = batch.members.first().node.appearance ?: appearance
            with(renderer) { draw(batch, batchAppearance, scopeBounds) }
            for (member in batch.members) {
                val content = member.node.contentLayer ?: continue
                // The content shrinks and fades with any [glassShrink] above it.
                content.alpha = member.shrink.coerceIn(0f, 1f)
                translate(member.topLeft.x, member.topLeft.y) {
                    scale(member.shrink, pivot = Offset.Zero) { drawLayer(content) }
                }
            }
        }

        // Release renderers for groups (or lone elements) that went away.
        val live = batches.mapTo(HashSet()) { it.key }
        renderers.entries.removeAll { (key, renderer) ->
            (key !in live).also { stale -> if (stale) renderer.release() }
        }
    }

    /**
     * Splits the scope's elements into batches in registration order: each
     * group is one batch of up to [MAX_GLASS_SHAPES] members (overflow draws
     * alone), and each ungrouped element is a batch of its own.
     */
    private fun DrawScope.batchElements(root: LayoutCoordinates): List<GlassBatch> {
        val grouped = LinkedHashMap<Any, MutableList<GlassMember>>()
        for (node in scope.elements) {
            val member = node.memberIn(root, this) ?: continue
            grouped.getOrPut(node.group ?: node) { mutableListOf() } += member
        }
        return buildList {
            for ((key, members) in grouped) {
                val mergeRadius = (key as? GlassGroup)?.mergeRadius ?: 0.dp
                add(GlassBatch(key, mergeRadius, members.take(MAX_GLASS_SHAPES)))
                members.drop(MAX_GLASS_SHAPES).forEach { add(GlassBatch(it.node, 0.dp, listOf(it))) }
            }
        }
    }
}

private class GlassMember(
    val node: GlassElementNode,
    /** Where the content draws, after any [glassShrink]. */
    val topLeft: Offset,
    /** How much [glassShrink]s above the element scale its content. */
    val shrink: Float,
    val bounds: GlassBounds,
)

private class GlassBatch(
    val key: Any,
    val mergeRadius: Dp,
    val members: List<GlassMember>,
)

private fun GlassElementNode.memberIn(root: LayoutCoordinates, density: Density): GlassMember? {
    val coords = coordinates?.takeIf { it.isAttached } ?: return null
    val topLeft = root.localPositionOf(coords, Offset.Zero)
    val width = coords.size.width.toFloat()
    val height = coords.size.height.toFloat()
    val center = topLeft + Offset(width / 2f, height / 2f)
    val shrink = glassShrink(root, center)
    // Shrunk all the way away: skip the shader pass entirely.
    if (shrink.scale <= 0f) return null
    val glassScale = scale * shrink.scale
    val radii = corners.resolve(currentValueOf(LocalLayoutDirection)) { with(density) { it.toPx() } }
    return GlassMember(
        node = this,
        topLeft = shrink.apply(topLeft),
        shrink = shrink.scale,
        bounds = GlassBounds(
            center = shrink.apply(center),
            halfSize = Size(width / 2f * glassScale, height / 2f * glassScale),
            cornerRadii = radii * glassScale,
            tint = tint,
            mergeRadius = with(density) { mergeRadius.toPx() },
        ),
    )
}

/**
 * Draws one batch's glass. Owns the batch's shader (uniforms are per batch)
 * and backdrop surface. The surface only covers the batch's shapes, grown by
 * how far the shader can reach, instead of the whole scope.
 */
private class GlassBatchRenderer(private val surface: GlassBackdrop.Surface) {
    private val shader = RuntimeShader(GlassShaderSource)

    fun DrawScope.draw(batch: GlassBatch, appearance: GlassAppearance, scopeBounds: IntRect) {
        // The group's radius is every member's floor.
        val groupMergePx = batch.mergeRadius.toPx()
        val shapes = batch.members.map { it.bounds.copy(mergeRadius = maxOf(it.bounds.mergeRadius, groupMergePx)) }
        val blurRadiusPx = appearance.blurRadius.toPx()
        val reach = glassSampleReach(appearance, shapes.maxOf { it.mergeRadius }, blurRadiusPx)
        val bounds = shapes
            .map { Rect(it.center - Offset(it.halfSize.width, it.halfSize.height), it.halfSize * 2f) }
            .reduce(Rect::union)
            .inflate(reach)
            .roundOut()
            .intersect(scopeBounds)
        if (bounds.isEmpty) return

        shader.setGlassAppearanceUniforms(this, appearance)
        shader.setGlassGeometryUniforms(shapes, Offset(bounds.left.toFloat(), bounds.top.toFloat()))
        with(surface) { draw(bounds, glassRenderEffect(shader, blurRadiusPx)) }
    }

    fun release() = surface.release()
}

private fun Rect.union(other: Rect) = Rect(
    left = minOf(left, other.left),
    top = minOf(top, other.top),
    right = maxOf(right, other.right),
    bottom = maxOf(bottom, other.bottom),
)

private fun Rect.roundOut() = IntRect(
    left = floor(left).toInt(),
    top = floor(top).toInt(),
    right = ceil(right).toInt(),
    bottom = ceil(bottom).toInt(),
)
