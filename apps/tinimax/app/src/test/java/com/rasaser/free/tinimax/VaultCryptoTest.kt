package com.rasaser.free.tinimax

import org.junit.Assert.*
import org.junit.Test
import javax.crypto.spec.SecretKeySpec

class VaultCryptoTest {
    private val key=SecretKeySpec(ByteArray(32){it.toByte()},"AES")
    private val plain=ByteArray(1024){(it%251).toByte()}
    private val aad="test-file:1".toByteArray()
    @Test fun roundTripAndUniqueNonce(){
        val first=VaultKeys.seal(key,plain,aad)
        val second=VaultKeys.seal(key,plain,aad)
        assertEquals(plain.size+28,first.size)
        assertArrayEquals(plain,VaultKeys.unseal(key,first,aad))
        assertFalse(first.copyOfRange(0,12).contentEquals(second.copyOfRange(0,12)))
    }
    @Test fun ciphertextTamperingFails(){
        val packed=VaultKeys.seal(key,plain,aad)
        packed[30]=(packed[30].toInt() xor 1).toByte()
        assertTrue(runCatching{VaultKeys.unseal(key,packed,aad)}.isFailure)
    }
    @Test fun wrongChunkOrKeyFails(){
        val packed=VaultKeys.seal(key,plain,aad)
        assertTrue(runCatching{VaultKeys.unseal(key,packed,"test-file:2".toByteArray())}.isFailure)
        val wrong=SecretKeySpec(ByteArray(32){3},"AES")
        assertTrue(runCatching{VaultKeys.unseal(wrong,packed,aad)}.isFailure)
    }
}
