package com.furki.kart38app.data.repository

import com.furki.kart38app.data.local.CacheStore
import com.furki.kart38app.data.local.CryptoPreferences
import com.furki.kart38app.data.network.Kart38CookieJar
import com.furki.kart38app.data.network.Kart38RemoteDataSource
import com.furki.kart38app.data.network.SessionExpiredException
import com.furki.kart38app.domain.model.AppThemeMode
import com.furki.kart38app.domain.model.AuthFormSession
import com.furki.kart38app.domain.model.AuthResult
import com.furki.kart38app.domain.model.CardHistoryPage
import com.furki.kart38app.domain.model.CardTariffType
import com.furki.kart38app.domain.model.DynamicFormPage
import com.furki.kart38app.domain.model.DynamicFormSubmitResult
import com.furki.kart38app.domain.model.FaqItem
import com.furki.kart38app.domain.model.KartModel
import com.furki.kart38app.domain.model.ServicePoint
import com.furki.kart38app.domain.model.TariffData

data class SavedCredentials(
    val email: String,
    val password: String,
    val rememberMe: Boolean,
)

data class CachedResult<T>(
    val data: T,
    val isFromCache: Boolean,
    val errorMessage: String? = null,
)

class Kart38Repository(
    private val cryptoPrefs: CryptoPreferences,
    private val cacheStore: CacheStore,
    private val cookieJar: Kart38CookieJar,
    private val remote: Kart38RemoteDataSource,
) {
    fun getSavedCredentials(): SavedCredentials {
        val remember = cryptoPrefs.getBoolean(CryptoPreferences.KEY_REMEMBER, false)
        return if (remember) {
            SavedCredentials(
                email = cryptoPrefs.getString(CryptoPreferences.KEY_EMAIL).orEmpty(),
                password = cryptoPrefs.getString(CryptoPreferences.KEY_PASSWORD).orEmpty(),
                rememberMe = true,
            )
        } else {
            SavedCredentials(
                email = cryptoPrefs.getString(CryptoPreferences.KEY_EMAIL).orEmpty(),
                password = "",
                rememberMe = false,
            )
        }
    }

    fun saveCredentials(email: String, password: String, rememberMe: Boolean) {
        if (rememberMe) {
            cryptoPrefs.putString(CryptoPreferences.KEY_EMAIL, email)
            cryptoPrefs.putString(CryptoPreferences.KEY_PASSWORD, password)
            cryptoPrefs.putBoolean(CryptoPreferences.KEY_REMEMBER, true)
        } else {
            cryptoPrefs.putString(CryptoPreferences.KEY_EMAIL, email)
            cryptoPrefs.remove(CryptoPreferences.KEY_PASSWORD)
            cryptoPrefs.putBoolean(CryptoPreferences.KEY_REMEMBER, false)
        }
    }

    fun hasActiveSession(): Boolean =
        cryptoPrefs.getBoolean(CryptoPreferences.KEY_IS_LOGGED_IN, false) &&
            cookieJar.hasSessionCookies()

    fun markSessionExpired() {
        cryptoPrefs.putBoolean(CryptoPreferences.KEY_IS_LOGGED_IN, false)
        cookieJar.clearAll()
    }

    fun getCurrentEmail(): String = cryptoPrefs.getString(CryptoPreferences.KEY_EMAIL).orEmpty()

    fun getCardTariffOverrides(): Map<String, CardTariffType> = cacheStore.loadCardTariffOverrides()

    fun setCardTariffOverride(cardNo: String, type: CardTariffType) {
        val next = cacheStore.loadCardTariffOverrides().toMutableMap()
        next[cardNo] = type
        cacheStore.saveCardTariffOverrides(next)
    }

    fun getThemeMode(): AppThemeMode = cacheStore.loadThemeMode()

    fun setThemeMode(mode: AppThemeMode) {
        cacheStore.saveThemeMode(mode)
    }

    fun loadCachedTariffs(): TariffData? = cacheStore.loadTariffs()

    suspend fun fetchLoginFormAndCaptcha(): Pair<AuthFormSession, ByteArray> =
        remote.fetchLoginFormAndCaptcha()

    suspend fun fetchRegisterFormAndCaptcha(): Pair<AuthFormSession, ByteArray> =
        remote.fetchRegisterFormAndCaptcha()

    suspend fun fetchResetFormAndCaptcha(): Pair<AuthFormSession, ByteArray> =
        remote.fetchResetFormAndCaptcha()

    suspend fun refreshCaptcha(captchaPath: String = "/captcha/image"): ByteArray =
        remote.refreshCaptcha(captchaPath)

    suspend fun login(
        verificationToken: String,
        email: String,
        password: String,
        captchaCode: String,
        rememberMe: Boolean,
    ): AuthResult {
        val result = remote.login(verificationToken, email, password, captchaCode)
        if (result is AuthResult.Success) {
            cryptoPrefs.putBoolean(CryptoPreferences.KEY_IS_LOGGED_IN, true)
            saveCredentials(email, password, rememberMe)
        }
        return result
    }

    suspend fun register(
        verificationToken: String,
        firstName: String,
        lastName: String,
        tcNo: String,
        email: String,
        gsm: String,
        password: String,
        captchaCode: String,
    ): AuthResult = remote.register(
        verificationToken = verificationToken,
        firstName = firstName,
        lastName = lastName,
        tcNo = tcNo,
        email = email,
        gsm = gsm,
        password = password,
        captchaCode = captchaCode,
    )

    suspend fun requestPasswordReset(
        verificationToken: String,
        gsm: String,
        captchaCode: String,
    ): AuthResult = remote.requestPasswordReset(verificationToken, gsm, captchaCode)

    suspend fun getCards(forceRefresh: Boolean = true): CachedResult<List<KartModel>> {
        val cached = cacheStore.loadCards()
        if (!forceRefresh && cached != null) {
            return CachedResult(cached, isFromCache = true)
        }
        return runCatching {
            val fresh = remote.fetchCards()
            cacheStore.saveCards(fresh)
            CachedResult(fresh, isFromCache = false)
        }.getOrElse { err ->
            if (err is SessionExpiredException) {
                markSessionExpired()
                throw err
            }
            if (cached != null) {
                CachedResult(cached, isFromCache = true, errorMessage = err.message)
            } else {
                throw err
            }
        }
    }

    suspend fun getTariffs(forceRefresh: Boolean = false): CachedResult<TariffData> {
        val cached = cacheStore.loadTariffs()
        if (!forceRefresh && cached != null && cached.rows.isNotEmpty()) {
            return CachedResult(cached, isFromCache = true)
        }
        return runCatching {
            val fresh = remote.fetchTariffs()
            if (fresh.rows.isNotEmpty()) {
                cacheStore.saveTariffs(fresh)
            }
            CachedResult(fresh, isFromCache = false)
        }.getOrElse { err ->
            if (cached != null) {
                CachedResult(cached, isFromCache = true, errorMessage = err.message)
            } else {
                throw err
            }
        }
    }

    suspend fun getServicePoints(forceRefresh: Boolean = false): CachedResult<List<ServicePoint>> {
        val cached = cacheStore.loadServicePoints()
        if (!forceRefresh && !cached.isNullOrEmpty()) {
            return CachedResult(cached, isFromCache = true)
        }
        return runCatching {
            val fresh = remote.fetchServicePoints()
            if (fresh.isNotEmpty()) {
                cacheStore.saveServicePoints(fresh)
            }
            CachedResult(fresh, isFromCache = false)
        }.getOrElse { err ->
            if (!cached.isNullOrEmpty()) {
                CachedResult(cached, isFromCache = true, errorMessage = err.message)
            } else {
                throw err
            }
        }
    }

    suspend fun getNearbyStops(lat: Double, lng: Double): CachedResult<List<ServicePoint>> {
        val cached = cacheStore.loadNearbyStops()
        return runCatching {
            val fresh = remote.fetchNearbyTransitStops(lat, lng)
            if (fresh.isNotEmpty()) {
                cacheStore.saveNearbyStops(fresh)
            }
            CachedResult(fresh, isFromCache = false)
        }.getOrElse { err ->
            if (!cached.isNullOrEmpty()) {
                CachedResult(cached, isFromCache = true, errorMessage = err.message)
            } else {
                CachedResult(emptyList(), isFromCache = false, errorMessage = err.message)
            }
        }
    }

    suspend fun getGuides(forceRefresh: Boolean = false): CachedResult<List<FaqItem>> {
        val cached = cacheStore.loadFaq()
        if (!forceRefresh && !cached.isNullOrEmpty()) {
            return CachedResult(cached, isFromCache = true)
        }
        return runCatching {
            val fresh = remote.fetchGuides()
            if (fresh.isNotEmpty()) {
                cacheStore.saveFaq(fresh)
            }
            CachedResult(fresh, isFromCache = false)
        }.getOrElse { err ->
            if (!cached.isNullOrEmpty()) {
                CachedResult(cached, isFromCache = true, errorMessage = err.message)
            } else {
                throw err
            }
        }
    }

    suspend fun fetchDynamicForm(url: String): Pair<DynamicFormPage, ByteArray> {
        return try {
            remote.fetchDynamicForm(url)
        } catch (e: SessionExpiredException) {
            markSessionExpired()
            throw e
        }
    }

    suspend fun submitDynamicForm(
        page: DynamicFormPage,
        fieldValues: Map<String, String>,
        captchaCode: String,
    ): DynamicFormSubmitResult {
        return try {
            remote.submitDynamicForm(page, fieldValues, captchaCode)
        } catch (e: SessionExpiredException) {
            markSessionExpired()
            throw e
        }
    }

    suspend fun fetchCardHistory(
        url: String = "https://kart38.com/kart-hareketleri",
        cardNo: String = "",
    ): Pair<CardHistoryPage, ByteArray> {
        return try {
            remote.fetchCardHistory(url, cardNo)
        } catch (e: SessionExpiredException) {
            markSessionExpired()
            throw e
        }
    }

    suspend fun submitCardHistoryFilter(
        form: DynamicFormPage,
        fieldValues: Map<String, String>,
        captchaCode: String,
    ): Pair<CardHistoryPage, ByteArray> {
        return try {
            remote.submitCardHistoryFilter(form, fieldValues, captchaCode)
        } catch (e: SessionExpiredException) {
            markSessionExpired()
            throw e
        }
    }

    fun logout() {
        cryptoPrefs.putBoolean(CryptoPreferences.KEY_IS_LOGGED_IN, false)
        cookieJar.clearAll()
        cacheStore.clearCards()
    }
}
