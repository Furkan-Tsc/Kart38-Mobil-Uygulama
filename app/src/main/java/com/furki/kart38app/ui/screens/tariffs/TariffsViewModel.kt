package com.furki.kart38app.ui.screens.tariffs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.furki.kart38app.data.repository.Kart38Repository
import com.furki.kart38app.domain.model.TariffData
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TariffsUiState(
    val isLoading: Boolean = false,
    val data: TariffData? = null,
    val selectedFilter: String = "Tümü",
    val selectedCalculatorPeriod: String = "Normal",
    val calculatorBalanceInput: String = "150",
    val isFromCache: Boolean = false,
    val errorMessage: String? = null,
)

class TariffsViewModel(
    private val repository: Kart38Repository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TariffsUiState(data = repository.loadCachedTariffs()),
    )
    val uiState: StateFlow<TariffsUiState> = _uiState.asStateFlow()

    init {
        loadTariffs(forceRefresh = true)
    }

    fun loadTariffs(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = it.data == null, errorMessage = null) }
            runCatching { repository.getTariffs(forceRefresh = forceRefresh) }
                .onSuccess { res ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            data = res.data,
                            isFromCache = res.isFromCache,
                            errorMessage = res.errorMessage,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Tarife bilgileri alınamadı.",
                        )
                    }
                }
        }
    }

    fun selectFilter(filter: String) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun selectCalculatorPeriod(period: String) {
        _uiState.update { it.copy(selectedCalculatorPeriod = period) }
    }

    fun updateCalculatorBalance(value: String) {
        val cleaned = value.filter { it.isDigit() || it == '.' || it == ',' }.take(8)
        _uiState.update { it.copy(calculatorBalanceInput = cleaned) }
    }
}
