package com.v2ray.ang.ui.mobile.server

import android.content.Context
import android.content.pm.PackageManager
import com.v2ray.ang.root.RootManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** Device prerequisites for the four DialMode families; no kernel details are collected. */
internal data class DialModeCapabilitySnapshot(
    val internetPermission: Boolean,
    val rootGranted: Boolean,
    val tcpSpoofingHelperInstalled: Boolean,
) {
    val standardTcpModesAvailable: Boolean get() = internetPermission
    val tcpSpoofingAvailable: Boolean get() = internetPermission
    val tcpSpoofingCombinedAvailable: Boolean
        get() = internetPermission && rootGranted && tcpSpoofingHelperInstalled
}

/**
 * Caches the capability preflight in app-private preferences. A fresh install probes once;
 * subsequent Quick Settings opens read the stored result instead of repeating `su` detection.
 */
internal object DialModeCapabilityCache {
    private const val PREFERENCES = "dialmode_capabilities_v2"
    private const val KEY_DETECTED = "detected"
    private const val KEY_INTERNET = "internet_permission"
    private const val KEY_ROOT = "root_granted"
    private const val KEY_HELPER = "tcp_helper_installed"
    private val detectionMutex = Mutex()

    fun cached(context: Context): DialModeCapabilitySnapshot? {
        val preferences = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (!preferences.getBoolean(KEY_DETECTED, false)) return null
        return DialModeCapabilitySnapshot(
            internetPermission = preferences.getBoolean(KEY_INTERNET, false),
            rootGranted = preferences.getBoolean(KEY_ROOT, false),
            tcpSpoofingHelperInstalled = preferences.getBoolean(KEY_HELPER, false),
        )
    }

    suspend fun getOrDetect(context: Context): DialModeCapabilitySnapshot {
        cached(context)?.let { return it }
        return detectionMutex.withLock {
            cached(context)?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                val appContext = context.applicationContext
                val internetPermission = appContext.packageManager.checkPermission(
                    android.Manifest.permission.INTERNET,
                    appContext.packageName,
                ) == PackageManager.PERMISSION_GRANTED
                val rootGranted = RootManager.refresh()
                val helper = File(appContext.applicationInfo.nativeLibraryDir, "libtcpspoofing-root-helper.so")
                val helperInstalled = helper.isFile && helper.canRead() && helper.canExecute()
                val snapshot = DialModeCapabilitySnapshot(
                    internetPermission = internetPermission,
                    rootGranted = rootGranted,
                    tcpSpoofingHelperInstalled = helperInstalled,
                )
                appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_INTERNET, snapshot.internetPermission)
                    .putBoolean(KEY_ROOT, snapshot.rootGranted)
                    .putBoolean(KEY_HELPER, snapshot.tcpSpoofingHelperInstalled)
                    .putBoolean(KEY_DETECTED, true)
                    .commit()
                snapshot
            }
        }
    }
}
