package org.cashero.ai.domain

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PinSecurity {
    private const val LEGACY_ITERATIONS = 120_000
    private const val V4_ITERATIONS = 65_536
    private const val V2_PREFIX = "v2:"
    private const val V3_PREFIX = "v3:"
    private const val V4_PREFIX = "v4:"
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

    private fun deriveHex(pin: String, saltHex: String, iterations: Int): String {
        val salt = saltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val derived = factory.generateSecret(spec).encoded
            try {
                derived.joinToString("") { "%02x".format(it) }
            } finally {
                derived.fill(0)
            }
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    fun hashPin(pin: String, saltHex: String): String {
        val hex = deriveHex(pin, saltHex, V4_ITERATIONS)
        return "$V4_PREFIX$V4_ITERATIONS:$hex"
    }

    fun needsUpgrade(storedHash: String): Boolean = !storedHash.startsWith(V4_PREFIX)

    fun verifyPin(pin: String, storedHash: String, saltHex: String): Boolean {
        if (!pin.matches(Regex("^\\d{4}$")) || storedHash.isBlank() || saltHex.isBlank()) return false
        if (!saltHex.matches(Regex("^[0-9a-fA-F]{16,}$")) || saltHex.length % 2 != 0) return false
        val (iterations, expectedHex) = when {
            storedHash.startsWith(V4_PREFIX) -> parseVersioned(storedHash.removePrefix(V4_PREFIX)) ?: return false
            storedHash.startsWith(V3_PREFIX) -> parseVersioned(storedHash.removePrefix(V3_PREFIX)) ?: return false
            storedHash.startsWith(V2_PREFIX) -> parseVersioned(storedHash.removePrefix(V2_PREFIX)) ?: return false
            else -> LEGACY_ITERATIONS to storedHash
        }
        val candidate = deriveHex(pin, saltHex, iterations)
        return MessageDigest.isEqual(candidate.toByteArray(), expectedHex.toByteArray())
    }

    private fun parseVersioned(raw: String): Pair<Int, String>? {
        val parts = raw.split(":", limit = 2)
        if (parts.size != 2) return null
        val iters = parts[0].toIntOrNull()?.takeIf { it in 1_000..500_000 } ?: return null
        val hex = parts[1]
        if (!hex.matches(Regex("^[0-9a-fA-F]{64}$"))) return null
        return iters to hex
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
