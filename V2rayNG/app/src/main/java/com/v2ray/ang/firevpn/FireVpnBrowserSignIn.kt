package com.v2ray.ang.firevpn

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebMessageCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewRenderProcess
import androidx.webkit.WebViewRenderProcessClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.Executor
import kotlin.coroutines.resume

private const val FIREVPN_LOGIN_ORIGIN = "https://accounts.firefox.com"
private const val FIREVPN_RENDERER_UNRESPONSIVE_MESSAGE =
    "The sign-in page is temporarily unresponsive. Wait briefly or reload the page to continue."
private const val FIREVPN_LOGIN_USER_AGENT =
    "Mozilla/5.0 (Android 14; Mobile; rv:145.0) Gecko/145.0 Firefox/145.0"

internal data class FireVpnWebChannelResult(
    val replyScript: String? = null,
    val email: String? = null,
    val sessionToken: String? = null,
)

/**
 * The provider's own Firefox Accounts page is shown in a restricted WebView. Only its WebChannel
 * session notification reaches the native API; the full upstream dashboard is never loaded here.
 */
@Composable
internal fun FireVpnBrowserSignIn(
    address: String,
    email: String = "",
    onCancel: () -> Unit,
    onComplete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember(context, address) { FireVpnDashboardApi(context, address) }
    val proxyOpened = remember { mutableStateOf(false) }
    val proxyApplied = remember { mutableStateOf(false) }
    val webViewRef = remember { mutableStateOf<WebView?>(null) }

    var webReady by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var pageError by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf("") }
    var signInState by remember { mutableStateOf<FireVpnSignInState?>(null) }
    var signInId by remember { mutableStateOf("") }
    var submittedToken by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var answering by remember { mutableStateOf(false) }
    var pollRevision by remember { mutableIntStateOf(0) }
    var webViewGeneration by remember { mutableIntStateOf(0) }
    var rendererCrashed by remember { mutableStateOf(false) }
    var rendererUnresponsive by remember { mutableStateOf(false) }

    LaunchedEffect(address) {
        localError = ""
        try {
            val proxyAddress = withContext(Dispatchers.IO) { api.openBrowserSignInProxy() }
            proxyOpened.value = true
            if (WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
                proxyApplied.value = applyFireVpnWebViewProxy(context, proxyAddress)
            }
            if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER) ||
                !WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)
            ) {
                throw IllegalStateException(
                    "This Android System WebView cannot safely host the in-app sign-in. Update System WebView and try again.",
                )
            }
            webReady = true
        } catch (error: Exception) {
            localError = error.message ?: "The in-app sign-in could not be prepared"
        }
    }

    LaunchedEffect(signInId, pollRevision) {
        val id = signInId
        if (id.isBlank()) return@LaunchedEffect
        while (isActive) {
            try {
                val current = withContext(Dispatchers.IO) { api.loadSignInState(id) }
                signInState = current
                if (current.isFinished) {
                    if (current.step == "done") {
                        if (current.accountId.isNotBlank()) {
                            onComplete(current.accountId)
                        } else {
                            localError = "Sign-in completed, but the service did not confirm an account identifier. Refresh Accounts to verify the result."
                        }
                    }
                    return@LaunchedEffect
                }
                if (current.needsAnswer) return@LaunchedEffect
            } catch (error: Exception) {
                localError = error.message ?: "The sign-in status could not be checked"
            }
            delay(1_000)
        }
    }

    DisposableEffect(api) {
        onDispose {
            runCatching { webViewRef.value?.stopLoading() }
            webViewRef.value = null
            scope.launch {
                if (proxyApplied.value) runCatching { clearFireVpnWebViewProxy(context) }
                if (proxyOpened.value) runCatching { withContext(Dispatchers.IO) { api.closeBrowserSignInProxy() } }
            }
            val currentId = signInId
            if (currentId.isNotBlank() && signInState?.isFinished != true) {
                scope.launch { runCatching { withContext(Dispatchers.IO) { api.cancelSignIn(currentId) } } }
            }
        }
    }

    val channel = remember(api) { FireVpnFxaWebChannel() }
    val onWebChannelMessage: (WebMessageCompat, androidx.webkit.JavaScriptReplyProxy, Boolean) -> Unit =
        { message, replyProxy, isMainFrame ->
            if (isMainFrame) {
                val result = channel.handle(message.data.orEmpty())
                result.replyScript?.let(replyProxy::postMessage)
                val token = result.sessionToken
                val email = result.email
                if (!token.isNullOrBlank() && !email.isNullOrBlank() && token != submittedToken) {
                    submittedToken = token
                    scope.launch {
                        val previous = signInId
                        if (previous.isNotBlank()) {
                            runCatching { withContext(Dispatchers.IO) { api.cancelSignIn(previous) } }
                        }
                        try {
                            val started = withContext(Dispatchers.IO) { api.startBrowserSignIn(email, token) }
                            signInState = started
                            signInId = started.id
                            answer = ""
                            localError = ""
                            pollRevision++
                        } catch (error: Exception) {
                            localError = error.message ?: "The account sign-in could not be started"
                        }
                    }
                }
            }
        }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onCancel) { Text("Back") }
            Column(Modifier.weight(1f)) {
                Text("Add account", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Create an account or sign in here; verification stays inside AXNG.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (localError.isNotBlank()) {
            SignInMessageCard(message = localError, isError = true)
        }

        if (!webReady) {
            Row(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator()
            }
        } else {
            if (rendererCrashed) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    SignInMessageCard(
                        message = pageError.ifBlank { "The sign-in page stopped unexpectedly. Retry to continue." },
                        isError = true,
                    )
                    Button(
                        onClick = {
                            pageError = ""
                            loading = true
                            rendererCrashed = false
                            webViewGeneration++
                        },
                    ) {
                        Text("Retry sign-in")
                    }
                }
            } else {
                if (loading && pageError.isBlank()) {
                    androidx.compose.material3.LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                if (pageError.isNotBlank()) {
                    SignInMessageCard(message = pageError, isError = true)
                    OutlinedButton(
                        onClick = {
                            pageError = ""
                            loading = true
                            rendererUnresponsive = false
                            webViewGeneration++
                        },
                    ) {
                        Text("Reload sign-in")
                    }
                }
                key(webViewGeneration) {
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = { viewContext ->
                            WebView(viewContext).apply {
                                webViewRef.value = this
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                settings.setSupportMultipleWindows(false)
                                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                settings.userAgentString = FIREVPN_LOGIN_USER_AGENT
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) settings.safeBrowsingEnabled = true
                                if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)) {
                                    WebViewCompat.setWebViewRenderProcessClient(
                                        this,
                                        ContextCompat.getMainExecutor(viewContext),
                                        object : WebViewRenderProcessClient() {
                                            override fun onRenderProcessUnresponsive(
                                                view: WebView,
                                                renderer: WebViewRenderProcess?,
                                            ) {
                                                if (webViewRef.value === view) {
                                                    rendererUnresponsive = true
                                                    loading = false
                                                    pageError = FIREVPN_RENDERER_UNRESPONSIVE_MESSAGE
                                                }
                                            }

                                            override fun onRenderProcessResponsive(
                                                view: WebView,
                                                renderer: WebViewRenderProcess?,
                                            ) {
                                                if (webViewRef.value === view) {
                                                    rendererUnresponsive = false
                                                    if (pageError == FIREVPN_RENDERER_UNRESPONSIVE_MESSAGE) {
                                                        pageError = ""
                                                    }
                                                }
                                            }
                                        },
                                    )
                                }

                                WebViewCompat.addDocumentStartJavaScript(
                                    this,
                                    FireVpnFxaWebChannel.hookScript(),
                                    setOf(FIREVPN_LOGIN_ORIGIN),
                                )
                                WebViewCompat.addWebMessageListener(
                                    this,
                                    "AxngFxa",
                                    setOf(FIREVPN_LOGIN_ORIGIN),
                                ) { _, message, sourceOrigin, isMainFrame, replyProxy ->
                                    if (sourceOrigin.scheme == "https" && sourceOrigin.host == "accounts.firefox.com") {
                                        onWebChannelMessage(message, replyProxy, isMainFrame)
                                    }
                                }
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        if (!request.isForMainFrame) return false
                                        if (isAllowedFireVpnLoginUrl(request.url.toString())) return false
                                        loading = false
                                        pageError = "This sign-in page tried to leave the secure account site. The navigation was blocked."
                                        return true
                                    }

                                    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                                        loading = true
                                        pageError = ""
                                        rendererUnresponsive = false
                                    }

                                    override fun onPageFinished(view: WebView, url: String?) {
                                        loading = false
                                        if (url != null && isAllowedFireVpnLoginUrl(url)) {
                                            pageError = ""
                                        }
                                    }

                                    override fun onReceivedError(
                                        view: WebView,
                                        request: WebResourceRequest,
                                        error: WebResourceError,
                                    ) {
                                        if (request.isForMainFrame) {
                                            loading = false
                                            pageError = "The account sign-in page could not be loaded. Check your connection and retry."
                                        }
                                    }

                                    override fun onRenderProcessGone(
                                        view: WebView,
                                        detail: RenderProcessGoneDetail,
                                    ): Boolean {
                                        if (webViewRef.value === view) webViewRef.value = null
                                        loading = false
                                        rendererUnresponsive = false
                                        pageError = "The sign-in page stopped unexpectedly. Retry to continue."
                                        rendererCrashed = true
                                        return true
                                    }
                                }
                                loadUrl(fireVpnLoginUrl(email))
                            }
                        },
                        onRelease = { view ->
                            runCatching { view.stopLoading() }
                            runCatching { view.removeAllViews() }
                            runCatching { view.destroy() }
                            if (webViewRef.value === view) webViewRef.value = null
                        },
                    )
                }
            }
        }

        val current = signInState
        if (current != null && current.needsAnswer) {
            SignInChallengeCard(
                state = current,
                answer = answer,
                answering = answering,
                onAnswerChange = { answer = it },
                onSubmit = {
                    if (answer.isNotBlank() && !answering) {
                        answering = true
                        scope.launch {
                            try {
                                val updated = withContext(Dispatchers.IO) { api.answerSignIn(current.id, answer) }
                                signInState = updated
                                answer = ""
                                pollRevision++
                            } catch (error: Exception) {
                                localError = error.message ?: "The verification response could not be sent"
                            } finally {
                                answering = false
                            }
                        }
                    }
                },
            )
        } else if (current != null && !current.isFinished) {
            SignInMessageCard(
                message = current.message.ifBlank { "Waiting for the account sign-in to be confirmed…" },
                isError = false,
            )
        } else if (current?.step == "failed") {
            SignInMessageCard(
                message = current.error.ifBlank { current.message.ifBlank { "Sign-in could not be completed. Try again." } },
                isError = true,
            )
        } else if (current?.step == "cancelled") {
            SignInMessageCard(message = "Sign-in was cancelled.", isError = true)
        }
    }
}

