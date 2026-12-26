package com.v2ray.ang.ui.mobile.main.component

internal enum class MainConnectionEngine(val preferenceValue: String, val label: String) {
    XRAY("xray", "Xray"),
    FIREVPN("firevpn", "FireVPN"),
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
