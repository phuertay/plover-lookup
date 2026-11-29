package com.phuertay.ploverlookup

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs

private enum class LookupPage {
    Search,
    Dictionaries,
}

@Composable
fun LookupApp(viewModel: LookupViewModel) {
    val ready by viewModel.ready.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    var page by remember { mutableStateOf(LookupPage.Search) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) viewModel.importUri(uri)
    }
    BackHandler(enabled = page == LookupPage.Dictionaries) {
        page = LookupPage.Search
    }
    Scaffold { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
            ) {
                ImportBanner(importState, onDismiss = viewModel::dismissImportMessage)
                if (!ready) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        StenoWarmup()
                    }
                } else when (page) {
                    LookupPage.Search -> LookupScreen(
                        viewModel = viewModel,
                        onOpenDictionaries = { page = LookupPage.Dictionaries },
                        modifier = Modifier.weight(1f),
                    )
                    LookupPage.Dictionaries -> DictionariesScreen(
                        viewModel = viewModel,
                        onBack = { page = LookupPage.Search },
                        modifier = Modifier.weight(1f),
                        onImport = {
                            launcher.launch(
                                arrayOf(
                                    "application/zip",
                                    "application/x-zip-compressed",
                                    "application/json",
                                    "text/plain",
                                    "application/octet-stream",
                                ),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportBanner(state: ImportUi, onDismiss: () -> Unit) {
    when (state) {
        ImportUi.Idle -> Unit
        is ImportUi.Running -> {
            Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("Importing ${state.name}… ${formatCount(state.entries)} entries")
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
        is ImportUi.Finished -> {
            LaunchedEffect(state.name, state.entries) {
                delay(2_000)
                onDismiss()
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Imported ${formatCount(state.entries)} entries into ${state.name}.")
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
        is ImportUi.Failed -> {
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(state.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
        }
    }
}

private const val STENO_KEYS = "#STKPWHRAO*EUFRPBLGTSDZ"

@Composable
private fun StenoWarmup(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "steno")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = STENO_KEYS.length.toFloat(),
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "phase",
    )
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        STENO_KEYS.forEachIndexed { index, key ->
            val distance = abs(index - phase)
            val wrapped = minOf(distance, STENO_KEYS.length - distance)
            Text(
                key.toString(),
                color = if (wrapped < 2.5f) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                },
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

@Composable
private fun LookupScreen(
    viewModel: LookupViewModel,
    onOpenDictionaries: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    val dictionaries by viewModel.dictionaries.collectAsStateWithLifecycle()
    val showDictionaryName by viewModel.showDictionaryName.collectAsStateWithLifecycle()
    val warming by viewModel.warming.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Plover lookup", style = MaterialTheme.typography.headlineSmall)
            TextButton(onClick = onOpenDictionaries) { Text("Dictionaries") }
        }
        SearchField(query, viewModel::setQuery)
        if (query.isBlank()) {
            Text(
                "Type an outline or a translation.",
                modifier = Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (warming) {
                StenoWarmup(Modifier.padding(top = 28.dp).align(Alignment.CenterHorizontally))
            }
            return
        }
        val anyEnabled = dictionaries.any { it.enabled }
        if (!anyEnabled) {
            Text(
                "Turn a dictionary on to search.",
                modifier = Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.bodyLarge,
            )
            return
        }
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp)) {
            if (results.strokeHits.isNotEmpty()) {
                item { SectionTitle("Stroke lookup") }
                itemsIndexed(
                    results.strokeHits,
                    key = { index, hit -> "stroke:$index:${hit.dictionaryName}:${hit.outline}" },
                ) { _, hit ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        StrokeLine(
                            outline = hit.outline,
                            dictionaryName = hit.dictionaryName,
                            showDictionaryName = showDictionaryName,
                            outlineStyle = MaterialTheme.typography.titleMedium,
                        )
                        Text(hit.translation, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            val lines = translationLines(results.translations)
            if (lines.isNotEmpty()) {
                item { SectionTitle("Translations") }
                items(
                    lines,
                    key = { block -> "text:${block.translation}" },
                ) { block ->
                    TranslationBlock(block, showDictionaryName)
                }
            }
            if (results.strokeHits.isEmpty() && results.translations.isEmpty()) {
                item {
                    if (searching || warming) {
                        StenoWarmup(Modifier.padding(top = 24.dp))
                    } else {
                        Text(
                            "No matches.",
                            modifier = Modifier.padding(top = 16.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
            if (results.truncated) {
                item {
                    Text(
                        "Showing the first matches. Type more to narrow them.",
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onQuery: (String) -> Unit) {
    var field by remember {
        mutableStateOf(TextFieldValue(query, selection = TextRange(query.length)))
    }
    val keyboard = LocalSoftwareKeyboardController.current
    OutlinedTextField(
        value = field,
        onValueChange = { updated ->
            field = updated
            if (updated.text != query) onQuery(updated.text)
        },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        placeholder = { Text("Enter definition or stroke to lookup") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                field = selectQueryForReplacement(field)
                keyboard?.show()
            },
        ),
    )
}

/** Select the searched word so the next one typed replaces it. */
internal fun selectQueryForReplacement(value: TextFieldValue): TextFieldValue {
    return value.copy(
        selection = TextRange(0, value.text.length),
        composition = null,
    )
}

@Composable
private fun StrokeLine(
    outline: String,
    dictionaryName: String,
    showDictionaryName: Boolean,
    outlineStyle: TextStyle,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            compactOutline(outline),
            modifier = Modifier.weight(1f),
            fontFamily = FontFamily.Monospace,
            style = outlineStyle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showDictionaryName) {
            Text(
                dictionaryName,
                modifier = Modifier
                    .padding(start = 12.dp)
                    .widthIn(max = 220.dp),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        title,
        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun TranslationBlock(lines: TranslationLines, showDictionaryName: Boolean) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(lines.translation, style = MaterialTheme.typography.titleMedium)
        lines.outlines.forEach { stroke ->
            StrokeLine(
                outline = stroke.outline,
                dictionaryName = stroke.dictionaryName,
                showDictionaryName = showDictionaryName,
                outlineStyle = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}

internal fun formatCount(value: Int): String {
    return NumberFormat.getIntegerInstance(Locale.US).format(value)
}
