package com.nexora.music

import android.net.Uri
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.os.Bundle
import android.content.ComponentName
import android.os.Handler
import android.os.Looper
import java.util.concurrent.Executor
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

private val Night = Color(0xFF09070F)
private val Panel = Color(0xFF171220)
private val Violet = Color(0xFF9B5CFF)
private val Muted = Color(0xFF85808F)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { NexoraMusicApp() }
    }
}

private data class AudioTrack(val title: String, val uri: Uri)

@Composable
private fun NexoraMusicApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            errorMessage = "Уведомления отключены. Управление воспроизведением на экране блокировки может быть ограничено."
        }
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    var player by remember { mutableStateOf<MediaController?>(null) }
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        val mainExecutor = Executor { command -> Handler(Looper.getMainLooper()).post(command) }
        future.addListener({
            runCatching { player = future.get() }
        }, mainExecutor)
        onDispose {
            if (player != null) player?.release()
            else future.cancel(false)
        }
    }
    val preferences = remember { context.getSharedPreferences("nexora_music", android.content.Context.MODE_PRIVATE) }
    val accentPalette = listOf(
        "Фиолетовый" to Color(0xFF9B5CFF),
        "Лайм" to Color(0xFFC6FF3D),
        "Голубой" to Color(0xFF42C8FF),
        "Розовый" to Color(0xFFFF62B5)
    )
    var accentName by remember { mutableStateOf(preferences.getString("accent_name", "Фиолетовый") ?: "Фиолетовый") }
    val accentColor = accentPalette.firstOrNull { it.first == accentName }?.second ?: Color(0xFF9B5CFF)
    var tracks by remember {
        mutableStateOf(preferences.getString("tracks", null).orEmpty().split("\n").filter { it.contains("|") }.mapNotNull { row ->
            val parts = row.split("|", limit = 2)
            runCatching { AudioTrack(parts[0], Uri.parse(parts[1])) }.getOrNull()
        })
    }
    var currentTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var favorites by remember {
        mutableStateOf(preferences.getStringSet("favorites", emptySet()).orEmpty())
    }
    var playlists by remember {
        mutableStateOf(preferences.getString("playlists", "").orEmpty().split("\n").filter { it.contains("|") }
            .associate { row -> row.substringBefore("|") to row.substringAfter("|").split(",").filter { it.isNotBlank() } })
    }
    var playlistDialogTrack by remember { mutableStateOf<AudioTrack?>(null) }
    var playlistName by remember { mutableStateOf("") }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var selectedPlaylist by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    val playButtonScale by animateFloatAsState(targetValue = if (isPlaying) 1.08f else 1f, label = "play-button-scale")
    var duration by remember { mutableLongStateOf(0L) }
    var position by remember { mutableLongStateOf(0L) }
    var tab by remember { mutableStateOf("Главная") }
    var searchQuery by remember { mutableStateOf("") }
    var showNowPlaying by remember { mutableStateOf(false) }
    var sleepTimerMinutes by remember { mutableIntStateOf(0) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatOneEnabled by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(preferences.getFloat("playback_speed", 1f)) }
    var equalizerPreset by remember { mutableStateOf(preferences.getString("equalizer_preset", "Ровный") ?: "Ровный") }
    var listeningHistory by remember { mutableStateOf(preferences.getString("history", "").orEmpty().split("\n").filter { it.isNotBlank() }) }
    var lyricLines by remember { mutableStateOf(emptyList<LyricLine>()) }
    var lyricFileName by remember { mutableStateOf<String?>(null) }
    var audiusQuery by remember { mutableStateOf("") }
    var selectedOnlineSource by remember { mutableStateOf("Audius") }
    var audiusResults by remember { mutableStateOf(emptyList<AudiusTrack>()) }
    var audiusLoading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    val lyricsPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Не удалось прочитать файл")
            }.onSuccess { content ->
                lyricLines = parseLrc(content)
                lyricFileName = uri.lastPathSegment?.substringAfterLast('/') ?: "LRC"
                if (lyricLines.isEmpty()) errorMessage = "В LRC-файле не найдены строки с временными метками."
            }.onFailure { errorMessage = "Не удалось открыть файл текстов песни." }
        }
    }

    LaunchedEffect(tracks) {
        val saved = tracks.joinToString("\n") { it.title + "|" + it.uri }
        preferences.edit().putString("tracks", saved).apply()
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val added = uris.map { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
                ?: "Неизвестный трек"
            AudioTrack(name.substringBeforeLast('.', name), uri)
        }
        tracks = (tracks + added).distinctBy { it.uri }
    }

    DisposableEffect(player) {
        val activePlayer = player
        if (activePlayer != null) {
            isPlaying = activePlayer.isPlaying
            shuffleEnabled = activePlayer.shuffleModeEnabled
            repeatOneEnabled = activePlayer.repeatMode == Player.REPEAT_MODE_ONE
            activePlayer.setPlaybackSpeed(playbackSpeed)
            currentTrack = activePlayer.currentMediaItem?.mediaMetadata?.title?.toString()?.let { title ->
                tracks.firstOrNull { it.title == title }
            }
            val listener = object : Player.Listener {
                override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
                override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) { shuffleEnabled = shuffleModeEnabled }
                override fun onRepeatModeChanged(repeatMode: Int) { repeatOneEnabled = repeatMode == Player.REPEAT_MODE_ONE }
                override fun onPlaybackParametersChanged(playbackParameters: androidx.media3.common.PlaybackParameters) { playbackSpeed = playbackParameters.speed }
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val title = mediaItem?.mediaMetadata?.title?.toString()
                    currentTrack = tracks.firstOrNull { it.title == title } ?: mediaItem?.localConfiguration?.uri?.let { uri -> AudioTrack(title ?: "Без названия", uri) }
                    currentTrack?.let { track ->
                        listeningHistory = (listOf(track.title + "|" + track.uri) + listeningHistory.filterNot { it.endsWith(track.uri.toString()) }).take(30)
                        preferences.edit().putString("history", listeningHistory.joinToString("\n")).apply()
                    }
                }
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_READY) duration = activePlayer.duration.coerceAtLeast(0L)
                }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                    errorMessage = "Не удалось воспроизвести этот аудиофайл."
                }
            }
            activePlayer.addListener(listener)
            onDispose { activePlayer.removeListener(listener) }
        } else {
            onDispose { }
        }
    }

    LaunchedEffect(equalizerPreset) {
        AudioEqualizer.applyPreset(equalizerPreset)
    }

    LaunchedEffect(sleepTimerMinutes, player) {
        if (sleepTimerMinutes > 0) {
            delay(sleepTimerMinutes * 60_000L)
            player?.pause()
            sleepTimerMinutes = 0
        }
    }

    LaunchedEffect(player, isPlaying) {
        while (true) {
            position = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
            val playerDuration = player?.duration ?: 0L
            if (playerDuration > 0) duration = playerDuration
            delay(400)
        }
    }

    val visibleTracks = when (tab) {
        "Поиск" -> tracks.filter { it.title.contains(searchQuery, ignoreCase = true) }
        "Библиотека" -> selectedPlaylist?.let { name -> playlists[name].orEmpty().mapNotNull { uri -> tracks.firstOrNull { it.uri.toString() == uri } } } ?: tracks
        else -> tracks
    }

    fun playTrack(track: AudioTrack) {
        val activePlayer = player
        if (activePlayer == null) {
            errorMessage = "Подключаем аудиосервис. Попробуй ещё раз через секунду."
            return
        }
        val queue = (if (tab == "Библиотека" && selectedPlaylist != null) visibleTracks else tracks).ifEmpty { listOf(track) }
        val mediaItems = queue.map { queuedTrack ->
            MediaItem.Builder()
                .setUri(queuedTrack.uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(queuedTrack.title)
                        .setArtist("NEXORA MUSIC")
                        .build()
                )
                .build()
        }
        val startIndex = queue.indexOfFirst { it.uri == track.uri }.coerceAtLeast(0)
        currentTrack = track
        errorMessage = null
        activePlayer.setMediaItems(mediaItems, startIndex, 0L)
        activePlayer.prepare()
        activePlayer.play()
    }

    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = accentColor)) {
        Scaffold(containerColor = Night, bottomBar = {
            NavigationBar(containerColor = Panel) {
                listOf("Главная" to Icons.Default.Home, "Поиск" to Icons.Default.Search, "Библиотека" to Icons.Default.LibraryMusic, "Тексты" to Icons.Default.MusicNote, "Источники" to Icons.Default.Public, "Настройки" to Icons.Default.Settings).forEach { (label, icon) ->
                    val selected = tab == label
                    val iconScale by animateFloatAsState(if (selected) 1.14f else 1f, label = "nav-$label")
                    NavigationBarItem(selected = selected, onClick = { tab = label }, icon = { Icon(icon, null, modifier = Modifier.scale(iconScale)) }, label = { Text(label) })
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 22.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NEXORA", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                        Text("MUSIC", color = accentColor, fontSize = 12.sp, letterSpacing = 5.sp)
                        val pillPulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "brand-pill").animateFloat(
                            initialValue = 0.35f, targetValue = 1f,
                            animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                                animation = androidx.compose.animation.core.tween(1500, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse
                            ), label = "brand-pill-alpha"
                        )
                        Box(Modifier.padding(top = 8.dp).width(28.dp).height(5.dp).clip(RoundedCornerShape(50)).background(accentColor.copy(alpha = pillPulse)))
                    }
                    IconButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) {
                        Icon(Icons.Default.Add, "Добавить музыку", tint = Color.White)
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text("ТВОЁ ЗВУЧАНИЕ", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                Text(when (tab) {
                    "Поиск" -> "Найди свой звук"
                    "Библиотека" -> "Твоя коллекция"
                    "Тексты" -> "Пой вместе"
                    "Источники" -> "Музыка онлайн"
                    "Настройки" -> "Настрой звучание"
                    else -> "Погрузись в музыку"
                }, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(18.dp))
                if (tab == "Настройки") {
                    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
                        item {
                            Text("ТАЙМЕР СНА", color = accentColor, fontSize = 11.sp, letterSpacing = 2.sp)
                            Text("Остановить музыку через выбранное время", color = Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(15, 30, 45, 60).forEach { minutes ->
                                    FilterChip(selected = sleepTimerMinutes == minutes, onClick = { sleepTimerMinutes = minutes }, label = { Text("$minutes мин") }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.White))
                                }
                            }
                            if (sleepTimerMinutes > 0) {
                                Text("Таймер активен: $sleepTimerMinutes мин", color = Color.White, modifier = Modifier.padding(top = 8.dp))
                                TextButton(onClick = { sleepTimerMinutes = 0 }) { Text("Отменить таймер", color = accentColor) }
                            }
                            Spacer(Modifier.height(26.dp))
                            Text("УПРАВЛЕНИЕ ВОСПРОИЗВЕДЕНИЕМ", color = accentColor, fontSize = 11.sp, letterSpacing = 1.5.sp)
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Перемешивание", color = Color.White)
                                    Text("Случайный порядок треков", color = Muted, fontSize = 11.sp)
                                }
                                Switch(checked = shuffleEnabled, onCheckedChange = { shuffleEnabled = it; player?.shuffleModeEnabled = it })
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Повтор одного трека", color = Color.White)
                                    Text("Автоматически повторять композицию", color = Muted, fontSize = 11.sp)
                                }
                                Switch(checked = repeatOneEnabled, onCheckedChange = { repeatOneEnabled = it; player?.repeatMode = if (it) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF })
                            }
                            Spacer(Modifier.height(26.dp))
                            Text("СКОРОСТЬ ВОСПРОИЗВЕДЕНИЯ", color = accentColor, fontSize = 11.sp, letterSpacing = 1.5.sp)
                            Text("Измени темп музыки", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                                    FilterChip(
                                        modifier = Modifier.weight(1f),
                                        selected = playbackSpeed == speed,
                                        onClick = {
                                            playbackSpeed = speed
                                            preferences.edit().putFloat("playback_speed", speed).apply()
                                            player?.setPlaybackSpeed(speed)
                                        },
                                        label = { Text("${speed}x") },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.White)
                                    )
                                }
                            }
                            Spacer(Modifier.height(26.dp))
                            Text("ЭКВАЛАЙЗЕР", color = accentColor, fontSize = 11.sp, letterSpacing = 1.5.sp)
                            Text("Системная обработка звука во время воспроизведения", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Ровный", "Бас", "Поп").forEach { preset ->
                                    FilterChip(
                                        selected = equalizerPreset == preset,
                                        onClick = {
                                            equalizerPreset = preset
                                            preferences.edit().putString("equalizer_preset", preset).apply()
                                            AudioEqualizer.applyPreset(preset)
                                            errorMessage = null
                                        },
                                        label = { Text(preset) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.White)
                                    )
                                }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf("Рок", "Классика").forEach { preset ->
                                    FilterChip(
                                        selected = equalizerPreset == preset,
                                        onClick = {
                                            equalizerPreset = preset
                                            preferences.edit().putString("equalizer_preset", preset).apply()
                                            AudioEqualizer.applyPreset(preset)
                                            errorMessage = null
                                        },
                                        label = { Text(preset) },
                                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor, selectedLabelColor = Color.White)
                                    )
                                }
                            }
                            Spacer(Modifier.height(26.dp))
                            Text("ЦВЕТ АКЦЕНТА", color = accentColor, fontSize = 11.sp, letterSpacing = 1.5.sp)
                            Text("Выбери оттенок интерфейса", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                accentPalette.chunked(2).forEach { row ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { (name, color) ->
                                            FilterChip(
                                                modifier = Modifier.weight(1f),
                                                selected = accentName == name,
                                                onClick = {
                                                    accentName = name
                                                    preferences.edit().putString("accent_name", name).apply()
                                                },
                                                label = { Text(name) },
                                                leadingIcon = { Icon(Icons.Default.Circle, null, tint = color) },
                                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accentColor.copy(alpha = 0.25f), selectedLabelColor = Color.White)
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(26.dp))
                            Text("НЕДАВНО СЛУШАЛИ", color = accentColor, fontSize = 11.sp, letterSpacing = 1.5.sp)
                            if (listeningHistory.isEmpty()) {
                                Text("История появится после воспроизведения музыки.", color = Muted, fontSize = 12.sp, modifier = Modifier.padding(top = 10.dp))
                            } else {
                                listeningHistory.forEach { row ->
                                    val title = row.substringBefore("|")
                                    val uri = row.substringAfter("|", "")
                                    Row(Modifier.fillMaxWidth().clickable {
                                        if (uri.isNotBlank()) {
                                            val track = tracks.firstOrNull { it.uri.toString() == uri } ?: AudioTrack(title, Uri.parse(uri))
                                            tab = "Главная"
                                            playTrack(track)
                                        }
                                    }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.History, null, tint = Muted)
                                        Text(title, color = Color.White, modifier = Modifier.weight(1f).padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Icon(Icons.Default.PlayArrow, null, tint = accentColor)
                                    }
                                }
                            }
                            TextButton(onClick = {
                                listeningHistory = emptyList()
                                preferences.edit().remove("history").apply()
                            }) { Text("Очистить историю", color = Muted) }
                        }
                    }
                } else if (tab == "Источники") {
                    Text("ИСТОЧНИКИ МУЗЫКИ", color = accentColor, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    val sourceRows = listOf(
                        listOf("Audius", "Jamendo", "SoundCloud"),
                        listOf("Spotify", "VK Музыка", "Яндекс Музыка")
                    )
                    sourceRows.forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { source ->
                                val active = selectedOnlineSource == source
                                Surface(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).clickable {
                                        selectedOnlineSource = source
                                        errorMessage = null
                                        if (source != "Audius") {
                                            val sourceUrl = when (source) {
                                                "Яндекс Музыка" -> "https://music.yandex.ru/"
                                                "VK Музыка" -> "https://vk.com/music"
                                                "Spotify" -> "https://open.spotify.com/"
                                                "SoundCloud" -> "https://soundcloud.com/"
                                                "Jamendo" -> "https://www.jamendo.com/"
                                                else -> null
                                            }
                                            if (sourceUrl != null) {
                                                runCatching {
                                                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(sourceUrl)))
                                                }.onFailure {
                                                    errorMessage = "Не удалось открыть $source. Проверь подключение к интернету."
                                                }
                                            }
                                        }
                                    },
                                    color = if (active) accentColor.copy(alpha = 0.22f) else Panel,
                                    shape = RoundedCornerShape(13.dp),
                                    border = if (active) androidx.compose.foundation.BorderStroke(1.dp, accentColor) else null
                                ) {
                                    Column(Modifier.padding(vertical = 12.dp, horizontal = 3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(source, color = if (active) accentColor else Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(if (source == "Audius") "Встроенный каталог" else "Открыть сервис", color = Muted, fontSize = 9.sp)
                                    }
                                }
                            }
                        }
                    }
                    if (selectedOnlineSource == "Audius") {
                    Text("AUDIUS · ОТКРЫТЫЙ МУЗЫКАЛЬНЫЙ КАТАЛОГ", color = accentColor, fontSize = 10.sp)
                    OutlinedTextField(value = audiusQuery, onValueChange = { audiusQuery = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Поиск музыки, исполнителя…") }, leadingIcon = { Icon(Icons.Default.Search, null, tint = accentColor) }, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accentColor, unfocusedBorderColor = Muted, focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                    Button(onClick = {
                        val query = audiusQuery.trim()
                        if (query.isNotEmpty()) coroutineScope.launch {
                            audiusLoading = true
                            runCatching { searchAudiusTracks(query) }
                                .onSuccess { audiusResults = it }
                                .onFailure { errorMessage = "Каталог временно недоступен. Проверь интернет." }
                            audiusLoading = false
                        }
                    }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                        Text(if (audiusLoading) "Ищем…" else "Найти музыку")
                    }
                    if (audiusLoading) CircularProgressIndicator(color = accentColor)
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 8.dp)) {
                        itemsIndexed(audiusResults) { _, track ->
                            Row(Modifier.fillMaxWidth().clickable {
                                val activePlayer = player
                                if (activePlayer != null) {
                                    val uri = Uri.parse(track.streamUrl)
                                    val item = MediaItem.Builder().setUri(uri).setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).build()).build()
                                    currentTrack = AudioTrack(track.title, uri)
                                    activePlayer.setMediaItem(item)
                                    activePlayer.prepare()
                                    activePlayer.play()
                                } else errorMessage = "Плеер ещё подключается."
                            }.padding(vertical = 10.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.MusicNote, null, tint = accentColor, modifier = Modifier.size(34.dp))
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(track.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(track.artist + " · Audius", color = Muted, fontSize = 11.sp)
                                }
                                Surface(Modifier.size(42.dp).clip(RoundedCornerShape(50)).clickable {
                                    val activePlayer = player
                                    if (activePlayer != null) {
                                        val uri = Uri.parse(track.streamUrl)
                                        val item = MediaItem.Builder().setUri(uri).setMediaMetadata(MediaMetadata.Builder().setTitle(track.title).setArtist(track.artist).build()).build()
                                        currentTrack = AudioTrack(track.title, uri)
                                        activePlayer.setMediaItem(item)
                                        activePlayer.prepare()
                                        activePlayer.play()
                                    }
                                }, color = accentColor.copy(alpha = 0.2f), shape = RoundedCornerShape(50)) {
                                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Default.PlayArrow, "Воспроизвести", tint = accentColor) }
                                }
                            }
                        }
                    }
                    if (audiusResults.isEmpty() && !audiusLoading) Text("Введи название композиции или исполнителя и нажми «Найти музыку».", color = Muted, fontSize = 12.sp)
                    } else {
                        val selectedSourceDescription = when (selectedOnlineSource) {
                            "Яндекс Музыка" -> "Откроется официальный сервис Яндекс Музыки. Поиск, аккаунт, подписка и воспроизведение управляются самим сервисом."
                            "VK Музыка" -> "Откроется официальный раздел VK Музыки. Вход и воспроизведение выполняются в VK."
                            "Spotify" -> "Откроется официальный Spotify. Доступность воспроизведения зависит от региона и аккаунта."
                            "SoundCloud" -> "Откроется официальный SoundCloud."
                            "Jamendo" -> "Откроется официальный каталог Jamendo."
                            else -> "Открой музыкальный сервис."
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(selectedOnlineSource.uppercase(), color = accentColor, fontSize = 12.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                        Text(selectedSourceDescription, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                        Button(
                            onClick = {
                                val sourceUrl = when (selectedOnlineSource) {
                                    "Яндекс Музыка" -> "https://music.yandex.ru/"
                                    "VK Музыка" -> "https://vk.com/music"
                                    "Spotify" -> "https://open.spotify.com/"
                                    "SoundCloud" -> "https://soundcloud.com/"
                                    "Jamendo" -> "https://www.jamendo.com/"
                                    else -> null
                                }
                                if (sourceUrl != null) runCatching {
                                    context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(sourceUrl)))
                                }.onFailure { errorMessage = "Не удалось открыть сервис." }
                            },
                            modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                        ) {
                            Icon(Icons.Default.OpenInNew, null)
                            Spacer(Modifier.width(8.dp))
                            Text("Открыть $selectedOnlineSource")
                        }
                        Text("Этот источник пока открывается отдельно и не передаёт аудио в плеер NEXORA.", color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                } else if (tab == "Тексты") {

                    LyricsPanel(lyricLines, position, lyricFileName) { lyricsPicker.launch(arrayOf("text/*", "application/octet-stream")) }
                } else {
                    Box(
                        Modifier.fillMaxWidth().height(155.dp).clip(RoundedCornerShape(26.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFF32145B), Color(0xFF100D19), Color(0xFF54248A)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.GraphicEq, null, tint = Color.White, modifier = Modifier.size(76.dp))
                        Text("YOUR SOUND. YOUR SPACE.", Modifier.align(Alignment.BottomStart).padding(17.dp), color = Color.White.copy(alpha = .8f), fontSize = 10.sp, letterSpacing = 2.sp)
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (tab == "Поиск") "Треки в библиотеке" else "Моя музыка", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { audioPicker.launch(arrayOf("audio/*")) }) { Text("Добавить", color = accentColor) }
                    }
                    if (tab == "Библиотека") {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("ПЛЕЙЛИСТЫ", color = accentColor, fontSize = 10.sp, letterSpacing = 1.5.sp, modifier = Modifier.weight(1f))
                            if (selectedPlaylist != null) TextButton(onClick = { selectedPlaylist = null }) { Text("Все треки", color = Muted) }
                        }
                        playlists.keys.forEach { name ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(if (selectedPlaylist == name) Color(0xFF2A1B3B) else Panel)
                                    .clickable { selectedPlaylist = if (selectedPlaylist == name) null else name }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.QueueMusic, null, tint = accentColor)
                                Text(name, color = Color.White, modifier = Modifier.weight(1f).padding(start = 10.dp))
                                Text("${playlists[name]?.size ?: 0}", color = Muted, fontSize = 11.sp)
                            }
                            Spacer(Modifier.height(5.dp))
                        }
                    }
                    if (tab == "Поиск") {
                        OutlinedTextField(value = searchQuery, onValueChange = { searchQuery = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Название трека…", color = Muted) }, leadingIcon = { Icon(Icons.Default.Search, null, tint = accentColor) }, colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = accentColor, unfocusedBorderColor = Panel, focusedTextColor = Color.White, unfocusedTextColor = Color.White))
                    }
                    if (tab == "Библиотека" && favorites.isNotEmpty()) {
                        Text("ИЗБРАННОЕ · " + favorites.size, color = accentColor, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    }
                    if (visibleTracks.isEmpty()) {
                        Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.LibraryMusic, null, tint = Muted, modifier = Modifier.size(42.dp))
                            Spacer(Modifier.height(10.dp))
                            Text(if (tab == "Поиск" && searchQuery.isNotBlank()) "Ничего не найдено" else "Здесь пока пусто", color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Добавь аудиофайлы с телефона", color = Muted, fontSize = 12.sp)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { audioPicker.launch(arrayOf("audio/*")) }, colors = ButtonDefaults.buttonColors(containerColor = accentColor)) {
                                Icon(Icons.Default.FolderOpen, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Выбрать музыку")
                            }
                        }
                    } else {
                        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                            itemsIndexed(visibleTracks) { index, track ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                                        .clickable { playTrack(track) }.padding(vertical = 9.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TrackArtwork(track.uri, Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)))
                                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                        Text(track.title, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("Локальный файл", color = Muted, fontSize = 11.sp)
                                    }
                                    IconButton(onClick = {
                                        favorites = favorites.toMutableSet().also { set ->
                                            if (!set.add(track.uri.toString())) set.remove(track.uri.toString())
                                        }
                                        preferences.edit().putStringSet("favorites", favorites).apply()
                                    }) {
                                        Icon(if (favorites.contains(track.uri.toString())) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "В избранное", tint = if (favorites.contains(track.uri.toString())) accentColor else Muted)
                                    }
                                    IconButton(onClick = { playlistDialogTrack = track }) {
                                        Icon(Icons.Default.PlaylistAdd, "Добавить в плейлист", tint = Muted)
                                    }
                                    IconButton(onClick = { playTrack(track) }) { Icon(Icons.Default.PlayArrow, "Воспроизвести", tint = accentColor) }
                                }
                            }
                        }
                    }
                }
                if (showCreatePlaylist) {
                    AlertDialog(
                        onDismissRequest = { showCreatePlaylist = false },
                        title = { Text("Новый плейлист") },
                        text = { OutlinedTextField(value = playlistName, onValueChange = { playlistName = it }, label = { Text("Название") }, singleLine = true) },
                        confirmButton = {
                            TextButton(onClick = {
                                val name = playlistName.trim()
                                if (name.isNotEmpty() && !playlists.containsKey(name)) {
                                    playlists = playlists + (name to emptyList())
                                    preferences.edit().putString("playlists", playlists.entries.joinToString("\n") { entry -> entry.key + "|" + entry.value.joinToString(",") }).apply()
                                }
                                playlistName = ""
                                showCreatePlaylist = false
                            }) { Text("Создать") }
                        },
                        dismissButton = { TextButton(onClick = { showCreatePlaylist = false }) { Text("Отмена") } }
                    )
                }
                playlistDialogTrack?.let { selectedTrack ->
                    AlertDialog(
                        onDismissRequest = { playlistDialogTrack = null },
                        title = { Text("Добавить в плейлист") },
                        text = {
                            Column {
                                if (playlists.isEmpty()) Text("Сначала создай плейлист во вкладке «Библиотека».")
                                playlists.keys.forEach { name ->
                                    TextButton(onClick = {
                                        val updated = playlists.toMutableMap()
                                        updated[name] = (updated[name].orEmpty() + selectedTrack.uri.toString()).distinct()
                                        playlists = updated
                                        preferences.edit().putString("playlists", playlists.entries.joinToString("\n") { entry -> entry.key + "|" + entry.value.joinToString(",") }).apply()
                                        playlistDialogTrack = null
                                    }) { Text(name) }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { playlistDialogTrack = null }) { Text("Закрыть") } }
                    )
                }

                if (showNowPlaying) {
                    AlertDialog(
                        onDismissRequest = { showNowPlaying = false },
                        title = { Text("СЕЙЧАС ИГРАЕТ", color = accentColor, letterSpacing = 2.sp) },
                        text = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                TrackArtwork(
                                    currentTrack?.uri,
                                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)),
                                    large = true
                                )
                                Spacer(Modifier.height(18.dp))
                                Text(currentTrack?.title ?: "Ничего не играет", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("NEXORA MUSIC · ЛОКАЛЬНЫЙ ФАЙЛ", color = Muted, fontSize = 10.sp)
                                Spacer(Modifier.height(12.dp))
                                Slider(value = if (duration > 0) position.toFloat().coerceIn(0f, duration.toFloat()) else 0f, onValueChange = { player?.seekTo(it.toLong()) }, valueRange = 0f..duration.coerceAtLeast(1L).toFloat(), colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(formatTime(position), color = Muted, fontSize = 11.sp)
                                    Text(formatTime(duration), color = Muted, fontSize = 11.sp)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                    IconButton(onClick = { player?.seekToPreviousMediaItem() }) { Icon(Icons.Default.SkipPrevious, "Предыдущий", tint = Color.White, modifier = Modifier.size(34.dp)) }
                                    IconButton(onClick = { if (player?.isPlaying == true) player?.pause() else player?.play() }) {
                                        Icon(if (isPlaying) Icons.Default.PauseCircleFilled else Icons.Default.PlayCircleFilled, "Воспроизвести", tint = accentColor, modifier = Modifier.size(58.dp))
                                    }
                                    IconButton(onClick = { player?.seekToNextMediaItem() }) { Icon(Icons.Default.SkipNext, "Следующий", tint = Color.White, modifier = Modifier.size(34.dp)) }
                                }
                            }
                        },
                        confirmButton = { TextButton(onClick = { showNowPlaying = false }) { Text("Готово", color = accentColor) } }
                    )
                }
                errorMessage?.let { Text(it, color = Color(0xFFFF8A8A), fontSize = 12.sp) }
                Spacer(Modifier.weight(if (tab == "Тексты") 1f else 0.1f))
                androidx.compose.animation.AnimatedVisibility(
                    visible = currentTrack != null,
                    enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically(initialOffsetY = { it / 2 }),
                    exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically(targetOffsetY = { it / 2 })
                ) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(21.dp)).background(Panel).padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(Modifier.clickable { showNowPlaying = true }, verticalAlignment = Alignment.CenterVertically) {
                        TrackArtwork(currentTrack?.uri, Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)))
                        Column(Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(currentTrack?.title ?: "Ничего не играет", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (currentTrack == null) "Добавь музыку с телефона" else if (currentTrack?.uri?.scheme == "https") "Онлайн-каталог" else "Локальная медиатека", color = Muted, fontSize = 11.sp)
                        }
                        IconButton(onClick = {
                            if (player?.isPlaying == true) player?.pause()
                            else if (currentTrack != null) player?.play()
                            else audioPicker.launch(arrayOf("audio/*"))
                        }) {
                            Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.scale(playButtonScale))
                        }
                    }
                    Slider(
                        value = if (duration > 0) position.toFloat().coerceIn(0f, duration.toFloat()) else 0f,
                        onValueChange = { player?.seekTo(it.toLong()) },
                        valueRange = 0f..(duration.coerceAtLeast(1L).toFloat()),
                        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor, inactiveTrackColor = Color(0xFF39313F))
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatTime(position), color = Muted, fontSize = 10.sp)
                        Text(formatTime(duration), color = Muted, fontSize = 10.sp)
                    }
                }
                Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}


@Composable
private fun TrackArtwork(uri: Uri?, modifier: Modifier = Modifier, large: Boolean = false) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val bitmap by produceState<android.graphics.Bitmap?>(initialValue = null, uri) {
        value = if (uri == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.embeddedPicture?.let { bytes -> BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
                } finally {
                    retriever.release()
                }
            }.getOrNull()
        }
    }
    Box(
        modifier.background(Brush.linearGradient(listOf(Violet, Color(0xFF28123E)))),
        contentAlignment = Alignment.Center
    ) {
        if (bitmap != null) {
            androidx.compose.foundation.Image(
                bitmap = bitmap!!.asImageBitmap(),
                contentDescription = "Обложка альбома",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(
                Icons.Default.Album,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(if (large) 110.dp else 22.dp)
            )
        }
    }
}

private data class LyricLine(val timeMs: Long, val text: String)

private fun parseLrc(content: String): List<LyricLine> {
    val pattern = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?](.*)""")
    return content.lineSequence().flatMap { line ->
        pattern.findAll(line).map { match ->
            val minutes = match.groupValues[1].toLongOrNull() ?: 0L
            val seconds = match.groupValues[2].toLongOrNull() ?: 0L
            val fraction = match.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
            LyricLine((minutes * 60 + seconds) * 1000 + fraction, match.groupValues[4].trim())
        }
    }.filter { it.text.isNotEmpty() }.sortedBy { it.timeMs }.toList()
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.LyricsPanel(lines: List<LyricLine>, positionMs: Long, fileName: String?, onChooseFile: () -> Unit) {
    val listState = rememberLazyListState()
    val activeIndex = lines.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
    LaunchedEffect(activeIndex, lines.size) {
        if (lines.isNotEmpty()) listState.animateScrollToItem(activeIndex)
    }
    Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("СИНХРОНИЗИРОВАННЫЙ ТЕКСТ", color = Muted, fontSize = 10.sp, letterSpacing = 1.5.sp)
                Text(fileName ?: "Файл .lrc не выбран", color = Color.White, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onChooseFile) { Text("Открыть .LRC", color = Violet) }
        }
        if (lines.isEmpty()) {
            Column(Modifier.fillMaxWidth().weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Default.Subtitles, null, tint = Violet, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(12.dp))
                Text("Текст в такт музыке", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("Выбери синхронизированный файл .lrc", color = Muted, fontSize = 12.sp)
            }
        } else {
            LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(vertical = 70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                itemsIndexed(lines) { index, line ->
                    val active = index == activeIndex
                    val color by animateColorAsState(if (active) Color.White else Muted.copy(alpha = .58f), label = "lyric-color")
                    Text(line.text, color = color, fontSize = if (active) 21.sp else 16.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 13.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val totalSeconds = (milliseconds / 1000).coerceAtLeast(0)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
