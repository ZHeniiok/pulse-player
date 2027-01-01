package com.pulse.player.lyrics

import android.util.AtomicFile
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.MessageDigest

internal object LyricsOverrideStore {
    const val MAX_OVERRIDE_BYTES = 1024 * 1024
    private const val UTF8_BOM = '\uFEFF'

    internal fun fileFor(dir: File, trackId: String): File {
        require(trackId.isNotBlank()) { "Track ID must not be blank" }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(trackId.toByteArray(Charsets.UTF_8))
        val hex = buildString(digest.size * 2) {
            for (byte in digest) {
                val value = byte.toInt() and 0xFF
                append("0123456789abcdef"[value ushr 4])
                append("0123456789abcdef"[value and 0x0F])
            }
        }
        return File(dir, "override-$hex.lrc")
    }

    internal fun normalizeLrcBytes(bytes: ByteArray): Result<String> {
        if (bytes.size > MAX_OVERRIDE_BYTES) {
            return Result.failure(IllegalArgumentException("Lyrics override exceeds 1 MiB limit"))
        }
        val offset = if (
            bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) 3 else 0

        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)

        return runCatching {
            val decoded = decoder.decode(ByteBuffer.wrap(bytes, offset, bytes.size - offset)).toString()
            if (decoded.startsWith(UTF8_BOM)) decoded.substring(1) else decoded
        }
    }

    internal fun validateTimedLrc(rawText: String): Result<Lyrics> {
        val text = if (rawText.startsWith(UTF8_BOM)) rawText.substring(1) else rawText
        val byteLength = text.toByteArray(Charsets.UTF_8).size
        if (byteLength > MAX_OVERRIDE_BYTES) {
            return Result.failure(IllegalArgumentException("Lyrics override exceeds 1 MiB limit"))
        }
        val parsed = parseLines(text)
        if (!parsed.timed || parsed.lines.none { it.time >= 0 && it.text.isNotEmpty() }) {
            return Result.failure(IllegalArgumentException("Lyrics override must contain valid timed LRC lines"))
        }
        return Result.success(parsed)
    }

    fun save(dir: File, trackId: String, rawText: String): Result<Lyrics> {
        val text = if (rawText.startsWith(UTF8_BOM)) rawText.substring(1) else rawText
        return saveBytes(dir, trackId, text.toByteArray(Charsets.UTF_8))
    }

    fun saveBytes(dir: File, trackId: String, rawBytes: ByteArray): Result<Lyrics> {
        if (trackId.isBlank()) {
            return Result.failure(IllegalArgumentException("Track ID must not be blank"))
        }
        val normalized = normalizeLrcBytes(rawBytes).getOrElse { return Result.failure(it) }
        val validated = validateTimedLrc(normalized).getOrElse { return Result.failure(it) }
        val payload = normalized.toByteArray(Charsets.UTF_8)

        return runCatching {
            if (!dir.exists() && !dir.mkdirs()) {
                error("Could not create lyrics override directory")
            }
            val atomicFile = AtomicFile(fileFor(dir, trackId))
            var stream: FileOutputStream? = null
            try {
                stream = atomicFile.startWrite()
                stream.write(payload)
                stream.flush()
                atomicFile.finishWrite(stream)
            } catch (e: Exception) {
                if (stream != null) atomicFile.failWrite(stream)
                throw e
            }
            validated
        }
    }

    fun load(dir: File, trackId: String): Lyrics? {
        if (trackId.isBlank()) return null
        val target = fileFor(dir, trackId)
        if (!target.isFile) return null
        return runCatching {
            val atomicFile = AtomicFile(target)
            val bytes = atomicFile.openRead().use { readBounded(it, MAX_OVERRIDE_BYTES) } ?: return null
            val text = normalizeLrcBytes(bytes).getOrNull() ?: return null
            validateTimedLrc(text).getOrNull()
        }.getOrNull()
    }

    fun remove(dir: File, trackId: String): Boolean {
        if (trackId.isBlank()) return false
        val target = fileFor(dir, trackId)
        val existed = target.exists() || File("${target.path}.bak").exists()
        AtomicFile(target).delete()
        return existed
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) return null
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }
}
