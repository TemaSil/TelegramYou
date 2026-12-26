package com.telegramyou.app.ui.music

import com.telegramyou.app.i18n.tr
import com.telegramyou.app.ui.glass.LocalChatGlass
import com.telegramyou.app.ui.glass.surface
import androidx.compose.ui.graphics.Color

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.telegramyou.app.music.VoiceNow
import com.telegramyou.app.ui.icons.Symbols

/**
 * A voice message playing, over whichever screen is open — the chat it came
 * from may be closed by now. The mini player's shape, in the tertiary
 * colour so that a voice and a song are not mistaken for each other when
 * both are there: who is talking and how many more are coming, the speed,
 * pause, and stop.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VoiceBar(
    state: VoiceNow,
    onToggle: () -> Unit,
    onSpeed: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = state.messageId != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        val who = state.senderName.ifBlank { tr("Voice message", "Голосовое сообщение") }
        val glass = LocalChatGlass.current
        val tint = MaterialTheme.colorScheme.tertiaryContainer
        Surface(
            color = if (glass == null) tint else Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            shape = RoundedCornerShape(20.dp),
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp)
                .then(glass?.surface(20.dp, tint) ?: Modifier)
                .clip(RoundedCornerShape(20.dp))
                .semantics { contentDescription = tr("Voice message from $who", "Голосовое от $who") }
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Icon(Symbols.Mic, contentDescription = null, modifier = Modifier.size(24.dp))
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 12.dp)
                    ) {
                        Text(who, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (state.following > 0) tr("Voice message · ${state.following} more", "Голосовое · ещё ${state.following}") else tr("Voice message", "Голосовое сообщение"),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    val speed = speedText(state.speed)
                    // A pill as tall as the play button beside it, the figure
                    // centred in it and in figures of one width: a bare text
                    // button sat low and shifted as 1× became 1.5×.
                    FilledTonalButton(
                        onClick = onSpeed,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(width = 52.dp, height = 40.dp)
                            .semantics { contentDescription = tr("Voice speed $speed", "Скорость голосового $speed") }
                    ) {
                        Text(
                            speed,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            textAlign = TextAlign.Center
                        )
                    }
                    FilledIconButton(onClick = onToggle, modifier = Modifier.size(40.dp)) {
                        Icon(
                            if (state.isPlaying) Symbols.PauseFilled else Symbols.PlayArrowFilled,
                            contentDescription = if (state.isPlaying) tr("Pause the voice bar", "Пауза") else tr("Resume the voice bar", "Продолжить")
                        )
                    }
                    IconButton(onClick = onStop) { Icon(Symbols.Close, contentDescription = tr("Stop voice message", "Остановить голосовое")) }
                }
                // The mini player's line, flush with the bottom edge.
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.tertiary,
                    trackColor = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.12f),
                    strokeCap = StrokeCap.Butt,
                    gapSize = 0.dp,
                    drawStopIndicator = {}
                )
            }
        }
    }
}

private fun speedText(speed: Float): String =
    (if (speed == speed.toInt().toFloat()) speed.toInt().toString() else speed.toString()) + "×"
