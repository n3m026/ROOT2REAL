package io.github.luffy016.roottoreal.apply

import io.github.luffy016.apply.Tracker
import io.github.luffy016.roottoreal.Env
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path.Companion.toPath
import okio.SYSTEM

/**
 * The admissions tracker, kept as one JSON file in the app's private folder (it's small: a few hundred rows).
 * Written atomically (temp file, then rename) so a crash never leaves half a file. Never leaves the device.
 */
object TrackerStore {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val path get() = Env.platform.dataDir.toPath() / "tracker.json"
    private val _tracker = MutableStateFlow<Tracker?>(null)
    private var loaded = false

    val tracker: StateFlow<Tracker?> get() { load(); return _tracker }

    fun load(): Tracker? {
        if (!loaded) {
            loaded = true
            _tracker.value = runCatching { FileSystem.SYSTEM.read(path) { json.decodeFromString(Tracker.serializer(), readUtf8()) } }.getOrNull()
        }
        return _tracker.value
    }

    fun save(t: Tracker?) {
        val fs = FileSystem.SYSTEM
        if (t == null) fs.delete(path) else {
            val tmp = path.parent!! / "tracker.json.tmp"
            fs.write(tmp) { writeUtf8(json.encodeToString(Tracker.serializer(), t)) }
            fs.atomicMove(tmp, path)
        }
        loaded = true; _tracker.value = t
        Env.platform.scheduleReminders()
        Env.platform.refreshWidget()
    }

    fun update(f: (Tracker) -> Tracker) { load()?.let { save(f(it)) } }

    /** For full backups: the tracker as text, and back. */
    fun export(): String? = load()?.let { json.encodeToString(Tracker.serializer(), it) }
    fun restore(text: String?) = save(text?.let { json.decodeFromString(Tracker.serializer(), it) })
}
