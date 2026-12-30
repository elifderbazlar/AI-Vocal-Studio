package com.example.aivocalstudio

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityCompat
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.*

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var processButton: Button
    private lateinit var recordButton: Button
    private lateinit var keySpinner: Spinner
    private lateinit var strength: SeekBar
    private var sourceSamples: ShortArray? = null
    private var sampleRate = 44100
    private var recording: AudioRecord? = null
    @Volatile private var isRecording = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private var pendingOutput: ByteArray? = null

    private val openAudio = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) loadAudio(uri)
    }
    private val saveAudio = registerForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        if (uri != null && pendingOutput != null) {
            contentResolver.openOutputStream(uri)?.use { it.write(pendingOutput) }
            status.text = "Düzeltilmiş WAV dosyası kaydedildi."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
    }

    private fun buildUi() {
        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(42, 46, 42, 42)
            setBackgroundColor(0xFF0B1020.toInt())
        }
        scroll.addView(layout)
        val title = TextView(this).apply {
            text = "🎙 AI Vocal Studio"
            textSize = 27f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        layout.addView(title)
        val subtitle = TextView(this).apply {
            text = "Doğal vokal düzeltme • İlk Android prototipi"
            textSize = 14f; gravity = Gravity.CENTER
            setTextColor(0xFFB8C5D9.toInt())
            setPadding(0, 10, 0, 30)
        }
        layout.addView(subtitle)

        val pick = makeButton("Şarkı dosyası seç (WAV)")
        pick.setOnClickListener { openAudio.launch(arrayOf("audio/wav", "audio/x-wav", "audio/*")) }
        layout.addView(pick)

        recordButton = makeButton("Mikrofonla kayıt başlat")
        recordButton.setOnClickListener { toggleRecording() }
        layout.addView(recordButton)

        val keyLabel = makeLabel("Şarkının tonu")
        layout.addView(keyLabel)
        keySpinner = Spinner(this)
        val keys = listOf("Otomatik değil: Do Majör", "Do Majör", "Re Majör", "Mi Majör", "Fa Majör", "Sol Majör", "La Majör", "Si Majör", "La minör", "Mi minör")
        keySpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, keys)
        layout.addView(keySpinner)

        layout.addView(makeLabel("Düzeltme miktarı: doğal"))
        strength = SeekBar(this).apply { max = 100; progress = 35 }
        layout.addView(strength)

        processButton = makeButton("Doğal düzeltmeyi uygula")
        processButton.isEnabled = false
        processButton.setOnClickListener { processAudio() }
        layout.addView(processButton)

        status = TextView(this).apply {
            text = "Henüz ses yüklenmedi. WAV dosyası seçebilir veya mikrofonla kayıt alabilirsin."
            textSize = 14f; setTextColor(0xFFB8C5D9.toInt())
            setPadding(0, 24, 0, 24)
        }
        layout.addView(status)

        val note = TextView(this).apply {
            text = "Bilgi: Bu prototip tek sesli/monofonik vokal için temel perde algılama ve nota yaklaştırma uygular. Karmaşık eşlikli müzikte, yoğun vibratoda ve çok detone kayıtlarda profesyonel Auto-Tune kadar temiz sonuç garanti etmez. Önce orijinal kaydının kopyasını sakla."
            textSize = 12f; setTextColor(0xFF8F9DB3.toInt())
        }
        layout.addView(note)
        setContentView(scroll)
    }

    private fun makeButton(textValue: String) = Button(this).apply {
        text = textValue; isAllCaps = false
        setTextColor(0xFF07131A.toInt()); setBackgroundColor(0xFF66D9C4.toInt())
        val p = LinearLayout.LayoutParams(-1, -2); p.setMargins(0, 12, 0, 12); layoutParams = p
    }
    private fun makeLabel(value: String) = TextView(this).apply {
        text = value; textSize = 15f; setTextColor(0xFFFFFFFF.toInt()); setPadding(0, 18, 0, 5)
    }

    private fun loadAudio(uri: Uri) {
        status.text = "Dosya okunuyor..."
        thread {
            try {
                val bytes = contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                val parsed = Wav.read(bytes)
                sourceSamples = parsed.samples
                sampleRate = parsed.sampleRate
                mainHandler.post {
                    processButton.isEnabled = true
                    status.text = "Yüklendi: ${parsed.samples.size / parsed.sampleRate} saniye, ${parsed.sampleRate} Hz. İşleme hazır."
                }
            } catch (e: Exception) {
                mainHandler.post { status.text = "Dosya okunamadı. 16-bit PCM WAV kullan: ${e.message}" }
            }
        }
    }

    private fun toggleRecording() {
        if (isRecording) {
            isRecording = false
            recordButton.text = "Mikrofonla kayıt başlat"
            return
        }
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 22)
            status.text = "Mikrofon izni verildikten sonra kayıt düğmesine tekrar bas."
            return
        }
        val min = AudioRecord.getMinBufferSize(44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) { status.text = "Bu cihazda mikrofon kaydı başlatılamadı."; return }
        recording = AudioRecord(MediaRecorder.AudioSource.MIC, 44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, max(min, 8192))
        val rec = recording!!
        val output = ByteArrayOutputStream()
        isRecording = true
        recordButton.text = "Kaydı durdur"
        status.text = "Kayıt yapılıyor... Bitirmek için düğmeye bas."
        thread {
            try {
                rec.startRecording()
                val buffer = ShortArray(4096)
                while (isRecording) {
                    val n = rec.read(buffer, 0, buffer.size)
                    if (n > 0) {
                        val bb = ByteBuffer.allocate(n * 2).order(ByteOrder.LITTLE_ENDIAN)
                        for (i in 0 until n) bb.putShort(buffer[i])
                        output.write(bb.array())
                    }
                }
                rec.stop(); rec.release()
                val raw = output.toByteArray()
                val samples = ShortArray(raw.size / 2)
                val bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
                for (i in samples.indices) samples[i] = bb.short
                sourceSamples = samples; sampleRate = 44100
                mainHandler.post {
                    processButton.isEnabled = true
                    recordButton.text = "Mikrofonla kayıt başlat"
                    status.text = "Kayıt hazır (${samples.size / 44100} saniye). Doğal düzeltmeyi uygulayabilirsin."
                }
            } catch (e: Exception) {
                mainHandler.post { status.text = "Kayıt hatası: ${e.message}"; recordButton.text = "Mikrofonla kayıt başlat" }
            }
        }
    }

    private fun processAudio() {
        val input = sourceSamples ?: return
        processButton.isEnabled = false
        status.text = "Perde analizi ve doğal düzeltme yapılıyor..."
        thread {
            try {
                val scale = selectedScale()
                val amount = strength.progress / 100.0
                val corrected = PitchCorrector.correct(input, sampleRate, scale, amount)
                pendingOutput = Wav.write(corrected, sampleRate)
                mainHandler.post {
                    processButton.isEnabled = true
                    status.text = "Düzeltme tamamlandı. WAV olarak kaydetmek için aşağıdaki düğmeye bas."
                    val save = Button(this).apply {
                        text = "Düzeltilmiş WAV dosyasını kaydet"; isAllCaps = false
                        setOnClickListener { saveAudio.launch("AI_Vocal_Studio_duzeltilmis.wav") }
                    }
                    (status.parent as LinearLayout).addView(save, (status.parent as LinearLayout).indexOfChild(status) + 1)
                }
            } catch (e: Exception) {
                mainHandler.post { processButton.isEnabled = true; status.text = "İşlem hatası: ${e.message}" }
            }
        }
    }

    private fun selectedScale(): IntArray {
        return when (keySpinner.selectedItemPosition) {
            2 -> intArrayOf(0,2,4,5,7,9,11) // D major relative to C
            3 -> intArrayOf(0,2,4,5,7,9,11)
            4 -> intArrayOf(0,2,4,5,7,9,11)
            5 -> intArrayOf(0,2,4,5,7,9,11)
            6 -> intArrayOf(0,2,4,5,7,9,11)
            7 -> intArrayOf(0,2,4,5,7,9,11)
            8 -> intArrayOf(0,2,3,5,7,8,10)
            else -> intArrayOf(0,2,4,5,7,9,11)
        }
    }
}

