package com.ezfinance.app.data.sync

import java.math.BigInteger
import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Pure Kotlin Nostr & E2EE cryptographic primitives (zero third-party native dependencies,
 * 100% JVM unit-testable, AGPL-3.0 safe).
 *
 * Implements:
 * - SHA-256 & BIP-0340 tagged hashes
 * - secp256k1 point arithmetic & BIP-340 Schnorr signing / verification
 * - Bech32 encoding (`npub` / `nsec`)
 * - NIP-01 event ID, signing & verification
 * - Two-layer AES-256-GCM content sealing (`ezf1:` format, 12-byte IV, 128-bit auth tag)
 * - 6-char invite discovery code derivation (`ezf-disc/` + `ezf-inv/`)
 * - Opaque `#t` channel tag derivation (`SHA256("ezf-chan:" + groupSecret)`)
 * - Safe `ezfinance://join?v=1#<fragment>` invite URI codec (secret never in query params)
 */
object NostrCrypto {

    private val P = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEFFFFFC2F", 16)
    private val N = BigInteger("FFFFFFFFFFFFFFFFFFFFFFFFFFFFFFFEBAAEDCE6AF48A03BBFD25E8CD0364141", 16)
    private val GX = BigInteger("79BE667EF9DCBBAC55A06295CE870B07029BFCDB2DCE28D959F2815B16F81798", 16)
    private val GY = BigInteger("483ADA7726A3C4655DA4FBFC0E1108A8FD17B448A68554199C47D08FFB10D4B8", 16)
    private val SQRT_EXP = P.add(BigInteger.ONE).shiftRight(2)
    private val TWO = BigInteger.valueOf(2)
    private val THREE = BigInteger.valueOf(3)
    private val SEVEN = BigInteger.valueOf(7)

    private val rng = SecureRandom()
    private val CODE_ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    private const val BECH32_CHARSET = "qpzry9x8gf2tvdw0s3jn54khce6mua7l"
    private val BECH32_GEN = intArrayOf(0x3b6a57b2, 0x26508e6d, 0x1ea119fa, 0x3d4233dd, 0x2a1462b3)

    private const val AES_PREFIX = "ezf1:"
    private const val INVITE_PBKDF2_PREFIX = "ezf2:"
    private const val PBKDF2_SALT_BYTES = 16
    const val INVITE_PBKDF2_ITERATIONS = 600_000
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private data class Point(val x: BigInteger, val y: BigInteger)

    private val G = Point(GX, GY)

    data class KeyPair(
        val secretHex: String,
        val pubHex: String,
        val npub: String,
    )

    data class NostrEvent(
        val id: String,
        val pubkey: String,
        val createdAt: Long,
        val kind: Int,
        val tags: List<List<String>>,
        val content: String,
        val sig: String,
    )

    data class InviteLinkPayload(
        val groupId: String,
        val groupSecretHex: String,
        val name: String,
        val emoji: String = "🍕",
        val type: String = "Trip",
        val relays: List<String> = emptyList(),
        val inviteCode: String = "",
        val driveFolderUrl: String? = null,
        val creatorPubKey: String? = null,
        val authToken: String? = null,
        val currency: String = "INR",
        val keyEpoch: Int = 1,
        val oldRecordsPolicy: String = "all",
    )

    fun randomBytes(count: Int): ByteArray = ByteArray(count).also(rng::nextBytes)

    fun randomSecretHex(): String {
        while (true) {
            val bytes = randomBytes(32)
            val d = BigInteger(1, bytes)
            if (d > BigInteger.ZERO && d < N) return bytes.toHex()
        }
    }

