package com.telegramyou.app.ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.telegramyou.app.i18n.tr
import com.telegramyou.app.telegram.model.ReactionSenders
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReactionSendersSheet(
    emoji: String,
    onDismiss: () -> Unit,
    loadPage: suspend (String) -> ReactionSenders
) {
    var names by remember { mutableStateOf(emptyList<String>()) }
    var nextOffset by remember { mutableStateOf<String?>("") }
    var loading by remember { mutableStateOf(false) }
    val visited = remember { mutableSetOf<String>() }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    suspend fun fetch() {
        val offset = nextOffset ?: return
        if (loading) return
        loading = true
        failed = false
        try {
            val page = loadPage(offset)
            names = names + page.names
            visited.add(offset)
            nextOffset = page.nextOffset.takeIf { it.isNotBlank() && it !in visited }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        } finally {
            loading = false
        }
    }

    LaunchedEffect(Unit) { fetch() }
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReactionGlyph(emoji, size = 24.dp)
            Text(tr("Who reacted", "Кто поставил реакцию"), style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp).padding(horizontal = 24.dp)) {
            items(names) { name ->
                Text(name, Modifier.fillMaxWidth().padding(vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
            }
            item {
                when {
                    loading -> CircularProgressIndicator(Modifier.padding(12.dp))
                    failed -> TextButton(onClick = { scope.launch { fetch() } }) {
                        Text(tr("Couldn't load reactions. Retry", "Не удалось загрузить реакции. Повторить"))
                    }
                    nextOffset != null -> {
                        LaunchedEffect(nextOffset) { scope.launch { fetch() } }
                        TextButton(onClick = { scope.launch { fetch() } }) {
                            Text(tr("Load more", "Показать ещё"))
                        }
                    }
                    names.isEmpty() -> Text(
                        tr("No reaction authors available", "Данные об авторах реакций недоступны"),
                        Modifier.padding(vertical = 12.dp)
                    )
                }
            }
        }
    }
}
