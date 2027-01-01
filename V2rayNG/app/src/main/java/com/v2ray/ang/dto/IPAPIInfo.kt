package com.v2ray.ang.dto

data class IPAPIInfo(
    var ip: String? = null,
    var ipv4: String? = null,
    var ipv6: String? = null,
    var ip4: String? = null,
    var ip6: String? = null,
    var ip_v4: String? = null,
    var ip_v6: String? = null,
    var clientIp: String? = null,
    var ip_addr: String? = null,
    var query: String? = null,
    var country: String? = null,
    var country_name: String? = null,
    var country_code: String? = null,
    var countryCode: String? = null,
    var location: LocationBean? = null
) {
    data class LocationBean(
        var country_code: String? = null
    )
}
