package com.v2ray.ang.ui.mobile.main.component

/** Prevent dashboard work for an old address or connection generation from updating current UI state. */
internal fun fireVpnSessionResultIsCurrent(
    requestedAddress: String,
    requestedGeneration: Int,
    currentAddress: String,
    currentGeneration: Int,
): Boolean = requestedAddress == currentAddress && requestedGeneration == currentGeneration
