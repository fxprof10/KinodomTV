package space.manus.kinodom

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import org.json.JSONObject

class MainActivity : Activity() {
    private lateinit var web: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        web = WebView(this)
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        s.allowFileAccess = true
        s.allowContentAccess = true
        @Suppress("DEPRECATION")
        s.allowUniversalAccessFromFileURLs = true
        s.userAgentString = "Mozilla/5.0 (Linux; Android 12; SHIELD Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36 KinodomTV/2.2"
        web.setBackgroundColor(0xFF080B12.toInt())
        web.isFocusable = true
        web.isFocusableInTouchMode = true
        web.addJavascriptInterface(Bridge(), "Native")
        setContentView(web)
        web.loadUrl("file:///android_asset/index.html")
        web.requestFocus()
    }

    private inner class Bridge {
        @JavascriptInterface
        fun postMessage(raw: String) {
            runOnUiThread {
                try {
                    val o = JSONObject(raw)
                    val type = o.optString("type")
                    when (type) {
                        "play" -> {
                            val urls = o.optJSONArray("urls")
                            val url = urls?.optString(0).orEmpty()
                            if (url.isBlank()) return@runOnUiThread
                            startActivity(Intent(this@MainActivity, PlayerActivity::class.java).apply {
                                putExtra("url", url)
                                putExtra("title", o.optString("title"))
                            })
                        }
                        "web", "external" -> {
                            val url = o.optString("url")
                            if (url.isBlank()) return@runOnUiThread
                            startActivity(Intent(this@MainActivity, WebActivity::class.java).apply {
                                putExtra("url", url)
                                putExtra("title", o.optString("title"))
                                putExtra("capture", type == "web")
                            })
                        }
                    }
                } catch (_: Exception) {
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
            web.evaluateJavascript("appBack()") { result ->
                if (result == "false") finish()
            }
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
