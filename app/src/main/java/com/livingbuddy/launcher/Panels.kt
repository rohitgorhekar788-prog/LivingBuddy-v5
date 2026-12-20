package com.livingbuddy.launcher

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

// ------------------------------------------------------------------ small building blocks

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LabeledSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text("$label: ${"%.2f".format(value)}", style = MaterialTheme.typography.bodyMedium)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

/** Live animated preview of a buddy (same renderer as the Home Screen). */
@Composable
fun BuddyPreview(profile: BuddyProfile, look: Look, modifier: Modifier = Modifier.size(80.dp, 100.dp)) {
    val sim = remember(profile.id) { BuddySim(profile) }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(profile.id) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) sim.phase += (now - last) / 1_000_000_000f
                last = now
                frame++
            }
        }
    }
    Canvas(modifier) {
        if (frame >= 0L) {
            sim.look = look
            sim.x = size.width / 2f
            sim.y = size.height * 0.99f
            sim.act = Act.Idle
            drawBuddy(sim, size.height / profile.heightMul)
        }
    }
}

// ------------------------------------------------------------------ game menu (after a 3 s hold on a buddy)

@Composable
fun ActionMenuCard(vm: LauncherViewModel) {
    val id = vm.menuTarget ?: return
    val b = vm.world.find(id) ?: run { vm.menuTarget = null; return }
    Surface(
        shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp, shadowElevation = 10.dp,
        modifier = Modifier.padding(12.dp),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(b.profile.name + " - " + b.profile.tagline, fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.world.userAction(b, "rocket"); vm.menuTarget = null }) { Text("🚀 Rocket Launcher") }
                FilledTonalButton(onClick = { vm.world.userAction(b, "gadget"); vm.menuTarget = null }) { Text("🎒 Gadget") }
                FilledTonalButton(onClick = { vm.world.userAction(b, "dance"); vm.menuTarget = null }) { Text("💃 Dance") }
                FilledTonalButton(onClick = { vm.world.userAction(b, "sleep"); vm.menuTarget = null }) { Text("😴 Sleep") }
                FilledTonalButton(onClick = { vm.world.userAction(b, "funny"); vm.menuTarget = null }) { Text("🤪 Funny") }
                FilledTonalButton(onClick = { vm.chatTarget = id; vm.menuTarget = null }) { Text("💬 Talk") }
                TextButton(onClick = { vm.menuTarget = null }) { Text("✖") }
            }
        }
    }
}

// ------------------------------------------------------------------ rocket HUD

@Composable
fun RocketHudCard(vm: LauncherViewModel) {
    val session = vm.world.rocket ?: return
    Surface(shape = RoundedCornerShape(20.dp), tonalElevation = 6.dp, shadowElevation = 8.dp, modifier = Modifier.padding(horizontal = 12.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("🚀 Rocket mode - tap another buddy to choose the target", style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { vm.world.requestFire() }) { Text("🔥 Fire") }
                Text("Auto")
                Switch(vm.settings.rocketContinuous.value, onCheckedChange = {
                    vm.settings.rocketContinuous.set(it); session.continuous = it
                })
                FilledTonalButton(onClick = { vm.world.stopRocket() }) { Text("⏹ Stop") }
            }
        }
    }
}

// ------------------------------------------------------------------ text chat

@Composable
fun ChatSheet(vm: LauncherViewModel) {
    val id = vm.chatTarget ?: return
    val b = vm.world.find(id) ?: run { vm.chatTarget = null; return }
    var text by remember { mutableStateOf("") }
    fun send(t: String) { vm.chat(id, t); text = "" }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Surface(
            shape = RoundedCornerShape(24.dp), tonalElevation = 6.dp, shadowElevation = 10.dp,
            modifier = Modifier.safeDrawingPadding().imePadding().padding(12.dp),
        ) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("💬 ${b.profile.name}", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    TextButton(onClick = { vm.chatTarget = null }) { Text("Close") }
                }
                vm.lastReply?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it }, modifier = Modifier.weight(1f),
                        singleLine = true, placeholder = { Text("काय करतोयस?") },
                    )
                    Button(onClick = { send(text) }, enabled = text.isNotBlank()) { Text("Send") }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ control panel

