package com.rigatoni534.pastaplayer.sync

import java.math.BigInteger
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object Secrets {
    private val random = SecureRandom()

    fun bytes(n: Int) = ByteArray(n).also(random::nextBytes)
    /** Six digits, any of them. */
    fun code(): String = "%06d".format(random.nextInt(1_000_000))

    fun hash(vararg parts: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run {
        // Each with its length, so what's in one can't pass for the start of the next.
        for (p in parts) {
            update(byteArrayOf((p.size shr 24).toByte(), (p.size shr 16).toByte(), (p.size shr 8).toByte(), p.size.toByte()))
            update(p)
        }
        digest()
    }

    fun sign(key: ByteArray, text: String): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(key, "HmacSHA256"))
        doFinal(text.toByteArray())
    }

    fun same(a: ByteArray, b: ByteArray) = MessageDigest.isEqual(a, b)

    const val NonceSize = 12

    /** Locks [plain] with [key], for this [purpose] only. Opens with [open], unless a single bit of either changed. */
    fun seal(key: ByteArray, purpose: String, plain: ByteArray): ByteArray {
        val nonce = bytes(NonceSize)
        return nonce + cipher(Cipher.ENCRYPT_MODE, key, nonce, purpose).doFinal(plain)
    }

    /** What's in there, or null if it isn't from someone with the [key], or is for something else. */
    fun open(key: ByteArray, purpose: String, sealed: ByteArray): ByteArray? {
        if (sealed.size < NonceSize + 16) return null
        return try {
            cipher(Cipher.DECRYPT_MODE, key, sealed.copyOf(NonceSize), purpose).doFinal(sealed, NonceSize, sealed.size - NonceSize)
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    private fun cipher(mode: Int, key: ByteArray, nonce: ByteArray, purpose: String) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        updateAAD(purpose.toByteArray())
    }
}

internal fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }
internal fun String.unhex(): ByteArray = ByteArray(length / 2) { substring(it * 2, it * 2 + 2).toInt(16).toByte() }

/**
 * Turns a short code both devices know into a long key only they know (SPEKE): a Diffie-Hellman
 * exchange whose starting point is the code. Listening in gives nothing to try codes against, and
 * someone in the middle gets one guess per attempt.
 */
internal class CodeExchange(code: String) {
    private val secret = BigInteger(1, Secrets.bytes(32))
    private val start: BigInteger
    val public: BigInteger

    init {
        // As long as the prime, and squared, so it's always in the big half of the group.
        val wide = (0 until 8).fold(ByteArray(0)) { all, i -> all + Secrets.hash("pastaplayer code".toByteArray(), byteArrayOf(i.toByte()), code.toByteArray()) }
        start = BigInteger(1, wide).mod(Prime).modPow(BigInteger.valueOf(2), Prime)
        public = start.modPow(secret, Prime)
    }

    /** The key, given the other side's number; null if that number is a trick. */
    fun key(theirs: BigInteger, asker: String, answerer: String, askerPublic: BigInteger, answererPublic: BigInteger): ByteArray? {
        if (theirs <= BigInteger.ONE || theirs >= Prime - BigInteger.ONE) return null
        val shared = theirs.modPow(secret, Prime)
        if (shared == BigInteger.ONE) return null
        return Secrets.hash(asker.toByteArray(), answerer.toByteArray(), askerPublic.toByteArray(), answererPublic.toByteArray(), shared.toByteArray())
    }

    companion object {
        /** The 2048-bit group from RFC 3526. */
        val Prime = BigInteger(
            "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E088A67CC74020BBEA63B139B22514A08798E3404DD" +
                "EF9519B3CD3A431B302B0A6DF25F14374FE1356D6D51C245E485B576625E7EC6F44C42E9A637ED6B0BFF5CB6F406B7ED" +
                "EE386BFB5A899FA5AE9F24117C4B1FE649286651ECE45B3DC2007CB8A163BF0598DA48361C55D39A69163FA8FD24CF5F" +
                "83655D23DCA3AD961C62F356208552BB9ED529077096966D670C354E4ABC9804F1746C08CA18217C32905E462E36CE3B" +
                "E39E772C180E86039B2783A2EC07A28FB5C55DF06F4C52C9DE2BCBF6955817183995497CEA956AE515D2261898FA0510" +
                "15728E5A8AACAA68FFFFFFFFFFFFFFFF",
            16,
        )
    }
}
