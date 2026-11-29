package com.phuertay.ploverlookup

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun DictionariesScreen(
    viewModel: LookupViewModel,
    onBack: () -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dictionaries by viewModel.dictionaries.collectAsStateWithLifecycle()
    val showDictionaryName by viewModel.showDictionaryName.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val importing = importState is ImportUi.Running
    val listState = rememberLazyListState()
    var rows by remember { mutableStateOf(dictionaries) }
    var draggingId by remember { mutableStateOf<Long?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(dictionaries) {
        if (draggingId == null) rows = dictionaries
    }
    Column(modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            Button(onClick = onImport, enabled = !importing) { Text("Import") }
        }
        Text(
            "Dictionaries",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            "Top wins. Hold a row to drag. Import JSON, a Python dict, or a zip.",
            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Dictionary name", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Show it on the same line as the stroke.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = showDictionaryName,
                onCheckedChange = viewModel::setShowDictionaryName,
            )
        }
        LazyColumn(Modifier.weight(1f), state = listState) {
            itemsIndexed(rows, key = { _, dictionary -> dictionary.id }) { _, dictionary ->
                val dragging = dictionary.id == draggingId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragDy else 0f }
                        .pointerInput(dictionary.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    draggingId = dictionary.id
                                    dragDy = 0f
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragDy += amount.y
                                    val from = rows.indexOfFirst { it.id == dictionary.id }
                                    if (from < 0) return@detectDragGesturesAfterLongPress
                                    val size = listState.layoutInfo.visibleItemsInfo
                                        .firstOrNull { it.index == from }
                                        ?.size
                                        ?: return@detectDragGesturesAfterLongPress
                                    val shift = (dragDy / size).toInt()
                                    val to = (from + shift).coerceIn(0, rows.lastIndex)
                                    if (to != from) {
                                        rows = rows.toMutableList().apply {
                                            add(to, removeAt(from))
                                        }
                                        dragDy -= (to - from) * size
                                    }
                                },
                                onDragEnd = {
                                    draggingId = null
                                    dragDy = 0f
                                    viewModel.reorder(rows.map { it.id })
                                },
                                onDragCancel = {
                                    draggingId = null
                                    dragDy = 0f
                                    rows = dictionaries
                                },
                            )
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(dictionary.name, style = MaterialTheme.typography.titleMedium)
                        val kind = when {
                            dictionary.engineKind != null -> "Python"
                            dictionary.builtIn -> "Built in · ${formatCount(dictionary.entryCount)} entries"
                            else -> "${formatCount(dictionary.entryCount)} entries"
                        }
                        Text(
                            kind,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (!dictionary.builtIn) {
                        TextButton(onClick = { viewModel.deleteImported(dictionary.id) }) {
                            Text("Remove")
                        }
                    }
                    Switch(
                        checked = dictionary.enabled,
                        onCheckedChange = { viewModel.setEnabled(dictionary.id, it) },
                    )
                }
            }
        }
        Text(
            "Copyright 2026 Pedro Huerta. CC BY-NC-SA 4.0.",
            modifier = Modifier.padding(vertical = 12.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
