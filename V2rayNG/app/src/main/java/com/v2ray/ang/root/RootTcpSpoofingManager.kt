package com.v2ray.ang.root

import android.content.Context
import com.v2ray.ang.AppConfig
import com.v2ray.ang.core.CoreNativeManager
import com.v2ray.ang.util.LogUtil
import java.io.File

/**
 * Owns the bundled, narrowly scoped raw-socket broker used only by Root-mode Xray.
 * The executable is packaged as an ABI-specific jniLib so Android places it in the
 * executable native-library directory; the embedded Xray core itself remains app-UID.
 */
object RootTcpSpoofingManager {
    private const val HELPER_LIBRARY_NAME = "libtcpspoofing-root-helper.so"

    fun enable(context: Context): Boolean {
        val helper = File(context.applicationInfo.nativeLibraryDir, HELPER_LIBRARY_NAME)
        if (!helper.isFile || !helper.canRead() || !helper.canExecute()) {
            LogUtil.e(
                AppConfig.TAG,
                "RootTcpSpoofingManager: root-mode helper binary missing, unreadable, or non-executable at ${helper.absolutePath}"
            )
            return false
        }
        val socketDir = context.cacheDir
        if ((!socketDir.isDirectory && !socketDir.mkdirs()) || !socketDir.canWrite()) {
            LogUtil.e(
                AppConfig.TAG,
                "RootTcpSpoofingManager: app-private helper socket directory is not writable at ${socketDir.absolutePath}"
            )
            return false
        }
        val configured = CoreNativeManager.configureTcpSpoofingRootHelper(
            helper.absolutePath,
            true,
            AppConfig.ROOT_FWMARK,
            socketDir.absolutePath,
        )
        if (!configured) {
            LogUtil.e(AppConfig.TAG, "RootTcpSpoofingManager: failed to enable helper for root mode")
        }
        return configured
    }

    fun stopAfterCoreShutdown() {
        if (!CoreNativeManager.stopTcpSpoofingRootHelper()) {
            LogUtil.e(AppConfig.TAG, "RootTcpSpoofingManager: failed to release helper after root-mode core stop")
        }
    }
}
