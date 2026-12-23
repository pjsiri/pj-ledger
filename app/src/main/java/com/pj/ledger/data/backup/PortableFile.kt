package com.pj.ledger.data.backup

import com.nimbusds.jose.*
import com.nimbusds.jose.crypto.PasswordBasedDecrypter
import com.nimbusds.jose.crypto.PasswordBasedEncrypter

/** Nimbus compact JWE. Use its password encryption and authenticated content APIs end to end. */
internal object PortableFile {
    const val LIMIT = 8 * 1024 * 1024
    private const val WORK = 220_000
    private const val PROFILE = "application/pj-profile-v1+json"
    private const val BACKUP = "application/pj-ledger-v1+json"
    private val algorithm = JWEAlgorithm.PBES2_HS512_A256KW
    private val method = EncryptionMethod.A256GCM

    fun encrypt(bytes: ByteArray, password: String, profile: Boolean = false): ByteArray {
        require(bytes.size in 1..LIMIT && password.length in 12..256)
        val header = JWEHeader.Builder(algorithm, method)
            .contentType(if (profile) PROFILE else BACKUP).build()
        val file = JWEObject(header, Payload(bytes))
        file.encrypt(PasswordBasedEncrypter(password, 16, WORK))
        return file.serialize().encodeToByteArray().also { require(it.size <= LIMIT) }
    }

    fun decrypt(bytes: ByteArray, password: String): Pair<Boolean, ByteArray> {
        require(bytes.size in 1..LIMIT && password.length in 12..256)
        val compact = bytes.decodeToString(throwOnInvalidSequence = true)
        require(compact.indexOf('.') in 1..2048 && compact.count { it == '.' } == 4)
        val file = JWEObject.parse(compact)
        val h = file.header
        require(h.algorithm == algorithm && h.encryptionMethod == method && h.compressionAlgorithm == null)
        require(h.getPBES2Count() == WORK && h.getPBES2Salt()?.decode()?.size == 16)
        require(h.contentType == PROFILE || h.contentType == BACKUP)
        file.decrypt(PasswordBasedDecrypter(password))
        return (h.contentType == PROFILE) to file.payload.toBytes()
    }
}
