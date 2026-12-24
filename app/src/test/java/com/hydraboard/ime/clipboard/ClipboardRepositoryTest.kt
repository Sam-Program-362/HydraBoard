package com.hydraboard.ime.clipboard

import android.content.ClipDescription
import android.os.PersistableBundle
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class ClipboardRepositoryTest {

    private lateinit var tempBlobDir: File
    private lateinit var dbName: String
    private var nowMs: Long = 1_700_000_000_000L
    private var availableBytes: Long = 500L * 1024L * 1024L
    private lateinit var repo: ClipboardRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        tempBlobDir = File(context.cacheDir, "test_blobs_${UUID.randomUUID()}")
        dbName = "test_clipboard_${UUID.randomUUID()}.db"
        repo = ClipboardRepository(
            context = context,
            blobDir = tempBlobDir,
            dbName = dbName,
            clock = { nowMs },
            availableBytesProvider = { availableBytes },
        )
    }

    @After
    fun tearDown() {
        repo.close()
        tempBlobDir.deleteRecursively()
    }

    @Test
    fun recentEnforcesStrictMaxSixFifoAndDeduplicates() = runTest {
        for (i in 1..8) {
            nowMs += 1_000L
            assertTrue(repo.captureRecent("Clip #$i"))
        }
        val recent = repo.snapshot.value.recent
        assertEquals(ClipboardPolicy.MAX_RECENT_ITEMS, recent.size)
        assertEquals(listOf("Clip #8", "Clip #7", "Clip #6", "Clip #5", "Clip #4", "Clip #3"), recent.map { it.text })

        // Recopying Clip #4 bumps it to the top without duplicating
        nowMs += 1_000L
        assertTrue(repo.captureRecent("Clip #4"))
        val afterBump = repo.snapshot.value.recent
        assertEquals(6, afterBump.size)
        assertEquals("Clip #4", afterBump.first().text)
    }

    @Test
    fun recentExpiresAfterTwentyFourHoursWhilePinnedStaysForever() = runTest {
        repo.captureRecent("Ephemeral recent")
        val pinRes = repo.pinText("Permanent pin", title = "Always keep")
        assertTrue(pinRes is ClipboardStorageResult.Success)

        // Advance clock by 24h + 1ms
        nowMs += ClipboardPolicy.RECENT_TTL_MS + 1L
        val snap = repo.refresh()

        assertTrue(snap.recent.isEmpty())
        assertEquals(1, snap.pinned.size)
        assertEquals("Always keep", snap.pinned.first().title)
    }

    @Test
    fun sensitiveClipsAreNeverCaptured() = runTest {
        assertFalse(repo.captureRecent("s3cr3t-pass", isSensitive = true))
        assertTrue(repo.snapshot.value.recent.isEmpty())

        val desc = ClipDescription("password", arrayOf(ClipDescription.MIMETYPE_TEXT_PLAIN)).apply {
            extras = PersistableBundle().apply {
                putBoolean("android.content.extra.IS_SENSITIVE", true)
            }
        }
        assertTrue(ClipboardRepository.isSensitiveClip(desc))
    }

    @Test
    fun pinFromRecentMovesItemOutOfRecentAndKeepsPayloadImmutable() = runTest {
        repo.captureRecent("Immutable payload text")
        val recentId = repo.snapshot.value.recent.first().id

        val pinnedRes = repo.pinFromRecent(recentId, title = "Note")
        assertTrue(pinnedRes is ClipboardStorageResult.Success)
        val pinned = (pinnedRes as ClipboardStorageResult.Success).value

        // Recent is strictly unpinned
        assertTrue(repo.snapshot.value.recent.isEmpty())
        assertEquals(1, repo.snapshot.value.pinned.size)

        // Updating title never alters payload
        repo.updatePinTitle(pinned.id, "Renamed Title")
        val updated = repo.snapshot.value.pinned.first()
        assertEquals("Renamed Title", updated.title)
        val loaded = repo.loadPinnedPayload(pinned.id) as ClipboardStorageResult.Success
        assertEquals("Immutable payload text", loaded.value)
    }

    @Test
    fun largePayloadOver256KbIsFileBackedAndCleanedUpOnDelete() = runTest {
        val largePayload = "A".repeat(ClipboardPolicy.INLINE_PAYLOAD_THRESHOLD_BYTES + 10_000)
        val res = repo.pinText(largePayload, title = "Huge Doc")
        assertTrue(res is ClipboardStorageResult.Success)
        val clip = (res as ClipboardStorageResult.Success).value

        assertTrue(clip.isFileBacked)
        assertNull(clip.inlineText)
        assertNotNull(clip.blobFileName)
        val blobFile = File(tempBlobDir, clip.blobFileName!!)
        assertTrue(blobFile.exists())

        val loaded = repo.loadPinnedPayload(clip.id) as ClipboardStorageResult.Success
        assertEquals(largePayload, loaded.value)

        // Deleting pin also deletes the backing file
        repo.deletePin(clip.id)
        assertFalse(blobFile.exists())
        assertTrue(repo.snapshot.value.pinned.isEmpty())
    }

    @Test
    fun storageFullExplicitlyReportsErrorWithoutCrashing() = runTest {
        availableBytes = 100L // Below required headroom
        val res = repo.pinText("Some important text")
        assertTrue(res is ClipboardStorageResult.StorageFull)
        assertTrue(repo.snapshot.value.pinned.isEmpty())
    }

    @Test
    fun organisedFoldersSearchAndSafeFolderDeletePreservePins() = runTest {
        val workFolder = (repo.createFolder("Work") as ClipboardStorageResult.Success).value
        val pin1 = (repo.pinText("123 Main St, Kolkata", title = "Home Address") as ClipboardStorageResult.Success).value
        val pin2 = (repo.pinText("SELECT * FROM orders;", title = "SQL Query", folderId = workFolder.id) as ClipboardStorageResult.Success).value

        // Search matches title, inline text, and folder name
        val snap = repo.snapshot.value
        assertEquals(1, ClipboardRepository.searchPinned(snap.pinned, snap.folders, "kolkata").size)
        assertEquals(1, ClipboardRepository.searchPinned(snap.pinned, snap.folders, "work").size)
        assertEquals(1, ClipboardRepository.searchPinned(snap.pinned, snap.folders, "home").size)

        // Move pin1 into Work folder
        repo.movePinToFolder(pin1.id, workFolder.id)
        assertEquals(2, repo.snapshot.value.pinned.count { it.folderId == workFolder.id })

        // Rename folder
        assertTrue(repo.renameFolder(workFolder.id, "Office"))
        assertEquals("Office", repo.snapshot.value.folders.first().name)

        // Deleting folder unfiles its pins without deleting any pin
        repo.deleteFolder(workFolder.id)
        assertTrue(repo.snapshot.value.folders.isEmpty())
        assertEquals(2, repo.snapshot.value.pinned.size)
        assertTrue(repo.snapshot.value.pinned.all { it.folderId == null })
        assertNotNull(repo.snapshot.value.pinned.firstOrNull { it.id == pin2.id })
    }
}
