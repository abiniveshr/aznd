package com.ashrdev.aznd.platform

private const val ANDROID_ASSET = "file:///android_asset/"

/**
 * The AssetManager path of a bundled file ([AppAssets] path, e.g. "fonts/Anton-Regular.ttf"), for Android APIs that
 * read assets directly (Typeface, ImageDecoder, BitmapFactory) until P4 replaces them.
 */
fun androidAssetPath(path: String): String = AppAssets.uri(path).removePrefix(ANDROID_ASSET)
