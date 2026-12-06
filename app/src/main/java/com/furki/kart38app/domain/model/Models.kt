package com.furki.kart38app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class AppThemeMode(val label: String) {
    SYSTEM("Sistem"),
    LIGHT("Açık"),
    DARK("Koyu"),
}

@Serializable
enum class CardTariffType(val label: String, val shortLabel: String) {
    TAM("Tam Kart", "Tam"),
    INDIRIMLI("İndirimli / Öğrenci", "İndirimli"),
    OGRETMEN("Öğretmen", "Öğretmen"),
    SERBEST("Serbest / Ücretsiz", "Serbest"),
}

data class FareSet(
    val tam: Double = 48.0,
    val indirimli: Double = 27.0,
    val ogretmen: Double = 43.0,
)

@Serializable
enum class PointCategory {
    STOP_BUS,
    STOP_TRAM,
    KIOSK,
    DEALER,
}

@Serializable
data class KartModel(
    val ad: String,
    val kartNo: String,
    val bakiyeText: String,
    val bakiyeValue: Double?,
    val imageBase64: String? = null,
    val extraLinks: Map<String, String> = emptyMap(),
)

@Serializable
data class TariffRow(
    val cardType: String,
    val tariffType: String,
    val priceText: String,
    val priceValue: Double?,
)

@Serializable
data class TariffSection(
    val title: String,
    val headers: List<String>,
    val rows: List<List<String>>,
)

@Serializable
data class TariffData(
    val rows: List<TariffRow>,
    val footnotes: List<String>,
    val extraTables: List<TariffSection> = emptyList(),
    val fetchedAtMillis: Long = 0L,
)

@Serializable
data class ServicePoint(
    val name: String,
    val address: String,
    val lat: Double,
    val lng: Double,
    val isKiosk: Boolean,
    val googleUrl: String,
    val category: PointCategory = if (isKiosk) PointCategory.KIOSK else PointCategory.DEALER,
)

@Serializable
data class FaqItem(
    val question: String,
    val answer: String,
    val category: String,
)

@Serializable
data class CardTransaction(
    val dateText: String,
    val description: String,
    val type: String,
    val amountText: String,
    val amountValue: Double?,
    val balanceAfterText: String,
    val isCredit: Boolean,
)

data class AjaxCallSpec(
    val url: String,
    val method: String = "POST",
    val isJson: Boolean = false,
    val paramNames: List<String> = emptyList(),
)

data class CardHistoryPage(
    val transactions: List<CardTransaction>,
    val filterForm: DynamicFormPage?,
    val infoMessage: String?,
    val ajaxCalls: List<AjaxCallSpec> = emptyList(),
)

data class AuthFormSession(
    val verificationToken: String,
    val hasImageCaptcha: Boolean,
    val hasRecaptcha: Boolean,
    val captchaUrl: String,
)

sealed interface AuthResult {
    data object Success : AuthResult
    data class Error(
        val message: String,
        val needsCaptchaRefresh: Boolean = true,
    ) : AuthResult
}

enum class DynamicFieldType {
    TEXT,
    NUMBER,
    EMAIL,
    PHONE,
    PASSWORD,
    SELECT,
    CHECKBOX,
    TEXTAREA,
}

data class DynamicFormField(
    val name: String,
    val label: String,
    val placeholder: String,
    val value: String,
    val type: DynamicFieldType,
    val required: Boolean,
    val options: List<Pair<String, String>> = emptyList(),
)

data class DynamicFormPage(
    val pageTitle: String,
    val actionUrl: String,
    val method: String,
    val hiddenFields: Map<String, String>,
    val visibleFields: List<DynamicFormField>,
    val hasImageCaptcha: Boolean,
    val captchaUrl: String,
    val infoMessages: List<String>,
    val sourceUrl: String,
)

sealed interface DynamicFormSubmitResult {
    data class Success(val message: String) : DynamicFormSubmitResult
    data class NextForm(val page: DynamicFormPage, val captchaBytes: ByteArray) : DynamicFormSubmitResult
    data class ExternalRedirect(val url: String, val message: String) : DynamicFormSubmitResult
    data class Error(val message: String) : DynamicFormSubmitResult
}
