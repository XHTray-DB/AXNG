package com.v2ray.ang.core

import android.content.Context
import android.util.Base64
import com.google.gson.JsonParser
import com.v2ray.ang.AppConfig
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.zip.InflaterInputStream

/** Extracts only a signed Psiphon server list bundled by the build workflow. */
internal object PsiphonServerList {
    internal const val SIGNING_KEY =
        "MIICIDANBgkqhkiG9w0BAQEFAAOCAg0AMIICCAKCAgEAt7Ls+/39r+T6zNW7GiVpJfzq/xvL9SBH" +
            "5rIFnk0RXYEYavax3WS6HOD35eTAqn8AniOwiH+DOkvgSKF2caqk/y1dfq47Pdymtwzp9ikpB1C5" +
            "OfAysXzBiwVJlCdajBKvBZDerV1cMvRzCKvKwRmvDmHgphQQ7WfXIGbRbmmk6opMBh3roE42Kcot" +
            "LFtqp0RRwLtcBRNtCdsrVsjiI1Lqz/lH+T61sGjSjQ3CHMuZYSQJZo/KrvzgQXpkaCTdbObxHqb6" +
            "/+i1qaVOfEsvjoiyzTxJADvSytVtcTjijhPEV6XskJVHE1Zgl+7rATr/pDQkw6DPCNBS1+Y6fy7G" +
            "stZALQXwEDN/qhQI9kWkHijT8ns+i1vGg00Mk/6J75arLhqcodWsdeG/M/moWgqQAnlZAGVtJI1O" +
            "geF5fsPpXu4kctOfuZlGjVZXQNW34aOzm8r8S0eVZitPlbhcPiR4gT/aSMz/wd8lZlzZYsje/Jr8" +
            "u/YtlwjjreZrGRmG8KMOzukV3lLmMppXFMvl4bxv6YFEmIuTsOhbLTwFgh7KYNjodLj/LsqRVfwz" +
            "31PgWQFTEPICV7GCvgVlPRxnofqKSjgTWI4mxDhBpVcATvaoBl1L/6WLbFvBsoAUBItWwctO2xal" +
            "KxF5szhGm8lccoc5MZr8kfE0uxMgsxz4er68iCID+rsCAQM="

    private const val ENTRIES_FILE = "psiphon-servers.txt"
    private const val SOURCE_MARK = "psiphon-servers.sha256"

    /** Return the verified entries file, or null when no usable bundled list is available. */
    fun entriesFile(context: Context, workDir: File): File? = try {
        val packed = context.assets.open(AppConfig.PSIPHON_SERVERS_DAT).use { it.readBytes() }
        val digest = MessageDigest.getInstance("SHA-256").digest(packed).joinToString("") { "%02x".format(it) }
        val entries = File(workDir, ENTRIES_FILE)
        val mark = File(workDir, SOURCE_MARK)
        if (entries.isFile && mark.isFile && mark.readText() == digest) return entries

        val text = unpack(packed)
        workDir.mkdirs()
        val fresh = File(workDir, "$ENTRIES_FILE.${System.nanoTime()}.new")
        fresh.writeText(text)
        if (!fresh.renameTo(entries)) {
            entries.delete()
            if (!fresh.renameTo(entries)) throw IOException("could not install the verified Psiphon list")
        }
        mark.writeText(digest)
        entries
    } catch (_: Exception) {
        null
    }

    @Throws(IOException::class)
    internal fun unpack(packed: ByteArray, signingKey: String = SIGNING_KEY): String {
        val jsonText = try {
            InflaterInputStream(ByteArrayInputStream(packed)).use { it.readBytes() }.toString(Charsets.UTF_8)
        } catch (e: IOException) {
            throw IOException("invalid compressed Psiphon list", e)
        }
        val json = try {
            JsonParser.parseString(jsonText).asJsonObject
        } catch (e: RuntimeException) {
            throw IOException("invalid Psiphon list package", e)
        }
        val data = json.get("data")?.takeIf { it.isJsonPrimitive }?.asString
            ?: throw IOException("Psiphon list contains no entries")
        val keyDigest = json.get("signingPublicKeyDigest")?.takeIf { it.isJsonPrimitive }?.asString
            ?: throw IOException("Psiphon list has no signing-key digest")
        val signature = json.get("signature")?.takeIf { it.isJsonPrimitive }?.asString
            ?: throw IOException("Psiphon list is unsigned")
        try {
            val expected = MessageDigest.getInstance("SHA-256").digest(signingKey.toByteArray(Charsets.US_ASCII))
            if (!Base64.decode(keyDigest, Base64.DEFAULT).contentEquals(expected)) {
                throw IOException("Psiphon list uses an unexpected signing key")
            }
            val key = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.decode(signingKey, Base64.DEFAULT)))
            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(key)
            verifier.update(data.toByteArray(Charsets.UTF_8))
            if (!verifier.verify(Base64.decode(signature, Base64.DEFAULT))) {
                throw IOException("Psiphon list signature is invalid")
            }
        } catch (e: IOException) {
            throw e
        } catch (e: Exception) {
            throw IOException("could not verify Psiphon list signature", e)
        }
        if (data.lineSequence().count { it.isNotBlank() } < 50) {
            throw IOException("Psiphon list contains too few server entries")
        }
        return data
    }
}