    fun sha256(data: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(data)

    fun sha256Hex(data: ByteArray): String = sha256(data).toHex()

    fun taggedHash(tag: String, msg: ByteArray): ByteArray {
        val tagHash = sha256(tag.toByteArray(StandardCharsets.UTF_8))
        return sha256(tagHash + tagHash + msg)
    }

    fun ByteArray.toHex(): String {
        val sb = StringBuilder(size * 2)
        for (b in this) {
            val v = b.toInt() and 0xFF
            sb.append("0123456789abcdef"[v ushr 4])
            sb.append("0123456789abcdef"[v and 0x0F])
        }
        return sb.toString()
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex length" }
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) {
            val hi = clean[i * 2].digitToInt(16)
            val lo = clean[i * 2 + 1].digitToInt(16)
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    private fun BigInteger.to32Bytes(): ByteArray {
        val raw = toByteArray()
        return when {
            raw.size == 32 -> raw
            raw.size > 32 -> raw.copyOfRange(raw.size - 32, raw.size)
            else -> ByteArray(32 - raw.size) + raw
        }
    }

    private fun modP(v: BigInteger): BigInteger = v.mod(P)
    private fun modN(v: BigInteger): BigInteger = v.mod(N)

    private fun pointAdd(p1: Point?, p2: Point?): Point? {
        if (p1 == null) return p2
        if (p2 == null) return p1
        if (p1.x == p2.x) {
            return if (modP(p1.y.add(p2.y)) == BigInteger.ZERO) null else pointDouble(p1)
        }
        val dy = modP(p2.y.subtract(p1.y))
        val dx = modP(p2.x.subtract(p1.x))
        val lam = modP(dy.multiply(dx.modInverse(P)))
        val x3 = modP(lam.multiply(lam).subtract(p1.x).subtract(p2.x))
        val y3 = modP(lam.multiply(p1.x.subtract(x3)).subtract(p1.y))
        return Point(x3, y3)
    }

    private fun pointDouble(p: Point?): Point? {
        if (p == null || p.y == BigInteger.ZERO) return null
        val num = modP(THREE.multiply(p.x).multiply(p.x))
        val den = modP(TWO.multiply(p.y))
        val lam = modP(num.multiply(den.modInverse(P)))
        val x3 = modP(lam.multiply(lam).subtract(TWO.multiply(p.x)))
        val y3 = modP(lam.multiply(p.x.subtract(x3)).subtract(p.y))
        return Point(x3, y3)
    }

    private fun pointMul(kInput: BigInteger, p: Point): Point? {
        var k = modN(kInput)
        if (k == BigInteger.ZERO) return null
        var result: Point? = null
        var addend: Point? = p
        while (k > BigInteger.ZERO) {
            if (k.testBit(0)) result = pointAdd(result, addend)
            addend = pointDouble(addend)
            k = k.shiftRight(1)
        }
        return result
    }

    private fun liftX(x: BigInteger): Point? {
        if (x < BigInteger.ZERO || x >= P) return null
        val y2 = modP(x.modPow(THREE, P).add(SEVEN))
        var y = y2.modPow(SQRT_EXP, P)
        if (modP(y.multiply(y)) != y2) return null
        if (y.testBit(0)) y = P.subtract(y)
        return Point(x, y)
    }

    fun generateKeyPair(): KeyPair = keyPairFromSecretHex(randomSecretHex())

    fun keyPairFromSecretHex(secretHex: String): KeyPair {
        val sk = hexToBytes(secretHex)
        require(sk.size == 32) { "Secret key must be 32 bytes" }
        val d = BigInteger(1, sk)
        require(d > BigInteger.ZERO && d < N) { "Secret key out of range" }
        val pt = pointMul(d, G) ?: error("Invalid curve point")
        val pubBytes = pt.x.to32Bytes()
        return KeyPair(
            secretHex = sk.toHex(),
            pubHex = pubBytes.toHex(),
            npub = bech32Encode("npub", pubBytes),
        )
    }

    fun schnorrSign(msg32: ByteArray, secretBytes: ByteArray, aux32: ByteArray = randomBytes(32)): ByteArray {
        require(msg32.size == 32 && secretBytes.size == 32 && aux32.size == 32) { "Expected 32-byte inputs" }
        val d0 = BigInteger(1, secretBytes)
        require(d0 > BigInteger.ZERO && d0 < N) { "Secret key out of range" }
        val p0 = pointMul(d0, G) ?: error("Invalid curve point")
        val d = if (!p0.y.testBit(0)) d0 else N.subtract(d0)
        val px = p0.x.to32Bytes()
        val aHash = taggedHash("BIP0340/aux", aux32)
        val dBytes = d.to32Bytes()
        val t = ByteArray(32) { i -> (dBytes[i].toInt() xor aHash[i].toInt()).toByte() }
        val rand = taggedHash("BIP0340/nonce", t + px + msg32)
        val k0 = modN(BigInteger(1, rand))
        require(k0 != BigInteger.ZERO) { "Zero nonce generated" }
        val rPt = pointMul(k0, G) ?: error("Invalid nonce point")
        val k = if (!rPt.y.testBit(0)) k0 else N.subtract(k0)
        val rx = rPt.x.to32Bytes()
        val e = modN(BigInteger(1, taggedHash("BIP0340/challenge", rx + px + msg32)))
        val s = modN(k.add(e.multiply(d))).to32Bytes()
        val sig = rx + s
        check(schnorrVerify(msg32, px, sig)) { "Self-check failed for BIP-340 signature" }
        return sig
    }

    fun schnorrVerify(msg32: ByteArray, pub32: ByteArray, sig64: ByteArray): Boolean {
        if (msg32.size != 32 || pub32.size != 32 || sig64.size != 64) return false
        val rxBytes = sig64.copyOfRange(0, 32)
        val sBytes = sig64.copyOfRange(32, 64)
        val r = BigInteger(1, rxBytes)
        val s = BigInteger(1, sBytes)
        if (r >= P || s >= N) return false
        val pt = liftX(BigInteger(1, pub32)) ?: return false
        val e = modN(BigInteger(1, taggedHash("BIP0340/challenge", rxBytes + pub32 + msg32)))
        val p1 = pointMul(s, G)
        val p2 = pointMul(N.subtract(e), pt)
        val rPt = pointAdd(p1, p2) ?: return false
        return !rPt.y.testBit(0) && rPt.x == r
    }

    /** Sign arbitrary UTF-8 payload using member's secret key (inner op authenticity). */
    fun signPayload(payload: String, secretHex: String): String {
        val digest = sha256(payload.toByteArray(StandardCharsets.UTF_8))
        return schnorrSign(digest, hexToBytes(secretHex)).toHex()
    }

    fun verifyPayloadSignature(payload: String, pubHex: String, sigHex: String): Boolean = runCatching {
        val digest = sha256(payload.toByteArray(StandardCharsets.UTF_8))
        schnorrVerify(digest, hexToBytes(pubHex), hexToBytes(sigHex))
    }.getOrDefault(false)

    // ---- Bech32 (for displayable npub / nsec) ----
    private fun bech32PolyMod(values: IntArray): Int {
        var chk = 1
        for (v in values) {
            val b = chk ushr 25
            chk = ((chk and 0x1ffffff) shl 5) xor v
            for (j in 0 until 5) {
                if (((b ushr j) and 1) != 0) chk = chk xor BECH32_GEN[j]
            }
        }
        return chk
    }

    private fun bech32HrpExpand(hrp: String): IntArray {
        val out = IntArray(hrp.length * 2 + 1)
        for (i in hrp.indices) {
            out[i] = hrp[i].code ushr 5
            out[hrp.length + 1 + i] = hrp[i].code and 31
        }
        return out
    }

    private fun convertTo5Bit(bytes: ByteArray): List<Int> {
        var acc = 0
        var bits = 0
        val out = ArrayList<Int>(bytes.size * 2)
        for (b in bytes) {
            acc = (acc shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                out.add((acc ushr bits) and 31)
            }
        }
        if (bits > 0) out.add((acc shl (5 - bits)) and 31)
        return out
    }

    fun bech32Encode(hrp: String, bytes: ByteArray): String {
        val data = convertTo5Bit(bytes)
        val expanded = bech32HrpExpand(hrp)
        val combined = IntArray(expanded.size + data.size + 6)
        System.arraycopy(expanded, 0, combined, 0, expanded.size)
        data.forEachIndexed { idx, v -> combined[expanded.size + idx] = v }
        val poly = bech32PolyMod(combined) xor 1
        val sb = StringBuilder(hrp.length + 1 + data.size + 6)
        sb.append(hrp).append('1')
        data.forEach { sb.append(BECH32_CHARSET[it]) }
        for (i in 0 until 6) {
            sb.append(BECH32_CHARSET[(poly ushr (5 * (5 - i))) and 31])
        }
        return sb.toString()
    }

    // ---- NIP-01 Event ID & Ephemeral Signing ----
    private fun jsonEscape(value: String): String = buildString(value.length + 2) {
        append('"')
        for (c in value) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
            }
        }
        append('"')
    }

