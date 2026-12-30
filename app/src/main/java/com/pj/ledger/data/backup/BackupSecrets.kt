package com.pj.ledger.data.backup

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Background workers must be able to unwrap keys without an interactive biometric prompt.
internal class BackupSecrets(
    private val root: File,
    private val alias: String = "ledger.backup.wrap.v1"
) {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    private fun file(name: String) = AtomicFile(File(root, "wrapped-$name"))
    fun local(): String {
        if (!file("local").baseFile.exists() && !File(root, "wrapped-local.bak").exists()) {
            val random = ByteArray(32).also { SecureRandom().nextBytes(it) }
            try { store("local", Base64.encodeToString(random, Base64.NO_WRAP)) }
            finally { random.fill(0) }
        }
        return read("local")
    }

    fun forgetDrive() = file("drive").delete()

    fun store(name: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD(name.encodeToByteArray())
        val bytes = value.encodeToByteArray()
        val encrypted = try { cipher.doFinal(bytes) } finally { bytes.fill(0) }
        check(cipher.iv.size == 12)
        val target = file(name)
        val stream = target.startWrite()
        try {
            stream.write(cipher.iv)
            stream.write(encrypted)
            target.finishWrite(stream)
        } catch (failure: Exception) {
            target.failWrite(stream)
            throw failure
        }
        check(read(name) == value)
    }

    fun read(name: String): String {
        val bytes = file(name).readFully()
        require(bytes.size > 28)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        cipher.updateAAD(name.encodeToByteArray())
        val plain = cipher.doFinal(bytes, 12, bytes.size - 12)
        return try { plain.decodeToString(throwOnInvalidSequence = true) } finally { plain.fill(0) }
    }
}
