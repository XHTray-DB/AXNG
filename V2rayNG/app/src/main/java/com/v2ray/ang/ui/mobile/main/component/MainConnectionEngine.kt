package com.v2ray.ang.ui.mobile.main.component

enum class MainConnectionEngine(val preferenceValue: String, val label: String) {
    XRAY("xray", "Xray"),
    FIREVPN("firevpn", "FireVPN"),
}

internal enum class MainConnectOrbState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

internal fun mainConnectOrbState(
    activeEngine: MainConnectionEngine?,
    xrayStartPending: Boolean,
    fireVpnStartPending: Boolean,
    fireVpnConnectRequested: Boolean,
    fireVpnStopPending: Boolean,
    xrayPingReturned: Boolean,
    fireVpnPingReturned: Boolean,
): MainConnectOrbState {
    if (fireVpnConnectRequested || fireVpnStartPending ||
        (xrayStartPending && activeEngine != MainConnectionEngine.XRAY)
    ) {
        return MainConnectOrbState.CONNECTING
    }
    return when (activeEngine) {
        MainConnectionEngine.XRAY -> if (xrayStartPending || !xrayPingReturned) {
            MainConnectOrbState.CONNECTING
        } else {
            MainConnectOrbState.CONNECTED
        }
        MainConnectionEngine.FIREVPN -> when {
            fireVpnStopPending -> MainConnectOrbState.CONNECTED
            !fireVpnPingReturned -> MainConnectOrbState.CONNECTING
            else -> MainConnectOrbState.CONNECTED
        }
        null -> if (xrayStartPending) MainConnectOrbState.CONNECTING else MainConnectOrbState.DISCONNECTED
    }
}

internal fun mainConnectionEngineFromPreference(value: String?): MainConnectionEngine =
    if (value.equals(MainConnectionEngine.FIREVPN.preferenceValue, ignoreCase = true)) {
        MainConnectionEngine.FIREVPN
    } else {
        MainConnectionEngine.XRAY
    }

internal fun mainConnectionEngineIsActive(
    engine: MainConnectionEngine,
    xrayRunning: Boolean,
    fireVpnState: String,
): Boolean = when (engine) {
    MainConnectionEngine.XRAY -> xrayRunning
    MainConnectionEngine.FIREVPN -> fireVpnState == "connected" || fireVpnState == "connecting" ||
        fireVpnState == "starting" || fireVpnState == "stopping"
}

internal data class MainHomeSpeedRates(val upBytesPerSec: Long, val downBytesPerSec: Long)

internal fun mainHomeSpeedRates(
    activeEngine: MainConnectionEngine?,
    xrayUploadBytesPerSec: Long,
    xrayDownloadBytesPerSec: Long,
    fireVpnUploadBytesPerSec: Long,
    fireVpnDownloadBytesPerSec: Long,
): MainHomeSpeedRates = when (activeEngine) {
    MainConnectionEngine.XRAY -> MainHomeSpeedRates(
        xrayUploadBytesPerSec.coerceAtLeast(0L),
        xrayDownloadBytesPerSec.coerceAtLeast(0L),
    )
    MainConnectionEngine.FIREVPN -> MainHomeSpeedRates(
        fireVpnUploadBytesPerSec.coerceAtLeast(0L),
        fireVpnDownloadBytesPerSec.coerceAtLeast(0L),
    )
    null -> MainHomeSpeedRates(0L, 0L)
}
