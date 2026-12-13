package com.ronan.qmusicwatch

import com.ronan.qmusicwatch.download.LYRIC_CACHE_MAX_AGE_MS
import com.ronan.qmusicwatch.download.deleteOrphanedOfflineFiles
import com.ronan.qmusicwatch.download.offlineAudioRelativePath
import com.ronan.qmusicwatch.download.trimTemporaryLyrics
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CacheMaintenanceTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun maintenancePreservesRegisteredAudioAndResumablePartsButRemovesOldOrphans() {
        val now = System.currentTimeMillis()
        val root = temp.root
        fun artifact(track: String, suffix: String, age: Long): File {
            val relative = offlineAudioRelativePath("owner", track).removeSuffix(".audio") + suffix
            return File(root, relative).apply {
                parentFile!!.mkdirs()
                writeText("data")
                assertTrue(setLastModified(now - age))
            }
        }
        val old = LYRIC_CACHE_MAX_AGE_MS + 60_000
        val audio = artifact("kept", ".audio", old)
        val partial = artifact("kept", ".part", old)
        val orphan = artifact("removed", ".cover.part", old)
        val fresh = artifact("fresh", ".part", 0)
        deleteOrphanedOfflineFiles(File(root, "offline"), setOf(audio.absolutePath), now)
        assertTrue(audio.exists())
        assertTrue(partial.exists())
        assertTrue(fresh.exists())
        assertFalse(orphan.exists())
    }

    @Test fun temporaryLyricsAreLimitedAndExpire() {
        val now = System.currentTimeMillis()
        repeat(17) { index ->
            File(temp.root, "$index.json").apply {
                writeText("lyrics")
                assertTrue(setLastModified(now - index * 1_000L))
            }
        }
        trimTemporaryLyrics(temp.root, now)
        assertEquals(16, temp.root.listFiles()!!.size)
        assertFalse(File(temp.root, "16.json").exists())
        trimTemporaryLyrics(temp.root, now + LYRIC_CACHE_MAX_AGE_MS)
        assertEquals(0, temp.root.listFiles()!!.size)
    }
}
