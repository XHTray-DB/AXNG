# CDN scanner range sources

These bundled lists are snapshots fetched on 2026-12-29 from each provider's published source. The scanner preserves provider entries as published: CIDRs remain CIDRs, while Bunny's individual IPs remain individual candidates. The scanner parses both IPv4 and IPv6. Lists are not refreshed at runtime, so a future release must refresh and verify these assets.

| Asset | Official source | Entries | Scope |
|---|---|---:|---|
| `Bunny.txt` | [IPv4 edge-server list](https://api.bunny.net/system/edgeserverlist), [IPv6 edge-server list](https://api.bunny.net/system/edgeserverlist/ipv6) | 603 IPv4, 350 IPv6 | Bunny says this list covers CDN edge and origin-fetching features such as Perma-Cache; it is not every Bunny product or all Bunny-owned address space. |
| `Cloudflare.txt` | [IPv4 list](https://www.cloudflare.com/ips-v4/), [IPv6 list](https://www.cloudflare.com/ips-v6/) | 15 IPv4 CIDRs, 7 IPv6 CIDRs | Shared ranges used by Cloudflare-proxied hostnames; not a customer-specific list or an inventory of every Cloudflare product. |
| `Fastly.txt` | [Fastly public IP list API](https://api.fastly.com/public-ip-list) (`addresses`, `ipv6_addresses`) | 21 IPv4 CIDRs, 3 IPv6 CIDRs | Shared CDN-to-origin ranges; Fastly agent-relay ranges are published separately and are not included here. |
| `Gcore.txt` | [Gcore CDN public network list](https://api.gcore.com/cdn/public-net-list) (`addresses`, `addresses_v6`) | 345 IPv4 CIDRs, 219 IPv6 CIDRs | Gcore CDN network ranges, not all Gcore/provider address space. Gcore advises monitoring its feed because ranges change. |

Akamai is not bundled as a generic provider-wide CDN range source: its public [Origin IP ACL IPv4](https://techdocs.akamai.com/property-manager/pdfs/akamai_ipv4_CIDRs.txt) and [IPv6](https://techdocs.akamai.com/property-manager/pdfs/akamai_ipv6_CIDRs.txt) downloads have narrower product scope, while Site Shield lists are customer/property-specific. CDN77 is not bundled because its official [Origin Protection guidance](https://client.cdn77.com/support/knowledgebase/security-measures/origin-protection) directs customers to support for an automatically updating list; no public complete range feed was found.

## Snapshot checksums

These SHA-256 checksums pin the exact reviewed files and are checked by `CdnScannerSupportTest`:

- `Bunny.txt`: `6c6243c497aa46880362083d0d024f1e2680480c1dd1741788e363c7f41449e5`
- `Cloudflare.txt`: `9da903107eaa08f0702fb6213fa140267c9904f968ce0f7b32d647f95a50c3a7`
- `Fastly.txt`: `d6469641cee36847047db96b69c588a072e2097c768aa911dff23ace50cab797`
- `Gcore.txt`: `99283c8316a2283a7b4ab81b4db367801418c03c2a8b204b8d0760781842309a`
