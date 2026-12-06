package com.furki.kart38app.ui.screens.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.furki.kart38app.data.repository.Kart38Repository
import com.furki.kart38app.domain.model.AuthFormSession
import com.furki.kart38app.domain.model.AuthResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LoginUiState(
    val email: String = "",
    val password: String = "",
    val rememberMe: Boolean = false,
    val captchaCode: String = "",
    val captchaBytes: ByteArray = ByteArray(0),
    val session: AuthFormSession? = null,
    val isLoadingCaptcha: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
)

data class RegisterUiState(
    val firstName: String = "",
    val lastName: String = "",
    val tcNo: String = "",
    val email: String = "",
    val gsm: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val kvkkAccepted: Boolean = false,
    val captchaCode: String = "",
    val captchaBytes: ByteArray = ByteArray(0),
    val session: AuthFormSession? = null,
    val isLoadingCaptcha: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
)

data class ForgotPasswordUiState(
    val gsm: String = "",
    val captchaCode: String = "",
    val captchaBytes: ByteArray = ByteArray(0),
    val session: AuthFormSession? = null,
    val isLoadingCaptcha: Boolean = false,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,
    val successMessage: String? = null,
)

class AuthViewModel(
    private val repository: Kart38Repository,
) : ViewModel() {

    private val _loginState = MutableStateFlow(LoginUiState())
    val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

    private val _registerState = MutableStateFlow(RegisterUiState())
    val registerState: StateFlow<RegisterUiState> = _registerState.asStateFlow()

    private val _forgotState = MutableStateFlow(ForgotPasswordUiState())
    val forgotState: StateFlow<ForgotPasswordUiState> = _forgotState.asStateFlow()

    init {
        val saved = repository.getSavedCredentials()
        _loginState.update {
            it.copy(
                email = saved.email,
                password = saved.password,
                rememberMe = saved.rememberMe,
            )
        }
        loadLoginForm()
    }

    fun loadLoginForm() {
        viewModelScope.launch {
            _loginState.update { it.copy(isLoadingCaptcha = true, errorMessage = null) }
            runCatching { repository.fetchLoginFormAndCaptcha() }
                .onSuccess { (session, bytes) ->
                    _loginState.update {
                        it.copy(
                            session = session,
                            captchaBytes = bytes,
                            captchaCode = "",
                            isLoadingCaptcha = false,
                        )
                    }
                }
                .onFailure { err ->
                    _loginState.update {
                        it.copy(
                            isLoadingCaptcha = false,
                            errorMessage = err.message ?: "Sunucuya bağlanılamadı.",
                        )
                    }
                }
        }
    }

    fun refreshLoginCaptcha() {
        viewModelScope.launch {
            val session = _loginState.value.session
            if (session == null) {
                loadLoginForm()
                return@launch
            }
            _loginState.update { it.copy(isLoadingCaptcha = true) }
            runCatching { repository.refreshCaptcha(session.captchaUrl) }
                .onSuccess { bytes ->
                    _loginState.update {
                        it.copy(captchaBytes = bytes, captchaCode = "", isLoadingCaptcha = false)
                    }
                }
                .onFailure { err ->
                    _loginState.update {
                        it.copy(isLoadingCaptcha = false, errorMessage = err.message)
                    }
                }
        }
    }

    fun updateLoginEmail(value: String) = _loginState.update { it.copy(email = value, errorMessage = null) }
    fun updateLoginPassword(value: String) = _loginState.update { it.copy(password = value, errorMessage = null) }
    fun updateRememberMe(value: Boolean) = _loginState.update { it.copy(rememberMe = value) }
    fun updateLoginCaptcha(value: String) = _loginState.update { it.copy(captchaCode = value, errorMessage = null) }

    fun submitLogin(onSuccess: () -> Unit) {
        val state = _loginState.value
        val email = state.email.trim()
        val password = state.password
        val captcha = state.captchaCode.trim()
        val token = state.session?.verificationToken.orEmpty()

        if (email.isEmpty() || password.isEmpty()) {
            _loginState.update { it.copy(errorMessage = "E-posta/GSM ve şifre alanlarını doldurun.") }
            return
        }
        if (token.isEmpty()) {
            loadLoginForm()
            _loginState.update { it.copy(errorMessage = "Oturum anahtarı yenileniyor, tekrar deneyin.") }
            return
        }
        if (state.session?.hasImageCaptcha == true && captcha.length < 4) {
            _loginState.update { it.copy(errorMessage = "Lütfen görseldeki 4 haneli güvenlik kodunu girin.") }
            return
        }

        viewModelScope.launch {
            _loginState.update { it.copy(isSubmitting = true, errorMessage = null) }
            runCatching {
                repository.login(
                    verificationToken = token,
                    email = email,
                    password = password,
                    captchaCode = captcha,
                    rememberMe = state.rememberMe,
                )
            }.onSuccess { result ->
                when (result) {
                    is AuthResult.Success -> {
                        _loginState.update { it.copy(isSubmitting = false, captchaCode = "") }
                        onSuccess()
                    }
                    is AuthResult.Error -> {
                        _loginState.update { it.copy(isSubmitting = false, errorMessage = result.message) }
                        if (result.needsCaptchaRefresh) {
                            loadLoginForm()
                        }
                    }
                }
            }.onFailure { err ->
                _loginState.update {
                    it.copy(
                        isSubmitting = false,
                        errorMessage = err.message ?: "Bağlantı hatası oluştu.",
                    )
                }
            }
        }
    }

    fun loadRegisterForm() {
        viewModelScope.launch {
            _registerState.update { it.copy(isLoadingCaptcha = true, errorMessage = null, successMessage = null) }
            runCatching { repository.fetchRegisterFormAndCaptcha() }
                .onSuccess { (session, bytes) ->
                    _registerState.update {
                        it.copy(
                            session = session,
                            captchaBytes = bytes,
                            captchaCode = "",
                            isLoadingCaptcha = false,
                        )
                    }
                }
                .onFailure { err ->
                    _registerState.update {
                        it.copy(isLoadingCaptcha = false, errorMessage = err.message ?: "Sayfa yüklenemedi.")
                    }
                }
        }
    }

    fun refreshRegisterCaptcha() {
        viewModelScope.launch {
            val session = _registerState.value.session ?: return@launch loadRegisterForm()
            _registerState.update { it.copy(isLoadingCaptcha = true) }
            runCatching { repository.refreshCaptcha(session.captchaUrl) }
                .onSuccess { bytes ->
                    _registerState.update {
                        it.copy(captchaBytes = bytes, captchaCode = "", isLoadingCaptcha = false)
                    }
                }
                .onFailure { err ->
                    _registerState.update { it.copy(isLoadingCaptcha = false, errorMessage = err.message) }
                }
        }
    }

    fun updateRegisterField(transform: (RegisterUiState) -> RegisterUiState) {
        _registerState.update { transform(it).copy(errorMessage = null, successMessage = null) }
    }

    fun submitRegister() {
        val s = _registerState.value
        val token = s.session?.verificationToken.orEmpty()
        when {
            s.firstName.isBlank() || s.lastName.isBlank() -> {
                _registerState.update { it.copy(errorMessage = "Ad ve soyad zorunludur.") }
                return
            }
            s.tcNo.length != 11 -> {
                _registerState.update { it.copy(errorMessage = "TCKN 11 haneli olmalıdır.") }
                return
            }
            !s.email.contains('@') -> {
                _registerState.update { it.copy(errorMessage = "Geçerli bir e-posta adresi girin.") }
                return
            }
            s.gsm.length != 11 -> {
                _registerState.update { it.copy(errorMessage = "GSM numarası 05xxxxxxxxx şeklinde 11 haneli olmalıdır.") }
                return
            }
            s.password.length < 6 || s.password != s.confirmPassword -> {
                _registerState.update { it.copy(errorMessage = "Şifre en az 6 karakter olmalı ve eşleşmelidir.") }
                return
            }
            !s.kvkkAccepted -> {
                _registerState.update { it.copy(errorMessage = "KVKK ve üyelik koşullarını onaylayın.") }
                return
            }
            s.captchaCode.length < 4 -> {
                _registerState.update { it.copy(errorMessage = "4 haneli güvenlik kodunu girin.") }
                return
            }
            token.isEmpty() -> {
                loadRegisterForm()
                return
            }
        }

        viewModelScope.launch {
            _registerState.update { it.copy(isSubmitting = true, errorMessage = null) }
            runCatching {
                repository.register(
                    verificationToken = token,
                    firstName = s.firstName.trim(),
                    lastName = s.lastName.trim(),
                    tcNo = s.tcNo.trim(),
                    email = s.email.trim(),
                    gsm = s.gsm.trim(),
                    password = s.password,
                    captchaCode = s.captchaCode.trim(),
                )
            }.onSuccess { result ->
                when (result) {
                    is AuthResult.Success -> _registerState.update {
                        it.copy(
                            isSubmitting = false,
                            successMessage = "Kayıt başarılı! Giriş ekranından oturum açabilirsiniz.",
                        )
                    }
                    is AuthResult.Error -> {
                        _registerState.update { it.copy(isSubmitting = false, errorMessage = result.message) }
                        loadRegisterForm()
                    }
                }
            }.onFailure { err ->
                _registerState.update {
                    it.copy(isSubmitting = false, errorMessage = err.message ?: "Kayıt hatası.")
                }
            }
        }
    }

    fun loadForgotForm() {
        viewModelScope.launch {
            _forgotState.update { it.copy(isLoadingCaptcha = true, errorMessage = null, successMessage = null) }
            runCatching { repository.fetchResetFormAndCaptcha() }
                .onSuccess { (session, bytes) ->
                    _forgotState.update {
                        it.copy(
                            session = session,
                            captchaBytes = bytes,
                            captchaCode = "",
                            isLoadingCaptcha = false,
                        )
                    }
                }
                .onFailure { err ->
                    _forgotState.update {
                        it.copy(isLoadingCaptcha = false, errorMessage = err.message ?: "Form yüklenemedi.")
                    }
                }
        }
    }

    fun refreshForgotCaptcha() {
        viewModelScope.launch {
            val session = _forgotState.value.session ?: return@launch loadForgotForm()
            _forgotState.update { it.copy(isLoadingCaptcha = true) }
            runCatching { repository.refreshCaptcha(session.captchaUrl) }
                .onSuccess { bytes ->
                    _forgotState.update {
                        it.copy(captchaBytes = bytes, captchaCode = "", isLoadingCaptcha = false)
                    }
                }
                .onFailure { err ->
                    _forgotState.update { it.copy(isLoadingCaptcha = false, errorMessage = err.message) }
                }
        }
    }

    fun updateForgotGsm(value: String) = _forgotState.update {
        it.copy(gsm = value.filter { ch -> ch.isDigit() }.take(11), errorMessage = null, successMessage = null)
    }

    fun updateForgotCaptcha(value: String) = _forgotState.update {
        it.copy(captchaCode = value, errorMessage = null, successMessage = null)
    }

    fun submitForgotPassword() {
        val s = _forgotState.value
        val token = s.session?.verificationToken.orEmpty()
        if (s.gsm.length != 11) {
            _forgotState.update { it.copy(errorMessage = "GSM numarası 05xxxxxxxxx formatında 11 haneli olmalıdır.") }
            return
        }
        if (s.captchaCode.length < 4) {
            _forgotState.update { it.copy(errorMessage = "4 haneli güvenlik kodunu girin.") }
            return
        }
        if (token.isEmpty()) {
            loadForgotForm()
            return
        }

        viewModelScope.launch {
            _forgotState.update { it.copy(isSubmitting = true, errorMessage = null) }
            runCatching {
                repository.requestPasswordReset(token, s.gsm.trim(), s.captchaCode.trim())
            }.onSuccess { result ->
                when (result) {
                    is AuthResult.Success -> _forgotState.update {
                        it.copy(
                            isSubmitting = false,
                            successMessage = "Şifre yenileme kodu SMS olarak gönderildi.",
                        )
                    }
                    is AuthResult.Error -> {
                        _forgotState.update { it.copy(isSubmitting = false, errorMessage = result.message) }
                        loadForgotForm()
                    }
                }
            }.onFailure { err ->
                _forgotState.update {
                    it.copy(isSubmitting = false, errorMessage = err.message ?: "İşlem başarısız.")
                }
            }
        }
    }
}
