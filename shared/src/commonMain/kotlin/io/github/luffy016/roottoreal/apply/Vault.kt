package io.github.luffy016.roottoreal.apply

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.luffy016.apply.Tracker
import io.github.luffy016.apply.zipOf
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.nowMs
import io.github.luffy016.roottoreal.store
import io.github.luffy016.roottoreal.ui.Amber
import io.github.luffy016.roottoreal.ui.Crimson
import io.github.luffy016.roottoreal.ui.Gold
import io.github.luffy016.roottoreal.ui.Label
import io.github.luffy016.roottoreal.ui.Muted
import io.github.luffy016.roottoreal.ui.Radius
import io.github.luffy016.roottoreal.ui.Tile
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.dialogs.openFileWithDefaultApplication
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.size
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import okio.SYSTEM
import kotlin.random.Random

/** One file in the vault. [owner]: "doc:<id>" (a shared document, so every university that uses it) or "chk:<id>" (one university's item). */
@Serializable
internal data class VaultFile(val id: String, val owner: String, val name: String, val size: Long, val added: Long)

/**
 * The document vault: the student's own files (passport scan, transcripts, LOMs…) kept in the app's private folder,
 * linked to checklist items. Nothing leaves the device unless the user opens, saves or exports a file.
 * The files are not in backups and go away with the app, which the vault note says plainly.
 */
internal object Vault {
    const val MAX_BYTES = 25L * 1024 * 1024
    private val json = Json { ignoreUnknownKeys = true }
    private val dir get() = Env.platform.dataDir.toPath() / "vault"
    private var loadedFrom: String? = null
    private var all by mutableStateOf<List<VaultFile>>(emptyList())

    val files: List<VaultFile> get() { load(); return all }
    fun of(owner: String) = files.filter { it.owner == owner }
    fun path(f: VaultFile): Path = dir / "${f.id}-${f.name}"
    fun bytes(f: VaultFile): ByteArray = FileSystem.SYSTEM.read(path(f)) { readByteArray() }

    // shortcut: no lock; adds and removes come one at a time from taps. Add a Mutex if anything ever writes in bulk.
    fun add(owner: String, name: String, bytes: ByteArray): VaultFile {
        require(bytes.size <= MAX_BYTES) { "That file is over ${MAX_BYTES / (1024 * 1024)} MB. Shrink or split it first." }
        load()
        val f = VaultFile("f" + nowMs().toString(36) + Random.nextInt(1000), owner, clean(name.substringAfterLast('/').substringAfterLast('\\')), bytes.size.toLong(), nowMs())
        FileSystem.SYSTEM.createDirectories(dir)
        FileSystem.SYSTEM.write(path(f)) { write(bytes) }
        save(all + f)
        return f
    }

    fun remove(f: VaultFile) {
        load()
        runCatching { FileSystem.SYSTEM.delete(path(f)) }
        save(all.filter { it.id != f.id })
    }

    /** Every file, in folders named after the document or university: "Shared documents/Passport/scan.pdf". */
    fun entries(t: Tracker?): List<Pair<String, ByteArray>> {
        val seen = HashSet<String>()
        return files.mapNotNull { f ->
            val folder = folder(t, f.owner)
            val p = "$folder/${f.name}".let { if (seen.add(it)) it else "$folder/${f.id}-${f.name}" }
            runCatching { p to bytes(f) }.getOrNull()
        }
    }
    // shortcut: the whole zip is built in memory; fine for documents (tens of MB). Stream it if vaults grow past ~200 MB.
    fun zip(t: Tracker?): ByteArray = zipOf(entries(t))

    private fun folder(t: Tracker?, owner: String): String = when {
        owner.startsWith("doc:") -> "Shared documents/" + clean(t?.doc(owner.removePrefix("doc:"))?.name ?: "Other")
        owner.startsWith("chk:") -> t?.checklist?.firstOrNull { it.id == owner.removePrefix("chk:") }
            ?.let { c -> clean(t.unis.firstOrNull { it.id == c.uniId }?.university ?: c.uniId) + "/" + clean(c.requirement) } ?: "Other"
        else -> "Other"
    }

    /** A name safe as one path segment on every OS; keeps the end, so the extension survives. */
    fun clean(name: String): String = name
        .map { if (it.isLetterOrDigit() || it in "._- ()") it else '_' }.joinToString("").trim().trimStart('.').takeLast(80).ifBlank { "file" }

    private fun load() {
        val d = Env.platform.dataDir
        if (loadedFrom == d) return
        loadedFrom = d
        all = runCatching { json.decodeFromString(ListSerializer(VaultFile.serializer()), FileSystem.SYSTEM.read(dir / "index.json") { readUtf8() }) }.getOrDefault(emptyList())
    }

    private fun save(fs: List<VaultFile>) {
        all = fs
        FileSystem.SYSTEM.createDirectories(dir)
        val tmp = dir / "index.json.tmp"
        FileSystem.SYSTEM.write(tmp) { writeUtf8(json.encodeToString(ListSerializer(VaultFile.serializer()), fs)) }
        FileSystem.SYSTEM.atomicMove(tmp, dir / "index.json")
    }
}

internal fun sizeText(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> "${(bytes * 10 / (1024 * 1024)) / 10.0} MB"
}

private const val WARNING = "Files stay only inside this app. Uninstalling it or clearing its data deletes them, and backups don't include them. " +
    "Export the vault as a zip now and then, and keep your originals too."

