package com.telegramyou.app.ui.glass

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import com.telegramyou.app.ui.motion.LocalReduceMotion
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val LocalMenuGlass = staticCompositionLocalOf<GlassScopeImpl?> { null }

@Composable
internal fun MenuGlassHost(enabled: Boolean, content: @Composable () -> Unit) {
    val active = enabled && Build.VERSION.SDK_INT >= MATERIAL_GLASS_MIN_SDK
    val scope = remember { GlassScopeImpl() }
    val appearance = remember { GlassAppearance() }
    val capture = if (active) Modifier.then(GlassScopeElement(scope, appearance, 0.dp)) else Modifier
    // Keep the content at the same composition position across opt-in changes.
    Box(Modifier.fillMaxSize().then(capture)) {
        CompositionLocalProvider(LocalMenuGlass provides scope.takeIf { active }, content = content)
    }
}

@Composable
internal fun GlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // DropdownMenu is in its own popup window. Align the recorded scene to its
    // screen coordinates so the frosted menu samples the content it covers.
    val root = (LocalChatGlass.current as? GlassScopeImpl)?.root ?: LocalMenuGlass.current?.root
    if (root == null) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, content = content)
        return
    }

    val lens = remember(root) { lazy { RuntimeShader(GlassShaderSource) } }
    val reveal by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (LocalReduceMotion.current) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "menuGlass"
    )
    var menuOrigin by remember(root) { mutableStateOf(Offset.Unspecified) }
    var snapshot by remember(root) { mutableStateOf<ImageBitmap?>(null) }
    var surface by remember(root) { mutableStateOf<GlassBackdrop.Surface?>(null) }
    LaunchedEffect(root, expanded) {
        if (expanded) {
            withFrameNanos {}
            snapshot = root.menuSnapshot()
        }
    }
    val corner = 24.dp
    val shape = RoundedCornerShape(corner)
    val fill = MaterialTheme.colorScheme.surfaceContainer
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = shape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        modifier = Modifier
            .onGloballyPositioned { menuOrigin = it.positionOnScreen() }
            .clip(shape)
            .drawWithContent {
                val origin = root.screenOrigin()
                val backdrop = surface
                if (origin != null && menuOrigin.isSpecified && backdrop != null) {
                    val offset = menuOrigin - origin
                    val left = offset.x.roundToInt()
                    val top = offset.y.roundToInt()
                    val progress = reveal.coerceIn(0f, 1f)
                    val appearance = GlassAppearance(
                        bevelWidth = 12.dp,
                        extrusion = 4.dp,
                        strength = 38f * progress,
                        aberration = 7f * progress,
                        blurRadius = 9.dp
                    )
                    val blurPx = appearance.blurRadius.toPx()
                    val inset = (glassSampleReach(appearance, 0f, blurPx) + 2f).roundToInt()
                    val bounds = IntRect(
                        left - inset,
                        top - inset,
                        left + size.width.roundToInt() + inset,
                        top + size.height.roundToInt() + inset
                    )
                    val radiusPx = corner.toPx()
                    val halfSize = Size(size.width / 2f, size.height / 2f)
                    val shader = lens.value
                    shader.setGlassAppearanceUniforms(this, appearance)
                    shader.setGlassGeometryUniforms(
                        listOf(
                            GlassBounds(
                                center = Offset(left + halfSize.width, top + halfSize.height),
                                halfSize = halfSize,
                                cornerRadii = GlassCornerRadii(radiusPx, radiusPx, radiusPx, radiusPx),
                                tint = fill.copy(alpha = 0.72f),
                            )
                        ),
                        Offset(bounds.left.toFloat(), bounds.top.toFloat())
                    )
                    translate(-left.toFloat(), -top.toFloat()) {
                        with(backdrop) { draw(bounds, glassRenderEffect(shader, blurPx)) }
                    }
                } else {
                    drawRect(fill)
                }
                drawContent()
            },
    ) {
        val popupGraphics = LocalGraphicsContext.current
        val captured = snapshot
        DisposableEffect(popupGraphics, captured) {
            val owned = captured?.let { bitmap ->
                createGlassSurface(popupGraphics) { drawImage(bitmap) }
            }
            surface = owned
            onDispose {
                owned?.release()
                if (surface === owned) surface = null
                if (snapshot === captured) snapshot = null
            }
        }
        content()
    }
}
