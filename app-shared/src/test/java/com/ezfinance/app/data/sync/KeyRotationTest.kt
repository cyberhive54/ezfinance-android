package com.ezfinance.app.data.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyRotationTest {

    @Test
    fun wrappedKeyRoundTripsOnlyForTheIntendedRecipient() {
        val alice = NostrCrypto.generateKeyPair()
        val bob = NostrCrypto.generateKeyPair()
        val eve = NostrCrypto.generateKeyPair()
        val info = NostrCrypto.rotationKeyInfo("group-1", 2, bob.pubHex)
        val payload = """{"newSecretHex":"${"a".repeat(64)}","newAuthToken":"${"b".repeat(64)}"}"""

        val envelope = NostrCrypto.wrapKeyForMember(bob.pubHex, payload, info)

        assertEquals(payload, NostrCrypto.unwrapKeyForMember(bob.secretHex, envelope, info))
        assertNull(NostrCrypto.unwrapKeyForMember(eve.secretHex, envelope, info))
        assertNotNull(alice.pubHex)
    }

    @Test
    fun unwrapFailsWhenEpochBindingDiffers() {
        val bob = NostrCrypto.generateKeyPair()
        val envelope = NostrCrypto.wrapKeyForMember(
            bob.pubHex,
            "secret",
            NostrCrypto.rotationKeyInfo("group-1", 2, bob.pubHex),
        )
        assertNull(
            NostrCrypto.unwrapKeyForMember(
                bob.secretHex,
                envelope,
                NostrCrypto.rotationKeyInfo("group-1", 3, bob.pubHex),
            ),
        )
        assertNull(
            NostrCrypto.unwrapKeyForMember(
                bob.secretHex,
                envelope,
                NostrCrypto.rotationKeyInfo("group-2", 2, bob.pubHex),
            ),
        )
    }

    @Test
    fun freshEphemeralKeyAndNoncePerRecipient() {
        val bob = NostrCrypto.generateKeyPair()
        val carol = NostrCrypto.generateKeyPair()
        val first = NostrCrypto.wrapKeyForMember(bob.pubHex, "x", "info")
        val second = NostrCrypto.wrapKeyForMember(bob.pubHex, "x", "info")
        val third = NostrCrypto.wrapKeyForMember(carol.pubHex, "x", "info")
        assertTrue(first.ephemeralPubHex != second.ephemeralPubHex)
        assertTrue(first.nonceB64 != second.nonceB64)
        assertTrue(first.ephemeralPubHex != third.ephemeralPubHex)
    }

    @Test
    fun applyRotationAdvancesEpochAndKeepsBoundedHistory() {
        val oldSecret = "1".repeat(64)
        var profile = GroupSyncProfile(
            groupId = "g",
            groupSecretHex = oldSecret,
            authToken = "old-token-000000000000",
            inviteCode = "OLDCODE1",
            keyEpoch = 1,
        )
        val payload = RotationSecretPayload("2".repeat(64), "new-token-000000000000", "NEWCODE1")

        profile = profile.applyRotation(2, payload)
        assertEquals(2, profile.keyEpoch)
        assertEquals(payload.newSecretHex, profile.groupSecretHex)
        assertEquals(payload.newAuthToken, profile.authToken)
        assertEquals("NEWCODE1", profile.inviteCode)
        assertEquals(oldSecret, profile.epochSecrets[1])

        // Old epoch ops remain decryptable from history; history is bounded.
        repeat(6) { index ->
            val next = index + 3
            profile = profile.applyRotation(
                next,
                RotationSecretPayload("${next % 10}".repeat(64), "token".padEnd(16, 'x') + next, null),
            )
        }
        assertEquals(8, profile.keyEpoch)
        assertTrue(profile.epochSecrets.size <= 5)
        assertNull(profile.epochSecrets[1])
    }
}
