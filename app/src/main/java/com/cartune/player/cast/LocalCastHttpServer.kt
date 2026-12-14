package com.cartune.player.cast

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.cartune.player.data.repository.LocalMusicRepository
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.FileInputStream
import java.io.InputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.SecureRandom
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

data class StreamPayload(
    val mimeType: String,
    val contentLength: Long,
    val openAt: (offset: Long) -> InputStream?
)

interface CastMediaResolver {
    fun openAudio(songId: Long): StreamPayload?
    fun openAlbumArt(albumId: Long): StreamPayload?
}

class AndroidCastMediaResolver(
    private val context: Context,
    private val localMusicRepository: LocalMusicRepository
) : CastMediaResolver {

    override fun openAudio(songId: Long): StreamPayload? {
        val song = localMusicRepository.findSongById(songId) ?: return null
        val uri = song.contentUri
        val mime = song.mimeType.ifBlank { "audio/mpeg" }
        return openUriPayload(uri, mime, song.sizeBytes)
    }

    override fun openAlbumArt(albumId: Long): StreamPayload? {
        if (albumId <= 0L) return null
        val artUri = ContentUris.withAppendedId(
            Uri.parse("content://media/external/audio/albumart"),
            albumId
        )
        return openUriPayload(artUri, "image/jpeg", -1L)
    }

    private fun openUriPayload(uri: Uri, mimeType: String, fallbackSize: Long): StreamPayload? {
        val resolver = context.contentResolver
        val afd = try {
            resolver.openAssetFileDescriptor(uri, "r")
        } catch (_: Exception) {
            null
        }
        val length = afd?.length?.takeIf { it > 0L }
            ?: fallbackSize.takeIf { it > 0L }
            ?: querySize(uri)
        afd?.close()

        if (length <= 0L) return null

        return StreamPayload(
            mimeType = mimeType,
            contentLength = length,
            openAt = { offset ->
                openStreamAtOffset(uri, offset)
            }
        )
    }

    private fun openStreamAtOffset(uri: Uri, offset: Long): InputStream? {
        val resolver = context.contentResolver
        val afd = try {
            resolver.openAssetFileDescriptor(uri, "r")
        } catch (_: Exception) {
            null
        }
        if (afd != null) {
            return try {
                val fis = FileInputStream(afd.fileDescriptor)
                val baseOffset = afd.startOffset.coerceAtLeast(0L)
                fis.channel.position(baseOffset + offset)
                object : InputStream() {
                    override fun read(): Int = fis.read()
                    override fun read(b: ByteArray, off: Int, len: Int): Int = fis.read(b, off, len)
                    override fun close() {
                        try {
                            fis.close()
                        } finally {
                            afd.close()
                        }
                    }
                }
            } catch (_: Exception) {
                afd.close()
                openFallbackStream(uri, offset)
            }
        }
        return openFallbackStream(uri, offset)
    }

    private fun openFallbackStream(uri: Uri, offset: Long): InputStream? {
        val stream = try {
            context.contentResolver.openInputStream(uri)
        } catch (_: Exception) {
            null
        } ?: return null
        if (offset > 0L) {
            var remaining = offset
            val skipBuf = ByteArray(8192)
            while (remaining > 0L) {
                val skipped = stream.skip(remaining)
                if (skipped > 0L) {
                    remaining -= skipped
                } else {
                    val read = stream.read(skipBuf, 0, minOf(skipBuf.size.toLong(), remaining).toInt())
                    if (read < 0) break
                    remaining -= read
                }
            }
        }
        return stream
    }

    private fun querySize(uri: Uri): Long {
        return try {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
                    if (idx >= 0) cursor.getLong(idx) else -1L
                } else -1L
            } ?: -1L
        } catch (_: Exception) {
            -1L
        }
    }
}

