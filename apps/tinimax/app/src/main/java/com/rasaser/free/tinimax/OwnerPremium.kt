package com.rasaser.free.tinimax

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.net.ssl.HttpsURLConnection

/**
 * Owner promo is validated ONLY on the private Cloudflare Worker, never against
 * a value/hash embedded into APK or GitHub. Activation is sealed by Android Keystore.
 * No plain promo code is persisted locally; offline entitlement is a signed local receipt.
 */
object OwnerPremium {
    private const val PREF = "tinimax_premium"
    private const val KEY_ALIAS = "rasaser.tinimax.owner.premium.v1"
    private const val ENDPOINT =
        "https://rasaser-bagimsiz-kullanici-girisi.okiminsozu.workers.dev/v1/promo/redeem"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    private fun installationId(context: Context): String {
        val p = prefs(context)
        p.getString("install", null)?.let { return it }
        val bytes = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val id = Base64.encodeToString(
            bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        p.edit().putString("install", id).apply()
        return id
    }

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
            "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            ).setDigests(KeyProperties.DIGEST_SHA256).build()
        )
        return generator.generateKey()
    }

    private fun seal(data: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(key())
        return mac.doFinal(data.toByteArray(Charsets.UTF_8))
    }

    fun active(context: Context): Boolean {
        val p = prefs(context)
        val payload = p.getString("receipt", null) ?: return false
        val signed = p.getString("receipt_hmac", null) ?: return false
        return try {
            if (!payload.startsWith(context.packageName + "|" + installationId(context) + "|")) {
                false
            } else {
                MessageDigest.isEqual(
                    seal(payload),
                    Base64.decode(signed, Base64.NO_WRAP)
                )
            }
        } catch (_: Exception) { false }
    }

    data class VerifyResult(val granted: Boolean, val message: String)

    fun redeem(context: Context, input: String): VerifyResult {
        val code = input.trim().uppercase(java.util.Locale.ROOT).replace(Regex("\\s+"), "")
        if (code.length !in 15..64) {
            return VerifyResult(false, "Geçerli promosyon kodunu girin.")
        }
        var connection: HttpsURLConnection? = null
        try {
            val id = installationId(context)
            val body = JSONObject().apply {
                put("packageName", context.packageName)
                put("installationId", id)
                put("code", code)
            }.toString()
            connection = (URL(ENDPOINT).openConnection() as HttpsURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12000
                readTimeout = 12000
                instanceFollowRedirects = false
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
            }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val content = (
                if (status in 200..299) connection.inputStream else connection.errorStream
            )?.bufferedReader()?.use { it.readText().take(4096) }.orEmpty()
            val response = JSONObject(content)
            val accepted = status == 200 &&
                response.optBoolean("ok", false) &&
                response.optBoolean("active", false) &&
                response.optString("scope") == "owner_lifetime" &&
                response.optString("packageName") == context.packageName &&
                response.optString("installationId") == id &&
                !response.optBoolean("renewalRequired", true)
            if (!accepted) {
                val reason = response.optString("error", "INVALID_CODE")
                val notice = when (reason) {
                    "APP_NOT_AUTHORIZED" -> "Bu uygulama henüz ortak promosyon servisine yetkilendirilmedi."
                    "INVALID_CODE_OR_RATE_LIMIT" -> "Kod geçersiz veya deneme limiti doldu."
                    "SERVICE_UNAVAILABLE" -> "Doğrulama servisi kullanılamıyor."
                    else -> "Promosyon doğrulanamadı."
                }
                return VerifyResult(false, notice)
            }
            val receipt = context.packageName + "|" + id + "|" +
                response.getLong("issuedAt") + "|owner_lifetime"
            val mac = Base64.encodeToString(seal(receipt), Base64.NO_WRAP)
            check(prefs(context).edit()
                .putString("receipt", receipt)
                .putString("receipt_hmac", mac).commit())
            return VerifyResult(true, "Premium etkin")
        } catch (_: Exception) {
            return VerifyResult(false, "Bağlantı veya güvenli doğrulama hatası. İnternetinizi kontrol edin.")
        } finally {
            connection?.disconnect()
        }
    }

}

