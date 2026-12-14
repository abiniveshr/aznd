package com.ashrdev.aznd.platform

// What the pattern and screen bakes need besides drawing: plain files, a worker pool, SHA-1 and zlib. Android and desktop
// run the same JVM code (identical copies); iOS implements them later.

/** Files by absolute path (see [AppFiles]). Nothing here throws: a failure gives false, null or an empty answer. */
expect object Fs {
    fun isFile(path: String): Boolean
    fun length(path: String): Long
    fun readBytes(path: String): ByteArray?
    fun writeBytes(path: String, bytes: ByteArray): Boolean
    fun mkdirs(path: String): Boolean
    fun rename(from: String, to: String): Boolean
    fun delete(path: String): Boolean
    fun deleteRecursively(path: String): Boolean

    /** The names of what is in the folder, or null if it is not a folder. */
    fun list(dir: String): List<String>?
    fun lastModified(path: String): Long
    fun setLastModified(path: String, millis: Long): Boolean

    /** The bytes of every file under [dir], all levels. */
    fun totalBytes(dir: String): Long
}

/** [dir] and [name] as one path. */
fun joinPath(dir: String, name: String): String = if (dir.endsWith("/")) dir + name else "$dir/$name"

/** Background threads that run jobs in the order they come: [threads] at a time, daemon, lowest priority, called [name]. */
expect class WorkerPool(name: String, threads: Int) {
    fun execute(block: () -> Unit)

    /** Runs [block] on the pool after [delayMs], behind the jobs already queued. */
    fun schedule(delayMs: Long, block: () -> Unit)
}

/** The processors the app may use. */
expect fun availableProcessors(): Int

/** Lower-case hex SHA-1 of the UTF-8 bytes of [text]. */
expect fun sha1Hex(text: String): String

/** [data] as one zlib stream, fastest setting (java.util.zip.Deflater.BEST_SPEED). */
expect fun zlibCompressFast(data: ByteArray): ByteArray

/** [size] bytes inflated from the zlib stream that starts at [offset] in [data]; null if it holds fewer or is broken. */
expect fun zlibInflate(data: ByteArray, offset: Int, size: Int): ByteArray?
