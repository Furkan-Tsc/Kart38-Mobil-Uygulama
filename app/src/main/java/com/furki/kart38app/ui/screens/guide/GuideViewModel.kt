package com.furki.kart38app.ui.screens.guide

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.furki.kart38app.data.repository.Kart38Repository
import com.furki.kart38app.domain.model.FaqItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GuideUiState(
    val isLoading: Boolean = false,
    val items: List<FaqItem> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String = "Tümü",
    val errorMessage: String? = null,
) {
    val filteredItems: List<FaqItem>
        get() {
            val q = searchQuery.trim()
            return items.filter { item ->
                val catMatch = selectedCategory == "Tümü" || item.category == selectedCategory
                val queryMatch = q.isEmpty() ||
                    item.question.contains(q, ignoreCase = true) ||
                    item.answer.contains(q, ignoreCase = true)
                catMatch && queryMatch
            }
        }
}

class GuideViewModel(
    private val repository: Kart38Repository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(GuideUiState())
    val uiState: StateFlow<GuideUiState> = _uiState.asStateFlow()

    init {
        loadGuides(forceRefresh = false)
    }

    fun loadGuides(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching { repository.getGuides(forceRefresh = forceRefresh) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            items = res.data,
                            errorMessage = res.errorMessage,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Rehber bilgileri alınamadı.",
                        )
                    }
                }
        }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
    }
}
