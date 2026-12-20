package com.livingbuddy.launcher

import android.Manifest
import android.app.AppOpsManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private var crashTrace by mutableStateOf<String?>(null)
    private var tick by mutableIntStateOf(0)
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }

    private fun hasUsageAccess(): Boolean {
        val ops = getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        else ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun hasOverlay() = Settings.canDrawOverlays(this)
    private fun hasNotifications() = NotificationManagerCompat.from(this).areNotificationsEnabled()

    private fun startBuddies(vm: LauncherViewModel) {
        if (!hasOverlay()) { Toast.makeText(this, "आधी 'Draw over other apps' परवानगी द्या", Toast.LENGTH_LONG).show(); return }
        if (!hasUsageAccess()) { Toast.makeText(this, "आधी 'Usage access' परवानगी द्या", Toast.LENGTH_LONG).show(); return }
        vm.settings.enabled.set(true)
        vm.errorTrace = null
        ContextCompat.startForegroundService(this, Intent(this, BuddyService::class.java))
        Toast.makeText(this, "Buddies सुरू झाले. आता Home दाबा!", Toast.LENGTH_LONG).show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        CrashGuard.install(this)
        super.onCreate(savedInstanceState)
        val vm = LauncherViewModel.get(this)
        crashTrace = CrashGuard.pending(this)
        enableEdgeToEdge()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    vm.panelOpen -> vm.panelOpen = false
                    vm.chatTarget != null -> vm.chatTarget = null
                    else -> finish()
                }
            }
        })
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(colorScheme = if (dark) androidx.compose.material3.darkColorScheme() else androidx.compose.material3.lightColorScheme()) {
                val trace = crashTrace ?: vm.errorTrace
                if (trace != null) {
                    CrashScreen(
                        trace = trace,
                        onCopy = {
                            getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Living Buddy log", trace))
                            Toast.makeText(this, "Log copy झाला", Toast.LENGTH_SHORT).show()
                        },
                        onShare = {
                            val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, trace)
                            startActivity(Intent.createChooser(i, "Share log"))
                        },
                        onStartAnyway = { CrashGuard.clear(this); crashTrace = null; vm.errorTrace = null },
                        onSafeMode = { vm.settings.enabled.set(false); CrashGuard.clear(this); crashTrace = null; vm.errorTrace = null },
                        onHomeSettings = { finish() },
                    )
                } else {
                    Box(Modifier.fillMaxSize()) {
                        if (vm.panelOpen) ControlPanel(vm) else SetupScreen(
                            vm = vm,
                            refresh = tick,
                            hasOverlay = hasOverlay(),
                            hasUsage = hasUsageAccess(),
                            hasNotif = hasNotifications(),
                            onOverlay = { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) },
                            onUsage = { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                            onNotif = {
                                if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
                            },
                            onStart = { startBuddies(vm) },
                            onStop = { stopService(Intent(this@MainActivity, BuddyService::class.java)) },
                        )
                        ChatSheet(vm)
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        tick++
    }
}

@Composable
private fun SetupScreen(
    vm: LauncherViewModel, refresh: Int,
    hasOverlay: Boolean, hasUsage: Boolean, hasNotif: Boolean,
    onOverlay: () -> Unit, onUsage: () -> Unit, onNotif: () -> Unit, onStart: () -> Unit, onStop: () -> Unit,
) {
    val unused = refresh
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Living Buddy", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(
                "तुमच्या नेहमीच्या Home screen वर buddies राहतात. दुसरं app उघडलं की ते गायब होतात आणि Home ला परत आलं की परत दिसतात.",
                style = MaterialTheme.typography.bodyMedium,
            )
            PermCard("1. Draw over other apps", "buddies Home screen वर दिसण्यासाठी", hasOverlay, onOverlay)
            PermCard("2. Usage access", "Home screen कधी चालू आहे हे कळण्यासाठी (दुसरं app उघडलं की buddies लपतात)", hasUsage, onUsage)
            PermCard("3. Notifications", "buddies चालू असल्याची सूचना (Android ची अट)", hasNotif, onNotif)
            if (BuddyService.running) {
                Button(onClick = onStop, Modifier.fillMaxWidth()) { Text("⏹ Buddies बंद करा") }
                Text("✅ Buddies चालू आहेत. Home दाबा आणि बघा. Buddy वर 3 सेकंद बोट धरलं की game menu येतो.", style = MaterialTheme.typography.bodyMedium)
            } else {
                Button(onClick = onStart, Modifier.fillMaxWidth()) { Text("▶ Buddies सुरू करा") }
            }
            FilledTonalButton(onClick = { vm.panelOpen = true }, Modifier.fillMaxWidth()) { Text("⚙ Buddies निवडा आणि settings") }
        }
    }
}

@Composable
private fun PermCard(title: String, why: String, ok: Boolean, onGrant: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                Text(why, style = MaterialTheme.typography.bodySmall)
            }
            if (ok) Text("✅") else Button(onClick = onGrant) { Text("परवानगी") }
        }
    }
}
