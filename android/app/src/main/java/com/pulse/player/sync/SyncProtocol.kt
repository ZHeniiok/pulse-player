package com.pulse.player.sync

import com.pulse.player.data.Track
import com.pulse.player.data.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.TimeUnit

@Serializable
internal data class RemoteTrackDto(
    val id: String,
    val title: String = "",
    val artist: String = "",
    val source: String = "LOCAL",
    val durationMs: Long = 0L,
    val addedAt: Long = 0L,
    val isFavorite: Boolean = false,
    val originalUrl: String = "",
    val hasArtwork: Boolean = false,
    val favoriteRevision: Long = 0L,
    val metadataRevision: Long = 0L,
    val deletedAt: Long = 0L
)

@Serializable
internal data class RemoteTracksResponse(
    val syncVersion: Int = 0,
    val tracks: List<RemoteTrackDto> = emptyList()
)

@Serializable
internal data class UploadMetaDto(
    val id: String,
    val title: String,
    val artist: String,
    val source: String,
    val durationMs: Long,
    val addedAt: Long,
    val isFavorite: Boolean,
    val originalUrl: String,
    val favoriteRevision: Long,
    val metadataRevision: Long
)

@Serializable
internal data class PatchSyncRequestDto(
    val expectedFavoriteRevision: Long,
    val expectedMetadataRevision: Long,
    val isFavorite: Boolean,
    val favoriteRevision: Long,
    val title: String,
    val artist: String,
    val metadataRevision: Long
)

internal object SyncUrlPolicy {
    fun normalizeAndValidate(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("Server address is required")
        }

        val schemeSepIdx = trimmed.indexOf("://")
        val candidate = if (schemeSepIdx >= 0) {
            val scheme = trimmed.substring(0, schemeSepIdx).lowercase()
            if (scheme != "http" && scheme != "https") {
                throw IllegalArgumentException("Unsupported server URL scheme: $scheme")
            }
            trimmed
        } else {
            // Only explicit http:// is permitted (for trusted LAN legacy); bare hosts default to https://
            "https://$trimmed"
        }

        val parsed = candidate.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("Invalid server URL")

        if (parsed.username.isNotEmpty() || parsed.password.isNotEmpty()) {
            throw IllegalArgumentException("Credentials in server URL are not allowed")
        }
        if (parsed.query != null || parsed.fragment != null) {
            throw IllegalArgumentException("Server URL must not contain query or fragment")
        }

        if (parsed.scheme == "http" && !isTrustedLanHost(parsed.host)) {
            throw IllegalArgumentException("HTTP is only allowed for trusted LAN addresses; use HTTPS")
        }