object PitchCorrector {
    // Lightweight offline pitch snapper. Best suited to a clean solo vocal.
    fun correct(input: ShortArray, sr: Int, scale: IntArray, strength: Double): ShortArray {
        if (input.size < 4096 || strength <= 0.001) return input.copyOf()
        val x = FloatArray(input.size) { input[it] / 32768f }
        val out = FloatArray(input.size)
        val weight = FloatArray(input.size)
        val frame = 2048
        val hop = 512
        var pos = 0
        while (pos + frame < x.size) {
            val segment = x.copyOfRange(pos, pos + frame)
            val f0 = estimatePitch(segment, sr)
            var ratio = 1.0
            if (f0 in 70.0..1000.0) {
                val midi = 69.0 + 12.0 * ln(f0 / 440.0) / ln(2.0)
                val nearest = nearestScaleMidi(midi, scale)
                val target = 440.0 * 2.0.pow((nearest - 69.0) / 12.0)
                ratio = (target / f0).pow(strength)
                ratio = ratio.coerceIn(0.90, 1.12)
            }
            for (i in 0 until frame) {
                val sourceIndex = (i * ratio).roundToInt().coerceIn(0, frame - 1)
                val window = 0.5 - 0.5 * cos(2.0 * PI * i / (frame - 1))
                val dst = pos + i
                out[dst] += (segment[sourceIndex] * window).toFloat()
                weight[dst] += window.toFloat()
            }
            pos += hop
        }
        val result = ShortArray(input.size)
        for (i in result.indices) {
            val v = if (weight[i] > 1e-5) out[i] / weight[i] else x[i]
            result[i] = (v.coerceIn(-1f, 1f) * 32767f).roundToInt().toShort()
        }
        return result
    }

