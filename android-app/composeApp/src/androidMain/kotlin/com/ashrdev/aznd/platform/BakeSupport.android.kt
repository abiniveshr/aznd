package com.ashrdev.aznd.platform

import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.zip.Deflater
import java.util.zip.Inflater

// JVM implementation (identical copies in androidMain and desktopMain).

actual object Fs {
    actual fun isFile(path: String): Boolean = File(path).isFile
    actual fun length(path: String): Long = File(path).length()
    actual fun readBytes(path: String): ByteArray? = try {
        File(path).readBytes()
    } catch (_: Exception) {
        null
    }

    actual fun writeBytes(path: String, bytes: ByteArray): Boolean = try {
        File(path).writeBytes(bytes)
        true
    } catch (_: Exception) {
        false
    }

    actual fun mkdirs(path: String): Boolean = File(path).mkdirs()
    actual fun rename(from: String, to: String): Boolean = File(from).renameTo(File(to))
    actual fun delete(path: String): Boolean = File(path).delete()
    actual fun deleteRecursively(path: String): Boolean = File(path).deleteRecursively()
    actual fun list(dir: String): List<String>? = File(dir).list()?.toList()
    actual fun lastModified(path: String): Long = File(path).lastModified()
    actual fun setLastModified(path: String, millis: Long): Boolean = File(path).setLastModified(millis)
    actual fun totalBytes(dir: String): Long = File(dir).walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

actual class WorkerPool actual constructor(name: String, threads: Int) {
    private val pool = ScheduledThreadPoolExecutor(threads) { r ->
        Thread(r, name).apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY
        }
    }.apply {
        setKeepAliveTime(30L, TimeUnit.SECONDS)
        allowCoreThreadTimeOut(true)
    }

    actual fun execute(block: () -> Unit) {
        pool.execute(block)
    }

    actual fun schedule(delayMs: Long, block: () -> Unit) {
        pool.schedule(block, delayMs, TimeUnit.MILLISECONDS)
    }
}

actual fun availableProcessors(): Int = Runtime.getRuntime().availableProcessors()

actual fun sha1Hex(text: String): String {
    val bytes = MessageDigest.getInstance("SHA-1").digest(text.toByteArray(Charsets.UTF_8))
    val sb = StringBuilder(bytes.size * 2)
    for (b in bytes) {
        val v = b.toInt() and 0xFF
        sb.append("0123456789abcdef"[v shr 4]).append("0123456789abcdef"[v and 0xF])
    }
    return sb.toString()
}

actual fun zlibCompressFast(data: ByteArray): ByteArray {
    val deflater = Deflater(Deflater.BEST_SPEED)
    try {
        deflater.setInput(data)
        deflater.finish()
        val out = java.io.ByteArrayOutputStream(data.size / 2 + 64)
        val buf = ByteArray(64 * 1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buf)
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    } finally {
        deflater.end()
    }
}

actual fun zlibInflate(data: ByteArray, offset: Int, size: Int): ByteArray? {
    val inflater = Inflater()
    try {
        inflater.setInput(data, offset, data.size - offset)
        val out = ByteArray(size)
        var done = 0
        while (done < size) {
            val n = inflater.inflate(out, done, size - done)
            if (n == 0 && (inflater.finished() || inflater.needsInput() || inflater.needsDictionary())) return null
            done += n
        }
        return out
    } catch (_: Exception) {
        return null
    } finally {
        inflater.end()
    }
}
