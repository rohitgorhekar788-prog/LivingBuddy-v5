package com.livingbuddy.launcher

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class BuddyReply(val text: String, val emotion: String, val gesture: String)

object BuddyAi {
    /** Tries the secure backend (if configured), otherwise falls back to the offline personality. */
    fun reply(
        profile: BuddyProfile, mood: Mood, lang: Lang, userText: String, userName: String?,
        history: List<ChatMsg>, backendUrl: String, installId: String, useAi: Boolean,
    ): BuddyReply {
        if (useAi && backendUrl.isNotBlank()) {
            try {
                return remote(profile, mood, lang, userText, userName, history, backendUrl, installId)
            } catch (e: Exception) {
                // fall through to offline
            }
        }
        return offline(profile, mood, lang, userText, userName)
    }

    private fun remote(
        profile: BuddyProfile, mood: Mood, lang: Lang, userText: String, userName: String?,
        history: List<ChatMsg>, backendUrl: String, installId: String,
    ): BuddyReply {
        val body = JSONObject().apply {
            put("buddy", JSONObject().put("id", profile.id).put("name", profile.name).put("personality", profile.personality))
            put("mood", mood.name.lowercase())
            put("lang", lang.name.lowercase())
            if (userName != null) put("userName", userName)
            put("history", JSONArray().also { arr ->
                history.forEach { arr.put(JSONObject().put("role", it.role).put("text", it.text)) }
            })
            put("message", userText)
        }
        val conn = (URL(backendUrl.trimEnd('/') + "/chat").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8000
            readTimeout = 15000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("X-Install-Id", installId)
        }
        conn.outputStream.use { it.write(body.toString().toByteArray()) }
        if (conn.responseCode != 200) throw IllegalStateException("http ${conn.responseCode}")
        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        val text = json.optString("text")
        if (text.isBlank()) throw IllegalStateException("empty")
        return BuddyReply(text, json.optString("emotion", "happy"), json.optString("gesture", "none"))
    }

    private class Rule(val keys: List<String>, val mr: String, val hi: String, val en: String, val gesture: String = "none", val emotion: String = "happy")

    private val rules = listOf(
        Rule(listOf("काय करतोयस", "काय करतोस", "kay kartoy", "क्या कर रहे", "what are you doing", "wassup", "what's up"),
            "काही नाही रे, फक्त माझ्या gadgets ची servicing करत होतो!", "कुछ नहीं यार, बस अपने gadgets की servicing कर रहा था!", "Nothing much, just servicing my gadgets!", "gadget"),
        Rule(listOf("झोप", "सो जा", "सोजा", "go to sleep", "sleep", "jhop"),
            "अरे, अजून थोडा वेळ खेळू दे ना!", "अरे, थोड़ी देर और खेलने दो ना!", "Aww, just a little more playtime!", "none", "sleepy"),
        Rule(listOf("पडला", "पडलास", "पडलं", "गिर गया", "गिर गए", "did you fall", "you fell", "padla"),
            "नाही रे! मी फक्त जमीन check करत होतो!", "नहीं यार! मैं बस ज़मीन चेक कर रहा था!", "No way! I was just checking the floor!", "laugh", "shy"),
        Rule(listOf("नाच", "डान्स", "डांस", "dance", "nach"),
            "चल तर मग! बघ माझा डान्स!", "चल फिर! देख मेरा डांस!", "Okay! Watch my moves!", "dance", "excited"),
        Rule(listOf("रॉकेट", "rocket", "रॉकेट लाँचर"),
            "रॉकेट? आज मजा येणार!", "रॉकेट? आज मज़ा आएगा!", "Rocket? Now we're talking!", "rocket", "naughty"),
        Rule(listOf("गॅजेट", "gadget", "गैजेट"),
            "थांब, बॅगमध्ये बघतो काय आहे!", "रुक, बैग में देखता हूँ क्या है!", "Wait, let me check my backpack!", "gadget", "curious"),
        Rule(listOf("हसव", "joke", "जोक", "विनोद", "चुटकुला"),
            "फोन आणि मी, दोघांचं चार्जिंग संपलं की दोघंही बंद!", "फ़ोन और मैं, दोनों की चार्जिंग खत्म तो दोनों बंद!", "Me and your phone: when our battery dies, we both shut up!", "laugh", "happy"),
        Rule(listOf("राग", "angry", "गुस्सा"),
            "मी रागावलो नाहीये... बरं थोडासा!", "मैं गुस्सा नहीं हूँ... अच्छा, थोड़ा सा!", "I'm not angry... okay, a little!", "angry", "angry"),
        Rule(listOf("hello", "hi", "hey", "नमस्कार", "हॅलो", "हाय", "नमस्ते", "namaste", "namaskar"),
            "नमस्कार! मी इथेच आहे, तुझ्या फोनमध्ये!", "नमस्ते! मैं यहीं हूँ, तेरे फ़ोन में!", "Hey there! I live right here in your phone!", "wave", "happy"),
    )

    private val fallback = mapOf(
        Lang.MR to listOf("हं... मग पुढे काय?", "हाहा, मजेशीर आहेस तू!", "मला हे आवडलं!", "अजून सांग ना!"),
        Lang.HI to listOf("हम्म... फिर आगे क्या?", "हाहा, तू मज़ेदार है!", "मुझे यह पसंद आया!", "और बताओ ना!"),
        Lang.EN to listOf("Hmm... and then?", "Haha, you're funny!", "I like that!", "Tell me more!"),
    )

    fun offline(profile: BuddyProfile, mood: Mood, lang: Lang, userText: String, userName: String?): BuddyReply {
        val t = userText.lowercase()
        val name = userName ?: ""
        if (t.contains("नाव") || t.contains("name") || t.contains("नाम")) {
            if (!t.contains("माझं") && !t.contains("my name") && !t.contains("मेरा")) {
                val txt = when (lang) {
                    Lang.MR -> "मी ${profile.name}! तुझं नाव काय?"
                    Lang.HI -> "मैं ${profile.name}! तुम्हारा नाम क्या है?"
                    Lang.EN -> "I'm ${profile.name}! What's your name?"
                }
                return BuddyReply(txt, "happy", "wave")
            }
            if (name.isNotBlank()) {
                val txt = when (lang) {
                    Lang.MR -> "वा $name! छान नाव आहे, लक्षात ठेवतो!"
                    Lang.HI -> "वाह $name! अच्छा नाम है, याद रखूँगा!"
                    Lang.EN -> "Nice to meet you, $name! I'll remember that!"
                }
                return BuddyReply(txt, "happy", "wave")
            }
        }
        for (r in rules) {
            if (r.keys.any { t.contains(it.lowercase()) }) {
                val txt = when (lang) { Lang.MR -> r.mr; Lang.HI -> r.hi; Lang.EN -> r.en }
                return BuddyReply(txt, r.emotion, r.gesture)
            }
        }
        val kind = when (mood) { Mood.Sleepy -> "sleepy"; Mood.Angry -> "angry"; Mood.Jealous -> "jealous"; else -> null }
        val txt = if (kind != null) Lines.get(kind, lang) else fallback.getValue(lang).random()
        return BuddyReply(txt, mood.name.lowercase(), "none")
    }
}
