package com.furki.kart38app.data.local

import android.content.Context
import com.furki.kart38app.domain.model.AppThemeMode
import com.furki.kart38app.domain.model.CardTariffType
import com.furki.kart38app.domain.model.FaqItem
import com.furki.kart38app.domain.model.KartModel
import com.furki.kart38app.domain.model.ServicePoint
import com.furki.kart38app.domain.model.TariffData
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

class CacheStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun saveCards(cards: List<KartModel>) = writeJson(FILE_CARDS, cards)

    fun loadCards(): List<KartModel>? = readJson(FILE_CARDS)

    fun clearCards() {
        File(context.filesDir, FILE_CARDS).delete()
    }

    fun saveTariffs(data: TariffData) = writeJson(FILE_TARIFFS, data)

    fun loadTariffs(): TariffData? = readJson(FILE_TARIFFS)

    fun saveServicePoints(points: List<ServicePoint>) = writeJson(FILE_POINTS, points)

    fun loadServicePoints(): List<ServicePoint>? = readJson(FILE_POINTS)

    fun saveNearbyStops(stops: List<ServicePoint>) = writeJson(FILE_NEARBY_STOPS, stops)

    fun loadNearbyStops(): List<ServicePoint>? = readJson(FILE_NEARBY_STOPS)

    fun saveFaq(items: List<FaqItem>) = writeJson(FILE_FAQ, items)

    fun loadFaq(): List<FaqItem>? = readJson(FILE_FAQ)

    fun saveCardTariffOverrides(map: Map<String, CardTariffType>) = writeJson(FILE_CARD_TARIFFS, map)

    fun loadCardTariffOverrides(): Map<String, CardTariffType> =
        readJson<Map<String, CardTariffType>>(FILE_CARD_TARIFFS) ?: emptyMap()

    fun saveThemeMode(mode: AppThemeMode) = writeJson(FILE_THEME_MODE, mode)

    fun loadThemeMode(): AppThemeMode = readJson<AppThemeMode>(FILE_THEME_MODE) ?: AppThemeMode.SYSTEM

    private inline fun <reified T> writeJson(fileName: String, data: T) {
        runCatching {
            File(context.filesDir, fileName).writeText(json.encodeToString(data), Charsets.UTF_8)
        }
    }

    private inline fun <reified T> readJson(fileName: String): T? {
        return runCatching {
            val file = File(context.filesDir, fileName)
            if (!file.exists()) return null
            json.decodeFromString<T>(file.readText(Charsets.UTF_8))
        }.getOrNull()
    }

    companion object {
        private const val FILE_CARDS = "cards_cache.json"
        private const val FILE_TARIFFS = "tariffs_cache.json"
        private const val FILE_POINTS = "points_cache.json"
        private const val FILE_NEARBY_STOPS = "nearby_stops_cache.json"
        private const val FILE_FAQ = "faq_cache.json"
        private const val FILE_CARD_TARIFFS = "card_tariffs.json"
        private const val FILE_THEME_MODE = "theme_mode.json"
    }
}