        return parsed.toString().trimEnd('/')
    }

    fun isTrustedLanHost(host: String): Boolean {
        val normalized = host.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (normalized.isEmpty()) return false
        if (normalized == "localhost") return true

        if (normalized.endsWith(".local")) {
            val prefix = normalized.removeSuffix(".local")
            return prefix.isNotEmpty() &&
                !prefix.startsWith(".") &&
                !prefix.endsWith(".") &&
                !prefix.contains("..") &&
                prefix.all { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '.' }
        }

        parseIpv4Bytes(normalized)?.let { bytes ->
            return isPrivateOrLoopbackIpv4(bytes)
        }

        if (normalized.contains(':')) {
            val bytes = parseIpv6Bytes(normalized) ?: return false
            return isPrivateOrLoopbackIpv6(bytes)
        }

        return false
    }

    private fun parseIpv4Bytes(host: String): ByteArray? {
        val parts = host.split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for (i in 0 until 4) {
            val p = parts[i]
            if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return null
            val v = p.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v.toByte()
        }
        return out
    }

    private fun isPrivateOrLoopbackIpv4(bytes: ByteArray): Boolean {
        val a = bytes[0].toInt() and 0xFF
        val b = bytes[1].toInt() and 0xFF
        return when {
            a == 127 -> true
            a == 10 -> true
            a == 172 && b in 16..31 -> true
            a == 192 && b == 168 -> true
            else -> false
        }
    }

    private fun parseIpv6Bytes(host: String): ByteArray? {
        if (host.contains('%')) return null
        val doubleColonIdx = host.indexOf("::")
        if (doubleColonIdx != -1 && host.indexOf("::", doubleColonIdx + 2) != -1) {
            return null
        }

        val leftParts = if (doubleColonIdx == -1) {
            host.split(':')
        } else {
            val left = host.substring(0, doubleColonIdx)
            if (left.isEmpty()) emptyList() else left.split(':')
        }
        val rightParts = if (doubleColonIdx == -1) {
            emptyList()
        } else {
            val right = host.substring(doubleColonIdx + 2)
            if (right.isEmpty()) emptyList() else right.split(':')
        }

        fun expandGroup(parts: List<String>, allowTrailingIpv4: Boolean): List<Int>? {
            val out = mutableListOf<Int>()
            for (i in parts.indices) {
                val part = parts[i]
                if (allowTrailingIpv4 && i == parts.lastIndex && part.contains('.')) {
                    val v4 = parseIpv4Bytes(part) ?: return null
                    out.add(((v4[0].toInt() and 0xFF) shl 8) or (v4[1].toInt() and 0xFF))
                    out.add(((v4[2].toInt() and 0xFF) shl 8) or (v4[3].toInt() and 0xFF))
                } else {
                    if (part.isEmpty() || part.length > 4) return null
                    val v = part.toIntOrNull(16) ?: return null
                    if (v !in 0..0xFFFF) return null
                    out.add(v)
                }
            }
            return out
        }

        val leftHextets = expandGroup(leftParts, doubleColonIdx == -1) ?: return null
        val rightHextets = expandGroup(rightParts, true) ?: return null

        val allHextets = if (doubleColonIdx == -1) {
            if (leftHextets.size != 8) return null
            leftHextets
        } else {
            val missing = 8 - (leftHextets.size + rightHextets.size)
            if (missing < 1) return null
            leftHextets + List(missing) { 0 } + rightHextets
        }

        val bytes = ByteArray(16)
        for (i in 0 until 8) {
            bytes[i * 2] = ((allHextets[i] ushr 8) and 0xFF).toByte()
            bytes[i * 2 + 1] = (allHextets[i] and 0xFF).toByte()
        }
        return bytes
    }

    private fun isPrivateOrLoopbackIpv6(bytes: ByteArray): Boolean {
        // ::1 loopback
        val isLoopback = (0 until 15).all { bytes[it].toInt() == 0 } && (bytes[15].toInt() and 0xFF) == 1
        if (isLoopback) return true

        // ::ffff:a.b.c.d IPv4-mapped IPv6
        val isV4Mapped = (0 until 10).all { bytes[it].toInt() == 0 } &&
            (bytes[10].toInt() and 0xFF) == 0xFF &&
            (bytes[11].toInt() and 0xFF) == 0xFF
        if (isV4Mapped) {
            return isPrivateOrLoopbackIpv4(bytes.copyOfRange(12, 16))
        }

        val b0 = bytes[0].toInt() and 0xFF
        val b1 = bytes[1].toInt() and 0xFF
        // fc00::/7 (Unique Local Addresses)
        if ((b0 and 0xFE) == 0xFC) return true
        // fe80::/10 (Link-Local)
        if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true

        return false
    }
}

internal object SafeTrackId {
    private val PATTERN = Regex("^[A-Za-z0-9_-]{1,128}$")

    fun isValid(id: String): Boolean = PATTERN.matches(id)

    fun requireValid(id: String): String {
        if (!isValid(id)) {
            throw IllegalArgumentException("Unsafe track ID rejected")
        }
        return id
    }
}

internal object SyncFileStorage {
    private val SAFE_EXT = Regex("^[a-z0-9]{1,8}$")

    fun audioExtensionForContentType(contentType: String?): String {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        return when (mime) {
            "audio/mpeg", "audio/mp3" -> "mp3"
            "audio/ogg", "application/ogg" -> "ogg"
            "audio/flac" -> "flac"
            "audio/wav", "audio/x-wav" -> "wav"
            "audio/webm" -> "webm"
            "audio/aac" -> "aac"
            else -> "m4a"
        }
    }

