package com.ashrdev.aznd.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import kotlinx.cinterop.BooleanVar
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileModificationDate
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.writeToFile
import platform.posix.remove

/** iOS files: dataDir = Application Support/aznd (backed up), cacheDir = Caches/aznd (the system may clear it). */
class IosFiles(
    override val dataDir: String = searchPath(NSApplicationSupportDirectory),
    override val cacheDir: String = searchPath(NSCachesDirectory),
) : AppFiles

private fun searchPath(directory: platform.Foundation.NSSearchPathDirectory): String {
    val base = (NSSearchPathForDirectoriesInDomains(directory, NSUserDomainMask, true).firstOrNull() as? String) ?: "/tmp"
    val dir = "$base/aznd"
    Fs.mkdirs(dir)
    return dir
}

@OptIn(ExperimentalForeignApi::class)
actual object Fs {
    private val fm get() = NSFileManager.defaultManager

    /** 0 = missing, 1 = file, 2 = folder. */
    private fun kind(path: String): Int = memScoped {
        val isDir = alloc<BooleanVar>()
        if (!fm.fileExistsAtPath(path, isDir.ptr)) 0 else if (isDir.value) 2 else 1
    }

    internal fun exists(path: String): Boolean = kind(path) != 0

    actual fun isFile(path: String): Boolean = kind(path) == 1

    actual fun length(path: String): Long =
        (fm.attributesOfItemAtPath(path, null)?.get(NSFileSize) as? NSNumber)?.longLongValue ?: 0L

    actual fun readBytes(path: String): ByteArray? =
        if (kind(path) != 1) null else NSData.dataWithContentsOfFile(path)?.toByteArray()

    actual fun writeBytes(path: String, bytes: ByteArray): Boolean =
        try {
            bytes.toNSData().writeToFile(path, atomically = false)
        } catch (_: Exception) {
            false
        }

    /** Like java.io.File.mkdirs: true only when the folder was created by this call. */
    actual fun mkdirs(path: String): Boolean =
        kind(path) == 0 && fm.createDirectoryAtPath(path, withIntermediateDirectories = true, attributes = null, error = null)

    // posix rename replaces an existing target atomically, as java.io.File.renameTo does on Unix.
    actual fun rename(from: String, to: String): Boolean = platform.posix.rename(from, to) == 0

    // posix remove deletes a file or an empty folder, as java.io.File.delete.
    actual fun delete(path: String): Boolean = remove(path) == 0

    /** True when nothing is left (also when [path] never existed), as kotlin.io.deleteRecursively. */
    actual fun deleteRecursively(path: String): Boolean =
        kind(path) == 0 || fm.removeItemAtPath(path, null)

    actual fun list(dir: String): List<String>? =
        if (kind(dir) != 2) null else fm.contentsOfDirectoryAtPath(dir, null)?.filterIsInstance<String>()

    actual fun lastModified(path: String): Long =
        ((fm.attributesOfItemAtPath(path, null)?.get(NSFileModificationDate) as? NSDate)?.timeIntervalSince1970?.times(1000.0))?.toLong() ?: 0L

    actual fun setLastModified(path: String, millis: Long): Boolean =
        fm.setAttributes(mapOf(NSFileModificationDate to NSDate.dateWithTimeIntervalSince1970(millis / 1000.0)), ofItemAtPath = path, error = null)

    actual fun totalBytes(dir: String): Long {
        var sum = 0L
        for (sub in fm.subpathsOfDirectoryAtPath(dir, null).orEmpty()) {
            val p = joinPath(dir, sub as? String ?: continue)
            if (kind(p) == 1) sum += length(p)
        }
        return sum
    }
}
