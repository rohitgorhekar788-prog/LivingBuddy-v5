package com.livingbuddy.launcher

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

enum class Act {
    Idle, Walk, Run, Sleep, Jump, Wave, Surprised, Dance, FoldArms, Laugh, Fall, GetUp,
    Aim, Backpack, Frozen, Fly, Stretch, Selfie, Cry, Gadget, Approach, Sit, Hide, Push, Reach
}

enum class Choice { Walk, Idle, Sleep, Dance, Stretch, Selfie, Laugh, FoldArms, Cry, Hop, Wave, Gadget, Social, Sit, Hide, Push, Carry, Rocket }
enum class IconTask { None, Hide, Push, Carry }
enum class Pending { None, Rocket, Gadget }
enum class SocialKind { HighFive, Wake, Push, DanceTogether, Argue, Gift, Steal }
class Social(val kind: SocialKind, val partnerId: String)

/**
 * One buddy: body state + brain (mood, energy, cooldowns, history).
 * The scheduler scores every possible activity with mood/energy/personality, penalises recent repeats,
 * honours cooldowns and user settings, then picks the best (with noise). It is NOT a random animation player.
 */
class BuddySim(val profile: BuddyProfile) {
    var look = Look(profile.defaultHair, -1, profile.defaultAcc)
    var userScale = 1f
    var x = 0f
    var y = 0f
    var facing = 1
    var act = Act.Idle
    var timer = 1f
    var phase = Random.nextFloat() * 10f
    var mood = profile.baseMood
    var energy = 0.8f
    var dragging = false
    var curId = "ground"
    private var initialized = false

    // jumping
    private var jumpFrom = Offset.Zero
    private var jumpTo = Offset.Zero
    private var jumpT = 0f
    private var jumpH = 0.9f
    private var jumpDur = 0.65f
    var targetX = 0f

    // social / gadgets / rocket
    var social: Social? = null
    var pending = Pending.None
    var pendingGadget: Gadget? = null
    var gadget: Gadget? = null
    var gadgetT = 0f
    var done = false
    var reloading = false
    var recoilT = 0f
    var afterFallRevenge: String? = null

    // visual effect state
    var alpha = 1f
    var alphaTarget = 1f
    var scaleMul = 1f
    var scaleTarget = 1f
    var shrinkT = 0f
    var cloakT = 0f
    var superJumpT = 0f
    var holoT = 0f
    var droneT = 0f
    var sootT = 0f
    var frozenT = 0f
    var flyKind = 0          // 0 none, 1 jetpack, 2 umbrella
    var flyT = 0f
    var flyTx = 0f
    var flyTy = 0f
    var doorAt: Offset? = null
    var doorKind = 0
    var talking = false
    var viseme = 0
    var visemeT = 0L
    var done2 = false
    var done3 = false

    // clones / holograms (Clone Machine, Hologram Projector)
    var isClone = false
    var isHolo = false
    var cloneOf: BuddySim? = null
    var cloneTtl = 0f
    var cloneOffset = 0f

    // icon interactions + finger
    var iconTask = IconTask.None
    var iconTarget: String? = null
    var carrying = false
    var carryT = 0f
    var reachT = 0f

    // brain
    private val cooldown = HashMap<String, Float>()
    private val history = ArrayDeque<Choice>()
    private var moodClock = 0f
    var moodLock = 0f
    var lastTouch = System.currentTimeMillis()
    val taps = ArrayList<Long>()

    fun sizePx(base: Float) = base * profile.heightMul * userScale * scaleMul

    fun resetToIdle() {
        social = null; pending = Pending.None; gadget = null; reloading = false; flyKind = 0
        iconTask = IconTask.None; iconTarget = null
        if (act == Act.Hide) scaleTarget = if (shrinkT > 0f) 0.5f else 1f
    }

