package com.hydraboard.ime.backup

import com.hydraboard.ime.clipboard.PinFolder
import com.hydraboard.ime.clipboard.PinnedClip
import com.hydraboard.ime.data.CustomDictionaryEntry
import com.hydraboard.ime.model.HydraThemeMode
import com.hydraboard.ime.model.KeyboardGeometryConfig
import com.hydraboard.ime.model.OneHandedMode
import com.hydraboard.ime.toolbar.ToolbarActionRegistry
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure-Kotlin local SAF JSON/ZIP Backup & Restore codec (`hydraboard-backup-v1`).
 *
 * Security & privacy invariants:
 * - Zero Android/external dependencies (100% JVM unit-testable, no `org.json` mocking).
 * - Strictly excludes sensitive/transient data: `recentEmojis`, `recentKaomojis`,
 *   24h `recent` clipboard items, and any future Keystore/AI secrets.
 * - Strict zip-slip protection: rejects `..` traversal segments, leading `/` or `\`,
 *   Windows drive prefixes, null bytes, and unexpected top-level paths.
 * - Zip-bomb protection: enforces bounded reads per entry, entry count cap, and total byte cap.
 */
data class BackupPinnedClip(
    val id: String,
    val title: String,
    val preview: String,
    val text: String,
    val isFileBacked: Boolean,
    val folderId: String?,
    val createdAtMs: Long,
) {
    fun toPinnedClip(blobFileName: String?): PinnedClip {
        val bytes = text.toByteArray(StandardCharsets.UTF_8).size
        return PinnedClip(
            id = id,
            title = title,
            preview = preview,
            inlineText = if (isFileBacked) null else text,
            blobFileName = if (isFileBacked) blobFileName else null,
            byteSize = bytes,
            folderId = folderId,
            createdAtMs = createdAtMs,
        )
    }
}

data class HydraBackupPayload(
    val schemaVersion: Int = HydraBackupCodec.SCHEMA_VERSION,
    val createdAtMs: Long,
    val settings: KeyboardGeometryConfig,
    val dictionary: List<CustomDictionaryEntry>,
    val folders: List<PinFolder>,
    val pinnedClips: List<BackupPinnedClip>,
)

sealed interface BackupResult<out T> {
    data class Success<T>(val value: T) : BackupResult<T>
    data class Error(val message: String) : BackupResult<Nothing>
}

object HydraBackupCodec {
    const val SCHEMA_VERSION = 1
    const val FORMAT_ID = "hydraboard-backup-v1"
    const val MAX_ENTRIES = 512
    const val MAX_ENTRY_BYTES = 16 * 1024 * 1024 // 16 MiB
    const val MAX_TOTAL_BYTES = 64 * 1024 * 1024 // 64 MiB

    private const val ENTRY_MANIFEST = "manifest.tsv"
    private const val ENTRY_SETTINGS = "settings.tsv"
    private const val ENTRY_DICTIONARY = "dictionary.tsv"
    private const val ENTRY_FOLDERS = "folders.tsv"
    private const val ENTRY_PINNED = "pinned.tsv"
    private const val BLOBS_PREFIX = "blobs/"

    /**
     * Validates a ZIP entry path against zip-slip traversal and unexpected characters.
     */
    fun isSafeEntryName(name: String): Boolean {
        if (name.isEmpty()) return false
        if (name.contains('\u0000')) return false
        if (name.startsWith("/") || name.startsWith("\\")) return false
        if (name.contains("\\")) return false
        if (Regex("^[A-Za-z]:").containsMatchIn(name)) return false
        val segments = name.split('/')
        if (segments.any { it == ".." || it == "." || it.isEmpty() && !name.endsWith("/") }) return false
        val allowedRoot = setOf(ENTRY_MANIFEST, ENTRY_SETTINGS, ENTRY_DICTIONARY, ENTRY_FOLDERS, ENTRY_PINNED)
        return name in allowedRoot || (name.startsWith(BLOBS_PREFIX) && segments.size == 2 && segments[1].isNotBlank())
    }

    /**
     * Exports [payload] as a safe, self-contained `.zip` archive into [output].
     * Sensitive/transient data (`recentEmojis`, `recentKaomojis`, recent clips) are stripped.
     */
    fun exportZip(payload: HydraBackupPayload, output: OutputStream): BackupResult<Int> {
        return runCatching {
            val cleanSettings = payload.settings.sanitized().copy(
                recentEmojis = emptyList(),
                recentKaomojis = emptyList(),
            )
            var entriesWritten = 0
            ZipOutputStream(output).use { zos ->
                fun writeTextEntry(name: String, content: String) {
                    zos.putNextEntry(ZipEntry(name))
                    zos.write(content.toByteArray(StandardCharsets.UTF_8))
                    zos.closeEntry()
                    entriesWritten++
                }

                writeTextEntry(
                    ENTRY_MANIFEST,
                    listOf(
                        "format\t$FORMAT_ID",
                        "schemaVersion\t$SCHEMA_VERSION",
                        "createdAtMs\t${payload.createdAtMs}",
                        "pinnedCount\t${payload.pinnedClips.size}",
                        "folderCount\t${payload.folders.size}",
                        "dictionaryCount\t${payload.dictionary.size}",
                    ).joinToString("\n"),
                )

                writeTextEntry(ENTRY_SETTINGS, encodeSettings(cleanSettings))
                writeTextEntry(ENTRY_DICTIONARY, encodeDictionary(payload.dictionary))
                writeTextEntry(ENTRY_FOLDERS, encodeFolders(payload.folders))

                val pinnedLines = ArrayList<String>(payload.pinnedClips.size)
                for (clip in payload.pinnedClips) {
                    val safeId = sanitizeFileId(clip.id)
                    val blobName = if (clip.isFileBacked) "$BLOBS_PREFIX$safeId.txt" else ""
                    if (clip.isFileBacked) {
                        writeTextEntry(blobName, clip.text)
                    }
                    pinnedLines.add(
                        listOf(
                            esc(clip.id),
                            esc(clip.title),
                            esc(clip.preview),
                            if (clip.isFileBacked) "1" else "0",
                            esc(blobName),
                            if (clip.isFileBacked) "" else esc(clip.text),
                            esc(clip.folderId.orEmpty()),
                            clip.createdAtMs.toString(),
                        ).joinToString("\t")
                    )
                }
                writeTextEntry(ENTRY_PINNED, pinnedLines.joinToString("\n"))
            }
            BackupResult.Success(entriesWritten)
        }.getOrElse { err ->
            BackupResult.Error("Backup export failed: ${err.message ?: "I/O error"}")
        }
    }

    /**
     * Parses and validates a `.zip` archive from [input] with strict zip-slip & zip-bomb defenses.
     */
    fun importZip(
        input: InputStream,
        maxEntries: Int = MAX_ENTRIES,
        maxEntryBytes: Int = MAX_ENTRY_BYTES,
        maxTotalBytes: Int = MAX_TOTAL_BYTES,
    ): BackupResult<HydraBackupPayload> {
        val entries = LinkedHashMap<String, String>()
        var totalBytes = 0L

        try {
            ZipInputStream(input).use { zis ->
                var count = 0
                while (true) {
                    val entry = zis.nextEntry ?: break
                    count++
                    if (count > maxEntries) {
                        return BackupResult.Error("Backup rejected: exceeds max entry count ($maxEntries).")
                    }
                    val name = entry.name
                    if (!isSafeEntryName(name)) {
                        return BackupResult.Error("Backup rejected: unsafe archive entry '$name'.")
                    }
                    if (!entry.isDirectory) {
                        val contentBytes = readBounded(zis, maxEntryBytes)
                            ?: return BackupResult.Error("Backup rejected: entry '$name' exceeds size limit.")
                        totalBytes += contentBytes.size
                        if (totalBytes > maxTotalBytes) {
                            return BackupResult.Error("Backup rejected: total uncompressed size exceeds limit.")
                        }
                        entries[name] = String(contentBytes, StandardCharsets.UTF_8)
                    }
                    zis.closeEntry()
                }
            }
        } catch (err: Exception) {
            return BackupResult.Error("Backup archive is unreadable or corrupted: ${err.message ?: "invalid ZIP"}")
        }

        val manifestRaw = entries[ENTRY_MANIFEST]
            ?: return BackupResult.Error("Backup rejected: missing manifest.")
        val manifest = parseKeyValues(manifestRaw)
        if (manifest["format"] != FORMAT_ID) {
            return BackupResult.Error("Backup rejected: unsupported format '${manifest["format"].orEmpty()}'.")
        }
        val schema = manifest["schemaVersion"]?.toIntOrNull()
            ?: return BackupResult.Error("Backup rejected: missing schema version.")
        if (schema != SCHEMA_VERSION) {
            return BackupResult.Error("Backup rejected: unsupported schema version $schema.")
        }

        val settingsRaw = entries[ENTRY_SETTINGS]
            ?: return BackupResult.Error("Backup rejected: missing settings payload.")
        val settings = decodeSettings(settingsRaw).sanitized().copy(
            recentEmojis = emptyList(),
            recentKaomojis = emptyList(),
        )
        val dictionary = decodeDictionary(entries[ENTRY_DICTIONARY].orEmpty())
        val folders = decodeFolders(entries[ENTRY_FOLDERS].orEmpty())
        val pinned = decodePinned(entries[ENTRY_PINNED].orEmpty(), entries)
            ?: return BackupResult.Error("Backup rejected: missing referenced blob payload.")

        val createdAtMs = manifest["createdAtMs"]?.toLongOrNull() ?: 0L
        return BackupResult.Success(
            HydraBackupPayload(
                schemaVersion = schema,
                createdAtMs = createdAtMs,
                settings = settings,
                dictionary = dictionary,
                folders = folders,
                pinnedClips = pinned,
            )
        )
    }

    private fun readBounded(stream: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun sanitizeFileId(id: String): String =
        id.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "pin" }.take(64)

    private fun esc(s: String): String =
        s.replace("\\", "\\\\")
            .replace("\t", "\\t")
            .replace("\n", "\\n")
            .replace("\r", "\\r")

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

    private fun parseKeyValues(raw: String): Map<String, String> {
        val map = LinkedHashMap<String, String>()
        for (line in raw.lineSequence()) {
            val idx = line.indexOf('\t')
            if (idx > 0) {
                map[unesc(line.substring(0, idx))] = unesc(line.substring(idx + 1))
            }
        }
        return map
    }

    private fun encodeSettings(c: KeyboardGeometryConfig): String = listOf(
        "keyRowHeightDp\t${c.keyRowHeightDp}",
        "horizontalKeyGapDp\t${c.horizontalKeyGapDp}",
        "verticalKeyGapDp\t${c.verticalKeyGapDp}",
        "bottomPaddingDp\t${c.bottomPaddingDp}",
        "keyCornerRadiusDp\t${c.keyCornerRadiusDp}",
        "longPressDelayMs\t${c.longPressDelayMs}",
        "showNumberRow\t${c.showNumberRow}",
        "showKeyBorders\t${c.showKeyBorders}",
        "showLongPressHints\t${c.showLongPressHints}",
        "showKeyPopup\t${c.showKeyPopup}",
        "hapticEnabled\t${c.hapticEnabled}",
        "themeMode\t${c.themeMode.name}",
        "autocorrectEnabled\t${c.autocorrectEnabled}",
        "autoCapitalizeEnabled\t${c.autoCapitalizeEnabled}",
        "doubleSpacePeriodEnabled\t${c.doubleSpacePeriodEnabled}",
        "suggestionSlotCount\t${c.suggestionSlotCount}",
        "emojiSuggestionEnabled\t${c.emojiSuggestionEnabled}",
        "learnTypedWordsEnabled\t${c.learnTypedWordsEnabled}",
        "clipboardCaptureEnabled\t${c.clipboardCaptureEnabled}",
        "toolbarActionOrder\t${ToolbarActionRegistry.encodeOrder(c.toolbarActionOrder)}",
        "oneHandedMode\t${c.oneHandedMode.name}",
        "oneHandedWidthFraction\t${c.oneHandedWidthFraction}",
    ).joinToString("\n")

    private fun decodeSettings(raw: String): KeyboardGeometryConfig {
        val m = parseKeyValues(raw)
        val theme = HydraThemeMode.entries.firstOrNull { it.name == m["themeMode"] }
            ?: HydraThemeMode.SOFT_DARK
        val oneHanded = OneHandedMode.entries.firstOrNull { it.name == m["oneHandedMode"] }
            ?: OneHandedMode.OFF
        return KeyboardGeometryConfig(
            keyRowHeightDp = m["keyRowHeightDp"]?.toFloatOrNull() ?: KeyboardGeometryConfig.DEFAULT_ROW_HEIGHT_DP,
            horizontalKeyGapDp = m["horizontalKeyGapDp"]?.toFloatOrNull() ?: KeyboardGeometryConfig.DEFAULT_H_GAP_DP,
            verticalKeyGapDp = m["verticalKeyGapDp"]?.toFloatOrNull() ?: KeyboardGeometryConfig.DEFAULT_V_GAP_DP,
            bottomPaddingDp = m["bottomPaddingDp"]?.toFloatOrNull() ?: KeyboardGeometryConfig.DEFAULT_BOTTOM_PADDING_DP,
            keyCornerRadiusDp = m["keyCornerRadiusDp"]?.toFloatOrNull() ?: KeyboardGeometryConfig.DEFAULT_CORNER_RADIUS_DP,
            longPressDelayMs = m["longPressDelayMs"]?.toLongOrNull() ?: KeyboardGeometryConfig.DEFAULT_LONG_PRESS_MS,
            showNumberRow = m["showNumberRow"]?.toBooleanStrictOrNull() ?: false,
            showKeyBorders = m["showKeyBorders"]?.toBooleanStrictOrNull() ?: true,
            showLongPressHints = m["showLongPressHints"]?.toBooleanStrictOrNull() ?: true,
            showKeyPopup = m["showKeyPopup"]?.toBooleanStrictOrNull() ?: true,
            hapticEnabled = m["hapticEnabled"]?.toBooleanStrictOrNull() ?: true,
            themeMode = theme,
            autocorrectEnabled = m["autocorrectEnabled"]?.toBooleanStrictOrNull() ?: true,
            autoCapitalizeEnabled = m["autoCapitalizeEnabled"]?.toBooleanStrictOrNull() ?: true,
            doubleSpacePeriodEnabled = m["doubleSpacePeriodEnabled"]?.toBooleanStrictOrNull() ?: true,
            suggestionSlotCount = m["suggestionSlotCount"]?.toIntOrNull() ?: KeyboardGeometryConfig.DEFAULT_SUGGESTION_SLOTS,
            emojiSuggestionEnabled = m["emojiSuggestionEnabled"]?.toBooleanStrictOrNull() ?: true,
            learnTypedWordsEnabled = m["learnTypedWordsEnabled"]?.toBooleanStrictOrNull() ?: true,
            clipboardCaptureEnabled = m["clipboardCaptureEnabled"]?.toBooleanStrictOrNull() ?: true,
            toolbarActionOrder = ToolbarActionRegistry.decodeOrder(m["toolbarActionOrder"]),
            oneHandedMode = oneHanded,
            oneHandedWidthFraction = m["oneHandedWidthFraction"]?.toFloatOrNull()
                ?: KeyboardGeometryConfig.DEFAULT_ONE_HANDED_WIDTH_FRACTION,
        )
    }

    private fun encodeDictionary(entries: List<CustomDictionaryEntry>): String =
        entries.joinToString("\n") { "${esc(it.id)}\t${esc(it.word)}\t${esc(it.shortcut)}" }

    private fun decodeDictionary(raw: String): List<CustomDictionaryEntry> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 2) return@mapNotNull null
            val id = unesc(p[0])
            val word = unesc(p[1])
            val shortcut = if (p.size >= 3) unesc(p[2]) else ""
            if (id.isBlank() || word.isBlank()) null else CustomDictionaryEntry(id, word, shortcut)
        }.toList()
    }

    private fun encodeFolders(folders: List<PinFolder>): String =
        folders.joinToString("\n") { "${esc(it.id)}\t${esc(it.name)}\t${it.createdAtMs}\t${it.sortOrder}" }

    private fun decodeFolders(raw: String): List<PinFolder> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split('\t')
            if (p.size < 4) return@mapNotNull null
            val id = unesc(p[0])
            val name = unesc(p[1])
            val created = p[2].toLongOrNull() ?: 0L
            val sort = p[3].toIntOrNull() ?: 0
            if (id.isBlank() || name.isBlank()) null else PinFolder(id, name, created, sort)
        }.toList()
    }

    private fun decodePinned(raw: String, entries: Map<String, String>): List<BackupPinnedClip>? {
        if (raw.isBlank()) return emptyList()
        val list = ArrayList<BackupPinnedClip>()
        for (line in raw.lineSequence()) {
            if (line.isBlank()) continue
            val p = line.split('\t')
            if (p.size < 8) continue
            val id = unesc(p[0])
            val title = unesc(p[1])
            val preview = unesc(p[2])
            val isFileBacked = p[3] == "1"
            val blobName = unesc(p[4])
            val inlineText = unesc(p[5])
            val folderId = unesc(p[6]).ifBlank { null }
            val createdAtMs = p[7].toLongOrNull() ?: 0L
            val text = if (isFileBacked) {
                entries[blobName] ?: return null
            } else {
                inlineText
            }
            list.add(
                BackupPinnedClip(
                    id = id,
                    title = title,
                    preview = preview,
                    text = text,
                    isFileBacked = isFileBacked,
                    folderId = folderId,
                    createdAtMs = createdAtMs,
                )
            )
        }
        return list
    }
}