    fun artworkExtensionForContentType(contentType: String?): String {
        val mime = contentType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
        return when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
    }

    fun writeStreamToUniqueFile(
        targetDir: File,
        safeId: String,
        extension: String,
        input: InputStream
    ): File {
        SafeTrackId.requireValid(safeId)
        val ext = extension.lowercase()
        if (!SAFE_EXT.matches(ext)) {
            throw IllegalArgumentException("Unsafe file extension: $extension")
        }

        targetDir.mkdirs()
        val canonicalDir = targetDir.canonicalFile
        val tempFile = File.createTempFile(".sync-$safeId-", ".tmp", canonicalDir)

        try {
            var totalBytes = 0L
            FileOutputStream(tempFile).use { fos ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    if (read > 0) {
                        fos.write(buffer, 0, read)
                        totalBytes += read
                    }
                }
                fos.flush()
                fos.fd.sync()
            }

            if (totalBytes <= 0L) {
                throw IOException("Empty media stream for $safeId")
            }

            val tempPath = tempFile.toPath()
            for (attempt in 0..1000) {
                val candidateName = when {
                    attempt == 0 -> "$safeId.$ext"
                    attempt < 1000 -> "$safeId-$attempt.$ext"
                    else -> "$safeId-${UUID.randomUUID().toString().replace("-", "").take(12)}.$ext"
                }
                val candidate = File(canonicalDir, candidateName)
                if (candidate.canonicalFile.parentFile != canonicalDir) {
                    throw IOException("Resolved path escapes target directory")
                }
                if (candidate.exists()) continue

                val candidatePath = candidate.toPath()
                val placed = try {
                    // Kernel-atomic non-overwriting link on POSIX/NTFS; removes temp afterward
                    Files.createLink(candidatePath, tempPath)
                    Files.deleteIfExists(tempPath)
                    true
                } catch (_: FileAlreadyExistsException) {
                    false
                } catch (_: UnsupportedOperationException) {
                    moveWithoutOverwrite(tempPath, candidatePath)
                } catch (_: IOException) {
                    if (candidate.exists()) {
                        false
                    } else {
                        moveWithoutOverwrite(tempPath, candidatePath)
                    }
                }

                if (placed) {
                    return candidate
                }
            }
            throw IOException("Could not allocate unique filename for $safeId")
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            throw t
        }
    }

    private fun moveWithoutOverwrite(tempPath: java.nio.file.Path, candidatePath: java.nio.file.Path): Boolean {
        return try {
            Files.move(tempPath, candidatePath)
            true
        } catch (_: FileAlreadyExistsException) {
            false
        }
    }
}

internal data class SharedTrackMergePlan(
    val mergedLocal: Track,
    val localNeedsUpdate: Boolean,
    val remotePatch: PatchSyncRequestDto?,
    val remoteNeedsUpdate: Boolean
)

