package com.myplayer.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenLockRotation
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

fun formatDuration(ms: Long): String {
    val t = (ms / 1000).coerceAtLeast(0)
    val h = t / 3600
    val m = (t % 3600) / 60
    val sec = t % 60
    return if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, sec)
    else String.format(java.util.Locale.US, "%d:%02d", m, sec)
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

private enum class Fit(val label: String, val mode: Int) {
    FIT("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    CROP("Crop", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    STRETCH("Stretch", AspectRatioFrameLayout.RESIZE_MODE_FILL)
}

/**
 * Full video player:
 *  - screen par left/right swipe: aage/peeche seek
 *  - double-tap left/right: 10 ya 30 second peeche/aage, beech mein: play/pause
 *  - right side upar/neeche swipe: volume, left side: brightness
 *  - screen dabaye rakhein: 2x speed (chhorne par normal)
 *  - rotation lock, delete, speed, Fit/Crop/Stretch
 */
@OptIn(UnstableApi::class)
@Composable
fun FullVideoPlayer(
    player: ExoPlayer,
    title: String,
    mediaKey: Any,
    isAudio: Boolean = false,
    inPip: Boolean = false,
    onEnterPip: (() -> Unit)? = null,
    onBack: () -> Unit,
    onDelete: (() -> Unit)?,
    onDeleteForever: (() -> Unit)? = null,
    onPrevious: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null,
    doubleTapSeconds: Int = 30,
    onDoubleTapChange: ((Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = remember { context.findActivity() }
    val audio = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxVolume = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }

    var isPlaying by remember { mutableStateOf(player.isPlaying || player.playWhenReady) }
    var position by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(0L) }
    var controlsVisible by remember { mutableStateOf(true) }
    var rotationLocked by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var boosting by remember { mutableStateOf(false) }
    var fit by remember { mutableStateOf(Fit.FIT) }
    var indicator by remember { mutableStateOf<String?>(null) }
    var tapFeedback by remember { mutableStateOf<String?>(null) }
    var tapFeedbackKey by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var seeking by remember { mutableStateOf(false) }

    var brightness by remember {
        val current = activity?.window?.attributes?.screenBrightness ?: -1f
        mutableFloatStateOf(
            if (current >= 0f) current
            else runCatching {
                Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
            }.getOrDefault(0.5f)
        )
    }

    // Full screen, screen on, rotation
    DisposableEffect(Unit) {
        val window = activity?.window
        val previousOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.let { w ->
                w.attributes = w.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
            activity?.requestedOrientation = previousOrientation
        }
    }

    // Player events + release
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(e: PlaybackException) {
                error = "This video can't be played.\n(${e.errorCodeName})"
            }
        }
        player.setPlaybackSpeed(speed)
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.setPlaybackSpeed(1f)
        }
    }

    LaunchedEffect(mediaKey) { error = null }

    // App background mein jaye to video ruk jaye
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            // Picture-in-picture mein ON_PAUSE aata hai, is liye sirf ON_STOP par rokein.
            // Gaana (audio) background mein chalta rahe.
            if (event == Lifecycle.Event.ON_STOP && !isAudio) player.pause()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Waqt (position) update
    LaunchedEffect(player) {
        while (true) {
            if (!seeking) position = player.currentPosition
            duration = player.duration.coerceAtLeast(0L)
            delay(200)
        }
    }

    // Controls khud chhup jayein
    LaunchedEffect(controlsVisible, isPlaying, menuOpen) {
        if (controlsVisible && isPlaying && !menuOpen) {
            delay(3500)
            controlsVisible = false
        }
    }

    // Double-tap ka "+30s" nishan thori der baad hata do
    LaunchedEffect(tapFeedbackKey) {
        if (tapFeedback != null) {
            delay(700)
            tapFeedback = null
        }
    }

    fun seekBy(ms: Long) {
        val target = (player.currentPosition + ms).coerceIn(0L, player.duration.coerceAtLeast(0L))
        player.seekTo(target)
        position = target
    }

    fun togglePlay() {
        if (player.isPlaying) player.pause()
        else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0L)
            player.play()
        }
    }

    fun applyBrightness(value: Float) {
        brightness = value
        activity?.window?.let { w ->
            w.attributes = w.attributes.apply { screenBrightness = value }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // ---- Video + gestures ----
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(doubleTapSeconds) {
                    detectTapGestures(
                        onTap = { controlsVisible = !controlsVisible },
                        onDoubleTap = { pos ->
                            val w = size.width
                            val ms = doubleTapSeconds * 1000L
                            when {
                                pos.x < w * 0.35f -> {
                                    seekBy(-ms); tapFeedback = "« ${doubleTapSeconds}s"; tapFeedbackKey++
                                }
                                pos.x > w * 0.65f -> {
                                    seekBy(ms); tapFeedback = "${doubleTapSeconds}s »"; tapFeedbackKey++
                                }
                                else -> togglePlay()
                            }
                        },
                        onLongPress = {
                            boosting = true
                            player.setPlaybackSpeed(2f)
                        },
                        onPress = {
                            tryAwaitRelease()
                            if (boosting) {
                                boosting = false
                                player.setPlaybackSpeed(speed)
                            }
                        }
                    )
                }
                .pointerInput(Unit) {
                    var mode = 0            // 0 = abhi pata nahi, 1 = seek, 2 = brightness, 3 = volume
                    var total = Offset.Zero
                    var startX = 0f
                    var startPosition = 0L
                    var startValue = 0f
                    var seekTarget = 0L
                    detectDragGestures(
                        onDragStart = { offset ->
                            mode = 0
                            total = Offset.Zero
                            startX = offset.x
                        },
                        onDragEnd = {
                            if (mode == 1) {
                                player.seekTo(seekTarget)
                                position = seekTarget
                            }
                            seeking = false
                            mode = 0
                            indicator = null
                        },
                        onDragCancel = {
                            seeking = false
                            mode = 0
                            indicator = null
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            total += amount
                            if (mode == 0 && total.getDistance() > 24f) {
                                mode = when {
                                    abs(total.x) > abs(total.y) -> 1
                                    startX < size.width / 2f -> 2
                                    else -> 3
                                }
                                startPosition = player.currentPosition
                                startValue = when (mode) {
                                    2 -> brightness
                                    3 -> audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume
                                    else -> 0f
                                }
                                if (mode == 1) seeking = true
                            }
                            when (mode) {
                                1 -> {
                                    // Poori screen ki chaurai = 90 second
                                    val dur = player.duration.coerceAtLeast(0L)
                                    val delta = (total.x / size.width * 90_000f).toLong()
                                    seekTarget = (startPosition + delta).coerceIn(0L, dur)
                                    position = seekTarget
                                    val sign = if (delta >= 0) "+" else "-"
                                    indicator = "$sign${formatDuration(abs(delta))}\n" +
                                        "${formatDuration(seekTarget)} / ${formatDuration(dur)}"
                                }
                                2 -> {
                                    val v = (startValue - total.y / (size.height * 0.8f)).coerceIn(0.01f, 1f)
                                    applyBrightness(v)
                                    indicator = "☀  Brightness ${(v * 100).roundToInt()}%"
                                }
                                3 -> {
                                    val v = (startValue - total.y / (size.height * 0.8f)).coerceIn(0f, 1f)
                                    audio.setStreamVolume(AudioManager.STREAM_MUSIC, (v * maxVolume).roundToInt(), 0)
                                    indicator = "🔊  Volume ${(v * 100).roundToInt()}%"
                                }
                            }
                        }
                    )
                }
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false
                        keepScreenOn = true
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                    }
                },
                onRelease = { view -> view.player = null },
                update = { view ->
                    if (view.player !== player) view.player = player
                    view.resizeMode = fit.mode
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isAudio) {
            Column(
                Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Filled.MusicNote, null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(140.dp)
                        .background(Color.White.copy(alpha = 0.08f), CircleShape)
                        .padding(28.dp)
                )
                Text(
                    title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 20.dp, start = 32.dp, end = 32.dp)
                )
            }
        }

        // Picture-in-picture: sirf video, koi button nahi
        if (inPip) return@Box

        // ---- Beech wale nishan (seek / volume / brightness / 2x / +30s) ----
        val centerText = indicator ?: tapFeedback
        if (centerText != null) {
            Text(
                centerText,
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            )
        }
        if (boosting) {
            Text(
                "2x  ▶▶",
                color = Color.White,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(top = 24.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(50))
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
        error?.let {
            Text(
                it, color = Color.White, textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    .padding(20.dp)
            )
        }

        // ---- Upar wali patti ----
        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier.align(Alignment.TopCenter),
            enter = fadeIn(), exit = fadeOut()
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .safeDrawingPadding()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (onEnterPip != null && !isAudio) {
                    IconButton(onClick = onEnterPip) {
                        Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in picture", tint = Color.White)
                    }
                }
                IconButton(onClick = {
                    rotationLocked = !rotationLocked
                    activity?.requestedOrientation =
                        if (rotationLocked) ActivityInfo.SCREEN_ORIENTATION_LOCKED
                        else ActivityInfo.SCREEN_ORIENTATION_SENSOR
                }) {
                    Icon(
                        if (rotationLocked) Icons.Filled.ScreenLockRotation else Icons.Filled.ScreenRotation,
                        contentDescription = if (rotationLocked) "Unlock rotation" else "Lock rotation",
                        tint = if (rotationLocked) MaterialTheme.colorScheme.primary else Color.White
                    )
                }
                if (onDelete != null) {
                    IconButton(onClick = {
                        player.pause()
                        onDelete()
                    }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete", tint = Color.White)
                    }
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More", tint = Color.White)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        if (onDeleteForever != null) {
                            DropdownMenuItem(
                                text = { Text("Delete permanently") },
                                onClick = {
                                    menuOpen = false
                                    player.pause()
                                    onDeleteForever()
                                }
                            )
                        }
                        HorizontalDivider()
                        Text(
                            "Playback speed",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                        SPEEDS.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(if (s == 1f) "Normal" else "${s}x") },
                                trailingIcon = { if (s == speed) Icon(Icons.Filled.Check, null) },
                                onClick = {
                                    speed = s
                                    player.setPlaybackSpeed(s)
                                    menuOpen = false
                                }
                            )
                        }
                        if (onDoubleTapChange != null) {
                            HorizontalDivider()
                            Text(
                                "Double-tap to skip",
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                            )
                            listOf(10, 30).forEach { sec ->
                                DropdownMenuItem(
                                    text = { Text("$sec seconds") },
                                    trailingIcon = { if (sec == doubleTapSeconds) Icon(Icons.Filled.Check, null) },
                                    onClick = {
                                        onDoubleTapChange(sec)
                                        menuOpen = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // ---- Neeche wale controls ----
        AnimatedVisibility(
            visible = controlsVisible,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(), exit = fadeOut()
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .safeDrawingPadding()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatDuration(position), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f,
                        onValueChange = { f ->
                            seeking = true
                            position = (f * duration).toLong()
                        },
                        onValueChangeFinished = {
                            player.seekTo(position)
                            seeking = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                    )
                    Text(formatDuration(duration), color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        fit = Fit.entries[(fit.ordinal + 1) % Fit.entries.size]
                    }) {
                        Icon(Icons.Filled.AspectRatio, null, tint = Color.White)
                        Text("  ${fit.label}", color = Color.White)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null) {
                            Icon(
                                Icons.Filled.SkipPrevious, contentDescription = "Previous video",
                                tint = if (onPrevious != null) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                        }
                        IconButton(onClick = { seekBy(-10_000) }) {
                            Icon(Icons.Filled.Replay10, contentDescription = "Back 10 seconds", tint = Color.White)
                        }
                        IconButton(
                            onClick = { togglePlay() },
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .size(56.dp)
                                .background(Color.White.copy(alpha = 0.15f), CircleShape)
                        ) {
                            Icon(
                                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                        IconButton(onClick = { seekBy(10_000) }) {
                            Icon(Icons.Filled.Forward10, contentDescription = "Forward 10 seconds", tint = Color.White)
                        }
                        IconButton(onClick = { onNext?.invoke() }, enabled = onNext != null) {
                            Icon(
                                Icons.Filled.SkipNext, contentDescription = "Next video",
                                tint = if (onNext != null) Color.White else Color.White.copy(alpha = 0.3f)
                            )
                        }
                    }
                    TextButton(onClick = {
                        val next = SPEEDS[(SPEEDS.indexOf(speed).coerceAtLeast(0) + 1) % SPEEDS.size]
                        speed = next
                        player.setPlaybackSpeed(next)
                    }) {
                        Text(if (speed == 1f) "1x" else "${speed}x", color = Color.White, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
                    }
                }
            }
        }
    }

}
