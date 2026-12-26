package com.example.auth

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long,
    val userId: String,
    val email: String,
    val displayName: String,
) {
    fun isExpiringSoon(
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        skewSec: Long = 60L,
    ): Boolean = expiresAtEpochSec <= nowEpochSec + skewSec

    fun toAuthenticatedUser(): AuthenticatedUser = AuthenticatedUser(
        uid = userId,
        displayName = displayName.ifBlank {
            email.substringBefore("@").ifBlank { "Room member" }
        },
        email = email,
    )

    fun toJson(): JSONObject = JSONObject()
        .put("access_token", accessToken)
        .put("refresh_token", refreshToken)
        .put("expires_at", expiresAtEpochSec)
        .put("user_id", userId)
        .put("email", email)
        .put("display_name", displayName)

    companion object {
        fun fromJson(raw: String): SupabaseSession? = runCatching {
            val obj = JSONObject(raw)
            val accessToken = obj.optString("access_token").takeIf { it.isNotBlank() } ?: return null
            val refreshToken = obj.optString("refresh_token").takeIf { it.isNotBlank() } ?: return null
            val userId = obj.optString("user_id").takeIf { it.isNotBlank() } ?: return null
            SupabaseSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiresAtEpochSec = obj.optLong("expires_at", 0L),
                userId = userId,
                email = obj.optString("email"),
                displayName = obj.optString("display_name"),
            )
        }.getOrNull()
    }
}

/**
 * Persists the Supabase Auth session encrypted with Android Keystore AES-256-GCM
 * inside MODE_PRIVATE SharedPreferences, plus the temporary PKCE code_verifier.
 * Falls back gracefully only when AndroidKeyStore is unavailable (e.g. JVM Robolectric tests).
 */
object SupabaseSessionStore {
    private const val PREFS_NAME = "bbc_radio2_supabase_auth"
    private const val KEY_SESSION_ENC = "session_enc_v1"
    private const val KEY_SESSION_PLAIN_TEST = "session_plain_fallback"
    private const val KEY_PKCE_VERIFIER = "pkce_verifier"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "bdr_supabase_session_aes_v1"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return@runCatching existing
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        keyGen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        keyGen.generateKey()
    }.getOrNull()

    private fun encrypt(plainText: String): String? {
        val key = getOrCreateKey() ?: return null
        return runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + cipherBytes.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
            Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrNull()
    }

    private fun decrypt(encoded: String): String? {
        val key = getOrCreateKey() ?: return null
        return runCatching {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= GCM_IV_LENGTH) return@runCatching null
            val iv = combined.copyOfRange(0, GCM_IV_LENGTH)
            val cipherBytes = combined.copyOfRange(GCM_IV_LENGTH, combined.size)
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        }.getOrNull()
    }

    fun loadSession(context: Context): SupabaseSession? {
        val p = prefs(context)
        val encrypted = p.getString(KEY_SESSION_ENC, null)
        if (!encrypted.isNullOrBlank()) {
            val plain = decrypt(encrypted)
            if (!plain.isNullOrBlank()) {
                return SupabaseSession.fromJson(plain)
            }
            p.edit().remove(KEY_SESSION_ENC).apply()
        }
        val fallback = p.getString(KEY_SESSION_PLAIN_TEST, null) ?: return null
        return SupabaseSession.fromJson(fallback)
    }

    fun saveSession(context: Context, session: SupabaseSession) {
        val json = session.toJson().toString()
        val encrypted = encrypt(json)
        prefs(context).edit().apply {
            if (encrypted != null) {
                putString(KEY_SESSION_ENC, encrypted)
                remove(KEY_SESSION_PLAIN_TEST)
            } else {
                // Only reached when AndroidKeyStore provider is unavailable (e.g. JVM unit tests).
                remove(KEY_SESSION_ENC)
                putString(KEY_SESSION_PLAIN_TEST, json)
            }
        }.apply()
    }

    fun clearSession(context: Context) {
        prefs(context).edit()
            .remove(KEY_SESSION_ENC)
            .remove(KEY_SESSION_PLAIN_TEST)
            .apply()
    }

    fun savePendingPkceVerifier(context: Context, verifier: String) {
        val encrypted = encrypt(verifier)
        prefs(context).edit().putString(KEY_PKCE_VERIFIER, encrypted ?: "plain:$verifier").apply()
    }

    fun consumePendingPkceVerifier(context: Context): String? {
        val p = prefs(context)
        val stored = p.getString(KEY_PKCE_VERIFIER, null) ?: return null
        p.edit().remove(KEY_PKCE_VERIFIER).apply()
        return if (stored.startsWith("plain:")) {
            stored.removePrefix("plain:").takeIf { it.isNotBlank() }
        } else {
            decrypt(stored)?.takeIf { it.isNotBlank() }
        }
    }

    fun clearPendingPkceVerifier(context: Context) {
        prefs(context).edit().remove(KEY_PKCE_VERIFIER).apply()
    }
}
