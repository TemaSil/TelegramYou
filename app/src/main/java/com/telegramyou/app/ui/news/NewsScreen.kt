package com.telegramyou.app.ui.news

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.telegramyou.app.i18n.tr
import com.telegramyou.app.telegram.messages.NewsAccess
import com.telegramyou.app.telegram.messages.NewsPosition
import com.telegramyou.app.telegram.messages.NewsPost
import com.telegramyou.app.ui.components.AvatarBubble
import com.telegramyou.app.ui.icons.Symbols
import java.io.File
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NewsScreen(
    model: NewsViewModel,
    onBack: () -> Unit,
    onOpen: (NewsPosition) -> Unit,
    playerBar: @Composable () -> Unit
) {
    val state by model.state.collectAsStateWithLifecycle()
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val dateFormat = remember(locale, java.util.TimeZone.getDefault().id) {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
    }
    val host = remember { SnackbarHostState() }
    LaunchedEffect(state.readError) {
        if (state.readError) {
            host.showSnackbar(tr("Reading position wasn’t saved", "Не удалось сохранить позицию чтения"))
            model.dismissReadError()
        }
    }
    Scaffold(
        snackbarHost = { SnackbarHost(host) },
        bottomBar = playerBar,
        topBar = {
            TopAppBar(
                title = { Text("Telegram News", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Symbols.ArrowBack, tr("Back", "Назад")) }
                },
                actions = {
                    if (state.access == NewsAccess.Available) {
                        IconButton(enabled = !state.loading, onClick = { model.load(resume = true) }) {
                            Icon(Symbols.History, tr("Resume reading", "Продолжить чтение"))
                        }
                        TextButton(enabled = !state.loading, onClick = { model.load() }) {
                            Text(tr("Latest", "Свежие"))
                        }
                    }
                }
            )
        }
    ) { padding ->
        key(state.generation) {
            val list = rememberLazyListState()
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(bottom = 32.dp)) {
                items(state.posts, key = { "${it.position.chatId}/${it.position.messageId}" }) { post ->
                    NewsRow(post, dateFormat) {
                        if (!com.telegramyou.app.settings.GhostMode.hideReading) model.opened(post.position)
                        onOpen(post.position)
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when {
                            state.loading -> LoadingIndicator()
                            state.failed -> {
                                Text(tr("Couldn’t load the news", "Не удалось загрузить новости"))
                                FilledTonalButton(onClick = model::retryPage) { Text(tr("Retry", "Повторить")) }
                            }
                            state.posts.isEmpty() -> {
                                Text(when (state.access) {
                                    NewsAccess.PremiumRequired -> tr("Telegram requires Premium for news on this account.",
                                        "Для новостей на этом аккаунте нужен Telegram Premium.")
                                    NewsAccess.Unavailable -> tr("News isn’t available for this account yet.",
                                        "Новости пока недоступны для этого аккаунта.")
                                    else -> tr("No posts yet. New posts from your channels will appear here.",
                                        "Пока нет публикаций. Здесь появятся новости ваших каналов.")
                                })
                                FilledTonalButton(onClick = { model.load() }) { Text(tr("Refresh", "Обновить")) }
                            }
                            !state.exhausted -> {
                                LaunchedEffect(state.posts.size) { model.load(more = true) }
                                TextButton(onClick = { model.load(more = true) }) { Text(tr("Older posts", "Ранее")) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NewsRow(post: NewsPost, dateFormat: DateFormat, onOpen: () -> Unit) {
    val date = remember(post.position.date, dateFormat) {
        dateFormat.format(Date(post.position.date * 1000))
    }
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarBubble(title = post.channel, seed = post.position.chatId, photoPath = post.avatar, size = 44.dp)
            Column(Modifier.weight(1f)) {
                Text(post.channel, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
                Text(date, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        post.photo?.let {
            AsyncImage(model = File(it), contentDescription = null, contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(MaterialTheme.shapes.large))
        }
        if (post.text.isNotBlank()) Text(post.text, maxLines = 8, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge)
    }
}
