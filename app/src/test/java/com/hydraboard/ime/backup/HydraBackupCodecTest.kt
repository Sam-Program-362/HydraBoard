package com.hydraboard.ime.backup

import com.hydraboard.ime.clipboard.PinFolder
import com.hydraboard.ime.data.CustomDictionaryEntry
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.OneHandedMode
import com.hydraboard.ime.toolbar.ToolbarActionId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class HydraBackupCodecTest {

    @Test
    fun roundTripPreservesSettingsDictionaryFoldersAndLargeBlob() {
        val largePayload = "A".repeat(300_000) + "\nend\tline\\slash"
        val payload = HydraBackupPayload(
            createdAtMs = 1_700_000_000_000L,
            settings = KeyboardGeometryConfig(
                keyRowHeightDp = 52f,
                showNumberRow = true,
                themeMode = HydraThemeMode.SOFT_LIGHT,
                suggestionSlotCount = 4,
                oneHandedMode = OneHandedMode.RIGHT,
                oneHandedWidthFraction = 0.80f,
                toolbarActionOrder = listOf(ToolbarActionId.ONE_HANDED, ToolbarActionId.CLIPBOARD),
                recentEmojis = listOf("😊", "🔥"),
                recentKaomojis = listOf("(╯°□°）╯︵ ┻━┻"),
            ),
            dictionary = listOf(
                CustomDictionaryEntry("d1", "HydraBoard", "hb"),
                CustomDictionaryEntry("d2", "Durgapur\tWB", "dgp"),
            ),
            folders = listOf(
                PinFolder("f1", "Work Notes", 1_700_000_001_000L, 0),
            ),
            pinnedClips = listOf(
                BackupPinnedClip(
                    id = "p1",
                    title = "Greeting",
                    preview = "Hello\nWorld",
                    text = "Hello\nWorld",
                    isFileBacked = false,
                    folderId = "f1",
                    createdAtMs = 1_700_000_002_000L,
                ),
                BackupPinnedClip(
                    id = "p2",
                    title = "Big Snippet",
                    preview = "AAA...",
                    text = largePayload,
                    isFileBacked = true,
                    folderId = null,
                    createdAtMs = 1_700_000_003_000L,
                ),
            ),
        )

        val baos = ByteArrayOutputStream()
        val exportRes = HydraBackupCodec.exportZip(payload, baos)
        assertTrue(exportRes is BackupResult.Success)

        val importRes = HydraBackupCodec.importZip(ByteArrayInputStream(baos.toByteArray()))
        assertTrue("Expected success but got $importRes", importRes is BackupResult.Success)
        val restored = (importRes as BackupResult.Success).value

        // Settings preserved & sensitive/transient recents strictly excluded
        assertEquals(52f, restored.settings.keyRowHeightDp, 0.01f)
        assertTrue(restored.settings.showNumberRow)
        assertEquals(HydraThemeMode.SOFT_LIGHT, restored.settings.themeMode)
        assertEquals(4, restored.settings.suggestionSlotCount)
        assertEquals(OneHandedMode.RIGHT, restored.settings.oneHandedMode)
        assertEquals(0.80f, restored.settings.oneHandedWidthFraction, 0.001f)
        assertEquals(ToolbarActionId.ONE_HANDED, restored.settings.toolbarActionOrder.first())
        assertTrue(restored.settings.recentEmojis.isEmpty())
        assertTrue(restored.settings.recentKaomojis.isEmpty())

        // Dictionary, folders, and pinned clips (incl. >256 KB blob) preserved verbatim
        assertEquals(2, restored.dictionary.size)
        assertEquals("Durgapur\tWB", restored.dictionary[1].word)
        assertEquals(1, restored.folders.size)
        assertEquals("Work Notes", restored.folders[0].name)
        assertEquals(2, restored.pinnedClips.size)
        assertEquals("Hello\nWorld", restored.pinnedClips[0].text)
        assertEquals(largePayload, restored.pinnedClips[1].text)
        assertTrue(restored.pinnedClips[1].isFileBacked)
    }

    @Test
    fun rejectsZipSlipTraversalEntries() {
        assertFalse(HydraBackupCodec.isSafeEntryName("../evil.txt"))
        assertFalse(HydraBackupCodec.isSafeEntryName("blobs/../../etc/passwd"))
        assertFalse(HydraBackupCodec.isSafeEntryName("/etc/passwd"))
        assertFalse(HydraBackupCodec.isSafeEntryName("blobs\\evil.txt"))
        assertFalse(HydraBackupCodec.isSafeEntryName("C:/Windows/win.ini"))
        assertFalse(HydraBackupCodec.isSafeEntryName("manifest.tsv\u0000.jpg"))
        assertFalse(HydraBackupCodec.isSafeEntryName("unexpected.dex"))
        assertTrue(HydraBackupCodec.isSafeEntryName("manifest.tsv"))
        assertTrue(HydraBackupCodec.isSafeEntryName("blobs/pin_123.txt"))

        val evilZip = ByteArrayOutputStream()
        ZipOutputStream(evilZip).use { zos ->
            zos.putNextEntry(ZipEntry("blobs/../../evil.txt"))
            zos.write("boom".toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }
        val res = HydraBackupCodec.importZip(ByteArrayInputStream(evilZip.toByteArray()))
        assertTrue(res is BackupResult.Error)
        assertTrue((res as BackupResult.Error).message.contains("unsafe", ignoreCase = true))
    }

    @Test
    fun rejectsOversizedEntryAgainstZipBomb() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.tsv"))
            zos.write("format\t${HydraBackupCodec.FORMAT_ID}\nschemaVersion\t1".toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
            zos.putNextEntry(ZipEntry("settings.tsv"))
            zos.write("A".repeat(2048).toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }
        val res = HydraBackupCodec.importZip(
            input = ByteArrayInputStream(baos.toByteArray()),
            maxEntryBytes = 512,
        )
        assertTrue(res is BackupResult.Error)
        assertTrue((res as BackupResult.Error).message.contains("size limit", ignoreCase = true))
    }

    @Test
    fun rejectsUnsupportedSchemaVersion() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("manifest.tsv"))
            zos.write("format\t${HydraBackupCodec.FORMAT_ID}\nschemaVersion\t99".toByteArray(StandardCharsets.UTF_8))
            zos.closeEntry()
        }
        val res = HydraBackupCodec.importZip(ByteArrayInputStream(baos.toByteArray()))
        assertTrue(res is BackupResult.Error)
        assertTrue((res as BackupResult.Error).message.contains("schema version", ignoreCase = true))
    }
}
