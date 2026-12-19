package com.ultron.ai

import android.Manifest
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import java.util.Locale

/** Phone actions shared by the app screen and the background "Hey Ultron" service. */
class Actions(private val ctx: Context) {

    private val alias = mapOf(
        "instagram" to "com.instagram.android", "इंस्टाग्राम" to "com.instagram.android",
        "whatsapp" to "com.whatsapp", "व्हाट्सएप" to "com.whatsapp", "व्हाट्सऐप" to "com.whatsapp", "व्हॉट्सअ‍ॅप" to "com.whatsapp",
        "youtube" to "com.google.android.youtube", "यूट्यूब" to "com.google.android.youtube",
        "chrome" to "com.android.chrome", "क्रोम" to "com.android.chrome",
        "facebook" to "com.facebook.katana", "फेसबुक" to "com.facebook.katana",
        "telegram" to "org.telegram.messenger", "टेलीग्राम" to "org.telegram.messenger",
        "snapchat" to "com.snapchat.android", "स्नैपचैट" to "com.snapchat.android",
        "gmail" to "com.google.android.gm", "जीमेल" to "com.google.android.gm",
        "maps" to "com.google.android.apps.maps", "मैप" to "com.google.android.apps.maps",
        "spotify" to "com.spotify.music", "स्पॉटिफाई" to "com.spotify.music"
    )

    // Hindi / Marathi spellings of common contact names -> how they are usually saved
    private val relatives = mapOf(
        "मॉम" to listOf("mom", "mummy", "maa", "mother"), "मम्मी" to listOf("mummy", "mom", "maa", "mother"),
        "माँ" to listOf("maa", "mom", "mummy", "mother"), "मां" to listOf("maa", "mom", "mummy", "mother"),
        "आई" to listOf("aai", "mom", "mummy", "maa"),
        "पापा" to listOf("papa", "dad", "father"), "डैड" to listOf("dad", "papa", "father"),
        "बाबा" to listOf("baba", "papa", "dad"),
        "भाई" to listOf("bhai", "brother"), "दीदी" to listOf("didi", "sister"),
        "ताई" to listOf("tai", "didi", "sister"), "दादा" to listOf("dada"),
        "mother" to listOf("mom", "mummy", "maa"), "father" to listOf("dad", "papa"),
        "mummy" to listOf("mom", "maa", "mother"), "mom" to listOf("mummy", "maa", "mother"),
        "dad" to listOf("papa", "father")
    )

    private fun start(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    fun launchPkg(p: String): Boolean {
        val i = ctx.packageManager.getLaunchIntentForPackage(p) ?: return false
        start(i)
        return true
    }

    fun answer(): String = try {
        (ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).acceptRingingCall(); "ok"
    } catch (e: SecurityException) { "perm" } catch (e: Exception) { "err" }

    fun endCall(): String = try {
        if (Build.VERSION.SDK_INT >= 28) {
            (ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager).endCall(); "ok"
        } else "err"
    } catch (e: SecurityException) { "perm" } catch (e: Exception) { "err" }

    fun call(n: String): String = try {
        val tm = ctx.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
        tm.placeCall(Uri.fromParts("tel", n, null), Bundle()); "ok"
    } catch (e: SecurityException) { "perm" } catch (e: Exception) { "err" }

    fun sms(n: String, m: String): String = try {
        @Suppress("DEPRECATION") val s = SmsManager.getDefault()
        s.sendMultipartTextMessage(n, null, s.divideMessage(m), null, null); "ok"
    } catch (e: SecurityException) { "perm" } catch (e: Exception) { "err" }

    fun hasContactsPermission(): Boolean =
        ctx.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Returns a phone number for a spoken target: either digits, or a contact name. */
    fun resolveNumber(target: String): String? {
        val t = target.trim()
        if (Regex("^\\+?[\\d\\s-]{6,16}$").matches(t)) return t.replace(Regex("[\\s-]"), "")
        return findContact(t)
    }

    private fun findContact(name: String): String? {
        val q = name.trim().lowercase(Locale.ROOT)
        if (q.isEmpty() || !hasContactsPermission()) return null
        val cands = LinkedHashSet<String>()
        cands.add(q)
        relatives[q]?.let { cands.addAll(it) }
        var best: String? = null
        var bestScore = 0
        try {
            val c = ctx.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER
                ), null, null, null
            )
            if (c != null) {
                while (c.moveToNext()) {
                    val dn = (c.getString(0) ?: "").lowercase(Locale.ROOT)
                    val num = c.getString(1) ?: continue
                    for (k in cands) {
                        val s = when {
                            dn == k -> 3
                            dn.startsWith(k) -> 2
                            dn.contains(k) -> 1
                            else -> 0
                        }
                        if (s > bestScore) { bestScore = s; best = num }
                    }
                }
                c.close()
            }
        } catch (e: Exception) { return null }
        return best
    }

    fun openApp(name: String): String {
        val n = name.lowercase(Locale.ROOT).trim()
        if (n.isEmpty()) return "notfound"
        for ((k, p) in alias) if (n.contains(k) && launchPkg(p)) return "ok"
        try {
            when {
                n.contains("camera") || n.contains("कैमरा") -> { start(Intent(MediaStore.ACTION_IMAGE_CAPTURE)); return "ok" }
                n.contains("setting") || n.contains("सेटिंग") -> { start(Intent(Settings.ACTION_SETTINGS)); return "ok" }
                n.contains("phone") || n.contains("dialer") || n.contains("फोन") -> { start(Intent(Intent.ACTION_DIAL)); return "ok" }
                n.contains("files") || n.contains("फाइल") -> { start(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)); return "ok" }
            }
        } catch (e: Exception) { }
        val pm = ctx.packageManager
        val l = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        for (r in l) {
            if (r.loadLabel(pm).toString().lowercase(Locale.ROOT).contains(n) && launchPkg(r.activityInfo.packageName)) return "ok"
        }
        return "notfound"
    }
}
