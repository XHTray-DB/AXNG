package com.v2ray.ang.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.v2ray.ang.AppConfig
import com.v2ray.ang.contracts.ServiceControl
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.core.VpnEngineLock
import com.v2ray.ang.handler.AppLocaleManager
import com.v2ray.ang.handler.NotificationManager
import com.v2ray.ang.helper.MessageHelper
import com.v2ray.ang.root.RootProxyManager
import com.v2ray.ang.root.RootTcpSpoofingManager
import com.v2ray.ang.util.LogUtil
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import java.lang.ref.SoftReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground service for the root (system-wide) run modes. Unlike [CoreVpnService] it
 * does not use Android VpnService — traffic is routed by iptables instead
 * (see [RootProxyManager]).
 *
 * The foreground notification is posted on the main thread first, then the in-process core
 * and root routing rules are started sequentially off the main thread. On teardown the rules
 * are removed before the core stops.
 */
class CoreRootService : Service(), ServiceControl {

    private val lifecycle = RootServiceLifecycle(
        ensureForeground = { NotificationManager.ensureForeground() },
        isCoreRunning = { CoreServiceManager.isRunning() },
        startCoreLoop = {
            if (!VpnEngineLock.tryAcquire(this@CoreRootService, VpnEngineLock.OWNER_XRAY)) {
                val message = "FireVPN is active; stop it before starting AXNG."
                MessageHelper.sendMsg2UI(this@CoreRootService, AppConfig.MSG_STATE_START_FAILURE, message)
                NotificationManager.cancelNotification()
                false
            } else if (!RootTcpSpoofingManager.enable(this@CoreRootService)) {
                false
            } else {
                CoreServiceManager.startCoreLoop(null)
            }
        },
        startRootProxy = { RootProxyManager.start(this) },
        stopRootProxy = { RootProxyManager.stop(this) },
        stopCoreLoop = { stopScope ->
            val stopped = CompletableDeferred<Unit>()
            CoreServiceManager.stopCoreLoop(
                onNativeStopComplete = {
                    // Keep the raw helper alive until Xray has stopped using its descriptors.
                    RootTcpSpoofingManager.stopAfterCoreShutdown()
                    stopped.complete(Unit)
                },
                stopScope = stopScope,
            )
            stopped.await()
        },
        stopSelf = { stopSelf() },
    )

