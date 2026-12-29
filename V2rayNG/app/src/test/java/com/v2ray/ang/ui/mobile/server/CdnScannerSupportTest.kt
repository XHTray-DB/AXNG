package com.v2ray.ang.ui.mobile.server

import com.google.gson.JsonParser
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import java.security.MessageDigest

class CdnScannerSupportTest {
    @Test
    fun parsesIpv4AndIpv6CidrBlocksAndNormalizesNetworkAddress() {
        val ipv4 = CdnScannerSupport.parseRange("192.0.2.71/26")
        assertEquals(4, ipv4?.family)
        assertEquals("192.0.2.64", CdnScannerSupport.IpAddress(4, ipv4!!.first).asText())
        assertEquals(64, ipv4.size.toInt())

        val ipv6 = CdnScannerSupport.parseRange("2001:db8::beef/120")
        assertEquals(6, ipv6?.family)
        assertEquals("2001:db8:0:0:0:0:0:be00", CdnScannerSupport.IpAddress(6, ipv6!!.first).asText())
        assertEquals(256, ipv6.size.toInt())
    }

    @Test
    fun parsesExactIpv4AndIpv6AddressesAsSingleAddressRanges() {
        val ipv4 = CdnScannerSupport.parseRange("203.0.113.9")
        val ipv6 = CdnScannerSupport.parseRange("2001:db8::9")

        assertEquals(4, ipv4?.family)
        assertEquals(1, ipv4?.size?.toInt())
        assertEquals("203.0.113.9", CdnScannerSupport.IpAddress(4, ipv4!!.first).asText())
        assertEquals(6, ipv6?.family)
        assertEquals(1, ipv6?.size?.toInt())
        assertEquals("2001:db8:0:0:0:0:0:9", CdnScannerSupport.IpAddress(6, ipv6!!.first).asText())
    }

    @Test
    fun rejectsMalformedAddressesAndOutOfRangeOrMalformedPrefixes() {
        listOf(
            "192.0.2.1/33",
            "192.0.2.1/-1",
            "192.0.2.1/",
            "192.0.2.1/24/4",
            "192.0.2.256/24",
            "192.0.2/24",
            "2001:db8::1/129",
            "2001:db8::1/-2",
            "2001:db8:::1/64",
            "not-an-address",
            "2001:db8::1%eth0",
        ).forEach { entry -> assertNull(CdnScannerSupport.parseRange(entry), entry) }
        assertNull(CdnScannerSupport.parseIp("999.1.1.1"))
        assertNull(CdnScannerSupport.parseIp("2001:db8:::1"))
    }

    @Test
    fun samplesAddressesFromBothFamiliesWithinTheirSourceRanges() {
        val samples = CdnScannerSupport.sampleIps(
            listOf("198.51.100.8/30", "2001:db8::10/126", "bad/999"),
            32,
        )
        val parsed = samples.mapNotNull(CdnScannerSupport::parseIp)
        assertTrue(parsed.any { it.family == 4 })
        assertTrue(parsed.any { it.family == 6 })
        val ipv4 = CdnScannerSupport.parseRange("198.51.100.8/30")!!
        val ipv6 = CdnScannerSupport.parseRange("2001:db8::10/126")!!
        assertTrue(parsed.all { ip ->
            when (ip.family) {
                4 -> ip.value in ipv4.first..ipv4.last
                6 -> ip.value in ipv6.first..ipv6.last
                else -> false
            }
        })
        assertEquals(samples.size, samples.distinct().size)
        assertTrue(CdnScannerSupport.sampleIps(listOf("bad-entry"), 10).isEmpty())
    }

    @Test
    fun sourcePresetsOnlyEnablePublicCompleteFeeds() {
        assertEquals(
            listOf("Cloudflare", "Bunny", "Fastly", "Gcore"),
            CdnScannerSupport.availableSources.map { it.label },
        )
        assertTrue(CdnScannerSupport.availableSources.all { it.assetName != null && it.defaultSni != null })
        assertEquals(2, CdnScannerSupport.unavailableSources.size)
        assertTrue(CdnScannerSupport.unavailableSources.all { it.assetName == null })
        assertTrue(CdnScannerSupport.unavailableSourcesMessage.contains("public complete IP feed"))
        assertFalse(CdnScannerSupport.availableSources.any { it.label.contains("Akamai") || it.label.contains("CDN77") })
    }

