package com.v2ray.ang.firevpn

import android.os.ParcelFileDescriptor

/** Isolated JNI binding for the FireVPN Hev copy; AXNG's TProxyService remains untouched. */
internal object FireVpnTun2Socks {
    private external fun TProxyStartService(configPath: String, fd: Int): Boolean
    private external fun TProxyStopService(): Boolean
    private external fun TProxyIsRunning(): Boolean
    @Suppress("unused")
    private external fun TProxyGetStats(): LongArray

    private var device: ParcelFileDescriptor? = null

    @Synchronized
    fun start(configPath: String, tun: ParcelFileDescriptor): Boolean {
        stop()
        try {
            System.loadLibrary("firevpn-hev-socks5-tunnel")
            device = tun
            if (TProxyStartService(configPath, tun.fd)) return true
        } catch (error: Throwable) {
            device = null
            runCatching { tun.close() }
            throw error
        }
        stop()
        return false
    }

    @Synchronized
    fun stop() {
        val tun = device ?: return
        device = null
        runCatching { TProxyStopService() }
        runCatching { tun.close() }
    }

    @Synchronized
    fun ended(): Boolean = device != null && !TProxyIsRunning()
}
