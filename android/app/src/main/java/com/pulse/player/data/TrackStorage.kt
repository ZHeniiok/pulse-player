package com.pulse.player.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class TrackStorageException(
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

data class TrackLoadResult(
    val tracks: List<Track>,
    val warning: Throwable? = null,
    val isReadOnly: Boolean = false
)

class TrackStorage(
    private val filesDir: File,
    private val fileSyncer: (File) -> Unit = ::syncFile
) {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val indexFile: File = File(filesDir, INDEX_FILE_NAME)
    val backupFile: File = File(filesDir, BACKUP_FILE_NAME)
    val preUpgradeSnapshotFile: File = File(filesDir, PRE_UPGRADE_SNAPSHOT_NAME)

    private val lock: Any = lockForDir(filesDir)

    fun loadInitial(): List<Track> = synchronized(lock) {
        val outcome = loadInitialWithStatus()
        if (outcome.warning != null) {
            throw outcome.warning
        }
        outcome.tracks
    }

    internal fun loadInitialWithStatus(): TrackLoadResult = synchronized(lock) {
        filesDir.mkdirs()

        var primaryTracks: List<Track>? = null
        var primaryBytes: ByteArray? = null
        var primaryError: Throwable? = null

        if (indexFile.exists()) {
            try {
                val rawBytes = indexFile.readBytes()
                primaryTracks = decodeVerified(rawBytes, indexFile.name)
                primaryBytes = rawBytes
            } catch (e: Throwable) {
                primaryError = e
            }
        }

        var backupTracks: List<Track>? = null
        var backupError: Throwable? = null
        if (backupFile.exists()) {
            try {
                backupTracks = decodeVerified(backupFile.readBytes(), backupFile.name)
            } catch (e: Throwable) {
                backupError = e
            }
        }

        var snapshotTracks: List<Track>? = null
        var snapshotError: Throwable? = null
        if (preUpgradeSnapshotFile.exists()) {
            try {
                snapshotTracks = decodeVerified(preUpgradeSnapshotFile.readBytes(), preUpgradeSnapshotFile.name)
            } catch (e: Throwable) {
                snapshotError = e
            }
        }

        if (primaryTracks != null && primaryBytes != null) {
            var snapshotCreateError: Throwable? = null
            if (!preUpgradeSnapshotFile.exists() && isLegacyPayload(primaryBytes)) {
                try {
                    writeAtomicVerified(
                        target = preUpgradeSnapshotFile,
                        bytes = primaryBytes,
                        verifyTracks = true
                    )
                } catch (e: Throwable) {
                    snapshotCreateError = e
                }
            }

            val warning = backupError ?: snapshotError ?: snapshotCreateError
            val isReadOnly = (backupError != null || snapshotError != null)
            return TrackLoadResult(
                tracks = sortTracks(primaryTracks),
                warning = warning,
                isReadOnly = isReadOnly
            )
        }

        if (primaryError != null) {
            val fallbackTracks = backupTracks ?: snapshotTracks
            if (fallbackTracks != null) {
                return TrackLoadResult(
                    tracks = sortTracks(fallbackTracks),
                    warning = primaryError,
                    isReadOnly = true
                )
            }
            throw primaryError
        }

        // Primary does not exist
        if (backupTracks != null) {
            val warning = snapshotError
            return TrackLoadResult(
                tracks = sortTracks(backupTracks),
                warning = warning,
                isReadOnly = snapshotError != null
            )
        }

        if (backupError != null) {
            if (snapshotTracks != null) {
                return TrackLoadResult(
                    tracks = sortTracks(snapshotTracks),
                    warning = backupError,
                    isReadOnly = true
                )
            }
            throw backupError
        }

        // Both primary and backup are absent
        if (snapshotTracks != null) {
            return TrackLoadResult(
                tracks = sortTracks(snapshotTracks),
                warning = TrackStorageException(
                    "Primary and backup track files are absent; opened ${preUpgradeSnapshotFile.name} read-only"
                ),
                isReadOnly = true
            )
        }

        if (snapshotError != null) {
            throw snapshotError
        }

        return TrackLoadResult(
            tracks = emptyList(),
            warning = null,
            isReadOnly = false
        )
    }

    fun <R> update(
        transform: (current: List<Track>) -> Pair<List<Track>?, R>
    ): Pair<List<Track>, R> = synchronized(lock) {
        filesDir.mkdirs()

        // 1. Read and verify current primary state (never overwrite damaged primary!)
        val existingPrimaryBytes: ByteArray? = if (indexFile.exists()) {
            indexFile.readBytes()
        } else {
            null
        }

        // Verify existing backup and pre-upgrade snapshot are NOT damaged before allowing any writes
        val existingBackupBytes: ByteArray? = if (backupFile.exists()) {
            val bytes = backupFile.readBytes()
            decodeVerified(bytes, backupFile.name)
            bytes
        } else {
            null
        }

        if (preUpgradeSnapshotFile.exists()) {
            val snapshotBytes = preUpgradeSnapshotFile.readBytes()
            decodeVerified(snapshotBytes, preUpgradeSnapshotFile.name)
            if (existingPrimaryBytes == null && existingBackupBytes == null) {
                throw TrackStorageException(
                    "Storage is read-only: primary and backup are absent while ${preUpgradeSnapshotFile.name} exists"
                )
            }
        }

        val currentTracks: List<Track> = if (existingPrimaryBytes != null) {
            sortTracks(decodeVerified(existingPrimaryBytes, indexFile.name))
        } else if (existingBackupBytes != null) {
            sortTracks(decodeVerified(existingBackupBytes, backupFile.name))
        } else {
            emptyList()
        }

        // 2. Protect pre-upgrade snapshot if not yet created and primary is legacy
        if (existingPrimaryBytes != null &&
            !preUpgradeSnapshotFile.exists() &&
            isLegacyPayload(existingPrimaryBytes)
        ) {
            writeAtomicVerified(
                target = preUpgradeSnapshotFile,
                bytes = existingPrimaryBytes,
                verifyTracks = true
            )
        }

        // 3. Apply caller's domain transformation
        val (proposedNext, result) = transform(currentTracks)
        if (proposedNext == null) {
            return currentTracks to result
        }

        val nextTracks = sortTracks(proposedNext)

        // 4. If we have a verified primary, persist it as the verified previous backup atomically
        if (existingPrimaryBytes != null) {
            writeAtomicVerified(
                target = backupFile,
                bytes = existingPrimaryBytes,
                verifyTracks = true
            )
        }

        // 5. Encode, verify, write temp, fsync, and atomically rename to primary pulse_tracks.json
        val encoded = json.encodeToString(nextTracks).toByteArray(Charsets.UTF_8)
        decodeVerified(encoded, "encoded-next")
        writeAtomicVerified(
            target = indexFile,
            bytes = encoded,
            verifyTracks = true
        )

        return nextTracks to result
    }

    private fun decodeVerified(bytes: ByteArray, label: String): List<Track> {
        val text = try {
            String(bytes, Charsets.UTF_8)
        } catch (e: Exception) {
            throw TrackStorageException("Invalid UTF-8 in $label", e)
        }
        if (text.isBlank()) {
            throw TrackStorageException("Empty or blank track index in $label")
        }
        return try {
            val tracks = json.decodeFromString<List<Track>>(text)
            val ids = HashSet<String>(tracks.size)
            for (t in tracks) {
                if (t.id.isBlank()) {
                    throw TrackStorageException("Blank track id in $label")
                }
                if (!ids.add(t.id)) {
                    throw TrackStorageException("Duplicate track id '${t.id}' in $label")
                }
            }
            tracks
        } catch (e: TrackStorageException) {
            throw e
        } catch (e: Exception) {
            throw TrackStorageException("Corrupted track JSON in $label: ${e.message}", e)
        }
    }

    private fun isLegacyPayload(bytes: ByteArray): Boolean {
        val element = runCatching {
            json.parseToJsonElement(String(bytes, Charsets.UTF_8))
        }.getOrNull() as? JsonArray ?: return false

        // Empty array [] created before upgrade or fresh isn't distinguishable; only snapshot non-empty legacy or array missing any new revision/deletedAt key
        if (element.isEmpty()) return false
        return element.any { item ->
            val obj = item as? JsonObject ?: return@any false
            "favoriteRevision" !in obj || "metadataRevision" !in obj || "deletedAt" !in obj
        }
    }

    private fun writeAtomicVerified(
        target: File,
        bytes: ByteArray,
        verifyTracks: Boolean
    ) {
        val parent = target.parentFile ?: filesDir
        parent.mkdirs()
        val tempFile = File(parent, "${target.name}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(tempFile).use { fos ->
                fos.write(bytes)
                fos.flush()
            }
            fileSyncer(tempFile)

            // Verify written bytes on disk before rename
            val readBack = tempFile.readBytes()
            if (!readBack.contentEquals(bytes)) {
                throw TrackStorageException("Read-back verification mismatch for ${tempFile.name}")
            }
            if (verifyTracks) {
                decodeVerified(readBack, tempFile.name)
            }

            moveAtomically(tempFile, target)
            syncDirectoryBestEffort(parent)
        } catch (e: Throwable) {
            runCatching { tempFile.delete() }
            if (e is TrackStorageException) throw e
            if (e is IOException) throw TrackStorageException("Failed atomic write to ${target.name}: ${e.message}", e)
            throw TrackStorageException("Failed atomic write to ${target.name}", e)
        }
    }

    private fun moveAtomically(source: File, target: File) {
        val srcPath = source.toPath()
        val dstPath = target.toPath()
        Files.move(
            srcPath,
            dstPath,
            StandardCopyOption.REPLACE_EXISTING,
            StandardCopyOption.ATOMIC_MOVE
        )
    }

    companion object {
        const val INDEX_FILE_NAME = "pulse_tracks.json"
        const val BACKUP_FILE_NAME = "pulse_tracks.json.bak"
        const val PRE_UPGRADE_SNAPSHOT_NAME = "pulse_tracks.pre_upgrade.json"

        private val dirLocks = ConcurrentHashMap<String, Any>()

        internal fun lockForDir(dir: File): Any {
            val key = runCatching { dir.canonicalPath }.getOrElse { dir.absolutePath }
            return dirLocks.computeIfAbsent(key) { Any() }
        }

        fun sortTracks(tracks: List<Track>): List<Track> =
            tracks.sortedByDescending { it.addedAt }

        fun syncFile(file: File) {
            RandomAccessFile(file, "rw").use { raf ->
                raf.fd.sync()
            }
        }

        private fun syncDirectoryBestEffort(dir: File) {
            runCatching {
                RandomAccessFile(dir, "r").use { raf ->
                    raf.fd.sync()
                }
            }
        }
    }
}
