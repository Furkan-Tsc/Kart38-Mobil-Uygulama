package com.furki.kart38app

import android.graphics.BitmapFactory
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import kotlinx.coroutines.*
import org.jsoup.Jsoup

data class KartModel(
    val ad: String,
    val kartNo: String,
    val bakiye: String,
    val resim: android.graphics.Bitmap?
)

class MainActivity : AppCompatActivity() {

    private lateinit var layoutLoginForm: View
    private lateinit var layoutDashboard: View
    private lateinit var webView: WebView
    private lateinit var kartContainer: LinearLayout
    private lateinit var progressBar: ProgressBar
    private lateinit var cbRemember: CheckBox
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText

    private var currentEmail = ""
    private var currentPassword = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        layoutLoginForm = findViewById(R.id.layoutLoginForm)
        layoutDashboard = findViewById(R.id.layoutDashboard)
        webView = findViewById(R.id.webView)
        kartContainer = findViewById(R.id.kartContainer)
        progressBar = findViewById(R.id.progressBar)
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        cbRemember = findViewById(R.id.cbRemember)

        setupWebView()
        fillFormIfRemembered()
        setupButtons()
    }

    private fun setupWebView() {
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptCookie(true)

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                progressBar.visibility = View.GONE
                if (url == null) return

                if (url.contains("uye-giris")) {
                    val js = """
                    document.querySelector("#contact-form input[name='email']").value = '$currentEmail';
                    document.querySelector("#contact-form input[name='sifre']").value = '$currentPassword';
                """
                    view?.evaluateJavascript(js, null)
                    Toast.makeText(this@MainActivity, "Captcha'yı doğrulayıp giriş yapın", Toast.LENGTH_LONG).show()
                }
                
                if (url.contains("/onlineislem") &&
                    !url.contains("uye-giris") &&
                    !url.contains("kartimabakiyeyukle") &&
                    !url.contains("kartimaabonmanyukle")
                ) {

                    CookieManager.getInstance().flush()
                    showDashboardState()
                    fetchCardsData()
                }
            }
        }
    }

    private fun fillFormIfRemembered() {
        val prefs = getSharedPreferences("user_prefs", MODE_PRIVATE)
        val remember = prefs.getBoolean("remember", false)

        if (remember) {
            etEmail.setText(prefs.getString("email", ""))
            etPassword.setText(prefs.getString("password", ""))
            cbRemember.isChecked = true
        }

        // login ekranını göster
        showLoginState()
    }

    private fun setupButtons() {
        findViewById<Button>(R.id.btnLogin).setOnClickListener {
            currentEmail = etEmail.text.toString().trim()
            currentPassword = etPassword.text.toString().trim()
            val isRemember = cbRemember.isChecked

            if (currentEmail.isEmpty() || currentPassword.isEmpty()) {
                Toast.makeText(this, "Bilgileri giriniz", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val editor = getSharedPreferences("user_prefs", MODE_PRIVATE).edit()
            if (isRemember) {
                editor.putString("email", currentEmail)
                editor.putString("password", currentPassword)
                editor.putBoolean("remember", true)
            } else {
                editor.clear()
            }
            editor.apply()
            startWebLogin()
        }

        findViewById<Button>(R.id.btnRegister).setOnClickListener {
            openGenericWebUrl("https://kart38.com/uye-ol")
        }

        findViewById<Button>(R.id.btnLogout).setOnClickListener {
            CookieManager.getInstance().removeAllCookies(null) // çerezleri sil
            showLoginState()
            fillFormIfRemembered()
        }

        findViewById<View>(R.id.btnKartTanimla).setOnClickListener {
            openGenericWebUrl("https://kart38.com/kart-tanimlama")
        }
    }

    private fun showLoginState() {
        layoutLoginForm.visibility = View.VISIBLE
        layoutDashboard.visibility = View.GONE
        webView.visibility = View.GONE
    }

    private fun showDashboardState() {
        layoutLoginForm.visibility = View.GONE
        layoutDashboard.visibility = View.VISIBLE
        webView.visibility = View.GONE
        findViewById<TextView>(R.id.tvUserEmail).text = currentEmail
    }

    private fun showWebViewState() {
        layoutLoginForm.visibility = View.GONE
        layoutDashboard.visibility = View.GONE
        webView.visibility = View.VISIBLE
        progressBar.visibility = View.VISIBLE
    }

    private fun startWebLogin() {
        showWebViewState()
        webView.loadUrl("https://kart38.com/uye-giris")
    }

    private fun openGenericWebUrl(url: String) {
        showWebViewState()
        webView.loadUrl(url)
    }

    private fun fetchCardsData() {
        progressBar.visibility = View.VISIBLE

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val cookies = CookieManager.getInstance().getCookie("https://kart38.com")
                if (cookies.isNullOrEmpty()) {
                    withContext(Dispatchers.Main) {
                        showLoginState()
                        Toast.makeText(this@MainActivity, "Çerez bulunamadı", Toast.LENGTH_SHORT).show()
                    }
                    return@launch
                }

                val doc = Jsoup.connect("https://kart38.com/onlineislem/kartlarim")
                    .header("Cookie", cookies)
                    .timeout(10000).get()

                if (doc.title().contains("Giriş Yap")) {
                    withContext(Dispatchers.Main) {
                        startWebLogin()
                    }
                    return@launch
                }

                val kartlar = doc.select(".box-carddetail")
                val modelList = mutableListOf<KartModel>()

                for (kart in kartlar) {
                    val ad = kart.select("h4").text()
                    val no = kart.select("h6:contains(Kart No) strong").text()
                    val bakiye = kart.select("h6:contains(Bakiye) strong").text()

                    val base64 = kart.select("img").attr("src").substringAfter("base64,", "")
                    val bitmap = if (base64.isNotEmpty()) {
                        val bytes = Base64.decode(base64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    } else null

                    modelList.add(KartModel(ad, no, bakiye, bitmap))
                }

                withContext(Dispatchers.Main) {
                    renderCards(modelList)
                    progressBar.visibility = View.GONE
                }

            } catch (e: Exception) {
                Log.e("KART38", "Hata: ${e.message}")
                withContext(Dispatchers.Main) { progressBar.visibility = View.GONE }
            }
        }
    }

    private fun renderCards(list: List<KartModel>) {
        kartContainer.removeAllViews()
        list.forEach { kart ->
            val view = LayoutInflater.from(this).inflate(R.layout.kart_item, kartContainer, false)

            view.findViewById<ImageView>(R.id.ivResim).setImageBitmap(kart.resim)
            view.findViewById<TextView>(R.id.tvAd).text = kart.ad
            view.findViewById<TextView>(R.id.tvKartNo).text = "Kart No: ${kart.kartNo}"
            view.findViewById<TextView>(R.id.tvBakiye).text = kart.bakiye

            view.findViewById<Button>(R.id.btnParaYukle).setOnClickListener {
                openGenericWebUrl("https://kart38.com/onlineislem/kartimabakiyeyukle?cardbin=${kart.kartNo}&cardno=${kart.kartNo}")
            }
            view.findViewById<Button>(R.id.btnAbonmanYukle).setOnClickListener {
                openGenericWebUrl("https://kart38.com/onlineislem/kartimaabonmanyukle?cardbin=${kart.kartNo}&cardno=${kart.kartNo}")
            }

            kartContainer.addView(view)
        }
    }

    override fun onBackPressed() {
        if (webView.visibility == View.VISIBLE) {
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                // webviewden sonraki gidilecek ekran seçimi
                if (layoutDashboard.visibility == View.GONE && currentEmail.isNotEmpty() && !webView.url.toString().contains("uye-giris")) {
                    showDashboardState()
                } else {
                    showLoginState()
                }
            }
        } else if (layoutDashboard.visibility == View.VISIBLE) {
            // ya login yada çıkış
            super.onBackPressed()
        } else {
            super.onBackPressed()
        }
    }
}