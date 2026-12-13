package com.calcsuite.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The settings store for the AI feature, kept apart from the app's own. */
private val Context.aiDataStore: DataStore<Preferences> by preferencesDataStore(name = "calcsuite_ai")

/**
 * The provider and model the user chose.
 *
 * The key itself is not here: it is kept by [AiCredentialStore], encrypted.
 *
 * @param provider which service to talk to.
 * @param model the model's name, which the user types.
 */
data class AiSettings(
    val provider: AiProvider = AiProvider.OPENAI,
    val model: String = "",
    /** True when a key has been saved for the provider. */
    val hasKey: Boolean = false,
) {
    /** True when the feature can be used. */
    val isConfigured: Boolean get() = model.isNotBlank() && hasKey

    companion object {
        val DEFAULT = AiSettings()
    }
}

/**
 * The wire format of one stored credential, as a pure seam.
 *
 * The DataStore value is `v1:<provider>:<b64iv>:<b64ct>` with a leading
 * `<provider>:` prefix used for isolation, so the complete value is
 * `<provider>:v1:<provider>:<b64iv>:<b64ct>`. Keeping the envelope rules here
 * lets a JVM test verify format, isolation and corruption handling without an
 * Android keystore or DataStore. Production uses exactly the same helpers.
 */
internal object AiCredentialEnvelope {
    const val VERSION = "v1"
    private val encoder = java.util.Base64.getEncoder()

    /** The parts of a well-formed, current-version envelope. */
    data class Parts(val providerId: String, val ivBase64: String, val ciphertextBase64: String)

    /** Builds the complete DataStore value for one provider's credential. */
    fun wrap(
        providerId: String,
        iv: ByteArray,
        ciphertext: ByteArray,
        version: String = VERSION,
    ): String = "$providerId:$version:$providerId:" +
        "${encoder.encodeToString(iv)}:${encoder.encodeToString(ciphertext)}"

    /** True when [stored] belongs to [providerId] (the isolation prefix). */
    fun matchesProvider(providerId: String, stored: String?): Boolean =
        stored?.startsWith("$providerId:") == true

    /** Parses the inner `version:provider:iv:ciphertext` envelope. */
    fun parts(stored: String?): Parts? {
        val inner = stored?.substringAfter(':', "") ?: return null
        val fields = inner.split(':')
        if (fields.size != 4 || fields[0] != VERSION) return null
        return Parts(fields[1], fields[2], fields[3])
    }
}

/**
 * AES-GCM envelope codec driven by an injected key. The Android keystore key
 * is supplied by [AiCredentialStore]; a JVM test supplies an ordinary AES key.
 */
internal class AiCredentialCodec(private val key: SecretKey) {
    fun encrypt(providerId: String, plain: String): String? = try {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val encrypted = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        AiCredentialEnvelope.wrap(providerId, cipher.iv, encrypted)
    } catch (_: Exception) {
        null
    }

