package com.folio

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

object HiddenVault {
    private const val PREFS_NAME = "folio_hidden_vault_prefs"
    private const val KEY_HIDDEN_BUCKETS = "hidden_bucket_ids"
    private const val KEY_HIDDEN_MEDIA = "hidden_media_ids"
    private const val KEY_PIN_LEGACY = "vault_pin"
    private const val KEY_PIN_HASH = "vault_pin_hash"
    private const val KEY_PIN_SALT = "vault_pin_salt"
    private const val KEY_FINGERPRINT_ENABLED = "vault_fingerprint_enabled"
    private const val KEY_LOCK_PER_ALBUM = "vault_lock_per_album"
    private const val KEY_PROMPT_TITLE = "vault_prompt_title"
    private const val KEY_PROMPT_SUBTITLE = "vault_prompt_subtitle"
    private const val KEY_SKIP_HIDE_CONFIRM = "vault_skip_hide_confirm"
    private const val KEY_KEY_INVALIDATED = "vault_key_invalidated"

    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEYSTORE_ALIAS = "folio_hidden_vault_biometric_key"

    const val DEFAULT_PROMPT_TITLE = "Unlock Hidden Albums"
    const val DEFAULT_PROMPT_SUBTITLE = "Touch the fingerprint sensor to open hidden albums"

    private fun prefs(context: Context): SharedPreferences {
        return try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                context,
                PREFS_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun getHiddenBuckets(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_HIDDEN_BUCKETS, emptySet())?.toSet() ?: emptySet()

    fun getHiddenMediaIds(context: Context): Set<Long> =
        prefs(context).getStringSet(KEY_HIDDEN_MEDIA, emptySet())
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()

    fun toggleAlbumHidden(context: Context, bucketId: String): Boolean {
        val current = getHiddenBuckets(context).toMutableSet()
        val nowHidden = if (current.contains(bucketId)) {
            current.remove(bucketId)
            false
        } else {
            current.add(bucketId)
            true
        }
        prefs(context).edit().putStringSet(KEY_HIDDEN_BUCKETS, current).apply()
        return nowHidden
    }

    fun toggleMediaHidden(context: Context, mediaId: Long): Boolean {
        val current = getHiddenMediaIds(context).map { it.toString() }.toMutableSet()
        val key = mediaId.toString()
        val nowHidden = if (current.contains(key)) {
            current.remove(key)
            false
        } else {
            current.add(key)
            true
        }
        prefs(context).edit().putStringSet(KEY_HIDDEN_MEDIA, current).apply()
        return nowHidden
    }

    fun isItemHidden(item: MediaItem, hiddenBuckets: Set<String>, hiddenMediaIds: Set<Long>): Boolean =
        item.bucketId in hiddenBuckets || item.id in hiddenMediaIds

    // --- Custom Vault PIN (salted SHA-256 stored in EncryptedSharedPreferences) ---

    private fun hashPin(pin: String, salt: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(pin.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(digest.digest(), Base64.NO_WRAP)
    }

    fun hasPin(context: Context): Boolean {
        val p = prefs(context)
        return !p.getString(KEY_PIN_HASH, null).isNullOrBlank() ||
            !p.getString(KEY_PIN_LEGACY, null).isNullOrBlank()
    }

    fun setPin(context: Context, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPin(pin, salt)
        prefs(context).edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, hash)
            .remove(KEY_PIN_LEGACY)
            .apply()
    }

    fun verifyPin(context: Context, pin: String): Boolean {
        val p = prefs(context)
        val storedHash = p.getString(KEY_PIN_HASH, null)
        val storedSalt = p.getString(KEY_PIN_SALT, null)
        if (!storedHash.isNullOrBlank() && !storedSalt.isNullOrBlank()) {
            val salt = runCatching { Base64.decode(storedSalt, Base64.NO_WRAP) }.getOrNull() ?: return false
            return MessageDigest.isEqual(
                storedHash.toByteArray(Charsets.UTF_8),
                hashPin(pin, salt).toByteArray(Charsets.UTF_8)
            )
        }
        val legacy = p.getString(KEY_PIN_LEGACY, null)
        if (legacy != null && legacy == pin) {
            setPin(context, pin)
            return true
        }
        return false
    }

    // --- Custom Fingerprint Lock Settings ---

    fun isFingerprintEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FINGERPRINT_ENABLED, true)

