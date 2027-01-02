package com.hydraboard.ime.extensions

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream

/**
 * Pure-Kotlin, zero-dependency parser & security validator for `.hbx` extension archives.
 *
 * Security invariants:
 * - Zero executable code: strictly rejects `.dex`, `.so`, `.jar`, `.apk`, `.class`, `.sh`, `.bat`,
 *   `.exe`, `.js`, `.py`, `.kts` anywhere in the archive.
 * - Strict zip-slip defense: rejects `..`, `.`, leading `/` or `\`, backslashes, drive letters,
 *   null bytes, and non-declarative directories/extensions.
 * - Zip-bomb defense: bounded streaming read per entry, entry count cap, and total byte cap.
 */
object HbxPackageParser {
    const val SUPPORTED_API_VERSION = 1
    const val MAX_ENTRIES = 128
    const val MAX_ENTRY_BYTES = 4 * 1024 * 1024 // 4 MiB
    const val MAX_TOTAL_BYTES = 16 * 1024 * 1024 // 16 MiB
    const val MANIFEST_ENTRY = "manifest.json"

    private val ID_REGEX = Regex("^[a-z0-9][a-z0-9._-]{1,63}$")
    private val FORBIDDEN_EXTENSIONS = setOf(
        ".dex", ".so", ".jar", ".apk", ".class", ".sh", ".bat", ".cmd",
        ".exe", ".dll", ".dylib", ".js", ".mjs", ".cjs", ".py", ".kts", ".kt", ".java",
    )
    private val ALLOWED_ASSET_EXTENSIONS = setOf(".json", ".txt", ".tsv")
    private val ALLOWED_DIRS = setOf(
        "assets", "layouts", "dictionaries", "kaomoji", "themes", "prompts", "shift_modes",
    )

    fun isSafeId(id: String): Boolean = ID_REGEX.matches(id)

    fun validateEntryName(name: String): HbxResult<String> {
        if (name.isEmpty()) return HbxResult.Error("Extension rejected: empty archive entry name.")
        if (name.contains('\u0000')) return HbxResult.Error("Extension rejected: null byte in entry '$name'.")
        if (name.startsWith("/") || name.startsWith("\\")) {
            return HbxResult.Error("Extension rejected: absolute path entry '$name'.")
        }
        if (name.contains("\\")) {
            return HbxResult.Error("Extension rejected: backslash path traversal in '$name'.")
        }
        if (Regex("^[A-Za-z]:").containsMatchIn(name)) {
            return HbxResult.Error("Extension rejected: drive prefix in '$name'.")
        }
        val lower = name.lowercase()
        for (ext in FORBIDDEN_EXTENSIONS) {
            if (lower.endsWith(ext)) {
                return HbxResult.Error("Extension rejected: executable or code file '$name' is forbidden (zero-DEX policy).")
            }
        }
        val segments = name.split('/')
        if (segments.any { it == ".." || it == "." || it.isEmpty() }) {
            return HbxResult.Error("Extension rejected: unsafe path traversal in '$name'.")
        }
        if (name == MANIFEST_ENTRY) return HbxResult.Success(name)
        if (segments.size > 2) {
            return HbxResult.Error("Extension rejected: nested path too deep in '$name'.")
        }
        if (segments.size == 2 && segments[0] !in ALLOWED_DIRS) {
            return HbxResult.Error("Extension rejected: unrecognized directory '${segments[0]}' in '$name'.")
        }
        if (ALLOWED_ASSET_EXTENSIONS.none { lower.endsWith(it) }) {
            return HbxResult.Error("Extension rejected: unsupported file type '$name' (only JSON/TXT/TSV allowed).")
        }
        return HbxResult.Success(name)
    }

    fun parseZip(
        input: InputStream,
        maxEntries: Int = MAX_ENTRIES,
        maxEntryBytes: Int = MAX_ENTRY_BYTES,
        maxTotalBytes: Int = MAX_TOTAL_BYTES,
    ): HbxResult<HbxPackage> {
        val assets = LinkedHashMap<String, String>()
        var totalBytes = 0L

        try {
            ZipInputStream(input).use { zis ->
                var count = 0
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (entry.isDirectory) {
                        zis.closeEntry()
                        continue
                    }
                    count++
                    if (count > maxEntries) {
                        return HbxResult.Error("Extension rejected: exceeds max entry count ($maxEntries).")
                    }
                    when (val check = validateEntryName(entry.name)) {
                        is HbxResult.Error -> return check
                        is HbxResult.Success -> Unit
                    }
                    val bytes = readBounded(zis, maxEntryBytes)
                        ?: return HbxResult.Error("Extension rejected: entry '${entry.name}' exceeds size limit.")
                    totalBytes += bytes.size
                    if (totalBytes > maxTotalBytes) {
                        return HbxResult.Error("Extension rejected: archive exceeds max uncompressed size.")
                    }
                    assets[entry.name] = String(bytes, StandardCharsets.UTF_8)
                    zis.closeEntry()
                }
            }
        } catch (err: Exception) {
            return HbxResult.Error("Extension archive is unreadable or corrupted: ${err.message ?: "invalid ZIP"}")
        }

