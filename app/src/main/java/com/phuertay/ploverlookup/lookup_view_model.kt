package com.phuertay.ploverlookup

import android.app.Application
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PREFERENCES = "lookup"
private const val SHOW_DICTIONARY_NAME = "show_dictionary_name"

sealed interface ImportUi {
    data object Idle : ImportUi
    data class Running(val name: String, val entries: Int) : ImportUi
    data class Finished(val name: String, val entries: Int) : ImportUi
    data class Failed(val message: String) : ImportUi
}

@OptIn(FlowPreview::class)
class LookupViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as PloverLookupApp
    private val repository = app.repository
    private val contentResolver = application.contentResolver
    private val preferences = application.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query

    private val _results = MutableStateFlow(LookupResults.empty)
    val results: StateFlow<LookupResults> = _results

    private val _dictionaries = MutableStateFlow<List<Dictionary>>(emptyList())
    val dictionaries: StateFlow<List<Dictionary>> = _dictionaries

    private val _import = MutableStateFlow<ImportUi>(ImportUi.Idle)
    val importState: StateFlow<ImportUi> = _import

    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready

    private val _warming = MutableStateFlow(false)
    val warming: StateFlow<Boolean> = _warming

    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching

    private val _showDictionaryName = MutableStateFlow(
        preferences.getBoolean(SHOW_DICTIONARY_NAME, false),
    )
    val showDictionaryName: StateFlow<Boolean> = _showDictionaryName

    init {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                repository.ensureLapwing()
                _dictionaries.value = repository.dictionaries()
            }
            _ready.value = true
            if (_dictionaries.value.any { it.enabled && it.engineKind != null }) {
                _warming.value = true
                launch(Dispatchers.IO) {
                    try {
                        repository.warmEngines()
                    } finally {
                        _warming.value = false
                    }
                }
            }
            _query.debounce(120).collect { text ->
                if (text.isBlank()) {
                    _searching.value = false
                    _results.value = LookupResults.empty
                    return@collect
                }
                _searching.value = true
                try {
                    _results.value = withContext(Dispatchers.IO) { repository.search(text) }
                } finally {
                    _searching.value = false
                }
            }
        }
    }

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setShowDictionaryName(show: Boolean) {
        _showDictionaryName.value = show
        preferences.edit().putBoolean(SHOW_DICTIONARY_NAME, show).apply()
    }

    fun setEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setEnabled(id, enabled)
            _dictionaries.value = repository.dictionaries()
            _results.value = repository.search(_query.value)
        }
    }

    fun deleteImported(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteImported(id)
            _dictionaries.value = repository.dictionaries()
            _results.value = repository.search(_query.value)
        }
    }

    fun reorder(ids: List<Long>) {
        if (ids == _dictionaries.value.map { it.id }) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorder(ids)
            _dictionaries.value = repository.dictionaries()
            _results.value = repository.search(_query.value)
        }
    }

    fun dismissImportMessage() {
        if (_import.value is ImportUi.Running) return
        _import.value = ImportUi.Idle
    }

    fun importUri(uri: Uri) {
        if (_import.value is ImportUi.Running) return
        _import.value = ImportUi.Running("Dictionary", 0)
        viewModelScope.launch {
            val name = withContext(Dispatchers.IO) { displayName(uri) }
            _import.value = ImportUi.Running(name, 0)
            try {
                val count = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.use { input ->
                        repository.importFile(name, input, builtIn = false) { entries ->
                            _import.value = ImportUi.Running(name, entries)
                        }
                    } ?: throw IllegalStateException("Could not open that file")
                }
                _import.value = ImportUi.Finished(name, count)
                withContext(Dispatchers.IO) {
                    _dictionaries.value = repository.dictionaries()
                    _results.value = repository.search(_query.value)
                }
            } catch (error: Exception) {
                val message = error.message?.takeIf { it.isNotBlank() } ?: "Import failed"
                _import.value = ImportUi.Failed(message)
            }
        }
    }

    private fun displayName(uri: Uri): String {
        val cursor = contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )
        cursor?.use {
            if (it.moveToFirst()) {
                val index = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    val raw = it.getString(index)
                    if (!raw.isNullOrBlank()) return raw
                }
            }
        }
        return "Dictionary"
    }
}
