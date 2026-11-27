package com.msusman.droidforce.inference

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean

class VoiceInputRecorder(private val output: File) {
    private val active = AtomicBoolean(false)
    private var recorder: AudioRecord? = null
    private var writer: Thread? = null
    private val pcm = ByteArrayOutputStream()
    @Volatile private var failure: Exception? = null

    fun start() {
        val minimumBuffer = AudioRecord.getMinBufferSize(16_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        require(minimumBuffer > 0) { "Microphone recording is not supported on this device." }
        val audioRecord = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16_000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minimumBuffer * 2)
        check(audioRecord.state == AudioRecord.STATE_INITIALIZED) { "Could not open the microphone." }
        recorder = audioRecord
        pcm.reset()
        failure = null
        audioRecord.startRecording()
        active.set(true)
        writer = Thread {
            val buffer = ByteArray(minimumBuffer)
            try {
                while (active.get()) {
                    val count = audioRecord.read(buffer, 0, buffer.size)
                    if (count > 0) synchronized(pcm) { pcm.write(buffer, 0, count) }
                }
            } catch (e: Exception) { failure = e }
        }.also { it.name = "voice-mic-capture"; it.start() }
    }

    fun stop(): File {
        active.set(false)
        recorder?.runCatching { stop(); release() }
        recorder = null
        writer?.join(1500)
        writer = null
        failure?.let { throw it }
        val samples = synchronized(pcm) { pcm.toByteArray() }
        require(samples.size >= 3200) { "No speech was recorded. Try speaking for a little longer." }
        output.parentFile?.mkdirs()
        FileOutputStream(output).use { stream ->
            stream.write(wavHeader(samples.size, 16_000))
            stream.write(samples)
        }
        return output
    }

    fun cancel() {
        active.set(false)
        recorder?.runCatching { stop(); release() }
        recorder = null
        writer?.join(1500)
        writer = null
        output.delete()
        synchronized(pcm) { pcm.reset() }
    }

    private fun wavHeader(dataSize: Int, sampleRate: Int): ByteArray = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()); putInt(dataSize + 36); put("WAVE".toByteArray()); put("fmt ".toByteArray())
        putInt(16); putShort(1); putShort(1); putInt(sampleRate); putInt(sampleRate * 2); putShort(2); putShort(16)
        put("data".toByteArray()); putInt(dataSize)
    }.array()
}
