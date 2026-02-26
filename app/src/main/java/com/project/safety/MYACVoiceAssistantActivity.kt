package com.project.safety

import android.Manifest
import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.AnimatorSet
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.project.safety.activities.NearbyPlacesActivity
import java.util.Locale

class MYACVoiceAssistantActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tvStatus: TextView
    private lateinit var tvRecognized: TextView
    private lateinit var btnMic: FrameLayout
    private lateinit var btnClose: Button
    private lateinit var viewPulseOuter: View
    private lateinit var viewPulseInner: View

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null
    private var isTTSReady = false
    private var isListening = false

    private val pulseAnimSet = AnimatorSet()
    private val handler = Handler(Looper.getMainLooper())

    // ─── Greetings MYAC can reply to ───────────────────────────────────────────
    private val greetingKeywords = listOf("hello", "hi", "hey", "how are you", "what's up", "whats up", "good morning", "good evening")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_myac_assistant)

        // Bind views
        tvStatus       = findViewById(R.id.tvMYACStatus)
        tvRecognized   = findViewById(R.id.tvRecognizedText)
        btnMic         = findViewById(R.id.btnMicCenter)
        btnClose       = findViewById(R.id.btnCloseMYAC)
        viewPulseOuter = findViewById(R.id.viewPulseOuter)
        viewPulseInner = findViewById(R.id.viewPulseInner)

        // Init TTS
        textToSpeech = TextToSpeech(this, this)

        // Init SpeechRecognizer
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer?.setRecognitionListener(recognitionListener)
        } else {
            tvStatus.text = "Speech recognition not available on this device"
        }

        btnMic.setOnClickListener {
            if (isListening) stopListening() else startListening()
        }

        btnClose.setOnClickListener { finish() }

        // Auto-start listening after TTS is ready; kick it off immediately if already ready
        startListeningWhenReady()
    }

    // ─── TTS init callback ──────────────────────────────────────────────────────
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            textToSpeech?.language = Locale.US
            isTTSReady = true
            // Greet the user on open
            speak("Hello! I am MYAC, your safety assistant. How can I help you?")
            handler.postDelayed({ startListening() }, 2500)
        }
    }

    // ─── Start / stop listening ─────────────────────────────────────────────────
    private fun startListeningWhenReady() {
        // If TTS hasn't finished init yet we wait; the onInit callback will start listening
    }

    private fun startListening() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Microphone permission is required", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer?.startListening(intent)
        isListening = true
        tvStatus.text = "Listening..."
        startPulseAnimation()
    }

    private fun stopListening() {
        speechRecognizer?.stopListening()
        isListening = false
        tvStatus.text = "Tap mic to speak..."
        stopPulseAnimation()
    }

    // ─── Pulse animation ────────────────────────────────────────────────────────
    private fun startPulseAnimation() {
        val outerScaleX = ObjectAnimator.ofFloat(viewPulseOuter, "scaleX", 1f, 1.4f, 1f).apply {
            duration = 1000; repeatCount = ObjectAnimator.INFINITE
        }
        val outerScaleY = ObjectAnimator.ofFloat(viewPulseOuter, "scaleY", 1f, 1.4f, 1f).apply {
            duration = 1000; repeatCount = ObjectAnimator.INFINITE
        }
        val outerAlpha  = ObjectAnimator.ofFloat(viewPulseOuter, "alpha", 0.5f, 0.0f, 0.5f).apply {
            duration = 1000; repeatCount = ObjectAnimator.INFINITE
        }
        val innerScaleX = ObjectAnimator.ofFloat(viewPulseInner, "scaleX", 1f, 1.25f, 1f).apply {
            duration = 1000; repeatCount = ObjectAnimator.INFINITE
        }
        val innerScaleY = ObjectAnimator.ofFloat(viewPulseInner, "scaleY", 1f, 1.25f, 1f).apply {
            duration = 1000; repeatCount = ObjectAnimator.INFINITE
        }
        val innerAlpha  = ObjectAnimator.ofFloat(viewPulseInner, "alpha", 0.7f, 0.2f, 0.7f).apply {
            duration = 1000; repeatCount = ObjectAnimator.INFINITE
        }

        pulseAnimSet.apply {
            playTogether(outerScaleX, outerScaleY, outerAlpha, innerScaleX, innerScaleY, innerAlpha)
            interpolator = AccelerateDecelerateInterpolator()
        }
        pulseAnimSet.start()
    }

    private fun stopPulseAnimation() {
        pulseAnimSet.cancel()
        viewPulseOuter.scaleX = 1f; viewPulseOuter.scaleY = 1f; viewPulseOuter.alpha = 0.4f
        viewPulseInner.scaleX = 1f; viewPulseInner.scaleY = 1f; viewPulseInner.alpha = 0.6f
    }

    // ─── Speech recognition listener ───────────────────────────────────────────
    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            tvStatus.text = "Listening... speak now!"
        }

        override fun onBeginningOfSpeech() {
            tvStatus.text = "I'm hearing you..."
        }

        override fun onRmsChanged(rmsdB: Float) {}

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            isListening = false
            stopPulseAnimation()
            tvStatus.text = "Processing..."
        }

        override fun onError(error: Int) {
            isListening = false
            stopPulseAnimation()
            val msg = when (error) {
                SpeechRecognizer.ERROR_NO_MATCH         -> "Couldn't understand. Try again!"
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT   -> "No speech detected. Tap mic to retry."
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY  -> "Recognizer busy. Please wait."
                SpeechRecognizer.ERROR_NETWORK          -> "No internet. Speech needs connectivity."
                else                                     -> "Error. Tap mic to retry."
            }
            tvStatus.text = msg
        }

        override fun onResults(results: Bundle?) {
            isListening = false
            stopPulseAnimation()
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val text = matches?.firstOrNull() ?: return
            handleVoiceCommand(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull() ?: return
            tvRecognized.text = "\"$partial\""
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    // ─── Command parser ──────────────────────────────────────────────────────────
    private fun handleVoiceCommand(text: String) {
        val lower = text.lowercase(Locale.getDefault())
        tvRecognized.text = "\"$text\""

        when {
            // ── Greetings ──────────────────────────────────────────────────────
            greetingKeywords.any { lower.contains(it) } -> {
                val replies = listOf(
                    "Hello! I'm doing great, thank you! How can I help you stay safe today?",
                    "Hi there! I'm MYAC, always here for your safety. What can I do for you?",
                    "Hey! I'm fully powered and ready to help you."
                )
                val reply = replies.random()
                tvStatus.text = reply
                speak(reply)
            }

            // ── Live Location ──────────────────────────────────────────────────
            lower.contains("live location") || lower.contains("location") || lower.contains("track") -> {
                respond("Opening Live Location", "Opening Live Location for you.") {
                    startActivity(Intent(this, LiveLocationActivity::class.java))
                }
            }

            // ── Emergency Contacts ─────────────────────────────────────────────
            lower.contains("contact") || lower.contains("emergency contact") -> {
                respond("Opening Contacts", "Opening Emergency Contacts.") {
                    startActivity(Intent(this, EmergencyContactsActivity::class.java))
                }
            }

            // ── Fake Call ──────────────────────────────────────────────────────
            lower.contains("fake call") || lower.contains("fake") || lower.contains("call") -> {
                respond("Opening Fake Call", "Opening Fake Call for you.") {
                    startActivity(Intent(this, FakeCallActivity::class.java))
                }
            }

            // ── Incident Report ────────────────────────────────────────────────
            lower.contains("report") || lower.contains("incident") -> {
                respond("Opening Report", "Opening Incident Report.") {
                    startActivity(Intent(this, IncidentReportActivity::class.java))
                }
            }

            // ── Safety Tips ────────────────────────────────────────────────────
            lower.contains("safety tip") || lower.contains("tip") -> {
                respond("Opening Safety Tips", "Opening Safety Tips for you.") {
                    startActivity(Intent(this, SafetyTipsActivity::class.java))
                }
            }

            // ── Settings ───────────────────────────────────────────────────────
            lower.contains("setting") -> {
                respond("Opening Settings", "Opening Settings.") {
                    startActivity(Intent(this, SettingsActivity::class.java))
                }
            }

            // ── Voice Alert ────────────────────────────────────────────────────
            lower.contains("voice alert") || lower.contains("voice") || lower.contains("alert") -> {
                respond("Opening Voice Alert", "Opening Voice Alert.") {
                    val i = Intent(this, VoiceMessageActivity::class.java)
                    i.putExtra("EMERGENCY_MODE", true)
                    startActivity(i)
                }
            }

            // ── Safe Places / Nearby ───────────────────────────────────────────
            lower.contains("safe place") || lower.contains("nearby") || lower.contains("places") -> {
                respond("Opening Safe Places", "Opening Nearby Safe Places for you.") {
                    startActivity(Intent(this, NearbyPlacesActivity::class.java))
                }
            }

            // ── Safety Timer ───────────────────────────────────────────────────
            lower.contains("safety timer") || lower.contains("timer") -> {
                respond("Opening Safety Timer", "Opening Safety Timer for you.") {
                    startActivity(Intent(this, SafetyTimerActivity::class.java))
                }
            }

            // ── AI Threat ──────────────────────────────────────────────────────
            lower.contains("ai threat") || lower.contains("ai") || lower.contains("threat") -> {
                respond("Opening AI Threat", "Opening AI Threat Detection.") {
                    startActivity(Intent(this, AIThreatDetectionActivity::class.java))
                }
            }

            // ── Offline SOS ────────────────────────────────────────────────────
            lower.contains("offline sos") || lower.contains("offline") || lower.contains("rural") -> {
                respond("Opening Offline SOS", "Opening Offline SOS and Rural Mode.") {
                    startActivity(Intent(this, OfflineSOSActivity::class.java))
                }
            }

            // ── Unknown ────────────────────────────────────────────────────────
            else -> {
                tvStatus.text = "Hmm, I didn't understand \"$text\". Try: \"Open contacts\" or \"Hello MYAC\"."
                speak("I didn't understand that. You can say things like open contacts, open fake call, or open settings.")
            }
        }
    }

    /** Speaks a TTS message and runs [action] after spoken text is finished using utterance callbacks */
    private fun respond(statusText: String, ttsMessage: String, action: (() -> Unit)? = null) {
        tvStatus.text = statusText
        speak(ttsMessage)
        if (action != null) {
            handler.postDelayed({ action() }, 1800)
        }
    }

    private fun speak(text: String) {
        if (isTTSReady) {
            textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "MYAC_UTT")
        }
    }

    // ─── Lifecycle ──────────────────────────────────────────────────────────────
    override fun onPause() {
        super.onPause()
        stopListening()
    }

    override fun onDestroy() {
        pulseAnimSet.cancel()
        speechRecognizer?.destroy()
        textToSpeech?.stop()
        textToSpeech?.shutdown()
        super.onDestroy()
    }
}
