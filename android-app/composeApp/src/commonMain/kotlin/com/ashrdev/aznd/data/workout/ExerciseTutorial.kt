package com.ashrdev.aznd.data.workout

import com.ashrdev.aznd.platform.json.JSONObject
import com.ashrdev.aznd.platform.AppAssets

const val TUTORIAL_ASSET = "tutorials.json"

data class ExerciseTutorial(
    val steps: List<String>,
    val frames: List<String>,
    val credit: String? = null
)

fun parseTutorials(text: String): Map<String, ExerciseTutorial> {
    val root = JSONObject(text)
    val result = HashMap<String, ExerciseTutorial>()
    val keys = root.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        val node = root.optJSONObject(key) ?: continue
        val steps = node.optJSONArray("steps")
        val frames = node.optJSONArray("frames")
        result[key] = ExerciseTutorial(
            steps = List(steps?.length() ?: 0) { steps!!.getString(it) },
            frames = List(frames?.length() ?: 0) { frames!!.getString(it) },
            credit = node.optString("credit").takeIf { it.isNotBlank() }
        )
    }
    return result
}

object TutorialStore {
    // Read by any thread; two threads racing at the first read both parse the same file to the same result.
    @kotlin.concurrent.Volatile
    private var cache: Map<String, ExerciseTutorial>? = null

    fun forExercise(seedKey: String?): ExerciseTutorial? {
        if (seedKey == null) return null
        val all = cache ?: runCatching {
            parseTutorials(AppAssets.readText(TUTORIAL_ASSET))
        }.getOrDefault(emptyMap()).also { cache = it }
        return all[seedKey]?.takeIf { it.steps.isNotEmpty() || it.frames.isNotEmpty() }
    }
}
