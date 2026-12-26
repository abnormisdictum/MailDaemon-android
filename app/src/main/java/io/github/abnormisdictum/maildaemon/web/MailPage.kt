package io.github.abnormisdictum.maildaemon.web

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.abnormisdictum.maildaemon.data.Api
import io.github.abnormisdictum.maildaemon.data.sameServer
import java.io.ByteArrayInputStream

// The server's sanitized HTML of a message in a WebView. Scripts are off, and
// the view only talks to the MailDaemon server: remote content is fetched
// through the server's proxy.

/**
 * Whether this phone has a WebView. Some minimal ROMs have none; messages
 * are then shown as text.
 */
fun webViewAvailable(context: Context): Boolean = try {
    WebSettings.getDefaultUserAgent(context)
    true
} catch (e: Exception) {
    false
}

/** The address of a message's page. Pictures from the internet are left out unless [remote]. */
fun mailPage(id: String, remote: Boolean, scrolls: Boolean): String =
    "/mail/messages/$id/html?scroll=" + (if (scrolls) "1" else "0") + if (remote) "&external=1" else ""

/** Turns off everything a message does not need. */
fun WebView.restrict() {
    settings.javaScriptEnabled = false
    settings.allowFileAccess = false
    settings.allowContentAccess = false
    settings.domStorageEnabled = false
    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
    settings.loadWithOverviewMode = true
    settings.useWideViewPort = true
    settings.setSupportMultipleWindows(false)
    // No lookups at Google (Safe Browsing): the view only loads from the server.
    settings.safeBrowsingEnabled = false
}

/** Opens a page of the server with the app's own session. */
fun WebView.open(api: Api, server: String, url: String) {
    val cookies = CookieManager.getInstance()
    cookies.setAcceptCookie(true)
    val value = api.sessionCookie ?: return loadUrl(url)
    val secure = if (server.startsWith("https://")) "; Secure" else ""
    cookies.setCookie(server, "${Api.SESSION_COOKIE}=$value; Path=/; HttpOnly$secure") { loadUrl(url) }
}

/** Everything comes from the server; anything else is refused. */
open class ServerOnlyClient(private val server: String) : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
        if (sameServer(request.url.toString(), server)) null else blocked()

    /** A plain refusal, with a body so the view can read it. */
    private fun blocked() = WebResourceResponse(
        "text/plain", "utf-8", 403, "Forbidden", emptyMap(), ByteArrayInputStream("Blocked: not the MailDaemon server.".toByteArray()),
    )
}
