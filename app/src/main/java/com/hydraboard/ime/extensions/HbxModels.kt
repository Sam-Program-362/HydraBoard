package com.hydraboard.ime.extensions

/**
 * Declarative capabilities an `.hbx` extension package may provide.
 * Strictly zero DEX, native code, or script execution is permitted.
 */
enum class HbxCapability(val key: String, val label: String) {
    LAYOUT("layout", "Layout"),
    DICTIONARY("dictionary", "Dictionary"),
    KAOMOJI("kaomoji", "Kaomoji"),
    THEME("theme", "Theme"),
    AI_PROMPTS("ai_prompts", "AI Prompts"),
    SHIFT_MODE("shift_mode", "Shift Mode");

    companion object {
        fun fromKey(raw: String): HbxCapability? =
            entries.firstOrNull { it.key.equals(raw.trim(), ignoreCase = true) }
    }
}

data class HbxManifest(
    val id: String,
    val name: String,
    val version: String,
    val author: String,
    val description: String,
    val apiVersion: Int,
    val capabilities: Set<HbxCapability>,
)

data class HbxPackage(
    val manifest: HbxManifest,
    val assets: Map<String, String>,
    val totalUncompressedBytes: Long,
)

data class HbxExtensionRecord(
    val manifest: HbxManifest,
    val enabled: Boolean,
    val installedAtMs: Long,
    val totalBytes: Long,
    val assetCount: Int,
)

sealed interface HbxResult<out T> {
    data class Success<T>(val value: T) : HbxResult<T>
    data class Error(val message: String) : HbxResult<Nothing>
}
