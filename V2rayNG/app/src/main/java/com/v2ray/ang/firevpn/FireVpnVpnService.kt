package com.v2ray.ang.firevpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.v2ray.ang.AppConfig
import com.v2ray.ang.R
import com.v2ray.ang.core.LauncherManager
import com.v2ray.ang.core.VpnEngineLock
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.ui.mobile.main.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import libv2ray.Libv2ray
import java.io.File
import java.util.TimeZone

/** FireVPN's own process, daemon, VPN interface, and JNI tunnel lifecycle. */
class FireVpnVpnService : VpnService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val operationLock = Mutex()
    private var tunnelConnected = false
    private var coreStarted = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var activeNetwork: Network? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground()
        when (intent?.action) {
            ACTION_STOP -> serviceScope.launch {
                sendState(STATE_STOPPING)
                operationLock.withLock {
                    stopCompletely()
                    sendState(STATE_STOPPED)
                    sendBroadcast(Intent(ACTION_STOPPED).setPackage(packageName))
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelfResult(startId)
                }
            }
            ACTION_DISCONNECT -> serviceScope.launch {
                operationLock.withLock {
                    disconnectTunnel()
                    sendState(STATE_READY, dashboardAddress())
                }
            }
            ACTION_CONNECT -> {
                sendState(STATE_CONNECTING)
                serviceScope.launch {
                    operationLock.withLock {
                        runCatching { connectTunnel() }
                            .onFailure { error ->
                                Log.e(TAG, "FireVPN could not connect", error)
                                disconnectTunnel()
                                sendState(STATE_ERROR, dashboardAddress(), error.message ?: error.javaClass.simpleName)
                            }
                    }
                }
            }
            else -> {
                sendState(STATE_STARTING)
                serviceScope.launch {
                    operationLock.withLock {
                        runCatching {
                            acquireExclusiveEngine()
                            ensureCore()
                            sendState(if (tunnelConnected) STATE_CONNECTED else STATE_READY, dashboardAddress())
                        }.onFailure { error ->
                            Log.e(TAG, "FireVPN core did not start", error)
                            sendState(STATE_ERROR, error = error.message ?: error.javaClass.simpleName)
                        }
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun acquireExclusiveEngine() {
        if (tryAcquireFireVpnLock()) return

        // A direct FireVPN start also hands off Xray, even when it did not come from the tab UI.
        LauncherManager.stopService(this)
        repeat(200) {
            if (tryAcquireFireVpnLock()) return
            delay(100)
        }
        throw IllegalStateException("AXNG did not stop; FireVPN was not started")
    }

    private suspend fun tryAcquireFireVpnLock(): Boolean = withContext(Dispatchers.IO) {
        VpnEngineLock.tryAcquire(this@FireVpnVpnService, VpnEngineLock.OWNER_FIREVPN)
    }

    private suspend fun ensureCore() = withContext(Dispatchers.IO) {
        if (Libv2ray.firevpnRunning()) {
            coreStarted = true
            return@withContext
        }
        val tz = TimeZone.getDefault()
        Libv2ray.setFirevpnTimeZone(tz.id, (tz.getOffset(System.currentTimeMillis()) / 1000).toInt())
        val warpEngine = File(applicationInfo.nativeLibraryDir, "libaxng-tunnel.so")
        Libv2ray.setFirevpnWarpEngine(warpEngine.takeIf { it.isFile }?.absolutePath.orEmpty())
        val dataDir = File(filesDir, "firevpn")
        Libv2ray.startFirevpn(dataDir.absolutePath, false)
        coreStarted = true
        repeat(120) {
            if (Libv2ray.firevpnDashboardAddress().isNotBlank()) return@withContext
            delay(100)
        }
        throw IllegalStateException(Libv2ray.firevpnLastError().ifBlank { "FireVPN dashboard did not become ready" })
    }

    private suspend fun connectTunnel() {
        if (tunnelConnected) {
            sendState(STATE_CONNECTED, dashboardAddress())
            return
        }
        acquireExclusiveEngine()
        ensureCore()
        if (prepare(this) != null) throw IllegalStateException("VPN permission is not granted")
        withContext(Dispatchers.IO) {
            Libv2ray.setFirevpnOn(true)
            Libv2ray.connectFirevpn()
            val mtu = Libv2ray.firevpnTunMtu().takeIf { it > 0 } ?: 1500
            val config = Libv2ray.firevpnTunConfig(mtu)
            val directApps = fireVpnBypassPackageNames(
                Libv2ray.firevpnDirectApps().lineSequence().toList() +
                    MmkvManager.decodeSettingsStringSet(AppConfig.PREF_FIREVPN_BYPASS_APPS).orEmpty(),
                packageName,
            )
            var tun: ParcelFileDescriptor? = null
            try {
                val builder = Builder()
                    .setSession("FireVPN")
                    .setMtu(mtu)
                    .addAddress("172.19.0.1", 30)
                    .addRoute("0.0.0.0", 0)
                    .addDnsServer("172.19.0.2")
                    .addAddress("fdfe:dcba:9876::1", 126)
                    .addRoute("::", 0)
                    .addDisallowedApplication(packageName)
                directApps.forEach { app ->
                    runCatching { builder.addDisallowedApplication(app) }
                        .onFailure { Log.w(TAG, "Ignoring unavailable FireVPN direct-route app", it) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
                tun = builder.establish() ?: throw IllegalStateException("Android did not create the FireVPN interface")
                if (!FireVpnTun2Socks.start(config, tun)) {
                    tun = null // The wrapper has closed the descriptor on failure.
                    throw IllegalStateException("FireVPN's packet tunnel did not start")
                }
                tun = null // FireVpnTun2Socks owns the descriptor until stop().
                tunnelConnected = true
                watchNetwork()
                sendState(STATE_CONNECTED, dashboardAddress())
            } catch (error: Throwable) {
                runCatching { tun?.close() }
                FireVpnTun2Socks.stop()
                Libv2ray.stopFirevpnTun()
                Libv2ray.setFirevpnOn(false)
                throw error
            }
        }
    }

    private fun watchNetwork() {
        if (networkCallback != null) return
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = getSystemService(ConnectivityManager::class.java).getNetworkCapabilities(network)
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) return
                activeNetwork = network
                setUnderlyingNetworks(arrayOf(network))
                Libv2ray.firevpnNetworkChanged(true)
            }

            override fun onLost(network: Network) {
                if (network != activeNetwork) return
                activeNetwork = null
                setUnderlyingNetworks(null)
                Libv2ray.firevpnNetworkChanged(false)
            }
        }
        try {
            getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(callback)
            networkCallback = callback
        } catch (error: Exception) {
            Log.w(TAG, "FireVPN network callback could not be registered", error)
        }
    }

    private fun stopWatchingNetwork() {
        val callback = networkCallback ?: return
        networkCallback = null
        activeNetwork = null
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(callback) }
        runCatching { setUnderlyingNetworks(null) }
    }

    private suspend fun disconnectTunnel() {
        stopWatchingNetwork()
        FireVpnTun2Socks.stop()
        withContext(Dispatchers.IO) {
            Libv2ray.stopFirevpnTun()
            if (Libv2ray.firevpnRunning()) Libv2ray.setFirevpnOn(false)
        }
        tunnelConnected = false
    }

    private suspend fun stopCompletely() {
        disconnectTunnel()
        withContext(Dispatchers.IO) {
            if (Libv2ray.firevpnRunning()) Libv2ray.stopFirevpn()
        }
        coreStarted = false
        VpnEngineLock.release(VpnEngineLock.OWNER_FIREVPN)
    }

    private fun dashboardAddress(): String =
        runCatching { Libv2ray.firevpnDashboardAddress() }.getOrDefault("")

    private fun sendState(state: String, address: String = "", error: String = "") {
        persistState(state, address)
        sendBroadcast(
            Intent(ACTION_STATE)
                .setPackage(packageName)
                .putExtra(EXTRA_STATE, state)
                .putExtra(EXTRA_ADDRESS, address)
                .putExtra(EXTRA_ERROR, error)
        )
        val label = when (state) {
            STATE_STARTING -> "Preparing FireVPN"
            STATE_CONNECTING -> "Connecting FireVPN"
            STATE_STOPPING -> "Stopping FireVPN"
            STATE_CONNECTED -> "VPN connected"
            STATE_READY -> "Dashboard ready"
            STATE_ERROR -> "Connection error"
            else -> "Stopped"
        }
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(label))
    }

    private fun persistState(state: String, address: String = "") {
        runCatching {
            val directory = File(filesDir, "firevpn")
            if (!directory.exists()) directory.mkdirs()
            fun writeAtomically(name: String, value: String) {
                val target = File(directory, name)
                val temporary = File(directory, "$name.tmp")
                temporary.writeText(value)
                if (!temporary.renameTo(target)) {
                    target.writeText(value)
                    temporary.delete()
                }
            }
            writeAtomically(STATE_FILE, state)
            val savedAddress = address.takeIf {
                state != STATE_STOPPED && state != STATE_STARTING && isValidFireVpnDashboardAddress(it)
            }.orEmpty()
            writeAtomically(DASHBOARD_ADDRESS_FILE, savedAddress)
        }.onFailure { Log.w(TAG, "FireVPN service state could not be persisted", it) }
    }

    private fun startInForeground() {
        val notification = notification("Starting FireVPN")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, 0)
        }
    }

    private fun notification(status: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this,
            1,
            Intent(this, FireVpnVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_name)
            .setContentTitle("FireVPN")
            .setContentText(status)
            .setContentIntent(open)
            .setOngoing(tunnelConnected)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop FireVPN", stop)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "FireVPN", NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                }
            )
        }
    }

    override fun onRevoke() {
        serviceScope.launch {
            operationLock.withLock {
                stopCompletely()
                sendState(STATE_STOPPED, error = "Android revoked the VPN because another VPN took over")
                sendBroadcast(Intent(ACTION_STOPPED).setPackage(packageName))
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    override fun onDestroy() {
        stopWatchingNetwork()
        var shutdownComplete = true
        runCatching { FireVpnTun2Socks.stop() }.onFailure {
            shutdownComplete = false
            Log.e(TAG, "FireVPN tunnel did not stop during service destruction", it)
        }
        runCatching { Libv2ray.stopFirevpnTun() }.onFailure {
            shutdownComplete = false
            Log.e(TAG, "FireVPN TUN listener did not stop during service destruction", it)
        }
        if (coreStarted || runCatching { Libv2ray.firevpnRunning() }.getOrDefault(false)) {
            runCatching { Libv2ray.stopFirevpn() }.onFailure {
                shutdownComplete = false
                Log.e(TAG, "FireVPN core did not stop during service destruction", it)
            }
        }
        val coreStillRunning = runCatching { Libv2ray.firevpnRunning() }.getOrDefault(true)
        if (shutdownComplete && !coreStillRunning) {
            VpnEngineLock.release(VpnEngineLock.OWNER_FIREVPN)
        } else {
            Log.e(TAG, "Keeping the FireVPN engine lock because shutdown was not confirmed")
        }
        persistState(STATE_STOPPED)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        fun readPersistedState(context: android.content.Context): String {
            val allowedStates = setOf(
                STATE_READY,
                STATE_STARTING,
                STATE_CONNECTING,
                STATE_CONNECTED,
                STATE_STOPPING,
                STATE_STOPPED,
                STATE_ERROR,
            )
            val saved = runCatching {
                File(File(context.filesDir, "firevpn"), STATE_FILE).readText().trim()
            }.getOrDefault(STATE_STOPPED)
            return saved.takeIf { it in allowedStates } ?: STATE_STOPPED
        }

        fun readPersistedDashboardAddress(context: android.content.Context): String {
            val state = readPersistedState(context)
            if (state !in setOf(STATE_READY, STATE_CONNECTING, STATE_CONNECTED, STATE_ERROR)) return ""
            val address = runCatching {
                File(File(context.filesDir, "firevpn"), DASHBOARD_ADDRESS_FILE).readText().trim()
            }.getOrDefault("")
            return address.takeIf(::isValidFireVpnDashboardAddress).orEmpty()
        }

        const val ACTION_INIT = "com.axng.app.firevpn.INIT"
        const val ACTION_CONNECT = "com.axng.app.firevpn.CONNECT"
        const val ACTION_DISCONNECT = "com.axng.app.firevpn.DISCONNECT"
        const val ACTION_STOP = "com.axng.app.firevpn.STOP"
        const val ACTION_STATE = "com.axng.app.firevpn.STATE"
        const val ACTION_STOPPED = "com.axng.app.firevpn.STOPPED"
        const val EXTRA_STATE = "state"
        const val EXTRA_ADDRESS = "address"
        const val EXTRA_ERROR = "error"
        const val STATE_FILE = "service-state"
        const val DASHBOARD_ADDRESS_FILE = "dashboard-address"
        const val STATE_READY = "ready"
        const val STATE_STARTING = "starting"
        const val STATE_CONNECTING = "connecting"
        const val STATE_CONNECTED = "connected"
        const val STATE_STOPPING = "stopping"
        const val STATE_STOPPED = "stopped"
        const val STATE_ERROR = "error"

        private const val CHANNEL_ID = "firevpn-status"
        private const val NOTIFICATION_ID = 24_081
        private const val TAG = "FireVpnService"
    }
}
