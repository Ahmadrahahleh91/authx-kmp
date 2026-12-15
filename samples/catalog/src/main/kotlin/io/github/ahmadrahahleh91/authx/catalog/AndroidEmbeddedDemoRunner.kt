package io.github.ahmadrahahleh91.authx.catalog

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.webkit.*
import io.github.ahmadrahahleh91.authx.catalog.embedded.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/** Public demo only. No token or credential leaves this host except to Duende over TLS. */
internal class AndroidEmbeddedDemoRunner(private val context: Context) : EmbeddedDemoRunner {
    private val fixture = EmbeddedDemoFixture
    private val main = Handler(Looper.getMainLooper())
    private var view: WebView? = null
    private var pending: EmbeddedDemoCallback? = null
    private var verifier = ""
    private var state = ""
    private var submitted = false
    private var exchanging = false
    private fun base64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    private fun random() = base64(ByteArray(32).also { SecureRandom().nextBytes(it) })
    private fun trusted(uri: Uri) = uri.scheme == "https" && uri.host == "demo.duendesoftware.com" && uri.port in listOf(-1,443) && uri.userInfo == null
    private fun isCallback(uri: Uri) = uri.scheme == "http" && uri.host == "127.0.0.1" && uri.port == 7890 && uri.path == "/" && uri.userInfo == null && uri.fragment == null
    private fun login(uri: Uri) = trusted(uri) && uri.path?.trimEnd('/')?.lowercase() in setOf("/account/login", "/account/login/index")

    @SuppressLint("SetJavaScriptEnabled")
    override fun start(username: String, password: String, callback: EmbeddedDemoCallback) {
        cancel()
        if (!fixture.accepts(username, password)) { callback.complete("denied"); return }
        verifier = random(); state = random(); submitted = false; exchanging = false
        val challenge = base64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
        val authorize = Uri.parse("${fixture.origin}/connect/authorize").buildUpon()
            .appendQueryParameter("client_id", fixture.clientId)
            .appendQueryParameter("redirect_uri", fixture.redirectUri)
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("scope", fixture.scopes)
            .appendQueryParameter("state", state)
            .appendQueryParameter("code_challenge", challenge)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("prompt", "login").build()
        val web = WebView(context)
        view = web; pending = callback
        web.settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false; allowContentAccess = false
            domStorageEnabled = false; cacheMode = WebSettings.LOAD_NO_CACHE
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            javaScriptCanOpenWindowsAutomatically = false; setSupportMultipleWindows(false)
        }
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(w: WebView, request: WebResourceRequest): Boolean {
                if (view !== w || pending == null) return true
                val uri = request.url
                if (request.isForMainFrame && isCallback(uri)) { handleCallback(w, uri); return true }
                if (!trusted(uri)) { if (request.isForMainFrame) finish(w, "provider_page"); return true }
                return false
            }
            override fun shouldInterceptRequest(w: WebView, request: WebResourceRequest): WebResourceResponse? =
                if (trusted(request.url)) null else WebResourceResponse("text/plain", "UTF-8", java.io.ByteArrayInputStream(byteArrayOf()))
            override fun onPageFinished(w: WebView, url: String) {
                if (view !== w || pending == null || exchanging || w.url != url) return
                val uri = Uri.parse(url)
                if (isCallback(uri)) { handleCallback(w, uri); return }
                if (login(uri)) {
                    if (submitted) { finish(w, "provider_page"); return }
                    submitted = true
                    w.evaluateJavascript(fixture.script) { result ->
                        if (view === w && !exchanging && result != "\"submitted\"") finish(w, "provider_page")
                    }
                } else if (!trusted(uri) || !(uri.path.orEmpty().startsWith("/connect/authorize", true))) {
                    finish(w, "provider_page")
                }
            }
            override fun onReceivedError(w: WebView, request: WebResourceRequest, error: WebResourceError) {
                if (request.isForMainFrame && !exchanging) finish(w, "failed")
            }
            override fun onReceivedHttpError(w: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                if (request.isForMainFrame && !exchanging) finish(w, "provider_page")
            }
        }
        web.loadUrl(authorize.toString())
    }
    private fun handleCallback(w: WebView, uri: Uri) {
        if (view !== w || exchanging || pending == null) return
        if (uri.getQueryParameters("state").singleOrNull() != state) { finish(w, "invalid_redirect"); return }
        if (uri.getQueryParameter("error") != null) {
            finish(w, if (uri.getQueryParameter("error") == "invalid_scope") "invalid_scope" else "provider_page"); return
        }
        val code = uri.getQueryParameters("code").singleOrNull()?.takeIf { it.isNotBlank() }
        if (!submitted || code == null) { finish(w, "invalid_redirect"); return }
        exchanging = true
        val secret = verifier
        verifier = ""; state = ""
        Thread {
            val result = exchangeAndTest(code, secret)
            main.post { finish(w, result) }
        }.start()
    }
    private fun connection(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false; connectTimeout = 12_000; readTimeout = 12_000; useCaches = false
    }
    private fun exchangeAndTest(code: String, secret: String): String {
        val token = try {
            val conn = connection(fixture.tokenEndpoint)
            try {
                conn.requestMethod = "POST"; conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                val body = mapOf("grant_type" to "authorization_code", "client_id" to fixture.clientId, "redirect_uri" to fixture.redirectUri, "code" to code, "code_verifier" to secret)
                    .entries.joinToString("&") { (k,v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                if (conn.responseCode != 200) return "token_failed"
                JSONObject(conn.inputStream.bufferedReader().use { it.readText() }).let {
                    if (!it.optString("token_type").equals("Bearer", true)) return "token_failed"
                    it.optString("access_token").takeIf(String::isNotBlank) ?: return "token_failed"
                }
            } finally { conn.disconnect() }
        } catch (_: Exception) { return "token_failed" }
        return try {
            val conn = connection(fixture.apiEndpoint)
            try { conn.setRequestProperty("Authorization", "Bearer $token"); if (conn.responseCode == 200) "accepted" else "api_failed" }
            finally { conn.disconnect() }
        } catch (_: Exception) { "api_failed" }
    }
    private fun finish(w: WebView, result: String) {
        if (view !== w) return
        val callback = pending ?: return
        pending = null
        // Avoid destroying a WebView inside its navigation callback.
        main.post { if (view === w) { cancel(); callback.complete(result) } }
    }
    override fun cancel() {
        pending = null; verifier = ""; state = ""; exchanging = false; submitted = false
        val old = view ?: return
        view = null; old.stopLoading(); old.webViewClient = WebViewClient(); old.destroy()
    }
}
