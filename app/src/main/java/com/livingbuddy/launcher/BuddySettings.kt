package com.livingbuddy.launcher

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class FloatPref(private val p: SharedPreferences, private val key: String, def: Float) {
    var value by mutableFloatStateOf(p.getFloat(key, def))
        private set
    fun set(v: Float) { value = v; p.edit().putFloat(key, v).apply() }
}

class IntPref(private val p: SharedPreferences, private val key: String, def: Int) {
    var value by mutableIntStateOf(p.getInt(key, def))
        private set
    fun set(v: Int) { value = v; p.edit().putInt(key, v).apply() }
}

class BoolPref(private val p: SharedPreferences, private val key: String, def: Boolean) {
    var value by mutableStateOf(p.getBoolean(key, def))
        private set
    fun set(v: Boolean) { value = v; p.edit().putBoolean(key, v).apply() }
}

class StrPref(private val p: SharedPreferences, private val key: String, def: String) {
    var value by mutableStateOf(p.getString(key, def) ?: def)
        private set
    fun set(v: String) { value = v; p.edit().putString(key, v).apply() }
}

class BuddySettings(private val prefs: SharedPreferences) {
    val enabled = BoolPref(prefs, "enabled", true)
    val animSpeed = FloatPref(prefs, "animSpeed", 1f)
    val idleFreq = FloatPref(prefs, "idleFreq", 1f)
    val intensity = FloatPref(prefs, "intensity", 1f)
    val prankFreq = FloatPref(prefs, "prankFreq", 1.6f)
    val quiet = BoolPref(prefs, "quiet", false)
    val battery = BoolPref(prefs, "battery", false)
    val touchOn = BoolPref(prefs, "touchOn", true)
    val maxActive = IntPref(prefs, "maxActive", 2)
    val volume = FloatPref(prefs, "volume", 0.8f)
    val rocketSound = FloatPref(prefs, "rocketSound", 1f)
    val voiceOn = BoolPref(prefs, "voiceOn", true)
    val langName = StrPref(prefs, "lang", "MR")
    val memoryOn = BoolPref(prefs, "memoryOn", true)
    val aiOn = BoolPref(prefs, "aiOn", true)
    val backendUrl = StrPref(prefs, "backendUrl", "")
    val rocketInterval = FloatPref(prefs, "rocketInterval", 3f)
    val rocketContinuous = BoolPref(prefs, "rocketContinuous", false)
    val activeCsv = StrPref(prefs, "active", "naughty,funny")
    val favorite = StrPref(prefs, "favorite", "naughty")
    val points = IntPref(prefs, "points", 0)
    val unlockedCsv = StrPref(prefs, "unlocked", "")
    val followFinger = BoolPref(prefs, "followFinger", true)

    fun isUnlocked(id: String): Boolean {
        val p = Buddies.byId(id) ?: return false
        return p.cost == 0 || id in unlockedCsv.value.split(",")
    }

    fun unlock(id: String): Boolean {
        val p = Buddies.byId(id) ?: return false
        if (isUnlocked(id)) return true
        if (points.value < p.cost) return false
        points.set(points.value - p.cost)
        unlockedCsv.set((unlockedCsv.value.split(",").filter { it.isNotBlank() } + id).joinToString(","))
        return true
    }

    fun earn(n: Int) { points.set(points.value + n) }

    private val scales = mutableStateMapOf<String, Float>()
    private val hairs = mutableStateMapOf<String, Int>()
    private val shirts = mutableStateMapOf<String, Int>()
    private val accs = mutableStateMapOf<String, Int>()
    private val pitches = mutableStateMapOf<String, Float>()

    init {
        for (b in Buddies.all) {
            scales[b.id] = prefs.getFloat("scale_${b.id}", 1f)
            hairs[b.id] = prefs.getInt("hair_${b.id}", b.defaultHair)
            shirts[b.id] = prefs.getInt("shirt_${b.id}", -1)
            accs[b.id] = prefs.getInt("acc_${b.id}", b.defaultAcc)
            pitches[b.id] = prefs.getFloat("pitch_${b.id}", 1f)
        }
    }

    fun lang(): Lang = try { Lang.valueOf(langName.value) } catch (e: Exception) { Lang.MR }

    fun activeIds(): List<String> {
        val limit = if (battery.value) 1 else maxActive.value.coerceIn(1, 3)
        return activeCsv.value.split(",").filter { id -> Buddies.byId(id) != null && isUnlocked(id) }.take(limit)
    }

    fun isActive(id: String) = id in activeCsv.value.split(",")

    fun setActive(id: String, on: Boolean) {
        if (on && !isUnlocked(id)) return
        val cur = activeCsv.value.split(",").filter { it.isNotBlank() && Buddies.byId(it) != null }.toMutableList()
        cur.remove(id)
        if (on) cur.add(id)
        val limit = maxActive.value.coerceIn(1, 3)
        while (cur.size > limit) cur.removeAt(0)
        activeCsv.set(cur.joinToString(","))
    }

    fun buddyScale(id: String) = scales[id] ?: 1f
    fun setBuddyScale(id: String, v: Float) { scales[id] = v; prefs.edit().putFloat("scale_$id", v).apply() }

    fun look(id: String) = Look(hairs[id] ?: 0, shirts[id] ?: -1, accs[id] ?: 0)
    fun setHair(id: String, v: Int) { hairs[id] = v; prefs.edit().putInt("hair_$id", v).apply() }
    fun setShirt(id: String, v: Int) { shirts[id] = v; prefs.edit().putInt("shirt_$id", v).apply() }
    fun setAcc(id: String, v: Int) { accs[id] = v; prefs.edit().putInt("acc_$id", v).apply() }

    fun pitch(id: String) = pitches[id] ?: 1f
    fun setPitch(id: String, v: Float) { pitches[id] = v; prefs.edit().putFloat("pitch_$id", v).apply() }
}
