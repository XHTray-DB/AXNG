package com.v2ray.ang.core

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException

/** A process-shared, fail-closed mutex for AXNG's Xray and FireVPN native engines. */
object VpnEngineLock {
    const val OWNER_XRAY = "xray"
    const val OWNER_FIREVPN = "firevpn"

    private var owner: String? = null
    private var channel: FileChannel? = null
    private var fileLock: FileLock? = null

    @Synchronized
    fun tryAcquire(context: Context, requestedOwner: String): Boolean {
        if (requestedOwner != OWNER_XRAY && requestedOwner != OWNER_FIREVPN) return false
        if (fileLock?.isValid == true) return owner == requestedOwner

        closeStaleHandle()
        val lockFile = File(context.noBackupFilesDir, "vpn-engine-exclusive.lock")
        var candidateChannel: FileChannel? = null
        return try {
            lockFile.parentFile?.mkdirs()
            val newChannel = RandomAccessFile(lockFile, "rw").channel
            candidateChannel = newChannel
            val acquired = newChannel.tryLock()
            if (acquired == null) {
                newChannel.close()
                candidateChannel = null
                false
            } else {
                channel = newChannel
                fileLock = acquired
                owner = requestedOwner
                candidateChannel = null
                true
            }
        } catch (_: OverlappingFileLockException) {
            runCatching { candidateChannel?.close() }
            false
        } catch (_: Exception) {
            runCatching { candidateChannel?.close() }
            closeStaleHandle()
            false
        }
    }

    @Synchronized
    fun isHeldByCurrentProcess(requestedOwner: String): Boolean =
        owner == requestedOwner && fileLock?.isValid == true

    @Synchronized
    fun release(requestedOwner: String) {
        if (owner != requestedOwner) return
        try {
            fileLock?.release()
        } catch (_: Exception) {
            // Keep shutdown best-effort; closing the channel also releases the OS lock.
        } finally {
            closeStaleHandle()
        }
    }

    @Synchronized
    private fun closeStaleHandle() {
        try {
            fileLock?.release()
        } catch (_: Exception) {
        }
        try {
            channel?.close()
        } catch (_: Exception) {
        }
        fileLock = null
        channel = null
        owner = null
    }
}
