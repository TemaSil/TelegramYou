package com.telegramyou.app.ui.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.telegramyou.app.telegram.model.ButtonAction
import com.telegramyou.app.telegram.model.InlineButton
import com.telegramyou.app.telegram.model.RichBlock
import com.telegramyou.app.telegram.model.RichFile
import com.telegramyou.app.ui.icons.Symbols

@Composable
internal fun RichMessageCard(
    blocks: List<RichBlock>,
    enabled: Boolean,
    press: (InlineButton) -> Unit,
    open: (RichFile) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { block ->
            if (block.text.isNotBlank()) {
                Text(block.text, style = if (block.heading) MaterialTheme.typography.titleLarge else LocalTextStyle.current)
            }
            if (block.rows.isNotEmpty()) {
                Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.horizontalScroll(rememberScrollState())) {
                        block.rows.forEachIndexed { index, cells ->
                            Row {
                                cells.forEach { cell ->
                                    Text(cell, modifier = Modifier.width(124.dp).padding(10.dp),
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                            if (index != block.rows.lastIndex) HorizontalDivider()
                        }
                    }
                }
            }
            block.file?.let { file ->
                FilledTonalButton(enabled = enabled, onClick = { open(file) }) {
                    Icon(if (file.path == null) Symbols.Download else Symbols.OpenInNew, null)
                    Spacer(Modifier.width(8.dp))
                    Text(file.name)
                }
            }
            if (block.buttons.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    block.buttons.forEach { button ->
                        FilledTonalButton(enabled = enabled && button.action != ButtonAction.Unsupported,
                            onClick = { press(button) }) { Text(button.text) }
                    }
                }
            }
        }
    }
}