@Composable
internal fun SignInChallengeCard(
    state: FireVpnSignInState,
    answer: String,
    answering: Boolean,
    onAnswerChange: (String) -> Unit,
    onSubmit: () -> Unit,
) {
    val image = remember(state.captcha) {
        runCatching {
            val encoded = state.captcha.substringAfter("base64,", "")
            if (encoded.isBlank()) null else BitmapFactory.decodeByteArray(
                android.util.Base64.decode(encoded, android.util.Base64.DEFAULT),
                0,
                android.util.Base64.decode(encoded, android.util.Base64.DEFAULT).size,
            )?.asImageBitmap()
        }.getOrNull()
    }
    val prompt = when (state.step) {
        "need_email_code" -> "Enter the verification code sent to your email."
        "need_totp" -> "Enter the current code from your authenticator."
        "need_unblock_code" -> "Enter the account recovery code."
        "need_captcha" -> "Enter the characters shown in the image."
        else -> state.message.ifBlank { "Complete the verification step." }
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(prompt, style = MaterialTheme.typography.bodyMedium)
            if (image != null) Image(image, contentDescription = "Verification image", modifier = Modifier.heightIn(max = 96.dp))
            if (state.error.isNotBlank()) {
                Text(state.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = answer,
                    onValueChange = onAnswerChange,
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Verification") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                Button(onClick = onSubmit, enabled = answer.isNotBlank() && !answering) {
                    if (answering) CircularProgressIndicator(Modifier.size(18.dp)) else Text("Submit")
                }
            }
        }
    }
}