    fun update(wd: BuddyWorld, dt: Float) {
        val s = wd.settings
        userScale = s.buddyScale(profile.id)
        look = s.look(profile.id)
        val sz = sizePx(wd.basePx)
        phase += dt
        if (isClone) { updateClone(wd, dt); return }

        for (k in cooldown.keys.toList()) cooldown[k] = (cooldown[k] ?: 0f) - dt

        alpha += (alphaTarget - alpha) * min(1f, dt * 6f)
        scaleMul += (scaleTarget - scaleMul) * min(1f, dt * 5f)
        if (cloakT > 0f) {
            cloakT -= dt
            if (cloakT <= 0f) { alphaTarget = 1f; wd.say(this, "boo"); wd.snd(Snd.Pop); act = Act.Laugh; timer = 1.5f }
        }
        if (shrinkT > 0f) { shrinkT -= dt; if (shrinkT <= 0f) scaleTarget = 1f }
        superJumpT = max(0f, superJumpT - dt)
        holoT = max(0f, holoT - dt)
        droneT = max(0f, droneT - dt)
        sootT = max(0f, sootT - dt)
        recoilT = max(0f, recoilT - dt)
        moodLock = max(0f, moodLock - dt)
        brain(wd, dt)

        if (!initialized) {
            val g = wd.ground()
            x = wd.w * (0.25f + 0.25f * wd.sims.indexOf(this).coerceAtLeast(0))
            y = g.top
            curId = "ground"
            initialized = true
            timer = 1f
        }
        curId = wd.norm(curId)
        if (dragging) return

        if (frozenT > 0f) {
            frozenT -= dt
            act = Act.Frozen
            if (frozenT <= 0f) { act = Act.Surprised; timer = 1.2f }
            return
        }

        if (act != Act.Jump && act != Act.Fly && act != Act.Hide) {
            val r = wd.rectOf(curId)
            y = r.top
            val inset = if (curId == "ground") sz * 0.3f else 0f
            if (r.width > 2 * inset) x = x.coerceIn(r.left + inset, r.right - inset)
        }

        if (carryT > 0f) { carryT -= dt; if (carryT <= 0f) wd.dropIcon(this) }

        // follow / try to catch the user's finger
        val f = if (wd.sims.any { it.dragging }) null else wd.finger
        if (f != null && s.followFinger.value && s.touchOn.value && !s.quiet.value) {
            val dx = f.x - x
            val dy = f.y - (y - sz * 0.5f)
            val dist = hypot(dx, dy)
            if (act == Act.Reach) {
                facing = if (dx >= 0f) 1 else -1
                reachT -= dt
                if (dist < sz * 0.25f && (cooldown["caught"] ?: 0f) <= 0f) {
                    cooldown["caught"] = 6f
                    wd.say(this, "finger_caught")
                    act = Act.Laugh; timer = 1.8f
                } else if (reachT <= 0f || dist > sz * 3.2f) { act = Act.Idle; timer = 1f }
            } else if ((act == Act.Idle || act == Act.Walk) && social == null && wd.rocket?.ownerId != profile.id) {
                if (dist < sz * 2.4f && (cooldown["reach"] ?: 0f) <= 0f) {
                    cooldown["reach"] = 5f
                    act = Act.Reach; reachT = 3f
                    facing = if (dx >= 0f) 1 else -1
                    wd.say(this, "finger")
                } else if (dist >= sz * 2.4f && (cooldown["follow"] ?: 0f) <= 0f && Random.nextFloat() < dt * 0.6f) {
                    cooldown["follow"] = 5f
                    val rr = wd.rectOf(curId)
                    targetX = f.x.coerceIn(rr.left, rr.right)
                    if (abs(targetX - x) > sz * 0.5f) act = Act.Walk
                }
            }
        } else if (act == Act.Reach) { act = Act.Idle; timer = 1f }

        when (act) {
            Act.Jump -> {
                jumpT += dt / jumpDur
                val t = min(jumpT, 1f)
                x = jumpFrom.x + (jumpTo.x - jumpFrom.x) * t
                y = jumpFrom.y + (jumpTo.y - jumpFrom.y) * t - sz * jumpH * 4f * t * (1f - t)
                if (t >= 1f) {
                    wd.burst(x, y, 5, listOf(androidx.compose.ui.graphics.Color(0xFFCCCCCC)), wd.basePx * 0.5f, wd.basePx * 0.05f, 0.4f)
                    val tgt = iconTarget
                    when {
                        social != null -> act = Act.Approach
                        iconTask != IconTask.None && tgt != null && wd.plats.containsKey(tgt) -> {
                            when (iconTask) {
                                IconTask.Hide -> { act = Act.Hide; timer = 5f; done = false; wd.say(this, "hide") }
                                IconTask.Push -> { act = Act.Push; timer = 2.6f; done = false; wd.say(this, "push_icon") }
                                IconTask.Carry -> { wd.pickIcon(this, tgt); act = Act.Idle; timer = 0.6f }
                                IconTask.None -> { act = Act.Idle; timer = 0.8f }
                            }
                            if (iconTask != IconTask.Hide) { iconTask = IconTask.None; iconTarget = null }
                        }
                        else -> { act = Act.Idle; timer = 0.8f; iconTask = IconTask.None; iconTarget = null }
                    }
                }
            }
            Act.Walk, Act.Run -> {
                val d = targetX - x
                if (abs(d) < 5f) { act = Act.Idle; timer = 1f + Random.nextFloat() * 2f }
                else {
                    facing = if (d > 0) 1 else -1
                    val speed = if (act == Act.Run) 2.4f else 0.8f
                    x += facing * sz * speed * dt * s.intensity.value.coerceIn(0.6f, 1.4f)
                }
            }
            Act.Hide -> hideStep(wd, dt)
            Act.Push -> pushStep(wd, dt)
            Act.Reach -> { }
            Act.Fly -> flyStep(wd, dt, sz)
            Act.Backpack -> {
                timer -= dt
                if (timer <= 0f) {
                    val g = pendingGadget
                    when {
                        pending == Pending.Rocket -> wd.beginAim(this)
                        pending == Pending.Gadget && g != null -> wd.useGadget(this, g)
                        else -> { act = Act.Idle; timer = 1f }
                    }
                }
            }
            Act.Aim -> {
                if (wd.rocket?.ownerId != profile.id) { act = Act.Idle; timer = 1f }
            }
            Act.Gadget -> { gadgetT += dt; wd.updateGadget(this, dt) }
            Act.Approach -> approachStep(wd, dt, sz)
            else -> {
                timer -= dt
                if (act == Act.Sleep && timer > 0f && Random.nextFloat() < dt * 0.15f && !s.quiet.value) { /* snore bubble handled by Zzz drawing */ }
                if (timer <= 0f) timerEnded(wd)
            }
        }
    }

