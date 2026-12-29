package com.hydraboard.ime.clipboard

import android.content.ClipDescription
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteFullException
import android.os.Build
import android.os.StatFs
import com.hydraboard.ime.backup.BackupPinnedClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.UUID

/**
 * Split Recent vs. Pinned Clipboard Repository.
 *
 * Enforced invariants:
 * - Recent clips are strictly unpinned, capped at [ClipboardPolicy.MAX_RECENT_ITEMS] (6),
 *   and expire automatically after [ClipboardPolicy.RECENT_TTL_MS] (24h).
 * - Sensitive clips (`EXTRA_IS_SENSITIVE`) are never captured.
 * - Pinned clips have immutable payloads, unlimited count up to device storage,
 *   atomic file-backed storage for payloads >256 KB, explicit storage-failure reporting,
 *   optional user titles, full-text/title/folder search, and Organised pin folders.
 */
class ClipboardRepository(
    context: Context,
    private val blobDir: File = File(context.filesDir, BLOB_DIR_NAME),
    dbName: String = ClipboardDatabaseHelper.DEFAULT_DB_NAME,
    private val clock: () -> Long = System::currentTimeMillis,
    private val availableBytesProvider: () -> Long = {
        try {
            val target = if (blobDir.exists()) blobDir else context.filesDir
            StatFs(target.path).availableBytes
        } catch (_: Throwable) {
            Long.MAX_VALUE
        }
    },
) {
    private val dbHelper = ClipboardDatabaseHelper(context.applicationContext, dbName)
    private val lock = Any()
    private val inFlightRecentPins = HashSet<String>()
    private var startupCleanupDone = false
    private val _snapshot = MutableStateFlow(ClipboardSnapshot())
    val snapshot: StateFlow<ClipboardSnapshot> = _snapshot.asStateFlow()

    suspend fun refresh(): ClipboardSnapshot = withContext(Dispatchers.IO) {
        val snap = synchronized(lock) {
            val db = dbHelper.writableDatabase
            purgeExpiredRecentLocked(db, clock())
            readSnapshotLocked(db).also { _snapshot.value = it }
        }
        if (!startupCleanupDone) {
            startupCleanupDone = true
            reconcileOrphanedBlobFiles(snap.pinned)
        }
        snap
    }

    /**
     * Captures a new unpinned Recent clip from system clipboard.
     * Skips blank text, sensitive clips, and oversized (>256 KB) transient items
     * (large payloads can still be pinned directly via [pinText]).
     */
    suspend fun captureRecent(
        rawText: String,
        isSensitive: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        if (isSensitive || rawText.isBlank()) return@withContext false
        if (rawText.length > ClipboardPolicy.MAX_RECENT_CAPTURE_BYTES) return@withContext false
        val bytes = try {
            rawText.toByteArray(Charsets.UTF_8)
        } catch (_: OutOfMemoryError) {
            return@withContext false
        }
        if (bytes.size > ClipboardPolicy.MAX_RECENT_CAPTURE_BYTES) return@withContext false

        synchronized(lock) {
            val db = dbHelper.writableDatabase
            val now = clock()
            db.beginTransaction()
            try {
                purgeExpiredRecentLocked(db, now)

                // Deduplicate identical recent clip by refreshing its timestamp at the top
                db.delete(ClipboardDatabaseHelper.TABLE_RECENT, "text = ?", arrayOf(rawText))

                val cv = ContentValues().apply {
                    put("id", UUID.randomUUID().toString())
                    put("text", rawText)
                    put("created_at", now)
                    put("byte_size", bytes.size)
                }
                db.insertOrThrow(ClipboardDatabaseHelper.TABLE_RECENT, null, cv)

                // Enforce strict max 6 unpinned FIFO cap
                enforceRecentLimitLocked(db)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            _snapshot.value = readSnapshotLocked(db)
        }
        true
    }

    suspend fun deleteRecent(id: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val db = dbHelper.writableDatabase
            db.delete(ClipboardDatabaseHelper.TABLE_RECENT, "id = ?", arrayOf(id))
            _snapshot.value = readSnapshotLocked(db)
        }
    }

    suspend fun clearAllRecent() = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val db = dbHelper.writableDatabase
            db.delete(ClipboardDatabaseHelper.TABLE_RECENT, null, null)
            _snapshot.value = readSnapshotLocked(db)
        }
    }

    /**
     * Promotes a Recent clip into an immutable Pinned clip and removes it from Recent
     * so Recent remains strictly unpinned.
     */
    suspend fun pinFromRecent(
        recentId: String,
        title: String = "",
        folderId: String? = null,
    ): ClipboardStorageResult<PinnedClip> = withContext(Dispatchers.IO) {
        val text = synchronized(lock) {
            if (!inFlightRecentPins.add(recentId)) return@withContext ClipboardStorageResult.InvalidInput("Already pinning this clip.")
            val db = dbHelper.readableDatabase
            db.query(
                ClipboardDatabaseHelper.TABLE_RECENT,
                arrayOf("text"),
                "id = ?",
                arrayOf(recentId),
                null,
                null,
                null,
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }
        if (text == null) {
            synchronized(lock) { inFlightRecentPins.remove(recentId) }
            return@withContext ClipboardStorageResult.InvalidInput("Recent clip no longer exists.")
        }

        return@withContext try {
            val result = pinText(rawText = text, title = title, folderId = folderId)
            if (result is ClipboardStorageResult.Success) {
                synchronized(lock) {
                    val db = dbHelper.writableDatabase
                    db.delete(ClipboardDatabaseHelper.TABLE_RECENT, "id = ?", arrayOf(recentId))
                    _snapshot.value = readSnapshotLocked(db)
                }
            }
            result
        } finally {
            synchronized(lock) { inFlightRecentPins.remove(recentId) }
        }
    }

    /**
     * Stores an immutable Pinned clip. Payloads >256 KB are written atomically to
     * app-private `clipboard_blobs/<id>.txt`. Storage exhaustion or I/O failures are
     * explicitly reported via [ClipboardStorageResult].
     */
    suspend fun pinText(
        rawText: String,
        title: String = "",
        folderId: String? = null,
    ): ClipboardStorageResult<PinnedClip> = withContext(Dispatchers.IO) {
        if (rawText.isBlank()) {
            return@withContext ClipboardStorageResult.InvalidInput("Cannot pin empty text.")
        }

        val bytes = try {
            rawText.toByteArray(Charsets.UTF_8)
        } catch (_: OutOfMemoryError) {
            return@withContext ClipboardStorageResult.StorageFull(
                "Not enough memory to pin this clip."
            )
        }

        val requiredBytes = bytes.size.toLong() + ClipboardPolicy.MIN_FREE_STORAGE_HEADROOM_BYTES
        val availableBytes = availableBytesProvider()
        if (availableBytes < requiredBytes) {
            return@withContext ClipboardStorageResult.StorageFull(
                "Not enough device storage to pin (${formatBytes(bytes.size)} needed)."
            )
        }

        val id = UUID.randomUUID().toString()
        val now = clock()
        val cleanTitle = safeTakeCodeUnits(title.trim(), ClipboardPolicy.MAX_TITLE_CHARS)
        val preview = buildPreview(rawText)
        val isLarge = bytes.size > ClipboardPolicy.INLINE_PAYLOAD_THRESHOLD_BYTES

        var writtenBlobFile: File? = null
        val blobFileName: String?
        val inlineText: String?

        if (isLarge) {
            blobFileName = "$id.txt"
            inlineText = null
            try {
                if (!blobDir.exists() && !blobDir.mkdirs()) {
                    return@withContext ClipboardStorageResult.IoFailure(
                        "Unable to create clipboard storage directory."
                    )
                }
                val tmpFile = File(blobDir, "$id.tmp")
                val finalFile = File(blobDir, blobFileName)
                tmpFile.outputStream().use { out ->
                    out.write(bytes)
                    out.fd.sync()
                }
                if (!tmpFile.renameTo(finalFile)) {
                    tmpFile.delete()
                    return@withContext ClipboardStorageResult.IoFailure(
                        "Failed to finalize pinned clip file."
                    )
                }
                writtenBlobFile = finalFile
            } catch (e: IOException) {
                File(blobDir, "$id.tmp").delete()
                val msg = if (isNoSpaceError(e)) {
                    "Device storage is full — unable to save pinned clip."
                } else {
                    "Storage write failed: ${e.message ?: "I/O error"}"
                }
                return@withContext if (isNoSpaceError(e)) {
                    ClipboardStorageResult.StorageFull(msg)
                } else {
                    ClipboardStorageResult.IoFailure(msg)
                }
            }
        } else {
            blobFileName = null
            inlineText = rawText
        }

        val clip = PinnedClip(
            id = id,
            title = cleanTitle,
            preview = preview,
            inlineText = inlineText,
            blobFileName = blobFileName,
            byteSize = bytes.size,
            folderId = folderId,
            createdAtMs = now,
        )

        try {
            synchronized(lock) {
                val db = dbHelper.writableDatabase
                val validFolderId = if (folderId != null && folderExistsLocked(db, folderId)) {
                    folderId
                } else {
                    null
                }
                val cv = ContentValues().apply {
                    put("id", clip.id)
                    put("title", clip.title)
                    put("preview", clip.preview)
                    if (clip.inlineText != null) put("inline_text", clip.inlineText) else putNull("inline_text")
                    if (clip.blobFileName != null) put("blob_file", clip.blobFileName) else putNull("blob_file")
                    put("byte_size", clip.byteSize)
                    if (validFolderId != null) put("folder_id", validFolderId) else putNull("folder_id")
                    put("created_at", clip.createdAtMs)
                }
                db.insertOrThrow(ClipboardDatabaseHelper.TABLE_PINNED, null, cv)
                _snapshot.value = readSnapshotLocked(db)
                return@withContext ClipboardStorageResult.Success(clip.copy(folderId = validFolderId))
            }
        } catch (_: SQLiteFullException) {
            writtenBlobFile?.delete()
            return@withContext ClipboardStorageResult.StorageFull(
                "Device storage is full — unable to save pinned clip."
            )
        } catch (e: Throwable) {
            writtenBlobFile?.delete()
            return@withContext ClipboardStorageResult.IoFailure(
                "Failed to save pinned clip: ${e.message ?: "database error"}"
            )
        }
    }

    /**
     * Resolves the full immutable payload of a pinned clip, streaming from disk for >256 KB blobs.
     */
    suspend fun loadPinnedPayload(pinId: String): ClipboardStorageResult<String> = withContext(Dispatchers.IO) {
        val clip = synchronized(lock) {
            val db = dbHelper.readableDatabase
            db.query(
                ClipboardDatabaseHelper.TABLE_PINNED,
                PINNED_COLUMNS,
                "id = ?",
                arrayOf(pinId),
                null,
                null,
                null,
            ).use { cursor ->
                if (cursor.moveToFirst()) cursorToPinned(cursor) else null
            }
        } ?: return@withContext ClipboardStorageResult.InvalidInput("Pinned clip not found.")

        clip.inlineText?.let { return@withContext ClipboardStorageResult.Success(it) }

        val fileName = clip.blobFileName
            ?: return@withContext ClipboardStorageResult.IoFailure("Pinned clip payload reference is missing.")
        val file = resolveBlobFile(fileName)
            ?: return@withContext ClipboardStorageResult.IoFailure("Invalid pinned clip file reference.")
        if (!file.exists()) {
            return@withContext ClipboardStorageResult.IoFailure("Pinned clip file is missing from storage.")
        }
        return@withContext try {
            ClipboardStorageResult.Success(file.readText(Charsets.UTF_8))
        } catch (_: OutOfMemoryError) {
            ClipboardStorageResult.StorageFull("Clip is too large to load into memory right now.")
        } catch (e: IOException) {
            ClipboardStorageResult.IoFailure("Could not read pinned clip: ${e.message ?: "I/O error"}")
        }
    }

    /**
     * Updates ONLY the optional title of a pinned clip. Payload remains strictly immutable.
     */
    suspend fun updatePinTitle(pinId: String, newTitle: String) = withContext(Dispatchers.IO) {
        val clean = safeTakeCodeUnits(newTitle.trim(), ClipboardPolicy.MAX_TITLE_CHARS)
        synchronized(lock) {
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply { put("title", clean) }
            db.update(ClipboardDatabaseHelper.TABLE_PINNED, cv, "id = ?", arrayOf(pinId))
            _snapshot.value = readSnapshotLocked(db)
        }
    }

    /**
     * Moves a pinned clip into a folder (or `null` for Unfiled). Payload remains immutable.
     */
    suspend fun movePinToFolder(pinId: String, folderId: String?) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val db = dbHelper.writableDatabase
            val validFolderId = if (folderId != null && folderExistsLocked(db, folderId)) folderId else null
            val cv = ContentValues().apply {
                if (validFolderId != null) put("folder_id", validFolderId) else putNull("folder_id")
            }
            db.update(ClipboardDatabaseHelper.TABLE_PINNED, cv, "id = ?", arrayOf(pinId))
            _snapshot.value = readSnapshotLocked(db)
        }
    }

    suspend fun deletePin(pinId: String) = withContext(Dispatchers.IO) {
        var blobToDelete: String? = null
        synchronized(lock) {
            val db = dbHelper.writableDatabase
            db.query(
                ClipboardDatabaseHelper.TABLE_PINNED,
                arrayOf("blob_file"),
                "id = ?",
                arrayOf(pinId),
                null,
                null,
                null,
            ).use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) {
                    blobToDelete = cursor.getString(0)
                }
            }
            db.delete(ClipboardDatabaseHelper.TABLE_PINNED, "id = ?", arrayOf(pinId))
            _snapshot.value = readSnapshotLocked(db)
        }
        blobToDelete?.let { resolveBlobFile(it)?.delete() }
    }

    suspend fun createFolder(rawName: String): ClipboardStorageResult<PinFolder> = withContext(Dispatchers.IO) {
        val name = safeTakeCodeUnits(rawName.trim(), ClipboardPolicy.MAX_FOLDER_NAME_CHARS)
        if (name.isEmpty()) {
            return@withContext ClipboardStorageResult.InvalidInput("Folder name cannot be empty.")
        }
        synchronized(lock) {
            val db = dbHelper.writableDatabase
            // Prevent case-insensitive duplicate folder names
            val existing = readFoldersLocked(db).firstOrNull { it.name.equals(name, ignoreCase = true) }
            if (existing != null) {
                return@withContext ClipboardStorageResult.Success(existing)
            }
            val nextOrder = readFoldersLocked(db).size
            val folder = PinFolder(
                id = UUID.randomUUID().toString(),
                name = name,
                createdAtMs = clock(),
                sortOrder = nextOrder,
            )
            try {
                val cv = ContentValues().apply {
                    put("id", folder.id)
                    put("name", folder.name)
                    put("created_at", folder.createdAtMs)
                    put("sort_order", folder.sortOrder)
                }
                db.insertOrThrow(ClipboardDatabaseHelper.TABLE_FOLDERS, null, cv)
                _snapshot.value = readSnapshotLocked(db)
                ClipboardStorageResult.Success(folder)
            } catch (_: SQLiteFullException) {
                ClipboardStorageResult.StorageFull("Device storage is full — unable to create folder.")
            } catch (e: Throwable) {
                ClipboardStorageResult.IoFailure("Could not create folder: ${e.message ?: "error"}")
            }
        }
    }

    suspend fun renameFolder(folderId: String, rawName: String): Boolean = withContext(Dispatchers.IO) {
        val name = safeTakeCodeUnits(rawName.trim(), ClipboardPolicy.MAX_FOLDER_NAME_CHARS)
        if (name.isEmpty()) return@withContext false
        synchronized(lock) {
            val db = dbHelper.writableDatabase
            val duplicate = readFoldersLocked(db).any { it.id != folderId && it.name.equals(name, ignoreCase = true) }
            if (duplicate) return@withContext false
            val cv = ContentValues().apply { put("name", name) }
            val updated = db.update(ClipboardDatabaseHelper.TABLE_FOLDERS, cv, "id = ?", arrayOf(folderId))
            _snapshot.value = readSnapshotLocked(db)
            updated > 0
        }
    }

    /**
     * Safely deletes a folder and unfiles its pins (`folder_id = NULL`) without deleting any pin.
     */
    suspend fun deleteFolder(folderId: String) = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val db = dbHelper.writableDatabase
            db.beginTransaction()
            try {
                val cv = ContentValues().apply { putNull("folder_id") }
                db.update(ClipboardDatabaseHelper.TABLE_PINNED, cv, "folder_id = ?", arrayOf(folderId))
                db.delete(ClipboardDatabaseHelper.TABLE_FOLDERS, "id = ?", arrayOf(folderId))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            _snapshot.value = readSnapshotLocked(db)
        }
    }

    /**
     * Exports folders and immutable pinned clips (with file-backed blob contents).
     * Strictly excludes transient 24h recent clipboard items.
     */
    suspend fun exportPinnedBackup(): Pair<List<PinFolder>, List<BackupPinnedClip>> = withContext(Dispatchers.IO) {
        val snapshot = readSnapshotLocked(dbHelper.readableDatabase)
        val backedClips = snapshot.pinned.mapNotNull { clip ->
            val text = if (clip.isFileBacked) {
                val f = clip.blobFileName?.let { resolveBlobFile(it) } ?: return@mapNotNull null
                if (!f.exists()) return@mapNotNull null
                runCatching { f.readText(Charsets.UTF_8) }.getOrNull() ?: return@mapNotNull null
            } else {
                clip.inlineText ?: return@mapNotNull null
            }
            BackupPinnedClip(
                id = clip.id,
                title = clip.title,
                preview = clip.preview,
                text = text,
                isFileBacked = clip.isFileBacked,
                folderId = clip.folderId,
                createdAtMs = clip.createdAtMs,
            )
        }
        snapshot.folders to backedClips
    }

    /**
     * Restores folders and pinned clips from a validated backup payload.
     * Existing transient recent clips are untouched.
     */
    suspend fun importPinnedBackup(
        folders: List<PinFolder>,
        clips: List<BackupPinnedClip>,
    ): ClipboardStorageResult<Int> = withContext(Dispatchers.IO) {
        val db = dbHelper.writableDatabase
        var restored = 0
        try {
            val validFolderIds = HashSet<String>()
            db.beginTransaction()
            try {
                for (folder in folders) {
                    val cv = ContentValues().apply {
                        put("id", folder.id)
                        put("name", folder.name.take(ClipboardPolicy.MAX_FOLDER_NAME_CHARS))
                        put("created_at", folder.createdAtMs)
                        put("sort_order", folder.sortOrder)
                    }
                    db.insertWithOnConflict(
                        ClipboardDatabaseHelper.TABLE_FOLDERS,
                        null,
                        cv,
                        SQLiteDatabase.CONFLICT_REPLACE,
                    )
                    validFolderIds.add(folder.id)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            for (clip in clips) {
                val bytes = clip.text.toByteArray(Charsets.UTF_8)
                val useBlob = clip.isFileBacked || bytes.size > ClipboardPolicy.INLINE_PAYLOAD_THRESHOLD_BYTES
                var blobFileName: String? = null
                if (useBlob) {
                    if (!blobDir.exists()) blobDir.mkdirs()
                    blobFileName = "${clip.id.replace(Regex("[^A-Za-z0-9._-]"), "_")}.blob"
                    val target = resolveBlobFile(blobFileName)
                        ?: return@withContext ClipboardStorageResult.InvalidInput("Invalid blob filename for clip ${clip.id}")
                    val temp = File(blobDir, "$blobFileName.tmp")
                    try {
                        temp.writeBytes(bytes)
                        if (!temp.renameTo(target)) {
                            temp.copyTo(target, overwrite = true)
                            temp.delete()
                        }
                    } catch (e: IOException) {
                        temp.delete()
                        return@withContext if (isNoSpaceError(e)) {
                            ClipboardStorageResult.StorageFull("Storage full while restoring pinned clip.")
                        } else {
                            ClipboardStorageResult.IoFailure(e.message ?: "Failed writing clip blob.")
                        }
                    }
                }
                val safeFolderId = clip.folderId?.takeIf { it in validFolderIds }
                val cv = ContentValues().apply {
                    put("id", clip.id)
                    put("title", clip.title.take(ClipboardPolicy.MAX_TITLE_CHARS))
                    put("preview", clip.preview.ifBlank { buildPreview(clip.text) })
                    if (useBlob) putNull("inline_text") else put("inline_text", clip.text)
                    if (useBlob) put("blob_file_name", blobFileName) else putNull("blob_file_name")
                    put("byte_size", bytes.size)
                    if (safeFolderId != null) put("folder_id", safeFolderId) else putNull("folder_id")
                    put("created_at", clip.createdAtMs)
                }
                db.insertWithOnConflict(
                    ClipboardDatabaseHelper.TABLE_PINNED,
                    null,
                    cv,
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
                restored++
            }
            _snapshot.value = readSnapshotLocked(db)
            ClipboardStorageResult.Success(restored)
        } catch (e: SQLiteFullException) {
            ClipboardStorageResult.StorageFull("Device storage is full.")
        } catch (e: Exception) {
            ClipboardStorageResult.IoFailure(e.message ?: "Failed to restore clipboard backup.")
        }
    }

    fun close() {
        dbHelper.close()
    }

    private fun purgeExpiredRecentLocked(db: SQLiteDatabase, nowMs: Long) {
        val cutoff = nowMs - ClipboardPolicy.RECENT_TTL_MS
        db.delete(ClipboardDatabaseHelper.TABLE_RECENT, "created_at < ?", arrayOf(cutoff.toString()))
    }

    private fun enforceRecentLimitLocked(db: SQLiteDatabase) {
        db.execSQL(
            """
            DELETE FROM ${ClipboardDatabaseHelper.TABLE_RECENT}
            WHERE id NOT IN (
                SELECT id FROM ${ClipboardDatabaseHelper.TABLE_RECENT}
                ORDER BY created_at DESC, rowid DESC
                LIMIT ${ClipboardPolicy.MAX_RECENT_ITEMS}
            )
            """.trimIndent()
        )
    }

    private fun folderExistsLocked(db: SQLiteDatabase, folderId: String): Boolean {
        db.query(
            ClipboardDatabaseHelper.TABLE_FOLDERS,
            arrayOf("id"),
            "id = ?",
            arrayOf(folderId),
            null,
            null,
            null,
        ).use { return it.moveToFirst() }
    }

    private fun readSnapshotLocked(db: SQLiteDatabase): ClipboardSnapshot {
        val recent = ArrayList<RecentClip>(ClipboardPolicy.MAX_RECENT_ITEMS)
        db.query(
            ClipboardDatabaseHelper.TABLE_RECENT,
            arrayOf("id", "text", "created_at", "byte_size"),
            null,
            null,
            null,
            null,
            "created_at DESC",
            ClipboardPolicy.MAX_RECENT_ITEMS.toString(),
        ).use { cursor ->
            while (cursor.moveToNext()) {
                recent.add(
                    RecentClip(
                        id = cursor.getString(0),
                        text = cursor.getString(1),
                        createdAtMs = cursor.getLong(2),
                        byteSize = cursor.getInt(3),
                    )
                )
            }
        }

        val folders = readFoldersLocked(db)
        val pinned = ArrayList<PinnedClip>()
        db.query(
            ClipboardDatabaseHelper.TABLE_PINNED,
            PINNED_COLUMNS,
            null,
            null,
            null,
            null,
            "created_at DESC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                pinned.add(cursorToPinned(cursor))
            }
        }
        return ClipboardSnapshot(recent = recent, pinned = pinned, folders = folders)
    }

    private fun readFoldersLocked(db: SQLiteDatabase): List<PinFolder> {
        val folders = ArrayList<PinFolder>()
        db.query(
            ClipboardDatabaseHelper.TABLE_FOLDERS,
            arrayOf("id", "name", "created_at", "sort_order"),
            null,
            null,
            null,
            null,
            "sort_order ASC, created_at ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                folders.add(
                    PinFolder(
                        id = cursor.getString(0),
                        name = cursor.getString(1),
                        createdAtMs = cursor.getLong(2),
                        sortOrder = cursor.getInt(3),
                    )
                )
            }
        }
        return folders
    }

    private fun cursorToPinned(cursor: android.database.Cursor): PinnedClip = PinnedClip(
        id = cursor.getString(0),
        title = cursor.getString(1),
        preview = cursor.getString(2),
        inlineText = if (cursor.isNull(3)) null else cursor.getString(3),
        blobFileName = if (cursor.isNull(4)) null else cursor.getString(4),
        byteSize = cursor.getInt(5),
        folderId = if (cursor.isNull(6)) null else cursor.getString(6),
        createdAtMs = cursor.getLong(7),
    )

    private fun resolveBlobFile(fileName: String): File? {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\') || fileName.contains("..")) {
            return null
        }
        return try {
            val dirCanonical = blobDir.canonicalFile
            val candidate = File(dirCanonical, fileName).canonicalFile
            if (candidate.parentFile == dirCanonical) candidate else null
        } catch (_: IOException) {
            null
        }
    }

    private fun reconcileOrphanedBlobFiles(activePinned: List<PinnedClip>) {
        try {
            if (!blobDir.exists()) return
            val referenced = activePinned.mapNotNull { it.blobFileName }.toHashSet()
            blobDir.listFiles()?.forEach { file ->
                val name = file.name
                if (name.endsWith(".tmp") || (name.endsWith(".txt") && name !in referenced)) {
                    file.delete()
                }
            }
        } catch (_: Throwable) {
            // Non-fatal background cleanup
        }
    }

    companion object {
        private const val BLOB_DIR_NAME = "clipboard_blobs"
        private const val LEGACY_EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
        private val PINNED_COLUMNS = arrayOf(
            "id", "title", "preview", "inline_text", "blob_file", "byte_size", "folder_id", "created_at"
        )

        fun isSensitiveClip(description: ClipDescription?): Boolean {
            val extras = description?.extras ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                if (extras.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)) return true
            }
            return extras.getBoolean(LEGACY_EXTRA_IS_SENSITIVE, false)
        }

        fun buildPreview(rawText: String): String {
            val normalized = rawText.trim().replace(Regex("\\s+"), " ")
            return if (normalized.length <= ClipboardPolicy.PREVIEW_MAX_CHARS) {
                normalized
            } else {
                normalized.take(ClipboardPolicy.PREVIEW_MAX_CHARS - 1) + "…"
            }
        }

        /**
         * Pure search filter across pinned clips matching title, preview, inline text, or folder name.
         */
        fun searchPinned(
            pinned: List<PinnedClip>,
            folders: List<PinFolder>,
            query: String,
        ): List<PinnedClip> {
            val q = query.trim().lowercase(Locale.ROOT)
            if (q.isEmpty()) return pinned
            val folderNames = folders.associate { it.id to it.name.lowercase(Locale.ROOT) }
            return pinned.filter { pin ->
                pin.title.lowercase(Locale.ROOT).contains(q) ||
                    pin.preview.lowercase(Locale.ROOT).contains(q) ||
                    (pin.inlineText?.lowercase(Locale.ROOT)?.contains(q) == true) ||
                    (pin.folderId != null && folderNames[pin.folderId]?.contains(q) == true)
            }
        }

        fun safeTakeCodeUnits(text: String, maxCodeUnits: Int): String {
            if (text.length <= maxCodeUnits) return text
            if (maxCodeUnits <= 0) return ""
            val end = if (Character.isHighSurrogate(text[maxCodeUnits - 1])) maxCodeUnits - 1 else maxCodeUnits
            return text.substring(0, end)
        }

        fun formatBytes(bytes: Int): String = when {
            bytes >= 1024 * 1024 -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
            bytes >= 1024 -> "${bytes / 1024} KB"
            else -> "$bytes B"
        }

        private fun isNoSpaceError(e: IOException): Boolean {
            val msg = e.message?.lowercase(Locale.ROOT).orEmpty()
            return msg.contains("enospc") || msg.contains("no space") || msg.contains("disk full")
        }
    }
}
