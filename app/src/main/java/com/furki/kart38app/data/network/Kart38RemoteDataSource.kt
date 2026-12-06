package com.furki.kart38app.data.network

import com.furki.kart38app.domain.model.AjaxCallSpec
import com.furki.kart38app.domain.model.AuthFormSession
import com.furki.kart38app.domain.model.AuthResult
import com.furki.kart38app.domain.model.CardHistoryPage
import com.furki.kart38app.domain.model.DynamicFormPage
import com.furki.kart38app.domain.model.DynamicFormSubmitResult
import com.furki.kart38app.domain.model.FaqItem
import com.furki.kart38app.domain.model.KartModel
import com.furki.kart38app.domain.model.PointCategory
import com.furki.kart38app.domain.model.ServicePoint
import com.furki.kart38app.domain.model.TariffData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

class SessionExpiredException(message: String = "Oturum süresi doldu, lütfen tekrar giriş yapın.") :
    IOException(message)

class Kart38RemoteDataSource(
    private val cookieJar: Kart38CookieJar,
) {
    private val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "tr-TR,tr;q=0.9,en-US;q=0.8,en;q=0.7")
                .build()
            chain.proceed(request)
        }
        .build()

    private val publicGeoClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun fetchLoginFormAndCaptcha(): Pair<AuthFormSession, ByteArray> = withContext(Dispatchers.IO) {
        val html = getHtml("$BASE_URL/uye-giris").second
        val session = Kart38HtmlParser.parseAuthForm(html, formId = "contact-form")
        val captchaBytes = if (session.hasImageCaptcha) {
            fetchCaptchaBytes(session.captchaUrl)
        } else {
            ByteArray(0)
        }
        session to captchaBytes
    }

    suspend fun fetchResetFormAndCaptcha(): Pair<AuthFormSession, ByteArray> = withContext(Dispatchers.IO) {
        val html = getHtml("$BASE_URL/uye-giris").second
        val session = Kart38HtmlParser.parseAuthForm(html, formId = "sifre-form")
        val captchaBytes = if (session.hasImageCaptcha) {
            fetchCaptchaBytes(session.captchaUrl)
        } else {
            ByteArray(0)
        }
        session to captchaBytes
    }

    suspend fun fetchRegisterFormAndCaptcha(): Pair<AuthFormSession, ByteArray> = withContext(Dispatchers.IO) {
        val html = getHtml("$BASE_URL/uye-ol").second
        val session = Kart38HtmlParser.parseAuthForm(html, formId = "contact-form")
        val captchaBytes = if (session.hasImageCaptcha) {
            fetchCaptchaBytes(session.captchaUrl)
        } else {
            ByteArray(0)
        }
        session to captchaBytes
    }

    suspend fun refreshCaptcha(captchaPath: String = "/captcha/image"): ByteArray =
        withContext(Dispatchers.IO) {
            fetchCaptchaBytes(captchaPath)
        }

    suspend fun login(
        verificationToken: String,
        email: String,
        password: String,
        captchaCode: String,
    ): AuthResult = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("__RequestVerificationToken", verificationToken)
            .add("email", email)
            .add("sifre", password)
            .add("CaptchaCode", captchaCode)
            .add("botkontrol", "0")
            .add("login", "")
            .build()

        val (finalUrl, html) = postForm("$BASE_URL/uye/uyelogin", body, referer = "$BASE_URL/uye-giris")
        Kart38HtmlParser.parseLoginOutcome(finalUrl, html)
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
    ): AuthResult = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("__RequestVerificationToken", verificationToken)
            .add("botkontrol", "1")
            .add("isim", firstName)
            .add("soyisim", lastName)
            .add("tcno", tcNo)
            .add("email", email)
            .add("gsm", gsm)
            .add("sifre", password)
            .add("sifret", password)
            .add("kvkk", "1")
            .add("CaptchaCode", captchaCode)
            .build()

        val (finalUrl, html) = postForm("$BASE_URL/uye/uyekayit", body, referer = "$BASE_URL/uye-ol")
        Kart38HtmlParser.parseRegisterOrResetOutcome(
            finalUrl = finalUrl,
            html = html,
            defaultSuccessMessage = "Kayıt işlemi tamamlandı. Giriş yapabilirsiniz.",
            defaultErrorMessage = "Kayıt tamamlanamadı. Bilgileri ve güvenlik kodunu kontrol edin.",
        )
    }

    suspend fun requestPasswordReset(
        verificationToken: String,
        gsm: String,
        captchaCode: String,
    ): AuthResult = withContext(Dispatchers.IO) {
        val body = FormBody.Builder()
            .add("__RequestVerificationToken", verificationToken)
            .add("reset-type", "sms")
            .add("gsm", gsm)
            .add("CaptchaCode", captchaCode)
            .add("resetsifre", "")
            .build()

        val (finalUrl, html) = postForm("$BASE_URL/uye/uyesifrereset", body, referer = "$BASE_URL/uye-giris")
        Kart38HtmlParser.parseRegisterOrResetOutcome(
            finalUrl = finalUrl,
            html = html,
            defaultSuccessMessage = "Şifre yenileme SMS'i gönderildi.",
            defaultErrorMessage = "Şifre yenileme isteği başarısız oldu. GSM ve güvenlik kodunu kontrol edin.",
        )
    }

    suspend fun fetchCards(): List<KartModel> = withContext(Dispatchers.IO) {
        val (finalUrl, html) = getHtml("$BASE_URL/onlineislem/kartlarim", isAuthenticatedEndpoint = true)
        val lowerUrl = finalUrl.lowercase()
        if (lowerUrl.contains("uye-giris") || lowerUrl.contains("uyegiris")) {
            throw SessionExpiredException()
        }
        val cards = Kart38HtmlParser.parseCards(html)
        if (cards.isEmpty() && html.contains("uyelogin", ignoreCase = true)) {
            throw SessionExpiredException()
        }
        cards
    }

    suspend fun fetchDynamicForm(url: String): Pair<DynamicFormPage, ByteArray> = withContext(Dispatchers.IO) {
        val (finalUrl, html) = getHtml(url, isAuthenticatedEndpoint = true)
        val lowerUrl = finalUrl.lowercase()
        if (lowerUrl.contains("uye-giris") || lowerUrl.contains("uyegiris")) {
            throw SessionExpiredException()
        }
        val page = Kart38HtmlParser.parseDynamicForm(html, finalUrl)
        val captchaBytes = if (page.hasImageCaptcha) {
            fetchCaptchaBytes(page.captchaUrl)
        } else {
            ByteArray(0)
        }
        page to captchaBytes
    }

    suspend fun submitDynamicForm(
        page: DynamicFormPage,
        fieldValues: Map<String, String>,
        captchaCode: String,
    ): DynamicFormSubmitResult = withContext(Dispatchers.IO) {
        val mergedFields = linkedMapOf<String, String>()
        mergedFields.putAll(page.hiddenFields)
        page.visibleFields.forEach { field ->
            val currentVal = fieldValues[field.name] ?: field.value
            mergedFields[field.name] = currentVal
        }
        if (page.hasImageCaptcha) {
            mergedFields["CaptchaCode"] = captchaCode
        }

        val (finalUrl, html) = if (page.method.equals("GET", ignoreCase = true)) {
            val baseHttp = page.actionUrl.toHttpUrlOrNull()
                ?: throw IOException("Geçersiz form adresi: ${page.actionUrl}")
            val urlBuilder = baseHttp.newBuilder()
            mergedFields.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
            getHtml(urlBuilder.build().toString(), isAuthenticatedEndpoint = true)
        } else {
            val bodyBuilder = FormBody.Builder()
            mergedFields.forEach { (k, v) -> bodyBuilder.add(k, v) }
            postForm(
                url = page.actionUrl,
                formBody = bodyBuilder.build(),
                referer = page.sourceUrl,
                isAuthenticatedEndpoint = true,
            )
        }

        if (finalUrl.lowercase().contains("uye-giris") || finalUrl.lowercase().contains("uyegiris")) {
            throw SessionExpiredException()
        }

        val result = Kart38HtmlParser.parseDynamicSubmitOutcome(finalUrl, html)
        if (result is DynamicFormSubmitResult.NextForm && result.page.hasImageCaptcha) {
            val bytes = fetchCaptchaBytes(result.page.captchaUrl)
            result.copy(captchaBytes = bytes)
        } else {
            result
        }
    }

    suspend fun fetchCardHistory(
        url: String = "$BASE_URL/kart-hareketleri",
        cardNo: String = "",
    ): Pair<CardHistoryPage, ByteArray> =
        withContext(Dispatchers.IO) {
            val resolvedUrl = if (url.startsWith("http")) url else "$BASE_URL$url"
            val (finalUrl, html) = getHtml(resolvedUrl, isAuthenticatedEndpoint = true)
            val lowerUrl = finalUrl.lowercase()
            if (lowerUrl.contains("uye-giris") || lowerUrl.contains("uyegiris")) {
                throw SessionExpiredException()
            }
            var parsed = Kart38HtmlParser.parseCardHistory(html, finalUrl)

            if (parsed.transactions.isEmpty() && parsed.ajaxCalls.isNotEmpty()) {
                val token = parsed.filterForm?.hiddenFields?.get("__RequestVerificationToken").orEmpty()
                for (spec in parsed.ajaxCalls.take(3)) {
                    val ajaxTx = tryFetchHistoryAjax(spec, cardNo, token, finalUrl)
                    if (ajaxTx.isNotEmpty()) {
                        parsed = parsed.copy(transactions = ajaxTx)
                        break
                    }
                }
            }

            if (parsed.transactions.isEmpty()) {
                val form = parsed.filterForm
                if (form != null && !form.hasImageCaptcha && form.visibleFields.isNotEmpty()) {
                    val autoValues = buildAutoFilterValues(form, cardNo)
                    val (submittedPage, _) = submitCardHistoryFilterInternal(form, autoValues, "")
                    if (submittedPage.transactions.isNotEmpty()) {
                        parsed = submittedPage
                    }
                }
            }

            val captchaBytes = if (parsed.filterForm?.hasImageCaptcha == true) {
                fetchCaptchaBytes(parsed.filterForm.captchaUrl)
            } else {
                ByteArray(0)
            }
            parsed to captchaBytes
        }

    suspend fun submitCardHistoryFilter(
        form: DynamicFormPage,
        fieldValues: Map<String, String>,
        captchaCode: String,
    ): Pair<CardHistoryPage, ByteArray> = withContext(Dispatchers.IO) {
        submitCardHistoryFilterInternal(form, fieldValues, captchaCode)
    }

    private fun submitCardHistoryFilterInternal(
        form: DynamicFormPage,
        fieldValues: Map<String, String>,
        captchaCode: String,
    ): Pair<CardHistoryPage, ByteArray> {
        val mergedFields = linkedMapOf<String, String>()
        mergedFields.putAll(form.hiddenFields)
        form.visibleFields.forEach { field ->
            mergedFields[field.name] = fieldValues[field.name] ?: field.value
        }
        if (form.hasImageCaptcha) {
            mergedFields["CaptchaCode"] = captchaCode
        }

        val (finalUrl, html) = if (form.method.equals("GET", ignoreCase = true)) {
            val baseHttp = form.actionUrl.toHttpUrlOrNull()
                ?: throw IOException("Geçersiz form adresi: ${form.actionUrl}")
            val urlBuilder = baseHttp.newBuilder()
            mergedFields.forEach { (k, v) -> urlBuilder.addQueryParameter(k, v) }
            getHtml(urlBuilder.build().toString(), isAuthenticatedEndpoint = true)
        } else {
            val bodyBuilder = FormBody.Builder()
            mergedFields.forEach { (k, v) -> bodyBuilder.add(k, v) }
            postForm(
                url = form.actionUrl,
                formBody = bodyBuilder.build(),
                referer = form.sourceUrl,
                isAuthenticatedEndpoint = true,
            )
        }

        if (finalUrl.lowercase().contains("uye-giris") || finalUrl.lowercase().contains("uyegiris")) {
            throw SessionExpiredException()
        }

        val parsed = Kart38HtmlParser.parseCardHistory(html, finalUrl)
        val captchaBytes = if (parsed.filterForm?.hasImageCaptcha == true) {
            fetchCaptchaBytes(parsed.filterForm.captchaUrl)
        } else {
            ByteArray(0)
        }
        return parsed to captchaBytes
    }

    private fun tryFetchHistoryAjax(
        spec: AjaxCallSpec,
        cardNo: String,
        verificationToken: String,
        referer: String,
    ): List<com.furki.kart38app.domain.model.CardTransaction> {
        val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        val end = LocalDate.now().format(formatter)
        val start = LocalDate.now().minusDays(30).format(formatter)

        val paramMap = linkedMapOf<String, String>()
        if (spec.paramNames.isNotEmpty()) {
            for (name in spec.paramNames) {
                val lower = name.lowercase()
                val value = when {
                    lower.contains("token") -> verificationToken
                    lower.contains("kart") || lower.contains("card") -> cardNo
                    lower.contains("bas") || lower.contains("start") || lower.contains("ilk") -> start
                    lower.contains("bit") || lower.contains("end") || lower.contains("son") -> end
                    lower.contains("tarih") || lower.contains("date") -> end
                    else -> ""
                }
                paramMap[name] = value
            }
        } else {
            if (verificationToken.isNotEmpty()) {
                paramMap["__RequestVerificationToken"] = verificationToken
            }
            if (cardNo.isNotEmpty()) {
                paramMap["cardno"] = cardNo
                paramMap["kartno"] = cardNo
                paramMap["cardNo"] = cardNo
                paramMap["kartNo"] = cardNo
            }
            paramMap["startDate"] = start
            paramMap["endDate"] = end
            paramMap["baslangicTarihi"] = start
            paramMap["bitisTarihi"] = end
        }

        val attempts = buildList {
            add(spec.method to spec.isJson)
            if (spec.method == "POST") {
                add("POST" to !spec.isJson)
                add("GET" to false)
            } else {
                add("POST" to false)
                add("POST" to true)
            }
        }.distinct()

        for ((method, asJson) in attempts) {
            val result = executeHistoryAjaxAttempt(
                endpoint = spec.url,
                method = method,
                asJson = asJson,
                params = paramMap,
                referer = referer,
            )
            if (result.isNotEmpty()) return result
        }
        return emptyList()
    }

    private fun executeHistoryAjaxAttempt(
        endpoint: String,
        method: String,
        asJson: Boolean,
        params: Map<String, String>,
        referer: String,
    ): List<com.furki.kart38app.domain.model.CardTransaction> {
        return runCatching {
            val requestBuilder = Request.Builder()
                .header("Referer", referer)
                .header("Origin", BASE_URL)
                .header("X-Requested-With", "XMLHttpRequest")

            if (method.equals("GET", ignoreCase = true)) {
                val baseHttp = endpoint.toHttpUrlOrNull() ?: return emptyList()
                val urlBuilder = baseHttp.newBuilder()
                params.forEach { (k, v) -> if (v.isNotEmpty()) urlBuilder.addQueryParameter(k, v) }
                requestBuilder.url(urlBuilder.build()).get()
            } else if (asJson) {
                val jsonObj = JSONObject()
                params.forEach { (k, v) -> jsonObj.put(k, v) }
                val reqBody = jsonObj.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
                requestBuilder.url(endpoint).post(reqBody)
            } else {
                val formBuilder = FormBody.Builder()
                params.forEach { (k, v) -> formBuilder.add(k, v) }
                requestBuilder.url(endpoint).post(formBuilder.build())
            }

            client.newCall(requestBuilder.build()).execute().use { response ->
                val text = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    Kart38HtmlParser.parseCardHistoryFragment(text, endpoint)
                } else {
                    emptyList()
                }
            }
        }.getOrElse { emptyList() }
    }

    private fun buildAutoFilterValues(
        form: DynamicFormPage,
        cardNo: String,
    ): Map<String, String> {
        val formatter = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        val today = LocalDate.now().format(formatter)
        val monthAgo = LocalDate.now().minusDays(30).format(formatter)

        return form.visibleFields.associate { field ->
            val nameLower = field.name.lowercase()
            val labelLower = field.label.lowercase()
            val resolved = when {
                cardNo.isNotEmpty() && (nameLower.contains("kart") || nameLower.contains("card") || labelLower.contains("kart")) -> {
                    field.options.firstOrNull {
                        it.first.contains(cardNo) || it.second.contains(cardNo)
                    }?.first ?: if (field.options.isEmpty()) cardNo else field.value
                }
                field.value.isBlank() && (nameLower.contains("bas") || nameLower.contains("start") || nameLower.contains("ilk") || labelLower.contains("başlangıç")) ->
                    monthAgo
                field.value.isBlank() && (nameLower.contains("bit") || nameLower.contains("end") || nameLower.contains("son") || labelLower.contains("bitiş")) ->
                    today
                field.value.isBlank() && (nameLower.contains("tarih") || nameLower.contains("date")) ->
                    today
                else -> field.value
            }
            field.name to resolved
        }
    }

    suspend fun fetchTariffs(): TariffData = withContext(Dispatchers.IO) {
        val (_, html) = getHtml("$BASE_URL/tarifeler")
        Kart38HtmlParser.parseTariffs(html)
    }

    suspend fun fetchServicePoints(): List<ServicePoint> = withContext(Dispatchers.IO) {
        val (_, html) = getHtml("$BASE_URL/islem-merkezi")
        Kart38HtmlParser.parseServicePoints(html)
    }

    suspend fun fetchNearbyTransitStops(lat: Double, lng: Double): List<ServicePoint> =
        coroutineScope {
            val busDeferred = async(Dispatchers.IO) {
                fetchPhotonCategory(lat, lng, radiusKm = 2.5, osmTag = "highway:bus_stop", PointCategory.STOP_BUS)
            }
            val tramDeferred = async(Dispatchers.IO) {
                fetchPhotonCategory(lat, lng, radiusKm = 5.0, osmTag = "railway:tram_stop", PointCategory.STOP_TRAM)
            }
            val busStops = busDeferred.await()
            val tramStops = tramDeferred.await()
            if (busStops.isEmpty() && tramStops.isEmpty()) {
                throw IOException("Durak verisi alınamadı.")
            }
            tramStops + busStops
        }

    private fun fetchPhotonCategory(
        lat: Double,
        lng: Double,
        radiusKm: Double,
        osmTag: String,
        category: PointCategory,
    ): List<ServicePoint> {
        val url = String.format(
            Locale.US,
            "https://photon.komoot.io/reverse?lat=%.6f&lon=%.6f&radius=%.1f&limit=50&osm_tag=%s",
            lat, lng, radiusKm, osmTag,
        )
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Kart38AndroidApp/2.0")
            .get()
            .build()
        return runCatching {
            publicGeoClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return emptyList()
                val payload = response.body?.string().orEmpty()
                Kart38HtmlParser.parsePhotonStops(payload, category)
            }
        }.getOrElse { emptyList() }
    }

    suspend fun fetchGuides(): List<FaqItem> = withContext(Dispatchers.IO) {
        val (_, yardimHtml) = getHtml("$BASE_URL/yardim")
        val (_, abonmanHtml) = getHtml("$BASE_URL/abonman-kullanim")
        val general = Kart38HtmlParser.parseFaq(yardimHtml, category = "Genel Sorular")
        val subscription = Kart38HtmlParser.parseFaq(abonmanHtml, category = "Abonman Kullanımı")
        general + subscription
    }

    private fun fetchCaptchaBytes(captchaPath: String): ByteArray {
        val cleanPath = captchaPath.substringBefore('?').ifEmpty { "/captcha/image" }
        val absolute = if (cleanPath.startsWith("http")) cleanPath else "$BASE_URL$cleanPath"
        val url = "$absolute?r=${System.currentTimeMillis()}"
        val request = Request.Builder()
            .url(url)
            .header("Referer", "$BASE_URL/uye-giris")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Güvenlik kodu görseli yüklenemedi (HTTP ${response.code})")
            }
            return response.body?.bytes() ?: ByteArray(0)
        }
    }

    private fun getHtml(
        url: String,
        isAuthenticatedEndpoint: Boolean = false,
    ): Pair<String, String> {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (isAuthRedirectOrExpired(response, isAuthenticatedEndpoint)) {
                throw SessionExpiredException()
            }
            if (!response.isSuccessful) {
                throw IOException("Sunucu hatası: HTTP ${response.code}")
            }
            val finalUrl = response.request.url.toString()
            val body = response.body?.string().orEmpty()
            return finalUrl to body
        }
    }

    private fun postForm(
        url: String,
        formBody: FormBody,
        referer: String,
        isAuthenticatedEndpoint: Boolean = false,
    ): Pair<String, String> {
        val request = Request.Builder()
            .url(url)
            .header("Referer", referer)
            .header("Origin", BASE_URL)
            .post(formBody)
            .build()
        client.newCall(request).execute().use { response ->
            if (isAuthRedirectOrExpired(response, isAuthenticatedEndpoint)) {
                throw SessionExpiredException()
            }
            if (!response.isSuccessful && response.code !in 300..399) {
                throw IOException("İstek başarısız: HTTP ${response.code}")
            }
            val finalUrl = response.request.url.toString()
            val body = response.body?.string().orEmpty()
            return finalUrl to body
        }
    }

    private fun isAuthRedirectOrExpired(
        response: Response,
        isAuthenticatedEndpoint: Boolean,
    ): Boolean {
        if (!isAuthenticatedEndpoint) return false
        var cursor: Response? = response
        while (cursor != null) {
            val url = cursor.request.url.toString().lowercase()
            val location = cursor.header("Location")?.lowercase().orEmpty()
            if (url.contains("uyegiris") ||
                url.contains("uye-giris") ||
                location.contains("uyegiris") ||
                location.contains("uye-giris")
            ) {
                return true
            }
            cursor = cursor.priorResponse
        }
        if (isAuthenticatedEndpoint) {
            val finalUrl = response.request.url.toString().lowercase()
            if (response.code == 404 || finalUrl.contains("/error/pagenotfound")) {
                return true
            }
        }
        return false
    }

    companion object {
        const val BASE_URL = "https://kart38.com"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
