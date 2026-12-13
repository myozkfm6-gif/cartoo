package io.github.artcraftandroid.tooncraft.velro.production

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteOrder

/** يفك ملف صوت (mp3، m4a، wav، ogg…) إلى عينات أحادية بين -1 و1 بأدوات النظام. حد أقصى 10 دقائق. */
object AudioDecoder {
    data class Pcm(val samples: FloatArray, val rate: Int, val seconds: Float)

    fun decode(c: Context, uri: Uri, maxSeconds: Int = 600, cancelled: () -> Boolean = { false }): Pcm {
        val ex = MediaExtractor()
        ex.setDataSource(c, uri, null)
        val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
            ?: throw IllegalArgumentException("الملف لا يحتوي صوتاً")
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val mime = fmt.getString(MediaFormat.KEY_MIME)!!
        var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(fmt, null, null, 0)
        codec.start()
        val out = FloatArrayBuilder(rate * 30)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        try {
            while (!cancelled()) {
                if (!inputDone) {
                    val i = codec.dequeueInputBuffer(10_000)
                    if (i >= 0) {
                        val buf = codec.getInputBuffer(i)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else { codec.queueInputBuffer(i, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val o = codec.dequeueOutputBuffer(info, 10_000)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (o >= 0) {
                    val buf = codec.getOutputBuffer(o)!!.order(ByteOrder.LITTLE_ENDIAN)
                    val shorts = buf.asShortBuffer()
                    val frames = shorts.remaining() / channels.coerceAtLeast(1)
                    for (f in 0 until frames) {
                        var s = 0f
                        for (ch in 0 until channels) s += shorts.get(f * channels + ch) / 32768f
                        out.add(s / channels)
                    }
                    codec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                    if (out.size > rate.toLong() * maxSeconds) break
                }
            }
        } finally {
            runCatching { codec.stop() }; codec.release(); ex.release()
        }
        val samples = out.toArray()
        return Pcm(samples, rate, samples.size.toFloat() / rate)
    }

    private class FloatArrayBuilder(initial: Int) {
        private var a = FloatArray(initial.coerceAtLeast(1024))
        var size = 0; private set
        fun add(v: Float) { if (size == a.size) a = a.copyOf(a.size * 2); a[size++] = v }
        fun toArray() = a.copyOf(size)
    }
}
