package com.hydraboard.ime.extensions

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.nio.charset.StandardCharsets

/**
 * Sandboxed local storage repository for installed declarative `.hbx` extensions.
 * Stores strictly validated JSON/TXT/TSV assets under `filesDir/hbx_extensions/<id>/`
 * with atomic registry updates and graceful rollback on I/O errors.
 */
class HbxExtensionRepository(
    context: Context,
    private val rootDir: File = File(context.filesDir, EXTENSIONS_DIR_NAME),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val registryFile = File(rootDir, REGISTRY_FILE_NAME)
    private val _extensions = MutableStateFlow<List<HbxExtensionRecord>>(emptyList())
    val extensionsFlow: StateFlow<List<HbxExtensionRecord>> = _extensions.asStateFlow()

    suspend fun refresh(): List<HbxExtensionRecord> = withContext(Dispatchers.IO) {
        val loaded = readRegistryLocked()
        _extensions.value = loaded
        loaded
    }

    suspend fun installFromZip(input: InputStream): HbxResult<HbxExtensionRecord> = withContext(Dispatchers.IO) {
        val parsed = when (val res = HbxPackageParser.parseZip(input)) {
            is HbxResult.Error -> return@withContext res
            is HbxResult.Success -> res.value
        }

        val id = parsed.manifest.id
        if (!rootDir.exists()) rootDir.mkdirs()

        val stagingDir = File(rootDir, ".staging_$id")
        val targetDir = File(rootDir, id)
        try {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()

            // Write validated manifest metadata
            File(stagingDir, HbxPackageParser.MANIFEST_ENTRY).writeText(
                encodeManifestLine(parsed.manifest),
                StandardCharsets.UTF_8,
            )

            // Write only validated declarative assets, verifying canonical path stays inside stagingDir
            val canonicalStaging = stagingDir.canonicalFile
            for ((name, content) in parsed.assets) {
                val dest = File(stagingDir, name).canonicalFile
                if (!dest.path.startsWith(canonicalStaging.path + File.separator)) {
                    stagingDir.deleteRecursively()
                    return@withContext HbxResult.Error("Extension rejected: canonical path escape on '$name'.")
                }
                dest.parentFile?.mkdirs()
                dest.writeText(content, StandardCharsets.UTF_8)
            }

            if (targetDir.exists()) targetDir.deleteRecursively()
            if (!stagingDir.renameTo(targetDir)) {
                stagingDir.copyRecursively(targetDir, overwrite = true)
                stagingDir.deleteRecursively()
            }

            val record = HbxExtensionRecord(
                manifest = parsed.manifest,
                enabled = true,
                installedAtMs = clock(),
                totalBytes = parsed.totalUncompressedBytes,
                assetCount = parsed.assets.size,
            )

            val current = readRegistryLocked().filterNot { it.manifest.id == id }.toMutableList()
            current.add(0, record)
            writeRegistryLocked(current)
            _extensions.value = current
            HbxResult.Success(record)
        } catch (err: Exception) {
            stagingDir.deleteRecursively()
            HbxResult.Error("Failed to install extension: ${err.message ?: "I/O error"}")
        }
    }

    suspend fun setEnabled(id: String, enabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        val current = readRegistryLocked()
        var changed = false
        val updated = current.map { rec ->
            if (rec.manifest.id == id && rec.enabled != enabled) {
                changed = true
                rec.copy(enabled = enabled)
            } else {
                rec
            }
        }
        if (changed) {
            writeRegistryLocked(updated)
            _extensions.value = updated
        }
        changed
    }

    suspend fun uninstall(id: String): Boolean = withContext(Dispatchers.IO) {
        if (!HbxPackageParser.isSafeId(id)) return@withContext false
        val targetDir = File(rootDir, id)
        if (targetDir.exists()) {
            targetDir.deleteRecursively()
        }
        val current = readRegistryLocked()
        val updated = current.filterNot { it.manifest.id == id }
        val removed = updated.size != current.size
        if (removed) {
            writeRegistryLocked(updated)
            _extensions.value = updated
        }
        removed
    }

    private fun readRegistryLocked(): List<HbxExtensionRecord> {
        if (!registryFile.exists()) return emptyList()
        return runCatching {
            registryFile.readLines(StandardCharsets.UTF_8).mapNotNull { line ->
                if (line.isBlank()) return@mapNotNull null
                val p = line.split('\t')
                if (p.size < 10) return@mapNotNull null
                val id = unesc(p[0])
                if (!HbxPackageParser.isSafeId(id)) return@mapNotNull null
                val caps = p[6].split(',')
                    .mapNotNull { HbxCapability.fromKey(it) }
                    .toSet()
                HbxExtensionRecord(
                    manifest = HbxManifest(
                        id = id,
                        name = unesc(p[1]),
                        version = unesc(p[2]),
                        author = unesc(p[3]),
                        description = unesc(p[4]),
                        apiVersion = p[5].toIntOrNull() ?: HbxPackageParser.SUPPORTED_API_VERSION,
                        capabilities = caps,
                    ),
                    enabled = p[7] == "1",
                    installedAtMs = p[8].toLongOrNull() ?: 0L,
                    totalBytes = p[9].toLongOrNull() ?: 0L,
                    assetCount = if (p.size >= 11) p[10].toIntOrNull() ?: 0 else 0,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun writeRegistryLocked(records: List<HbxExtensionRecord>) {
        if (!rootDir.exists()) rootDir.mkdirs()
        val tmp = File(rootDir, "$REGISTRY_FILE_NAME.tmp")
        val content = records.joinToString("\n") { r ->
            val m = r.manifest
            listOf(
                esc(m.id),
                esc(m.name),
                esc(m.version),
                esc(m.author),
                esc(m.description),
                m.apiVersion.toString(),
                m.capabilities.joinToString(",") { it.key },
                if (r.enabled) "1" else "0",
                r.installedAtMs.toString(),
                r.totalBytes.toString(),
                r.assetCount.toString(),
            ).joinToString("\t")
        }
        tmp.writeText(content, StandardCharsets.UTF_8)
        if (!tmp.renameTo(registryFile)) {
            tmp.copyTo(registryFile, overwrite = true)
            tmp.delete()
        }
    }

    private fun encodeManifestLine(m: HbxManifest): String =
        "${esc(m.id)}\t${esc(m.name)}\t${esc(m.version)}\t${esc(m.author)}\t${m.apiVersion}"

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "\\r")

    private fun unesc(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    't' -> sb.append('\t')
                    'n' -> sb.append('\n')
                    'r' -> sb.append('\r')
                    '\\' -> sb.append('\\')
                    else -> sb.append(s[i + 1])
                }
                i += 2
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    companion object {
        const val EXTENSIONS_DIR_NAME = "hbx_extensions"
        private const val REGISTRY_FILE_NAME = "hbx_registry.tsv"
    }
}
