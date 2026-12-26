package com.v2ray.ang.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.v2ray.ang.firevpn.FireVpnVpnService
import java.io.File

/** Stops FireVPN and waits for its cleanup acknowledgement before an Xray start. */
object FireVpnHandoff {
    private const val STOP_TIMEOUT_MS = 20_000L

    fun stopBeforeXray(
        context: Context,
        onStopped: () -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val appContext = context.applicationContext
        val stateFile = File(File(appContext.filesDir, "firevpn"), FireVpnVpnService.STATE_FILE)
        val state = runCatching { if (stateFile.isFile) stateFile.readText().trim() else null }.getOrNull()
        if (!stateFile.isFile || state == FireVpnVpnService.STATE_STOPPED) {
            onStopped()
            return
        }

        val handler = Handler(Looper.getMainLooper())
        var finished = false
        var registered = false
        var receiver: BroadcastReceiver? = null
        fun complete(success: Boolean, reason: String = "") {
            if (finished) return
            finished = true
            handler.removeCallbacksAndMessages(null)
            if (registered) receiver?.let { runCatching { appContext.unregisterReceiver(it) } }
            if (success) onStopped() else onFailure(reason)
        }

        val timeout = Runnable {
            complete(false, "FireVPN did not stop; Xray was not started")
        }
        receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == FireVpnVpnService.ACTION_STOPPED) complete(true)
            }
        }

        try {
            ContextCompat.registerReceiver(
                appContext,
                receiver!!,
                IntentFilter(FireVpnVpnService.ACTION_STOPPED),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            registered = true
            handler.postDelayed(timeout, STOP_TIMEOUT_MS)
            ContextCompat.startForegroundService(
                appContext,
                Intent(appContext, FireVpnVpnService::class.java).setAction(FireVpnVpnService.ACTION_STOP),
            )
        } catch (error: Exception) {
            complete(false, error.message ?: "Could not stop FireVPN; Xray was not started")
        }
    }
}
