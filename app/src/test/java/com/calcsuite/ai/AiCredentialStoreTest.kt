package com.calcsuite.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator

/**
 * JVM coverage of the AES-GCM credential envelope. The Android keystore and
 * DataStore cannot run in a plain unit test, so production uses the pure
 * [AiCredentialEnvelope] / [AiCredentialCodec] / [AiConfigState] seams and this
 * test injects an ordinary JVM AES key plus an in-memory single-slot store that
 * mirrors DataStore's one-credential semantics. No plaintext key ever reaches
 * the store.
 */
class AiCredentialStoreTest {

    private fun aesKey() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    private class InMemoryCredentialStore(private val codec: AiCredentialCodec) {
        var stored: String? = null
            private set

        fun save(provider: AiProvider, apiKey: String): Boolean {
            val wrapped = codec.encrypt(provider.id, apiKey) ?: return false
            // Same single slot as DataStore's KEY_CREDENTIAL: saving for another
            // provider replaces the previous value rather than adding a second.
            stored = wrapped
            return true
        }

        fun load(provider: AiProvider): String {
            val value = stored ?: return ""
            if (!AiCredentialEnvelope.matchesProvider(provider.id, value)) return ""
            return codec.decrypt(value)
        }

        fun hasKey(provider: AiProvider): Boolean =
            AiCredentialEnvelope.matchesProvider(provider.id, stored)

        fun clear() {
            stored = null
        }
    }

    @Test
    fun envelopeUsesTheVersionedProviderScopedWireFormat() {
        val wrapped = AiCredentialEnvelope.wrap(
            "openai", byteArrayOf(1, 2, 3), byteArrayOf(9, 8, 7),
        )
        assertEquals("openai:v1:openai:AQID:CQgH", wrapped)
        val parts = AiCredentialEnvelope.parts(wrapped)
        assertNotNull(parts)
        assertEquals("openai", parts!!.providerId)
        assertEquals("AQID", parts.ivBase64)
        assertEquals("CQgH", parts.ciphertextBase64)
        assertTrue(AiCredentialEnvelope.matchesProvider("openai", wrapped))
        assertFalse(AiCredentialEnvelope.matchesProvider("anthropic", wrapped))
        assertFalse(AiCredentialEnvelope.matchesProvider("openai", null))
        assertFalse(AiCredentialEnvelope.matchesProvider("openai", ""))
    }

    @Test
    fun envelopeRejectsMissingWrongVersionAndMalformedShapes() {
        assertNull(AiCredentialEnvelope.parts(null))
        assertNull(AiCredentialEnvelope.parts(""))
        assertNull(AiCredentialEnvelope.parts("openai"))
        assertNull(AiCredentialEnvelope.parts("openai:v1"))
        assertNull(AiCredentialEnvelope.parts("openai:v1:openai:AQID"))
        assertNull(AiCredentialEnvelope.parts("openai:v2:openai:AQID:CQcH"))
        assertNull(AiCredentialEnvelope.parts("openai:v1:openai:AQID:CQcH:extra"))
        // A well-shaped envelope with un-decodable base64 is accepted by the
        // parser and rejected by the codec: decrypt must never throw.
        val bad = AiCredentialCodec(aesKey())
        assertEquals("", bad.decrypt("openai:v1:openai:!!!:CQcH"))
        assertEquals("", bad.decrypt("openai:v1:openai:AQID:!!!"))
    }

    @Test
    fun roundTripRestoresUtf8KeysAndNeverStoresThePlaintext() {
        val codec = AiCredentialCodec(aesKey())
        val store = InMemoryCredentialStore(codec)
        val secret = "sk-🔑-é-中文-123"
        assertTrue(store.save(AiProvider.OPENAI, secret))
        val stored = store.stored!!
        assertFalse("plaintext leaked into storage", stored.contains(secret))
        assertFalse("plaintext prefix leaked into storage", stored.contains("sk-"))
        assertEquals(secret, store.load(AiProvider.OPENAI))
        assertEquals(secret, codec.decrypt(stored))
        assertTrue(store.hasKey(AiProvider.OPENAI))

        // A different key cannot read the value, even with a valid envelope.
        assertEquals("", AiCredentialCodec(aesKey()).decrypt(stored))
    }

    @Test
    fun repeatedSaveUsesAFreshInitialisationVector() {
        val store = InMemoryCredentialStore(AiCredentialCodec(aesKey()))
        assertTrue(store.save(AiProvider.OPENAI, "the-same-key"))
        val first = store.stored!!
        assertTrue(store.save(AiProvider.OPENAI, "the-same-key"))
        val second = store.stored!!
        assertFalse("GCM must randomise the IV", first == second)
        assertEquals("the-same-key", store.load(AiProvider.OPENAI))
    }

