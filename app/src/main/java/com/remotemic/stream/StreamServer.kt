package com.remotemic.stream

import android.util.Log
import com.remotemic.audio.AudioEngine
import fi.iki.elonen.NanoHTTPD
import java.io.InputStream
import java.util.concurrent.BlockingQueue
import java.util.concurrent.LinkedBlockingQueue

class StreamServer(port: Int = 8080) : NanoHTTPD(port) {
    var engine: AudioEngine? = null
    private val clients = mutableListOf<BlockingQueue<ByteArray>>()

    override fun serve(session: IHTTPSession): Response {
        val uri = session.uri
        return when {
            uri == "/" || uri == "/index.html" -> {
                newFixedLengthResponse(Response.Status.OK, "text/html", htmlPage())
            }
            uri == "/stream" -> {
                val q: BlockingQueue<ByteArray> = LinkedBlockingQueue(64)
                engine?.clients?.add(q)
                synchronized(clients) { clients.add(q) }
                val stream = object : InputStream() {
                    private var headerSent = false
                    override fun read(): Int {
                        val b = ByteArray(1)
                        val n = read(b, 0, 1)
                        return if (n == -1) -1 else b[0].toInt() and 0xFF
                    }
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        if (!headerSent) {
                            val header = wavHeader(16000, 1, 16)
                            System.arraycopy(header, 0, b, off, header.size)
                            headerSent = true
                            return header.size
                        }
                        val chunk = q.take()
                        val n = minOf(chunk.size, len)
                        System.arraycopy(chunk, 0, b, off, n)
                        return n
                    }
                    override fun close() {
                        engine?.clients?.remove(q)
                        synchronized(clients) { clients.remove(q) }
                        super.close()
                    }
                }
                val resp = newChunkedResponse(Response.Status.OK, "audio/wav", stream)
                resp.addHeader("Cache-Control", "no-cache")
                resp.addHeader("Connection", "close")
                resp
            }
            else -> newFixedLengthResponse(Response.Status.NOT_FOUND, "text/plain", "Not found")
        }
    }

    fun registerClientQueue(q: BlockingQueue<ByteArray>) {
        synchronized(clients) { clients.add(q) }
    }

    private fun htmlPage(): String = """
        <!DOCTYPE html>
        <html><head><meta charset="utf-8"><title>Remote Mic</title>
        <meta name="viewport" content="width=device-width,initial-scale=1">
        <style>body{font-family:sans-serif;text-align:center;padding:20px;background:#111;color:#eee}
        audio{width:90%;margin:20px 0}h1{color:#4caf50}</style></head>
        <body><h1>Remote Mic</h1>
        <p>Live audio from the microphone phone.</p>
        <audio id="a" src="/stream" autoplay controls></audio>
        <p><label>Volume <input type="range" min="0" max="1" step="0.01" value="1" oninput="document.getElementById('a').volume=this.value"></label></p>
        <script>
        var a=document.getElementById('a');
        a.play().catch(function(){});
        </script></body></html>
    """.trimIndent()

    private fun wavHeader(sampleRate: Int, channels: Int, bits: Int): ByteArray {
        val byteRate = sampleRate * channels * bits / 8
        val blockAlign = channels * bits / 8
        val header = ByteArray(44)
        fun put(s: String, off: Int) { for (i in s.indices) header[off + i] = s[i].code.toByte() }
        fun putInt(v: Int, off: Int) {
            header[off] = (v and 0xFF).toByte()
            header[off+1] = ((v shr 8) and 0xFF).toByte()
            header[off+2] = ((v shr 16) and 0xFF).toByte()
            header[off+3] = ((v shr 24) and 0xFF).toByte()
        }
        fun putShort(v: Int, off: Int) {
            header[off] = (v and 0xFF).toByte()
            header[off+1] = ((v shr 8) and 0xFF).toByte()
        }
        put("RIFF", 0); putInt(0x7FFFFFFF, 4); put("WAVE", 8)
        put("fmt ", 12); putInt(16, 16); putShort(1, 20); putShort(channels, 22)
        putInt(sampleRate, 24); putInt(byteRate, 28); putShort(blockAlign, 32); putShort(bits, 34)
        put("data", 36); putInt(0x7FFFFFFF, 40)
        return header
    }
}