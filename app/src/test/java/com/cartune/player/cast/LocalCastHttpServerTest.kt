package com.cartune.player.cast

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL

class LocalCastHttpServerTest {

    @Test
    fun rangeParserHandlesFullSuffixAndInvalidRanges() {
        assertEquals(RangeParseResult.None, HttpRangeParser.parse(null, 1000))
        assertEquals(
            RangeParseResult.Valid(ByteRange(0, 99)),
            HttpRangeParser.parse("bytes=0-99", 1000)
        )
        assertEquals(
            RangeParseResult.Valid(ByteRange(50, 999)),
            HttpRangeParser.parse("bytes=50-", 1000)
        )
        assertEquals(
            RangeParseResult.Valid(ByteRange(980, 999)),
            HttpRangeParser.parse("bytes=-20", 1000)
        )
        assertEquals(
            RangeParseResult.Valid(ByteRange(0, 999)),
            HttpRangeParser.parse("bytes=-5000", 1000)
        )
        assertEquals(
            RangeParseResult.Unsatisfiable,
            HttpRangeParser.parse("bytes=1000-1050", 1000)
        )
        assertEquals(
            RangeParseResult.Unsatisfiable,
            HttpRangeParser.parse("bytes=200-100", 1000)
        )
    }

    @Test
    fun httpServerServesFullRangeHeadAndRejectsBadTokens() {
        val sampleData = ByteArray(256) { it.toByte() }
        val resolver = object : CastMediaResolver {
            override fun openAudio(songId: Long): StreamPayload? {
                if (songId != 42L) return null
                return StreamPayload(
                    mimeType = "audio/mpeg",
                    contentLength = sampleData.size.toLong(),
                    openAt = { offset ->
                        val start = offset.toInt().coerceIn(0, sampleData.size)
                        ByteArrayInputStream(sampleData, start, sampleData.size - start)
                    }
                )
            }

            override fun openAlbumArt(albumId: Long): StreamPayload? = null
        }

        val server = LocalCastHttpServer(resolver = resolver, hostOverride = "127.0.0.1")
        try {
            assertTrue(server.ensureStarted())
            val audioUrl = server.buildAudioUrl(42L)!!

            // 1. Full GET
            val fullConn = (URL(audioUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
            }
            assertEquals(200, fullConn.responseCode)
            assertEquals("bytes", fullConn.getHeaderField("Accept-Ranges"))
            assertEquals("*", fullConn.getHeaderField("Access-Control-Allow-Origin"))
            val fullBody = fullConn.inputStream.use { it.readBytes() }
            assertArrayEquals(sampleData, fullBody)

            // 2. Partial Range GET
            val rangeConn = (URL(audioUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Range", "bytes=10-29")
            }
            assertEquals(206, rangeConn.responseCode)
            assertEquals("bytes 10-29/256", rangeConn.getHeaderField("Content-Range"))
            val rangeBody = rangeConn.inputStream.use { it.readBytes() }
            assertArrayEquals(sampleData.copyOfRange(10, 30), rangeBody)

            // 3. HEAD request
            val headConn = (URL(audioUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "HEAD"
            }
            assertEquals(200, headConn.responseCode)
            assertEquals("256", headConn.getHeaderField("Content-Length"))
            assertEquals(0, headConn.inputStream.use { it.readBytes() }.size)

            // 4. Invalid token -> 403
            val badTokenUrl = "http://127.0.0.1:${server.port}/stream/wrongtoken/audio/42"
            val badTokenConn = (URL(badTokenUrl).openConnection() as HttpURLConnection)
            assertEquals(403, badTokenConn.responseCode)

            // 5. Missing song -> 404
            val missingUrl = "http://127.0.0.1:${server.port}/stream/${server.sessionToken}/audio/999"
            val missingConn = (URL(missingUrl).openConnection() as HttpURLConnection)
            assertEquals(404, missingConn.responseCode)
        } finally {
            server.stop()
        }
    }
}
