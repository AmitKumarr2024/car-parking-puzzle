package com.traffic.escape.compat

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.traffic.escape.compat.subscription.SubscriptionEntitlement
import com.traffic.escape.compat.subscription.SubscriptionEntitlementState
import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal data class CachedSubscriptionEntitlement(
    val entitlement: SubscriptionEntitlement,
    val purchaseTokenHash: String?
)

internal class AndroidSubscriptionEntitlementCache(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun load(): CachedSubscriptionEntitlement {
        val envelope = preferences.getString(CACHE_KEY, null)
            ?: return CachedSubscriptionEntitlement(SubscriptionEntitlement(), null)
        return try {
            val encrypted = JSONObject(envelope)
            val iv = Base64.decode(encrypted.getString(IV_KEY), Base64.NO_WRAP)
            val bytes = Base64.decode(encrypted.getString(DATA_KEY), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(TAG_LENGTH_BITS, iv))
            val clear = cipher.doFinal(bytes)
            decode(String(clear, Charsets.UTF_8))
        } catch (failure: GeneralSecurityException) {
            clearCorruptCache(failure)
            CachedSubscriptionEntitlement(SubscriptionEntitlement(), null)
        } catch (failure: JSONException) {
            clearCorruptCache(failure)
            CachedSubscriptionEntitlement(SubscriptionEntitlement(), null)
        } catch (failure: IllegalArgumentException) {
            clearCorruptCache(failure)
            CachedSubscriptionEntitlement(SubscriptionEntitlement(), null)
        }
    }

    fun save(entitlement: SubscriptionEntitlement, purchaseTokenHash: String?) {
        val clear = JSONObject()
            .put(SCHEMA_KEY, entitlement.schemaVersion)
            .put(STATE_KEY, entitlement.state.name)
            .put(PRODUCT_KEY, entitlement.productId ?: JSONObject.NULL)
            .put(BASE_PLAN_KEY, entitlement.basePlanId ?: JSONObject.NULL)
            .put(EXPIRY_KEY, entitlement.expiryTimeMillis ?: JSONObject.NULL)
            .put(VERIFIED_KEY, entitlement.lastVerifiedTimeMillis ?: JSONObject.NULL)
            .put(TOKEN_HASH_KEY, purchaseTokenHash ?: JSONObject.NULL)
            .toString()
            .toByteArray(Charsets.UTF_8)
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
            val encrypted = JSONObject()
                .put(IV_KEY, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .put(DATA_KEY, Base64.encodeToString(cipher.doFinal(clear), Base64.NO_WRAP))
                .toString()
            if (!preferences.edit().putString(CACHE_KEY, encrypted).commit()) {
                Log.e(TAG, "Unable to persist the verified subscription cache.")
            }
        } catch (failure: GeneralSecurityException) {
            Log.e(TAG, "Unable to encrypt the verified subscription cache.", failure)
        }
    }

    private fun decode(clearText: String): CachedSubscriptionEntitlement {
        val payload = JSONObject(clearText)
        val version = payload.optInt(SCHEMA_KEY, 0)
        if (version != SubscriptionEntitlement.CURRENT_SCHEMA_VERSION) {
            throw JSONException("Unsupported subscription cache schema.")
        }
        val state = try {
            SubscriptionEntitlementState.valueOf(payload.getString(STATE_KEY))
        } catch (failure: IllegalArgumentException) {
            throw JSONException("Invalid cached subscription state.", failure)
        }
        var entitlement = SubscriptionEntitlement(
            state = state,
            productId = payload.optString(PRODUCT_KEY).takeUnless { it.isBlank() || it == "null" },
            basePlanId = payload.optString(BASE_PLAN_KEY).takeUnless { it.isBlank() || it == "null" },
            expiryTimeMillis = payload.optLong(EXPIRY_KEY).takeIf { payload.has(EXPIRY_KEY) && !payload.isNull(EXPIRY_KEY) },
            lastVerifiedTimeMillis = payload.optLong(VERIFIED_KEY).takeIf { payload.has(VERIFIED_KEY) && !payload.isNull(VERIFIED_KEY) },
            schemaVersion = version
        )
        if (
            entitlement.state in BENEFIT_STATES &&
            entitlement.expiryTimeMillis?.let { it <= System.currentTimeMillis() } == true
        ) {
            entitlement = entitlement.copy(state = SubscriptionEntitlementState.EXPIRED)
        }
        return CachedSubscriptionEntitlement(
            entitlement,
            payload.optString(TOKEN_HASH_KEY).takeUnless { it.isBlank() || it == "null" }
        )
    }

    private fun encryptionKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private fun clearCorruptCache(failure: Exception) {
        Log.w(TAG, "Discarding an unreadable subscription cache.", failure)
        preferences.edit().remove(CACHE_KEY).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "gridshift-subscription"
        const val CACHE_KEY = "verified-entitlement"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val KEY_ALIAS = "gridshift.subscription.entitlement.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_LENGTH_BITS = 128
        const val TAG = "SubscriptionCache"
        const val SCHEMA_KEY = "schemaVersion"
        const val STATE_KEY = "state"
        const val PRODUCT_KEY = "productId"
        const val BASE_PLAN_KEY = "basePlanId"
        const val EXPIRY_KEY = "expiryTimeMillis"
        const val VERIFIED_KEY = "lastVerifiedTimeMillis"
        const val TOKEN_HASH_KEY = "purchaseTokenHash"
        const val IV_KEY = "iv"
        const val DATA_KEY = "ciphertext"
        val BENEFIT_STATES = setOf(
            SubscriptionEntitlementState.ACTIVE,
            SubscriptionEntitlementState.IN_GRACE_PERIOD,
            SubscriptionEntitlementState.CANCELED_BUT_ACTIVE
        )
    }
}