    private fun timerEnded(wd: BuddyWorld) {
        when (act) {
            Act.Fall -> { act = Act.GetUp; timer = 0.9f }
            Act.GetUp -> afterGetUp(wd)
            Act.Sleep -> {
                act = Act.Idle; timer = 1f
                if (energy > 0.5f && mood == Mood.Sleepy) mood = profile.baseMood
            }
            else -> {
                if (wd.rocket?.ownerId == profile.id) { act = Act.Aim; return }
                decide(wd)
            }
        }
    }

    private fun afterGetUp(wd: BuddyWorld) {
        act = Act.Idle; timer = 1f
        val revId = afterFallRevenge
        afterFallRevenge = null
        val attacker = revId?.let { wd.find(it) }
        if (attacker != null && wd.rocket == null && Random.nextFloat() < 0.45f) {
            wd.say(this, "revenge")
            mood = Mood.Angry; moodLock = 10f
            wd.startRocket(this, attacker.profile.id, retaliation = true)
        } else if (Random.nextFloat() < 0.5f) {
            mood = Mood.Angry; moodLock = 8f
            act = Act.FoldArms; timer = 2.5f
        } else {
            act = Act.Laugh; timer = 1.8f
        }
    }

    private fun flyStep(wd: BuddyWorld, dt: Float, sz: Float) {
        if (flyKind == 1 || flyKind == 3) {
            flyT -= dt
            val dx = flyTx - x
            val dy = flyTy - y
            val spd = if (flyKind == 3) 1.2f else 2f
            x += dx * min(1f, dt * spd)
            y += dy * min(1f, dt * spd)
            if (abs(dx) > 4f) facing = if (dx > 0) 1 else -1
            if (abs(dx) < sz * 0.25f && abs(dy) < sz * 0.25f) {
                flyTx = sz + Random.nextFloat() * (wd.w - 2 * sz)
                flyTy = wd.h * (0.15f + Random.nextFloat() * 0.45f)
            }
            if (flyKind == 1) wd.flame(this)
            if (flyT <= 0f) { flyKind = 0; wd.landFromAir(this) }
        } else {
            y += sz * 0.55f * dt
            x += kotlin.math.sin(phase * 1.5f) * sz * 0.25f * dt
            val below = wd.platformBelow(x, y)
            if (y >= below.second.top) {
                y = below.second.top; curId = below.first; flyKind = 0; act = Act.Idle; timer = 1f
            }
        }
    }

