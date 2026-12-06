package com.furki.kart38app.domain.util

import com.furki.kart38app.domain.model.CardTariffType
import com.furki.kart38app.domain.model.FareSet
import com.furki.kart38app.domain.model.TariffData
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class RideBreakdown(
    val rides: Int,
    val unitFare: Double,
    val totalSpent: Double,
    val remainingBalance: Double,
)

object TransitCalculator {
    const val KAYSERI_CENTER_LAT = 38.7205
    const val KAYSERI_CENTER_LNG = 35.4826

    private val trLocale = Locale("tr", "TR")
    private val trSymbols = DecimalFormatSymbols(trLocale).apply {
        groupingSeparator = '.'
        decimalSeparator = ','
    }

    fun detectCardTariffType(cardName: String): CardTariffType {
        val normalized = cardName.lowercase(trLocale)
        return when {
            listOf(
                "serbest", "65 yaş", "65 yas", "engelli", "şehit", "sehit",
                "gazi", "basın", "basin", "zabıta", "zabita", "jandarma",
                "egm", "asker", "afad", "ücretsiz", "ucretsiz",
            ).any { normalized.contains(it) } -> CardTariffType.SERBEST

            listOf(
                "öğrenci", "ogrenci", "indirimli", "mezun", "açıköğretim", "acikogretim",
            ).any { normalized.contains(it) } -> CardTariffType.INDIRIMLI

            listOf("öğretmen", "ogretmen").any { normalized.contains(it) } -> CardTariffType.OGRETMEN

            else -> CardTariffType.TAM
        }
    }

    fun fareForType(type: CardTariffType, fares: FareSet): Double? = when (type) {
        CardTariffType.TAM -> fares.tam
        CardTariffType.INDIRIMLI -> fares.indirimli
        CardTariffType.OGRETMEN -> fares.ogretmen
        CardTariffType.SERBEST -> null
    }

    fun extractTariffCategories(tariffData: TariffData?): List<String> {
        val raw = tariffData?.rows.orEmpty().map { it.tariffType.trim() }.filter { it.isNotEmpty() }.distinct()
        return if (raw.isNotEmpty()) raw else listOf("Normal")
    }

    fun extractFareSet(
        tariffData: TariffData?,
        tariffCategoryFilter: String = "Normal",
    ): FareSet {
        val rows = tariffData?.rows.orEmpty()
        if (rows.isEmpty()) return FareSet()

        fun findFare(cardMatch: String, fallbackDefault: Double): Double {
            val exact = rows.firstOrNull {
                it.cardType.contains(cardMatch, ignoreCase = true) &&
                    it.tariffType.contains(tariffCategoryFilter, ignoreCase = true) &&
                    it.priceValue != null
            }?.priceValue
            if (exact != null) return exact

            val normalFallback = rows.firstOrNull {
                it.cardType.contains(cardMatch, ignoreCase = true) &&
                    it.tariffType.contains("Normal", ignoreCase = true) &&
                    it.priceValue != null
            }?.priceValue
            return normalFallback ?: fallbackDefault
        }

        return FareSet(
            tam = findFare("TAM", 48.0),
            indirimli = findFare("İNDİRİMLİ", 27.0),
            ogretmen = findFare("ÖĞRETMEN", 43.0),
        )
    }

    /**
     * Exact kuruş-accurate ride calculation using [BigDecimal].
     */
    fun calculateRideBreakdown(balance: Double, fare: Double): RideBreakdown {
        if (balance <= 0.0 || fare <= 0.0) {
            val safeBalance = BigDecimal.valueOf(balance.coerceAtLeast(0.0)).setScale(2, RoundingMode.HALF_UP)
            val safeFare = BigDecimal.valueOf(fare.coerceAtLeast(0.0)).setScale(2, RoundingMode.HALF_UP)
            return RideBreakdown(
                rides = 0,
                unitFare = safeFare.toDouble(),
                totalSpent = 0.0,
                remainingBalance = safeBalance.toDouble(),
            )
        }
        val balDec = BigDecimal.valueOf(balance).setScale(2, RoundingMode.HALF_UP)
        val fareDec = BigDecimal.valueOf(fare).setScale(2, RoundingMode.HALF_UP)
        val rides = balDec.divideToIntegralValue(fareDec).toInt().coerceAtLeast(0)
        val totalSpent = fareDec.multiply(BigDecimal.valueOf(rides.toLong())).setScale(2, RoundingMode.HALF_UP)
        val remaining = balDec.subtract(totalSpent).setScale(2, RoundingMode.HALF_UP)
        return RideBreakdown(
            rides = rides,
            unitFare = fareDec.toDouble(),
            totalSpent = totalSpent.toDouble(),
            remainingBalance = remaining.toDouble(),
        )
    }

    fun calculateRemainingRides(balance: Double, fare: Double): Int =
        calculateRideBreakdown(balance, fare).rides

    fun formatTl(amount: Double): String {
        val df = DecimalFormat("#,##0.00", trSymbols)
        val rounded = BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).toDouble()
        return "${df.format(rounded)} TL"
    }

    /**
     * Computes great-circle distance in kilometers using the Haversine formula.
     */
    fun haversineDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2.0)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }

    fun formatDistance(km: Double): String {
        return if (km < 1.0) {
            val meters = (km * 1000.0).roundToInt().coerceAtLeast(1)
            "$meters m"
        } else {
            String.format(trLocale, "%.1f km", km)
        }
    }
}
