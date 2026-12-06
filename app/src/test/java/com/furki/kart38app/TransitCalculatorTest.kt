package com.furki.kart38app

import com.furki.kart38app.domain.model.CardTariffType
import com.furki.kart38app.domain.model.FareSet
import com.furki.kart38app.domain.model.TariffData
import com.furki.kart38app.domain.model.TariffRow
import com.furki.kart38app.domain.util.TransitCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitCalculatorTest {

    @Test
    fun `detectCardTariffType identifies student, teacher, free and regular cards`() {
        assertEquals(CardTariffType.INDIRIMLI, TransitCalculator.detectCardTariffType("Öğrenci Kartım"))
        assertEquals(CardTariffType.INDIRIMLI, TransitCalculator.detectCardTariffType("İNDİRİMLİ KART38"))
        assertEquals(CardTariffType.OGRETMEN, TransitCalculator.detectCardTariffType("Öğretmen Kartı"))
        assertEquals(CardTariffType.SERBEST, TransitCalculator.detectCardTariffType("65 Yaş Serbest"))
        assertEquals(CardTariffType.TAM, TransitCalculator.detectCardTariffType("Kişisel Kartım"))

        val fares = FareSet(tam = 48.0, indirimli = 27.0, ogretmen = 43.0)
        assertEquals(27.0, TransitCalculator.fareForType(CardTariffType.INDIRIMLI, fares)!!, 0.001)
        assertNull(TransitCalculator.fareForType(CardTariffType.SERBEST, fares))
    }

    @Test
    fun `calculateRideBreakdown and formatTl preserve exact kurus precision`() {
        val breakdown = TransitCalculator.calculateRideBreakdown(balance = 150.0, fare = 45.50)
        assertEquals(3, breakdown.rides)
        assertEquals(45.50, breakdown.unitFare, 0.0001)
        assertEquals(136.50, breakdown.totalSpent, 0.0001)
        assertEquals(13.50, breakdown.remainingBalance, 0.0001)

        assertEquals("45,50 TL", TransitCalculator.formatTl(45.5))
        assertEquals("1.245,00 TL", TransitCalculator.formatTl(1245.0))
    }

    @Test
    fun `extractFareSet reads live tariff rows for Normal and Erken Ulasim`() {
        val tariffData = TariffData(
            rows = listOf(
                TariffRow("TAM", "Normal", "48,00 TL", 48.0),
                TariffRow("İNDİRİMLİ", "Normal", "27,00 TL", 27.0),
                TariffRow("ÖĞRETMEN", "Normal", "43,00 TL", 43.0),
                TariffRow("TAM", "Erken Ulaşım - (I)", "45,50 TL", 45.50),
                TariffRow("İNDİRİMLİ", "Erken Ulaşım - (I)", "26,00 TL", 26.0),
                TariffRow("ÖĞRETMEN", "Erken Ulaşım - (I)", "43,00 TL", 43.0),
            ),
            footnotes = emptyList(),
        )

        val normal = TransitCalculator.extractFareSet(tariffData, "Normal")
        assertEquals(48.0, normal.tam, 0.001)
        assertEquals(27.0, normal.indirimli, 0.001)

        val early = TransitCalculator.extractFareSet(tariffData, "Erken Ulaşım")
        assertEquals(45.50, early.tam, 0.001)
        assertEquals(26.0, early.indirimli, 0.001)
    }

    @Test
    fun `haversineDistanceKm and formatDistance work accurately`() {
        val zero = TransitCalculator.haversineDistanceKm(38.7205, 35.4826, 38.7205, 35.4826)
        assertEquals(0.0, zero, 0.0001)

        val dist = TransitCalculator.haversineDistanceKm(38.7205, 35.4826, 38.7110, 35.5520)
        assertTrue("Expected ~6km but was $dist", dist in 5.0..7.5)

        assertEquals("350 m", TransitCalculator.formatDistance(0.35))
        assertTrue(TransitCalculator.formatDistance(1.42).contains("km"))
    }
}