    private fun approachStep(wd: BuddyWorld, dt: Float, sz: Float) {
        timer -= dt
        val so = social
        val p = so?.let { wd.find(it.partnerId) }
        if (so == null || p == null || timer <= 0f || p.act == Act.Fly || p.act == Act.Frozen) {
            act = Act.Idle; timer = 1f; social = null
            return
        }
        if (curId != p.curId) {
            val pr = wd.rectOf(p.curId)
            startJump(wd, p.curId, Offset(p.x.coerceIn(pr.left, pr.right), pr.top), 0.9f)
            return
        }
        val d = p.x - x
        if (abs(d) < sz * 0.75f) wd.interact(this, p, so.kind)
        else { facing = if (d > 0) 1 else -1; x += facing * sz * 1.3f * dt }
    }

    // ---------------------------------------------------------------- brain

    private fun brain(wd: BuddyWorld, dt: Float) {
        energy += if (act == Act.Sleep) dt * 0.06f else -dt * 0.0025f * (0.5f + profile.traits.energy * 0.5f)
        energy = energy.coerceIn(0.02f, 1f)
        moodClock += dt
        if (moodLock <= 0f && moodClock > 14f) { moodClock = 0f; driftMood() }
        if (energy > 0.85f && mood == Mood.Sleepy) mood = profile.baseMood
    }

    private fun driftMood() {
        val ignored = System.currentTimeMillis() - lastTouch > 180_000L
        mood = when {
            energy < 0.3f -> Mood.Sleepy
            ignored && Random.nextFloat() < 0.4f -> { moodLock = 10f; Mood.Angry }
            Random.nextFloat() < 0.4f -> profile.baseMood
            else -> listOf(
                Mood.Happy, Mood.Happy, Mood.Excited, Mood.Curious, Mood.Lazy, Mood.Shy, Mood.Confused, Mood.Sad,
                if (profile.traits.mischief > 0.5f) Mood.Naughty else Mood.Curious,
                if (profile.traits.humor > 0.6f) Mood.Dramatic else Mood.Happy,
            ).random()
        }
    }

    private fun decide(wd: BuddyWorld) {
        val s = wd.settings
        val quiet = s.quiet.value
        var best = Choice.Idle
        var bestScore = -99f
        for (c in Choice.values()) {
            if ((cooldown[c.name] ?: 0f) > 0f) continue
            if (c == Choice.Social && (quiet || wd.others(this).isEmpty() || wd.rocket != null)) continue
            if (c == Choice.Rocket && (quiet || wd.others(this).isEmpty() || wd.rocket != null)) continue
            if ((c == Choice.Hide || c == Choice.Push || c == Choice.Carry) && (wd.rocket != null || wd.iconIds().isEmpty())) continue
            if (carryT > 0f && c !in listOf(Choice.Walk, Choice.Idle, Choice.Dance, Choice.Wave, Choice.Laugh, Choice.Stretch)) continue
            if (c == Choice.Gadget && (quiet || wd.rocket != null || s.prankFreq.value <= 0.01f)) continue
            if (c == Choice.Sleep && energy > 0.75f) continue
            var v = score(c, wd) + Random.nextFloat() * 0.5f
            v -= history.count { it == c } * 0.6f
            if (v > bestScore) { bestScore = v; best = c }
        }
        history.addLast(best)
        if (history.size > 4) history.removeFirst()
        start(best, wd)
    }

