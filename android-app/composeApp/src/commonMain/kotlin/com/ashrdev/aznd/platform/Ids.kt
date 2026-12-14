package com.ashrdev.aznd.platform

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * [length] random lowercase hex characters (at most 12), for ids like "style_3f9a…". Taken from the start of a
 * random UUID, as the app did with java.util.UUID, so the format and randomness are unchanged.
 */
@OptIn(ExperimentalUuidApi::class)
fun randomHexId(length: Int): String {
    require(length in 1..12) { "length must be 1..12" }
    return Uuid.random().toHexString().take(length)
}
