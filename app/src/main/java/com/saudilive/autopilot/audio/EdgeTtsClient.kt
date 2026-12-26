package com.saudilive.autopilot.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.TimeUnit

class EdgeTtsClient(
    private val context: Context,
    private val fallbackTts: ArabicTtsManager? = null
) {
    companion object {
        private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        private const val SEC_MS_GEC_VERSION = "1-130.0.2849.68"
        private const val WIN_EPOCH_SECONDS = 11644473600L
        const val DEFAULT_SAUDI_VOICE = "ar-SA-HamedNeural"
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var mediaPlayer: MediaPlayer? = null

    suspend fun speak(
        text: String,
        speechRate: Float = 1.0f,
        voice: String = DEFAULT_SAUDI_VOICE,
        onPlaybackStart: () -> Unit = {},
        onPlaybackEnd: () -> Unit = {}
    ) {
        val cleaned = text.trim()
        if (cleaned.isBlank()) return

        val audioBytes = withContext(Dispatchers.IO) {
            withTimeoutOrNull(12_000L) {
                synthesizeMp3(cleaned, speechRate, voice)
            }
        }

        if (audioBytes != null && audioBytes.size > 512) {
            playMp3Bytes(audioBytes, onPlaybackStart, onPlaybackEnd)
        } else {
            onPlaybackStart()
            fallbackTts?.speak(cleaned)
            onPlaybackEnd()
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        fallbackTts?.stop()
    }

    fun shutdown() {
        stop()
    }

    private suspend fun synthesizeMp3(
        text: String,
        speechRate: Float,
        voice: String
    ): ByteArray? {
        val deferred = CompletableDeferred<ByteArray?>()
        val audioOut = ByteArrayOutputStream()
        val connectionId = UUID.randomUUID().toString().replace("-", "")
        val requestId = UUID.randomUUID().toString().replace("-", "")
        val gec = generateSecMsGec()

        val wsUrl = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&Sec-MS-GEC=$gec" +
            "&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION" +
            "&ConnectionId=$connectionId"

        val request = Request.Builder()
            .url(wsUrl)
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0"
            )
            .build()

        val ratePercent = ((speechRate.coerceIn(0.6f, 1.5f) - 1.0f) * 100).toInt()
        val rateStr = if (ratePercent >= 0) "+${ratePercent}%" else "${ratePercent}%"
        val escaped = escapeXml(text)
        val ts = rfc1123Timestamp()

        val configPayload = "X-Timestamp:$ts\r\n" +
            "Content-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{" +
            "\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"}," +
            "\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}\r\n"

        val ssmlPayload = "X-RequestId:$requestId\r\n" +
            "Content-Type:application/ssml+xml\r\n" +
            "X-Timestamp:$ts\r\n" +
            "Path:ssml\r\n\r\n" +
            "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='ar-SA'>" +
            "<voice name='$voice'><prosody pitch='+0Hz' rate='$rateStr' volume='+0%'>$escaped</prosody></voice>" +
            "</speak>"

        val ws = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(configPayload)
                webSocket.send(ssmlPayload)
            }

            override fun onMessage(webSocket: WebSocket, textMsg: String) {
                if (textMsg.contains("Path:turn.end")) {
                    webSocket.close(1000, "done")
                    deferred.complete(audioOut.toByteArray())
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val arr = bytes.toByteArray()
                if (arr.size < 2) return
                val headerLen = ((arr[0].toInt() and 0xFF) shl 8) or (arr[1].toInt() and 0xFF)
                val audioOffset = 2 + headerLen
                if (audioOffset < arr.size) {
                    val header = String(arr, 2, headerLen.coerceAtMost(arr.size - 2), Charsets.UTF_8)
                    if (header.contains("Path:audio")) {
                        audioOut.write(arr, audioOffset, arr.size - audioOffset)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!deferred.isCompleted) deferred.complete(null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!deferred.isCompleted) {
                    val data = audioOut.toByteArray()
                    deferred.complete(if (data.isNotEmpty()) data else null)
                }
            }
        })

        val result = deferred.await()
        ws.cancel()
        return result
    }

    private suspend fun playMp3Bytes(
        bytes: ByteArray,
        onStart: () -> Unit,
        onEnd: () -> Unit
    ) = withContext(Dispatchers.IO) {
        val done = CompletableDeferred<Unit>()
        val cacheFile = File(context.cacheDir, "edge_tts_${System.currentTimeMillis()}.mp3")
        try {
            cacheFile.writeBytes(bytes)
            stop()
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(cacheFile.absolutePath)
                setOnCompletionListener {
                    done.complete(Unit)
                }
                setOnErrorListener { _, _, _ ->
                    done.complete(Unit)
                    true
                }
                prepare()
            }
            mediaPlayer = player
            onStart()
            player.start()
            withTimeoutOrNull(45_000L) { done.await() }
        } catch (_: Exception) {
            // Fall through cleanly
        } finally {
            onEnd()
            runCatching {
                mediaPlayer?.release()
            }
            mediaPlayer = null
            runCatching { cacheFile.delete() }
        }
    }

    private fun generateSecMsGec(): String {
        var ticks = (System.currentTimeMillis() / 1000L) + WIN_EPOCH_SECONDS
        ticks -= ticks % 300L
        ticks *= 10_000_000L
        val raw = "${ticks}${TRUSTED_CLIENT_TOKEN}"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.US_ASCII))
        return digest.joinToString("") { "%02X".format(it) }
    }

    private fun rfc1123Timestamp(): String {
        val fmt = SimpleDateFormat("EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    private fun escapeXml(input: String): String {
        return input
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
