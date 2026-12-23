package com.aistudio.mynaatnotebook.data.drive

import com.aistudio.mynaatnotebook.data.DriveSyncInterval
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class ResumableUploadSessionTest {

    private fun sampleSession(createdAtMs: Long = 1_000_000L) = ResumableUploadSession(
        sessionUri = "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&upload_id=abc",
        fileName = "naatbook-backup-20261222-120000-n5.zip",
        contentHash = "deadbeef",
        entryCount = 5,
        skippedAudio = 1,
        totalBytes = 8_388_608L,
        stagedFileName = "drive-sync-upload.zip",
        stagedMd5 = "0123456789abcdef0123456789abcdef",
        accountEmail = "user@example.com",
        createdAtMs = createdAtMs
    )

    @Test
    fun `json round trip preserves all fields and rejects malformed input`() {
        val original = sampleSession()
        val parsed = ResumableUploadSession.fromJson(original.toJson())
        assertEquals(original, parsed)
        assertNull(ResumableUploadSession.fromJson(null))
        assertNull(ResumableUploadSession.fromJson(""))
        assertNull(ResumableUploadSession.fromJson("{not json"))
        assertNull(ResumableUploadSession.fromJson("""{"sessionUri":"https://x"}"""))
    }

    @Test
    fun `isUsableFor accepts matching fresh session and rejects stale or mismatched state`() {
        val session = sampleSession(createdAtMs = 1_000_000L)
        assertTrue(
            session.isUsableFor(
                currentEmail = "user@example.com",
                currentHash = "deadbeef",
                nowMs = 1_000_000L + 60_000L,
                stagedExists = true,
                stagedLength = 8_388_608L
            )
        )
        assertFalse(
            session.isUsableFor("other@example.com", "deadbeef", 1_000_000L + 1000L, true, 8_388_608L)
        )
        assertFalse(
            session.isUsableFor("user@example.com", "changed", 1_000_000L + 1000L, true, 8_388_608L)
        )
        assertFalse(
            session.isUsableFor("user@example.com", "deadbeef", 1_000_000L + 1000L, false, 8_388_608L)
        )
        assertFalse(
            session.isUsableFor("user@example.com", "deadbeef", 1_000_000L + 1000L, true, 123L)
        )
        assertFalse(
            session.isUsableFor(
                currentEmail = "user@example.com",
                currentHash = "deadbeef",
                nowMs = 1_000_000L + ResumableUploadSession.SESSION_MAX_AGE_MS + 1L,
                stagedExists = true,
                stagedLength = 8_388_608L
            )
        )
        assertTrue(
            session.isUsableFor(
                currentEmail = "user@example.com",
                currentHash = "deadbeef",
                nowMs = 1_000_000L - 60_000L,
                stagedExists = true,
                stagedLength = 8_388_608L
            )
        )
        assertFalse(
            session.isUsableFor(
                currentEmail = "user@example.com",
                currentHash = "deadbeef",
                nowMs = 1_000_000L - ResumableUploadSession.MAX_CLOCK_SKEW_MS - 1L,
                stagedExists = true,
                stagedLength = 8_388_608L
            )
        )
    }

    @Test
    fun `parseRangeNextOffset returns byte after acknowledged end`() {
        assertEquals(4_194_304L, ResumableUploadSession.parseRangeNextOffset("bytes=0-4194303"))
        assertEquals(1L, ResumableUploadSession.parseRangeNextOffset("bytes=0-0"))
        assertNull(ResumableUploadSession.parseRangeNextOffset(null))
        assertNull(ResumableUploadSession.parseRangeNextOffset(""))
        assertNull(ResumableUploadSession.parseRangeNextOffset("invalid"))
    }

    @Test
    fun `shouldSchedulePeriodicDriveSync enables only connected DAILY and WEEKLY`() {
        assertTrue(shouldSchedulePeriodicDriveSync(true, true, DriveSyncInterval.DAILY))
        assertTrue(shouldSchedulePeriodicDriveSync(true, true, DriveSyncInterval.WEEKLY))
        assertFalse(shouldSchedulePeriodicDriveSync(true, true, DriveSyncInterval.OPEN))
        assertFalse(shouldSchedulePeriodicDriveSync(true, false, DriveSyncInterval.DAILY))
        assertFalse(shouldSchedulePeriodicDriveSync(false, true, DriveSyncInterval.WEEKLY))
    }
}