    fun setFingerprintEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_FINGERPRINT_ENABLED, enabled).apply()
    }

    fun isLockPerAlbumEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_LOCK_PER_ALBUM, true)

    fun setLockPerAlbumEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_LOCK_PER_ALBUM, enabled).apply()
    }

    fun getPromptTitle(context: Context): String =
        prefs(context).getString(KEY_PROMPT_TITLE, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_PROMPT_TITLE

    fun setPromptTitle(context: Context, title: String) {
        prefs(context).edit().putString(KEY_PROMPT_TITLE, title.trim()).apply()
    }

    fun getPromptSubtitle(context: Context): String =
        prefs(context).getString(KEY_PROMPT_SUBTITLE, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_PROMPT_SUBTITLE

    fun setPromptSubtitle(context: Context, subtitle: String) {
        prefs(context).edit().putString(KEY_PROMPT_SUBTITLE, subtitle.trim()).apply()
    }

    fun shouldSkipHideAlbumConfirm(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SKIP_HIDE_CONFIRM, false)

    fun setSkipHideAlbumConfirm(context: Context, skip: Boolean) {
        prefs(context).edit().putBoolean(KEY_SKIP_HIDE_CONFIRM, skip).apply()
    }

    fun isKeyInvalidated(context: Context): Boolean =
        prefs(context).getBoolean(KEY_KEY_INVALIDATED, false)

    private fun setKeyInvalidated(context: Context, invalidated: Boolean) {
        prefs(context).edit().putBoolean(KEY_KEY_INVALIDATED, invalidated).apply()
    }

    // --- Dedicated Strong Biometric (Fingerprint) Keystore Key ---

    fun canUseBiometric(context: Context): Boolean {
        val mgr = BiometricManager.from(context)
        return mgr.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
            .setUserAuthenticationRequired(true)
            .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
            .setInvalidatedByBiometricEnrollment(true)
            .build()
        gen.init(spec)
        return gen.generateKey()
    }

    fun rebindFingerprintKey(context: Context): Boolean {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (ks.containsAlias(KEYSTORE_ALIAS)) {
                ks.deleteEntry(KEYSTORE_ALIAS)
            }
            if (canUseBiometric(context)) {
                getOrCreateSecretKey()
            }
            setKeyInvalidated(context, false)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun createVaultCipher(): Cipher {
        val cipher = Cipher.getInstance(
            "${KeyProperties.KEY_ALGORITHM_AES}/${KeyProperties.BLOCK_MODE_CBC}/${KeyProperties.ENCRYPTION_PADDING_PKCS7}"
        )
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        return cipher
    }

    fun authenticate(
        activity: FragmentActivity,
        titleOverride: String? = null,
        subtitleOverride: String? = null,
        onSuccess: () -> Unit,
        onFallbackPin: () -> Unit,
        onFingerprintChanged: (() -> Unit)? = null
    ) {
        if (!isFingerprintEnabled(activity) || !canUseBiometric(activity)) {
            onFallbackPin()
            return
        }
        val cipher = try {
            createVaultCipher()
        } catch (_: KeyPermanentlyInvalidatedException) {
            setKeyInvalidated(activity, true)
            onFingerprintChanged?.invoke()
            onFallbackPin()
            return
        } catch (_: Exception) {
            onFallbackPin()
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    setKeyInvalidated(activity, false)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    when (errorCode) {
                        BiometricPrompt.ERROR_USER_CANCELED,
                        BiometricPrompt.ERROR_CANCELED -> Unit
                        else -> onFallbackPin()
                    }
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(titleOverride?.takeIf { it.isNotBlank() } ?: getPromptTitle(activity))
            .setSubtitle(subtitleOverride?.takeIf { it.isNotBlank() } ?: getPromptSubtitle(activity))
            .setNegativeButtonText("Use Vault PIN")
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .build()
        try {
            prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
        } catch (_: Exception) {
            onFallbackPin()
        }
    }
}
