package com.ashrdev.aznd.platform

import com.ashrdev.aznd.resources.Res
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.ExperimentalResourceApi

/**
 * Files bundled with the app, under composeResources/files/ (e.g. "exercise_seed.txt",
 * "fonts/Anton-Regular.ttf"). Reads block, so call them off the main thread, as the old asset reads were.
 */
@OptIn(ExperimentalResourceApi::class)
object AppAssets {
    fun readBytes(path: String): ByteArray = runBlocking { Res.readBytes("files/$path") }

    fun readText(path: String): String = readBytes(path).decodeToString()

    /** Platform URI of a bundled file (Android: file:///android_asset/composeResources/...). */
    fun uri(path: String): String = Res.getUri("files/$path")
}
