package com.furki.kart38app

import com.furki.kart38app.data.network.Kart38HtmlParser
import com.furki.kart38app.domain.model.AuthResult
import com.furki.kart38app.domain.model.DynamicFieldType
import com.furki.kart38app.domain.model.DynamicFormSubmitResult
import com.furki.kart38app.domain.model.PointCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Kart38HtmlParserTest {

    @Test
    fun `parseAuthForm extracts verification token and image captcha from contact form`() {
        val html = """
            <html>
              <body>
                <form id="contact-form" method="post" action="/uye/uyelogin">
                  <input name="__RequestVerificationToken" type="hidden" value="token_login_123" />
                  <div class="captchaContainer"><img border="0" src="/captcha/image" /></div>
                  <input id="CaptchaCode" name="CaptchaCode" type="text" value="" />
                </form>
                <form id="sifre-form" method="post" action="/uye/uyesifrereset">
                  <input name="__RequestVerificationToken" type="hidden" value="token_reset_456" />
                </form>
              </body>
            </html>
        """.trimIndent()

        val loginSession = Kart38HtmlParser.parseAuthForm(html, formId = "contact-form")
        assertEquals("token_login_123", loginSession.verificationToken)
        assertTrue(loginSession.hasImageCaptcha)
        assertFalse(loginSession.hasRecaptcha)
        assertEquals("/captcha/image", loginSession.captchaUrl)

        val resetSession = Kart38HtmlParser.parseAuthForm(html, formId = "sifre-form")
        assertEquals("token_reset_456", resetSession.verificationToken)
    }

    @Test
    fun `parseLoginOutcome detects redirect success and alert failure`() {
        val success = Kart38HtmlParser.parseLoginOutcome(
            finalUrl = "https://kart38.com/onlineislem/kartlarim",
            html = "<html><body><div class='box-carddetail'></div></body></html>",
        )
        assertTrue(success is AuthResult.Success)

        val failure = Kart38HtmlParser.parseLoginOutcome(
            finalUrl = "https://kart38.com/uye-giris",
            html = "<html><body><div class='alert alert-danger'>Güvenlik kodu hatalı!</div></body></html>",
        )
        assertTrue(failure is AuthResult.Error)
        assertEquals("Güvenlik kodu hatalı!", (failure as AuthResult.Error).message)
    }

    @Test
    fun `parseCards parses card details and Turkish currency`() {
        val html = """
            <div class="box-carddetail">
              <img src="data:image/png;base64,AAAA" />
              <h4>Tam Kartım</h4>
              <h6>Kart No: <strong>0012345678</strong></h6>
              <h6>Bakiye: <strong>1.245,50 TL</strong></h6>
              <a href="/onlineislem/kartimabakiyeyukle?cardno=0012345678">Bakiye Yükle</a>
            </div>
        """.trimIndent()

        val cards = Kart38HtmlParser.parseCards(html)
        assertEquals(1, cards.size)
        val card = cards.first()
        assertEquals("Tam Kartım", card.ad)
        assertEquals("0012345678", card.kartNo)
        assertEquals("1.245,50 TL", card.bakiyeText)
        assertNotNull(card.bakiyeValue)
        assertEquals(1245.50, card.bakiyeValue!!, 0.001)
        assertEquals("AAAA", card.imageBase64)
        assertEquals("/onlineislem/kartimabakiyeyukle?cardno=0012345678", card.extraLinks["Bakiye Yükle"])
    }

    @Test
    fun `parseTariffs parses main fare table and footnotes`() {
        val html = """
            <table class="table table-striped">
              <tbody>
                <tr><td>KART TİPİ</td><td>TARİFE TİPİ</td><td>Ücret Tarifesi</td></tr>
                <tr><td>TAM</td><td>Normal</td><td>48,00 TL</td></tr>
                <tr><td>İNDİRİMLİ</td><td>Normal</td><td>27,00 TL</td></tr>
              </tbody>
            </table>
            <table class="table table-striped">
              <tbody><tr><td><br></td></tr></tbody>
            </table>
            <table class="table table-striped">
              <tbody>
                <tr><td>(I) Erken Ulaşım Tarifesi 05:00-06:45 arasındadır.</td></tr>
              </tbody>
            </table>
        """.trimIndent()

        val data = Kart38HtmlParser.parseTariffs(html, fetchedAtMillis = 1000L)
        assertEquals(2, data.rows.size)
        assertEquals("TAM", data.rows[0].cardType)
        assertEquals(48.0, data.rows[0].priceValue!!, 0.001)
        assertEquals(27.0, data.rows[1].priceValue!!, 0.001)
        assertEquals(1, data.footnotes.size)
        assertTrue(data.footnotes[0].contains("(I)"))
    }

    @Test
    fun `parseServicePoints handles bracket balanced markers JSON including brackets in strings`() {
        val html = """
            <script type="text/javascript">
                var markers = [
                    {"id":0,"Lat":"38.7110","Lng":"35.5520","firma":"15 TEMMUZ [GİRİŞ] KİOSK","adres":"15 TEMMUZ YERLEŞKESİ","kiosk":true,"googleUrl":"https://www.google.com/maps/dir//38.7110,35.5520"},
                    {"id":0,"Lat":"38.704040","Lng":"35.557219","firma":" BUĞDAYCI BAHARAT","adres":null,"kiosk":false,"googleUrl":null},
                    {"id":0,"Lat":"0","Lng":"0","firma":"INVALID","adres":null,"kiosk":false,"googleUrl":null}
                ];
            </script>
        """.trimIndent()

        val points = Kart38HtmlParser.parseServicePoints(html)
        assertEquals(2, points.size)
        assertEquals("15 TEMMUZ [GİRİŞ] KİOSK", points[0].name)
        assertEquals(PointCategory.KIOSK, points[0].category)
        assertEquals("BUĞDAYCI BAHARAT", points[1].name)
        assertEquals(PointCategory.DEALER, points[1].category)
    }

    @Test
    fun `parseOverpassStops parses bus and tram stops cleanly`() {
        val json = """
            {
              "elements": [
                {"type":"node","id":1,"lat":38.721,"lon":35.485,"tags":{"name":"Cumhuriyet Meydanı","railway":"tram_stop"}},
                {"type":"node","id":2,"lat":38.722,"lon":35.486,"tags":{"name":"Düvenönü","highway":"bus_stop","route_ref":"100;105"}}
              ]
            }
        """.trimIndent()

        val stops = Kart38HtmlParser.parseOverpassStops(json)
        assertEquals(2, stops.size)
        assertEquals(PointCategory.STOP_TRAM, stops[0].category)
        assertEquals("Cumhuriyet Meydanı", stops[0].name)
        assertEquals(PointCategory.STOP_BUS, stops[1].category)
        assertTrue(stops[1].address.contains("100;105"))
    }

    @Test
    fun `parsePhotonStops parses GeoJSON stops and deduplicates opposite platforms`() {
        val json = """
            {
              "features": [
                {
                  "geometry": {"coordinates": [35.48729, 38.72194]},
                  "properties": {"name": "Cumhuriyet Meydanı", "street": "Sivas Bulvarı", "district": "Melikgazi", "osm_value": "tram_stop"}
                },
                {
                  "geometry": {"coordinates": [35.48731, 38.72198]},
                  "properties": {"name": "Cumhuriyet Meydanı", "street": "Sivas Bulvarı", "district": "Melikgazi", "osm_value": "tram_stop"}
                },
                {
                  "geometry": {"coordinates": [35.48234, 38.72163]},
                  "properties": {"name": "Hastane Caddesi 2", "district": "Kocasinan", "osm_value": "bus_stop"}
                }
              ]
            }
        """.trimIndent()

        val stops = Kart38HtmlParser.parsePhotonStops(json, PointCategory.STOP_BUS)
        assertEquals(2, stops.size)
        assertEquals(PointCategory.STOP_TRAM, stops[0].category)
        assertEquals("Cumhuriyet Meydanı", stops[0].name)
        assertTrue(stops[0].address.contains("Melikgazi"))
        assertEquals(PointCategory.STOP_BUS, stops[1].category)
        assertEquals("Hastane Caddesi 2", stops[1].name)
    }

    @Test
    fun `parseDynamicForm and parseDynamicSubmitOutcome handle card registration and 3DS redirects`() {
        val html = """
            <html>
              <head><title>Kart Tanımlama | Kart38</title></head>
              <body>
                <section class="content">
                  <form method="post" action="/kart-tanimlama">
                    <input type="hidden" name="__RequestVerificationToken" value="tok_123" />
                    <label for="kartNo">Kart Numarası</label>
                    <input id="kartNo" name="kartno" type="text" required placeholder="00..." />
                    <label for="kartTip">Kart Türü</label>
                    <select id="kartTip" name="karttip">
                      <option value="1" selected>Tam</option>
                      <option value="2">İndirimli</option>
                    </select>
                    <img src="/captcha/image" />
                    <input name="CaptchaCode" type="text" />
                  </form>
                </section>
              </body>
            </html>
        """.trimIndent()

        val page = Kart38HtmlParser.parseDynamicForm(html, "https://kart38.com/kart-tanimlama")
        assertEquals("https://kart38.com/kart-tanimlama", page.actionUrl)
        assertEquals("tok_123", page.hiddenFields["__RequestVerificationToken"])
        assertEquals(2, page.visibleFields.size)
        assertEquals(DynamicFieldType.NUMBER, page.visibleFields[0].type)
        assertEquals(DynamicFieldType.SELECT, page.visibleFields[1].type)
        assertTrue(page.hasImageCaptcha)

        val external = Kart38HtmlParser.parseDynamicSubmitOutcome(
            finalUrl = "https://3dsecure.examplebank.com.tr/acs",
            html = "<html></html>",
        )
        assertTrue(external is DynamicFormSubmitResult.ExternalRedirect)

        val success = Kart38HtmlParser.parseDynamicSubmitOutcome(
            finalUrl = "https://kart38.com/kart-tanimlama",
            html = "<div class='alert alert-success'>Kart başarıyla tanımlandı.</div>",
        )
        assertTrue(success is DynamicFormSubmitResult.Success)
    }

    @Test
    fun `parseCardHistory parses credit and debit transaction rows and filter form`() {
        val html = """
            <html>
              <body>
                <form method="post" action="/kart-hareketleri">
                  <input type="hidden" name="__RequestVerificationToken" value="tok_hist" />
                  <label for="kartSelect">Kart Seç</label>
                  <select id="kartSelect" name="kartno">
                    <option value="001234">Tam Kart</option>
                  </select>
                </form>
                <table class="table">
                  <thead>
                    <tr><th>Tarih</th><th>İşlem Türü</th><th>Açıklama</th><th>Tutar</th><th>Kalan Bakiye</th></tr>
                  </thead>
                  <tbody>
                    <tr><td>05.12.2026 08:15</td><td>Biniş</td><td>Cumhuriyet Tramvay</td><td>-27,00 TL</td><td>123,00 TL</td></tr>
                    <tr><td>04.12.2026 19:40</td><td>Online Dolum</td><td>Kredi Kartı Yükleme</td><td>+150,00 TL</td><td>150,00 TL</td></tr>
                  </tbody>
                </table>
              </body>
            </html>
        """.trimIndent()

        val page = Kart38HtmlParser.parseCardHistory(html, "https://kart38.com/kart-hareketleri")
        assertNotNull(page.filterForm)
        assertEquals(2, page.transactions.size)
        assertFalse(page.transactions[0].isCredit)
        assertEquals("Cumhuriyet Tramvay", page.transactions[0].description)
        assertEquals("123,00 TL", page.transactions[0].balanceAfterText)
        assertTrue(page.transactions[1].isCredit)
        assertEquals("+150,00 TL", page.transactions[1].amountText)
    }

    @Test
    fun `parseCardHistory returns empty when tbody is empty and extracts ajax call params`() {
        val emptyTableHtml = """
            <div id="tabloaciklama">
              <table id="example" class="table table-striped table-bordered">
                <thead>
                  <tr><th>TARİH</th><th>İŞLEM</th><th>İŞLEM DETAY</th><th>TUTAR</th><th>BAKİYE</th></tr>
                </thead>
                <tbody id="tbody"></tbody>
              </table>
            </div>
            <script>
              $.ajax({
                url: '/OnlineIslem/GetKartHareket',
                type: 'POST',
                data: { kartNo: $('#kart').val(), baslangic: $('#b').val(), bitis: $('#s').val() }
              });
            </script>
        """.trimIndent()

        val emptyPage = Kart38HtmlParser.parseCardHistory(emptyTableHtml, "https://kart38.com/kart-hareketleri")
        assertTrue(emptyPage.transactions.isEmpty())
        assertEquals(1, emptyPage.ajaxCalls.size)
        assertEquals("https://kart38.com/OnlineIslem/GetKartHareket", emptyPage.ajaxCalls[0].url)
        assertEquals(listOf("kartNo", "baslangic", "bitis"), emptyPage.ajaxCalls[0].paramNames)
    }

    @Test
    fun `parseCardHistory and fragment parser handle real kart38 tbody rows and US dates`() {
        val realRows = """
            <tr><td>12/2/2026 5:35:57 PM</td><td>İlk Biniş (Vizesi Dolan)</td><td>*** Nolu Hat</td><td>48 ₺</td><td>1.65 ₺ </td></tr>
            <tr><td>12/2/2026 5:29:08 PM</td><td>Yükleme</td><td>1038010010 Nolu Gise Para Yukleme</td><td>20 ₺</td><td>49.65 ₺ </td></tr>
        """.trimIndent()

        val txs = Kart38HtmlParser.parseCardHistoryFragment(realRows, "https://kart38.com/OnlineIslem/GetKartHareket")
        assertEquals(2, txs.size)
        assertEquals("02.12.2026 17:35", txs[0].dateText)
        assertEquals("İlk Biniş (Vizesi Dolan)", txs[0].type)
        assertEquals("*** Nolu Hat", txs[0].description)
        assertFalse(txs[0].isCredit)
        assertEquals(48.0, txs[0].amountValue!!, 0.001)

        assertEquals("02.12.2026 17:29", txs[1].dateText)
        assertTrue(txs[1].isCredit)
        assertEquals("1038010010 Nolu Gise Para Yukleme", txs[1].description)
        assertEquals(20.0, txs[1].amountValue!!, 0.001)
    }

    @Test
    fun `parseCardHistory discovers ajax endpoints and parses non-table list rows`() {
        val html = """
            <html>
              <body>
                <div class="list-group">
                  <div class="list-group-item">05.12.2026 09:10 T1 Tramvay -27,00 TL 100,00 TL</div>
                </div>
                <script>
                  $.ajax({ url: '/onlineislem/gethareketler', type: 'POST' });
                </script>
              </body>
            </html>
        """.trimIndent()

        val page = Kart38HtmlParser.parseCardHistory(html, "https://kart38.com/kart-hareketleri")
        assertEquals(1, page.transactions.size)
        assertEquals("05.12.2026 09:10", page.transactions[0].dateText)
        assertEquals("-27,00 TL", page.transactions[0].amountText)
        assertEquals("100,00 TL", page.transactions[0].balanceAfterText)
        assertTrue(page.ajaxCalls.any { it.url == "https://kart38.com/onlineislem/gethareketler" })
    }

    @Test
    fun `parseCardHistoryJson parses DataTables object and plain array`() {
        val dtJson = """
            {
              "data": [
                {"tarih": "05.12.2026 14:20", "aciklama": "Belsin Tramvay", "islemTuru": "Biniş", "tutar": "-27,00 TL", "kalanBakiye": "73,00 TL"},
                {"tarih": "04.12.2026 11:00", "aciklama": "Online Yükleme", "islemTuru": "Dolum", "tutar": "+100,00 TL", "kalanBakiye": "100,00 TL"}
              ]
            }
        """.trimIndent()
        val dtTx = Kart38HtmlParser.parseCardHistoryJson(dtJson)
        assertEquals(2, dtTx.size)
        assertFalse(dtTx[0].isCredit)
        assertEquals("Belsin Tramvay", dtTx[0].description)
        assertTrue(dtTx[1].isCredit)

        val arrJson = """
            [{"date": "03.12.2026", "description": "100 Otobüs", "amount": "-48,00 TL", "balance": "52,00 TL"}]
        """.trimIndent()
        val arrTx = Kart38HtmlParser.parseCardHistoryJson(arrJson)
        assertEquals(1, arrTx.size)
        assertEquals("100 Otobüs", arrTx[0].description)
    }

    @Test
    fun `parseFaq extracts accordion questions and answers`() {
        val html = """
            <div class="card">
              <div class="card-header">Kart38 nedir?</div>
              <div class="card-body">Kayseri şehir içi ulaşım kartıdır.</div>
            </div>
        """.trimIndent()

        val items = Kart38HtmlParser.parseFaq(html, category = "Genel Sorular")
        assertEquals(1, items.size)
        assertEquals("Kart38 nedir?", items[0].question)
        assertEquals("Kayseri şehir içi ulaşım kartıdır.", items[0].answer)
    }
}
