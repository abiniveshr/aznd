package com.ashrdev.aznd.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.get
import kotlinx.cinterop.value
import kotlinx.cinterop.set
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.CoreCrypto.CC_SHA1
import platform.CoreCrypto.CC_SHA1_DIGEST_LENGTH
import platform.Foundation.NSProcessInfo
import platform.zlib.Z_BEST_SPEED
import platform.zlib.Z_NO_FLUSH
import platform.zlib.Z_OK
import platform.zlib.Z_STREAM_END
import platform.zlib.ZLIB_VERSION
import platform.zlib.compress2
import platform.zlib.compressBound
import platform.zlib.inflate
import platform.zlib.inflateEnd
import platform.zlib.inflateInit_
import platform.zlib.z_stream

// iOS implementation of the bake helpers. Files are in AppFiles.ios.kt.

/**
 * [threads] jobs at a time, in the order they come. Coroutines on Dispatchers.Default; unlike the JVM actual the threads are
 * not named [name] and their priority is the system default (iOS offers no per-thread priority here).
 */
@OptIn(ExperimentalCoroutinesApi::class)
actual class WorkerPool actual constructor(name: String, threads: Int) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(threads.coerceAtLeast(1)))

    actual fun execute(block: () -> Unit) {
        scope.launch { block() }
    }

    actual fun schedule(delayMs: Long, block: () -> Unit) {
        scope.launch {
            delay(delayMs)
            block()
        }
    }
}

actual fun availableProcessors(): Int = NSProcessInfo.processInfo.activeProcessorCount.toInt().coerceAtLeast(1)

@OptIn(ExperimentalForeignApi::class)
actual fun sha1Hex(text: String): String {
    val bytes = text.encodeToByteArray()
    return memScoped {
        val digest = allocArray<UByteVar>(CC_SHA1_DIGEST_LENGTH)
        bytes.usePinned { CC_SHA1(if (bytes.isEmpty()) null else it.addressOf(0), bytes.size.convert(), digest) }
        val sb = StringBuilder(CC_SHA1_DIGEST_LENGTH * 2)
        for (i in 0 until CC_SHA1_DIGEST_LENGTH) {
            val v = digest[i].toInt()
            sb.append("0123456789abcdef"[v shr 4]).append("0123456789abcdef"[v and 0xF])
        }
        sb.toString()
    }
}

/**
 * One zlib stream (2-byte header, deflate, Adler-32) at level 1, like java.util.zip.Deflater(BEST_SPEED): compress2 runs
 * deflateInit(level) with the default window and memory level, the same parameters the JVM uses, so bake files read on either.
 */
@OptIn(ExperimentalForeignApi::class)
actual fun zlibCompressFast(data: ByteArray): ByteArray {
    val bound = compressBound(data.size.convert()).toLong().toInt()
    val out = ByteArray(bound)
    val written = memScoped {
        val outLen = alloc<kotlinx.cinterop.ULongVar>()
        outLen.value = bound.convert()
        val rc = out.usePinned { o ->
            data.usePinned { d ->
                compress2(
                    o.addressOf(0).reinterpret(), outLen.ptr,
                    if (data.isEmpty()) null else d.addressOf(0).reinterpret<UByteVar>(), data.size.convert(), Z_BEST_SPEED
                )
            }
        }
        check(rc == Z_OK) { "zlib compress failed: $rc" }
        outLen.value.toLong().toInt()
    }
    return out.copyOf(written)
}

/** [size] bytes inflated from the zlib stream starting at [offset] in [data]; trailing bytes after the stream are ignored. */
@OptIn(ExperimentalForeignApi::class)
actual fun zlibInflate(data: ByteArray, offset: Int, size: Int): ByteArray? {
    if (offset < 0 || offset > data.size) return null
    if (size == 0) return ByteArray(0)
    val out = ByteArray(size)
    return memScoped {
        val strm = alloc<z_stream>()
        if (inflateInit_(strm.ptr, ZLIB_VERSION, sizeOf<z_stream>().toInt()) != Z_OK) return@memScoped null
        try {
            val avail = data.size - offset
            if (avail <= 0) return@memScoped null
            data.usePinned { d ->
                out.usePinned { o ->
                    strm.next_in = d.addressOf(offset).reinterpret()
                    strm.avail_in = avail.convert()
                    strm.next_out = o.addressOf(0).reinterpret()
                    strm.avail_out = size.convert()
                    val rc = inflate(strm.ptr, Z_NO_FLUSH)
                    // Done when the buffer is full (the stream may go on) or the stream ended exactly at [size].
                    if ((rc == Z_OK || rc == Z_STREAM_END) && strm.avail_out.toInt() == 0) out else null
                }
            }
        } finally {
            inflateEnd(strm.ptr)
        }
    }
}
