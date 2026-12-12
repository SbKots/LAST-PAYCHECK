package com.lastpaycheck.data.local

import android.util.AtomicFile
import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject

internal class BackupRecoveryArchive(file: File) {
    private val archive = AtomicFile(file)

    fun writeVerified(bundle: BackupBundle) {
        val encoded = BackupCodec.encode("local-recovery", bundle).toString()
        val stream = archive.startWrite()
        try {
            stream.write(encoded.encodeToByteArray())
            archive.finishWrite(stream)
        } catch (error: Exception) {
            archive.failWrite(stream)
            throw error
        }
        check(BackupCodec.hash(read()) == BackupCodec.hash(bundle))
    }

    fun read(): BackupBundle = BackupCodec.decode(
        "local-recovery",
        Json.parseToJsonElement(archive.readFully().decodeToString()).jsonObject
    )
}

internal class BackupRecoveryFailure(cause: Exception) : RuntimeException(cause)
