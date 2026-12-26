package com.v2ray.ang.ui.mobile.main.component

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import android.view.View
import com.v2ray.ang.R
import com.v2ray.ang.firevpn.FireVpnVpnService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun FireVpnTab(
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    bottomInset: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current.applicationContext
    var state by remember { mutableStateOf(FireVpnVpnService.STATE_READY) }
    var address by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var dashboardUrl by remember { mutableStateOf("") }
    var isLoadingDashboard by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action != FireVpnVpnService.ACTION_STATE) return
                val nextState = intent.getStringExtra(FireVpnVpnService.EXTRA_STATE) ?: state
                state = nextState
                if (nextState == FireVpnVpnService.STATE_STOPPED || nextState == FireVpnVpnService.STATE_STARTING) {
                    address = ""
                    dashboardUrl = ""
                } else {
                    address = intent.getStringExtra(FireVpnVpnService.EXTRA_ADDRESS) ?: address
                }
                error = intent.getStringExtra(FireVpnVpnService.EXTRA_ERROR).orEmpty()
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(FireVpnVpnService.ACTION_STATE),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        ContextCompat.startForegroundService(
            context,
            Intent(context, FireVpnVpnService::class.java).setAction(FireVpnVpnService.ACTION_INIT)
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    LaunchedEffect(address) {
        if (address.isBlank()) return@LaunchedEffect
        isLoadingDashboard = true
        dashboardUrl = runCatching { withContext(Dispatchers.IO) { createDashboardLoginUrl(context, address) } }
            .onFailure { error = it.message ?: "The FireVPN dashboard could not be opened" }
            .getOrDefault("")
        isLoadingDashboard = false
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = bottomInset + 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.firevpn_logo),
                contentDescription = "FireVPN logo",
                modifier = Modifier.size(46.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text("FireVPN", style = MaterialTheme.typography.titleLarge)
                Text("Arman VPN Client · GPL-3.0 · independent of Mozilla", style = MaterialTheme.typography.labelSmall)
            }
            if (state == FireVpnVpnService.STATE_CONNECTED) {
                OutlinedButton(onClick = onDisconnect) { Text("Disconnect") }
            } else {
                Button(
                    onClick = onConnect,
                    enabled = state != FireVpnVpnService.STATE_STARTING &&
                        state != FireVpnVpnService.STATE_CONNECTING &&
                        state != FireVpnVpnService.STATE_STOPPING
                ) {
                    Text(
                        when (state) {
                            FireVpnVpnService.STATE_STARTING -> "Preparing…"
                            FireVpnVpnService.STATE_CONNECTING -> "Connecting…"
                            else -> "Connect"
                        }
                    )
                }
            }
        }
        if (error.isNotBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
            ) {
                Text(error, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(12.dp))
            }
        }
        if (dashboardUrl.isBlank()) {
            val unavailable = state == FireVpnVpnService.STATE_ERROR || error.isNotBlank()
            Column(
                modifier = Modifier.fillMaxSize().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (!unavailable) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                }
                Text(
                    when {
                        unavailable -> "FireVPN dashboard is unavailable"
                        state == FireVpnVpnService.STATE_STOPPED -> "FireVPN is stopped. Tap Connect to start it."
                        isLoadingDashboard -> "Opening FireVPN dashboard…"
                        state == FireVpnVpnService.STATE_STARTING -> "Preparing FireVPN…"
                        else -> "Starting FireVPN core…"
                    }
                )
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                        visibility = View.INVISIBLE
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                                !isLocalDashboardUrl(request.url, address)

                            override fun onPageFinished(view: WebView, url: String) {
                                super.onPageFinished(view, url)
                                // The upstream web button changes only its Go daemon state, not
                                // Android's VpnService. Keep the page hidden until native controls
                                // are the only visible way to change VPN power.
                                view.evaluateJavascript(
                                    "(function(){var p=document.getElementById('power');if(p)p.remove();})();",
                                ) { view.visibility = View.VISIBLE }
                            }
                        }
                        tag = ""
                    }
                },
                update = { webView ->
                    if (webView.tag != dashboardUrl) {
                        webView.tag = dashboardUrl
                        webView.visibility = View.INVISIBLE
                        webView.loadUrl(dashboardUrl)
                    }
                }
            )
        }
    }
}

private fun createDashboardLoginUrl(context: Context, address: String): String {
    require(address.matches(Regex("127\\.0\\.0\\.1:[0-9]{1,5}"))) { "FireVPN returned an invalid local dashboard address" }
    val tokenFile = File(context.filesDir, "firevpn/local-api.token")
    val token = tokenFile.readText().trim()
    require(token.isNotBlank()) { "FireVPN's local dashboard token is missing" }
    val connection = (URL("http://$address/api/session/link").openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = 5_000
        readTimeout = 5_000
        doOutput = true
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("X-Local-Token", token)
    }
    try {
        connection.outputStream.use { it.write("{}".toByteArray(Charsets.UTF_8)) }
        check(connection.responseCode in 200..299) { "FireVPN dashboard returned HTTP ${connection.responseCode}" }
        val payload = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val path = payload.getString("path")
        require(path.startsWith("/app/login/") && !path.contains("..")) { "FireVPN returned an invalid sign-in path" }
        return "http://$address$path"
    } finally {
        connection.disconnect()
    }
}

private fun isLocalDashboardUrl(uri: Uri, address: String): Boolean =
    uri.scheme == "http" && uri.host == "127.0.0.1" && uri.port == address.substringAfterLast(':').toIntOrNull()
