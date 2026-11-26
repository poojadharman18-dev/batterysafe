package com.example.batterysafe

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Bundle
import android.os.CountDownTimer
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.widget.*
import java.util.Locale

class AlertActivity : Activity() {
    private var tts: TextToSpeech? = null
    private var timer: CountDownTimer? = null
    private var sr: SpeechRecognizer? = null
    private var tries = 0
    private var finished = false
    private var onSend: () -> Unit = {}
    private var onCancel: () -> Unit = {}
    private lateinit var voiceInfo: TextView

    private val cancelWords = listOf("வேண்டாம்", "கேன்சல்", "நிறுத்து", "venam", "venaam", "cancel", "no", "stop", "nillu")
    private val sendWords = listOf("அனுப்பு", "ஆமா", "ஆம்", "சரி", "anuppu", "aama", "yes", "send", "ok")

    private fun listen() {
        if (finished || tries >= 4) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) return
        tries++
        sr?.destroy()
        sr = SpeechRecognizer.createSpeechRecognizer(this)
        sr!!.setRecognitionListener(object : RecognitionListener {
            override fun onResults(b: Bundle?) {
                val said = (b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf())
                    .joinToString(" ").lowercase()
                voiceInfo.text = "🎤 Kettathu: $said"
                when {
                    cancelWords.any { said.contains(it) } -> { finished = true; onCancel() }
                    sendWords.any { said.contains(it) } -> { finished = true; onSend() }
                    else -> listen()
                }
            }
            override fun onError(e: Int) { if (!finished) window.decorView.postDelayed({ listen() }, 700) }
            override fun onReadyForSpeech(p: Bundle?) { voiceInfo.text = "🎤 Pesunga: \"anuppu\" illa \"venaam\"" }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onPartialResults(b: Bundle?) {}
            override fun onEvent(t: Int, b: Bundle?) {}
        })
        sr!!.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ta-IN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ta-IN")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val p = getSharedPreferences("p", MODE_PRIVATE)
        val numbers = Sender.numbers(this)

        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 96, 48, 48) }
        root.addView(TextView(this).apply { text = "Battery 2%! Yaruku anuppanum?"; textSize = 22f })
        val boxes = numbers.map { n ->
            CheckBox(this).apply { text = n; isChecked = true; textSize = 18f }.also { root.addView(it) }
        }
        val countdown = TextView(this).apply { textSize = 20f; setPadding(0, 24, 0, 8) }
        voiceInfo = TextView(this).apply { textSize = 16f }
        root.addView(countdown); root.addView(voiceInfo)
        val send = Button(this).apply { text = "SEND NOW (SMS + WhatsApp)" }
        val cancel = Button(this).apply { text = "Cancel auto-send" }
        root.addView(send); root.addView(cancel)
        val waBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(waBox)
        setContentView(ScrollView(this).apply { addView(root) })

        fun chosen() = numbers.filterIndexed { i, _ -> boxes[i].isChecked }

        fun showWhatsApp() {
            val text = Sender.text(this)
            waBox.removeAllViews()
            chosen().forEach { n ->
                waBox.addView(Button(this).apply {
                    this.text = "WhatsApp -> $n"
                    setOnClickListener {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$n?text=" + Uri.encode(text))))
                    }
                })
            }
        }

        fun doSend() {
            finished = true
            timer?.cancel()
            Sender.sendSms(this, chosen())
            countdown.text = "SMS anuppitten ✓ Ippo WhatsApp:"
            cancel.isEnabled = false
            showWhatsApp()
        }

        onSend = { doSend() }
        onCancel = { cancel.performClick() }
        send.setOnClickListener { doSend(); waBox.getChildAt(0)?.performClick() }
        cancel.setOnClickListener {
            finished = true
            timer?.cancel()
            p.edit().putBoolean("cancelAuto", true).apply()
            countdown.text = "Auto-send cancel aachu"
        }

        if (p.getBoolean("sent", false)) {
            finished = true
            countdown.text = "SMS already anuppiyaachu ✓"; cancel.isEnabled = false; showWhatsApp()
        } else {
            timer = object : CountDownTimer(30000, 1000) {
                override fun onTick(ms: Long) { countdown.text = "${ms / 1000} vinaadi la thaanaa anuppum…" }
                override fun onFinish() { doSend() }
            }.start()
        }

        // Tamil voice: pesum, apram ketkum
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                val r = tts!!.setLanguage(Locale("ta", "IN"))
                val ok = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
                val msg = if (ok) "பேட்டரி இரண்டு சதவீதம். செய்தி அனுப்பட்டுமா? அனுப்பு என்றோ, வேண்டாம் என்றோ சொல்லுங்கள். சொல்லாவிட்டால் முப்பது வினாடியில் தானாக அனுப்பும்."
                else { tts!!.setLanguage(Locale.ENGLISH); "Battery two percent. Shall I send the message? Say send, or no. If you say nothing, it will send in thirty seconds." }
                tts!!.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onError(id: String?) {}
                    override fun onDone(id: String?) { runOnUiThread { listen() } }
                })
                val params = Bundle().apply { putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM) }
                tts!!.speak(msg, TextToSpeech.QUEUE_FLUSH, params, "alert")
            }
        }
    }

    override fun onDestroy() { finished = true; timer?.cancel(); sr?.destroy(); tts?.shutdown(); super.onDestroy() }
}
