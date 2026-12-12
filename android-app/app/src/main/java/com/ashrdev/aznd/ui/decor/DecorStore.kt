package com.ashrdev.aznd.ui.decor

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.compositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/** A decor shown in place of the active one: the editor's live previews. */
val LocalDecorOverride = compositionLocalOf<Decor?> { null }

/**
 * The saved decors and which one is on, kept beside the active theme (its own preferences file, so a theme change never
 * touches it and any theme can wear any decor). Built-ins are read-only; the editor works on a copy ([working]).
 */
object DecorStore {
    private const val PREFS = "aznd_decor"
    private var prefs: SharedPreferences? = null

    private val _user = MutableStateFlow<List<Decor>>(emptyList())
    private val _decors = MutableStateFlow<List<Decor>>(DecorBuiltIns.all)
    val decors: StateFlow<List<Decor>> = _decors.asStateFlow()

    private val _activeId = MutableStateFlow(Decor.None.id)
    val activeId: StateFlow<String> = _activeId.asStateFlow()

    private val _active = MutableStateFlow(Decor.None)

    /** What the app draws with now. */
    val active: StateFlow<Decor> = _active.asStateFlow()

    private val _working = MutableStateFlow(Decor.None)
    private val _dirty = MutableStateFlow(false)
    private val _history = MutableStateFlow<List<Decor>>(emptyList())
    val working: StateFlow<Decor> = _working.asStateFlow()
    val dirty: StateFlow<Boolean> = _dirty.asStateFlow()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    // ---- live apply: while the editor has unsaved edits the app draws the working decor (at most every LIVE_MS), as the theme editor does
    private const val LIVE_MS = 50L
    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var liveAt = 0L
    private val liveTask = Runnable { liveAt = SystemClock.uptimeMillis(); _active.value = if (_dirty.value) _working.value else byId(_activeId.value) ?: Decor.None }

    private fun scheduleLive() {
        handler.removeCallbacks(liveTask)
        val wait = LIVE_MS - (SystemClock.uptimeMillis() - liveAt)
        if (wait <= 0L) liveTask.run() else handler.postDelayed(liveTask, wait)
    }

    /** Back to drawing the saved active decor (the editor opened another decor, or its edits were discarded). */
    private fun stopLive() { handler.removeCallbacks(liveTask); refreshActive() }

    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        DecorRegistry.init(app)
        DecorImages.init(app)
        DecorStoreContext.ctx = app
        val p = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = p
        val arr = runCatching { JSONArray(p.getString("list", "[]")) }.getOrDefault(JSONArray())
        _user.value = (0 until arr.length()).mapNotNull { runCatching { decorFromJson(arr.getJSONObject(it)) }.getOrNull() }
        rebuild()
        _activeId.value = p.getString("active", Decor.None.id) ?: Decor.None.id
        refreshActive()
    }

    private fun rebuild() { _decors.value = DecorBuiltIns.all + _user.value }

    private fun refreshActive() {
        _active.value = byId(_activeId.value) ?: Decor.None
    }

    fun byId(id: String?): Decor? = if (id == null) null else if (id == Decor.None.id) Decor.None else _decors.value.firstOrNull { it.id == id }

    private fun persist() {
        prefs?.edit()?.putString("list", JSONArray(_user.value.map { it.toJson() }).toString())?.putString("active", _activeId.value)?.apply()
    }

    /** Puts [id] on (any theme keeps working). */
    fun select(id: String) {
        _activeId.value = if (byId(id) != null) id else Decor.None.id
        refreshActive(); persist()
    }

    /** Opens [id] for editing: a built-in is copied first (presets are read-only), the copy becomes the working decor. */
    fun edit(id: String): Decor {
        val d = byId(id) ?: Decor.None
        val target = if (d.builtIn) copyOf(d, "${d.name} copy") else d
        _working.value = target; _dirty.value = false; _history.value = emptyList(); _canUndo.value = false
        stopLive()
        return target
    }

    /** What the editor opens on when the person switches to Decor without having picked one: the active decor, else a new one. */
    fun openActiveOrNew() {
        val w = _working.value
        if (w.id != Decor.None.id && byId(w.id) != null) return
        val a = _activeId.value
        if (a != Decor.None.id) edit(a) else create()
    }

    fun create(name: String = "New decor"): Decor {
        val d = Decor(Decor.newId(), name, updatedAt = System.currentTimeMillis())
        _user.value = _user.value + d; rebuild(); persist()
        _working.value = d; _dirty.value = false; _history.value = emptyList(); _canUndo.value = false
        stopLive()
        return d
    }

    private fun copyOf(src: Decor, name: String): Decor {
        val d = Decor(Decor.newId(), name, src.decorations.map { it.copy(id = newDecorId()) }, false, System.currentTimeMillis())
        _user.value = _user.value + d; rebuild(); persist()
        return d
    }

    /** Stores [decor] as a saved decor of the person's (replacing the one with its id) without changing the active or the working decor. */
    fun put(decor: Decor) {
        val d = decor.copy(builtIn = false, updatedAt = System.currentTimeMillis())
        _user.value = _user.value.filterNot { it.id == d.id } + d
        rebuild(); refreshActive(); persist()
        com.ashrdev.aznd.ui.common.share.FlexDecorBridge.changed()
    }

    fun duplicate(id: String): Decor? = byId(id)?.let { copyOf(it, "${it.name} copy") }

    private var lastKey: String? = null
    private var lastAt = 0L

    /** An edit of the working decor, kept for undo. Edits with the same [key] in quick succession (a slider drag) are one undo step. */
    fun update(key: String? = null, transform: (Decor) -> Decor) {
        val cur = _working.value
        val next = transform(cur)
        if (next == cur) return
        val now = System.currentTimeMillis()
        val merge = key != null && key == lastKey && now - lastAt < 800
        lastKey = key; lastAt = now
        if (!merge) _history.value = (_history.value + cur).takeLast(30)
        _canUndo.value = true
        _working.value = next; _dirty.value = true
        scheduleLive()
    }

    fun undo() {
        val h = _history.value
        if (h.isEmpty()) return
        _working.value = h.last(); _history.value = h.dropLast(1); _canUndo.value = h.size > 1
        _dirty.value = true
        scheduleLive()
    }

    fun rename(name: String) = update { it.copy(name = name.ifBlank { it.name }) }

    fun save() {
        val w = _working.value.copy(updatedAt = System.currentTimeMillis())
        if (w.builtIn) return
        // What the app showed while editing is what is saved: the saved decor is the one that is on.
        if (_dirty.value) _activeId.value = w.id
        _user.value = _user.value.map { if (it.id == w.id) w else it }
        _working.value = w; _dirty.value = false
        rebuild(); stopLive(); persist()
        com.ashrdev.aznd.ui.common.share.FlexDecorBridge.changed()
    }

    fun discard() {
        byId(_working.value.id)?.let { _working.value = it }
        _dirty.value = false; _history.value = emptyList(); _canUndo.value = false
        stopLive()
    }

    fun delete(id: String) {
        if (byId(id)?.builtIn != false) return
        _user.value = _user.value.filterNot { it.id == id }
        if (_activeId.value == id) _activeId.value = Decor.None.id
        rebuild(); refreshActive(); persist()
    }
}
