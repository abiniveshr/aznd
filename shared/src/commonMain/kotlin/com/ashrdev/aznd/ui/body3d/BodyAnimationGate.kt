package com.ashrdev.aznd.ui.body3d

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps a Filament view rendering while something changes and for a moment after, so that a still body costs nothing. */
internal class BodyAnimationGate {
    var running by mutableStateOf(true)
        private set
    private var job: Job? = null

    fun keep(scope: CoroutineScope) {
        running = true
        job?.cancel()
        job = scope.launch {
            delay(HOLD_MS)
            running = false
        }
    }

    private companion object {
        const val HOLD_MS = 400L
    }
}