@Composable
fun ControlPanel(vm: LauncherViewModel) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("🧍 Buddies", "🛍 Store", "🎨 Customize", "⚙ Settings", "🌐 Language", "🔒 Privacy", "ℹ About")
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 8.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Buddy Control Panel", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                TextButton(onClick = { vm.panelOpen = false }) { Text("Done") }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEachIndexed { i, t -> FilterChip(selected = tab == i, onClick = { tab = i }, label = { Text(t) }) }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when (tab) {
                    0 -> BuddiesTab(vm)
                    1 -> StoreTab(vm)
                    2 -> CustomizeTab(vm)
                    3 -> SettingsTab(vm)
                    4 -> LanguageTab(vm)
                    5 -> PrivacyTab(vm)
                    else -> AboutTab()
                }
            }
        }
    }
}

private val sizeChips = listOf("Very Small" to 0.6f, "Small" to 0.8f, "Medium" to 1.0f, "Large" to 1.3f, "Very Large" to 1.7f)

@Composable
private fun BuddiesTab(vm: LauncherViewModel) {
    val s = vm.settings
    SwitchRow("Show buddies on Home Screen", s.enabled.value) { s.enabled.set(it) }
    Text("Active: up to ${s.maxActive.value.coerceIn(1, 3)} at a time (change the limit in Settings). Turning a buddy off = Remove, on = Add.", style = MaterialTheme.typography.bodySmall)
    for (p in Buddies.all.filter { s.isUnlocked(it.id) }) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BuddyPreview(p, s.look(p.id))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        Text(p.tagline, style = MaterialTheme.typography.bodySmall)
                        Text("Mood: ${vm.world.find(p.id)?.mood?.name ?: "—"}", style = MaterialTheme.typography.labelSmall)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Switch(s.isActive(p.id), onCheckedChange = { s.setActive(p.id, it) })
                        TextButton(onClick = { s.favorite.set(p.id) }) { Text(if (s.favorite.value == p.id) "★ Fav" else "☆ Fav") }
                    }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((label, v) in sizeChips) {
                        FilterChip(selected = kotlin.math.abs(s.buddyScale(p.id) - v) < 0.03f, onClick = { s.setBuddyScale(p.id, v) }, label = { Text(label) })
                    }
                }
                LabeledSlider("Custom size", s.buddyScale(p.id), 0.4f..2.5f) { s.setBuddyScale(p.id, it) }
            }
        }
    }
    val relations = vm.world.real.size
    if (relations >= 2) {
        Section("Relationships") {
            val list = vm.world.real
            for (i in list.indices) for (j in i + 1 until list.size) {
                val r = vm.world.relation(list[i].profile.id, list[j].profile.id)
                Text("${list[i].profile.name} ↔ ${list[j].profile.name}: ${r.rel().label}")
            }
        }
    }
}

@Composable
private fun CustomizeTab(vm: LauncherViewModel) {
    val s = vm.settings
    var sel by remember { mutableStateOf(Buddies.all.first().id) }
    val p = Buddies.byId(sel) ?: Buddies.all.first()
    val look = s.look(p.id)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (b in Buddies.all.filter { s.isUnlocked(it.id) }) FilterChip(selected = sel == b.id, onClick = { sel = b.id }, label = { Text(b.name) })
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { BuddyPreview(p, look, Modifier.size(140.dp, 175.dp)) }
    Section("Hairstyle") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Palette.hairStyles.forEachIndexed { i, n -> FilterChip(selected = look.hair == i, onClick = { s.setHair(p.id, i) }, label = { Text(n) }) }
        }
    }
    Section("Outfit colour") {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Palette.shirts.forEachIndexed { i, c ->
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(c)
                        .border(if (look.shirt == i) 3.dp else 0.dp, MaterialTheme.colorScheme.primary, CircleShape)
                        .clickable { s.setShirt(p.id, i) }
                )
            }
            TextButton(onClick = { s.setShirt(p.id, -1) }) { Text("Default") }
        }
    }
    Section("Accessory") {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Palette.accessories.forEachIndexed { i, n -> FilterChip(selected = look.accessory == i, onClick = { s.setAcc(p.id, i) }, label = { Text(n) }) }
        }
    }
    Section("Voice") {
        LabeledSlider("Pitch", s.pitch(p.id), 0.6f..1.6f) { s.setPitch(p.id, it) }
        Button(onClick = { vm.world.find(p.id)?.let { vm.world.say(it, "happy") } }, enabled = vm.world.find(p.id) != null) { Text("Test voice (buddy must be active)") }
    }
}

