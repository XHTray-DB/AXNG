package com.v2ray.ang.ui.mobile.server

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.v2ray.ang.R
import com.v2ray.ang.core.AetherKeysRunner
import com.v2ray.ang.ui.mobile.base.BaseComponentActivity
import com.v2ray.ang.ui.mobile.compose.AppTopBar
import com.v2ray.ang.ui.mobile.compose.FormTextField
import com.v2ray.ang.ui.mobile.compose.NavigationBarsSpacer
import com.v2ray.ang.ui.mobile.compose.SettingsSwitchItem
import kotlinx.coroutines.launch

/** Gets new WARP keys by running the Aether core with --register; see [AetherKeysRunner]. */
class ServerAetherKeysActivity : BaseComponentActivity() {

    @Composable
    override fun ScreenContent() {
        var kind by rememberSaveable { mutableStateOf(AetherKeysRunner.Kind.ALL.name) }
        var apiAddress by rememberSaveable { mutableStateOf("") }
        var apiSni by rememberSaveable { mutableStateOf("") }
        var apiHost by rememberSaveable { mutableStateOf("") }
        var fragment by rememberSaveable { mutableStateOf(false) }
        var ech by rememberSaveable { mutableStateOf(false) }
        var running by remember { mutableStateOf(false) }
        val log = remember { mutableStateListOf<String>() }

        val settings = AetherKeysRunner.Settings(
            kind = AetherKeysRunner.Kind.valueOf(kind),
            apiAddress = apiAddress, apiSni = apiSni, apiHost = apiHost,
            fragment = fragment, ech = ech,
        )
        val built = AetherKeysRunner.command(AetherKeysRunner.arguments(settings))
        // The command follows the settings until it is edited by hand.
        var command by rememberSaveable(built) { mutableStateOf(built) }

        LaunchedEffect(Unit) { log.addAll(AetherKeysRunner.keysInUse(this@ServerAetherKeysActivity)) }

        Scaffold(
            contentWindowInsets = WindowInsets(0),
            topBar = {
                AppTopBar(
                    title = "Get new WARP keys",
                    onBackClick = { finish() },
                    navigationIcon = {
                        IconButton(onClick = ::finish) {
                            Icon(painterResource(R.drawable.ic_arrow_back_24dp), stringResource(R.string.acc_back))
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .consumeWindowInsets(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Get new keys for",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
                AetherKeysRunner.Kind.entries.forEach { k ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { kind = k.name }
                            .padding(horizontal = 16.dp)
                    ) {
                        RadioButton(selected = kind == k.name, onClick = { kind = k.name })
                        Text(k.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                FormTextField("API address", apiAddress, { apiAddress = it }, placeholder = "default")
                FormTextField("API server name (SNI)", apiSni, { apiSni = it }, placeholder = "default")
                FormTextField("API host", apiHost, { apiHost = it }, placeholder = "default")
                SettingsSwitchItem(
                    title = "Fragment ClientHello",
                    summary = "Sends the ClientHello of the calls to the WARP API in pieces, for networks that filter the name of the API",
                    checked = fragment,
                    onCheckedChange = { fragment = it }
                )
                SettingsSwitchItem(
                    title = "Encrypted Client Hello",
                    summary = "Hides the server name of the calls to the WARP API; without a usable ECH key, no WARP key is requested",
                    checked = ech,
                    onCheckedChange = { ech = it }
                )
                Button(
                    enabled = !running,
                    onClick = {
                        running = true
                        log.clear()
                        val args = AetherKeysRunner.parseCommand(command)
                        lifecycleScope.launch {
                            val ok = AetherKeysRunner.run(this@ServerAetherKeysActivity, args) { line ->
                                runOnUiThread { log.add(line) }
                            }
                            log.add(if (ok) "New keys are ready; they are used from the next connection." else "Failed.")
                            log.addAll(AetherKeysRunner.keysInUse(this@ServerAetherKeysActivity))
                            running = false
                        }
                    },
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) { Text(if (running) "Getting keys\u2026" else "Get new WARP keys") }
                FormTextField("Aether command", command, { command = it })
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Text("Log", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = {
                        val cm = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("log", log.joinToString("\n")))
                    }) { Text("Copy") }
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                ) {
                    Text(
                        log.joinToString("\n"),
                        fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp)
                    )
                }
                NavigationBarsSpacer()
            }
        }
    }
}