    override fun onCreate() {
        super.onCreate()
        LogUtil.i(AppConfig.TAG, "StartCore-Root: Service created")
        CoreServiceManager.serviceControl = SoftReference(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return lifecycle.onStartCommand()
    }

    override fun onDestroy() {
        super.onDestroy()
        lifecycle.onDestroy()
    }

    override fun getService(): Service = this

    override fun startService() {
        // do nothing
    }

    override fun stopService() {
        lifecycle.requestStop()
    }

    override fun vpnProtect(socket: Int): Boolean = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun attachBaseContext(newBase: Context?) {
        val context = newBase?.let(AppLocaleManager::localizedContext)
        super.attachBaseContext(context)
    }
}

/**
 * Coordinates [CoreRootService] start/stop transitions and keeps core startup and root
 * routing setup and teardown off the main thread while preserving foreground-first and teardown invariants.
 */
internal class RootServiceLifecycle(
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val teardownTimeoutMs: Long = SETUP_TEARDOWN_TIMEOUT_MS,
    private val ensureForeground: () -> Unit,
    private val isCoreRunning: () -> Boolean,
    private val startCoreLoop: () -> Boolean,
    private val startRootProxy: () -> Boolean,
    private val stopRootProxy: () -> Unit,
    private val stopCoreLoop: suspend (CoroutineScope) -> Unit,
    private val stopSelf: () -> Unit,
    private val logInfo: (String) -> Unit = { LogUtil.i(AppConfig.TAG, it) },
    private val logWarn: (String) -> Unit = { LogUtil.w(AppConfig.TAG, it) },
    private val logError: (String, Throwable?) -> Unit = { message, error ->
        if (error != null) LogUtil.e(AppConfig.TAG, message, error) else LogUtil.e(AppConfig.TAG, message)
    },
) {
    private val stateLock = Any()
    private val serviceJob = SupervisorJob()
    private val serviceScope = CoroutineScope(serviceJob + ioDispatcher)
    private val teardownJob = SupervisorJob()
    private val teardownScope = CoroutineScope(teardownJob + ioDispatcher)
    private val hasTornDown = AtomicBoolean(false)

    @Volatile
    private var isStopping = false
    private var setupJob: Job? = null

    fun onStartCommand(): Int {
        ensureForeground()
        logInfo("StartCore-Root: command received")

        synchronized(stateLock) {
            if (isStopping) {
                logWarn("StartCore-Root: start ignored while service is stopping")
                return Service.START_NOT_STICKY
            }

            if (setupJob?.isActive == true) {
                logInfo("StartCore-Root: start already in progress")
                return Service.START_STICKY
            }

            if (isCoreRunning()) {
                logInfo("StartCore-Root: Core is already running")
                return Service.START_STICKY
            }

            setupJob = serviceScope.launch {
                runSetup()
            }
        }

        return Service.START_STICKY
    }

    fun requestStop() {
        synchronized(stateLock) {
            isStopping = true
            setupJob?.cancel()
        }
        stopSelf()
    }

    fun onDestroy() {
        synchronized(stateLock) {
            isStopping = true
        }
        // Wait for any in-flight async setup to finish before tearing down. The rules are
        // installed off the main thread and can take seconds (the setup script waits for the
        // tun to appear); if a stop arrives during that window, teardown would run first and
        // the setup would then re-install the rules + tun pointing at a now-dead core,
        // blackholing all traffic until the next start/stop cycle clears it. Bound the wait
        // to avoid an ANR if su or setup hangs during traffic-leak-safe teardown.
        runBlocking {
            if (withTimeoutOrNull(teardownTimeoutMs) { serviceJob.cancelAndJoin() } == null) {
                logWarn("StartCore-Root: setup did not finish before the teardown timeout")
            }
            if (hasTornDown.compareAndSet(false, true)) {
                val teardown = teardownScope.launch {
                    // Remove routing rules BEFORE stopping the core so traffic is never
                    // redirected to a dead listener. Both root operations stay off main.
                    try {
                        stopRootProxy()
                    } catch (e: Exception) {
                        logError("StartCore-Root: failed to remove root routing", e)
                    }
                    try {
                        stopCoreLoop(teardownScope)
                    } catch (e: Exception) {
                        logError("StartCore-Root: failed to finish core/helper shutdown", e)
                    }
                }
                if (withTimeoutOrNull(teardownTimeoutMs) { teardown.join(); true } != true) {
                    logWarn("StartCore-Root: core/helper teardown exceeded the timeout")
                    teardownJob.cancel()
                } else {
                    teardownJob.cancelAndJoin()
                }
            }
        }
    }

    private fun CoroutineScope.runSetup() {
        try {
            if (!isActive || isStopping) {
                return
            }

            if (!startCoreLoop()) {
                logError("StartCore-Root: setup failed to start core loop", null)
                stopOnSetupFailure()
                return
            }

            if (!isActive || isStopping) {
                logInfo("StartCore-Root: setup cancelled before installing root routing")
                return
            }

            if (!startRootProxy()) {
                logError("StartCore-Root: setup failed to install root routing", null)
                stopOnSetupFailure()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logError("StartCore-Root: setup failed unexpectedly during core startup", e)
            stopOnSetupFailure()
        }
    }

    private fun stopOnSetupFailure() {
        synchronized(stateLock) {
            if (isStopping) {
                return
            }
            isStopping = true
        }
        stopSelf()
    }

    companion object {
        internal const val SETUP_TEARDOWN_TIMEOUT_MS = 10_000L
    }
}
