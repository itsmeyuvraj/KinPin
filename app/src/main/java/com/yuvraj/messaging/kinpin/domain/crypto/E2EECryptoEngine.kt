package com.yuvraj.messaging.kinpin.domain.crypto

import android.content.Context
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val ciphertextBase64: String,
    val ivBase64: String
)

/**
 * Real end-to-end encryption using ECDH (secp256r1 / P-256) key agreement
 * and AES-256-GCM authenticated encryption.
 *
 * Each device keeps its private key locally; only X.509 public keys are
 * published to Firestore's pin_directory and users collections.
 */
class E2EECryptoEngine(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keyPair: KeyPair by lazy { loadOrCreateIdentityKeyPair() }

    val publicKeyBase64: String
        get() = Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP)

    private fun loadOrCreateIdentityKeyPair(): KeyPair {
        val privB64 = prefs.getString(KEY_PRIVATE, null)
        val pubB64 = prefs.getString(KEY_PUBLIC, null)
        if (!privB64.isNullOrBlank() && !pubB64.isNullOrBlank()) {
            runCatching {
                val kf = KeyFactory.getInstance("EC")
                val priv = kf.generatePrivate(PKCS8EncodedKeySpec(Base64.decode(privB64, Base64.NO_WRAP)))
                val pub = kf.generatePublic(X509EncodedKeySpec(Base64.decode(pubB64, Base64.NO_WRAP)))
                return KeyPair(pub, priv)
            }
        }
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        val generated = kpg.generateKeyPair()
        prefs.edit()
            .putString(KEY_PRIVATE, Base64.encodeToString(generated.private.encoded, Base64.NO_WRAP))
            .putString(KEY_PUBLIC, Base64.encodeToString(generated.public.encoded, Base64.NO_WRAP))
            .apply()
        return generated
    }

    private fun decodePublicKey(base64: String): PublicKey {
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
    }

    private fun deriveSharedAesKey(peerPublicKeyBase64: String, privateKey: PrivateKey = keyPair.private): SecretKeySpec {
        val peerPub = decodePublicKey(peerPublicKeyBase64)
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(privateKey)
        agreement.doPhase(peerPub, true)
        val sharedSecret = agreement.generateSecret()
        val keyBytes = MessageDigest.getInstance("SHA-256").digest(sharedSecret + "kinpin-e2ee-v1".toByteArray())
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encrypt(plaintext: String, peerPublicKeyBase64: String): EncryptedPayload {
        val secretKey = deriveSharedAesKey(peerPublicKeyBase64)
        val iv = ByteArray(GCM_IV_LENGTH).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return EncryptedPayload(
            ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        )
    }

    fun decrypt(payload: EncryptedPayload, peerPublicKeyBase64: String): String {
        val secretKey = deriveSharedAesKey(peerPublicKeyBase64)
        val iv = Base64.decode(payload.ivBase64, Base64.NO_WRAP)
        val ciphertext = Base64.decode(payload.ciphertextBase64, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plaintext = cipher.doFinal(ciphertext)
        return String(plaintext, Charsets.UTF_8)
    }

    /**
     * Generates a 60-digit symmetric Signal-style Safety Number from both public keys.
     * Both participants see the exact same 12 groups of 5 digits.
     */
    fun computeSafetyNumber(peerPublicKeyBase64: String, peerPin: String, myPin: String): String {
        val ordered = listOf(
            "${myPin.uppercase()}:$publicKeyBase64",
            "${peerPin.uppercase()}:$peerPublicKeyBase64"
        ).sorted()
        val digest = MessageDigest.getInstance("SHA-512")
            .digest(ordered.joinToString("|").toByteArray(Charsets.UTF_8))
        val sb = StringBuilder()
        var idx = 0
        for (group in 0 until 12) {
            var num = 0L
            for (b in 0 until 4) {
                num = (num shl 8) or (digest[(idx++) % digest.size].toLong() and 0xFFL)
            }
            val block = (num % 100_000L).toString().padStart(5, '0')
            sb.append(block)
            if (group < 11) {
                sb.append(if ((group + 1) % 4 == 0) "\n" else "  ")
            }
        }
        return sb.toString()
    }

    /**
     * Produces a deterministic mock/demo peer public key for local preview mode.
     */
    fun generateEphemeralDemoPublicKey(seed: String): String {
        val cached = prefs.getString("demo_pub_$seed", null)
        if (!cached.isNullOrBlank()) return cached
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), SecureRandom())
        val pubB64 = Base64.encodeToString(kpg.generateKeyPair().public.encoded, Base64.NO_WRAP)
        prefs.edit().putString("demo_pub_$seed", pubB64).apply()
        return pubB64
    }

    companion object {
        private const val PREFS_NAME = "kinpin_e2ee_identity"
        private const val KEY_PRIVATE = "ec_private_pkcs8"
        private const val KEY_PUBLIC = "ec_public_x509"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
    }
}
