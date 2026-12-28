package com.aistudio.mynaatnotebook.data

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class BackupZipOptimizationTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var database: NaatDatabase
    private lateinit var repository: NaatRepository
    private lateinit var manager: BackupManager

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, NaatDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NaatRepository(database.naatDao())
        manager = BackupManager(
            context,
            repository,
            AudioFileLifecycleCoordinator(),
            CustomFontStore(context, SettingsStore(context))
        )
        File(context.filesDir, "recordings").deleteRecursively()
        File(context.filesDir, "audio").deleteRecursively()
    }

    @After
    fun tearDown() {
        database.close()
        File(context.filesDir, "recordings").deleteRecursively()
        File(context.filesDir, "audio").deleteRecursively()
    }

    @Test
    fun `exportBackupToFile stores compressed audio without re-deflating and round-trips cleanly`() = runBlocking {
        val recordingsDir = File(context.filesDir, "recordings").apply { mkdirs() }
        val audioBytes = ByteArray(128 * 1024) { (it * 31 % 251).toByte() }
        val audioFile = File(recordingsDir, "sample.m4a").apply { writeBytes(audioBytes) }

        repository.insert(
            NaatEntity(
                title = "Salam",
                poet = "Poet",
                category = "Salam",
                lyrics = "Mustafa jaan-e-rehmat",
                audioType = "recorded",
                audioPath = audioFile.absolutePath,
                isFavorite = true
            )
        )

        val target = File(tempFolder.root, "drive-sync-upload.zip")
        val progressEvents = mutableListOf<Float>()
        val exportResult = manager.exportBackupToFile(target) { p ->
            progressEvents += p
        }.getOrThrow()

        assertEquals(1, exportResult.count)
        assertEquals(0, exportResult.skippedAudio)
        assertTrue(target.isFile)
        assertEquals(1f, progressEvents.last(), 0.001f)
        // Progress must be monotonic and leave zero leftover sibling temp files.
        progressEvents.zipWithNext().forEach { (a, b) -> assertTrue("Expected $b >= $a", b >= a) }
        assertTrue(
            tempFolder.root.listFiles().orEmpty().none { it.name.endsWith(".tmp") }
        )

        ZipFile(target).use { zip ->
            val audioEntry = zip.entries().asSequence().first { it.name.startsWith("audio/") && it.name.endsWith(".m4a") }
            assertEquals(ZipEntry.STORED, audioEntry.method)
            assertEquals(audioBytes.size.toLong(), audioEntry.size)
            assertArrayEquals(audioBytes, zip.getInputStream(audioEntry).readBytes())

            val manifestEntry = zip.getEntry("naatbook_data.json")
            val manifestText = zip.getInputStream(manifestEntry).bufferedReader().readText()
            assertFalse("Manifest JSON should be compact without pretty-print newlines", manifestText.contains("\n"))
        }

        // Verify full restore round-trip on the STORED-audio v2 archive.
        val importResult = manager.importBackup(Uri.fromFile(target), ImportMode.REPLACE).getOrThrow()
        assertEquals(1, importResult.imported)
        val restored = repository.allNaats.first().single()
        assertEquals("Salam", restored.title)
        assertArrayEquals(audioBytes, File(restored.audioPath!!).readBytes())
    }

    @Test
    fun `pruneStaleBackupTemps deletes old staging files and preserves live drive upload`() = runBlocking {
        val oldTime = System.currentTimeMillis() - (10L * 60L * 60L * 1000L)
        val staleExport = File(context.cacheDir, "backup-export-old.zip").apply {
            writeText("old")
            setLastModified(oldTime)
        }
        val staleTmp = File(context.cacheDir, ".drive-sync-upload.zip.1234.tmp").apply {
            writeText("old")
            setLastModified(oldTime)
        }
        val stalePeek = File(context.cacheDir, "drive-peek-abc.zip").apply {
            writeText("old")
            setLastModified(oldTime)
        }
        val freshExport = File(context.cacheDir, "backup-export-fresh.zip").apply {
            writeText("fresh")
        }
        val liveUpload = File(context.cacheDir, "drive-sync-upload.zip").apply {
            writeText("live")
            setLastModified(oldTime)
        }

        try {
            manager.pruneStaleBackupTemps()
            assertFalse(staleExport.exists())
            assertFalse(staleTmp.exists())
            assertFalse(stalePeek.exists())
            assertTrue(freshExport.exists())
            assertTrue(liveUpload.exists())
        } finally {
            listOf(staleExport, staleTmp, stalePeek, freshExport, liveUpload).forEach { it.delete() }
        }
    }
}
