package com.ronan.qmusicwatch.download

import java.io.File

internal const val MAX_CACHED_LYRICS_BYTES = 256 * 1024
internal const val LYRIC_CACHE_MAX_AGE_MS = 7 * 86_400_000L

internal fun trimTemporaryLyrics(directory: File, now: Long = System.currentTimeMillis()) {
    directory.listFiles { file -> file.isFile && file.extension == "json" }.orEmpty()
        .sortedByDescending(File::lastModified)
        .forEachIndexed { index, file ->
            if (index >= 16 || now - file.lastModified() >= LYRIC_CACHE_MAX_AGE_MS ||
                file.length() > MAX_CACHED_LYRICS_BYTES) file.delete()
        }
}

internal fun deleteOrphanedOfflineFiles(directory: File, registeredAudioPaths: Set<String>, now: Long) {
    val suffixes = listOf(".lyrics.json", ".cover.part", ".cover", ".audio", ".part")
    val hash = Regex("[a-f0-9]{64}")
    directory.listFiles { file -> file.isDirectory && hash.matches(file.name) }.orEmpty().forEach { ownerDirectory ->
        ownerDirectory.listFiles().orEmpty().forEach fileLoop@{ file ->
            if (!file.isFile || now - file.lastModified() < LYRIC_CACHE_MAX_AGE_MS) return@fileLoop
            val suffix = suffixes.firstOrNull { file.name.endsWith(it) } ?: return@fileLoop
            val id = file.name.removeSuffix(suffix)
            if (hash.matches(id) && File(ownerDirectory, "$id.audio").absolutePath !in registeredAudioPaths) {
                file.delete()
            }
        }
    }
}
