package com.telegramyou.app.ui.chat

import com.telegramyou.app.ui.glass.LocalChatGlass
import com.telegramyou.app.ui.glass.playerSurface
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

@Composable
internal fun PlayerControlButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = LocalChatGlass.current
    FilledIconButton(
        onClick = onClick,
        // Even over white video the control remains dark enough for a white icon.
        modifier = modifier.size(48.dp).then(glass?.playerSurface(100.dp, Color.Black, .56f) ?: Modifier),
        shape = CircleShape,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = if (glass == null) Color.Black.copy(alpha = 0.4f) else Color.Transparent,
            contentColor = Color.White
        )
    ) { Icon(icon, description) }
}