@Composable
private fun GadgetsTab(vm: LauncherViewModel) {
    val target = vm.world.real.firstOrNull()
    Text(
        if (target == null) "Activate a buddy first." else "${target.profile.name} will use the gadget. Each buddy opens his backpack first.",
        style = MaterialTheme.typography.bodySmall,
    )
    for (g in Gadget.values()) {
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${g.icon}  ${g.label}", Modifier.weight(1f))
                if (g.implemented) {
                    Button(onClick = { target?.let { vm.world.triggerGadget(it, g); vm.panelOpen = false } }, enabled = target != null) { Text("Try") }
                } else Text("Coming soon", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ActionsTab(vm: LauncherViewModel) {
    var sel by remember { mutableStateOf<String?>(null) }
    val sims = vm.world.real
    val b = sims.firstOrNull { it.profile.id == sel } ?: sims.firstOrNull()
    if (b == null) { Text("Activate a buddy first."); return }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (x in sims) FilterChip(selected = x === b, onClick = { sel = x.profile.id }, label = { Text(x.profile.name) })
    }
    Section("Funny actions for ${b.profile.name}") {
        Button(onClick = { vm.world.userAction(b, "rocket"); vm.panelOpen = false }, Modifier.fillMaxWidth()) { Text("🚀 Rocket Launcher") }
        FilledTonalButton(onClick = { vm.world.userAction(b, "gadget"); vm.panelOpen = false }, Modifier.fillMaxWidth()) { Text("🎒 Random gadget surprise") }
        FilledTonalButton(onClick = { vm.world.userAction(b, "dance"); vm.panelOpen = false }, Modifier.fillMaxWidth()) { Text("💃 Dance") }
        FilledTonalButton(onClick = { vm.world.userAction(b, "sleep"); vm.panelOpen = false }, Modifier.fillMaxWidth()) { Text("😴 Sleep") }
        FilledTonalButton(onClick = { vm.world.userAction(b, "funny"); vm.panelOpen = false }, Modifier.fillMaxWidth()) { Text("🤪 Funny action") }
        FilledTonalButton(onClick = { vm.chatTarget = b.profile.id; vm.panelOpen = false }, Modifier.fillMaxWidth()) { Text("💬 Talk") }
    }
}

@Composable
private fun SettingsTab(vm: LauncherViewModel) {
    val s = vm.settings
    Section("Behaviour") {
        LabeledSlider("Animation speed", s.animSpeed.value, 0.5f..2f) { s.animSpeed.set(it) }
        LabeledSlider("Idle activity frequency", s.idleFreq.value, 0.3f..2f) { s.idleFreq.set(it) }
        LabeledSlider("Behaviour intensity", s.intensity.value, 0.5f..1.5f) { s.intensity.set(it) }
        LabeledSlider("Random prank frequency", s.prankFreq.value, 0f..2f) { s.prankFreq.set(it) }
        Text("Active buddies limit")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (n in 1..3) FilterChip(selected = s.maxActive.value == n, onClick = { s.maxActive.set(n) }, label = { Text("$n") })
        }
        SwitchRow("Touch reactions", s.touchOn.value) { s.touchOn.set(it) }
        SwitchRow("Quiet mode (no sounds, speech, pranks or fights)", s.quiet.value) { s.quiet.set(it) }
    }
    Section("Battery") {
        SwitchRow("Battery-saving mode (15 fps, 1 buddy)", s.battery.value) { s.battery.set(it) }
        Text("Rendering always stops completely when another app is open.", style = MaterialTheme.typography.bodySmall)
    }
    Section("Rocket launcher") {
        LabeledSlider("Seconds between rockets", s.rocketInterval.value, 2f..8f) { s.rocketInterval.set(it) }
        SwitchRow("Continuous firing", s.rocketContinuous.value) { s.rocketContinuous.set(it) }
        LabeledSlider("Rocket sound volume", s.rocketSound.value, 0f..1f) { s.rocketSound.set(it) }
    }
    Section("AI conversation") {
        SwitchRow("Use online AI (needs your backend)", s.aiOn.value) { s.aiOn.set(it) }
        OutlinedTextField(
            value = s.backendUrl.value, onValueChange = { s.backendUrl.set(it) }, singleLine = true,
            label = { Text("Backend URL (https://…)") }, modifier = Modifier.fillMaxWidth(),
        )
        Text("Leave empty to use the built-in offline personality. The Gemini key lives only on the server.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun LanguageTab(vm: LauncherViewModel) {
    val s = vm.settings
    Section("Dialogue language") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (l in Lang.values()) FilterChip(selected = s.lang() == l, onClick = { s.langName.set(l.name) }, label = { Text(l.label) })
        }
        Text("Buddies talk in speech bubbles in this language. They have no voice.", style = MaterialTheme.typography.bodySmall)
    }
    Section("Sound effects") {
        LabeledSlider("Effects volume", s.volume.value, 0f..1f) { s.volume.set(it) }
    }
}

@Composable
private fun PrivacyTab(vm: LauncherViewModel) {
    val s = vm.settings
    Section("Memory") {
        SwitchRow("Remember my name and chats (on this phone)", s.memoryOn.value) { s.memoryOn.set(it) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { vm.clearMemory() }) { Text("Clear memory") }
            FilledTonalButton(onClick = { vm.clearChats() }) { Text("Delete chats") }
        }
        Text(
            "Stored locally in a Room database: preferred name and the last chat messages. Nothing is uploaded unless online AI is on; " +
                "then only your message, the last few messages and your name are sent to YOUR backend.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

@Composable
private fun StoreTab(vm: LauncherViewModel) {
    val s = vm.settings
    Text("⭐ ${s.points.value} Buddy Points", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    Text(
        "Earn points just by playing: taps, drags, dances, gadgets and rockets. No real money needed – every buddy can be unlocked by playing.",
        style = MaterialTheme.typography.bodySmall,
    )
    for (p in Buddies.all.filter { it.cost > 0 }) {
        Card(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                BuddyPreview(p, s.look(p.id))
                Column(Modifier.weight(1f)) {
                    Text(p.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(p.tagline, style = MaterialTheme.typography.bodySmall)
                    Text(if (s.isUnlocked(p.id)) "Unlocked ✓" else "⭐ ${p.cost} points", style = MaterialTheme.typography.labelMedium)
                }
                if (s.isUnlocked(p.id)) {
                    FilledTonalButton(onClick = { s.setActive(p.id, true) }) { Text("Add") }
                } else {
                    Button(onClick = { s.unlock(p.id) }, enabled = s.points.value >= p.cost) { Text("Unlock") }
                }
            }
        }
    }
}

@Composable
private fun AboutTab() {
    Section("Living Buddy v0.5") {
        Text("Custom Home launcher with autonomous buddies that live on your Home Screen.")
        Text("Renderer: built-in realistic-proportion human (shaded face, eyes, lips, five-finger hands). Rigged 3D models: see the /unity folder (Blender generator + Unity rig scripts).", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.size(4.dp))
        Text("Gestures: tap = react (head / hands / body / feet differ), double-tap = dance, drag = move, hold 3 s = action menu, long-press empty space = this panel.", style = MaterialTheme.typography.bodySmall)
    }
}
