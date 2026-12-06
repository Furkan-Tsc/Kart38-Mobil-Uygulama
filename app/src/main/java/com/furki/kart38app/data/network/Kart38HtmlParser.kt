package com.furki.kart38app.data.network

import com.furki.kart38app.domain.model.AjaxCallSpec
import com.furki.kart38app.domain.model.AuthFormSession
import com.furki.kart38app.domain.model.AuthResult
import com.furki.kart38app.domain.model.CardHistoryPage
import com.furki.kart38app.domain.model.CardTransaction
import com.furki.kart38app.domain.model.DynamicFieldType
import com.furki.kart38app.domain.model.DynamicFormField
import com.furki.kart38app.domain.model.DynamicFormPage
import com.furki.kart38app.domain.model.DynamicFormSubmitResult
import com.furki.kart38app.domain.model.FaqItem
import com.furki.kart38app.domain.model.KartModel
import com.furki.kart38app.domain.model.PointCategory
import com.furki.kart38app.domain.model.ServicePoint
import com.furki.kart38app.domain.model.TariffData
import com.furki.kart38app.domain.model.TariffRow
import com.furki.kart38app.domain.model.TariffSection
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URI
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Pure JVM HTML and embedded-JSON parser for kart38.com and Overpass API responses.
 * Kept free of Android framework types so it can be unit-tested directly on JVM.
 */
