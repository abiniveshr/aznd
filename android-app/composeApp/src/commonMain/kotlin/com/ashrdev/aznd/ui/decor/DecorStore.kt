package com.ashrdev.aznd.ui.decor

import com.russhwolf.settings.Settings
import androidx.compose.runtime.compositionLocalOf
import com.ashrdev.aznd.platform.nowMillis
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.ashrdev.aznd.platform.json.JSONArray
import com.ashrdev.aznd.platform.MainThread
import com.ashrdev.aznd.platform.SettingsFactory
import com.ashrdev.aznd.platform.uptimeMillis

/** A decor shown in place of the active one: the editor's live previews. */
val LocalDecorOverride = compositionLocalOf<Decor?> { null }

/**
 * The saved decors and which one is on, kept beside the active theme (its own preferences file, so a theme change never
 * touches it and any theme can wear any decor). Built-ins are read-only; the editor works on a copy ([working]).
 */
object DecorStore {
    private const val PREFS = "aznd_decor"
    private var prefs: Settings? = null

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
    private var liveAt = 0L
    private var cancelLive: (() -> Unit)? = null
    private fun liveTask() { cancelLive = null; liveAt = uptimeMillis(); _active.value = if (_dirty.value) _working.value else byId(_activeId.value) ?: Decor.None }

    private fun scheduleLive() {
        cancelLive?.invoke(); cancelLive = null
        val wait = LIVE_MS - (uptimeMillis() - liveAt)
        if (wait <= 0L) liveTask() else cancelLive = MainThread.postDelayed(wait) { liveTask() }
    }

    /** Back to drawing the saved active decor (the editor opened another decor, or its edits were discarded). */
    private fun stopLive() { cancelLive?.invoke(); cancelLive = null; refreshActive() }

    /** Called after a decor is saved or deleted (Android: Flex posters using it are drawn again). */
    internal var decorChangeListener: () -> Unit = {}

    /** Whether [init] has run. */
    val initialized: Boolean get() = prefs != null

    /** Loads the saved decors (once). Android also sets up the image cache first: see the Context overload. */
    fun init(settings: SettingsFactory) {
        if (prefs != null) return
        DecorRegistry.init(settings)
        val p = settings.open(PREFS)
        prefs = p
        val arr = runCatching { JSONArray(p.getString("list", "[]")) }.getOrDefault(JSONArray())
        _user.value = (0 until arr.length()).mapNotNull { runCatching { decorFromJson(arr.getJSONObject(it)) }.getOrNull() }
        rebuild()
        _activeId.value = p.getString("active", Decor.None.id)
        refreshActive()
    }

    private fun rebuild() { _decors.value = DecorBuiltIns.all + _user.value }

    private fun refreshActive() {
        _active.value = byId(_activeId.value) ?: Decor.None
    }

    fun byId(id: String?): Decor? = if (id == null) null else if (id == Decor.None.id) Decor.None else _decors.value.firstOrNull { it.id == id }

    private fun persist() {
        prefs?.let { p ->
            p.putString("list", JSONArray(_user.value.map { it.toJson() }).toString())
            p.putString("active", _activeId.value)
        }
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
        val d = Decor(Decor.newId(), name, updatedAt = nowMillis())
        _user.value = _user.value + d; rebuild(); persist()
        _working.value = d; _dirty.value = false; _history.value = emptyList(); _canUndo.value = false
        stopLive()
        return d
    }

    private fun copyOf(src: Decor, name: String): Decor {
        val d = Decor(Decor.newId(), name, src.decorations.map { it.copy(id = newDecorId()) }, false, nowMillis())
        _user.value = _user.value + d; rebuild(); persist()
        return d
    }

    /** Stores [decor] as a saved decor of the person's (replacing the one with its id) without changing the active or the working decor. */
    fun put(decor: Decor) {
        val d = decor.copy(builtIn = false, updatedAt = nowMillis())
        _user.value = _user.value.filterNot { it.id == d.id } + d
        rebuild(); refreshActive(); persist()
        decorChangeListener()
    }

    fun duplicate(id: String): Decor? = byId(id)?.let { copyOf(it, "${it.name} copy") }

    private var lastKey: String? = null
    private var lastAt = 0L

    /** An edit of the working decor, kept for undo. Edits with the same [key] in quick succession (a slider drag) are one undo step. */
    fun update(key: String? = null, transform: (Decor) -> Decor) {
        val cur = _working.value
        val next = transform(cur)
        if (next == cur) return
        val now = nowMillis()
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
        val w = _working.value.copy(updatedAt = nowMillis())
        if (w.builtIn) return
        // What the app showed while editing is what is saved: the saved decor is the one that is on.
        if (_dirty.value) _activeId.value = w.id
        _user.value = _user.value.map { if (it.id == w.id) w else it }
        _working.value = w; _dirty.value = false
        rebuild(); stopLive(); persist()
        decorChangeListener()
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
