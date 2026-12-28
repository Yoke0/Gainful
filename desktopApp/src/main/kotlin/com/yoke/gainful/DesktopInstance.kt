package com.yoke.gainful

import com.yoke.gainful.common.Logger
import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import kotlin.concurrent.thread

/**
 * Ensures one desktop process owns the application data. A second process connects to the
 * primary instance's loopback socket and asks it to restore its window instead of opening
 * another database connection.
 */
internal class DesktopInstance(
    private val lockFile: File,
    private val portFile: File,
    private val onActivate: () -> Unit,
) : AutoCloseable {
    private var channel: FileChannel? = null
    private var lock: FileLock? = null
    private var serverSocket: ServerSocket? = null
    private var primary = false

    fun tryAcquire(): Boolean {
        val fileChannel =
            try {
                RandomAccessFile(lockFile, "rw").channel
            } catch (e: Exception) {
                Logger.error(TAG, "Unable to open desktop instance lock ${lockFile.absolutePath}", e)
                throw e
            }
        val fileLock =
            try {
                fileChannel.tryLock()
            } catch (_: OverlappingFileLockException) {
                null
            } catch (e: Exception) {
                ignoreFailure { fileChannel.close() }
                Logger.error(TAG, "Unable to lock desktop instance ${lockFile.absolutePath}", e)
                throw e
            }
        if (fileLock == null) {
            ignoreFailure { fileChannel.close() }
            notifyPrimary()
            return false
        }
        channel = fileChannel
        lock = fileLock
        primary = true
        try {
            startServer()
        } catch (e: Exception) {
            close()
            throw e
        }
        return true
    }

    override fun close() {
        if (!primary) return
        primary = false
        ignoreFailure { serverSocket?.close() }
        serverSocket = null
        ignoreFailure { portFile.delete() }
        ignoreFailure { lock?.release() }
        lock = null
        ignoreFailure { channel?.close() }
        channel = null
    }

    private fun startServer() {
        val socket = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        serverSocket = socket
        portFile.writeText(socket.localPort.toString())
        thread(isDaemon = true, name = "GainfulInstance") {
            while (!socket.isClosed) {
                try {
                    socket.accept().use { connection ->
                        connection.getInputStream().read()
                        onActivate()
                    }
                } catch (_: Exception) {
                    if (socket.isClosed) break
                }
            }
        }
    }

    private fun notifyPrimary() {
        val port =
            runCatching { portFile.readText().trim().toInt() }
                .getOrNull()
                ?: return
        ignoreFailure {
            Socket(InetAddress.getLoopbackAddress(), port).use { socket ->
                socket.getOutputStream().write(1)
                socket.getOutputStream().flush()
            }
        }
    }

    private fun ignoreFailure(block: () -> Unit) {
        try {
            block()
        } catch (_: Exception) {
            // Best-effort cleanup or notification.
        }
    }

    private companion object {
        const val TAG = "DesktopInstance"
    }
}
