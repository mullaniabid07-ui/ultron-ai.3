package com.ultron.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * Listens for "Hey Ultron" while the app is closed / screen is off.
 * It only acts after hearing the wake word, and only on what the owner says.
 */
class WakeService : Service() {

    companion object {
        const val ACTION_STOP = "com.ultron.ai.STOP"
        @Volatile var running = false

        fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("ultron", Context.MODE_PRIVATE)

        fun localeTag(lang: String) = when (lang) { "en" -> "en-IN"; "mr" -> "mr-IN"; else -> "hi-IN" }

        private val WAKE = Regex(
            "(?:hey|hi|hello|ok|okay|हे|है|हाय|हैलो|हेलो|ओके)?\\s*(?:ultron|ultran|oltron|altron|" +
                "अल्ट्र[ॉोाऑ]?[नण]|अल्त्र[ॉोा]?[नण]|आल्ट्र[ॉो]?[नण]|अलट्र[ॉो]?[नण]|अल्टर[ॉो]?[नण]|उल्ट्र[ॉो]?[नण])",
            RegexOption.IGNORE_CASE
        )
        private val POLITE = Regex("^(?:please|प्लीज़|प्लीज)\\s+", RegexOption.IGNORE_CASE)
    }

    private val main = Handler(Looper.getMainLooper())
    private var rec: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var commandMode = false
    private var speaking = false
    private var alive = false
    private var lang = "hi"
    private var userName = "User"
    private lateinit var cmds: Commands
    private val listenRun = Runnable { listen() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
        alive = true
        cmds = Commands(Actions(this))
        tts = TextToSpeech(this) { st ->
            if (st == TextToSpeech.SUCCESS) {
                ttsReady = true
                applyTtsLang()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) { resumeAfterSpeech() }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) { resumeAfterSpeech() }
                })
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs(this).edit().putBoolean("wake_on", false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(77, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(77, n)
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            prefs(this).edit().putBoolean("wake_on", false).apply()
            stopSelf()
            return START_NOT_STICKY
        }
        val p = prefs(this)
        lang = p.getString("lang", "hi") ?: "hi"
        userName = p.getString("name", "User") ?: "User"
        if (ttsReady) applyTtsLang()
        commandMode = false
        rec?.cancel()
        restart(300)
        return START_NOT_STICKY
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("ultron_wake", "Ultron Listening", NotificationManager.IMPORTANCE_LOW)
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, WakeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val open = PendingIntent.getActivity(
            this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        @Suppress("DEPRECATION")
        return Notification.Builder(this, "ultron_wake")
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("ULTRON Online")
            .setContentText("Say \"Hey Ultron\"")
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .build()
    }

    private fun applyTtsLang() {
        val r = tts?.setLanguage(Locale.forLanguageTag(localeTag(lang)))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.forLanguageTag("hi-IN"))
        }
    }

    private fun restart(delay: Long) {
        main.removeCallbacks(listenRun)
        main.postDelayed(listenRun, delay)
    }

    private fun listen() {
        if (!alive || speaking) return
        try {
            if (rec == null) {
                rec = SpeechRecognizer.createSpeechRecognizer(this)
                rec?.setRecognitionListener(listener)
            }
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag(lang))
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, packageName)
            rec?.startListening(i)
        } catch (e: Exception) {
            rec?.destroy(); rec = null
            restart(1500)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onError(error: Int) {
            if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                prefs(this@WakeService).edit().putBoolean("wake_on", false).apply()
                stopSelf()
                return
            }
            if (!speaking) commandMode = false
            if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                rec?.destroy(); rec = null
            }
            val quick = error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
            restart(if (quick) 250 else 1200)
        }

        override fun onResults(results: Bundle?) {
            val l = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION) ?: arrayListOf()
            process(l)
        }
    }

    private fun process(list: List<String>) {
        var cmd: String? = null
        if (commandMode) {
            commandMode = false
            val first = list.firstOrNull() ?: ""
            val m = WAKE.find(first)
            cmd = if (m != null) first.substring(m.range.last + 1) else first
        } else {
            for (s in list) {
                val m = WAKE.find(s)
                if (m != null) { cmd = s.substring(m.range.last + 1); break }
            }
        }
        if (cmd == null) { restart(100); return }

        val c = cmd.trim().trimStart(',', '.', '!', '?', ' ').trim().replace(POLITE, "")
        if (c.isEmpty()) {
            commandMode = true
            speak(cmds.listening(lang, userName))
            return
        }
        val out = try { cmds.handle(c, lang) } catch (e: Exception) { "" }
        speak(if (out.isEmpty()) cmds.notUnderstood(lang) else out)
    }

    private fun speak(text: String) {
        if (!ttsReady) { restart(300); return }
        speaking = true
        rec?.cancel()
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u" + System.nanoTime())
    }

    private fun resumeAfterSpeech() {
        main.post { speaking = false; restart(400) }
    }

    override fun onDestroy() {
        alive = false
        running = false
        main.removeCallbacksAndMessages(null)
        rec?.destroy(); rec = null
        tts?.shutdown(); tts = null
        super.onDestroy()
    }
}
