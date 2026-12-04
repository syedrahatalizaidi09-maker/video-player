package com.myplayer.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.result.IntentSenderRequest
import android.text.format.Formatter
import android.util.Rational
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil.compose.AsyncImage
import com.myplayer.app.ExternalMedia
import com.myplayer.app.MainActivity
import com.myplayer.app.PipState
import com.myplayer.app.PlayerHolder
import com.myplayer.app.PlayerViewModel
import com.myplayer.app.data.Media
import com.myplayer.app.ui.screens.FullVideoPlayer
import com.myplayer.app.ui.screens.findActivity
import com.myplayer.app.ui.screens.formatDuration

private object Routes {
    const val HOME = "home"
    const val FOLDER = "folder/{name}"
    const val PLAYER = "player"
    fun folder(name: String) = "folder/${Uri.encode(name)}"
}

@Composable
fun PlayerApp(vm: PlayerViewModel, external: ExternalMedia?, onExternalHandled: () -> Unit) {
    val nav = rememberNavController()
    val context = LocalContext.current

    // Dusri app se file aayi: seedha chalao
    LaunchedEffect(external) {
        val ext = external ?: return@LaunchedEffect
        val title = ext.uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        PlayerHolder.playUri(context, ext.uri, title, isAudio = ext.mime?.startsWith("audio") == true)
        nav.navigate(Routes.PLAYER) { launchSingleTop = true }
        onExternalHandled()
    }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) { HomeScreen(vm, nav) }
        composable(Routes.FOLDER) { entry ->
            FolderScreen(vm, nav, Uri.decode(entry.arguments?.getString("name").orEmpty()))
        }
        composable(Routes.PLAYER) { PlayerScreen(vm, nav) }
    }
}

// ---------------- Player ki halat (title, play/pause...) ----------------

private class NowPlaying(val title: String, val mediaId: String, val isPlaying: Boolean, val hasItem: Boolean)

@Composable
private fun rememberNowPlaying(player: ExoPlayer): NowPlaying {
    fun snapshot() = NowPlaying(
        title = player.currentMediaItem?.mediaMetadata?.title?.toString() ?: "",
        mediaId = player.currentMediaItem?.mediaId ?: "",
        isPlaying = player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING),
        hasItem = player.currentMediaItem != null
    )
    var state by remember { mutableStateOf(snapshot()) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) {
                state = snapshot()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    return state
}

private fun isAudioId(id: String) = id.startsWith("a") || id == "ext:audio"

// ---------------- Player screen ----------------

@Composable
private fun PlayerScreen(vm: PlayerViewModel, nav: NavController) {
    val context = LocalContext.current
    val activity = remember { context.findActivity() as? MainActivity }
    val player = remember { PlayerHolder.get(context) }
    val now = rememberNowPlaying(player)
    val isAudio = isAudioId(now.mediaId)

    if (!now.hasItem) {
        LaunchedEffect(Unit) { nav.popBackStack() }
        return
    }

    // Video ke hisaab se PiP khirki ka size
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val r = videoSize.width.toFloat() / videoSize.height
                    PipState.aspect = when {
                        r > 2.39f -> Rational(239, 100)
                        r < 1f / 2.39f -> Rational(100, 239)
                        else -> Rational(videoSize.width, videoSize.height)
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // Dustbin: Android 11+ par Recycle bin (Trash) mein, wahan se 30 din mein wapas laa sakte hain
    val canDelete = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        (now.mediaId.startsWith("v") || now.mediaId.startsWith("a"))
    val pendingDelete = remember { mutableStateOf<Int?>(null) }
    val deleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val idx = pendingDelete.value
        pendingDelete.value = null
        if (result.resultCode == android.app.Activity.RESULT_OK && idx != null) {
            if (player.mediaItemCount <= 1) {
                player.stop()
                player.clearMediaItems()
            } else {
                player.removeMediaItem(idx)
            }
            vm.refresh()
            android.widget.Toast.makeText(context, "Deleted", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    fun deleteCurrent(forever: Boolean) {
        val item = player.currentMediaItem ?: return
        val uri = item.localConfiguration?.uri ?: return
        val sender = runCatching {
            if (forever) MediaStore.createDeleteRequest(context.contentResolver, listOf(uri)).intentSender
            else MediaStore.createTrashRequest(context.contentResolver, listOf(uri), true).intentSender
        }.getOrNull() ?: return
        player.pause()
        pendingDelete.value = player.currentMediaItemIndex
        deleteLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    DisposableEffect(isAudio) {
        PipState.autoPip = !isAudio
        onDispose {
            PipState.autoPip = false
            // Video screen se wapas: video ruk jaye. Gaana chalta rahe (neeche mini player).
            if (!isAudio && !PipState.inPip) player.pause()
        }
    }

    FullVideoPlayer(
        player = player,
        title = now.title,
        mediaKey = now.mediaId,
        isAudio = isAudio,
        inPip = PipState.inPip,
        onEnterPip = { activity?.enterPip() },
        onBack = { nav.popBackStack() },
        onDelete = if (canDelete) ({ deleteCurrent(forever = false) }) else null,
        onDeleteForever = if (canDelete) ({ deleteCurrent(forever = true) }) else null,
        onPrevious = if (player.hasPreviousMediaItem()) ({ player.seekToPreviousMediaItem() }) else null,
        onNext = if (player.hasNextMediaItem()) ({ player.seekToNextMediaItem() }) else null,
        doubleTapSeconds = vm.doubleTapSeconds,
        onDoubleTapChange = vm::setDoubleTap
    )
}

// ---------------- Home ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(vm: PlayerViewModel, nav: NavController) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Video Player", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { vm.refresh() }) { Icon(Icons.Filled.Refresh, "Refresh") }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("Play with other apps' sound")
                                        Text(
                                            "Chrome / YouTube won't pause",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                trailingIcon = {
                                    Checkbox(checked = vm.mixWithOthers, onCheckedChange = { vm.setMix(it) })
                                },
                                onClick = { vm.setMix(!vm.mixWithOthers) }
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Column {
                MiniPlayer(onOpen = { nav.navigate(Routes.PLAYER) { launchSingleTop = true } })
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Icon(Icons.Outlined.VideoLibrary, null) }, label = { Text("Videos") }
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1 },
                        icon = { Icon(Icons.Outlined.LibraryMusic, null) }, label = { Text("Music") }
                    )
                }
            }
        }
    ) { padding ->
        PermissionGate(padding, onGranted = { vm.refresh() }) {
            val loading by vm.loading.collectAsStateWithLifecycle()
            if (loading) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (tab == 0) {
                FoldersList(vm, padding) { nav.navigate(Routes.folder(it)) }
            } else {
                MusicList(vm, padding) { list, index ->
                    PlayerHolder.playList(context, list, index)
                }
            }
        }
    }
}

