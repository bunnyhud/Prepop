package com.nexora.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

@Composable
private fun NexoraMusicApp() {
    var playing by remember { mutableStateOf(false) }
    var tab by remember { mutableStateOf("Главная") }
    var progress by remember { mutableFloatStateOf(0.38f) }
    val animatedProgress by animateFloatAsState(progress, label = "track-progress")
    MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Panel, primary = Violet)) {
        Scaffold(containerColor = Night, bottomBar = {
            NavigationBar(containerColor = Panel) {
                listOf("Главная" to Icons.Default.Home, "Поиск" to Icons.Default.Search, "Библиотека" to Icons.Default.LibraryMusic, "Тексты" to Icons.Default.MusicNote).forEach { (label, icon) ->
                    NavigationBarItem(selected = tab == label, onClick = { tab = label }, icon = { Icon(icon, null) }, label = { Text(label) })
                }
            }
        }) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 22.dp)) {
                Row(Modifier.fillMaxWidth().padding(top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("NEXORA", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black, letterSpacing = 3.sp)
                        Text("MUSIC", color = Violet, fontSize = 12.sp, letterSpacing = 5.sp)
                    }
                    IconButton(onClick = { tab = "Настройки" }) { Icon(Icons.Default.Settings, null, tint = Color.White) }
                }
                Spacer(Modifier.height(28.dp))
                Text("ТВОЁ ЗВУЧАНИЕ", color = Muted, fontSize = 11.sp, letterSpacing = 2.sp)
                Text(when(tab) { "Поиск" -> "Найди свой звук"; "Библиотека" -> "Твоя коллекция"; "Тексты" -> "Пой вместе"; else -> "Погрузись в музыку" }, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(20.dp))
                Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(28.dp)).background(Brush.linearGradient(listOf(Color(0xFF32145B), Color(0xFF100D19), Color(0xFF54248A)))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.GraphicEq, null, tint = Color.White.copy(alpha = .9f), modifier = Modifier.size(86.dp))
                    Text("YOUR SOUND. YOUR SPACE.", Modifier.align(Alignment.BottomStart).padding(18.dp), color = Color.White.copy(alpha = .8f), fontSize = 10.sp, letterSpacing = 2.sp)
                }
                Spacer(Modifier.height(24.dp))
                Text("Недавно слушали", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                repeat(3) { index ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(48.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Violet, Color(0xFF28123E)))), contentAlignment = Alignment.Center) { Icon(Icons.Default.MusicNote, null, tint = Color.White) }
                        Column(Modifier.weight(1f).padding(start = 12.dp)) {
                            Text(listOf("Midnight Echo", "Purple Horizon", "After the Lights")[index], color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("Локальная медиатека · Добавь свои треки", color = Muted, fontSize = 11.sp)
                        }
                        Icon(Icons.Default.MoreVert, null, tint = Muted)
                    }
                }
                Spacer(Modifier.weight(1f))
                AnimatedVisibility(visible = true) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Panel).padding(15.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Album, null, tint = Violet, modifier = Modifier.size(38.dp))
                            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                                Text("Ничего не играет", color = Color.White, fontWeight = FontWeight.Bold)
                                Text("Выбери музыку из телефона", color = Muted, fontSize = 11.sp)
                            }
                            IconButton(onClick = { playing = !playing }) { Icon(if (playing) Icons.Default.Pause else Icons.Default.PlayArrow, null, tint = Color.White) }
                        }
                        Slider(value = animatedProgress, onValueChange = { progress = it }, colors = SliderDefaults.colors(thumbColor = Violet, activeTrackColor = Violet, inactiveTrackColor = Color(0xFF39313F)))
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
