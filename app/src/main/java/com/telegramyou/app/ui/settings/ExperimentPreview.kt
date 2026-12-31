package com.telegramyou.app.ui.settings

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.telegramyou.app.telegram.messages.NewsPosition
import com.telegramyou.app.telegram.messages.NewsPost
import com.telegramyou.app.ui.news.NewsPostContent
import androidx.compose.ui.unit.dp
import com.telegramyou.app.i18n.tr
import com.telegramyou.app.ui.home.feedSlots
import com.telegramyou.app.ui.icons.Symbols
import com.telegramyou.app.ui.motion.LocalReduceMotion

internal enum class Experiment { Feed, News, Notes, Library, Members }

/** Local examples only. Opening a preview never changes a switch or reads account data. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ExperimentPreview(kind: Experiment) {
    var page by remember(kind) { mutableIntStateOf(-1) }
    val title = when (kind) {
        Experiment.Feed -> tr("Chat feed", "Лента чатов")
        Experiment.News -> "Telegram News"
        Experiment.Notes -> tr("Notes", "Заметки")
        Experiment.Library -> tr("Music library", "Музыкальная библиотека")
        Experiment.Members -> tr("Group members", "Участники группы")
    }
    val description = tr("Preview $title", "Предпросмотр «$title»")
    TextButton(onClick = { page = 0 }, modifier = Modifier.semantics { contentDescription = description }) {
        Icon(Symbols.Visibility, null, Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(tr("Preview", "Предпросмотр"))
    }
    if (page < 0) return
    AlertDialog(
        onDismissRequest = { page = -1 },
        title = { Text(title) },
        text = {
            if (LocalReduceMotion.current) Sample(kind, page)
            else Crossfade(page, animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "experimentPreview") { Sample(kind, it) }
        },
        confirmButton = {
            TextButton(onClick = { page = (page + 1) % 3 }) {
                Text(tr("Next example", "Другой пример"))
            }
        },
        dismissButton = { TextButton(onClick = { page = -1 }) { Text(tr("Close", "Закрыть")) } }
    )
}

@Composable
private fun Sample(kind: Experiment, page: Int) {
    val colors = MaterialTheme.colorScheme
    val names = listOf(tr("Lina", "Лина"), tr("Max", "Макс"), tr("Mira", "Мира"))
    val texts = listOf(tr("Coffee at six?", "Кофе в шесть?"), tr("See you!", "До встречи!"), tr("On my way", "Уже иду"))
    when (kind) {
        Experiment.Feed -> BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
            val slots = feedSlots(page, 3)
            val span = maxWidth
            val top = span * ((1f - slots.maxOf { it.y + it.height }) / 2f)
            slots.forEachIndexed { index, slot ->
                val diameter = span * slot.size
                Box(Modifier.offset(span * slot.x, top + span * slot.y).size(diameter, span * slot.height)
                    .clip(slot.shape).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(names[index].take(1), style = MaterialTheme.typography.headlineSmall,
                            color = colors.onSecondaryContainer)
                        Text(if (diameter > 140.dp) texts[index] else names[index],
                            Modifier.fillMaxWidth(.84f).background(colors.surfaceContainerHigh, CircleShape)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            color = colors.onSurface, style = MaterialTheme.typography.labelMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Experiment.News -> NewsPostContent(
            NewsPost(
                position = NewsPosition(page + 1L, 1L, 0L),
                channel = listOf(tr("City guide", "Афиша"), tr("Design", "Дизайн"), tr("Parks", "Парки"))[page],
                text = listOf(tr("Jazz in the park this Friday", "В пятницу в парке играют джаз"),
                    tr("New posters at the gallery", "В галерее открылась выставка плакатов"),
                    tr("The riverside path is open again", "Дорожку вдоль реки снова открыли"))[page]
            ),
            date = tr("Today", "Сегодня"),
            modifier = Modifier.fillMaxWidth()
        )
        Experiment.Notes -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(2) { i ->
                Text(texts[(i + page) % 3], Modifier.weight(1f).background(colors.surfaceContainerHighest,
                    MaterialTheme.shapes.medium).padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        Experiment.Library -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Symbols.LibraryMusic, null, Modifier.size(48.dp), tint = colors.primary)
            Column {
                Text(listOf(tr("Albums", "Альбомы"), tr("Artists", "Исполнители"), tr("Playlists", "Плейлисты"))[page],
                    style = MaterialTheme.typography.labelLarge)
                Text(listOf("Blue Hour", names[1], tr("On the road", "В дороге"))[page],
                    style = MaterialTheme.typography.titleMedium)
            }
        }
        Experiment.Members -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                repeat(page + 1) { i ->
                    Box(Modifier.size(40.dp).background(colors.surfaceContainerHigh, CircleShape).padding(2.dp)
                        .background(colors.primaryContainer, CircleShape), contentAlignment = Alignment.Center) {
                        Text(names[i].take(1), color = colors.onPrimaryContainer)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(tr("Design Circle", "Дизайн-клуб"), style = MaterialTheme.typography.titleMedium)
        }
    }
}
