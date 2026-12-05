package com.splinteredapex.calmdojo.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.splinteredapex.calmdojo.Graph
import com.splinteredapex.calmdojo.data.DojoApi
import kotlinx.coroutines.launch

private const val HOME = "https://home.classdojo.com"
private val parentIdRe = Regex("/api/parent/([0-9a-f]{24})")
private val idSegment = Regex("/[0-9a-f]{24}")

private fun wipeWebSession() {
    CookieManager.getInstance().removeAllCookies(null)
    CookieManager.getInstance().flush()
    WebStorage.getInstance().deleteAllData()
}

@SuppressLint("SetJavaScriptEnabled")
private fun WebView.configure() {
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.userAgentString = DojoApi.USER_AGENT
    settings.loadWithOverviewMode = true
    settings.useWideViewPort = true
    CookieManager.getInstance().setAcceptCookie(true)
    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
}

/** Records which /api/ paths the official web app calls (ids masked), for the Diagnostics screen. */
private fun noteApiCall(url: String, sink: MutableSet<String>) {
    if (!url.contains("classdojo.com/api/")) return
    sink += url.substringAfter("classdojo.com").substringBefore('?').replace(idSegment, "/{id}")
}

/**
 * Sign-in happens on ClassDojo's own page, so email/password, one-time codes and 2FA all work.
 * Once the web app starts calling parent APIs we copy the session cookies into the encrypted
 * vault, then wipe the WebView's own copy.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf(0f) }
    var status by remember { mutableStateOf<String?>(null) }
    var finished by remember { mutableStateOf(false) }
    val discovered = remember { java.util.concurrent.ConcurrentHashMap.newKeySet<String>() }

    fun tryCapture(parentId: String?) {
        if (finished) return
        val cookies = CookieManager.getInstance().getCookie(HOME) ?: return
        finished = true
        status = "Checking your session…"
        scope.launch {
            val repo = Graph.repo
            repo.vault.replaceAll(cookies)
            if (parentId != null) Graph.settings.parentId = parentId
            val ok = runCatching { repo.feed(null) }.isSuccess
            if (ok) {
                repo.recordDiscovered(discovered)
                wipeWebSession()
                onDone()
            } else {
                repo.vault.clear()
                finished = false
                status = "Not signed in yet. Finish signing in, then tap Done."
            }
        }
    }

    DisposableEffect(Unit) { wipeWebSession(); onDispose { } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Sign in to ClassDojo") },
                actions = { TextButton(onClick = { tryCapture(Graph.settings.parentId) }) { Text("Done") } }
            )
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (progress in 0.01f..0.99f) LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
            status?.let {
                Text(it, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        configure()
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(view: WebView, p: Int) { progress = p / 100f }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                val url = request.url.toString()
                                noteApiCall(url, discovered)
                                parentIdRe.find(url)?.groupValues?.get(1)?.let { pid ->
                                    view.post {
                                        Graph.settings.parentId = pid
                                        tryCapture(pid)
                                    }
                                }
                                return null
                            }
                            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {}
                        }
                        loadUrl(DojoApi.LOGIN_URL)
                    }
                }
            )
        }
    }
}

/**
 * The full ClassDojo website, for anything this app doesn't show natively yet (messages, events).
 * The session is loaded from the vault on open and wiped from the WebView on close.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebFallbackScreen(onBack: () -> Unit) {
    var webView by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableStateOf(0f) }
    val discovered = remember { java.util.concurrent.ConcurrentHashMap.newKeySet<String>() }

    DisposableEffect(Unit) {
        val cm = CookieManager.getInstance()
        Graph.vault.cookies().forEach { (k, v) -> cm.setCookie(HOME, "$k=$v; Domain=.classdojo.com; Path=/; Secure") }
        cm.flush()
        onDispose {
            // Keep any refreshed session cookies, then remove the WebView's plaintext copy.
            cm.getCookie(HOME)?.let { fresh ->
                Graph.vault.merge(fresh.split(";").map { it.trim() })
            }
            Graph.repo.recordDiscovered(discovered)
            wipeWebSession()
        }
    }

    fun back() { val w = webView; if (w != null && w.canGoBack()) w.goBack() else onBack() }
    BackHandler { back() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("ClassDojo website") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close") } }
            )
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        configure()
                        webChromeClient = object : android.webkit.WebChromeClient() {
                            override fun onProgressChanged(view: WebView, p: Int) { progress = p / 100f }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                noteApiCall(request.url.toString(), discovered); return null
                            }
                        }
                        loadUrl("$HOME/")
                        webView = this
                    }
                }
            )
            if (progress in 0.01f..0.99f) LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
        }
    }
}