    @Test
    fun bundledProviderAssetsMatchTheVerifiedOfficialSnapshot() {
        val start = File(System.getProperty("user.dir") ?: ".").canonicalFile
        val candidates = listOf(
            File(start, "src/main/assets/cdn"),
            File(start, "app/src/main/assets/cdn"),
            File(start, "V2rayNG/app/src/main/assets/cdn"),
        )
        val assetDirectory = candidates.firstOrNull { it.isDirectory }
            ?: error("Could not locate app/src/main/assets/cdn from test working directory")
        val expectedHashes = mapOf(
            "Bunny.txt" to "6c6243c497aa46880362083d0d024f1e2680480c1dd1741788e363c7f41449e5",
            "Cloudflare.txt" to "9da903107eaa08f0702fb6213fa140267c9904f968ce0f7b32d647f95a50c3a7",
            "Fastly.txt" to "d6469641cee36847047db96b69c588a072e2097c768aa911dff23ace50cab797",
            "Gcore.txt" to "99283c8316a2283a7b4ab81b4db367801418c03c2a8b204b8d0760781842309a",
        )
        val bundledTextFiles = assetDirectory.listFiles().orEmpty()
            .filter { it.isFile && it.extension == "txt" }
            .map { it.name }
            .toSet()
        assertEquals(expectedHashes.keys, bundledTextFiles)

        expectedHashes.forEach { (fileName, expectedHash) ->
            val normalized = File(assetDirectory, fileName).readText().replace("\r\n", "\n")
            val actualHash = MessageDigest.getInstance("SHA-256")
                .digest(normalized.toByteArray(Charsets.UTF_8))
                .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
            assertEquals(expectedHash, actualHash, "$fileName must stay pinned to its verified provider feed")
            normalized.lineSequence().filter { it.isNotBlank() }.forEach { entry ->
                assertTrue(CdnScannerSupport.parseRange(entry) != null, "$fileName contains invalid entry: $entry")
            }
        }
    }

    @Test
    fun customConfigTargetAndReplacementUsePrimaryProxyAndPreserveOtherJsonFields() {
        val raw = """
            {
              "remarks": "profile label",
              "customRoot": {"keep": true, "token": "not-logged"},
              "outbounds": [
                {"tag": "direct", "protocol": "freedom", "settings": {"domainStrategy": "UseIP"}},
                {
                  "tag": "proxy", "protocol": "vless",
                  "settings": {"vnext": [{"address": "old.example", "port": 443, "users": [{"id": "auth-value", "encryption": "none"}]}], "extra": {"keep": 5}},
                  "streamSettings": {"tlsSettings": {"serverName": "custom.sni.test", "allowInsecure": false}},
                  "unknownProxyField": "keep-me"
                },
                {"tag": "fallback", "protocol": "socks", "settings": {"address": "unchanged.test", "port": 1080}}
              ]
            }
        """.trimIndent()

        val inspected = CdnScannerSupport.inspectCustomConfig(raw)
        assertInstanceOf(CdnScannerSupport.CustomTargetResult.Supported::class.java, inspected)
        val target = (inspected as CdnScannerSupport.CustomTargetResult.Supported).target
        assertEquals("old.example", target.address)
        assertEquals(443, target.port)
        assertEquals("custom.sni.test", target.sni)

        val patched = CdnScannerSupport.replacePrimaryAddress(raw, "2001:db8::5")
        val result = JsonParser.parseString(patched).asJsonObject
        val outbounds = result.getAsJsonArray("outbounds")
        assertEquals("freedom", outbounds[0].asJsonObject.get("protocol").asString)
        val primary = outbounds[1].asJsonObject
        val vnext = primary.getAsJsonObject("settings").getAsJsonArray("vnext")[0].asJsonObject
        assertEquals("2001:db8::5", vnext.get("address").asString)
        assertEquals(443, vnext.get("port").asInt)
        assertEquals("auth-value", vnext.getAsJsonArray("users")[0].asJsonObject.get("id").asString)
        assertEquals(5, primary.getAsJsonObject("settings").getAsJsonObject("extra").get("keep").asInt)
        assertEquals("custom.sni.test", primary.getAsJsonObject("streamSettings")
            .getAsJsonObject("tlsSettings").get("serverName").asString)
        assertEquals("keep-me", primary.get("unknownProxyField").asString)
        assertEquals("unchanged.test", outbounds[2].asJsonObject.getAsJsonObject("settings")
            .get("address").asString)
        assertTrue(result.getAsJsonObject("customRoot").get("keep").asBoolean)

        val hostnameFallback = JsonParser.parseString(
            CdnScannerSupport.replacePrimaryTarget(raw, "auth.vercel.com"),
        ).asJsonObject.getAsJsonArray("outbounds")[1].asJsonObject
            .getAsJsonObject("settings").getAsJsonArray("vnext")[0].asJsonObject
        assertEquals("auth.vercel.com", hostnameFallback.get("address").asString)
    }

