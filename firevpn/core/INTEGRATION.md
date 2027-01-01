# FireVPN core integration

This directory contains the complete Android-used Go core from [Arman VPN Client](https://github.com/armanlife/arman-vpn-client), copied at source commit `dd90ff99e4e2aa3006154ef12a37e58cc0629689` (2027-01-01). The original GPL-3.0 license text is retained as [`LICENSE`](LICENSE), and the app's attribution notice remains at `V2rayNG/app/src/main/assets/licenses/FIREVPN-ATTRIBUTION.txt`.

The only source changes applied while internalizing the module are module-path substitutions: the Go module and its internal imports/linker references now use `github.com/XHTray-DB/AXNG/firevpn/core`. The core's runtime implementation has not otherwise been rewritten. The source tree is shipped with AXNG so Android builds no longer need to clone the Arman repository.

The gomobile binding is assembled from this module and `firevpn/firevpn.go` as part of `.github/workflows/build.yml`. The FireVPN JNI tunnel library is built from AXNG's existing `hev-socks5-tunnel` source with the FireVPN package/class registration macros; it remains a separate `.so` because JNI registration binds to `com/v2ray/ang/firevpn/FireVpnTun2Socks`, while Xray's HEV library binds to `com/v2ray/ang/service/TProxyService`.

This integration is independent of Mozilla and makes no Mozilla endorsement claim. The source URL above is for attribution and provenance, not a build-time checkout dependency.
