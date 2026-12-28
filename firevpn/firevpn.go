// Package libv2ray binds FireVPN's Android mobile core into AXNG's existing
// libv2ray AAR. Keeping this shim in the same gomobile package avoids creating
// a second libgojni.so that could conflict with Xray in the daemon process.
package libv2ray

import firemobile "github.com/armanlife/arman-vpn-client/core/mobile"

// StartFirevpn starts the FireVPN daemon with its data isolated in dataDir.
func StartFirevpn(dataDir string, on bool) error {
	return firemobile.Start(dataDir, on)
}

// StopFirevpn shuts down the FireVPN daemon and its TUN listener.
func StopFirevpn() { firemobile.Stop() }

// SetFirevpnOn turns the FireVPN proxy engine on or off without stopping its dashboard.
func SetFirevpnOn(on bool) { firemobile.SetOn(on) }

// ConnectFirevpn starts a FireVPN connection attempt.
func ConnectFirevpn() { firemobile.Connect() }

// FirevpnRunning reports whether the FireVPN daemon is active.
func FirevpnRunning() bool { return firemobile.Running() }

// FirevpnIsOn reports whether the FireVPN proxy engine is enabled.
func FirevpnIsOn() bool { return firemobile.IsOn() }

// FirevpnDashboardAddress returns the loopback-only dashboard address.
func FirevpnDashboardAddress() string { return firemobile.DashboardAddress() }

// FirevpnLastError returns the last unexpected daemon stop reason.
func FirevpnLastError() string { return firemobile.LastError() }

// FirevpnTunConfig opens the daemon's local TUN listener and returns the
// configuration path consumed by the separately named FireVPN Hev library.
func FirevpnTunConfig(mtu int32) (string, error) { return firemobile.TunConfig(mtu) }

// FirevpnTunMtu returns the configured TUN MTU, or zero for the default.
func FirevpnTunMtu() int32 { return int32(firemobile.TunMTU()) }

// FirevpnNetworkChanged updates the core's view of Android's underlying network.
func FirevpnNetworkChanged(connected bool) { firemobile.NetworkChanged(connected) }

// StopFirevpnTun closes the daemon's TUN listener after the native tunnel ends.
func StopFirevpnTun() { firemobile.StopTun() }

// SetFirevpnTimeZone uses the phone's local time zone in FireVPN logs and usage.
func SetFirevpnTimeZone(name string, offsetSeconds int32) {
	firemobile.SetTimeZone(name, offsetSeconds)
}

// SetFirevpnWarpEngine provides the optional Aether executable to FireVPN.
func SetFirevpnWarpEngine(path string) { firemobile.SetWarpEngine(path) }

// FirevpnDirectApps lists the applications excluded by FireVPN split tunneling.
func FirevpnDirectApps() string { return firemobile.DirectApps() }