    @Test
    fun customConfigScanReportsMalformedAndUnsupportedProfilesWithoutThrowing() {
        assertEquals(
            CdnScannerSupport.CustomTargetResult.InvalidJson,
            CdnScannerSupport.inspectCustomConfig("{not json"),
        )
        assertEquals(
            CdnScannerSupport.CustomTargetResult.Unsupported,
            CdnScannerSupport.inspectCustomConfig("""{"outbounds":[{"protocol":"freedom"}]}"""),
        )
        assertEquals(
            CdnScannerSupport.CustomTargetResult.Unsupported,
            CdnScannerSupport.inspectCustomConfig(
                """{"outbounds":[{"protocol":"vless","settings":{"address":"proxy.test","port":70000}}]}""",
            ),
        )
        assertNull(CdnScannerSupport.replacePrimaryAddress("{not json", "192.0.2.1"))
        assertNull(CdnScannerSupport.replacePrimaryAddress(
            """{"outbounds":[{"protocol":"vless","settings":{"address":"proxy.test","port":443}}]}""",
            "192.0.2.999",
        ))
        assertNull(CdnScannerSupport.replacePrimaryTarget(
            """{"outbounds":[{"protocol":"vless","settings":{"address":"proxy.test","port":443}}]}""",
            "not a host/target",
        ))
    }

    @Test
    fun customConfigScannerReadsAndPatchesNestedServersArray() {
        val raw = """{"outbounds":[{"tag":"proxy","protocol":"trojan","settings":{"servers":[{"address":"old.example","port":443,"password":"fake-value"}]}}]}"""

        val inspected = CdnScannerSupport.inspectCustomConfig(raw) as CdnScannerSupport.CustomTargetResult.Supported
        assertEquals("old.example", inspected.target.address)
        assertEquals(443, inspected.target.port)

        val patched = JsonParser.parseString(CdnScannerSupport.replacePrimaryAddress(raw, "192.0.2.44"))
            .asJsonObject
        val server = patched.getAsJsonArray("outbounds")[0].asJsonObject
            .getAsJsonObject("settings").getAsJsonArray("servers")[0].asJsonObject
        assertEquals("192.0.2.44", server.get("address").asString)
        assertEquals(443, server.get("port").asInt)
        assertEquals("fake-value", server.get("password").asString)
    }

    @Test
    fun wireguardPatchChangesOnlyEndpointAddressAndKeepsPort() {
        val raw = """{"outbounds":[{"protocol":"wireguard","settings":{"peers":[{"endpoint":"[2001:db8::2]:51820","publicKey":"keep"}],"secretKey":"keep-secret"}}]}"""
        val inspected = CdnScannerSupport.inspectCustomConfig(raw) as CdnScannerSupport.CustomTargetResult.Supported
        assertEquals("2001:db8::2", inspected.target.address)
        assertEquals(51820, inspected.target.port)

        val patched = JsonParser.parseString(
            CdnScannerSupport.replacePrimaryAddress(raw, "198.51.100.6"),
        ).asJsonObject
        val settings = patched.getAsJsonArray("outbounds")[0].asJsonObject.getAsJsonObject("settings")
        assertEquals("198.51.100.6:51820", settings.getAsJsonArray("peers")[0].asJsonObject
            .get("endpoint").asString)
        assertEquals("keep", settings.getAsJsonArray("peers")[0].asJsonObject.get("publicKey").asString)
        assertEquals("keep-secret", settings.get("secretKey").asString)
    }
}
