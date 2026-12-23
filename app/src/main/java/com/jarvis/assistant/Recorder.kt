package com.jarvis.assistant

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

// Grava a voz com paciência: só termina depois de um silêncio longo (silenceMs).
// onDone(null) = ninguém falou. Se cancel() for chamado, não chama onDone.
class Recorder(
    private val silenceMs: Int,
    private val onLevel: (Float) -> Unit,
    private val onDone: (ByteArray?) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var stopFlag = false
    @Volatile private var cancelFlag = false

    fun start() {
        Thread { run() }.start()
    }

    // termina agora e envia o que foi gravado
    fun finish() {
        stopFlag = true
    }

    fun cancel() {
        cancelFlag = true
    }

    private fun post(b: ByteArray?) {
        main.post { onDone(b) }
    }

    private fun run() {
        val rate = 16000
        val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minBuf <= 0) {
            post(null)
            return
        }
        var rec: AudioRecord? = null
        try {
            rec = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, rate))
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                post(null)
                return
            }
            val out = ByteArrayOutputStream()
            val chunk = ShortArray(rate / 10) // 100 ms
            val bytes = ByteArray(chunk.size * 2)
            rec.startRecording()
            var floor = -1.0
            var speaking = false
            var silent = 0
            var speechChunks = 0
            var total = 0
            while (!cancelFlag) {
                val n = rec.read(chunk, 0, chunk.size)
                if (n <= 0) break
                var sum = 0.0
                for (i in 0 until n) {
                    val s = chunk[i].toInt()
                    bytes[2 * i] = (s and 0xff).toByte()
                    bytes[2 * i + 1] = (s shr 8).toByte()
                    sum += s.toDouble() * s.toDouble()
                }
                out.write(bytes, 0, n * 2)
                val rms = sqrt(sum / n)
                main.post { onLevel(minOf(1f, (rms / 5000.0).toFloat())) }
                total += 100
                if (floor < 0) floor = rms
                if (rms < floor) floor = rms else floor += (rms - floor) * 0.01
                val thr = maxOf(floor * 2.2 + 120.0, 380.0)
                if (rms > thr) {
                    speaking = true
                    silent = 0
                    speechChunks++
                } else if (speaking) {
                    silent += 100
                }
                if (stopFlag) break
                if (speaking && silent >= silenceMs) break
                if (!speaking && total >= 9000) break
                if (total >= 30000) break
            }
            try { rec.stop() } catch (e: Exception) { }
            rec.release()
            rec = null
            if (cancelFlag) return
            if (!speaking || speechChunks < 2) {
                post(null)
                return
            }
            post(wav(out.toByteArray(), rate))
        } catch (e: Exception) {
            try { rec?.release() } catch (x: Exception) { }
            if (!cancelFlag) post(null)
        }
    }

    private fun wav(pcm: ByteArray, rate: Int): ByteArray {
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray())
        h.putInt(36 + pcm.size)
        h.put("WAVE".toByteArray())
        h.put("fmt ".toByteArray())
        h.putInt(16)
        h.putShort(1.toShort())
        h.putShort(1.toShort())
        h.putInt(rate)
        h.putInt(rate * 2)
        h.putShort(2.toShort())
        h.putShort(16.toShort())
        h.put("data".toByteArray())
        h.putInt(pcm.size)
        return h.array() + pcm
    }
}