    private fun estimatePitch(a: FloatArray, sr: Int): Double {
        val minLag = sr / 1000
        val maxLag = min(sr / 70, a.size / 2)
        var bestLag = -1
        var best = 0.0
        for (lag in minLag..maxLag) {
            var corr = 0.0
            var energy1 = 0.0
            var energy2 = 0.0
            val limit = a.size - lag
            var i = 0
            while (i < limit) {
                val v1 = a[i].toDouble(); val v2 = a[i + lag].toDouble()
                corr += v1 * v2; energy1 += v1 * v1; energy2 += v2 * v2
                i += 2
            }
            val norm = corr / sqrt(energy1 * energy2 + 1e-12)
            if (norm > best) { best = norm; bestLag = lag }
        }
        if (bestLag < 0 || best < 0.55) return -1.0
        return sr.toDouble() / bestLag
    }

    private fun nearestScaleMidi(midi: Double, scale: IntArray): Double {
        val baseOctave = floor(midi / 12.0).toInt() * 12
        var best = midi
        var distance = Double.MAX_VALUE
        for (oct in -1..1) for (note in scale) {
            val candidate = (baseOctave + oct * 12 + note).toDouble()
            val d = abs(candidate - midi)
            if (d < distance) { distance = d; best = candidate }
        }
        return best
    }
}

data class ParsedWav(val samples: ShortArray, val sampleRate: Int)

object Wav {
    fun read(bytes: ByteArray): ParsedWav {
        require(bytes.size > 44) { "WAV dosyası çok kısa" }
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        require(String(bytes, 0, 4) == "RIFF" && String(bytes, 8, 4) == "WAVE") { "Geçerli WAV değil" }
        var offset = 12; var channels = 1; var rate = 44100; var bits = 16; var dataOffset = -1; var dataSize = 0
        while (offset + 8 <= bytes.size) {
            val id = String(bytes, offset, 4)
            val size = b.getInt(offset + 4).coerceAtLeast(0)
            if (id == "fmt " && offset + 24 <= bytes.size) {
                channels = b.getShort(offset + 10).toInt()
                rate = b.getInt(offset + 12)
                bits = b.getShort(offset + 22).toInt()
            } else if (id == "data") { dataOffset = offset + 8; dataSize = min(size, bytes.size - dataOffset); break }
            offset += 8 + size + (size % 2)
        }
        require(dataOffset >= 0 && bits == 16 && channels in 1..2) { "Yalnızca 16-bit PCM mono/stereo WAV desteklenir" }
        val frames = dataSize / (2 * channels)
        val samples = ShortArray(frames)
        var p = dataOffset
        for (i in 0 until frames) {
            var sum = 0
            repeat(channels) { sum += b.getShort(p).toInt(); p += 2 }
            samples[i] = (sum / channels).toShort()
        }
        return ParsedWav(samples, rate)
    }

    fun write(samples: ShortArray, sr: Int): ByteArray {
        val dataSize = samples.size * 2
        val out = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()); out.putInt(36 + dataSize); out.put("WAVE".toByteArray())
        out.put("fmt ".toByteArray()); out.putInt(16); out.putShort(1); out.putShort(1)
        out.putInt(sr); out.putInt(sr * 2); out.putShort(2); out.putShort(16)
        out.put("data".toByteArray()); out.putInt(dataSize)
        samples.forEach { out.putShort(it) }
        return out.array()
    }
}