internal object SyncConflictResolver {
    fun planSharedTrackMerge(local: Track, remote: RemoteTrackDto): SharedTrackMergePlan {
        val localFavRev = local.favoriteRevision.coerceAtLeast(0L)
        val remoteFavRev = remote.favoriteRevision.coerceAtLeast(0L)
        val localMetaRev = local.metadataRevision.coerceAtLeast(0L)
        val remoteMetaRev = remote.metadataRevision.coerceAtLeast(0L)

        val localFavTarget: Boolean
        val localFavRevTarget: Long
        val remoteFavTarget: Boolean
        val remoteFavRevTarget: Long

        when {
            localFavRev > remoteFavRev -> {
                localFavTarget = local.isFavorite
                localFavRevTarget = localFavRev
                remoteFavTarget = local.isFavorite
                remoteFavRevTarget = localFavRev
            }
            remoteFavRev > localFavRev -> {
                localFavTarget = remote.isFavorite
                localFavRevTarget = remoteFavRev
                remoteFavTarget = remote.isFavorite
                remoteFavRevTarget = remoteFavRev
            }
            local.isFavorite != remote.isFavorite -> {
                // Equal revision conflict (including initial legacy 0 == 0): OR to protect favorites and bump revision
                val protectedFav = local.isFavorite || remote.isFavorite
                val bumpedRev = localFavRev + 1L
                localFavTarget = protectedFav
                localFavRevTarget = bumpedRev
                remoteFavTarget = protectedFav
                remoteFavRevTarget = bumpedRev
            }
            else -> {
                localFavTarget = local.isFavorite
                localFavRevTarget = localFavRev
                remoteFavTarget = remote.isFavorite
                remoteFavRevTarget = remoteFavRev
            }
        }

        val localTitleTarget: String
        val localArtistTarget: String
        val localMetaRevTarget: Long
        val remoteTitleTarget: String
        val remoteArtistTarget: String
        val remoteMetaRevTarget: Long

        when {
            localMetaRev > remoteMetaRev -> {
                localTitleTarget = local.title
                localArtistTarget = local.artist
                localMetaRevTarget = localMetaRev
                remoteTitleTarget = local.title
                remoteArtistTarget = local.artist
                remoteMetaRevTarget = localMetaRev
            }
            remoteMetaRev > localMetaRev -> {
                localTitleTarget = remote.title.ifBlank { local.title }
                localArtistTarget = remote.artist
                localMetaRevTarget = remoteMetaRev
                remoteTitleTarget = remote.title
                remoteArtistTarget = remote.artist
                remoteMetaRevTarget = remoteMetaRev
            }
            else -> {
                // Metadata revision ties preserve each side's existing metadata
                localTitleTarget = local.title
                localArtistTarget = local.artist
                localMetaRevTarget = localMetaRev
                remoteTitleTarget = remote.title
                remoteArtistTarget = remote.artist
                remoteMetaRevTarget = remoteMetaRev
            }
        }

        val mergedLocal = local.copy(
            title = localTitleTarget,
            artist = localArtistTarget,
            isFavorite = localFavTarget,
            favoriteRevision = localFavRevTarget,
            metadataRevision = localMetaRevTarget
        )
        val localNeedsUpdate = mergedLocal != local

        val remoteNeedsUpdate =
            remoteFavTarget != remote.isFavorite ||
                remoteFavRevTarget != remoteFavRev ||
                remoteTitleTarget != remote.title ||
                remoteArtistTarget != remote.artist ||
                remoteMetaRevTarget != remoteMetaRev

        val remotePatch = if (remoteNeedsUpdate) {
            PatchSyncRequestDto(
                expectedFavoriteRevision = remoteFavRev,
                expectedMetadataRevision = remoteMetaRev,
                isFavorite = remoteFavTarget,
                favoriteRevision = remoteFavRevTarget,
                title = remoteTitleTarget,
                artist = remoteArtistTarget,
                metadataRevision = remoteMetaRevTarget
            )
        } else {
            null
        }

        return SharedTrackMergePlan(
            mergedLocal = mergedLocal,
            localNeedsUpdate = localNeedsUpdate,
            remotePatch = remotePatch,
            remoteNeedsUpdate = remoteNeedsUpdate
        )
    }
}

internal interface SyncTrackStore {
    val audioDir: File
    val artworkDir: File
    fun allTracks(): List<Track>
    suspend fun addTrack(track: Track)
    suspend fun mergeSynced(expected: Track, merged: Track): Boolean
}

internal data class SyncReport(
    val uploaded: Int = 0,
    val downloaded: Int = 0,
    val mergedLocal: Int = 0,
    val patchedRemote: Int = 0,
    val skippedTombstones: Int = 0,
    val conflicts: List<String> = emptyList(),
    val errors: List<String> = emptyList()
) {
    val hasIssues: Boolean get() = conflicts.isNotEmpty() || errors.isNotEmpty()
}

