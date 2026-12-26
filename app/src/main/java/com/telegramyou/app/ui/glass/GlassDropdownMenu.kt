package com.telegramyou.app.ui.glass

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val LocalMenuGlass = staticCompositionLocalOf<GlassScopeImpl?> { null }

@Composable
internal fun MenuGlassHost(enabled: Boolean, content: @Composable () -> Unit) {
    if (enabled && Build.VERSION.SDK_INT >= MATERIAL_GLASS_MIN_SDK) {
        GlassScope(Modifier.fillMaxSize()) {
            CompositionLocalProvider(LocalMenuGlass provides (this as GlassScopeImpl), content = content)
        }
    } else {
        content()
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

    val blurPx = with(LocalDensity.current) { 16.dp.toPx() }
    val blur = remember(blurPx) {
        lazy { RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP) }
    }
    var menuOrigin by remember(root) { mutableStateOf(Offset.Unspecified) }
    var surface by remember(root) { mutableStateOf<GlassBackdrop.Surface?>(null) }
    val shape = MaterialTheme.shapes.large
    val fill = MaterialTheme.colorScheme.surfaceContainer
    val edge = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = shape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        modifier = Modifier
            .onGloballyPositioned {
                if (surface == null) surface = root.createMenuSurface()
                menuOrigin = it.positionOnScreen()
            }
            .clip(shape)
            .border(1.dp, edge, shape)
            .drawWithContent {
                val origin = root.screenOrigin()
                val backdrop = surface
                if (origin != null && menuOrigin.isSpecified && backdrop != null) {
                    val offset = menuOrigin - origin
                    val left = offset.x.roundToInt()
                    val top = offset.y.roundToInt()
                    val inset = (blurPx * 2).roundToInt()
                    translate(-left.toFloat(), -top.toFloat()) {
                        with(backdrop) {
                            draw(
                                IntRect(
                                    left - inset,
                                    top - inset,
                                    left + size.width.roundToInt() + inset,
                                    top + size.height.roundToInt() + inset
                                ),
                                blur.value
                            )
                        }
                    }
                    drawRect(fill.copy(alpha = 0.74f))
                } else {
                    drawRect(fill)
                }
                drawContent()
            },
    ) {
        DisposableEffect(root) {
            onDispose {
                surface?.release()
                surface = null
            }
        }
        content()
    }
}
