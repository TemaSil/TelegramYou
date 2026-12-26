package com.telegramyou.app.ui.glass

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.telegramyou.app.ui.chat.LocalChatStyle

@Composable
internal fun GlassActionScaffold(
    containerColor: Color = MaterialTheme.colorScheme.background,
    topBar: @Composable () -> Unit,
    snackbarHost: @Composable () -> Unit,
    floatingActionButton: @Composable () -> Unit,
    content: @Composable (PaddingValues) -> Unit,
) {
    ChatGlassLayer(LocalChatStyle.current.materialGlass) {
        Scaffold(
            containerColor = containerColor,
            topBar = topBar,
            snackbarHost = snackbarHost,
            floatingActionButton = floatingActionButton,
            content = content
        )
    }
}

@Composable
internal fun GlassExtendedFab(
    onClick: () -> Unit,
    modifier: Modifier,
    icon: @Composable () -> Unit,
    text: @Composable () -> Unit,
) {
    val glass = LocalChatGlass.current
    val fill = FloatingActionButtonDefaults.containerColor
    ExtendedFloatingActionButton(
        onClick = onClick,
        modifier = modifier.then(glass?.surface(16.dp, fill) ?: Modifier),
        icon = icon,
        text = text,
        containerColor = if (glass == null) fill else Color.Transparent,
        contentColor = contentColorFor(fill),
        elevation = if (glass == null) FloatingActionButtonDefaults.elevation()
        else FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp)
    )
}
