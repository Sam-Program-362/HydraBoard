package com.hydraboard.ime.clipboard

/**
 * Transient, unpinned clipboard history item.
 * Strictly capped at [ClipboardPolicy.MAX_RECENT_ITEMS] (6) and auto-expired after
 * [ClipboardPolicy.RECENT_TTL_MS] (24 hours).
 */
data class RecentClip(
    val id: String,
    val text: String,
    val createdAtMs: Long,
    val byteSize: Int,
)

/**
 * Immutable pinned clipboard item.
 * Unlimited up to available device storage. Payloads larger than
 * [ClipboardPolicy.INLINE_PAYLOAD_THRESHOLD_BYTES] (256 KB) are stored as atomic
 * UTF-8 files under app-private storage (`clipboard_blobs/`) so listing and searching
 * remain instant without loading megabytes into RAM.
 *
 * Payload text is strictly immutable once pinned; only [title] and [folderId] may change.
 */
data class PinnedClip(
    val id: String,
    val title: String,
    val preview: String,
    val inlineText: String?,
    val blobFileName: String?,
    val byteSize: Int,
    val folderId: String?,
    val createdAtMs: Long,
) {
    val isFileBacked: Boolean get() = !blobFileName.isNullOrBlank()
}

/**
 * User-defined folder/collection for organising pinned clips.
 */
data class PinFolder(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val sortOrder: Int,
)

enum class ClipboardTab {
    RECENT,
    PINNED,
    ORGANISED,
}

sealed interface ClipboardStorageResult<out T> {
    data class Success<T>(val value: T) : ClipboardStorageResult<T>
    data class StorageFull(val message: String) : ClipboardStorageResult<Nothing>
    data class IoFailure(val message: String) : ClipboardStorageResult<Nothing>
    data class InvalidInput(val message: String) : ClipboardStorageResult<Nothing>
}

/**
 * In-keyboard text input mode used when typing a pin search query, editing a pin title,
 * or creating/renaming a folder without leaving the keyboard surface.
 */
sealed interface ClipboardInputMode {
    data object None : ClipboardInputMode
    data object SearchPins : ClipboardInputMode
    data class EditPinTitle(val pinId: String) : ClipboardInputMode
    data object CreateFolder : ClipboardInputMode
    data class RenameFolder(val folderId: String) : ClipboardInputMode
}

data class ClipboardSnapshot(
    val recent: List<RecentClip> = emptyList(),
    val pinned: List<PinnedClip> = emptyList(),
    val folders: List<PinFolder> = emptyList(),
)

object ClipboardPolicy {
    const val MAX_RECENT_ITEMS = 6
    const val RECENT_TTL_MS = 24L * 60L * 60L * 1000L
    const val INLINE_PAYLOAD_THRESHOLD_BYTES = 256 * 1024 // 256 KiB
    const val MAX_RECENT_CAPTURE_BYTES = 256 * 1024 // Keep Recent lightweight; huge clips pin directly
    const val MIN_FREE_STORAGE_HEADROOM_BYTES = 2L * 1024L * 1024L // 2 MiB safety headroom
    const val PREVIEW_MAX_CHARS = 240
    const val MAX_TITLE_CHARS = 64
    const val MAX_FOLDER_NAME_CHARS = 36
    const val QUICK_PASTE_CHIP_TTL_MS = 90_000L
}
