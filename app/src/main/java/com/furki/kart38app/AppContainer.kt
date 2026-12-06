package com.furki.kart38app

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.furki.kart38app.data.local.CacheStore
import com.furki.kart38app.data.local.CryptoPreferences
import com.furki.kart38app.data.location.DeviceLocationProvider
import com.furki.kart38app.data.network.Kart38CookieJar
import com.furki.kart38app.data.network.Kart38RemoteDataSource
import com.furki.kart38app.data.repository.Kart38Repository
import com.furki.kart38app.domain.model.AppThemeMode
import com.furki.kart38app.ui.screens.auth.AuthViewModel
import com.furki.kart38app.ui.screens.cards.CardsViewModel
import com.furki.kart38app.ui.screens.form.DynamicFormViewModel
import com.furki.kart38app.ui.screens.guide.GuideViewModel
import com.furki.kart38app.ui.screens.history.CardHistoryViewModel
import com.furki.kart38app.ui.screens.points.ServicePointsViewModel
import com.furki.kart38app.ui.screens.tariffs.TariffsViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val cryptoPrefs = CryptoPreferences(appContext)
    private val cacheStore = CacheStore(appContext)
    private val cookieJar = Kart38CookieJar(cryptoPrefs)
    private val remote = Kart38RemoteDataSource(cookieJar)
    private val locationProvider = DeviceLocationProvider(appContext)

    val repository = Kart38Repository(
        cryptoPrefs = cryptoPrefs,
        cacheStore = cacheStore,
        cookieJar = cookieJar,
        remote = remote,
    )

    private val _themeMode = MutableStateFlow(repository.getThemeMode())
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    fun cycleThemeMode() {
        val entries = AppThemeMode.entries
        val next = entries[(entries.indexOf(_themeMode.value) + 1) % entries.size]
        repository.setThemeMode(next)
        _themeMode.value = next
    }

    val viewModelFactory = object : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return when {
                modelClass.isAssignableFrom(AuthViewModel::class.java) -> AuthViewModel(repository) as T
                modelClass.isAssignableFrom(CardsViewModel::class.java) -> CardsViewModel(repository) as T
                modelClass.isAssignableFrom(TariffsViewModel::class.java) -> TariffsViewModel(repository) as T
                modelClass.isAssignableFrom(ServicePointsViewModel::class.java) ->
                    ServicePointsViewModel(repository, locationProvider) as T
                modelClass.isAssignableFrom(GuideViewModel::class.java) -> GuideViewModel(repository) as T
                modelClass.isAssignableFrom(DynamicFormViewModel::class.java) -> DynamicFormViewModel(repository) as T
                modelClass.isAssignableFrom(CardHistoryViewModel::class.java) -> CardHistoryViewModel(repository) as T
                else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
