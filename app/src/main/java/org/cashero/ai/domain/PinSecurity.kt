package org.cashero.ai.domain

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinSecurity {
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private val random = SecureRandom()

    // Curated Cashero recovery wordlist (128 crisp memorable words)
    private val WORDS = listOf(
        "anchor", "apple", "arrow", "aspen", "atlas", "badge", "basin", "berry",
        "blade", "bloom", "breeze", "bridge", "brook", "cabin", "canyon", "cedar",
        "chalk", "charm", "cliff", "cloud", "clover", "comet", "coral", "crane",
        "crest", "crown", "delta", "drift", "eagle", "ember", "fable", "ferry",
        "field", "flint", "flora", "focus", "forest", "forge", "frost", "garden",
        "glade", "globe", "grain", "grove", "harbor", "haven", "hazel", "hearth",
        "heron", "hollow", "island", "ivory", "jasper", "kelp", "kite", "lantern",
        "larch", "laurel", "ledger", "lemon", "lichen", "linen", "lotus", "maple",
        "marble", "meadow", "melon", "mint", "mirror", "moss", "nectar", "oak",
        "ocean", "olive", "opal", "orbit", "orchid", "otter", "palm", "pebble",
        "petal", "pine", "plume", "pond", "poplar", "prism", "quartz", "raven",
        "reed", "ridge", "ripple", "river", "robin", "sage", "sail", "sand",
        "shell", "shore", "silver", "slate", "snow", "solar", "spark", "spruce",
        "stone", "stream", "summit", "sun", "swift", "terra", "thistle", "timber",
        "torch", "trail", "tulip", "valley", "vault", "verge", "vine", "wave",
        "willow", "wind", "wren", "yarrow", "zenith", "zephyr", "birch", "creek"
    )

    fun generateSaltHex(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPin(pin: String, saltHex: String): String {
        val salt = saltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val derived = factory.generateSecret(spec).encoded
        return derived.joinToString("") { "%02x".format(it) }
    }

    fun verifyPin(pin: String, storedHash: String, saltHex: String): Boolean {
        if (!pin.matches(Regex("^\\d{4}$")) || storedHash.isBlank() || saltHex.isBlank()) return false
        val candidate = hashPin(pin, saltHex)
        return MessageDigest.isEqual(candidate.toByteArray(), storedHash.toByteArray())
    }

    fun generateRecoveryPhrase(): List<String> =
        List(12) { WORDS[random.nextInt(WORDS.size)] }

    fun hashRecoveryPhrase(phrase: String): String {
        val normalized = phrase.trim().lowercase().replace(Regex("\\s+"), " ")
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun verifyRecoveryPhrase(input: String, storedHash: String): Boolean {
        if (storedHash.isBlank()) return false
        val candidate = hashRecoveryPhrase(input)
        return MessageDigest.isEqual(candidate.toByteArray(), storedHash.toByteArray())
    }
}