@Composable
private fun FoldersList(vm: PlayerViewModel, padding: PaddingValues, onOpen: (String) -> Unit) {
    val folders by vm.folders.collectAsStateWithLifecycle()
    if (folders.isEmpty()) {
        Message("No videos found", padding)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        itemsIndexed(folders, key = { _, f -> f.name }) { _, folder ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onOpen(folder.name) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(110.dp)
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = folder.items.first().uri, contentDescription = null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                    Icon(
                        Icons.Filled.Folder, null, tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .size(18.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(folder.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (folder.items.size == 1) "1 video" else "${folder.items.size} videos",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicList(vm: PlayerViewModel, padding: PaddingValues, onPlay: (List<Media>, Int) -> Unit) {
    val audio by vm.audio.collectAsStateWithLifecycle()
    if (audio.isEmpty()) {
        Message("No music found", padding)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
        itemsIndexed(audio, key = { _, m -> m.id }) { index, song ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPlay(audio, index) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Filled.MusicNote, null, tint = MaterialTheme.colorScheme.primary) }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(song.artist, formatDuration(song.duration)).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/** Neeche chhota player: jo chal raha hai uska naam, play/pause, agla. */
@Composable
private fun MiniPlayer(onOpen: () -> Unit) {
    val context = LocalContext.current
    val player = remember { PlayerHolder.get(context) }
    val now = rememberNowPlaying(player)
    if (!now.hasItem) return
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                if (isAudioId(now.mediaId)) Icons.Filled.MusicNote else Icons.Outlined.VideoLibrary,
                null, tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Text(now.title, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                Icon(if (now.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play/Pause")
            }
            if (player.hasNextMediaItem()) {
                IconButton(onClick = { player.seekToNextMediaItem() }) { Icon(Icons.Filled.SkipNext, "Next") }
            }
        }
    }
}

// ---------------- Folder ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FolderScreen(vm: PlayerViewModel, nav: NavController, name: String) {
    val context = LocalContext.current
    val folders by vm.folders.collectAsStateWithLifecycle()
    val items = remember(folders, name) { vm.folderItems(name) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${items.size} videos", style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        },
        bottomBar = { MiniPlayer(onOpen = { nav.navigate(Routes.PLAYER) { launchSingleTop = true } }) }
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            itemsIndexed(items, key = { _, m -> m.id }) { index, video ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            PlayerHolder.playList(context, items, index)
                            nav.navigate(Routes.PLAYER) { launchSingleTop = true }
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .width(128.dp)
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        AsyncImage(
                            model = video.uri, contentDescription = null,
                            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                        )
                        Text(
                            formatDuration(video.duration),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 4.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(video.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            Formatter.formatShortFileSize(context, video.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ---------------- Permission ----------------

private fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
        Manifest.permission.POST_NOTIFICATIONS
    )
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_AUDIO,
        Manifest.permission.POST_NOTIFICATIONS
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

private fun hasAccess(context: Context): Boolean {
    val needed = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> listOf(
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.READ_MEDIA_AUDIO,
            Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
        )
        else -> listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
    return needed.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
}

@Composable
private fun PermissionGate(padding: PaddingValues, onGranted: () -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasAccess(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = hasAccess(context)
    }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(mediaPermissions()) }
    LaunchedEffect(granted) { if (granted) onGranted() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) granted = hasAccess(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (granted) {
        content()
    } else {
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("Allow access to your videos and music", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Button(onClick = { launcher.launch(mediaPermissions()) }) { Text("Allow") }
            TextButton(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                )
            }) { Text("Open settings") }
        }
    }
}

@Composable
private fun Message(text: String, padding: PaddingValues) {
    Box(
        Modifier
            .fillMaxSize()
            .padding(padding),
        contentAlignment = Alignment.Center
    ) { Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