internal class PulseSyncEngine(
    private val store: SyncTrackStore,
    private val client: OkHttpClient = createSyncHttpClient()
) {
    class SyncAlreadyInProgressException : IllegalStateException("Sync already in progress")

    class UnsupportedSyncVersionException(val foundVersion: Int) :
        IllegalStateException("Server sync protocol v$REQUIRED_SYNC_VERSION is required (server reported v$foundVersion)")

    companion object {
        const val REQUIRED_SYNC_VERSION = 2

        fun createSyncHttpClient(): OkHttpClient {
            // Standard OkHttpClient uses system trusted CAs & hostname verification;
            // disable redirects to prevent HTTPS->HTTP downgrade or bearer token leakage.
            return OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }
    }

    private val syncMutex = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun sync(
        rawServerUrl: String,
        token: String,
        onProgress: (String) -> Unit = {}
    ): Result<SyncReport> = withContext(Dispatchers.IO) {
        if (!syncMutex.tryLock()) {
            return@withContext Result.failure(SyncAlreadyInProgressException())
        }
        try {
            if (token.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Missing auth token"))
            }
            val normalizedBase = SyncUrlPolicy.normalizeAndValidate(rawServerUrl)
            val baseHttpUrl = normalizedBase.toHttpUrlOrNull()
                ?: return@withContext Result.failure(IllegalArgumentException("Invalid server URL"))

            runCatching {
                executeV2Sync(baseHttpUrl, token, onProgress)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            syncMutex.unlock()
        }
    }

    private suspend fun executeV2Sync(
        baseHttpUrl: HttpUrl,
        token: String,
        onProgress: (String) -> Unit
    ): SyncReport {
        val remoteResponse = fetchRemoteTracksV2(baseHttpUrl, token)
        if (remoteResponse.syncVersion != REQUIRED_SYNC_VERSION) {
            throw UnsupportedSyncVersionException(remoteResponse.syncVersion)
        }

        val errors = mutableListOf<String>()
        val conflicts = mutableListOf<String>()
        var uploadedCount = 0
        var downloadedCount = 0
        var mergedLocalCount = 0
        var patchedRemoteCount = 0
        var skippedTombstones = 0

        val validRemoteTracks = mutableListOf<RemoteTrackDto>()
        for (dto in remoteResponse.tracks) {
            if (!SafeTrackId.isValid(dto.id)) {
                errors.add("Skipped remote track with unsafe ID")
                continue
            }
            validRemoteTracks.add(dto)
        }

        val localAll = store.allTracks()
        val validLocalTracks = mutableListOf<Track>()
        for (track in localAll) {
            if (!SafeTrackId.isValid(track.id)) {
                errors.add("Skipped local track with unsafe ID")
                continue
            }
            validLocalTracks.add(track)
        }

        val localById = validLocalTracks.associateBy { it.id }
        val remoteSnapshots = validRemoteTracks.associateBy { it.id }.toMutableMap()

        val localTombstoneIds = validLocalTracks.filter { it.deletedAt > 0L }.map { it.id }.toSet()
        val remoteTombstoneIds = validRemoteTracks.filter { it.deletedAt > 0L }.map { it.id }.toSet()
        val tombstonedIds = localTombstoneIds + remoteTombstoneIds

        // Count tombstoned IDs skipped (never propagate deletion or resurrect)
        val allInvolvedIds = (localById.keys + remoteSnapshots.keys)
        for (id in allInvolvedIds) {
            if (id in tombstonedIds) {
                skippedTombstones++
            }
        }

        val activeLocal = validLocalTracks.filter { it.deletedAt == 0L }
        val activeRemote = validRemoteTracks.filter { it.deletedAt == 0L }

        val activeLocalByUrl = activeLocal
            .filter { it.originalUrl.isNotBlank() }
            .groupBy { it.originalUrl.trim() }
        val activeRemoteByUrl = activeRemote
            .filter { it.originalUrl.isNotBlank() }
            .groupBy { it.originalUrl.trim() }

        // 1. Reconcile shared active IDs
        val sharedIds = activeLocal
            .map { it.id }
            .filter { it !in tombstonedIds && it in remoteSnapshots }
        for (id in sharedIds) {
            val local = localById[id] ?: continue
            val remote = remoteSnapshots[id] ?: continue
            if (remote.deletedAt > 0L) continue

            val plan = SyncConflictResolver.planSharedTrackMerge(local, remote)
            if (!plan.remoteNeedsUpdate && !plan.localNeedsUpdate) continue

            if (plan.remoteNeedsUpdate && plan.remotePatch != null) {
                val patchOutcome = runCatching {
                    patchRemoteTrack(baseHttpUrl, token, id, plan.remotePatch)
                }
                val err = patchOutcome.exceptionOrNull()
                if (err != null) {
                    errors.add("PATCH failed for ${local.title}: ${err.message ?: "network error"}")
                    continue
                }
                val code = patchOutcome.getOrThrow()
                when {
                    code in 200..299 -> {
                        patchedRemoteCount++
                        remoteSnapshots[id] = remote.copy(
                            isFavorite = plan.remotePatch.isFavorite,
                            favoriteRevision = plan.remotePatch.favoriteRevision,
                            title = plan.remotePatch.title,
                            artist = plan.remotePatch.artist,
                            metadataRevision = plan.remotePatch.metadataRevision
                        )
                    }
                    code == 409 -> {
                        conflicts.add("Sync conflict (409) for ${local.title}")
                        continue
                    }
                    else -> {
                        errors.add("PATCH failed for ${local.title} (HTTP $code)")
                        continue
                    }
                }
            }

            if (plan.localNeedsUpdate) {
                val applied = store.mergeSynced(local, plan.mergedLocal)
                if (applied) {
                    mergedLocalCount++
                } else {
                    conflicts.add("Local track changed concurrently during sync: ${local.title}")
                }
            }
        }

        val reconciledDupPairs = mutableSetOf<Pair<String, String>>()

        suspend fun reconcileDuplicateUrlPair(localTrack: Track, remoteDto: RemoteTrackDto) {
            val pair = localTrack.id to remoteDto.id
            if (!reconciledDupPairs.add(pair)) return

            conflicts.add("Duplicate URL skipped: ${localTrack.title} (${localTrack.id} vs ${remoteDto.id})")

            val currentLocal = store.allTracks()
                .firstOrNull { it.id == localTrack.id && it.deletedAt == 0L }
                ?: localTrack
            val currentRemote = remoteSnapshots[remoteDto.id] ?: remoteDto

            if (currentRemote.isFavorite && !currentLocal.isFavorite) {
                val bumpedRev = maxOf(
                    currentLocal.favoriteRevision.coerceAtLeast(0L),
                    currentRemote.favoriteRevision.coerceAtLeast(0L)
                ) + 1L
                val merged = currentLocal.copy(isFavorite = true, favoriteRevision = bumpedRev)
                if (store.mergeSynced(currentLocal, merged)) {
                    mergedLocalCount++
                } else {
                    errors.add("Could not preserve favorite locally for duplicate ${currentLocal.title}")
                }
            } else if (currentLocal.isFavorite && !currentRemote.isFavorite) {
                val expectedFavRev = currentRemote.favoriteRevision.coerceAtLeast(0L)
                val expectedMetaRev = currentRemote.metadataRevision.coerceAtLeast(0L)
                val bumpedRev = maxOf(
                    expectedFavRev,
                    currentLocal.favoriteRevision.coerceAtLeast(0L)
                ) + 1L
                val patch = PatchSyncRequestDto(
                    expectedFavoriteRevision = expectedFavRev,
                    expectedMetadataRevision = expectedMetaRev,
                    isFavorite = true,
                    favoriteRevision = bumpedRev,
                    title = currentRemote.title,
                    artist = currentRemote.artist,
                    metadataRevision = expectedMetaRev
                )
                val code = runCatching {
                    patchRemoteTrack(baseHttpUrl, token, currentRemote.id, patch)
                }.getOrElse { err ->
                    errors.add("Could not preserve favorite on PC for duplicate ${currentRemote.title}: ${err.message ?: "network error"}")
                    return
                }
                when {
                    code in 200..299 -> {
                        patchedRemoteCount++
                        remoteSnapshots[currentRemote.id] = currentRemote.copy(
                            isFavorite = true,
                            favoriteRevision = bumpedRev
                        )
                    }
                    code == 409 -> conflicts.add("Conflict (409) preserving favorite on duplicate ${currentRemote.title}")
                    else -> errors.add("Failed preserving favorite on duplicate ${currentRemote.title} (HTTP $code)")
                }
            }
        }

        // 2. Upload local-only active tracks (Phone -> PC)
        val toUpload = activeLocal.filter { it.id !in tombstonedIds && it.id !in remoteSnapshots }
        toUpload.forEachIndexed { idx, track ->
            val trimmedUrl = track.originalUrl.trim()
            val urlMatches = if (trimmedUrl.isNotEmpty()) {
                activeRemoteByUrl[trimmedUrl].orEmpty().filter { it.id != track.id }
            } else {
                emptyList()
            }
            if (urlMatches.isNotEmpty()) {
                for (remoteDup in urlMatches) {
                    reconcileDuplicateUrlPair(track, remoteDup)
                }
                return@forEachIndexed
            }

            onProgress("upload:${idx + 1}/${toUpload.size}:${track.title}")
            runCatching {
                uploadTrack(baseHttpUrl, token, track)
            }.onSuccess { statusCode ->
                if (statusCode in 200..299) {
                    uploadedCount++
                } else {
                    errors.add("Upload failed for ${track.title} (HTTP $statusCode)")
                }
            }.onFailure { err ->
                errors.add("Upload failed for ${track.title}: ${err.message ?: "error"}")
            }
        }

        // 3. Download remote-only active tracks (PC -> Phone)
        val toDownload = activeRemote.filter { it.id !in tombstonedIds && it.id !in localById }
        toDownload.forEachIndexed { idx, dto ->
            val trimmedUrl = dto.originalUrl.trim()
            val urlMatches = if (trimmedUrl.isNotEmpty()) {
                activeLocalByUrl[trimmedUrl].orEmpty().filter { it.id != dto.id }
            } else {
                emptyList()
            }
            if (urlMatches.isNotEmpty()) {
                for (localDup in urlMatches) {
                    reconcileDuplicateUrlPair(localDup, dto)
                }
                return@forEachIndexed
            }

            onProgress("download:${idx + 1}/${toDownload.size}:${dto.title}")
            runCatching {
                downloadTrack(baseHttpUrl, token, dto)
            }.onSuccess { outcome ->
                when (outcome) {
                    DownloadOutcome.DOWNLOADED -> downloadedCount++
                    DownloadOutcome.REJECTED_DUPLICATE_ID -> {
                        conflicts.add("Skipped download for ${dto.title}: track ID already exists locally")
                    }
                }
            }.onFailure { err ->
                errors.add("Download failed for ${dto.title}: ${err.message ?: "error"}")
            }
        }

        return SyncReport(
            uploaded = uploadedCount,
            downloaded = downloadedCount,
            mergedLocal = mergedLocalCount,
            patchedRemote = patchedRemoteCount,
            skippedTombstones = skippedTombstones,
            conflicts = conflicts,
            errors = errors
        )
    }

    private enum class DownloadOutcome {
        DOWNLOADED,
        REJECTED_DUPLICATE_ID
    }

    private fun fetchRemoteTracksV2(baseHttpUrl: HttpUrl, token: String): RemoteTracksResponse {
        val url = baseHttpUrl.newBuilder()
            .addPathSegments("api/tracks")
            .addQueryParameter("includeDeleted", "1")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Server error (${resp.code})")
            }
            val body = resp.body?.string().orEmpty()
            return json.decodeFromString(RemoteTracksResponse.serializer(), body)
        }
    }

    private fun patchRemoteTrack(
        baseHttpUrl: HttpUrl,
        token: String,
        trackId: String,
        payload: PatchSyncRequestDto
    ): Int {
        val safeId = SafeTrackId.requireValid(trackId)
        val url = baseHttpUrl.newBuilder()
            .addPathSegments("api/tracks")
            .addPathSegment(safeId)
            .addPathSegment("sync")
            .build()
        val bodyJson = json.encodeToString(payload)
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .patch(bodyJson.toRequestBody(jsonMediaType))
            .build()
        return client.newCall(req).execute().use { it.code }
    }

    private fun uploadTrack(baseHttpUrl: HttpUrl, token: String, track: Track): Int {
        SafeTrackId.requireValid(track.id)
        val audioFile = File(track.audioPath)
        if (!audioFile.exists() || !audioFile.isFile) {
            throw IOException("Local audio file missing")
        }

        val metaJson = json.encodeToString(
            UploadMetaDto(
                id = track.id,
                title = track.title,
                artist = track.artist,
                source = track.source.name,
                durationMs = track.durationMs,
                addedAt = track.addedAt,
                isFavorite = track.isFavorite,
                originalUrl = track.originalUrl,
                favoriteRevision = track.favoriteRevision.coerceAtLeast(0L),
                metadataRevision = track.metadataRevision.coerceAtLeast(0L)
            )
        )

        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("meta", metaJson)
            .addFormDataPart(
                "audio",
                audioFile.name,
                audioFile.asRequestBody("audio/mp4".toMediaType())
            )

        track.artworkPath?.let { artPath ->
            val artFile = File(artPath)
            if (artFile.exists() && artFile.isFile) {
                multipart.addFormDataPart(
                    "artwork",
                    artFile.name,
                    artFile.asRequestBody("image/jpeg".toMediaType())
                )
            }
        }

        val url = baseHttpUrl.newBuilder()
            .addPathSegments("api/sync/upload")
            .build()
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .post(multipart.build())
            .build()

        return client.newCall(req).execute().use { it.code }
    }

    private suspend fun downloadTrack(
        baseHttpUrl: HttpUrl,
        token: String,
        dto: RemoteTrackDto
    ): DownloadOutcome {
        val safeId = SafeTrackId.requireValid(dto.id)
        val audioUrl = baseHttpUrl.newBuilder()
            .addPathSegments("api/tracks")
            .addPathSegment(safeId)
            .addPathSegment("audio")
            .build()
        val audioReq = Request.Builder()
            .url(audioUrl)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        val audioFile: File = client.newCall(audioReq).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IOException("Audio HTTP ${resp.code}")
            }
            val body = resp.body ?: throw IOException("Empty audio response")
            val ext = SyncFileStorage.audioExtensionForContentType(resp.header("Content-Type"))
            body.byteStream().use { stream ->
                SyncFileStorage.writeStreamToUniqueFile(store.audioDir, safeId, ext, stream)
            }
        }

        var artworkFile: File? = null
        if (dto.hasArtwork) {
            val artUrl = baseHttpUrl.newBuilder()
                .addPathSegments("api/tracks")
                .addPathSegment(safeId)
                .addPathSegment("artwork")
                .build()
            val artReq = Request.Builder()
                .url(artUrl)
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            runCatching {
                client.newCall(artReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body
                        if (body != null) {
                            val ext = SyncFileStorage.artworkExtensionForContentType(resp.header("Content-Type"))
                            artworkFile = body.byteStream().use { stream ->
                                SyncFileStorage.writeStreamToUniqueFile(store.artworkDir, safeId, ext, stream)
                            }
                        }
                    }
                }
            }
        }

        val source = runCatching { TrackSource.valueOf(dto.source) }.getOrDefault(TrackSource.LOCAL)
        val newTrack = Track(
            id = safeId,
            title = dto.title,
            artist = dto.artist,
            source = source,
            audioPath = audioFile.absolutePath,
            artworkPath = artworkFile?.absolutePath,
            durationMs = dto.durationMs,
            addedAt = if (dto.addedAt > 0L) dto.addedAt else System.currentTimeMillis(),
            isFavorite = dto.isFavorite,
            originalUrl = dto.originalUrl,
            favoriteRevision = dto.favoriteRevision.coerceAtLeast(0L),
            metadataRevision = dto.metadataRevision.coerceAtLeast(0L),
            deletedAt = 0L
        )

        store.addTrack(newTrack)

        val persisted = store.allTracks().firstOrNull { it.id == safeId }
        if (persisted == null || persisted.audioPath != audioFile.absolutePath) {
            // Repository rejected duplicate ID; remove only the fresh files we just created
            runCatching { audioFile.delete() }
            artworkFile?.let { art -> runCatching { art.delete() } }
            return DownloadOutcome.REJECTED_DUPLICATE_ID
        }

        return DownloadOutcome.DOWNLOADED
    }
}
