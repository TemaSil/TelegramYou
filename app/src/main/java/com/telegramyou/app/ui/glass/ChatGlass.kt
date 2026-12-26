package com.telegramyou.app.ui.glass

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp

internal const val MATERIAL_GLASS_MIN_SDK = 34

internal val LocalChatGlass = staticCompositionLocalOf<GlassScope?> { null }

@Composable
internal fun ChatGlassLayer(enabled: Boolean, content: @Composable () -> Unit) {
    if (enabled && Build.VERSION.SDK_INT >= MATERIAL_GLASS_MIN_SDK) {
        SupportedChatGlassLayer(content)
    } else {
        content()
    }
}

@RequiresApi(MATERIAL_GLASS_MIN_SDK)
@Composable
private fun SupportedChatGlassLayer(content: @Composable () -> Unit) {
    GlassScope(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalChatGlass provides this, content = content)
    }
}

internal fun GlassScope.surface(radius: Dp, tint: Color): Modifier =
    Modifier.glass(cornerRadius = radius, tint = tint.copy(alpha = 0.78f))