class LocalCastHttpServer(
    private val resolver: CastMediaResolver,
    private val hostOverride: String? = null
) {
    private val lock = Any()
    private val random = SecureRandom()

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var executor: ExecutorService? = null

    @Volatile
    private var running: Boolean = false

    val sessionToken: String = generateToken()

    val port: Int
        get() = serverSocket?.localPort ?: -1

    val isRunning: Boolean
        get() = running && serverSocket != null && serverSocket?.isClosed == false

    fun ensureStarted(): Boolean {
        synchronized(lock) {
            if (isRunning) return true
            return try {
                val socket = ServerSocket(0)
                val pool = Executors.newCachedThreadPool()
                serverSocket = socket
                executor = pool
                running = true
                pool.execute { acceptLoop(socket, pool) }
                true
            } catch (_: Exception) {
                running = false
                false
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            running = false
            try {
                serverSocket?.close()
            } catch (_: Exception) {
            }
            serverSocket = null
            executor?.shutdownNow()
            executor = null
        }
    }

    fun buildAudioUrl(songId: Long): String? {
        if (!ensureStarted()) return null
        val host = hostOverride ?: findLanIpv4Address() ?: return null
        return "http://$host:$port/stream/$sessionToken/audio/$songId"
    }

    fun buildAlbumArtUrl(albumId: Long): String? {
        if (albumId <= 0L || !ensureStarted()) return null
        val host = hostOverride ?: findLanIpv4Address() ?: return null
        return "http://$host:$port/stream/$sessionToken/art/$albumId"
    }

    private fun acceptLoop(socket: ServerSocket, pool: ExecutorService) {
        while (running && !socket.isClosed) {
            try {
                val client = socket.accept()
                pool.execute { handleClient(client) }
            } catch (_: SocketException) {
                break
            } catch (_: Exception) {
                if (!running) break
            }
        }
    }

    private fun handleClient(client: Socket) {
        client.use { socket ->
            try {
                socket.soTimeout = 15_000
                val input = BufferedInputStream(socket.getInputStream())
                val output = BufferedOutputStream(socket.getOutputStream())

                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(' ')
                if (parts.size < 2) {
                    writeSimpleResponse(output, 400, "Bad Request")
                    return
                }
                val method = parts[0].uppercase()
                val rawPath = parts[1].substringBefore('?')

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    val colon = line.indexOf(':')
                    if (colon > 0) {
                        val name = line.substring(0, colon).trim().lowercase()
                        val value = line.substring(colon + 1).trim()
                        headers[name] = value
                    }
                }

                if (method == "OPTIONS") {
                    writeOptionsResponse(output)
                    return
                }

                if (method != "GET" && method != "HEAD") {
                    writeSimpleResponse(output, 405, "Method Not Allowed")
                    return
                }

                val segments = rawPath.trimStart('/').split('/')
                if (segments.size != 4 || segments[0] != "stream") {
                    writeSimpleResponse(output, 404, "Not Found")
                    return
                }
                if (segments[1] != sessionToken) {
                    writeSimpleResponse(output, 403, "Forbidden")
                    return
                }

                val kind = segments[2]
                val id = segments[3].toLongOrNull()
                if (id == null) {
                    writeSimpleResponse(output, 404, "Not Found")
                    return
                }

                val payload = when (kind) {
                    "audio" -> resolver.openAudio(id)
                    "art" -> resolver.openAlbumArt(id)
                    else -> null
                }
                if (payload == null) {
                    writeSimpleResponse(output, 404, "Not Found")
                    return
                }

                val isHead = method == "HEAD"
                when (val rangeResult = HttpRangeParser.parse(headers["range"], payload.contentLength)) {
                    RangeParseResult.Unsatisfiable -> {
                        val hdr = buildString {
                            append("HTTP/1.1 416 Range Not Satisfiable\r\n")
                            append("Content-Range: bytes */${payload.contentLength}\r\n")
                            append("Access-Control-Allow-Origin: *\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        output.write(hdr.toByteArray(Charsets.US_ASCII))
                        output.flush()
                    }
                    RangeParseResult.None -> {
                        val hdr = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: ${payload.mimeType}\r\n")
                            append("Content-Length: ${payload.contentLength}\r\n")
                            append("Accept-Ranges: bytes\r\n")
                            append("Access-Control-Allow-Origin: *\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        output.write(hdr.toByteArray(Charsets.US_ASCII))
                        if (!isHead) {
                            streamBytes(payload, 0L, payload.contentLength, output)
                        }
                        output.flush()
                    }
                    is RangeParseResult.Valid -> {
                        val range = rangeResult.range
                        val hdr = buildString {
                            append("HTTP/1.1 206 Partial Content\r\n")
                            append("Content-Type: ${payload.mimeType}\r\n")
                            append("Content-Length: ${range.length}\r\n")
                            append("Content-Range: bytes ${range.start}-${range.end}/${payload.contentLength}\r\n")
                            append("Accept-Ranges: bytes\r\n")
                            append("Access-Control-Allow-Origin: *\r\n")
                            append("Connection: close\r\n\r\n")
                        }
                        output.write(hdr.toByteArray(Charsets.US_ASCII))
                        if (!isHead) {
                            streamBytes(payload, range.start, range.length, output)
                        }
                        output.flush()
                    }
                }
            } catch (_: SocketException) {
                // Client disconnected or aborted seek cleanly.
            } catch (_: Exception) {
            }
        }
    }

    private fun streamBytes(
        payload: StreamPayload,
        offset: Long,
        length: Long,
        output: BufferedOutputStream
    ) {
        payload.openAt(offset)?.use { stream ->
            val buffer = ByteArray(16 * 1024)
            var remaining = length
            while (remaining > 0L) {
                val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                val read = stream.read(buffer, 0, toRead)
                if (read < 0) break
                output.write(buffer, 0, read)
                remaining -= read
            }
        }
    }

    private fun readLine(input: InputStream): String? {
        val sb = StringBuilder()
        var prevCr = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) {
                if (prevCr && sb.isNotEmpty() && sb[sb.length - 1] == '\r') {
                    sb.deleteCharAt(sb.length - 1)
                }
                return sb.toString()
            }
            prevCr = (b == '\r'.code)
            sb.append(b.toChar())
        }
    }

    private fun writeOptionsResponse(output: BufferedOutputStream) {
        val hdr = "HTTP/1.1 204 No Content\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "Access-Control-Allow-Methods: GET, HEAD, OPTIONS\r\n" +
            "Access-Control-Allow-Headers: Range\r\n" +
            "Connection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.US_ASCII))
        output.flush()
    }

    private fun writeSimpleResponse(output: BufferedOutputStream, code: Int, message: String) {
        val body = message.toByteArray(Charsets.US_ASCII)
        val hdr = "HTTP/1.1 $code $message\r\n" +
            "Content-Type: text/plain\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "Connection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.US_ASCII))
        output.write(body)
        output.flush()
    }

    private fun generateToken(): String {
        val bytes = ByteArray(12)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun findLanIpv4Address(): String? {
            return try {
                val candidates = mutableListOf<Pair<Int, String>>()
                val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
                while (interfaces.hasMoreElements()) {
                    val iface = interfaces.nextElement()
                    if (!iface.isUp || iface.isLoopback || iface.isVirtual) continue
                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                            val name = iface.name.lowercase()
                            val priority = when {
                                name.startsWith("wlan") || name.startsWith("wl") -> 0
                                name.startsWith("eth") || name.startsWith("ap") -> 1
                                else -> 2
                            }
                            addr.hostAddress?.let { candidates.add(priority to it) }
                        }
                    }
                }
                candidates.minByOrNull { it.first }?.second
            } catch (_: Exception) {
                null
            }
        }
    }
}
