package com.furki.kart38app.ui.screens.points

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.furki.kart38app.data.location.DeviceCoordinates
import com.furki.kart38app.data.location.DeviceLocationProvider
import com.furki.kart38app.data.repository.Kart38Repository
import com.furki.kart38app.domain.model.PointCategory
import com.furki.kart38app.domain.model.ServicePoint
import com.furki.kart38app.domain.util.TransitCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class PointFilter(val label: String) {
    ALL("Tümü"),
    STOPS("Duraklar"),
    KIOSK("Kiosk"),
    DEALER("Bayi"),
}

data class ServicePointWithDistance(
    val point: ServicePoint,
    val distanceKm: Double,
)

data class ServicePointsUiState(
    val isLoading: Boolean = false,
    val isLocating: Boolean = false,
    val hasLocationPermission: Boolean = false,
    val userCoordinates: DeviceCoordinates? = null,
    val rawPoints: List<ServicePoint> = emptyList(),
    val nearbyStops: List<ServicePoint> = emptyList(),
    val visiblePoints: List<ServicePointWithDistance> = emptyList(),
    val pointsVersion: Int = 0,
    val searchQuery: String = "",
    val filter: PointFilter = PointFilter.ALL,
    val errorMessage: String? = null,
    val stopInfoMessage: String? = null,
)

class ServicePointsViewModel(
    private val repository: Kart38Repository,
    private val locationProvider: DeviceLocationProvider,
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ServicePointsUiState(hasLocationPermission = locationProvider.hasLocationPermission()),
    )
    val uiState: StateFlow<ServicePointsUiState> = _uiState.asStateFlow()

    private var sortJob: Job? = null
    private var searchDebounceJob: Job? = null

    init {
        loadAll()
    }

    fun loadAll(forceRefreshPoints: Boolean = false) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.rawPoints.isEmpty(),
                    errorMessage = null,
                    hasLocationPermission = locationProvider.hasLocationPermission(),
                )
            }

            // Load Kayseri kiosks/dealers
            launch {
                runCatching { repository.getServicePoints(forceRefresh = forceRefreshPoints) }
                    .onSuccess { res ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                rawPoints = res.data,
                                errorMessage = res.errorMessage,
                            )
                        }
                        recomputeVisiblePoints()
                    }
                    .onFailure { err ->
                        _uiState.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = err.message ?: "İşlem merkezleri yüklenemedi.",
                            )
                        }
                    }
            }

            if (locationProvider.hasLocationPermission()) {
                refreshLocationAndNearbyStops()
            } else {
                // Preload Kayseri center transit stops immediately even before GPS permission
                val centerRes = repository.getNearbyStops(
                    TransitCalculator.KAYSERI_CENTER_LAT,
                    TransitCalculator.KAYSERI_CENTER_LNG,
                )
                if (centerRes.data.isNotEmpty()) {
                    _uiState.update { it.copy(nearbyStops = centerRes.data) }
                    recomputeVisiblePoints()
                }
            }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(hasLocationPermission = granted) }
        if (granted) {
            refreshLocationAndNearbyStops()
        }
    }

    fun refreshLocationAndNearbyStops() {
        viewModelScope.launch {
            if (!locationProvider.hasLocationPermission()) {
                _uiState.update { it.copy(hasLocationPermission = false) }
                return@launch
            }
            _uiState.update { it.copy(isLocating = true, hasLocationPermission = true, stopInfoMessage = null) }

            val coords = locationProvider.getCurrentLocation()
            if (coords == null) {
                _uiState.update {
                    it.copy(
                        isLocating = false,
                        stopInfoMessage = "Cihaz konumu alınamadı. Konum (GPS) servisinin açık olduğundan emin olun.",
                    )
                }
                return@launch
            }

            _uiState.update { it.copy(userCoordinates = coords) }
            recomputeVisiblePoints()

            val stopsRes = repository.getNearbyStops(coords.lat, coords.lng)
            _uiState.update {
                it.copy(
                    isLocating = false,
                    nearbyStops = stopsRes.data,
                    stopInfoMessage = when {
                        stopsRes.data.isEmpty() && stopsRes.errorMessage != null ->
                            "Yakındaki duraklar alınamadı (${stopsRes.errorMessage})."
                        stopsRes.data.isEmpty() ->
                            "Yakın çevrede kayıtlı otobüs/tramvay durağı bulunamadı."
                        else -> null
                    },
                )
            }
            recomputeVisiblePoints()
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        searchDebounceJob?.cancel()
        searchDebounceJob = viewModelScope.launch {
            delay(150L)
            recomputeVisiblePoints()
        }
    }

    fun selectFilter(filter: PointFilter) {
        _uiState.update { it.copy(filter = filter) }
        recomputeVisiblePoints()
    }

    private fun recomputeVisiblePoints() {
        sortJob?.cancel()
        sortJob = viewModelScope.launch {
            val snapshot = _uiState.value
            val computed = withContext(Dispatchers.Default) {
                val originLat = snapshot.userCoordinates?.lat ?: TransitCalculator.KAYSERI_CENTER_LAT
                val originLng = snapshot.userCoordinates?.lng ?: TransitCalculator.KAYSERI_CENTER_LNG
                val q = snapshot.searchQuery.trim()
                val combined = snapshot.nearbyStops + snapshot.rawPoints

                combined
                    .asSequence()
                    .filter { point ->
                        val matchesFilter = when (snapshot.filter) {
                            PointFilter.ALL -> true
                            PointFilter.STOPS -> point.category == PointCategory.STOP_BUS ||
                                point.category == PointCategory.STOP_TRAM
                            PointFilter.KIOSK -> point.category == PointCategory.KIOSK
                            PointFilter.DEALER -> point.category == PointCategory.DEALER
                        }
                        if (!matchesFilter) return@filter false
                        q.isEmpty() ||
                            point.name.contains(q, ignoreCase = true) ||
                            point.address.contains(q, ignoreCase = true)
                    }
                    .map { point ->
                        ServicePointWithDistance(
                            point = point,
                            distanceKm = TransitCalculator.haversineDistanceKm(
                                originLat,
                                originLng,
                                point.lat,
                                point.lng,
                            ),
                        )
                    }
                    .sortedBy { it.distanceKm }
                    .toList()
            }

            _uiState.update {
                it.copy(
                    visiblePoints = computed,
                    pointsVersion = it.pointsVersion + 1,
                )
            }
        }
    }
}