    fun computeEventId(
        pubkey: String,
        createdAt: Long,
        kind: Int,
        tags: List<List<String>>,
        content: String,
    ): String {
        val tagsJson = tags.joinToString(",", "[", "]") { tag ->
            tag.joinToString(",", "[", "]") { jsonEscape(it) }
        }
        val serialized = "[0,${jsonEscape(pubkey)},$createdAt,$kind,$tagsJson,${jsonEscape(content)}]"
        return sha256Hex(serialized.toByteArray(StandardCharsets.UTF_8))
    }

    /**
     * Sign a NIP-01 event with the provided keypair (use a fresh ephemeral [generateKeyPair]
     * per group op so public relays cannot link events to a single user or group pubkey).
     */
    fun signEvent(
        kind: Int,
        tags: List<List<String>>,
        content: String,
        secretHex: String,
        createdAt: Long = System.currentTimeMillis() / 1000L,
    ): NostrEvent {
        val kp = keyPairFromSecretHex(secretHex)
        val id = computeEventId(kp.pubHex, createdAt, kind, tags, content)
        val sig = schnorrSign(hexToBytes(id), hexToBytes(kp.secretHex)).toHex()
        return NostrEvent(id = id, pubkey = kp.pubHex, createdAt = createdAt, kind = kind, tags = tags, content = content, sig = sig)
    }

