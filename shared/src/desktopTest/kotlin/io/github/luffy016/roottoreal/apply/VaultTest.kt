package io.github.luffy016.roottoreal.apply

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.luffy016.apply.Check
import io.github.luffy016.apply.Doc
import io.github.luffy016.apply.Tracker
import io.github.luffy016.roottoreal.Env
import io.github.luffy016.roottoreal.MapStore
import io.github.luffy016.roottoreal.Platform
import io.github.luffy016.roottoreal.Store
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class VaultTest {
    @Test fun keepsLinksAndZipsByFolder() {
        val dir = Files.createTempDirectory("vault").toFile()
        Env.install(object : Platform {
            override val kind = Platform.Kind.Desktop
            override val dataDir = dir.path
            override val databasePath = ""
            override fun store(name: String): Store = MapStore(emptyMap()) {}
            override val backupPlace = ""
            override fun saveBackup(json: String) = ""
            @Composable override fun FocusScreen(modifier: Modifier, onClose: () -> Unit) {}
        })
        val t = Tracker(
            docs = listOf(Doc("D01", "Passport / ID")),
            unis = listOf(io.github.luffy016.apply.Uni("U01", "TU Example", "MSc", hardDeadline = kotlinx.datetime.LocalDate(2027, 3, 1))),
            checklist = listOf(Check("C1", "U01", "D01", "Passport"), Check("C2", "U01", "", "LOM", source = "UNI_CUSTOM")),
        )
        val pass = Vault.add("doc:D01", "../scan.pdf", byteArrayOf(1, 2, 3))
        Vault.add("doc:D01", "scan.pdf", byteArrayOf(4))
        val lom = Vault.add("chk:C2", "LOM final.docx", byteArrayOf(5, 6))
        assertEquals("scan.pdf", pass.name)   // no path tricks in names
        assertEquals(2, Vault.of("doc:D01").size)
        assertEquals(listOf(lom), Vault.of("chk:C2"))

        val zip = ZipInputStream(ByteArrayInputStream(Vault.zip(t)))
        val names = generateSequence { zip.nextEntry }.map { it.name to zip.readBytes().toList() }.toMap()
        assertEquals(listOf<Byte>(1, 2, 3), names["Shared documents/Passport _ ID/scan.pdf"])
        assertTrue(names.keys.any { it.startsWith("Shared documents/Passport _ ID/f") && it.endsWith("-scan.pdf") })   // same name twice: both kept
        assertEquals(listOf<Byte>(5, 6), names["TU Example/LOM/LOM final.docx"])

        Vault.remove(pass)
        assertEquals(1, Vault.of("doc:D01").size)
        assertTrue(!Files.exists(dir.toPath().resolve("vault/${pass.id}-scan.pdf")))
        assertFailsWith<IllegalArgumentException> { Vault.add("doc:D01", "big.pdf", ByteArray((Vault.MAX_BYTES + 1).toInt())) }
    }
}
