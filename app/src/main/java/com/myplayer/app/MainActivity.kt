package com.myplayer.app

import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Rational
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myplayer.app.ui.PlayerApp

/** Picture-in-picture ki halat (poori app ke liye). */
object PipState {
    var inPip by mutableStateOf(false)

    /** Player screen par video chal rahi ho to Home dabane par khud PiP. */
    var autoPip = false
    var aspect = Rational(16, 9)
}

/** Dusri app se aayi file (File Manager, WhatsApp...). */
data class ExternalMedia(val uri: Uri, val mime: String?, val stamp: Long = System.nanoTime())

class MainActivity : ComponentActivity() {

    private val external = mutableStateOf<ExternalMedia?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        external.value = intent.toExternal()
        addOnPictureInPictureModeChangedListener { info -> PipState.inPip = info.isInPictureInPictureMode }

        setContent {
            MaterialTheme(colorScheme = PlayerColors) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    CrashReportDialog()
                    val vm: PlayerViewModel = viewModel()
                    PlayerApp(vm, external.value) { external.value = null }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.toExternal()?.let { external.value = it }
    }

    private fun Intent?.toExternal(): ExternalMedia? {
        if (this?.action != Intent.ACTION_VIEW) return null
        val uri = data ?: return null
        return ExternalMedia(uri, type ?: runCatching { contentResolver.getType(uri) }.getOrNull())
    }

    /** Video ko chhoti khirki (Picture-in-picture) mein le jao. */
    fun enterPip() {
        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            Toast.makeText(this, "Picture-in-picture is not supported on this device", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            enterPictureInPictureMode(PictureInPictureParams.Builder().setAspectRatio(PipState.aspect).build())
        }
    }

    /** Home button: video chal rahi ho to khud PiP. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (PipState.autoPip) enterPip()
    }
}

private val PlayerColors = darkColorScheme(
    primary = Color(0xFFFF8A3D),
    onPrimary = Color.Black,
    background = Color(0xFF0F1012),
    surface = Color(0xFF16181B),
    surfaceVariant = Color(0xFF24272C),
    onBackground = Color(0xFFEDEDED),
    onSurface = Color(0xFFEDEDED),
    onSurfaceVariant = Color(0xFFA7ABB3),
    secondaryContainer = Color(0xFF3B2617),
    onSecondaryContainer = Color(0xFFFFDBC8)
)

/** Pichli dafa app crash hui thi to uski report (Copy / Share). */
@Composable
private fun CrashReportDialog() {
    val context = LocalContext.current
    val file = remember { PlayerApplication.crashFile(context) }
    var report by remember { mutableStateOf(runCatching { if (file.exists()) file.readText() else null }.getOrNull()) }
    val text = report ?: return

    fun close() {
        runCatching { file.delete() }
        report = null
    }

    AlertDialog(
        onDismissRequest = { close() },
        title = { Text("Video Player stopped last time") },
        text = {
            Column {
                Text("Copy this report and send it to Claude so the problem can be fixed.")
                Spacer(Modifier.height(8.dp))
                Text(
                    text.take(4000), fontFamily = FontFamily.Monospace, fontSize = 10.sp,
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState())
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Crash report", text))
                Toast.makeText(context, "Report copied", Toast.LENGTH_SHORT).show()
            }) { Text("Copy") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, text)
                    }
                    context.startActivity(Intent.createChooser(send, "Share report"))
                }) { Text("Share") }
                TextButton(onClick = { close() }) { Text("Close") }
            }
        }
    )
}
