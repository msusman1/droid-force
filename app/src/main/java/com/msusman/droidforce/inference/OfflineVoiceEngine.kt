package com.msusman.droidforce.inference

import android.content.Context
import com.github.csukuangfj.piper.phonemize.piperPhonemizeInitialize
import com.github.csukuangfj.piper.phonemize.piperPhonemizeText
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.k2fsa.sherpa.onnx.WaveReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class OfflineVoiceEngine(context: Context) {
    private val appContext = context.applicationContext
    private val modelRoot = File(appContext.filesDir, "voice-models/v1")
    @Volatile private var phonemizerInitialized = false

    suspend fun transcribe(wavFile: File): String = withContext(Dispatchers.IO) {
        val asr = File(modelRoot, "asr")
        val recognizer = OfflineRecognizer(
            config = OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16_000, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    whisper = OfflineWhisperModelConfig(
                        encoder = File(asr, "tiny-encoder.int8.onnx").absolutePath,
                        decoder = File(asr, "tiny-decoder.int8.onnx").absolutePath,
                        language = "",
                        task = "transcribe",
                        tailPaddings = 300
                    ),
                    tokens = File(asr, "tiny-tokens.txt").absolutePath,
                    numThreads = 2,
                    provider = "cpu",
                    modelType = "whisper"
                )
            )
        )
        val stream = recognizer.createStream()
        try {
            val wave = WaveReader.readWaveFromFile(wavFile.absolutePath)
            stream.acceptWaveform(wave.samples, sampleRate = wave.sampleRate)
            recognizer.decode(stream)
            normalizeRepeatedPhrase(recognizer.getResult(stream).text.trim())
        } finally {
            stream.release()
            recognizer.release()
        }
    }

    private fun normalizeRepeatedPhrase(text: String): String {
        val words = text.split(Regex("\\s+")).filter(String::isNotBlank)
        if (words.size < 6) return text
        for (period in 2..words.size / 3) {
            if (words.size % period != 0 || words.size / period < 3) continue
            val phrase = words.take(period)
            if (words.chunked(period).all { chunk -> chunk.map(String::lowercase) == phrase.map(String::lowercase) }) {
                return phrase.joinToString(" ").trimEnd('.', ',', '!', '?') + text.takeLastWhile { it in ".!?" }
            }
        }
        return text
    }

    suspend fun synthesize(text: String, output: File) = withContext(Dispatchers.IO) {
        val useUrdu = text.any { it in '\u0600'..'\u06ff' }
        val modelDir = File(modelRoot, if (useUrdu) "tts/vits-piper-ur_PK-fasih-medium-int8" else "tts/vits-piper-en_US-lessac-medium-int8")
        val modelName = if (useUrdu) "ur_PK-fasih-medium" else "en_US-lessac-medium"
        require(File(modelDir, "$modelName.onnx").isFile) { "The selected voice model is missing." }
        if (!phonemizerInitialized) synchronized(this) {
            if (!phonemizerInitialized) {
                piperPhonemizeInitialize(appContext)
                phonemizerInitialized = true
            }
        }
        val tts = OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = File(modelDir, "$modelName.onnx").absolutePath,
                        tokens = File(modelDir, "tokens.txt").absolutePath
                    ),
                    numThreads = 1,
                    provider = "cpu"
                ),
                maxNumSentences = 1
            )
        )
        try {
            val voice = tts.lang().ifBlank { if (useUrdu) "ur" else "en-us" }
            val phonemes = piperPhonemizeText(text, voice) ?: error("Could not prepare text for speech.")
            val codepoints = try { Array(phonemes.numSentences) { phonemes.getPhonemes(it) } } finally { phonemes.close() }
            val audio = tts.generateWithConfig("", GenerationConfig(phonemeCodepoints = codepoints))
            output.parentFile?.mkdirs()
            check(audio.save(output.absolutePath)) { "Could not save generated speech audio." }
        } finally {
            tts.release()
        }
    }
}
