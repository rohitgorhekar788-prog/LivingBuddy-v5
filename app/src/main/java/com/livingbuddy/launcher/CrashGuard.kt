package com.livingbuddy.launcher

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.PrintWriter
import java.io.StringWriter

/**
 * A launcher that crashes on start makes the phone flicker in a restart loop. This saves the crash stack trace and,
 * on the next start, shows it on a safe screen (with buttons) instead of running the buddies again.
 */
object CrashGuard {
    private const val P = "crash_prefs"
    private var installed = false

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            try {
                app.getSharedPreferences(P, Context.MODE_PRIVATE).edit()
                    .putString("trace", "Thread: ${t.name}\n" + stack(e))
                    .commit()
            } catch (x: Throwable) {
            }
            prev?.uncaughtException(t, e)
        }
    }

    fun stack(e: Throwable): String {
        val sw = StringWriter()
        e.printStackTrace(PrintWriter(sw))
        return sw.toString().take(7000)
    }

    fun pending(ctx: Context): String? = ctx.getSharedPreferences(P, Context.MODE_PRIVATE).getString("trace", null)

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(P, Context.MODE_PRIVATE).edit().remove("trace").commit()
    }
}

@Composable
fun CrashScreen(
    trace: String,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onStartAnyway: () -> Unit,
    onSafeMode: () -> Unit,
    onHomeSettings: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("⚠ Living Buddy मध्ये error आला", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("हा error लिहून ठेवला आहे. खालचं 'Copy log' दाबा आणि तो मजकूर Claude ला paste करा. मग तो दुरुस्त करता येईल.")
            Button(onClick = onCopy, Modifier.fillMaxWidth()) { Text("📋 Copy log") }
            FilledTonalButton(onClick = onShare, Modifier.fillMaxWidth()) { Text("📤 Share log") }
            FilledTonalButton(onClick = onSafeMode, Modifier.fillMaxWidth()) { Text("🛟 Safe mode (buddies बंद करून launcher सुरू करा)") }
            FilledTonalButton(onClick = onStartAnyway, Modifier.fillMaxWidth()) { Text("▶ तरीही सुरू करा") }
            FilledTonalButton(onClick = onHomeSettings, Modifier.fillMaxWidth()) { Text("✖ बंद करा") }
            SelectionContainer {
                Text(trace, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
            }
        }
    }
}
