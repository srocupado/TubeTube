package org.schabi.newpipe.account

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.schabi.newpipe.R
import org.schabi.newpipe.tunnel.WebViewTunnel

/**
 * Google sign-in page in a WebView (through the privacy tunnel). Once YouTube has the session
 * cookies, they are copied to [YoutubeAccount] and removed from the WebView.
 */
class AccountLoginActivity : AppCompatActivity() {
    private lateinit var webView: WebView

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setTitle(R.string.account_login)
        webView = WebView(this)
        setContentView(webView)

        CookieManager.getInstance().setAcceptCookie(true)
        webView.settings.javaScriptEnabled = true
        webView.settings.domStorageEnabled = true
        // Google refuses to sign in "embedded" browsers: present a plain mobile Chrome
        webView.settings.userAgentString = webView.settings.userAgentString
            .replace("; wv", "")
            .replace(Regex("Version/[0-9.]+ "), "")
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = false

            override fun onPageFinished(view: WebView, url: String) {
                checkSignedIn()
            }
        }

        WebViewTunnel.protect(
            { webView.loadUrl(LOGIN_URL) },
            {
                Toast.makeText(this, R.string.tunnel_webview_refused, Toast.LENGTH_LONG).show()
                finish()
            }
        )
    }

    private fun checkSignedIn() {
        val cookieHeader = CookieManager.getInstance().getCookie("https://www.youtube.com") ?: return
        if (YoutubeAccount.save(this, cookieHeader)) {
            // the app keeps its own copy: leave nothing signed in inside WebViews
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
            Toast.makeText(this, R.string.account_login_done, Toast.LENGTH_LONG).show()
            setResult(RESULT_OK)
            finish()
        }
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        private const val LOGIN_URL = "https://accounts.google.com/ServiceLogin?service=youtube" +
            "&passive=true&continue=https%3A%2F%2Fwww.youtube.com%2F"
    }
}
