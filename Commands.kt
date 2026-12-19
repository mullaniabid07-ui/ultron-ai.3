package com.ultron.ai

import java.util.Locale

/** Understands spoken / typed commands in Hindi, English and Marathi and runs them. */
class Commands(private val a: Actions) {

    private val I = RegexOption.IGNORE_CASE

    private fun t(lang: String, hi: String, en: String, mr: String): String =
        when (lang) { "en" -> en; "mr" -> mr; else -> hi }

    private val smsWords = """(?:sms|message|text|मैसेज|मेसेज|एसएमएस|संदेश)"""
    private val verbs = setOf("भेजो", "भेज", "करो", "कर दो", "पाठवा", "पाठव", "send")

    private val smsEn = Regex("""^(?:send\s+(?:a\s+)?)?$smsWords\s+(?:to\s+)?(\S+)\s+(?:saying\s+|that\s+|कि\s+|की\s+)?(.+)$""", I)
    private val smsHi = Regex("""^(\S+)\s+(?:को|ला)\s+$smsWords\s+(?:(?:भेजो|भेज|करो|कर दो|पाठवा|पाठव|send)\s+)?(.+)$""", I)
    private val callEn = Regex("""^(?:please\s+)?(?:call|phone|dial|कॉल|फोन|फ़ोन)\s+(?:to\s+)?(.+?)(?:\s+(?:please|plz|करो|कर दो|कर|लगाओ|लगा दो|लगा|करा))?$""", I)
    private val callHi = Regex("""^(.+?)\s+(?:को|ला)\s+(?:कॉल|फोन|फ़ोन|call|phone)(?:\s+(?:करो|कर दो|कर|लगाओ|लगा दो|लगा|करा|please))?$""", I)
    private val endRe = Regex("""end call|hang up|disconnect|cut the call|कॉल कट|कट कर|कॉल बंद|कॉल खत्म|फोन रख|कॉल काट|कॉल संपव|फोन ठेव""", I)
    private val ansRe = Regex("""answer|pick up|receive|कॉल उठा|फोन उठा|रिसीव|आंसर|आन्सर|कॉल घे|फोन उचल""", I)
    private val openEn = Regex("""^(?:please\s+)?(?:open|launch|start|ओपन|खोलो)\s+(.+)$""", I)
    private val openHi = Regex("""^(.+?)\s+(?:खोलो|खोल दो|खोल|ओपन करो|ओपन कर|चालू करो|चालू कर|चलाओ|चला|उघडा|उघड|सुरू करा|सुरू कर)$""", I)
    private val tailWords = Regex("""\s*(?:कर दो|करो|कर|दो|please|app|ऐप)\s*$""", I)

    private fun res(r: String, lang: String, okMsg: String): String = when (r) {
        "ok" -> okMsg
        "perm" -> t(lang, "Permission चाहिए, Settings में Ultron AI को allow करो", "I need permission. Please allow it in Settings.", "Permission हवी आहे, Settings मध्ये allow करा")
        "notfound" -> t(lang, "ये ऐप नहीं मिला", "I could not find that app", "ही app सापडली नाही")
        else -> t(lang, "ये नहीं हो पाया", "That did not work", "हे झाले नाही")
    }

    /** Returns the reply to speak, or "" if the command was not understood. */
    fun handle(raw: String, lang: String): String {
        val c = raw.trim().trim('.', ',', '!', '?', '।').trim()
        if (c.isEmpty()) return ""

        // SMS
        val sm = smsEn.find(c) ?: smsHi.find(c)
        if (sm != null) {
            val who = sm.groupValues[1]
            val body = sm.groupValues[2].trim()
            if (body.isEmpty() || body in verbs) {
                return t(lang, "क्या मैसेज भेजूँ? ऐसे बोलो: Ultron message $who और फिर मैसेज", "What should the message say?", "काय message पाठवू?")
            }
            val num = a.resolveNumber(who)
                ?: return t(lang, "$who का नंबर नहीं मिला", "I could not find a number for $who", "$who चा नंबर सापडला नाही")
            return res(a.sms(num, body), lang, t(lang, "$who को मैसेज भेज दिया", "Message sent to $who", "$who ला message पाठवला"))
        }

        if (endRe.containsMatchIn(c)) return res(a.endCall(), lang, t(lang, "कॉल कट कर दिया", "Call ended", "कॉल कट केला"))
        if (ansRe.containsMatchIn(c)) return res(a.answer(), lang, t(lang, "कॉल उठा लिया", "Call answered", "कॉल उचलला"))

        // Call
        val cm = callEn.find(c) ?: callHi.find(c)
        if (cm != null) {
            val who = cm.groupValues[1].trim()
            val num = a.resolveNumber(who)
                ?: return if (!a.hasContactsPermission())
                    t(lang, "Contacts की permission चाहिए", "I need contacts permission", "Contacts ची permission हवी")
                else t(lang, "$who का नंबर नहीं मिला", "I could not find a number for $who", "$who चा नंबर सापडला नाही")
            return res(a.call(num), lang, t(lang, "$who को कॉल लगा रहा हूँ", "Calling $who", "$who ला कॉल करतोय"))
        }

        // Open app
        val om = openEn.find(c) ?: openHi.find(c)
        if (om != null) {
            val name = om.groupValues[1].replace(tailWords, "").trim()
            return res(a.openApp(name), lang, t(lang, "$name खोल दिया", "Opened $name", "$name उघडले"))
        }
        return ""
    }

    fun notUnderstood(lang: String): String =
        t(lang, "समझ नहीं आया", "Sorry, I did not understand", "समजले नाही")

    fun listening(lang: String, name: String): String =
        t(lang, "जी $name?", "Yes $name?", "बोला $name?")

    @Suppress("unused")
    private fun lower(s: String) = s.lowercase(Locale.ROOT)
}
