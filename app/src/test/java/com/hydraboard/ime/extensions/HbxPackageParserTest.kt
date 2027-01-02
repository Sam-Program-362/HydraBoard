package com.hydraboard.ime.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class HbxPackageParserTest {

    private fun buildZip(entries: List<Pair<String, String>>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            for ((name, content) in entries) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(StandardCharsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private val validManifest = """
        {
          "id": "org.hydraboard.coder",
          "name": "Coder Keyboard",
          "version": "1.0.0",
          "author": "HydraBoard",
          "description": "Developer layout with Tab/Esc and dynamic shift modes.",
          "apiVersion": 1,
          "capabilities": ["layout", "shift_mode"]
        }
    """.trimIndent()

    @Test
    fun parsesValidDeclarativeHbxPackage() {
        val zip = buildZip(
            listOf(
                "manifest.json" to validManifest,
                "layouts/coder.json" to """{"rows": []}""",
                "shift_modes/cases.json" to """{"modes": ["camelCase", "snake_case"]}""",
            )
        )
        val res = HbxPackageParser.parseZip(ByteArrayInputStream(zip))
        assertTrue("Expected success but got $res", res is HbxResult.Success)
        val pkg = (res as HbxResult.Success).value
        assertEquals("org.hydraboard.coder", pkg.manifest.id)
        assertEquals("Coder Keyboard", pkg.manifest.name)
        assertEquals("1.0.0", pkg.manifest.version)
        assertEquals(setOf(HbxCapability.LAYOUT, HbxCapability.SHIFT_MODE), pkg.manifest.capabilities)
        assertEquals(2, pkg.assets.size)
        assertTrue(pkg.assets.containsKey("layouts/coder.json"))
    }

    @Test
    fun rejectsZeroDexAndExecutableFiles() {
        val forbidden = listOf("classes.dex", "lib/native.so", "plugin.jar", "evil.apk", "run.sh", "payload.js")
        for (file in forbidden) {
            val zip = buildZip(listOf("manifest.json" to validManifest, file to "bad"))
            val res = HbxPackageParser.parseZip(ByteArrayInputStream(zip))
            assertTrue("Expected rejection for $file", res is HbxResult.Error)
            assertTrue(
                "Expected zero-DEX message for $file, got $res",
                (res as HbxResult.Error).message.contains("zero-DEX", ignoreCase = true)
            )
        }
    }

    @Test
    fun rejectsZipSlipTraversalAndUnsafePaths() {
        val unsafe = listOf(
            "../evil.json",
            "layouts/../../etc/passwd",
            "/abs.json",
            "layouts\\win.json",
            "C:/win.json",
            "manifest.json\u0000.txt",
            "unknown_dir/data.json",
            "layouts/deep/nested/file.json",
            "layouts/image.png",
        )
        for (path in unsafe) {
            assertTrue("Expected error for $path", HbxPackageParser.validateEntryName(path) is HbxResult.Error)
        }
        assertFalse(HbxPackageParser.isSafeId("../bad"))
        assertFalse(HbxPackageParser.isSafeId("UPPERCASE"))
        assertTrue(HbxPackageParser.isSafeId("org.hydraboard.coder-1"))
    }

    @Test
    fun rejectsOversizedEntryAgainstZipBomb() {
        val zip = buildZip(
            listOf(
                "manifest.json" to validManifest,
                "layouts/huge.json" to "X".repeat(2048),
            )
        )
        val res = HbxPackageParser.parseZip(ByteArrayInputStream(zip), maxEntryBytes = 512)
        assertTrue(res is HbxResult.Error)
        assertTrue((res as HbxResult.Error).message.contains("size limit", ignoreCase = true))
    }

    @Test
    fun rejectsMalformedOrUnsupportedManifests() {
        val badCases = listOf(
            "{not valid json",
            """{"id":"bad/id","name":"X","version":"1","apiVersion":1,"capabilities":["layout"]}""",
            """{"id":"ok.ext","name":"X","version":"1","apiVersion":99,"capabilities":["layout"]}""",
            """{"id":"ok.ext","name":"X","version":"1","apiVersion":1,"capabilities":["shell_exec"]}""",
            """{"id":"ok.ext","name":"X","version":"1","apiVersion":1,"capabilities":[]}""",
        )
        for (raw in badCases) {
            val res = HbxPackageParser.parseManifestJson(raw)
            assertTrue("Expected error for $raw", res is HbxResult.Error)
        }
    }

    @Test
    fun rejectsArchiveMissingManifest() {
        val zip = buildZip(listOf("layouts/coder.json" to "{}"))
        val res = HbxPackageParser.parseZip(ByteArrayInputStream(zip))
        assertTrue(res is HbxResult.Error)
        assertTrue((res as HbxResult.Error).message.contains("manifest.json", ignoreCase = true))
    }
}