    /** Reads the text back, or an empty string when it cannot be read. */
    fun decrypt(stored: String?): String {
        val parts = AiCredentialEnvelope.parts(stored) ?: return ""
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val iv = java.util.Base64.getDecoder().decode(parts.ivBase64)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val bytes = cipher.doFinal(java.util.Base64.getDecoder().decode(parts.ciphertextBase64))
            String(bytes, Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    /**
     * 25-F33 (Low): true when [stored] decrypts to a non-blank key under
     * this codec's key. A present-but-undecryptable envelope (keystore key
     * evicted or invalidated) otherwise looked exactly like a usable key:
     * hasKey was a prefix match, so settings showed a saved key while every
     * solve failed generically on an empty key.
     */
    fun canDecrypt(stored: String?): Boolean = decrypt(stored).isNotBlank()

    private companion object {
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}

/** Pure projection from persisted settings to [AiSettings], used by [AiConfigRepository]. */
internal object AiConfigState {

    /**
     * The preference key holding one provider's own model name (25-F23):
     * a model chosen for one provider is never offered to another.
     */
    fun modelKeyName(providerId: String): String = "ai_model_$providerId"
    fun settings(providerId: String?, model: String?, credential: String?): AiSettings {
        val provider = providerId?.let { AiProvider.byId(it) } ?: AiProvider.OPENAI
        return AiSettings(
            provider = provider,
            model = model ?: "",
            // The isolation prefix is the id as stored (or the default), before
            // an unknown id falls back to OPENAI for `provider`.
            hasKey = AiCredentialEnvelope.matchesProvider(
                providerId ?: AiProvider.OPENAI.id,
                credential,
            ),
        )
    }
}

/** The outcome of saving a credential, so the UI can never imply a silent failure. */
sealed interface CredentialSaveResult {
    data object Saved : CredentialSaveResult
    data object Failed : CredentialSaveResult
}

/**
 * Keeps the API key, encrypted with a key held in the Android keystore.
 *
 * The key never leaves the keystore, and what is written to the settings
 * store is the encrypted text, so the key cannot be read out of the app's
 * files. The plaintext is only held while a request is being built, and the
 * string is cleared as soon as the request has been made.
 */
class AiCredentialStore(context: Context) {

    private val store = context.aiDataStore
    private val codec: AiCredentialCodec by lazy { AiCredentialCodec(secretKey()) }

    /**
     * 25-F33 (Low): whether [stored] is this provider's envelope AND still
     * decrypts under the keystore key. A keystore-key failure while
     * building the codec counts as not usable, not as a crash.
     */
    internal fun isUsable(providerId: String, stored: String?): Boolean {
        if (!AiCredentialEnvelope.matchesProvider(providerId, stored)) return false
        return try {
            codec.canDecrypt(stored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /** Whether a usable key is saved for the provider (25-F33). */
    fun hasKey(provider: AiProvider): Flow<Boolean> =
        store.data.map { isUsable(provider.id, it[KEY_CREDENTIAL]) }

    /**
     * Saves the key for the provider.
     *
     * The key that was there for another provider is removed, so only one
     * provider is ever configured.
     */
    suspend fun save(provider: AiProvider, apiKey: String): CredentialSaveResult {
        // Encryption can fail (Keystore unavailable, key invalidated, ...).
        // Report it instead of returning silently with the UI none the wiser.
        // The codec is lazy because creating the Keystore key can fail too.
        val wrapped = try {
            codec.encrypt(provider.id, apiKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return CredentialSaveResult.Failed
        return try {
            store.edit { prefs ->
                prefs[KEY_CREDENTIAL] = wrapped
            }
            CredentialSaveResult.Saved
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A full disk is just as much a failed save as a failed encryption.
            CredentialSaveResult.Failed
        }
    }

    /** The key for the provider, or an empty string when there is none. */
    suspend fun load(provider: AiProvider): String {
        val stored = store.data.first()[KEY_CREDENTIAL] ?: return ""
        if (!AiCredentialEnvelope.matchesProvider(provider.id, stored)) return ""
        return try {
            codec.decrypt(stored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ""
        }
    }

    /** Removes the saved key. */
    suspend fun clear() {
        store.edit { it.remove(KEY_CREDENTIAL) }
    }

    /** The key in the keystore, made the first time it is wanted. */
    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "calcsuite_ai_key"
        val KEY_CREDENTIAL = stringPreferencesKey("ai_credential")
    }
}

/**
 * The provider, the model and the key, kept together.
 *
 * This is what the settings screen works with and what the feature reads
 * when it needs to make a request.
 */
class AiConfigRepository(
    context: Context,
    private val credentials: AiCredentialStore = AiCredentialStore(context),
) {
    private val store = context.aiDataStore

    /** The provider and the model the user chose. */
    val settings: Flow<AiSettings> = store.data.map { prefs ->
        val providerId = prefs[KEY_PROVIDER] ?: AiProvider.OPENAI.id
        AiConfigState.settings(
            providerId = prefs[KEY_PROVIDER],
            // 25-F23: the current provider's own model; the single legacy
            // key is read only as a fallback until it is migrated by
            // setProvider/setModel below.
            model = prefs[modelKey(providerId)] ?: prefs[KEY_MODEL],
            // 25-F33 (Low): an envelope that no longer decrypts must not
            // count as a saved key in settings either.
            credential = prefs[KEY_CREDENTIAL]?.takeIf { credentials.isUsable(providerId, it) },
        )
    }.catch { e ->
        if (e is CancellationException) throw e
        emit(AiSettings.DEFAULT)
    }

    /** Saves the provider and the model. */
    suspend fun setProvider(provider: AiProvider) =
        store.edit { prefs ->
            // 25-F23: migrate the legacy single model onto the provider it
            // was saved under, then switch. Each provider keeps its own.
            val legacy = prefs[KEY_MODEL]
            if (legacy != null) {
                val previousId = prefs[KEY_PROVIDER] ?: AiProvider.OPENAI.id
                if (prefs[modelKey(previousId)] == null) {
                    prefs[modelKey(previousId)] = legacy
                }
                prefs.remove(KEY_MODEL)
            }
            prefs[KEY_PROVIDER] = provider.id
        }

    /** Saves the model name for the current provider. */
    suspend fun setModel(model: String) = store.edit { prefs ->
        val providerId = prefs[KEY_PROVIDER] ?: AiProvider.OPENAI.id
        prefs[modelKey(providerId)] = model.trim()
        prefs.remove(KEY_MODEL)
    }

    /** Saves the key for the provider, reporting any failure to the caller. */
    suspend fun setApiKey(provider: AiProvider, apiKey: String): CredentialSaveResult =
        credentials.save(provider, apiKey)

    /** The key for the provider, or an empty string. */
    suspend fun apiKey(provider: AiProvider): String = credentials.load(provider)

    /** Removes the saved key. */
    suspend fun clearApiKey() = credentials.clear()

    private companion object {
        val KEY_PROVIDER = stringPreferencesKey("ai_provider")
        /** The pre-25-F23 single model key, read/migrated for compatibility. */
        val KEY_MODEL = stringPreferencesKey("ai_model")
        val KEY_CREDENTIAL = stringPreferencesKey("ai_credential")

        fun modelKey(providerId: String) =
            stringPreferencesKey(AiConfigState.modelKeyName(providerId))
    }
}
