package com.ashrdev.aznd.ui.workout.exercise

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Movie
import android.graphics.drawable.Animatable
import android.graphics.drawable.Drawable
import android.os.Build
import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.data.workout.ExerciseTutorial
import com.ashrdev.aznd.data.workout.TutorialStore
import com.ashrdev.aznd.data.workout.forExercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.ashrdev.aznd.ui.theme.Space
import com.ashrdev.aznd.platform.AppAssets
import com.ashrdev.aznd.platform.androidAssetPath

/** A decoded demo GIF: a [Drawable] that animates itself from Android 9, a [Movie] drawn frame by frame before that. */
private sealed interface Demo {
    class Animated(val drawable: Drawable) : Demo
    class Legacy(val movie: Movie) : Demo
}

private class TutorialLoad(val tutorial: ExerciseTutorial?, val demo: Demo?)

@Composable
fun ExerciseTutorialPage(exercise: Exercise, bottomPadding: Dp) {
    val context = LocalContext.current.applicationContext
    val load by produceState<TutorialLoad?>(null, exercise.id) {
        value = withContext(Dispatchers.IO) {
            val tutorial = TutorialStore.forExercise(context, exercise.seedKey)
            val demo = tutorial?.frames?.firstOrNull()?.let { path -> decodeDemo(context, path) }
            TutorialLoad(tutorial, demo)
        }
    }

    val loaded = load ?: return
    val form = (rememberExerciseLesson(exercise) ?: return).form
    val tutorial = loaded.tutorial ?: ExerciseTutorial(emptyList(), emptyList())
    if (loaded.tutorial == null && form == null) {
        Box(Modifier.fillMaxSize().padding(Space.xl), contentAlignment = Alignment.Center) {
            Text(
                "No tutorial for this exercise yet.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding
        ),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        form?.let { item(key = "form") { ExerciseFormSection(it) } }
        loaded.demo?.let { demo ->
            item(key = "demo") {
                when (demo) {
                    is Demo.Animated -> AnimatedDemo(demo.drawable)
                    is Demo.Legacy -> LegacyDemo(demo.movie)
                }
            }
        }
        if (tutorial.steps.isNotEmpty()) {
            item(key = "steps-title") { Text("Steps", style = MaterialTheme.typography.titleMedium) }
            itemsIndexed(tutorial.steps) { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    Text(
                        "${index + 1}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
        tutorial.credit?.let { credit ->
            item(key = "credit") {
                Text(
                    credit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun decodeDemo(context: Context, path: String): Demo? = runCatching {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Demo.Animated(ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.assets, androidAssetPath(path))))
    } else {
        // Read into memory first: Movie needs to rewind its input, which an asset stream may not allow.
        val bytes = AppAssets.readBytes(path)
        @Suppress("DEPRECATION")
        Movie.decodeByteArray(bytes, 0, bytes.size)?.let { Demo.Legacy(it) }
    }
}.getOrNull()

private fun demoModifier(width: Int, height: Int): Modifier =
    Modifier
        .fillMaxWidth()
        .aspectRatio(width.coerceAtLeast(1).toFloat() / height.coerceAtLeast(1))

@Composable
private fun AnimatedDemo(drawable: Drawable) {
    DisposableEffect(drawable) {
        (drawable as? Animatable)?.start()
        onDispose { (drawable as? Animatable)?.stop() }
    }
    AndroidView(
        factory = { ImageView(it).apply { scaleType = ImageView.ScaleType.FIT_CENTER } },
        update = { it.setImageDrawable(drawable) },
        modifier = demoModifier(drawable.intrinsicWidth, drawable.intrinsicHeight)
    )
}

@Suppress("DEPRECATION")
@Composable
private fun LegacyDemo(movie: Movie) {
    // Movie only draws reliably on a software canvas, so each frame goes through a bitmap.
    val bitmap = remember(movie) {
        Bitmap.createBitmap(
            movie.width().coerceAtLeast(1), movie.height().coerceAtLeast(1), Bitmap.Config.ARGB_8888
        )
    }
    val canvas = remember(bitmap) { android.graphics.Canvas(bitmap) }
    val time = remember(movie) { mutableIntStateOf(0) }
    LaunchedEffect(movie) {
        val duration = movie.duration().coerceAtLeast(1)
        val start = withFrameMillis { it }
        while (true) {
            withFrameMillis { time.intValue = ((it - start) % duration).toInt() }
        }
    }
    Canvas(demoModifier(bitmap.width, bitmap.height)) {
        movie.setTime(time.intValue)
        movie.draw(canvas, 0f, 0f)
        drawIntoCanvas {
            it.nativeCanvas.drawBitmap(
                bitmap, null, android.graphics.RectF(0f, 0f, size.width, size.height),
                android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
            )
        }
    }
}
