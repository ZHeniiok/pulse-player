package com.pulse.player.recognition

import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AudDTest {
    @Test fun recognizesTrackAndPreservesUnicode() {
        val body = """{"status":"success","result":{"title":" Літо ","artist":"A & Б","album":"Extra"}}"""
        assertEquals(Recognition.Match("Літо", "A & Б"), parseResponse(200, body))
    }

    @Test fun loadsAlbumArtWithoutLosingTheMatch() {
        fun match(data: String) = parseResponse(200,
            """{"status":"success","result":{"title":"A","artist":"B",$data}}""") as Recognition.Match
        assertEquals("https://i.scdn.co/image/a", match(
            """"spotify":{"album":{"images":[{"url":"https://i.scdn.co/image/a"}]}}""").cover)
        assertEquals("https://is1.mzstatic.com/512x512.jpg", match(
            """"apple_music":{"artwork":{"url":"https://is1.mzstatic.com/{w}x{h}.jpg"}}""").cover)
        assertEquals(null, match(""""spotify":{"album":{"images":[{"url":"file:///private"}]}}""").cover)
    }

    @Test fun handlesMissingArtist() {
        val body = """{"status":"success","result":{"title":"Track","artist":null}}"""
        assertEquals(Recognition.Match("Track", ""), parseResponse(200, body))
    }

    @Test fun distinguishesNoMatchFromBadData() {
        assertEquals(Recognition.NoMatch, parseResponse(200, """{"status":"success","result":null}"""))
        assertEquals(Recognition.NoMatch, parseResponse(200, errorBody(300)))
        assertEquals(Recognition.InvalidFile, parseResponse(200, errorBody(500)))
        assertEquals(Recognition.InvalidFile, parseResponse(413, ""))
    }

    @Test fun handlesQuotaAndAuthenticationErrors() {
        assertEquals(Recognition.Quota, parseResponse(200, errorBody(901)))
        assertEquals(Recognition.TokenError, parseResponse(400, errorBody(900)))
        assertEquals(Recognition.Quota, parseResponse(429, ""))
        assertEquals(Recognition.Quota, parseResponse(403, errorBody(901)))
        assertEquals(Recognition.AccessDenied, parseResponse(403, "denied"))
        assertEquals(Recognition.TokenError, parseResponse(429, errorBody(900)))
        assertEquals(Recognition.Quota, linkResult(Recognition.Quota))
    }

    @Test fun handlesUnexpectedResponses() {
        for (body in listOf("offline", "[]", "{}", """{"status":"success","result":{}}""")) {
            assertEquals(Recognition.Unavailable, parseResponse(200, body))
        }
        assertEquals(Recognition.Unavailable, parseResponse(503, ""))
    }

    @Test fun usesOnlyTheClipWithGenericFilenameAndTokenInPostBody() {
        val file = File.createTempFile("private-name", ".m4a")
        try {
            file.writeText("clip-data")
            val api = AudD()
            for ((key, expected) in listOf("" to "test", " custom " to "custom")) {
                val request = api.request(file, key)
                assertEquals("POST", request.method)
                assertEquals("https://api.audd.io/", request.url.toString())
                val buffer = Buffer()
                request.body!!.writeTo(buffer)
                val form = buffer.readUtf8()
                assertTrue(form.contains("name=\"api_token\""))
                assertTrue(form.contains("\r\n\r\n$expected\r\n"))
                assertTrue(form.contains("name=\"file\"; filename=\"clip.m4a\""))
                assertTrue(form.contains("clip-data"))
                assertFalse(form.contains(file.name))
            }
        } finally {
            file.delete()
        }
    }

    private fun errorBody(code: Int) = """{"status":"error","error":{"error_code":$code}}"""
}
