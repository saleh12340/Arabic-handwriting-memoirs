package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.NotebookRepository
import com.example.data.SettingsRepository
import com.example.engine.SmartSearchEngine
import com.example.engine.SmartSearchMatch
import com.example.model.AppLanguage
import com.example.model.AppSettings
import com.example.model.PaperStyle
import com.example.model.ThemeMode
import com.example.model.WritingDirection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val results: List<SmartSearchMatch> = emptyList(),
    val searchQuery: String = "",
    val isGridView: Boolean = false,
    val isLoaded: Boolean = false
)

class MainViewModel(
    private val notebookRepository: NotebookRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val isGridView = MutableStateFlow(false) // Ledger list view is default for fast scanning

    val settings: StateFlow<AppSettings> = settingsRepository.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppSettings()
        )

    val homeUiState: StateFlow<HomeUiState> = combine(
        notebookRepository.allNotebooks,
        searchQuery,
        isGridView
    ) { notebooks, query, grid ->
        val matches = SmartSearchEngine.searchNotebooks(notebooks, query)
        HomeUiState(
            results = matches,
            searchQuery = query,
            isGridView = grid,
            isLoaded = true
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = HomeUiState()
    )

    fun updateSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun toggleViewMode() {
        isGridView.value = !isGridView.value
    }

    fun createNotebook(title: String, direction: WritingDirection, onCreated: (String) -> Unit) {
        viewModelScope.launch {
            val created = notebookRepository.createNotebook(title, direction)
            onCreated(created.id)
        }
    }

    fun renameNotebook(id: String, newTitle: String) {
        viewModelScope.launch {
            notebookRepository.renameNotebook(id, newTitle)
        }
    }

    fun deleteNotebook(id: String) {
        viewModelScope.launch {
            notebookRepository.deleteNotebook(id)
        }
    }

    fun setAutoLiftDelay(delaySec: Float) {
        viewModelScope.launch { settingsRepository.setAutoLiftDelay(delaySec) }
    }

    fun setDefaultDirection(direction: WritingDirection) {
        viewModelScope.launch { settingsRepository.setDefaultDirection(direction) }
    }

    fun setPaperStyle(style: PaperStyle) {
        viewModelScope.launch { settingsRepository.setPaperStyle(style) }
    }

    fun setWordSpacing(spacingDp: Float) {
        viewModelScope.launch { settingsRepository.setWordSpacing(spacingDp) }
    }

    fun setLiftedWordScale(scale: Float) {
        viewModelScope.launch { settingsRepository.setLiftedWordScale(scale) }
    }

    fun setLineHeightScale(scale: Float) {
        viewModelScope.launch { settingsRepository.setLineHeightScale(scale) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    }

    fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsRepository.setAppLanguage(language) }
    }

    class Factory(
        private val notebookRepository: NotebookRepository,
        private val settingsRepository: SettingsRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(notebookRepository, settingsRepository) as T
        }
    }
}
