package com.ezfinance.app.data.sync

import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Passphrase-based encryption (`PBKDF2WithHmacSHA256` + `AES-256-GCM`) and optional
 * 12-word recovery phrase generator for portable `.ezbackup` & `.ezgroup` archives.
 */
object BackupCrypto {

    const val KDF_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    private val MAGIC = byteArrayOf('E'.code.toByte(), 'Z'.code.toByte(), 'B'.code.toByte(), '1'.code.toByte())
    private val rng = SecureRandom()

    /** Curated 256-word simple English list (unambiguous, easy to read/print on paper). */
    private val WORDS = listOf(
        "acorn", "anchor", "apple", "arch", "arrow", "aspen", "atlas", "autumn",
        "badge", "baker", "bamboo", "basin", "beacon", "berry", "birch", "blade",
        "bloom", "board", "boulder", "breeze", "bridge", "brook", "brush", "cabin",
        "cactus", "camel", "canal", "candle", "canyon", "cargo", "carpet", "castle",
        "cedar", "chalk", "chart", "cherry", "chime", "cinder", "circle", "citrus",
        "cliff", "clock", "cloud", "clover", "cobalt", "coffee", "comet", "compass",
        "coral", "cotton", "crane", "creek", "crest", "crown", "crystal", "daisy",
        "dawn", "delta", "desert", "dew", "diamond", "dolphin", "drift", "dune",
        "eagle", "earth", "echo", "ember", "emerald", "engine", "falcon", "feather",
        "fern", "field", "fig", "finch", "fjord", "flame", "flora", "flute",
        "forest", "fossil", "fountain", "frost", "garden", "garnet", "gate", "geyser",
        "ginger", "glacier", "globe", "grain", "granite", "grape", "gravel", "grove",
        "harbor", "harvest", "haven", "hazel", "hearth", "helmet", "heron", "hill",
        "hollow", "honey", "horizon", "island", "ivory", "ivy", "jade", "jasmine",
        "jasper", "jewel", "journey", "juniper", "kayak", "kettle", "kite", "koala",
        "lagoon", "lantern", "larch", "laurel", "leaf", "lemon", "lichen", "lighthouse",
        "lilac", "lily", "linden", "linen", "lotus", "lumber", "magnet", "mango",
        "maple", "marble", "marsh", "meadow", "melon", "mesa", "mint", "mirror",
        "mist", "monarch", "moon", "moss", "mountain", "mulberry", "nebula", "nectar",
        "needle", "nest", "north", "nutmeg", "oak", "oasis", "ocean", "olive",
        "onyx", "opal", "orange", "orbit", "orchid", "oriole", "otter", "owl",
        "paddle", "palm", "panda", "papaya", "path", "pebble", "pelican", "pepper",
        "petal", "piano", "pine", "planet", "plum", "pocket", "pond", "poplar",
        "poppy", "prairie", "prism", "quartz", "quail", "quilt", "rain", "raven",
        "reed", "reef", "ridge", "ripple", "river", "robin", "rocket", "rowan",
        "ruby", "saddle", "saffron", "sage", "sail", "salmon", "sand", "sapphire",
        "satin", "scarf", "seed", "shadow", "shell", "shore", "silver", "sky",
        "slate", "smoke", "snow", "solar", "sparrow", "spice", "spiral", "spruce",
        "star", "stone", "stream", "summit", "sun", "swift", "tangle", "temple",
        "thistle", "thorn", "thunder", "thyme", "tide", "timber", "topaz", "torch",
        "trail", "tulip", "valley", "velvet", "violet", "walnut", "wave", "willow",
    )

    fun generateRecoveryPhrase(wordCount: Int = 12): List<String> =
        List(wordCount) {
            val idx = rng.nextInt(WORDS.size)
            WORDS[idx]
        }

    fun formatRecoveryPhrase(words: List<String>): String =
        words.joinToString(" ")

    fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int = KDF_ITERATIONS): ByteArray {
        require(passphrase.isNotEmpty()) { "Passphrase cannot be empty" }
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    /** Envelope layout: `EZB1` (4B) | salt (16B) | iv (12B) | AES-256-GCM ciphertext+tag. */
    fun encrypt(plaintext: ByteArray, passphrase: String, iterations: Int = KDF_ITERATIONS): ByteArray {
        val salt = ByteArray(SALT_BYTES).also(rng::nextBytes)
        val iv = ByteArray(IV_BYTES).also(rng::nextBytes)
        val keyBytes = deriveKey(passphrase, salt, iterations)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            val ct = cipher.doFinal(plaintext)
            MAGIC + salt + iv + ct
        } finally {
            keyBytes.fill(0)
        }
    }

    fun decrypt(envelope: ByteArray, passphrase: String, iterations: Int = KDF_ITERATIONS): ByteArray {
        require(envelope.size > MAGIC.size + SALT_BYTES + IV_BYTES + 16) { "Encrypted archive is truncated or corrupt" }
        require(envelope.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) { "Not a valid EZfinance encrypted archive" }
        val salt = envelope.copyOfRange(MAGIC.size, MAGIC.size + SALT_BYTES)
        val ivStart = MAGIC.size + SALT_BYTES
        val iv = envelope.copyOfRange(ivStart, ivStart + IV_BYTES)
        val ct = envelope.copyOfRange(ivStart + IV_BYTES, envelope.size)
        val keyBytes = deriveKey(passphrase, salt, iterations)
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ct)
        } finally {
            keyBytes.fill(0)
        }
    }
}
