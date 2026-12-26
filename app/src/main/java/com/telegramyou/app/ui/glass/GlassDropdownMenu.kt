package com.telegramyou.app.ui.glass

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.telegramyou.app.ui.chat.LocalChatStyle
import com.telegramyou.app.ui.motion.LocalReduceMotion

@Composable
internal fun GlassDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!LocalChatStyle.current.materialGlass || Build.VERSION.SDK_INT < MATERIAL_GLASS_MIN_SDK) {
        DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, content = content)
        return
    }

    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val shine by animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = if (LocalReduceMotion.current) snap() else spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "menuGlassShine"
    )
    // A DropdownMenu owns a separate Android window. Keep the treatment
    // inside that window so it never samples a layer owned by another one.
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = shape,
        containerColor = Color.Transparent,
        tonalElevation = 0.dp,
        modifier = Modifier
            .clip(shape)
            .border(1.dp, colors.onSurface.copy(alpha = 0.14f), shape)
            .drawBehind {
                drawRect(colors.surfaceContainer.copy(alpha = 0.94f))
                drawRect(
                    Brush.verticalGradient(
                        0f to colors.onSurface.copy(alpha = 0.12f * shine),
                        0.28f to Color.Transparent
                    )
                )
            },
        content = content
    )
}
