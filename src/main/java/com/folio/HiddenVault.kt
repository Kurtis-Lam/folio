package com.folio

import android.content.Context
import android.content.SharedPreferences
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

object HiddenVault {
    private const val PREFS_NAME = "folio_hidden_vault_prefs"
    private const val KEY_HIDDEN_BUCKETS = "hidden_bucket_ids"
    private const val KEY_HIDDEN_MEDIA = "hidden_media_ids"
    private const val KEY_PIN = "vault_pin"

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

    fun hasPin(context: Context): Boolean = !prefs(context).getString(KEY_PIN, null).isNullOrBlank()

    fun setPin(context: Context, pin: String) {
        prefs(context).edit().putString(KEY_PIN, pin).apply()
    }

    fun verifyPin(context: Context, pin: String): Boolean =
        prefs(context).getString(KEY_PIN, null) == pin

    fun canUseBiometric(context: Context): Boolean {
        val mgr = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        return mgr.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate(
        activity: FragmentActivity,
        onSuccess: () -> Unit,
        onFallbackPin: () -> Unit
    ) {
        if (!canUseBiometric(activity)) {
            onFallbackPin()
            return
        }
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        onFallbackPin()
                    }
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Hidden Albums")
            .setSubtitle("Verify your identity to access private photos and albums")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(promptInfo)
    }
}