    private fun score(c: Choice, wd: BuddyWorld): Float {
        val t = profile.traits
        val s = wd.settings
        val inten = s.intensity.value
        val happy = mood == Mood.Happy || mood == Mood.Excited
        return when (c) {
            Choice.Walk -> 1.0f + (if (mood == Mood.Excited || mood == Mood.Curious) 0.5f else 0f) - (if (energy < 0.3f || mood == Mood.Lazy) 0.7f else 0f)
            Choice.Idle -> 0.9f + (if (mood == Mood.Lazy || mood == Mood.Shy) 0.6f else 0f)
            Choice.Sleep -> if (energy < 0.35f || mood == Mood.Sleepy) 3f else 0.1f
            Choice.Dance -> (0.3f + t.swagger * 0.8f + t.humor * 0.3f + (if (happy) 1f else 0f)) * inten
            Choice.Stretch -> 0.3f + (if (mood == Mood.Sleepy) 0.9f else 0f)
            Choice.Selfie -> 0.15f + t.swagger * 0.5f + (if (profile.female) 0.7f else 0f)
            Choice.Laugh -> 0.2f + t.humor + (if (happy) 0.5f else 0f)
            Choice.FoldArms -> if (mood == Mood.Angry || mood == Mood.Jealous) 3f else 0.03f
            Choice.Cry -> 0.05f + (if (mood == Mood.Sad || mood == Mood.Dramatic) 1.4f else 0f) + t.humor * 0.15f
            Choice.Hop -> (0.9f + t.curiosity * 0.7f + t.bravery * 0.5f - (if (energy < 0.3f) 0.8f else 0f)) * inten
            Choice.Wave -> 0.3f + (if (happy) 0.5f else 0f) - (if (mood == Mood.Shy) 0.3f else 0f)
            Choice.Gadget -> (0.55f + t.mischief * 0.5f) * s.prankFreq.value * inten
            Choice.Social -> (0.5f + t.mischief * 0.3f) * inten
            Choice.Sit -> 0.35f + (if (mood == Mood.Lazy || mood == Mood.Sleepy) 0.9f else 0f)
            Choice.Hide -> (0.3f + t.curiosity * 0.3f + t.mischief * 0.5f + (if (mood == Mood.Shy) 0.8f else 0f)) * inten
            Choice.Push -> (0.2f + t.mischief * 0.6f) * inten
            Choice.Carry -> (0.2f + t.mischief * 0.4f + t.curiosity * 0.2f) * inten
            Choice.Rocket -> (0.15f + t.mischief * 0.3f + t.bravery * 0.15f) * s.prankFreq.value * inten
        }
    }

    private fun start(c: Choice, wd: BuddyWorld) {
        val sz = sizePx(wd.basePx)
        val r = wd.rectOf(curId)
        val idleF = wd.settings.idleFreq.value.coerceAtLeast(0.2f)
        when (c) {
            Choice.Walk -> {
                val m = sz * 0.1f
                if (r.width > 2 * m + 20f) {
                    targetX = r.left + m + Random.nextFloat() * (r.width - 2 * m)
                    act = Act.Walk
                } else { act = Act.Idle; timer = 1.5f }
            }
            Choice.Idle -> { act = Act.Idle; timer = (1.5f + Random.nextFloat() * 2.5f) / idleF; maybeTalk(wd) }
            Choice.Sleep -> { act = Act.Sleep; timer = 7f + Random.nextFloat() * 7f }
            Choice.Dance -> { act = Act.Dance; timer = 3f + Random.nextFloat() * 2f; wd.say(this, "dance") }
            Choice.Stretch -> { act = Act.Stretch; timer = 2.2f }
            Choice.Selfie -> { act = Act.Selfie; timer = 3f; wd.say(this, "selfie") }
            Choice.Laugh -> { act = Act.Laugh; timer = 2.2f }
            Choice.FoldArms -> { act = Act.FoldArms; timer = 3f; wd.say(this, "angry") }
            Choice.Cry -> { act = Act.Cry; timer = 3f; wd.say(this, "cry") }
            Choice.Hop -> hop(wd, if (superJumpT > 0f) 2.6f else 0.9f)
            Choice.Wave -> { act = Act.Wave; timer = 1.8f }
            Choice.Gadget -> {
                cooldown[Choice.Gadget.name] = 22f / max(0.2f, wd.settings.prankFreq.value)
                wd.triggerGadget(this, null)
            }
            Choice.Sit -> { act = Act.Sit; timer = 5f + Random.nextFloat() * 4f; if (Random.nextFloat() < 0.4f) wd.say(this, "sit") }
            Choice.Hide, Choice.Push, Choice.Carry -> {
                val id = wd.randomIcon()
                if (id == null) { act = Act.Idle; timer = 1.5f }
                else {
                    cooldown[c.name] = 40f
                    iconTask = when (c) { Choice.Hide -> IconTask.Hide; Choice.Push -> IconTask.Push; else -> IconTask.Carry }
                    iconTarget = id
                    val rr = wd.rectOf(id)
                    startJump(wd, id, Offset(rr.center.x, rr.top), 1.0f)
                }
            }
            Choice.Rocket -> {
                cooldown[Choice.Rocket.name] = 100f
                wd.startRocket(this, null, retaliation = true, shots = 3)
            }
            Choice.Social -> {
                cooldown[Choice.Social.name] = 20f
                if (!wd.startSocial(this)) { act = Act.Idle; timer = 1.5f }
            }
        }
    }

