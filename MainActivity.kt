package com.ultron.ai

import android.Manifest
import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.webkit.*
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var actions: Actions
    private lateinit var cmds: Commands
    private var fileCb: ValueCallback<Array<Uri>>? = null
    private var tts: TextToSpeech? = null
    private var ttsOk = false

    private fun lang(): String = WakeService.prefs(this).getString("lang", "hi") ?: "hi"

    private fun applyTtsLang() {
        val r = tts?.setLanguage(Locale.forLanguageTag(WakeService.localeTag(lang())))
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts?.setLanguage(Locale.forLanguageTag("hi-IN"))
        }
    }

    private fun hasMic() = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.statusBarColor = 0xFF050508.toInt()
        window.navigationBarColor = 0xFF07070B.toInt()
        actions = Actions(this)
        cmds = Commands(actions)
        tts = TextToSpeech(this) {
            if (it == TextToSpeech.SUCCESS) { ttsOk = true; applyTtsLang() }
        }
        web = WebView(this)
        setContentView(web)
        web.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            mediaPlaybackRequiresUserGesture = false
        }
        web.addJavascriptInterface(Bridge(), "Android")
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                w: WebView, cb: ValueCallback<Array<Uri>>, p: FileChooserParams
            ): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = cb
                startActivityForResult(p.createIntent(), 2)
                return true
            }
        }
        web.loadUrl("file:///android_asset/index.html")
        requestPermissions(
            arrayOf(
                Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE,
                Manifest.permission.ANSWER_PHONE_CALLS, Manifest.permission.READ_PHONE_STATE,
                Manifest.permission.SEND_SMS, Manifest.permission.READ_CONTACTS,
                "android.permission.POST_NOTIFICATIONS"
            ), 0
        )
        resumeWake()
    }

    private fun resumeWake() {
        if (WakeService.prefs(this).getBoolean("wake_on", false) && hasMic() && !WakeService.running) {
            try { startForegroundService(Intent(this, WakeService::class.java)) } catch (e: Exception) { }
        }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        resumeWake()
        js("refreshWake()")
    }

    private fun js(s: String) = runOnUiThread { web.evaluateJavascript(s, null) }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req == 1) {
            val t = if (res == RESULT_OK)
                data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: "" else ""
            js("onVoice(${JSONObject.quote(t)})")
        } else if (req == 2) {
            fileCb?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data))
            fileCb = null
        }
    }

    private fun start(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    override fun onDestroy() {
        tts?.shutdown()
        super.onDestroy()
    }

    inner class Bridge {
        @JavascriptInterface fun speak(t: String) {
            if (ttsOk) tts?.speak(t, TextToSpeech.QUEUE_FLUSH, null, "u")
        }

        @JavascriptInterface fun voice() = runOnUiThread {
            try {
                startActivityForResult(
                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, WakeService.localeTag(lang())), 1
                )
            } catch (e: Exception) { js("onVoice('')") }
        }

        /** Runs any typed/spoken command. Returns the reply text, or "" if not understood. */
        @JavascriptInterface fun command(t: String): String = try {
            cmds.handle(t, lang())
        } catch (e: Exception) { "" }

        @JavascriptInterface fun notUnderstood(): String = cmds.notUnderstood(lang())

        @JavascriptInterface fun setProfile(name: String, language: String) {
            val lg = if (language == "en" || language == "mr") language else "hi"
            WakeService.prefs(this@MainActivity).edit().putString("name", name).putString("lang", lg).apply()
            if (ttsOk) applyTtsLang()
            if (WakeService.running) {
                try { startForegroundService(Intent(this@MainActivity, WakeService::class.java)) } catch (e: Exception) { }
            }
        }

        /** "ok", "perm" (mic permission missing) or "unavail" (no speech engine). */
        @JavascriptInterface fun wake(on: Boolean): String {
            val p = WakeService.prefs(this@MainActivity)
            if (!on) {
                p.edit().putBoolean("wake_on", false).apply()
                stopService(Intent(this@MainActivity, WakeService::class.java))
                return "ok"
            }
            if (!hasMic()) return "perm"
            if (!SpeechRecognizer.isRecognitionAvailable(this@MainActivity)) return "unavail"
            p.edit().putBoolean("wake_on", true).apply()
            return try {
                startForegroundService(Intent(this@MainActivity, WakeService::class.java)); "ok"
            } catch (e: Exception) { "err" }
        }

        @JavascriptInterface fun wakeOn(): Boolean = WakeService.running

        @JavascriptInterface fun overlayOk(): Boolean = Settings.canDrawOverlays(this@MainActivity)

        @JavascriptInterface fun askOverlay() {
            try {
                start(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            } catch (e: Exception) { }
        }

        @JavascriptInterface fun batterySettings() {
            try { start(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } catch (e: Exception) { }
        }

        @JavascriptInterface fun launch(p: String): Boolean = actions.launchPkg(p)

        @JavascriptInterface fun openFiles() {
            try { start(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)) } catch (e: Exception) { }
        }

        @JavascriptInterface fun getApps(): String {
            val pm = packageManager
            val l = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            val arr = JSONArray()
            l.sortedBy { it.loadLabel(pm).toString().lowercase() }.forEach {
                arr.put(JSONObject().put("l", it.loadLabel(pm).toString()).put("p", it.activityInfo.packageName))
            }
            return arr.toString()
        }
    }
}
