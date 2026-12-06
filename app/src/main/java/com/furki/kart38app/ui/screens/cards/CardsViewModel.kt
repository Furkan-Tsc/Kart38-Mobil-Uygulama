package com.furki.kart38app.ui.screens.cards

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.furki.kart38app.data.network.SessionExpiredException
import com.furki.kart38app.data.repository.Kart38Repository
import com.furki.kart38app.domain.model.CardTariffType
import com.furki.kart38app.domain.model.FareSet
import com.furki.kart38app.domain.model.KartModel
import com.furki.kart38app.domain.util.TransitCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CardsUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val cards: List<KartModel> = emptyList(),
    val userEmail: String = "",
    val fares: FareSet = FareSet(),
    val tariffOverrides: Map<String, CardTariffType> = emptyMap(),
    val isFromCache: Boolean = false,
    val sessionExpired: Boolean = false,
    val errorMessage: String? = null,
) {
    val totalBalance: Double
        get() = cards.sumOf { it.bakiyeValue ?: 0.0 }

    fun tariffFor(kart: KartModel): CardTariffType =
        tariffOverrides[kart.kartNo] ?: TransitCalculator.detectCardTariffType(kart.ad)
}

class CardsViewModel(
    private val repository: Kart38Repository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        CardsUiState(
            userEmail = repository.getCurrentEmail(),
            tariffOverrides = repository.getCardTariffOverrides(),
            fares = TransitCalculator.extractFareSet(repository.loadCachedTariffs()),
        ),
    )
    val uiState: StateFlow<CardsUiState> = _uiState.asStateFlow()

    fun loadCards(isPullRefresh: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = !isPullRefresh && it.cards.isEmpty(),
                    isRefreshing = isPullRefresh,
                    errorMessage = null,
                    sessionExpired = false,
                    userEmail = repository.getCurrentEmail(),
                    tariffOverrides = repository.getCardTariffOverrides(),
                )
            }

            // Fetch live tariffs from kart38.com so fare updates reflect immediately
            launch {
                runCatching { repository.getTariffs(forceRefresh = true) }
                    .onSuccess { tariffRes ->
                        val liveFares = TransitCalculator.extractFareSet(tariffRes.data, "Normal")
                        _uiState.update { it.copy(fares = liveFares) }
                    }
            }

            runCatching { repository.getCards(forceRefresh = true) }
                .onSuccess { result ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            cards = result.data,
                            isFromCache = result.isFromCache,
                            errorMessage = result.errorMessage,
                            sessionExpired = false,
                        )
                    }
                }
                .onFailure { err ->
                    val expired = err is SessionExpiredException
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            sessionExpired = expired,
                            errorMessage = err.message ?: "Kart bilgileri alınamadı.",
                        )
                    }
                }
        }
    }

    fun cycleCardTariffType(kart: KartModel): CardTariffType {
        val current = _uiState.value.tariffFor(kart)
        val entries = CardTariffType.entries
        val next = entries[(entries.indexOf(current) + 1) % entries.size]
        repository.setCardTariffOverride(kart.kartNo, next)
        _uiState.update { state ->
            state.copy(tariffOverrides = state.tariffOverrides + (kart.kartNo to next))
        }
        return next
    }

    fun logout(onLoggedOut: () -> Unit) {
        repository.logout()
        _uiState.update { CardsUiState() }
        onLoggedOut()
    }
}
