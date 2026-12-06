package com.furki.kart38app.ui.screens.form

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.furki.kart38app.data.network.SessionExpiredException
import com.furki.kart38app.data.repository.Kart38Repository
import com.furki.kart38app.domain.model.DynamicFormPage
import com.furki.kart38app.domain.model.DynamicFormSubmitResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DynamicFormUiState(
    val isLoading: Boolean = false,
    val isSubmitting: Boolean = false,
    val isLoadingCaptcha: Boolean = false,
    val page: DynamicFormPage? = null,
    val fieldValues: Map<String, String> = emptyMap(),
    val captchaCode: String = "",
    val captchaBytes: ByteArray = ByteArray(0),
    val successMessage: String? = null,
    val externalUrl: String? = null,
    val externalMessage: String? = null,
    val errorMessage: String? = null,
    val sessionExpired: Boolean = false,
)

class DynamicFormViewModel(
    private val repository: Kart38Repository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(DynamicFormUiState())
    val uiState: StateFlow<DynamicFormUiState> = _uiState.asStateFlow()

    fun load(url: String) {
        viewModelScope.launch {
            _uiState.update {
                DynamicFormUiState(isLoading = true)
            }
            runCatching { repository.fetchDynamicForm(url) }
                .onSuccess { (page, captchaBytes) ->
                    val initialValues = page.visibleFields.associate { it.name to it.value }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            page = page,
                            fieldValues = initialValues,
                            captchaBytes = captchaBytes,
                            captchaCode = "",
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            sessionExpired = err is SessionExpiredException,
                            errorMessage = err.message ?: "Sayfa yüklenemedi.",
                        )
                    }
                }
        }
    }

    fun updateField(name: String, value: String) {
        _uiState.update { state ->
            state.copy(
                fieldValues = state.fieldValues + (name to value),
                errorMessage = null,
            )
        }
    }

    fun updateCaptcha(code: String) {
        _uiState.update { it.copy(captchaCode = code, errorMessage = null) }
    }

    fun refreshCaptcha() {
        val page = _uiState.value.page ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingCaptcha = true) }
            runCatching { repository.refreshCaptcha(page.captchaUrl) }
                .onSuccess { bytes ->
                    _uiState.update {
                        it.copy(isLoadingCaptcha = false, captchaBytes = bytes, captchaCode = "")
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(isLoadingCaptcha = false, errorMessage = err.message)
                    }
                }
        }
    }

    fun submit() {
        val state = _uiState.value
        val page = state.page ?: return

        val missingRequired = page.visibleFields.firstOrNull { field ->
            field.required && state.fieldValues[field.name].isNullOrBlank()
        }
        if (missingRequired != null) {
            _uiState.update {
                it.copy(errorMessage = "Lütfen '${missingRequired.label}' alanını doldurun.")
            }
            return
        }
        if (page.hasImageCaptcha && state.captchaCode.length < 4) {
            _uiState.update {
                it.copy(errorMessage = "Lütfen görseldeki 4 haneli güvenlik kodunu girin.")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmitting = true, errorMessage = null) }
            runCatching {
                repository.submitDynamicForm(page, state.fieldValues, state.captchaCode.trim())
            }.onSuccess { result ->
                when (result) {
                    is DynamicFormSubmitResult.Success -> _uiState.update {
                        it.copy(isSubmitting = false, successMessage = result.message)
                    }
                    is DynamicFormSubmitResult.NextForm -> {
                        val nextValues = result.page.visibleFields.associate { it.name to it.value }
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                page = result.page,
                                fieldValues = nextValues,
                                captchaBytes = result.captchaBytes,
                                captchaCode = "",
                            )
                        }
                    }
                    is DynamicFormSubmitResult.ExternalRedirect -> _uiState.update {
                        it.copy(
                            isSubmitting = false,
                            externalUrl = result.url,
                            externalMessage = result.message,
                        )
                    }
                    is DynamicFormSubmitResult.Error -> {
                        _uiState.update { it.copy(isSubmitting = false, errorMessage = result.message) }
                        if (page.hasImageCaptcha) {
                            refreshCaptcha()
                        }
                    }
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        sessionExpired = err is SessionExpiredException,
                        errorMessage = err.message ?: "İşlem gönderilemedi.",
                    )
                }
            }
        }
    }
}