object Kart38HtmlParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Serializable
    private data class RawMarker(
        val firma: String? = null,
        val adres: String? = null,
        @SerialName("Lat") val lat: String? = null,
        @SerialName("Lng") val lng: String? = null,
        val kiosk: Boolean = false,
        val googleUrl: String? = null,
    )

    @Serializable
    private data class OverpassResponse(
        val elements: List<OverpassElement> = emptyList(),
    )

    @Serializable
    private data class OverpassCenter(
        val lat: Double? = null,
        val lon: Double? = null,
    )

    @Serializable
    private data class OverpassElement(
        val id: Long = 0L,
        val lat: Double? = null,
        val lon: Double? = null,
        val center: OverpassCenter? = null,
        val tags: Map<String, String> = emptyMap(),
    )

    @Serializable
    private data class PhotonResponse(
        val features: List<PhotonFeature> = emptyList(),
    )

    @Serializable
    private data class PhotonFeature(
        val geometry: PhotonGeometry? = null,
        val properties: PhotonProperties? = null,
    )

    @Serializable
    private data class PhotonGeometry(
        val coordinates: List<Double> = emptyList(),
    )

    @Serializable
    private data class PhotonProperties(
        val name: String? = null,
        val street: String? = null,
        val district: String? = null,
        val locality: String? = null,
        @SerialName("osm_key") val osmKey: String? = null,
        @SerialName("osm_value") val osmValue: String? = null,
    )

    fun parseAuthForm(
        html: String,
        formId: String = "contact-form",
    ): AuthFormSession {
        val doc = Jsoup.parse(html)
        val form = doc.selectFirst("form#$formId") ?: doc.selectFirst("form")
        val token = form?.selectFirst("input[name=__RequestVerificationToken]")?.attr("value")?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: doc.selectFirst("input[name=__RequestVerificationToken]")?.attr("value")?.trim().orEmpty()

        val captchaImg = form?.selectFirst("img[src*=/captcha/image]")
            ?: doc.selectFirst("img[src*=/captcha/image]")
        val hasImageCaptcha = captchaImg != null ||
            form?.selectFirst("input[name=CaptchaCode]") != null ||
            doc.selectFirst("input[name=CaptchaCode]") != null
        val captchaSrc = captchaImg?.attr("src")?.trim().orEmpty().ifEmpty { "/captcha/image" }

        val hasRecaptcha = doc.selectFirst(".g-recaptcha, [data-sitekey]") != null ||
            html.contains("recaptcha/api.js", ignoreCase = true)

        return AuthFormSession(
            verificationToken = token,
            hasImageCaptcha = hasImageCaptcha,
            hasRecaptcha = hasRecaptcha,
            captchaUrl = captchaSrc,
        )
    }

    fun parseLoginOutcome(finalUrl: String, html: String): AuthResult {
        val normalizedUrl = finalUrl.lowercase()
        if (normalizedUrl.contains("/onlineislem") &&
            !normalizedUrl.contains("uye-giris") &&
            !normalizedUrl.contains("uyegiris")
        ) {
            return AuthResult.Success
        }

        val doc = Jsoup.parse(html)
        if (doc.select(".box-carddetail").isNotEmpty()) {
            return AuthResult.Success
        }

        val errorMsg = extractAlertOrSwalMessage(doc, html)
            ?: "Giriş başarısız. E-posta/GSM, şifre veya güvenlik kodunu kontrol edin."
        return AuthResult.Error(message = errorMsg, needsCaptchaRefresh = true)
    }

    fun parseRegisterOrResetOutcome(
        finalUrl: String,
        html: String,
        defaultSuccessMessage: String,
        defaultErrorMessage: String,
    ): AuthResult {
        val doc = Jsoup.parse(html)
        val successText = doc.selectFirst(".alert-success")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: extractSwalByType(html, isError = false)
        if (successText != null) {
            return AuthResult.Success
        }

        val errorText = extractAlertOrSwalMessage(doc, html)
        if (errorText != null) {
            return AuthResult.Error(message = errorText, needsCaptchaRefresh = true)
        }

        val normalizedUrl = finalUrl.lowercase()
        if (normalizedUrl.contains("uye-giris") && !normalizedUrl.contains("returnurl")) {
            return AuthResult.Success
        }

        return AuthResult.Error(
            message = defaultErrorMessage.ifEmpty { defaultSuccessMessage },
            needsCaptchaRefresh = true,
        )
    }

    fun parseCards(html: String): List<KartModel> {
        val doc = Jsoup.parse(html)
        val cards = doc.select(".box-carddetail")
        return cards.mapNotNull { card ->
            val name = card.selectFirst("h4")?.text()?.trim().orEmpty().ifEmpty { "Kart38" }
            val cardNo = card.selectFirst("h6:contains(Kart No) strong")?.text()?.trim()
                ?: card.selectFirst("h6:contains(Kart) strong")?.text()?.trim().orEmpty()
            val balanceText = card.selectFirst("h6:contains(Bakiye) strong")?.text()?.trim()
                ?: card.selectFirst("strong:matches([0-9]+,[0-9]{2})")?.text()?.trim().orEmpty()

            if (cardNo.isEmpty() && balanceText.isEmpty()) return@mapNotNull null

            val imgSrc = card.selectFirst("img")?.attr("src").orEmpty()
            val base64 = if (imgSrc.contains("base64,")) {
                imgSrc.substringAfter("base64,").trim().takeIf { it.isNotEmpty() }
            } else null

            val links = buildMap {
                card.select("a[href]").forEach { anchor ->
                    val label = anchor.text().trim()
                    val href = anchor.attr("href").trim()
                    if (label.isNotEmpty() && href.isNotEmpty()) {
                        put(label, href)
                    }
                }
            }

            KartModel(
                ad = name,
                kartNo = cardNo,
                bakiyeText = balanceText.ifEmpty { "0,00 TL" },
                bakiyeValue = parseTurkishCurrency(balanceText),
                imageBase64 = base64,
                extraLinks = links,
            )
        }
    }

    fun parseTariffs(html: String, fetchedAtMillis: Long = System.currentTimeMillis()): TariffData {
        val doc = Jsoup.parse(html)
        val tables = doc.select("table.table")

        val mainRows = mutableListOf<TariffRow>()
        val footnotes = mutableListOf<String>()
        val extraTables = mutableListOf<TariffSection>()

        for (table in tables) {
            val rows = table.select("tr")
                .map { tr -> tr.select("th, td").map { cell -> cleanText(cell.text()) } }
                .filter { cells -> cells.any { it.isNotEmpty() } }

            if (rows.isEmpty()) continue

            val firstRowUpper = rows.first().joinToString(" ").uppercase()
            if (rows.first().size == 3 &&
                (firstRowUpper.contains("KART TİPİ") || firstRowUpper.contains("ÜCRET TARİFESİ")) &&
                mainRows.isEmpty()
            ) {
                rows.drop(1).forEach { cols ->
                    if (cols.size >= 3) {
                        mainRows.add(
                            TariffRow(
                                cardType = cols[0],
                                tariffType = cols[1],
                                priceText = cols[2],
                                priceValue = parseTurkishCurrency(cols[2]),
                            ),
                        )
                    }
                }
                continue
            }

            if (rows.all { it.size == 1 }) {
                rows.forEach { cols ->
                    val note = cols.first()
                    if (note.isNotEmpty()) footnotes.add(note)
                }
                continue
            }

            val sectionTitle = findPrecedingHeading(table) ?: "Diğer Ücretler"
            val headers = rows.first()
            val bodyRows = if (rows.size > 1) rows.drop(1) else emptyList()
            if (bodyRows.isNotEmpty()) {
                extraTables.add(
                    TariffSection(
                        title = sectionTitle,
                        headers = headers,
                        rows = bodyRows,
                    ),
                )
            }
        }

        return TariffData(
            rows = mainRows,
            footnotes = footnotes,
            extraTables = extraTables,
            fetchedAtMillis = fetchedAtMillis,
        )
    }

    fun parseServicePoints(html: String): List<ServicePoint> {
        val jsonArray = extractMarkersJsonArray(html) ?: return emptyList()
        val rawMarkers = runCatching {
            json.decodeFromString<List<RawMarker>>(jsonArray)
        }.getOrElse { emptyList() }

        return rawMarkers.mapNotNull { marker ->
            val lat = marker.lat?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return@mapNotNull null
            val lng = marker.lng?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return@mapNotNull null
            if (lat == 0.0 && lng == 0.0) return@mapNotNull null

            val name = cleanText(marker.firma.orEmpty()).ifEmpty { "Kart38 Noktası" }
            val address = cleanText(marker.adres.orEmpty()).ifEmpty { "Kayseri" }
            val fallbackMaps = "https://www.google.com/maps/dir//$lat,$lng/@$lat,$lng,16z?hl=tr-TR"
            val mapsUrl = marker.googleUrl?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackMaps

            ServicePoint(
                name = name,
                address = address,
                lat = lat,
                lng = lng,
                isKiosk = marker.kiosk,
                googleUrl = mapsUrl,
                category = if (marker.kiosk) PointCategory.KIOSK else PointCategory.DEALER,
            )
        }
    }

    fun parseOverpassStops(jsonPayload: String): List<ServicePoint> {
        val parsed = runCatching {
            json.decodeFromString<OverpassResponse>(jsonPayload)
        }.getOrNull() ?: return emptyList()

        val seen = mutableSetOf<String>()
        return parsed.elements.mapNotNull { el ->
            val lat = el.lat ?: el.center?.lat ?: return@mapNotNull null
            val lng = el.lon ?: el.center?.lon ?: return@mapNotNull null
            val tags = el.tags
            val isTram = tags["railway"] == "tram_stop" || tags["tram"] == "yes"
            val name = cleanText(tags["name"] ?: tags["ref"] ?: "")
                .ifEmpty { if (isTram) "Tramvay Durağı" else "Otobüs Durağı" }
            val routeRefs = tags["route_ref"]?.trim().orEmpty()
            val address = buildString {
                append(if (isTram) "Raylı Sistem / Tramvay Durağı" else "Otobüs Durağı")
                if (routeRefs.isNotEmpty()) append(" • Hatlar: ").append(routeRefs)
            }
            val dedupeKey = "$name|${"%.4f".format(lat)}|${"%.4f".format(lng)}"
            if (!seen.add(dedupeKey)) return@mapNotNull null

            ServicePoint(
                name = name,
                address = address,
                lat = lat,
                lng = lng,
                isKiosk = false,
                googleUrl = "https://www.google.com/maps/dir//$lat,$lng/@$lat,$lng,17z?hl=tr-TR",
                category = if (isTram) PointCategory.STOP_TRAM else PointCategory.STOP_BUS,
            )
        }
    }

    fun parsePhotonStops(jsonPayload: String, category: PointCategory): List<ServicePoint> {
        val parsed = runCatching {
            json.decodeFromString<PhotonResponse>(jsonPayload)
        }.getOrNull() ?: return emptyList()

        val trLocale = Locale("tr", "TR")
        val seen = mutableSetOf<String>()
        return parsed.features.mapNotNull { feature ->
            val coords = feature.geometry?.coordinates ?: return@mapNotNull null
            if (coords.size < 2) return@mapNotNull null
            val lng = coords[0]
            val lat = coords[1]
            if (lat == 0.0 && lng == 0.0) return@mapNotNull null

            val props = feature.properties
            val resolvedCategory = when {
                props?.osmValue == "tram_stop" -> PointCategory.STOP_TRAM
                props?.osmValue == "bus_stop" -> PointCategory.STOP_BUS
                else -> category
            }
            val defaultName = if (resolvedCategory == PointCategory.STOP_TRAM) {
                "Tramvay Durağı"
            } else {
                "Otobüs Durağı"
            }
            val name = cleanText(props?.name.orEmpty()).ifEmpty { defaultName }
            val locationPart = listOfNotNull(
                props?.street?.let(::cleanText)?.takeIf { it.isNotEmpty() },
                props?.district?.let(::cleanText)?.takeIf { it.isNotEmpty() }
                    ?: props?.locality?.let(::cleanText)?.takeIf { it.isNotEmpty() },
            ).joinToString(", ")
            val typeLabel = if (resolvedCategory == PointCategory.STOP_TRAM) {
                "Tramvay İstasyonu"
            } else {
                "Otobüs Durağı"
            }
            val address = if (locationPart.isNotEmpty()) "$typeLabel • $locationPart" else typeLabel

            val dedupeKey = "${name.lowercase(trLocale)}|${"%.3f".format(Locale.US, lat)}|${"%.3f".format(Locale.US, lng)}"
            if (!seen.add(dedupeKey)) return@mapNotNull null

            ServicePoint(
                name = name,
                address = address,
                lat = lat,
                lng = lng,
                isKiosk = false,
                googleUrl = "https://www.google.com/maps/dir//$lat,$lng/@$lat,$lng,17z?hl=tr-TR",
                category = resolvedCategory,
            )
        }
    }

    fun parseDynamicForm(html: String, currentUrl: String): DynamicFormPage {
        val doc = Jsoup.parse(html)
        val pageTitle = cleanText(
            doc.selectFirst("h1, h2, h3, h4, .short h4")?.text()
                ?: doc.title().substringBefore("|"),
        ).ifEmpty { "Kart38 İşlem" }

        val forms = doc.select("form")
        val primaryForm = forms.firstOrNull { form ->
            val id = form.id().lowercase()
            val action = form.attr("action").lowercase()
            !id.contains("search") &&
                !action.contains("arama") &&
                (form.selectFirst("input[name=__RequestVerificationToken]") != null ||
                    form.closest(".content, main, section") != null ||
                    form.select("input:not([type=hidden]), select, textarea").isNotEmpty())
        } ?: forms.firstOrNull()

        val infoMessages = doc.select(".alert-info, .alert-warning, .alert-success, .box-info")
            .map { cleanText(it.text()) }
            .filter { it.isNotEmpty() }
            .distinct()

        if (primaryForm == null) {
            return DynamicFormPage(
                pageTitle = pageTitle,
                actionUrl = currentUrl,
                method = "POST",
                hiddenFields = emptyMap(),
                visibleFields = emptyList(),
                hasImageCaptcha = false,
                captchaUrl = "/captcha/image",
                infoMessages = infoMessages,
                sourceUrl = currentUrl,
            )
        }

        val rawAction = primaryForm.attr("action").trim()
        val resolvedAction = resolveUrl(currentUrl, rawAction.ifEmpty { currentUrl })
        val method = primaryForm.attr("method").trim().uppercase().ifEmpty { "POST" }

        val hiddenFields = linkedMapOf<String, String>()
        val visibleFields = mutableListOf<DynamicFormField>()

        for (el in primaryForm.select("input, select, textarea")) {
            val tag = el.tagName().lowercase()
            val name = el.attr("name").trim()
            if (name.isEmpty()) continue
            val inputType = el.attr("type").trim().lowercase()

            if (tag == "input" && inputType == "hidden") {
                hiddenFields[name] = el.attr("value")
                continue
            }
            if (tag == "input" && inputType in listOf("submit", "button", "reset", "image", "file")) {
                continue
            }
            if (name.equals("CaptchaCode", ignoreCase = true)) {
                continue
            }

            val label = resolveFieldLabel(primaryForm, el, name)
            val placeholder = el.attr("placeholder").trim()
            val isRequired = el.hasAttr("required") ||
                el.attr("data-validetta").contains("required", ignoreCase = true) ||
                el.attr("data-val-required").isNotEmpty()

            when (tag) {
                "select" -> {
                    val options = el.select("option").map { opt ->
                        val optVal = opt.attr("value").ifEmpty { cleanText(opt.text()) }
                        val optText = cleanText(opt.text()).ifEmpty { optVal }
                        optVal to optText
                    }
                    val selected = el.selectFirst("option[selected]")?.attr("value")
                        ?: options.firstOrNull()?.first.orEmpty()
                    visibleFields.add(
                        DynamicFormField(
                            name = name,
                            label = label,
                            placeholder = placeholder,
                            value = selected,
                            type = DynamicFieldType.SELECT,
                            required = isRequired,
                            options = options,
                        ),
                    )
                }
                "textarea" -> {
                    visibleFields.add(
                        DynamicFormField(
                            name = name,
                            label = label,
                            placeholder = placeholder,
                            value = el.text().trim(),
                            type = DynamicFieldType.TEXTAREA,
                            required = isRequired,
                        ),
                    )
                }
                else -> {
                    when (inputType) {
                        "checkbox" -> {
                            visibleFields.add(
                                DynamicFormField(
                                    name = name,
                                    label = label,
                                    placeholder = placeholder,
                                    value = if (el.hasAttr("checked")) el.attr("value").ifEmpty { "true" } else "false",
                                    type = DynamicFieldType.CHECKBOX,
                                    required = isRequired,
                                ),
                            )
                        }
                        "radio" -> {
                            val existingIdx = visibleFields.indexOfFirst { it.name == name }
                            val optVal = el.attr("value").ifEmpty { label }
                            val optText = label.ifEmpty { optVal }
                            if (existingIdx >= 0) {
                                val prev = visibleFields[existingIdx]
                                val updatedValue = if (el.hasAttr("checked")) optVal else prev.value
                                visibleFields[existingIdx] = prev.copy(
                                    value = updatedValue,
                                    options = prev.options + (optVal to optText),
                                )
                            } else {
                                visibleFields.add(
                                    DynamicFormField(
                                        name = name,
                                        label = name.replaceFirstChar { it.uppercase() },
                                        placeholder = "",
                                        value = if (el.hasAttr("checked")) optVal else optVal,
                                        type = DynamicFieldType.SELECT,
                                        required = isRequired,
                                        options = listOf(optVal to optText),
                                    ),
                                )
                            }
                        }
                        else -> {
                            val fieldType = when {
                                inputType == "password" -> DynamicFieldType.PASSWORD
                                inputType == "email" -> DynamicFieldType.EMAIL
                                inputType == "tel" || name.contains("gsm", true) || name.contains("tel", true) ->
                                    DynamicFieldType.PHONE
                                inputType == "number" ||
                                    name.contains("tutar", true) ||
                                    name.contains("amount", true) ||
                                    name.contains("kart", true) ||
                                    name.contains("card", true) ||
                                    name.contains("tc", true) -> DynamicFieldType.NUMBER
                                else -> DynamicFieldType.TEXT
                            }
                            visibleFields.add(
                                DynamicFormField(
                                    name = name,
                                    label = label,
                                    placeholder = placeholder,
                                    value = el.attr("value"),
                                    type = fieldType,
                                    required = isRequired,
                                ),
                            )
                        }
                    }
                }
            }
        }

        val captchaImg = primaryForm.selectFirst("img[src*=/captcha/image]")
            ?: doc.selectFirst("img[src*=/captcha/image]")
        val hasCaptcha = captchaImg != null || primaryForm.selectFirst("input[name=CaptchaCode]") != null
        val captchaSrc = captchaImg?.attr("src")?.trim().orEmpty().ifEmpty { "/captcha/image" }

        return DynamicFormPage(
            pageTitle = pageTitle,
            actionUrl = resolvedAction,
            method = method,
            hiddenFields = hiddenFields,
            visibleFields = visibleFields,
            hasImageCaptcha = hasCaptcha,
            captchaUrl = captchaSrc,
            infoMessages = infoMessages,
            sourceUrl = currentUrl,
        )
    }

    fun parseDynamicSubmitOutcome(
        finalUrl: String,
        html: String,
        baseHost: String = "kart38.com",
    ): DynamicFormSubmitResult {
        val host = runCatching { URI(finalUrl).host?.lowercase().orEmpty() }.getOrDefault("")
        if (host.isNotEmpty() && !host.endsWith(baseHost)) {
            return DynamicFormSubmitResult.ExternalRedirect(
                url = finalUrl,
                message = "Banka / 3D Secure ödeme adımına yönlendirildi.",
            )
        }

        val doc = Jsoup.parse(html)
        val successMsg = doc.selectFirst(".alert-success")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: extractSwalByType(html, isError = false)
        if (successMsg != null) {
            return DynamicFormSubmitResult.Success(successMsg)
        }

        if (finalUrl.lowercase().contains("/onlineislem/kartlarim") &&
            doc.select(".box-carddetail").isNotEmpty()
        ) {
            return DynamicFormSubmitResult.Success("İşlem başarıyla tamamlandı.")
        }

        val errorMsg = extractAlertOrSwalMessage(doc, html)
        if (errorMsg != null) {
            return DynamicFormSubmitResult.Error(errorMsg)
        }

        // Check for meta-refresh or JS redirect to external payment POS
        val jsRedirect = Regex("""(?:window\.location(?:\.href)?\s*=\s*|location\.replace\()\s*["'](https?://[^"']+)["']""")
            .find(html)?.groupValues?.getOrNull(1)
        if (jsRedirect != null) {
            val redirectHost = runCatching { URI(jsRedirect).host?.lowercase().orEmpty() }.getOrDefault("")
            if (redirectHost.isNotEmpty() && !redirectHost.endsWith(baseHost)) {
                return DynamicFormSubmitResult.ExternalRedirect(
                    url = jsRedirect,
                    message = "Güvenli banka / ödeme sayfasına yönlendiriliyor.",
                )
            }
        }

        val nextForm = parseDynamicForm(html, finalUrl)
        if (nextForm.visibleFields.isNotEmpty() || nextForm.hiddenFields.isNotEmpty()) {
            return DynamicFormSubmitResult.NextForm(nextForm, ByteArray(0))
        }

        return DynamicFormSubmitResult.Error("İşlem sonucu doğrulanamadı. Lütfen bilgileri kontrol edin.")
    }

    fun parseCardHistory(html: String, currentUrl: String): CardHistoryPage {
        val doc = Jsoup.parse(html)
        val transactions = mutableListOf<CardTransaction>()

        val tables = doc.select("table")
        for (table in tables) {
            val theadRow = table.selectFirst("thead tr")
                ?.select("th, td")
                ?.map { cleanText(it.text()) }
                .orEmpty()

            val bodyRows = if (table.select("tbody").isNotEmpty()) {
                table.select("tbody tr")
                    .map { tr -> tr.select("th, td").map { cleanText(it.text()) } }
                    .filter { cells -> cells.any { it.isNotEmpty() } }
            } else {
                table.select("tr")
                    .map { tr -> tr.select("th, td").map { cleanText(it.text()) } }
                    .filter { cells -> cells.any { it.isNotEmpty() } }
            }

            val (headerRaw, dataRows) = if (theadRow.isNotEmpty()) {
                theadRow to bodyRows
            } else if (bodyRows.isNotEmpty()) {
                val firstLower = bodyRows.first().map { it.lowercase() }
                val looksLikeHeader = bodyRows.first().size >= 3 &&
                    firstLower.any {
                        it.contains("tarih") || it.contains("işlem") || it.contains("tutar") ||
                            it.contains("bakiye") || it.contains("detay")
                    }
                if (looksLikeHeader) {
                    bodyRows.first() to bodyRows.drop(1)
                } else {
                    emptyList<String>() to bodyRows
                }
            } else {
                emptyList<String>() to emptyList()
            }

            val header = headerRaw.map { it.lowercase() }
            val dateIdx = header.indexOfFirst { it.contains("tarih") || it.contains("saat") || it.contains("zaman") }
            val descIdx = header.indexOfFirst {
                it.contains("detay") || it.contains("açıklama") || it.contains("hat") ||
                    it.contains("durak") || it.contains("yer") || it.contains("cihaz")
            }
            val typeIdx = header.indexOfFirst {
                (it.contains("işlem") && !it.contains("detay")) || it.contains("tür") || it.contains("tip")
            }
            val amountIdx = header.indexOfFirst { it.contains("tutar") || it.contains("miktar") || it.contains("ücret") }
            val balanceIdx = header.indexOfFirst { it.contains("bakiye") || it.contains("kalan") }

            val datePattern = Regex("""\d{1,2}[./-]\d{1,2}[./-]\d{2,4}""")
            val tlPattern = Regex("""[0-9.,]+\s*(?:TL|₺)""", RegexOption.IGNORE_CASE)

            for (cols in dataRows) {
                if (cols.size < 2) continue
                if (cols.first().equals("TARİH", ignoreCase = true) ||
                    cols.any { it.equals("İŞLEM DETAY", ignoreCase = true) }
                ) {
                    continue
                }
                if (cols.size == 2 && !cols.any { datePattern.containsMatchIn(it) || tlPattern.containsMatchIn(it) }) {
                    continue
                }
                val rawDate = cols.getOrNull(if (dateIdx >= 0) dateIdx else 0).orEmpty()
                val rawType = cols.getOrNull(if (typeIdx >= 0) typeIdx else 1).orEmpty()
                val rawDesc = cols.getOrNull(
                    when {
                        descIdx >= 0 -> descIdx
                        cols.size >= 4 -> 2
                        else -> 1
                    },
                ).orEmpty()
                val amountText = cols.getOrNull(
                    when {
                        amountIdx >= 0 -> amountIdx
                        cols.size >= 4 -> cols.size - 2
                        else -> cols.lastIndex
                    },
                ).orEmpty()
                val balanceText = if (balanceIdx >= 0) {
                    cols.getOrNull(balanceIdx).orEmpty()
                } else if (cols.size >= 4 && amountIdx != cols.lastIndex) {
                    cols.last()
                } else {
                    ""
                }

                val amountVal = parseTurkishCurrency(amountText)
                val combinedTypeDesc = "$rawType $rawDesc $amountText".lowercase()
                val isCredit = isCreditTransaction(combinedTypeDesc, amountText)

                transactions.add(
                    CardTransaction(
                        dateText = formatHistoryDate(rawDate),
                        description = rawDesc.ifEmpty { rawType },
                        type = rawType.ifEmpty { if (isCredit) "Yükleme" else "Kullanım" },
                        amountText = amountText,
                        amountValue = amountVal,
                        balanceAfterText = balanceText,
                        isCredit = isCredit,
                    ),
                )
            }
            if (transactions.isNotEmpty()) break
        }

        // Fallback: non-table Bootstrap rows/cards containing date + TL amount
        if (transactions.isEmpty()) {
            val dateRegex = Regex("""\d{1,2}[./-]\d{1,2}[./-]\d{2,4}(?:\s+\d{1,2}:\d{2}(?::\d{2})?(?:\s*[AP]M)?)?""", RegexOption.IGNORE_CASE)
            val amountRegex = Regex("""[+-]?\s*[0-9.]+(?:,[0-9]{2}|[.,][0-9]{2})?\s*(?:TL|₺)""", RegexOption.IGNORE_CASE)
            val containers = doc.select(".list-group-item, .timeline-item, .box-carddetail, .card-body")
            for (el in containers) {
                val text = cleanText(el.text())
                if (text.length > 350) continue
                val dateMatch = dateRegex.find(text) ?: continue
                val amountMatches = amountRegex.findAll(text).toList()
                if (amountMatches.isEmpty()) continue
                val amountText = cleanText(amountMatches.first().value)
                val balanceText = amountMatches.getOrNull(1)?.value?.let(::cleanText).orEmpty()
                val desc = cleanText(
                    text.replace(dateMatch.value, "")
                        .replace(amountText, "")
                        .replace(balanceText, ""),
                ).ifEmpty { "Kart İşlemi" }
                val isCredit = isCreditTransaction("$desc $amountText".lowercase(), amountText)
                transactions.add(
                    CardTransaction(
                        dateText = formatHistoryDate(dateMatch.value),
                        description = desc,
                        type = if (isCredit) "Yükleme" else "Kullanım",
                        amountText = amountText,
                        amountValue = parseTurkishCurrency(amountText),
                        balanceAfterText = balanceText,
                        isCredit = isCredit,
                    ),
                )
            }
        }

        val ajaxCalls = extractHistoryAjaxCalls(doc, html, currentUrl)

        val parsedForm = parseDynamicForm(html, currentUrl)
        val filterForm = if (parsedForm.visibleFields.isNotEmpty() || parsedForm.hasImageCaptcha) {
            parsedForm
        } else null

        val infoMsg = extractAlertOrSwalMessage(doc, html)
            ?: doc.selectFirst(".alert-info")?.text()?.let(::cleanText)?.takeIf { it.isNotEmpty() }

        return CardHistoryPage(
            transactions = transactions,
            filterForm = filterForm,
            infoMessage = infoMsg,
            ajaxCalls = ajaxCalls,
        )
    }

    fun parseCardHistoryFragment(rawPayload: String, endpointUrl: String): List<CardTransaction> {
        val trimmed = rawPayload.trim()
        if (trimmed.isEmpty()) return emptyList()

        if (trimmed.startsWith("{") || trimmed.startsWith("[") || trimmed.startsWith("\"")) {
            val fromJson = parseCardHistoryJson(trimmed)
            if (fromJson.isNotEmpty()) return fromJson

            // Maybe JSON-encoded HTML string or { html: "<tr>...</tr>" }
            val unwrappedHtml = runCatching {
                val elem = json.parseToJsonElement(trimmed)
                when (elem) {
                    is JsonObject -> elem.values.firstOrNull()?.jsonPrimitive?.contentOrNull
                    else -> elem.jsonPrimitive.contentOrNull
                }
            }.getOrNull()
            if (!unwrappedHtml.isNullOrBlank() && unwrappedHtml.contains("<tr", ignoreCase = true)) {
                return parseCardHistoryFragment(unwrappedHtml, endpointUrl)
            }
            return emptyList()
        }

        val wrappedHtml = if (!trimmed.contains("<table", ignoreCase = true) && trimmed.contains("<tr", ignoreCase = true)) {
            "<table><tbody>$trimmed</tbody></table>"
        } else {
            trimmed
        }
        return parseCardHistory(wrappedHtml, endpointUrl).transactions
    }

    fun parseCardHistoryJson(jsonPayload: String): List<CardTransaction> {
        val root = runCatching { json.parseToJsonElement(jsonPayload) }.getOrNull() ?: return emptyList()
        val array: JsonArray = when (root) {
            is JsonArray -> root
            is JsonObject -> {
                listOf("data", "Data", "items", "Items", "result", "Result", "list", "List", "hareketler", "Hareketler")
                    .firstNotNullOfOrNull { key -> root[key] as? JsonArray }
                    ?: return emptyList()
            }
            else -> return emptyList()
        }

        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            fun pick(vararg keys: String): String {
                for (k in keys) {
                    val found = obj.entries.firstOrNull { it.key.equals(k, ignoreCase = true) }
                        ?.value?.jsonPrimitive?.contentOrNull?.let(::cleanText)
                    if (!found.isNullOrEmpty() && found != "null") return found
                }
                return ""
            }

            val dateText = pick("tarih", "islemTarihi", "islem_tarihi", "date", "createdDate", "zaman")
            val desc = pick("islemDetay", "detay", "aciklama", "hat", "hatAdi", "durak", "istasyon", "cihaz", "yer", "description")
            val type = pick("islem", "islemTuru", "islemTipi", "tip", "tur", "type", "transactionType")
            val amountText = pick("tutar", "ucret", "miktar", "amount", "price")
            val balanceText = pick("kalanBakiye", "bakiye", "sonBakiye", "balance", "remainingBalance")

            if (dateText.isEmpty() && desc.isEmpty() && amountText.isEmpty()) return@mapNotNull null
            val isCredit = isCreditTransaction("$type $desc $amountText".lowercase(), amountText)
            CardTransaction(
                dateText = formatHistoryDate(dateText),
                description = desc.ifEmpty { type.ifEmpty { "Kart İşlemi" } },
                type = type.ifEmpty { if (isCredit) "Yükleme" else "Kullanım" },
                amountText = amountText,
                amountValue = parseTurkishCurrency(amountText),
                balanceAfterText = balanceText,
                isCredit = isCredit,
            )
        }
    }

    private fun extractHistoryAjaxCalls(
        doc: Document,
        html: String,
        currentUrl: String,
    ): List<AjaxCallSpec> {
        val specs = linkedMapOf<String, AjaxCallSpec>()
        val baseHost = runCatching { URI(currentUrl).host?.lowercase().orEmpty() }.getOrDefault("kart38.com")

        fun isValidEndpoint(raw: String): String? {
            if (raw.isEmpty() || raw.startsWith("#") || raw.startsWith("data:")) return null
            val lower = raw.lowercase()
            if (lower.endsWith(".js") || lower.endsWith(".css") || lower.endsWith(".png") ||
                lower.endsWith(".jpg") || lower.contains("/captcha/") || lower.contains("google")
            ) {
                return null
            }
            val resolved = resolveUrl(currentUrl, raw)
            val resolvedHost = runCatching { URI(resolved).host?.lowercase().orEmpty() }.getOrDefault("")
            return if (resolvedHost.isEmpty() || resolvedHost.endsWith(baseHost)) resolved else null
        }

        // Parse full $.ajax({ ... }) blocks so we capture method, contentType, and data param names
        val ajaxBlockRegex = Regex("""\$\.ajax\s*\(\s*\{([\s\S]{0,1600}?)\}\s*\)""", RegexOption.IGNORE_CASE)
        for (match in ajaxBlockRegex.findAll(html)) {
            val block = match.groupValues[1]
            val rawUrl = Regex("""url\s*:\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            val resolved = isValidEndpoint(rawUrl) ?: continue

            val method = Regex("""(?:type|method)\s*:\s*["']([A-Za-z]+)["']""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1)?.uppercase() ?: "POST"
            val isJson = block.contains("application/json", ignoreCase = true) ||
                block.contains("JSON.stringify", ignoreCase = true)

            val dataBlock = Regex("""data\s*:\s*(?:JSON\.stringify\s*\(\s*)?\{([\s\S]{0,600}?)\}""", RegexOption.IGNORE_CASE)
                .find(block)?.groupValues?.getOrNull(1).orEmpty()
            val paramNames = Regex("""["']?([A-Za-z_][A-Za-z0-9_]*)["']?\s*:""")
                .findAll(dataBlock)
                .map { it.groupValues[1] }
                .distinct()
                .toList()

            specs[resolved] = AjaxCallSpec(
                url = resolved,
                method = method,
                isJson = isJson,
                paramNames = paramNames,
            )
        }

        // Fallback for standalone url/fetch/$.post/$.get mentions
        val urlRegex = Regex("""(?:url|ajax)\s*[:=]\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        val fetchRegex = Regex("""(?:fetch|\$\.(?:get|post|getJSON))\(\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        for (m in (urlRegex.findAll(html) + fetchRegex.findAll(html))) {
            val resolved = isValidEndpoint(m.groupValues[1].trim()) ?: continue
            if (!specs.containsKey(resolved)) {
                val method = if (m.value.contains(".get", ignoreCase = true)) "GET" else "POST"
                specs[resolved] = AjaxCallSpec(url = resolved, method = method)
            }
        }

        doc.select("[data-url], [data-ajax-url]").forEach { el ->
            val raw = el.attr("data-url").ifEmpty { el.attr("data-ajax-url") }.trim()
            val resolved = isValidEndpoint(raw) ?: return@forEach
            if (!specs.containsKey(resolved)) {
                specs[resolved] = AjaxCallSpec(url = resolved, method = "POST")
            }
        }
        return specs.values.toList()
    }

    private fun formatHistoryDate(raw: String): String {
        val trimmed = cleanText(raw)
        if (trimmed.isEmpty()) return trimmed
        val outFormatter = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
        val candidates = listOf(
            DateTimeFormatter.ofPattern("M/d/yyyy h:mm:ss a", Locale.US),
            DateTimeFormatter.ofPattern("M/d/yyyy h:mm a", Locale.US),
            DateTimeFormatter.ofPattern("M/d/yyyy H:mm:ss", Locale.US),
        )
        for (fmt in candidates) {
            val parsed = runCatching { LocalDateTime.parse(trimmed, fmt) }.getOrNull()
            if (parsed != null) return parsed.format(outFormatter)
        }
        return trimmed
    }

    private fun isCreditTransaction(combinedLower: String, amountText: String): Boolean {
        return amountText.trim().startsWith("+") ||
            combinedLower.contains("dolum") ||
            combinedLower.contains("yükleme") ||
            combinedLower.contains("yukleme") ||
            combinedLower.contains("iade") ||
            combinedLower.contains("pos") ||
            combinedLower.contains("onay")
    }

    fun parseFaq(html: String, category: String): List<FaqItem> {
        val doc = Jsoup.parse(html)
        val items = mutableListOf<FaqItem>()
        val seenQuestions = mutableSetOf<String>()

        val cards = doc.select(".card")
        for (card in cards) {
            val questionEl = card.selectFirst(".card-header, h5, h4, button[data-toggle=collapse], a[data-toggle=collapse]")
            val answerEl = card.selectFirst(".card-body, .collapse")
            val question = cleanText(questionEl?.text().orEmpty())
            val answer = cleanText(answerEl?.text().orEmpty())
            if (question.isNotEmpty() && answer.isNotEmpty() && seenQuestions.add(question)) {
                items.add(FaqItem(question = question, answer = answer, category = category))
            }
        }

        if (items.isEmpty()) {
            val triggers = doc.select("a[href*=#collapse], button[data-target*=#collapse]")
            for (trigger in triggers) {
                val targetId = (trigger.attr("href").ifEmpty { trigger.attr("data-target") })
                    .substringAfter("#", "")
                if (targetId.isEmpty()) continue
                val panel = doc.getElementById(targetId) ?: continue
                val question = cleanText(trigger.text())
                val answer = cleanText(panel.text())
                if (question.isNotEmpty() && answer.isNotEmpty() && seenQuestions.add(question)) {
                    items.add(FaqItem(question = question, answer = answer, category = category))
                }
            }
        }

        return items
    }

    fun parseTurkishCurrency(raw: String): Double? {
        val cleaned = raw
            .replace("TL", "", ignoreCase = true)
            .replace("₺", "")
            .replace("\u00A0", "")
            .trim()
        if (cleaned.isEmpty()) return null

        val numericOnly = Regex("""[0-9.,-]+""").find(cleaned)?.value ?: return null
        val normalized = when {
            numericOnly.contains(',') -> numericOnly.replace(".", "").replace(',', '.')
            numericOnly.count { it == '.' } > 1 -> numericOnly.replace(".", "")
            else -> numericOnly
        }
        return normalized.toDoubleOrNull()
    }

    internal fun extractMarkersJsonArray(html: String): String? {
        val markerMatch = Regex("""var\s+markers\s*=\s*""").find(html) ?: return null
        val startIndex = html.indexOf('[', markerMatch.range.last + 1)
        if (startIndex == -1) return null

        var depth = 0
        var inString = false
        var escapeNext = false

        for (i in startIndex until html.length) {
            val ch = html[i]
            if (escapeNext) {
                escapeNext = false
                continue
            }
            if (ch == '\\' && inString) {
                escapeNext = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '[') depth++
                else if (ch == ']') {
                    depth--
                    if (depth == 0) {
                        return html.substring(startIndex, i + 1)
                    }
                }
            }
        }
        return null
    }

    private fun resolveFieldLabel(form: Element, el: Element, fallbackName: String): String {
        val id = el.id().trim()
        if (id.isNotEmpty()) {
            val forLabel = form.selectFirst("label[for=$id]")?.text()?.let(::cleanText)
            if (!forLabel.isNullOrEmpty()) return forLabel
        }
        val parentLabel = el.closest(".form-group, .mb-3, div")?.selectFirst("label")?.text()?.let(::cleanText)
        if (!parentLabel.isNullOrEmpty()) return parentLabel
        val placeholder = cleanText(el.attr("placeholder"))
        if (placeholder.isNotEmpty()) return placeholder
        return fallbackName
    }

    private fun resolveUrl(baseUrl: String, target: String): String {
        return runCatching {
            URI(baseUrl).resolve(target).toString()
        }.getOrDefault(target)
    }

    private fun extractAlertOrSwalMessage(doc: Document, html: String): String? {
        val alertSelectors = listOf(
            ".alert-danger",
            ".alert-warning",
            ".validation-summary-errors",
            ".field-validation-error",
            ".alert:not(.alert-success):not(.alert-info)",
        )
        for (selector in alertSelectors) {
            val text = cleanText(doc.select(selector).text())
            if (text.isNotEmpty()) return text
        }
        return extractSwalByType(html, isError = true)
    }

    private fun extractSwalByType(html: String, isError: Boolean): String? {
        val pattern = Regex(
            """(?:swal|Swal\.fire)\(\s*["']([^"']+)["']\s*,\s*["']([^"']+)["']\s*,\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE,
        )
        val match = pattern.find(html) ?: return null
        val title = cleanText(match.groupValues[1])
        val body = cleanText(match.groupValues[2])
        val type = match.groupValues[3].lowercase()
        val matchesType = if (isError) type in listOf("error", "warning") else type == "success"
        if (!matchesType) return null
        return listOf(title, body).filter { it.isNotEmpty() }.joinToString(": ")
    }

    private fun findPrecedingHeading(table: Element): String? {
        var prev = table.previousElementSibling()
        var steps = 0
        while (prev != null && steps < 4) {
            if (prev.tagName().lowercase() in listOf("h1", "h2", "h3", "h4", "h5", "p")) {
                val txt = cleanText(prev.text())
                if (txt.isNotEmpty()) return txt
            }
            prev = prev.previousElementSibling()
            steps++
        }
        return null
    }

    private fun cleanText(input: String): String =
        input.replace('\u00A0', ' ').replace(Regex("\\s+"), " ").trim()
}
