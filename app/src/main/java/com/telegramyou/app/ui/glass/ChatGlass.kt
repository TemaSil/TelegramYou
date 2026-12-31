package com.telegramyou.app.ui.glass

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal const val MATERIAL_GLASS_MIN_SDK = 34

internal val LocalChatGlass = staticCompositionLocalOf<GlassScope?> { null }

@Composable
internal fun ChatGlassLayer(enabled: Boolean, topBlurHeight: Dp = 0.dp, content: @Composable () -> Unit) {
    if (enabled && Build.VERSION.SDK_INT >= MATERIAL_GLASS_MIN_SDK) {
        SupportedChatGlassLayer(topBlurHeight, content)
    } else {
        content()
    }
}

@RequiresApi(MATERIAL_GLASS_MIN_SDK)
@Composable
private fun SupportedChatGlassLayer(topBlurHeight: Dp, content: @Composable () -> Unit) {
    GlassScope(Modifier.fillMaxSize(), topBlurHeight = topBlurHeight) {
        CompositionLocalProvider(LocalChatGlass provides this, content = content)
    }
}

internal fun Modifier.surface(scope: GlassScope?, radius: Dp, tint: Color): Modifier =
    if (scope == null) this else surface(scope, GlassCorners(radius), tint)

internal fun Modifier.surface(scope: GlassScope?, corners: GlassCorners, tint: Color): Modifier =
    if (scope == null) this else with(scope) { this@surface.glass(corners, tint = tint.copy(alpha = 0.78f)) }

internal fun Modifier.shadedMediaSurface(scope: GlassScope?, radius: Dp): Modifier =
    if (scope == null) this else with(scope) {
        this@shadedMediaSurface.glass(cornerRadius = radius)
            .background(Color.Black.copy(alpha = 0.12f), RoundedCornerShape(radius))
    }

internal fun Modifier.playerSurface(
    scope: GlassScope?,
    radius: Dp,
    tint: Color,
    tintStrength: Float = 0.48f
): Modifier = if (scope == null) this else with(scope) {
    this@playerSurface.glass(cornerRadius = radius, tint = tint.copy(alpha = tintStrength))
}