    private fun maybeTalk(wd: BuddyWorld) {
        if (wd.settings.quiet.value || Random.nextFloat() > 0.3f) return
        val kind = when (mood) {
            Mood.Sleepy -> "sleepy"
            Mood.Angry -> "angry"
            Mood.Jealous -> "jealous"
            Mood.Happy, Mood.Excited -> "happy"
            else -> "idle"
        }
        wd.say(this, kind)
    }

    private fun updateClone(wd: BuddyWorld, dt: Float) {
        cloneTtl -= dt
        val o = cloneOf
        if (o == null) { cloneTtl = 0f; return }
        scaleMul = o.scaleMul; scaleTarget = o.scaleTarget
        x = o.x + cloneOffset; y = o.y; facing = o.facing; mood = o.mood
        act = when (o.act) {
            Act.Backpack, Act.Gadget, Act.Aim, Act.Fly, Act.Approach, Act.Hide, Act.Frozen, Act.Reach -> Act.Dance
            else -> o.act
        }
        val target = if (isHolo) 0.55f else 1f
        alphaTarget = target * min(1f, max(0f, cloneTtl) / 0.5f)
        alpha += (alphaTarget - alpha) * min(1f, dt * 8f)
        doorAt = null; gadget = null; flyKind = 0; talking = false
    }

    private fun hideStep(wd: BuddyWorld, dt: Float) {
        timer -= dt
        val r = iconTarget?.let { wd.plats[it] }
        if (r == null || timer <= 0f) { endHide(); return }
        scaleTarget = 0.55f
        val s2 = sizePx(wd.basePx)
        val sw = sin(phase * 1.1f)
        x = r.center.x + sw * r.width * 0.12f
        y = r.top + 0.78f * s2
        facing = if (sw > 0f) 1 else -1
        if (timer < 1.4f && !done) { done = true; wd.say(this, "peek") }
    }

    private fun endHide() {
        act = Act.Laugh; timer = 1.8f
        scaleTarget = if (shrinkT > 0f) 0.5f else 1f
        curId = iconTarget ?: curId
        iconTask = IconTask.None; iconTarget = null; done = false
    }

    private fun pushStep(wd: BuddyWorld, dt: Float) {
        timer -= dt
        if (!done && timer < 2.0f) { done = true; wd.pushIcon(curId, facing.toFloat()); wd.snd(Snd.Hammer) }
        if (timer <= 0f) { act = Act.Idle; timer = 1f; done = false }
    }

    // ---------------------------------------------------------------- movement helpers

    fun startJump(wd: BuddyWorld, id: String, to: Offset, hMul: Float, dur: Float = 0.65f) {
        jumpFrom = Offset(x, y); jumpTo = to; jumpT = 0f; jumpH = hMul
        jumpDur = if (hMul > 1.5f) dur * 1.4f else dur
        if (abs(to.x - x) > 4f) facing = if (to.x > x) 1 else -1
        curId = id; act = Act.Jump
        wd.snd(Snd.Jump)
    }

    fun hop(wd: BuddyWorld, hMul: Float) {
        if (act == Act.Jump || act == Act.Fly) return
        val sz = sizePx(wd.basePx)
        val r = wd.rectOf(curId)
        val others = (wd.plats + ("ground" to wd.ground()))
            .filter { it.key != curId && abs(it.value.center.x - x) < sz * 5f }
            .entries.toList()
        if (others.isNotEmpty() && Random.nextFloat() < 0.55f) {
            val e = others.random()
            startJump(wd, e.key, Offset(e.value.center.x, e.value.top), hMul)
        } else {
            val tx = (x + (Random.nextFloat() - 0.5f) * sz * 2f).coerceIn(r.left, r.right)
            startJump(wd, curId, Offset(tx, r.top), hMul)
        }
    }

    fun runAway(wd: BuddyWorld, fromX: Float) {
        val sz = sizePx(wd.basePx)
        val r = wd.rectOf(curId)
        val m = sz * 0.1f
        targetX = if (x >= fromX) r.right - m else r.left + m
        if (abs(targetX - x) < sz * 0.5f) { hop(wd, 0.9f); return }
        act = Act.Run
    }
}