/** The vault's size, the warning, and the export button. */
@Composable
internal fun VaultNote(t: Tracker) {
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    val files = Vault.files
    val saver = rememberFileSaverLauncher(dialogSettings = FileKitDialogSettings.createDefault()) { f ->
        f ?: return@rememberFileSaverLauncher
        scope.launch {
            note = try { f.write(withContext(Dispatchers.Default) { Vault.zip(t) }); "Exported ${files.size} ${if (files.size == 1) "file" else "files"}." }
            catch (e: CancellationException) { throw e } catch (e: Throwable) { "Couldn't export: ${e.message ?: "unknown error"}" }
        }
    }
    Tile(Modifier.fillMaxWidth(), accent = Amber, radius = Radius.Medium) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lock, null, tint = Gold, modifier = Modifier.size(20.dp))
            Text("  Document vault", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(if (files.isEmpty()) "empty" else "${files.size} ${if (files.size == 1) "file" else "files"} · ${sizeText(files.sumOf { it.size })}", style = MaterialTheme.typography.labelMedium, color = Muted)
        }
        Text("Tap the clip on any document to keep the file here. A shared document's file shows up in every university that needs it.",
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
        Text(WARNING, style = MaterialTheme.typography.bodySmall, color = Amber, modifier = Modifier.padding(top = 4.dp))
        OutlinedButton(onClick = { saver.launch("document-vault", "zip") }, enabled = files.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Label("Export vault (.zip)")
        }
        note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = Muted) }
    }
}

/** The clip: pick any file and keep it with [owner]. The first time, the warning comes up once. */
@Composable
internal fun AttachButton(owner: String, what: String) {
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<String?>(null) }
    val picker = rememberFilePickerLauncher { file ->
        file ?: return@rememberFilePickerLauncher
        scope.launch {
            problem = try {
                if (file.size() > Vault.MAX_BYTES) error("That file is over ${Vault.MAX_BYTES / (1024 * 1024)} MB. Shrink or split it first.")
                withContext(Dispatchers.Default) { Vault.add(owner, file.name, file.readBytes()) }
                val p = store("vault")
                if (p.getBoolean("warned", false)) null else { p.edit().putBoolean("warned", true).apply(); "Saved. $WARNING" }
            } catch (e: CancellationException) { throw e } catch (e: Throwable) { e.message ?: "Couldn't keep that file." }
        }
    }
    IconButton(onClick = { picker.launch() }) { Icon(Icons.Filled.AttachFile, contentDescription = "Attach a file to $what", tint = Muted) }
    problem?.let { msg ->
        AlertDialog(onDismissRequest = { problem = null }, title = { Text("Document vault") }, text = { Text(msg) },
            confirmButton = { TextButton(onClick = { problem = null }) { Label("Got it") } })
    }
}

/** The files kept with [owner]: tap to open; the menu saves a copy or deletes. */
@Composable
internal fun VaultFiles(owner: String, modifier: Modifier = Modifier) {
    val files = Vault.of(owner)
    if (files.isEmpty()) return
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf<VaultFile?>(null) }
    var deleting by remember { mutableStateOf<VaultFile?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    val saver = rememberFileSaverLauncher(dialogSettings = FileKitDialogSettings.createDefault()) { out ->
        val f = saving ?: return@rememberFileSaverLauncher
        saving = null
        out ?: return@rememberFileSaverLauncher
        scope.launch {
            try { out.write(withContext(Dispatchers.Default) { Vault.bytes(f) }) }
            catch (e: CancellationException) { throw e } catch (e: Throwable) { problem = "Couldn't save a copy: ${e.message ?: "unknown error"}" }
        }
    }
    fun open(f: VaultFile) {
        try { FileKit.openFileWithDefaultApplication(PlatformFile(Vault.path(f).toString())) }
        catch (e: Throwable) { problem = "No app here opens this file. Save a copy instead." }
    }
    Column(modifier.padding(start = 48.dp), verticalArrangement = Arrangement.spacedBy(0.dp)) {
        files.forEach { f ->
            Row(Modifier.fillMaxWidth().clickable(onClickLabel = "Open ${f.name}") { open(f) }, verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null, tint = Gold, modifier = Modifier.size(18.dp))
                Text(f.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 8.dp))
                Text(sizeText(f.size), style = MaterialTheme.typography.labelSmall, color = Muted)
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More for ${f.name}", tint = Muted) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Open") }, onClick = { menu = false; open(f) })
                        DropdownMenuItem(text = { Text("Save a copy") }, onClick = {
                            menu = false; saving = f
                            saver.launch(f.name.substringBeforeLast('.'), f.name.substringAfterLast('.', "").ifEmpty { null })
                        })
                        DropdownMenuItem(text = { Text("Delete", color = Crimson) }, onClick = { menu = false; deleting = f })
                    }
                }
            }
        }
    }
    deleting?.let { f ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete ${f.name}?") },
            text = { Text("It goes from this app for good. Your original, wherever you keep it, stays.") },
            confirmButton = { TextButton(onClick = { Vault.remove(f); deleting = null }) { Label("Delete", color = Crimson) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Label("Cancel") } })
    }
    problem?.let { msg ->
        AlertDialog(onDismissRequest = { problem = null }, text = { Text(msg) }, confirmButton = { TextButton(onClick = { problem = null }) { Label("OK") } })
    }
}
