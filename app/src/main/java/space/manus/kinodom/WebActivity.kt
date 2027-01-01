package space.manus.kinodom

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient

class WebActivity : Activity() {
    private var web: WebView? = null
    private var handedOff = false
    private var capture = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = intent.getStringExtra("url").orEmpty()
        val title = intent.getStringExtra("title").orEmpty()
        capture = intent.getBooleanExtra("capture", false)
        if (page.isBlank()) {
            finish()
            return
        }
        val view = WebView(this)
        web = view
        val s = view.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.mediaPlaybackRequiresUserGesture = false
        s.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        s.userAgentString = "Mozilla/5.0 (Linux; Android 12; SHIELD Android TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        view.setBackgroundColor(0xFF000000.toInt())
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url?.toString().orEmpty()
                if (capture && !handedOff && (url.contains(".m3u8", true) || url.contains(".mp4", true))) {
                    handedOff = true
                    runOnUiThread {
                        startActivity(Intent(this@WebActivity, PlayerActivity::class.java).apply {
                            putExtra("url", url)
                            putExtra("title", title.ifBlank { "Камера" })
                        })
                        finish()
                    }
                }
                return super.shouldInterceptRequest(view, request)
            }
        }
        setContentView(view)
        view.loadUrl(page)
        view.requestFocus()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val w = web
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (w != null && w.canGoBack()) {
                w.goBack()
                return true
            }
            finish()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {
        web?.destroy()
        web = null
        super.onDestroy()
    }
}
