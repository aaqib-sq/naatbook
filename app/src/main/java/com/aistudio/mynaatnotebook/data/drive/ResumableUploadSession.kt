package com.aistudio.mynaatnotebook.data.drive

import org.json.JSONObject

/**
 * Persisted metadata for an in-flight Google Drive resumable upload so a
 * retried worker after a network drop or OS process kill can resume from the
 * server-acknowledged byte offset instead of rebuilding and re-uploading from 0.
 */
data class ResumableUploadSession(
    val sessionUri: String,
    val fileName: String,
    val contentHash: String,
    val entryCount: Int,
    val skippedAudio: Int,
    val totalBytes: Long,
    val stagedFileName: String,
    val stagedMd5: String,
    val accountEmail: String,
    val createdAtMs: Long
) {
    fun toJson(): String = JSONObject().apply {
        put("sessionUri", sessionUri)
        put("fileName", fileName)
        put("contentHash", contentHash)
        put("entryCount", entryCount)
        put("skippedAudio", skippedAudio)
        put("totalBytes", totalBytes)
        put("stagedFileName", stagedFileName)
        put("stagedMd5", stagedMd5)
        put("accountEmail", accountEmail)
        put("createdAtMs", createdAtMs)
    }.toString()

    /**
     * True when this persisted session still matches the active account,
     * current library snapshot, age window (Google expires sessions after ~7 days),
     * and the intact staged ZIP file on disk.
     */
    fun isUsableFor(
        currentEmail: String,
        currentHash: String,
        nowMs: Long,
        stagedExists: Boolean,
        stagedLength: Long,
        maxAgeMs: Long = SESSION_MAX_AGE_MS
    ): Boolean {
        if (!stagedExists || totalBytes <= 0L || stagedLength != totalBytes) return false
        if (sessionUri.isBlank() || accountEmail != currentEmail) return false
        if (contentHash != currentHash) return false
        val ageMs = nowMs - createdAtMs
        return ageMs >= -MAX_CLOCK_SKEW_MS && ageMs <= maxAgeMs
    }

    companion object {
        // Google Drive resumable session URIs expire after about 1 week.
        const val SESSION_MAX_AGE_MS = 6L * 24L * 60L * 60L * 1000L
        const val MAX_CLOCK_SKEW_MS = 5L * 60L * 1000L

        fun fromJson(raw: String?): ResumableUploadSession? {
            if (raw.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val uri = obj.optString("sessionUri")
                val fileName = obj.optString("fileName")
                val hash = obj.optString("contentHash")
                val stagedName = obj.optString("stagedFileName")
                val md5 = obj.optString("stagedMd5")
                val email = obj.optString("accountEmail")
                val total = obj.optLong("totalBytes", -1L)
                val created = obj.optLong("createdAtMs", -1L)
                if (uri.isBlank() || fileName.isBlank() || hash.isBlank() ||
                    stagedName.isBlank() || md5.isBlank() || email.isBlank() ||
                    total <= 0L || created <= 0L
                ) return null
                ResumableUploadSession(
                    sessionUri = uri,
                    fileName = fileName,
                    contentHash = hash,
                    entryCount = obj.optInt("entryCount", 0),
                    skippedAudio = obj.optInt("skippedAudio", 0),
                    totalBytes = total,
                    stagedFileName = stagedName,
                    stagedMd5 = md5,
                    accountEmail = email,
                    createdAtMs = created
                )
            }.getOrNull()
        }

        /**
         * Parses a Drive resumable upload `Range` header (e.g. `bytes=0-4194303`)
         * into the next byte offset to upload (`4194304`). Returns null when
         * absent or unparseable.
         */
        fun parseRangeNextOffset(rangeHeader: String?): Long? {
            if (rangeHeader.isNullOrBlank()) return null
            val end = rangeHeader.substringAfterLast('-', missingDelimiterValue = "")
                .trim()
                .toLongOrNull() ?: return null
            return if (end >= 0L) end + 1L else null
        }
    }
}
