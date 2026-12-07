package com.example.documentvault.data.security

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

class SecureFileStore @Inject constructor(
    @ApplicationContext context: Context,
    private val crypto: CryptoManager
) {
    private val dir = File(context.filesDir, "encrypted_documents").apply { mkdirs() }

    suspend fun write(id: String, bytes: ByteArray): String = withContext(Dispatchers.IO) {
        writeEncoded(id, crypto.encrypt(bytes))
    }

    suspend fun writeEncoded(id: String, encoded: String): String = withContext(Dispatchers.IO) {
        val file = File(dir, "$id.bin")
        file.writeText(encoded)
        file.absolutePath
    }

    suspend fun readEncoded(path: String?): String? = withContext(Dispatchers.IO) {
        path?.let { file -> runCatching { File(file).readText() }.getOrNull() }
    }

    suspend fun readDecrypted(path: String?): ByteArray? = withContext(Dispatchers.IO) {
        readEncoded(path)?.let { encoded -> runCatching { crypto.decrypt(encoded) }.getOrNull() }
    }

    suspend fun delete(path: String?) = withContext(Dispatchers.IO) { path?.let { File(it).delete() } }
    suspend fun deleteAll() = withContext(Dispatchers.IO) { dir.listFiles()?.forEach { it.delete() } }
}
