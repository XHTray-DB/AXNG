package com.v2ray.ang.firevpn

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FIREVPN_ACCOUNT_SIGNUP_URL = "https://accounts.firefox.com/"
private const val FIREVPN_ACCOUNT_SET_PASSWORD_URL = "https://accounts.firefox.com/reset_password/"

@Composable
internal fun FireVpnDirectSignIn(
    address: String,
    initialEmail: String = "",
    started: FireVpnSignInState? = null,
    onCancel: () -> Unit,
    onComplete: (String) -> Unit,
    onUseBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember(context, address) { FireVpnDashboardApi(context, address) }
    var email by remember(initialEmail) { mutableStateOf(initialEmail) }
    var password by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var signInState by remember { mutableStateOf<FireVpnSignInState?>(started) }
    var signInId by remember { mutableStateOf(started?.id.orEmpty()) }
    var pollRevision by remember { mutableIntStateOf(0) }
    var submitting by remember { mutableStateOf(false) }
    var answering by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var formError by remember { mutableStateOf("") }
    var formErrorCode by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf("") }
    var completed by remember { mutableStateOf(false) }

    LaunchedEffect(started?.id) {
        if (started != null) {
            signInState = started
            signInId = started.id
            formError = ""
            localError = ""
            pollRevision++
        }
    }

    LaunchedEffect(signInId, pollRevision) {
        val id = signInId
        if (id.isBlank()) return@LaunchedEffect
        while (isActive) {
            try {
                val current = withContext(Dispatchers.IO) { api.loadSignInState(id) }
                signInState = current
                if (current.passwordAccepted) password = ""
                if (current.step == "failed" && current.errorCode in setOf("wrong_password", "no_account")) {
                    formError = current.error.ifBlank {
                        if (current.errorCode == "wrong_password") "That password was not accepted. Check it and try again."
                        else "No account was found for that email."
                    }
                    formErrorCode = current.errorCode
                    signInId = ""
                    signInState = null
                    answer = ""
                    return@LaunchedEffect
                }
                if (current.step == "done") {
                    if (!completed) {
                        completed = true
                        if (current.accountId.isNotBlank()) onComplete(current.accountId)
                        else localError = "The service finished sign-in without confirming an account. Refresh Accounts to verify it."
                    }
                    return@LaunchedEffect
                }
                if (current.isFinished || current.needsAnswer) return@LaunchedEffect
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                localError = error.message ?: "The sign-in status could not be checked"
            }
            delay(1_000)
        }
    }

    DisposableEffect(api, signInId) {
        onDispose {
            val id = signInId
            if (id.isNotBlank() && signInState?.isFinished != true) {
                scope.launch { runCatching { withContext(Dispatchers.IO) { api.cancelSignIn(id) } } }
            }
        }
    }

    fun openAccountPage(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            localError = ""
        } catch (_: Exception) {
            localError = "No browser could open the account page."
        }
    }

    fun restart() {
        signInId = ""
        signInState = null
        answer = ""
        localError = ""
        formError = ""
        formErrorCode = ""
        completed = false
    }

    fun startSignIn() {
        if (submitting || email.trim().isBlank() || password.isEmpty()) return
        submitting = true
        localError = ""
        formError = ""
        formErrorCode = ""
        scope.launch {
            try {
                val startedState = withContext(Dispatchers.IO) {
                    api.startDirectSignIn(email.trim(), password)
                }
                signInState = startedState
                signInId = startedState.id
                pollRevision++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                localError = error.message ?: "The account sign-in could not be started"
            } finally {
                submitting = false
            }
        }
    }

    fun submitAnswer() {
        val current = signInState ?: return
        val id = signInId
        if (id.isBlank() || answer.isBlank() || answering) return
        answering = true
        localError = ""
        scope.launch {
            try {
                val updated = withContext(Dispatchers.IO) { api.answerSignIn(id, answer) }
                if (updated.step != current.step) answer = ""
                signInState = updated
                pollRevision++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                localError = error.message ?: "The verification response could not be sent"
            } finally {
                answering = false
            }
        }
    }

    val current = signInState
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = {
                val id = signInId
                if (id.isNotBlank() && signInState?.isFinished != true) {
                    scope.launch { runCatching { withContext(Dispatchers.IO) { api.cancelSignIn(id) } } }
                }
                onCancel()
            }) { Text("Back") }
            Column {
                Text("Add account", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (current == null) "Sign in with your account email and password."
                    else current.email.ifBlank { "Complete account verification" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (localError.isNotBlank()) SignInMessageCard(message = localError, isError = true)

        if (current == null) {
            FireVpnSignInMessageCard(
                message = "Use the account password here. Email codes, authenticator codes, CAPTCHA and recovery checks are handled in AXNG.",
                isError = false,
            )
            OutlinedTextField(
                value = email,
                onValueChange = { email = it; formError = ""; formErrorCode = "" },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Email") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                textStyle = MaterialTheme.typography.bodyLarge,
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it; formError = ""; formErrorCode = "" },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Password") },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                trailingIcon = {
                    TextButton(onClick = { showPassword = !showPassword }) {
                        Text(if (showPassword) "Hide" else "Show")
                    }
                },
                textStyle = MaterialTheme.typography.bodyLarge,
            )
            if (formError.isNotBlank()) SignInMessageCard(message = formError, isError = true)
            if (formErrorCode == "no_account") {
                Text(
                    "You can create an account in your browser, then return here to sign in, or choose the in-app browser method in Accounts.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (formErrorCode == "no_account" || email.isBlank()) {
                OutlinedButton(
                    onClick = { openAccountPage(FIREVPN_ACCOUNT_SIGNUP_URL) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Create account in browser") }
            }
            Button(
                onClick = ::startSignIn,
                enabled = !submitting && email.contains('@') && password.isNotEmpty(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (submitting) CircularProgressIndicator()
                else Text("Sign in")
            }
        } else {
            when {
                current.needsAnswer -> SignInChallengeCard(
                    state = current,
                    answer = answer,
                    answering = answering,
                    onAnswerChange = { answer = it },
                    onSubmit = ::submitAnswer,
                )
                current.step == "need_email_link" -> SignInMessageCard(
                    message = current.message.ifBlank { "Check your email and open the verification link. This page will update when the service confirms it." },
                    isError = false,
                )
                current.step == "working" -> SignInMessageCard(
                    message = current.message.ifBlank { "Signing in and checking the account…" },
                    isError = false,
                )
                current.step == "failed" -> {
                    SignInMessageCard(
                        message = current.error.ifBlank { current.message.ifBlank { "The account could not be signed in." } },
                        isError = true,
                    )
                    if (current.errorCode == "no_password") {
                        Text(
                            "This account has no password yet. Set one in account settings or continue with the in-app browser.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = { openAccountPage(FIREVPN_ACCOUNT_SET_PASSWORD_URL) },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Set account password") }
                        TextButton(onClick = { onUseBrowser(current.email.ifBlank { email }) }) {
                            Text("Use in-app browser sign-in")
                        }
                    } else {
                        OutlinedButton(onClick = ::restart, modifier = Modifier.fillMaxWidth()) {
                            Text("Try again")
                        }
                    }
                }
                current.step == "cancelled" -> {
                    SignInMessageCard(message = "Sign-in was cancelled.", isError = true)
                    OutlinedButton(onClick = ::restart, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
                }
                current.step == "done" -> SignInMessageCard(
                    message = "Sign-in finished. Verifying the saved account list…",
                    isError = false,
                )
                else -> SignInMessageCard(
                    message = current.message.ifBlank { "Waiting for account verification…" },
                    isError = current.error.isNotBlank(),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun FireVpnSignInMessageCard(message: String, isError: Boolean) {
    val colors = MaterialTheme.colorScheme
    androidx.compose.material3.Surface(
        color = if (isError) colors.errorContainer else colors.surfaceContainerHigh,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            message,
            color = if (isError) colors.onErrorContainer else colors.onSurface,
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
