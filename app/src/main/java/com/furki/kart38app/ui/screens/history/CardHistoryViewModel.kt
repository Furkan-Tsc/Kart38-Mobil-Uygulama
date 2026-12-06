package com.furki.kart38app.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.furki.kart38app.data.network.SessionExpiredException
import com.furki.kart38app.data.repository.Kart38Repository
import com.furki.kart38app.domain.model.CardTransaction
import com.furki.kart38app.domain.model.DynamicFormPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CardHistoryUiState(
    val isLoading: Boolean = false,
    val isSubmittingFilter: Boolean = false,
    val isLoadingCaptcha: Boolean = false,
    val transactions: List<CardTransaction> = emptyList(),
    val filterForm: DynamicFormPage? = null,
    val filterValues: Map<String, String> = emptyMap(),
    val captchaCode: String = "",
    val captchaBytes: ByteArray = ByteArray(0),
    val infoMessage: String? = null,
    val errorMessage: String? = null,
    val sessionExpired: Boolean = false,
)

class CardHistoryViewModel(
    private val repository: Kart38Repository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CardHistoryUiState())
    val uiState: StateFlow<CardHistoryUiState> = _uiState.asStateFlow()

    fun load(url: String, preselectedCardNo: String = "") {
        viewModelScope.launch {
            _uiState.update { CardHistoryUiState(isLoading = true) }
            runCatching { repository.fetchCardHistory(url, preselectedCardNo) }
                .onSuccess { (page, captchaBytes) ->
                    val initialValues = buildInitialFilterValues(page.filterForm, preselectedCardNo)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            transactions = page.transactions,
                            filterForm = page.filterForm,
                            filterValues = initialValues,
                            captchaBytes = captchaBytes,
                            infoMessage = page.infoMessage,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            sessionExpired = err is SessionExpiredException,
                            errorMessage = err.message ?: "Kart hareketleri alınamadı.",
                        )
                    }
                }
        }
    }

    fun updateFilterValue(name: String, value: String) {
        _uiState.update { state ->
            state.copy(filterValues = state.filterValues + (name to value), errorMessage = null)
        }
    }

    fun updateCaptcha(code: String) {
        _uiState.update { it.copy(captchaCode = code, errorMessage = null) }
    }

    fun refreshCaptcha() {
        val form = _uiState.value.filterForm ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCaptcha = true) }
            runCatching { repository.refreshCaptcha(form.captchaUrl) }
                .onSuccess { bytes ->
                    _uiState.update {
                        it.copy(isLoadingCaptcha = false, captchaBytes = bytes, captchaCode = "")
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(isLoadingCaptcha = false, errorMessage = err.message) }
                }
        }
    }

    fun submitFilter() {
        val state = _uiState.value
        val form = state.filterForm ?: return
        if (form.hasImageCaptcha && state.captchaCode.length < 4) {
            _uiState.update { it.copy(errorMessage = "Lütfen 4 haneli güvenlik kodunu girin.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingFilter = true, errorMessage = null) }
            runCatching {
                repository.submitCardHistoryFilter(form, state.filterValues, state.captchaCode.trim())
            }.onSuccess { (page, captchaBytes) ->
                val nextValues = page.filterForm?.let { f ->
                    f.visibleFields.associate { it.name to (state.filterValues[it.name] ?: it.value) }
                } ?: state.filterValues
                _uiState.update {
                    it.copy(
                        isSubmittingFilter = false,
                        transactions = page.transactions,
                        filterForm = page.filterForm ?: it.filterForm,
                        filterValues = nextValues,
                        captchaBytes = captchaBytes,
                        captchaCode = "",
                        infoMessage = page.infoMessage,
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmittingFilter = false,
                        sessionExpired = err is SessionExpiredException,
                        errorMessage = err.message ?: "Filtre sorgulanamadı.",
                    )
                }
            }
        }
    }

    private fun buildInitialFilterValues(
        form: DynamicFormPage?,
        preselectedCardNo: String,
    ): Map<String, String> {
        if (form == null) return emptyMap()
        return form.visibleFields.associate { field ->
            val value = if (preselectedCardNo.isNotEmpty() &&
                (field.name.contains("kart", true) || field.name.contains("card", true))
            ) {
                val matchingOption = field.options.firstOrNull {
                    it.first.contains(preselectedCardNo) || it.second.contains(preselectedCardNo)
                }?.first
                matchingOption ?: if (field.options.isEmpty()) preselectedCardNo else field.value
            } else {
                field.value
            }
            field.name to value
        }
    }
}
