package com.v2ray.ang.core

/** TLS fingerprints for Aether's MASQUE handshake, with the values PattNG uses. */
object AetherTls {
    val CHOICES = listOf(
        "" to "Core default",
        "chrome-120" to "Chrome 120",
        "firefox" to "Firefox",
        "go" to "Go",
    )

    private const val SIG8 = "ecdsa_secp256r1_sha256:rsa_pss_rsae_sha256:rsa_pkcs1_sha256:" +
        "ecdsa_secp384r1_sha384:rsa_pss_rsae_sha384:rsa_pkcs1_sha384:rsa_pss_rsae_sha512:rsa_pkcs1_sha512"

    private const val SUITES = "ECDHE-ECDSA-AES128-GCM-SHA256:ECDHE-RSA-AES128-GCM-SHA256:"

    fun arguments(name: String): List<String> = when (name) {
        "chrome-120" -> listOf(
            "--tls-ciphers", "ALL:!aPSK:!ECDSA+SHA1:!3DES",
            "--tls-groups", "X25519:P-256:P-384",
            "--tls-sigalgs", SIG8,
            "--tls-cert-compression", "brotli",
            "--tls-alps", "old",
            "--enable-ech-grease",
            "--disable-extension-permutation",
        )
        "firefox" -> listOf(
            "--tls-ciphers",
            SUITES + "ECDHE-ECDSA-CHACHA20-POLY1305:ECDHE-RSA-CHACHA20-POLY1305:" +
                "ECDHE-ECDSA-AES256-GCM-SHA384:ECDHE-RSA-AES256-GCM-SHA384:ECDHE-RSA-AES128-SHA:" +
                "ECDHE-RSA-AES256-SHA:AES128-GCM-SHA256:AES256-GCM-SHA384:AES128-SHA:AES256-SHA",
            "--tls13-ciphers",
            "TLS_AES_128_GCM_SHA256:TLS_CHACHA20_POLY1305_SHA256:TLS_AES_256_GCM_SHA384",
            "--tls-groups", "X25519MLKEM768:X25519:P-256:P-384:P-521",
            "--tls-key-shares", "X25519MLKEM768:X25519:P-256",
            "--tls-sigalgs",
            "ecdsa_secp256r1_sha256:ecdsa_secp384r1_sha384:ecdsa_secp521r1_sha512:rsa_pss_rsae_sha256:" +
                "rsa_pss_rsae_sha384:rsa_pss_rsae_sha512:rsa_pkcs1_sha256:rsa_pkcs1_sha384:" +
                "rsa_pkcs1_sha512:ecdsa_sha1:rsa_pkcs1_sha1",
            "--tls-cert-compression", "zlib:brotli:zstd",
            "--disable-grease",
            "--enable-ech-grease",
            "--disable-session-ticket",
            "--disable-extension-permutation",
        )
        "go" -> listOf(
            "--tls-ciphers",
            SUITES + "ECDHE-ECDSA-AES256-GCM-SHA384:ECDHE-RSA-AES256-GCM-SHA384:" +
                "ECDHE-ECDSA-CHACHA20-POLY1305:ECDHE-RSA-CHACHA20-POLY1305:ECDHE-ECDSA-AES128-SHA:" +
                "ECDHE-RSA-AES128-SHA:ECDHE-ECDSA-AES256-SHA:ECDHE-RSA-AES256-SHA",
            "--tls-groups", "X25519MLKEM768:X25519:P-256:P-384:P-521",
            "--tls-sigalgs",
            "mldsa44:mldsa65:mldsa87:rsa_pss_rsae_sha256:ecdsa_secp256r1_sha256:ed25519:" +
                "rsa_pss_rsae_sha384:rsa_pss_rsae_sha512:rsa_pkcs1_sha256:rsa_pkcs1_sha384:" +
                "rsa_pkcs1_sha512:ecdsa_secp384r1_sha384:ecdsa_secp521r1_sha512",
            "--disable-grease",
            "--disable-session-ticket",
            "--disable-extension-permutation",
        )
        else -> emptyList()
    }
}