    fun verifyEvent(event: NostrEvent): Boolean = runCatching {
        val expected = computeEventId(event.pubkey, event.createdAt, event.kind, event.tags, event.content)
        if (expected != event.id) return false
        schnorrVerify(hexToBytes(event.id), hexToBytes(event.pubkey), hexToBytes(event.sig))
    }.getOrDefault(false)

    // ---- AES-256-GCM Content Sealing (`ezf1:`) ----
    fun seal(key32: ByteArray, plaintextUtf8: String): String {
        require(key32.size == 32) { "AES-256 key must be 32 bytes" }
        val iv = randomBytes(GCM_IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key32, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plaintextUtf8.toByteArray(StandardCharsets.UTF_8))
        return AES_PREFIX + Base64.getEncoder().encodeToString(iv + ct)
    }

    fun open(key32: ByteArray, sealedContent: String): String {
        require(key32.size == 32) { "AES-256 key must be 32 bytes" }
        require(sealedContent.startsWith(AES_PREFIX)) { "Unsupported ciphertext prefix" }
        val blob = Base64.getDecoder().decode(sealedContent.removePrefix(AES_PREFIX))
        require(blob.size > GCM_IV_BYTES + 16) { "Ciphertext truncated" }
        val iv = blob.copyOfRange(0, GCM_IV_BYTES)
        val ct = blob.copyOfRange(GCM_IV_BYTES, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key32, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ct), StandardCharsets.UTF_8)
    }

    // ---- Opaque channel tag + 6-char invite code codec ----
    /** Relays only see this opaque hex tag—never group names or real group UUIDs. */
    fun channelTag(groupSecretHex: String): String =
        sha256Hex("ezf-chan:${groupSecretHex.lowercase()}".toByteArray(StandardCharsets.UTF_8))

    /** Unbiased 8-character invite code using rejection sampling (alphabet size 31, max unbiased byte 247). */
    fun generateInviteCode(): String {
        val alphaLen = CODE_ALPHABET.length // 31
        val limit = (256 / alphaLen) * alphaLen // 248
        return buildString(8) {
            while (length < 8) {
                val buf = randomBytes(12)
                for (b in buf) {
                    val v = b.toInt() and 0xFF
                    if (v < limit) {
                        append(CODE_ALPHABET[v % alphaLen])
                        if (length == 8) break
                    }
                }
            }
        }
    }

    /** Full 128-bit random claim token (16 bytes -> 32 lowercase hex chars). */
    fun generateClaimToken128(): String = randomBytes(16).toHex()

    /** Keyed HMAC-SHA256 claim proof binding group secret, placeholder member ID, and raw 128-bit claim token. */
    fun claimTokenMac(groupSecretHex: String, memberId: String, rawToken: String): String {
        val keyBytes = hexToBytes(groupSecretHex)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        return mac.doFinal("ezf-claim:$memberId:${rawToken.trim()}".toByteArray(StandardCharsets.UTF_8)).toHex()
    }

    /** Constant-time equality comparison for MAC/hash verification. */
    fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) diff = diff or (a[i].code xor b[i].code)
        return diff == 0
    }

    // ---- Group key rotation: secp256k1 ECDH + HKDF-SHA256 + AES-256-GCM ----

    /** X-coordinate ECDH shared secret between a local secret key and a peer x-only public key. */
    fun ecdhSharedSecretX(secretHex: String, peerPubHex: String): ByteArray {
        val d = BigInteger(1, hexToBytes(secretHex))
        require(d > BigInteger.ZERO && d < N) { "Secret key out of range" }
        val peer = liftX(BigInteger(1, hexToBytes(peerPubHex))) ?: error("Invalid peer public key")
        val shared = pointMul(d, peer) ?: error("Invalid shared point")
        return shared.x.to32Bytes()
    }

    /** RFC 5869 HKDF-SHA256 (extract + expand). */
    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int = 32): ByteArray {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = java.io.ByteArrayOutputStream()
        var prev = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            mac.update(prev)
            mac.update(info)
            mac.update(counter.toByte())
            prev = mac.doFinal()
            out.write(prev)
            counter++
        }
        return out.toByteArray().copyOf(length)
    }

    /** Domain-separated KDF info binding the group, target epoch, and recipient. */
    fun rotationKeyInfo(groupId: String, epoch: Int, recipientPubHex: String): String =
        "ezf-rotate|v1|$groupId|$epoch|${recipientPubHex.lowercase()}"

    /** Seal [plaintextUtf8] to [recipientPubHex] with a fresh ephemeral keypair per call. */
    fun wrapKeyForMember(recipientPubHex: String, plaintextUtf8: String, info: String): WrappedKeyEnvelope {
        val ephemeral = generateKeyPair()
        val shared = ecdhSharedSecretX(ephemeral.secretHex, recipientPubHex)
        val key = hkdfSha256(shared, ByteArray(0), info.toByteArray(StandardCharsets.UTF_8))
        val iv = randomBytes(GCM_IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plaintextUtf8.toByteArray(StandardCharsets.UTF_8))
        return WrappedKeyEnvelope(
            ephemeralPubHex = ephemeral.pubHex,
            nonceB64 = Base64.getEncoder().encodeToString(iv),
            ciphertextB64 = Base64.getEncoder().encodeToString(ct),
        )
    }

    /** Unwrap a rotation envelope addressed to this device; null when not the recipient or tampered. */
    fun unwrapKeyForMember(recipientSecretHex: String, envelope: WrappedKeyEnvelope, info: String): String? = runCatching {
        val shared = ecdhSharedSecretX(recipientSecretHex, envelope.ephemeralPubHex)
        val key = hkdfSha256(shared, ByteArray(0), info.toByteArray(StandardCharsets.UTF_8))
        val iv = Base64.getDecoder().decode(envelope.nonceB64)
        val ct = Base64.getDecoder().decode(envelope.ciphertextB64)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        String(cipher.doFinal(ct), StandardCharsets.UTF_8)
    }.getOrNull()

    fun normalizeInviteCode(code: String): String =
        code.uppercase().replace(Regex("[^A-Z0-9]"), "").take(8)

    fun formatInviteCode(code: String): String {
        val n = normalizeInviteCode(code)
        return when {
            n.length == 8 -> "${n.substring(0, 4)} ${n.substring(4, 8)}"
            n.length == 6 -> "${n.substring(0, 3)} ${n.substring(3, 6)}"
            else -> n
        }
    }

    /** One-off discovery keypair derived strictly from the invite code. */
    fun discoveryKeyPair(inviteCode: String): KeyPair {
        val norm = normalizeInviteCode(inviteCode)
        val seed = sha256("ezf-disc/$norm".toByteArray(StandardCharsets.UTF_8))
        return keyPairFromSecretHex(seed.toHex())
    }

    /** Legacy symmetric AES-256 key (`ezf1:` SHA-256) kept strictly for reading existing invites. */
    fun inviteEncryptionKey(inviteCode: String): ByteArray {
        val norm = normalizeInviteCode(inviteCode)
        return sha256("ezf-inv/$norm".toByteArray(StandardCharsets.UTF_8))
    }

    /** Derive a 256-bit AES key from [inviteCode] + random [salt] using PBKDF2-HMAC-SHA256. */
    fun deriveInviteKeyPbkdf2(
        inviteCode: String,
        salt: ByteArray,
        iterations: Int = INVITE_PBKDF2_ITERATIONS,
    ): ByteArray {
        val norm = normalizeInviteCode(inviteCode)
        val spec = PBEKeySpec("ezf-inv-v2/$norm".toCharArray(), salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    /** Seal invite metadata with versioned `ezf2:` salted PBKDF2-HMAC-SHA256 (600k iterations) + AES-256-GCM. */
    fun sealInviteMetadata(
        inviteCode: String,
        plaintextUtf8: String,
        iterations: Int = INVITE_PBKDF2_ITERATIONS,
    ): String {
        val salt = randomBytes(PBKDF2_SALT_BYTES)
        val key = deriveInviteKeyPbkdf2(inviteCode, salt, iterations)
        val iv = randomBytes(GCM_IV_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        val ct = cipher.doFinal(plaintextUtf8.toByteArray(StandardCharsets.UTF_8))
        val body = Base64.getEncoder().encodeToString(salt + iv + ct)
        return "$INVITE_PBKDF2_PREFIX$iterations:$body"
    }

    /**
     * Open invite metadata strictly requiring versioned `ezf2:` (PBKDF2-HMAC-SHA256 + AES-256-GCM).
     * Legacy `ezf1:` (SHA-256) invite envelopes are rejected per R19.
     * Returns `(plaintextJson, false)`.
     */
    fun openInviteMetadata(inviteCode: String, sealedContent: String): Pair<String, Boolean> {
        require(sealedContent.startsWith(INVITE_PBKDF2_PREFIX)) {
            "This invite format is no longer supported. Ask a group member for a new invite code."
        }
        val rest = sealedContent.removePrefix(INVITE_PBKDF2_PREFIX)
        val colon = rest.indexOf(':')
        require(colon > 0) { "Malformed invite envelope" }
        val iterations = rest.substring(0, colon).toIntOrNull()
            ?.takeIf { it in 10_000..2_000_000 }
            ?: error("Unsupported invite KDF iteration count")
        val blob = Base64.getDecoder().decode(rest.substring(colon + 1))
        require(blob.size > PBKDF2_SALT_BYTES + GCM_IV_BYTES + 16) { "Invite ciphertext truncated" }
        val salt = blob.copyOfRange(0, PBKDF2_SALT_BYTES)
        val iv = blob.copyOfRange(PBKDF2_SALT_BYTES, PBKDF2_SALT_BYTES + GCM_IV_BYTES)
        val ct = blob.copyOfRange(PBKDF2_SALT_BYTES + GCM_IV_BYTES, blob.size)
        val key = deriveInviteKeyPbkdf2(inviteCode, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ct), StandardCharsets.UTF_8) to false
    }

    /** Channel tag for looking up an invite event by invite code using NIP-78 `kind: 30078`. */
    fun inviteChannelTag(inviteCode: String): String {
        val norm = normalizeInviteCode(inviteCode)
        return sha256Hex("ezf-inv-tag/$norm".toByteArray(StandardCharsets.UTF_8))
    }

    // ---- Deep-link & Clickable Web Join URIs ----
    /** Encodes invite payload strictly in URI `#fragment` so servers never see secret keys. */
    fun buildJoinUri(payload: InviteLinkPayload): String {
        val b64 = encodeInviteFragment(payload)
        return "ezfinance://join?v=1#$b64"
    }

    /** Builds a clickable HTTPS link for WhatsApp/Telegram/SMS while keeping secret keys inside `#fragment`. */
    fun buildWebJoinUrl(serverBaseUrl: String, payload: InviteLinkPayload): String {
        val base = serverBaseUrl.trim().trimEnd('/')
        val code = normalizeInviteCode(payload.inviteCode)
        if (!isSafeSyncServerUrl(base) || code.length !in 6..8) {
            return buildJoinUri(payload)
        }
        val b64 = encodeInviteFragment(payload)
        return "$base/g/$code#$b64"
    }

    private fun encodeInviteFragment(payload: InviteLinkPayload): String {
        val encoded = buildString {
            append("g=").append(enc(payload.groupId))
            append("&k=").append(enc(payload.groupSecretHex))
            append("&n=").append(enc(payload.name))
            append("&e=").append(enc(payload.emoji))
            append("&t=").append(enc(payload.type))
            if (payload.inviteCode.isNotBlank()) append("&c=").append(enc(normalizeInviteCode(payload.inviteCode)))
            if (payload.relays.isNotEmpty()) append("&r=").append(enc(payload.relays.joinToString(",")))
            if (!payload.driveFolderUrl.isNullOrBlank()) append("&d=").append(enc(payload.driveFolderUrl))
            if (!payload.creatorPubKey.isNullOrBlank()) append("&p=").append(enc(payload.creatorPubKey))
            if (!payload.authToken.isNullOrBlank()) append("&a=").append(enc(payload.authToken))
            if (payload.currency.isNotBlank()) append("&u=").append(enc(payload.currency))
            if (payload.keyEpoch > 1) append("&ep=").append(enc(payload.keyEpoch.toString()))
            if (payload.oldRecordsPolicy.isNotBlank()) append("&op=").append(enc(payload.oldRecordsPolicy))
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(encoded.toByteArray(StandardCharsets.UTF_8))
    }

    private val WEB_JOIN_PATH_REGEX = Regex("^(.*/)?g/([A-Za-z0-9-]{6,10})/?$")

    /** Builds a compact clickable HTTPS URL (`https://<base>/g/<CODE>`) small enough for clean QR scanning. */
    fun buildCompactWebJoinUrl(serverBaseUrl: String, inviteCode: String): String {
        val base = serverBaseUrl.trim().trimEnd('/')
        val code = normalizeInviteCode(inviteCode)
        return "$base/g/$code"
    }

    /** Extracts a short invite code from a clickable `https://...[/prefix]/g/<CODE>` link. */
    fun extractCodeFromWebJoinUrl(rawUri: String): String? = runCatching {
        val uri = URI(rawUri.trim())
        if (!uri.scheme.equals("https", ignoreCase = true)) return null
        val path = uri.path.orEmpty()
        val match = WEB_JOIN_PATH_REGEX.find(path) ?: return null
        normalizeInviteCode(match.groupValues[2]).takeIf { it.length in 6..8 }
    }.getOrNull()

    /** Extracts the HTTPS server base URL (including optional port & path prefix) before `/g/<CODE>`. */
    fun extractSyncServerBaseFromWebJoinUrl(rawUri: String): String? = runCatching {
        val uri = URI(rawUri.trim())
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) return null
        val match = WEB_JOIN_PATH_REGEX.find(uri.path.orEmpty()) ?: return null
        val prefix = match.groupValues[1].trimEnd('/')
        val portPart = if (uri.port > 0 && uri.port != 443) ":${uri.port}" else ""
        "https://${uri.host}$portPart$prefix".takeIf(::isSafeSyncServerUrl)
    }.getOrNull()

    /** Extracts a normalized 6..8 char invite code from HTTPS `/g/<CODE>` or `ezfinance://join?code=<CODE>`. */
    fun extractJoinCode(rawUri: String): String? {
        extractCodeFromWebJoinUrl(rawUri)?.let { return it }
        return runCatching {
            val uri = URI(rawUri.trim())
            if (!uri.scheme.equals("ezfinance", ignoreCase = true) || !uri.host.equals("join", ignoreCase = true)) {
                return null
            }
            val query = uri.rawQuery.orEmpty()
            val codeParam = query.split('&')
                .mapNotNull { pair ->
                    val idx = pair.indexOf('=')
                    if (idx <= 0) null else pair.substring(0, idx) to dec(pair.substring(idx + 1))
                }
                .firstOrNull { it.first.equals("code", ignoreCase = true) }
                ?.second
                ?: return null
            normalizeInviteCode(codeParam).takeIf { it.length in 6..8 }
        }.getOrNull()
    }

    /** Strictly validates scheme, host, size caps, and required hex key length before returning payload. */
    fun parseJoinUri(rawUri: String): InviteLinkPayload? = runCatching {
        if (rawUri.length > 4096) return null
        val uri = URI(rawUri.trim())
        val isCustomScheme = uri.scheme.equals("ezfinance", ignoreCase = true) && uri.host.equals("join", ignoreCase = true)
        val isWebJoin = uri.scheme.equals("https", ignoreCase = true) && extractCodeFromWebJoinUrl(rawUri) != null
        if (!isCustomScheme && !isWebJoin) return null
        val frag = uri.rawFragment?.takeIf { it.isNotBlank() && it.length <= 3500 } ?: return null
        val decoded = String(Base64.getUrlDecoder().decode(frag), StandardCharsets.UTF_8)
        val params = decoded.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx <= 0) null else pair.substring(0, idx) to dec(pair.substring(idx + 1))
        }.toMap()
        val groupId = params["g"]?.takeIf { it.isNotBlank() && it.length <= 80 } ?: return null
        val keyHex = params["k"]?.takeIf { it.length == 64 && it.all { c -> c in "0123456789abcdefABCDEF" } } ?: return null
        val name = params["n"]?.takeIf { it.isNotBlank() }?.take(80) ?: "Shared Group"
        val relays = params["r"]
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { isSafeRelayUrl(it) }
            ?.take(8)
            ?: emptyList()
        val driveUrl = params["d"]?.takeIf { it.startsWith("https://drive.google.com/", ignoreCase = true) }
        val fallbackCode = if (isWebJoin) extractCodeFromWebJoinUrl(rawUri).orEmpty() else ""
        InviteLinkPayload(
            groupId = groupId,
            groupSecretHex = keyHex.lowercase(),
            name = name,
            emoji = params["e"]?.take(8).orEmpty().ifBlank { "🍕" },
            type = params["t"]?.take(24).orEmpty().ifBlank { "Trip" },
            relays = relays,
            inviteCode = params["c"]?.let(::normalizeInviteCode).orEmpty().ifBlank { fallbackCode },
            driveFolderUrl = driveUrl,
            creatorPubKey = params["p"]?.takeIf { it.length == 64 && it.all { c -> c in "0123456789abcdefABCDEF" } }?.lowercase(),
            authToken = params["a"]?.takeIf { it.length in 16..256 },
            currency = params["u"]?.trim()?.uppercase()?.take(8).orEmpty().ifBlank { "INR" },
            keyEpoch = params["ep"]?.toIntOrNull()?.takeIf { it >= 1 } ?: 1,
            oldRecordsPolicy = params["op"]?.takeIf { it in setOf("all", "own", "after_join") } ?: "all",
        )
    }.getOrNull()

    fun isSafeRelayUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.length < 8 || trimmed.length > 200) return false
        return trimmed.startsWith("wss://", ignoreCase = true)
    }

    fun isSafeSyncServerUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.length < 10 || trimmed.length > 250) return false
        return trimmed.startsWith("https://", ignoreCase = true)
    }

    private fun enc(v: String): String = URLEncoder.encode(v, StandardCharsets.UTF_8.name())
    private fun dec(v: String): String = URLDecoder.decode(v, StandardCharsets.UTF_8.name())
}