    @Test
    fun providersAreIsolatedAndOneSaveReplacesThePreviousCredential() {
        val store = InMemoryCredentialStore(AiCredentialCodec(aesKey()))
        assertTrue(store.save(AiProvider.OPENAI, "openai-key"))
        assertTrue(store.hasKey(AiProvider.OPENAI))
        assertFalse(store.hasKey(AiProvider.ANTHROPIC))

        // The single slot is overwritten: the old provider now has no key.
        assertTrue(store.save(AiProvider.ANTHROPIC, "anthropic-key"))
        assertEquals("", store.load(AiProvider.OPENAI))
        assertEquals("anthropic-key", store.load(AiProvider.ANTHROPIC))
        assertFalse(store.hasKey(AiProvider.OPENAI))
        assertTrue(store.hasKey(AiProvider.ANTHROPIC))
        assertTrue(store.stored!!.startsWith("anthropic:v1:anthropic:"))

        assertTrue(store.save(AiProvider.GEMINI, "gemini-key"))
        assertEquals("", store.load(AiProvider.ANTHROPIC))
        assertEquals("gemini-key", store.load(AiProvider.GEMINI))
        assertEquals("provider + version + provider + iv + ciphertext", 5, store.stored!!.split(":").size)

        store.clear()
        assertEquals("", store.load(AiProvider.GEMINI))
        assertFalse(store.hasKey(AiProvider.GEMINI))
        assertNull(store.stored)
    }

    @Test
    fun corruptCiphertextWrongVersionAndWrongProviderDegradeToEmpty() {
        val codec = AiCredentialCodec(aesKey())
        val store = InMemoryCredentialStore(codec)
        assertTrue(store.save(AiProvider.OPENAI, "sk-secret"))
        val stored = store.stored!!
        val parts = AiCredentialEnvelope.parts(stored)!!

        // Tamper with the ciphertext, keeping the envelope well-formed.
        val last = parts.ciphertextBase64.last()
        val replacement = if (last == 'A') 'B' else 'A'
        val tampered = "openai:v1:openai:${parts.ivBase64}:${parts.ciphertextBase64.dropLast(1)}$replacement"
        assertEquals("", codec.decrypt(tampered))

        // Version and provider mismatches are rejected before any crypto runs.
        assertEquals("", codec.decrypt(stored.replace(":v1:", ":v2:")))
        assertEquals("", store.load(AiProvider.ANTHROPIC))
    }

    @Test
    fun isConfiguredRequiresBothAModelAndAMatchingSavedKey() {
        val credential = AiCredentialCodec(aesKey()).encrypt(AiProvider.OPENAI.id, "sk-key")!!
        fun settings(provider: String? = "openai", model: String? = "gpt-4o", key: String? = credential) =
            AiConfigState.settings(provider, model, key)

        assertTrue(settings().isConfigured)
        assertTrue(settings(provider = null).isConfigured)
        assertFalse("a blank model is not configured", settings(model = "").isConfigured)
        assertFalse("a whitespace model is not configured", settings(model = "  ").isConfigured)
        assertFalse("no credential is not configured", settings(key = null).isConfigured)
        assertFalse(
            "a key for another provider does not configure this one",
            settings(provider = "anthropic").isConfigured,
        )
        assertTrue("settings still expose the chosen provider", settings().provider == AiProvider.OPENAI)
        assertEquals(
            "an unknown provider id falls back to OpenAI",
            AiProvider.OPENAI,
            AiConfigState.settings("unknown", "m", null).provider,
        )
        assertFalse(AiSettings.DEFAULT.isConfigured)
    }

    // 25-F33 (Low): an envelope that no longer decrypts under the keystore
    // key must read as "no usable key", not as a saved key.
    @Test
    fun canDecryptDistinguishesUsableFromUndecryptableEnvelopes() {
        val codec = AiCredentialCodec(aesKey())
        val stored = codec.encrypt(AiProvider.OPENAI.id, "sk-key")!!
        assertTrue(codec.canDecrypt(stored))
        assertFalse("a different key cannot read it", AiCredentialCodec(aesKey()).canDecrypt(stored))
        assertFalse(codec.canDecrypt(null))
        assertFalse(codec.canDecrypt(""))
        assertFalse(codec.canDecrypt("not an envelope"))
    }
}
