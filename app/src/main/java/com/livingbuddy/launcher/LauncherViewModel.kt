package com.livingbuddy.launcher

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * App-wide state holder shared by the settings activity and the overlay service
 * (a plain singleton, so both see the same world, settings and chat state).
 */
class LauncherViewModel private constructor(app: Application) {
    companion object {
        @Volatile private var inst: LauncherViewModel? = null
        fun get(ctx: Context): LauncherViewModel = inst ?: synchronized(this) {
            inst ?: LauncherViewModel(ctx.applicationContext as Application).also { inst = it }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = app.getSharedPreferences("buddy_prefs", Context.MODE_PRIVATE)
    val settings = BuddySettings(prefs)
    val world = BuddyWorld(settings)
    private val dao = BuddyDb.get(app).dao()
    private val installId: String = prefs.getString("installId", null) ?: UUID.randomUUID().toString().also {
        prefs.edit().putString("installId", it).apply()
    }

    /** true while the overlay is on screen (the user is on the home screen) */
    var homeVisible by mutableStateOf(false)
        private set

    var menuTarget by mutableStateOf<String?>(null)   // action menu (after 3 s hold)
    var chatTarget by mutableStateOf<String?>(null)   // chat sheet
    var panelOpen by mutableStateOf(false)
    var lastReply by mutableStateOf<String?>(null)

    /** set when the buddy engine hits an exception: shows the log screen and turns the buddies off instead of crashing */
    var errorTrace by mutableStateOf<String?>(null)

    init {
        world.onSound = { s ->
            val extra = if (s == Snd.Boom || s == Snd.Launch) settings.rocketSound.value else 1f
            SoundFx.play(s, settings.volume.value * extra)
        }
    }

    fun reportError(e: Throwable) {
        if (errorTrace != null) return
        settings.enabled.set(false)
        errorTrace = "Buddy engine error (buddies turned off)\n" + CrashGuard.stack(e)
    }

    fun updateHomeVisible(v: Boolean) { homeVisible = v }

    fun chat(buddyId: String, text: String) {
        val b = world.find(buddyId) ?: return
        val msg = text.trim()
        if (msg.isEmpty()) return
        scope.launch {
            val mem = settings.memoryOn.value
            val extracted = if (mem) MemoryRules.extractName(msg) else null
            if (extracted != null) dao.put(MemoryItem("userName", extracted))
            val name = extracted ?: if (mem) dao.get("userName") else null
            val hist = if (mem) dao.recent(buddyId, 6).reversed() else emptyList()
            if (mem) dao.addChat(ChatMsg(0, buddyId, "user", msg, System.currentTimeMillis()))
            val reply = withContext(Dispatchers.IO) {
                BuddyAi.reply(
                    b.profile, b.mood, settings.lang(), msg, name, hist,
                    settings.backendUrl.value, installId, settings.aiOn.value,
                )
            }
            world.userTouched(b)
            world.sayText(b, reply.text)
            lastReply = b.profile.name + ": " + reply.text
            applyEmotion(b, reply.emotion)
            applyGesture(b, reply.gesture)
            if (mem) {
                dao.addChat(ChatMsg(0, buddyId, "assistant", reply.text, System.currentTimeMillis()))
                dao.trim(200)
            }
        }
    }

    private fun applyEmotion(b: BuddySim, e: String) {
        val m = Mood.values().firstOrNull { it.name.equals(e, ignoreCase = true) } ?: return
        b.mood = m
        b.moodLock = 10f
    }

    private fun applyGesture(b: BuddySim, g: String) {
        when (g.lowercase()) {
            "dance" -> world.userAction(b, "dance")
            "sleep" -> world.userAction(b, "sleep")
            "gadget" -> world.userAction(b, "gadget")
            "rocket" -> world.userAction(b, "rocket")
            "wave" -> { b.act = Act.Wave; b.timer = 1.8f }
            "laugh" -> { b.act = Act.Laugh; b.timer = 2f }
            "angry" -> { b.act = Act.FoldArms; b.timer = 2.5f }
        }
    }

    fun clearMemory() { scope.launch { dao.clearMemory() } }
    fun clearChats() { scope.launch { dao.clearChats() } }
}

