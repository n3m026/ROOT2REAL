package io.github.luffy016.roottoreal.apply

import io.github.luffy016.apply.Tracker
import io.github.luffy016.roottoreal.Env
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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

    private val io = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val writing = Mutex()

    /** Optimistic: the screen shows the change at once; the file is written in the background, newest state last. */
    fun save(t: Tracker?) {
        loaded = true; _tracker.value = t
        io.launch { writing.withLock { write(_tracker.value) } }
        Env.platform.scheduleReminders()
        Env.platform.refreshWidget()
    }

    private fun write(t: Tracker?) {
        val fs = FileSystem.SYSTEM
        if (t == null) fs.delete(path) else {
            val tmp = path.parent!! / "tracker.json.tmp"
            fs.write(tmp) { writeUtf8(json.encodeToString(Tracker.serializer(), t)) }
            fs.atomicMove(tmp, path)
        }
    }

    fun update(f: (Tracker) -> Tracker) { load()?.let { save(f(it)) } }

    /** For full backups: the tracker as text, and back. */
    fun export(): String? = load()?.let { json.encodeToString(Tracker.serializer(), it) }
    fun restore(text: String?) = save(text?.let { json.decodeFromString(Tracker.serializer(), it) })
}
