package com.ashrdev.aznd.ui.workout.exercise

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ashrdev.aznd.data.workout.Exercise
import com.ashrdev.aznd.data.workout.ExerciseTutorial
import com.ashrdev.aznd.data.workout.TutorialStore
import com.ashrdev.aznd.ui.body.shape.BodyShapeStore
import com.ashrdev.aznd.ui.body3d.BodyCamera
import com.ashrdev.aznd.ui.body3d.BodyFatLayer
import com.ashrdev.aznd.ui.body3d.BodyStyles
import com.ashrdev.aznd.ui.body3d.BodyView
import com.ashrdev.aznd.ui.body3d.FormClip
import com.ashrdev.aznd.ui.body3d.FormGuide
import com.ashrdev.aznd.ui.body3d.FormShow
import com.ashrdev.aznd.ui.body3d.PoseStudio
import com.ashrdev.aznd.ui.body3d.SkinStudio
import com.ashrdev.aznd.ui.body3d.SkinTier
import com.ashrdev.aznd.ui.body3d.rememberBodyCamera
import com.ashrdev.aznd.ui.body3d.rememberBodyColors
import com.ashrdev.aznd.ui.theme.Space
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/** What there is to teach an exercise with: how it is done, right and wrong, and its steps. */
class ExerciseLesson(val form: FormGuide?, val tutorial: ExerciseTutorial?)

/** The body of the user doing an exercise. The first chip is the right form, the others are common mistakes, each seen from where it shows best. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseFormSection(guide: FormGuide, modifier: Modifier = Modifier) {
    var clip by remember(guide) { mutableStateOf(guide.right) }
    var working by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(true) }
    var slow by remember { mutableStateOf(false) }
    val camera = rememberBodyCamera()
    val colors = rememberBodyColors()
    val style = remember(colors) { BodyStyles.groups(colors, showBones = true) }
    val store = BodyShapeStore
    DisposableEffect(Unit) {
        SkinStudio.tier = SkinTier.MEDIUM
        onDispose {
            SkinStudio.tier = null
            PoseStudio.show = null
            PoseStudio.activation = emptyMap()
        }
    }
    LaunchedEffect(clip) {
        PoseStudio.time = 0f
        PoseStudio.show = FormShow(clip, guide.load, guide.known)
        look(camera, clip, guide)
    }
    LaunchedEffect(playing, slow) { PoseStudio.speed = if (!playing) 0f else if (slow) 0.4f else 1f }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
        Box(Modifier.fillMaxWidth().height(380.dp)) {
            BodyView(
                style = if (working) PoseStudio.fire(style) else style, shape = store.shape, camera = camera, modifier = Modifier.fillMaxSize(),
                fat = if (working) null else BodyFatLayer(store.cover.fat)
            )
            if (!PoseStudio.running) Text(
                "Getting ready…", Modifier.align(Alignment.BottomCenter), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            FilterChip(selected = !playing, onClick = { playing = !playing }, label = { Text(if (playing) "Pause" else "Play") })
            FilterChip(selected = slow, onClick = { slow = !slow }, label = { Text("Slow") })
            FilterChip(selected = working, onClick = { working = !working }, label = { Text("Muscles") })
        }
        FilterChip(selected = !clip.mistake, onClick = { clip = guide.right }, label = { Text("Right form") })
        if (guide.mistakes.isNotEmpty()) {
            Text("Common mistakes", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
                for (m in guide.mistakes) FilterChip(selected = clip.id == m.id, onClick = { clip = m }, label = { Text(m.label) })
            }
        }
    }
}

/** Turns [camera] to where [clip] is seen best. */
private fun look(camera: BodyCamera, clip: FormClip, guide: FormGuide) {
    val v = clip.view ?: return
    val (x, y, z) = v.from
    val deg = 180f / PI.toFloat()
    camera.yaw = atan2(-x, -y) * deg
    camera.pitch = asin((z / sqrt(x * x + y * y + z * z)).coerceIn(-1f, 1f)) * deg
    camera.pan = 0f
    camera.zoom = ((guide.right.view?.height ?: v.height) / v.height).coerceIn(0.9f, 1.6f) * if (clip.mistake) 1f else 0.9f
    camera.focus = if (clip.mistake) (v.center[2] / 1.85f).coerceIn(0.2f, 0.75f) else 0.5f
}

/** The form and the steps of [exercise], null until they are read. */
@Composable
fun rememberExerciseLesson(exercise: Exercise): ExerciseLesson? {
    val lesson by produceState<ExerciseLesson?>(null, exercise.id) {
        value = withContext(Dispatchers.Default) { ExerciseLesson(exercise.seedKey?.let(FormGuide::load), TutorialStore.forExercise(exercise.seedKey)) }
    }
    return lesson
}

/** The tutorial of [exercise] where there are no pictures to show with it. */
@Composable
fun ExerciseFormPage(exercise: Exercise, bottomPadding: Dp) {
    val lesson = rememberExerciseLesson(exercise) ?: return
    val steps = lesson.tutorial?.steps.orEmpty()
    if (lesson.form == null && steps.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(Space.xl), contentAlignment = Alignment.Center) {
            Text("No tutorial for this exercise yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Space.lg, end = Space.lg, top = Space.lg, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(Space.lg)
    ) {
        lesson.form?.let { form -> item(key = "form") { ExerciseFormSection(form) } }
        if (steps.isNotEmpty()) {
            item(key = "steps-title") { Text("Steps", style = MaterialTheme.typography.titleMedium) }
            itemsIndexed(steps) { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.md)) {
                    Text("${index + 1}.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    Text(step, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