        val manifestRaw = assets.remove(MANIFEST_ENTRY)
            ?: return HbxResult.Error("Extension rejected: missing manifest.json.")

        val manifest = when (val parsed = parseManifestJson(manifestRaw)) {
            is HbxResult.Error -> return parsed
            is HbxResult.Success -> parsed.value
        }

        return HbxResult.Success(
            HbxPackage(
                manifest = manifest,
                assets = assets,
                totalUncompressedBytes = totalBytes,
            )
        )
    }

    fun parseManifestJson(raw: String): HbxResult<HbxManifest> {
        val obj = try {
            SimpleJsonParser(raw).parseObject()
        } catch (err: Exception) {
            return HbxResult.Error("Malformed manifest.json: ${err.message ?: "invalid JSON"}")
        }

        val id = (obj["id"] as? String)?.trim().orEmpty()
        if (!isSafeId(id)) {
            return HbxResult.Error("Invalid manifest id '$id' (use lowercase letters, digits, '.', '_', '-').")
        }
        val name = (obj["name"] as? String)?.trim().orEmpty().take(64)
        if (name.isEmpty()) {
            return HbxResult.Error("Malformed manifest.json: missing 'name'.")
        }
        val version = (obj["version"] as? String)?.trim().orEmpty().take(32)
        if (version.isEmpty()) {
            return HbxResult.Error("Malformed manifest.json: missing 'version'.")
        }
        val author = (obj["author"] as? String)?.trim().orEmpty().take(64).ifBlank { "Community" }
        val description = (obj["description"] as? String)?.trim().orEmpty().take(240)

        val apiVersion = when (val v = obj["apiVersion"]) {
            is Number -> v.toInt()
            else -> return HbxResult.Error("Malformed manifest.json: missing numeric 'apiVersion'.")
        }
        if (apiVersion != SUPPORTED_API_VERSION) {
            return HbxResult.Error("Unsupported extension apiVersion $apiVersion (expected $SUPPORTED_API_VERSION).")
        }

        val rawCaps = obj["capabilities"] as? List<*>
            ?: return HbxResult.Error("Malformed manifest.json: 'capabilities' must be an array.")
        val caps = LinkedHashSet<HbxCapability>()
        for (item in rawCaps) {
            val key = item as? String
                ?: return HbxResult.Error("Malformed manifest.json: capability entries must be strings.")
            val cap = HbxCapability.fromKey(key)
                ?: return HbxResult.Error("Unknown extension capability '$key'.")
            caps.add(cap)
        }
        if (caps.isEmpty()) {
            return HbxResult.Error("Malformed manifest.json: declare at least one capability.")
        }

        return HbxResult.Success(
            HbxManifest(
                id = id,
                name = name,
                version = version,
                author = author,
                description = description,
                apiVersion = apiVersion,
                capabilities = caps,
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

    /**
     * Minimal, strict RFC-8259 subset JSON parser (objects, arrays, strings, numbers, booleans, null).
     * Zero external or Android framework dependencies so JVM unit tests run natively.
     */
    private class SimpleJsonParser(private val src: String) {
        private var pos = 0

        fun parseObject(): Map<String, Any?> {
            skipWs()
            expect('{')
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWs()
                val key = parseString()
                skipWs()
                expect(':')
                skipWs()
                map[key] = parseValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return map
                    }
                    else -> error("Expected ',' or '}' at index $pos")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val list = ArrayList<Any?>()
            skipWs()
            if (peek() == ']') {
                pos++
                return list
            }
            while (true) {
                skipWs()
                list.add(parseValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at index $pos")
                }
            }
        }

        private fun parseValue(): Any? = when (val c = peek()) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> { expectLiteral("true"); true }
            'f' -> { expectLiteral("false"); false }
            'n' -> { expectLiteral("null"); null }
            '-', in '0'..'9' -> parseNumber()
            else -> error("Unexpected character '$c' at index $pos")
        }

        private fun parseString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < src.length) {
                val c = src[pos++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (pos >= src.length) error("Unterminated escape")
                        when (val esc = src[pos++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (pos + 4 > src.length) error("Invalid unicode escape")
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                            else -> error("Invalid escape '\\$esc'")
                        }
                    }
                    else -> sb.append(c)
                }
            }
            error("Unterminated string")
        }

        private fun parseNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
            var isFloat = false
            if (pos < src.length && src[pos] == '.') {
                isFloat = true
                pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            if (pos < src.length && (src[pos] == 'e' || src[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < src.length && (src[pos] == '+' || src[pos] == '-')) pos++
                while (pos < src.length && src[pos] in '0'..'9') pos++
            }
            val token = src.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun expectLiteral(lit: String) {
            if (!src.startsWith(lit, pos)) error("Expected '$lit' at index $pos")
            pos += lit.length
        }

        private fun expect(ch: Char) {
            if (pos >= src.length || src[pos] != ch) error("Expected '$ch' at index $pos")
            pos++
        }

        private fun peek(): Char {
            if (pos >= src.length) error("Unexpected end of JSON")
            return src[pos]
        }

        private fun skipWs() {
            while (pos < src.length && src[pos] in " \t\r\n") pos++
        }
    }
}
