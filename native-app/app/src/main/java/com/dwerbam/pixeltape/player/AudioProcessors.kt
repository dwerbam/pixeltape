package com.dwerbam.pixeltape.player

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Boost de volumen por canal (P1): multiplica PCM16 por ganancia lineal.
 * Se limita a +6 dB para evitar distorsión severa; valores negativos atenúan.
 * Trabaja solo con PCM16; otros formatos pasan tal cual.
 */
class VolumeBoostAudioProcessor : BaseAudioProcessor() {
    @Volatile var gainDb: Float = 0f
        set(value) {
            field = value.coerceIn(-12f, 6f)
        }

    private fun gainLinear(): Float = 10f.pow(gainDb / 20f)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != androidx.media3.common.C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val g = gainLinear().coerceIn(0.01f, 4f)
        val size = inputBuffer.remaining()
        val out = replaceOutputBuffer(size)
        out.order(ByteOrder.nativeOrder())
        val src = inputBuffer.duplicate().order(ByteOrder.nativeOrder())
        while (src.hasRemaining()) {
            val sample = src.short
            val scaled = (sample * g).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out.putShort(scaled)
        }
        out.flip()
        inputBuffer.position(inputBuffer.limit())
    }
}