@Composable
internal fun SignInMessageCard(message: String, isError: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = if (isError) colors.errorContainer else colors.surfaceContainerHigh,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            message,
            color = if (isError) colors.onErrorContainer else colors.onSurface,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

internal class FireVpnFxaWebChannel {
    private var lastToken = ""

    fun handle(raw: String): FireVpnWebChannelResult {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return FireVpnWebChannelResult()
        if (root.optString("kind") != "webchannel") return FireVpnWebChannelResult()
        val detail = root.optJSONObject("detail") ?: return FireVpnWebChannelResult()
        val id = detail.optString("id").takeIf { it.isNotBlank() } ?: return FireVpnWebChannelResult()
        val message = detail.optJSONObject("message") ?: return FireVpnWebChannelResult()
        val command = message.optString("command")
        val messageId = message.opt("messageId") ?: JSONObject.NULL
        val response = when (command) {
            "fxaccounts:fxa_status" -> JSONObject()
                .put("capabilities", JSONObject())
                .put("signedInUser", JSONObject.NULL)
            "fxaccounts:can_link_account" -> JSONObject().put("ok", true)
            else -> null
        }
        val script = response?.let {
            "window.__axngReply(${JSONObject.quote(id)}, ${jsValue(messageId)}, ${JSONObject.quote(command)}, $it);"
        }
        if (command != "fxaccounts:login" && command != "fxaccounts:oauth_login") {
            return FireVpnWebChannelResult(replyScript = script)
        }
        val data = message.optJSONObject("data") ?: return FireVpnWebChannelResult(replyScript = script)
        val token = data.optString("sessionToken").ifBlank { data.optString("token") }
        if (!isValidFireVpnSessionToken(token) || token == lastToken) {
            return FireVpnWebChannelResult(replyScript = script)
        }
        lastToken = token
        return FireVpnWebChannelResult(
            replyScript = script,
            email = data.optString("email").takeIf { it.isNotBlank() },
            sessionToken = token,
        )
    }

    companion object {
        fun hookScript(): String = """
            (function () {
              if (window.__axngFxaHooked) return;
              window.__axngFxaHooked = true;
              var send = function (o) { try { window.AxngFxa.postMessage(JSON.stringify(o)); } catch (e) {} };
              var onChannel = function (e) {
                var d = e.detail;
                if (typeof d === 'string') { try { d = JSON.parse(d); } catch (e) { return; } }
                if (d && d.message) send({ kind: 'webchannel', detail: d });
              };
              window.addEventListener('WebChannelMessageToChrome', onChannel);
              document.addEventListener('WebChannelMessageToChrome', onChannel);
              window.__axngReply = function (id, messageId, command, data) {
                var detail = { id: id, message: { messageId: messageId, command: command, data: data } };
                window.dispatchEvent(new CustomEvent('WebChannelMessageToContent', { detail: detail }));
                document.dispatchEvent(new CustomEvent('WebChannelMessageToContent', { detail: detail }));
              };
            })();
        """.trimIndent()
    }
}

private fun jsValue(value: Any): String = when (value) {
    JSONObject.NULL -> "null"
    is String -> JSONObject.quote(value)
    is Number, is Boolean -> value.toString()
    else -> "null"
}

internal fun fireVpnLoginUrl(email: String = ""): String = Uri.Builder()
    .scheme("https")
    .authority("accounts.firefox.com")
    .appendQueryParameter("context", "fx_desktop_v3")
    .appendQueryParameter("service", "sync")
    .appendQueryParameter("action", "email")
    .apply { if (email.isNotBlank()) appendQueryParameter("email", email.trim()) }
    .build()
    .toString()

private suspend fun applyFireVpnWebViewProxy(context: android.content.Context, address: String): Boolean =
    suspendCancellableCoroutine { continuation ->
        val executor = Executor { command -> ContextCompat.getMainExecutor(context).execute(command) }
        val controller = ProxyController.getInstance()
        controller.setProxyOverride(ProxyConfig.Builder().addProxyRule(address).build(), executor) {
            if (continuation.isActive) continuation.resume(true)
        }
    }

private suspend fun clearFireVpnWebViewProxy(context: android.content.Context) {
    if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
    suspendCancellableCoroutine { continuation ->
        val executor = Executor { command -> ContextCompat.getMainExecutor(context).execute(command) }
        ProxyController.getInstance().clearProxyOverride(executor) {
            if (continuation.isActive) continuation.resume(Unit)
        }
    }
}
