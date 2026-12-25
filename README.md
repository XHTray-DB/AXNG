# AXNG

A fast, modern Android client for the Xray core.

- Dark blue interface: one-tap connect, live upload and download speed, server card with latency and exit IP
- Built on our own Xray core fork with extra dial modes against DPI (see the `dialMode` field)
- Subscriptions, routing, per-app proxy, QR and link import

## Build

Run the **Build APK** workflow in GitHub Actions. It fetches the geo files and signed Psiphon server list, builds the Xray core from the AXNG fork, builds the optional tunnel engine and its helper binaries for supported architectures, and produces APKs.

## License

AXNG is licensed under GPL-3.0; see [LICENSE](LICENSE). The optional tunnel engine is a separate component licensed under AGPL-3.0-only. Its pinned source revision and the engine/helper notices are listed in the app under *About → Open-source licenses*.
