package com.myplayer.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.myplayer.app.data.Folder
import com.myplayer.app.data.Media
import com.myplayer.app.data.MediaRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PlayerViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = MediaRepository(app)
    private val prefs = app.getSharedPreferences("player", Context.MODE_PRIVATE)

    private val _videos = MutableStateFlow<List<Media>>(emptyList())
    val videos: StateFlow<List<Media>> = _videos.asStateFlow()

    private val _folders = MutableStateFlow<List<Folder>>(emptyList())
    val folders: StateFlow<List<Folder>> = _folders.asStateFlow()

    private val _audio = MutableStateFlow<List<Media>>(emptyList())
    val audio: StateFlow<List<Media>> = _audio.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    /** Dusri apps (Chrome / YouTube) ki awaaz ke saath chalo. Default: ON. */
    var mixWithOthers by mutableStateOf(prefs.getBoolean("mix", true))
        private set

    /** Screen par double-tap se kitne second aage/peeche. */
    var doubleTapSeconds by mutableIntStateOf(prefs.getInt("double_tap", 30))
        private set

    fun refresh() {
        viewModelScope.launch {
            val v = repo.loadVideos()
            _videos.value = v
            _folders.value = v.groupBy { it.folder }
                .map { (name, items) -> Folder(name, items) }
                .sortedWith(compareByDescending<Folder> { it.items.first().dateAdded })
            _audio.value = repo.loadAudio()
            _loading.value = false
        }
    }

    fun setMix(value: Boolean) {
        mixWithOthers = value
        prefs.edit().putBoolean("mix", value).apply()
        PlayerHolder.applyMixSetting(value)
    }

    fun setDoubleTap(seconds: Int) {
        doubleTapSeconds = seconds
        prefs.edit().putInt("double_tap", seconds).apply()
    }

    fun folderItems(name: String): List<Media> = _folders.value.firstOrNull { it.name == name }?.items.orEmpty()
}
