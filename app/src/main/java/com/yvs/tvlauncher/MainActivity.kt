// === [БЛОК 1: ИМПОРТЫ И ТОЧКА ВХОДА] ===
package com.yvs.tvlauncher

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.speech.RecognizerIntent
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.rememberAsyncImagePainter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    companion object {
        var onHomePressedCallback: (() -> Unit)? = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            YvsLauncherApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            onHomePressedCallback?.invoke()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}
// === [КОНЕЦ БЛОКА 1] ===
// === [БЛОК 2: ГЛАВНЫЙ ЭКРАН И ОСНОВНОЙ КАРКАС] ===
@Composable
fun YvsLauncherApp() {
    val context = LocalContext.current
    val allApps = remember { AppRepository.getInstalledApps(context) }

    var dockPackages by remember { mutableStateOf(AppRepository.getDockPackages(context, allApps)) }
    var secondShelfPkg by remember { mutableStateOf(TvContentRepository.getSecondShelfPackage(context, allApps)) }
    var vokaFavChannelIds by remember { mutableStateOf(TvContentRepository.getFavoriteVokaChannelIds(context)) }
    var wallpaperPath by remember { mutableStateOf(SystemUtils.getSavedWallpaperPath(context)) }
    var weatherData by remember { mutableStateOf<WeatherData?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            weatherData = SystemUtils.fetchWeather(context)
            delay(30 * 60 * 1000L)
        }
    }

    val youtubeItems = remember(allApps) { TvContentRepository.getYouTubeItems(context, allApps) }
    val secondShelfItems = remember(secondShelfPkg, vokaFavChannelIds) {
        TvContentRepository.getSecondShelfItems(context, secondShelfPkg, allApps, vokaFavChannelIds)
    }

    var showAllAppsModal by remember { mutableStateOf(false) }
    var showEditDockModal by remember { mutableStateOf(false) }
    var showSelectShelfSourceModal by remember { mutableStateOf(false) }
    var showVokaChannelsModal by remember { mutableStateOf(false) }
    var showLauncherSettingsModal by remember { mutableStateOf(false) }
    var contextDockApp by remember { mutableStateOf<AppItem?>(null) }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spokenText = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spokenText.isNullOrBlank()) {
            val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                putExtra(SearchManager.QUERY, spokenText)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(searchIntent)
            } catch (_: Exception) {
                Toast.makeText(context, "Запрос: $spokenText", Toast.LENGTH_SHORT).show()
            }
        }
    }

    DisposableEffect(Unit) {
        MainActivity.onHomePressedCallback = {
            contextDockApp = null
            showEditDockModal = false
            showSelectShelfSourceModal = false
            showVokaChannelsModal = false
            showLauncherSettingsModal = false
            showAllAppsModal = false
        }
        onDispose { MainActivity.onHomePressedCallback = null }
    }

    BackHandler(enabled = true) {
        when {
            contextDockApp != null -> contextDockApp = null
            showVokaChannelsModal -> showVokaChannelsModal = false
            showSelectShelfSourceModal -> showSelectShelfSourceModal = false
            showLauncherSettingsModal -> showLauncherSettingsModal = false
            showEditDockModal -> showEditDockModal = false
            showAllAppsModal -> showAllAppsModal = false
        }
    }

    val appMap = remember(allApps) { allApps.associateBy { it.packageName } }
    val dockApps = remember(appMap, dockPackages) { dockPackages.mapNotNull { appMap[it] } }
    val isVokaSelected = secondShelfPkg.contains("voka", ignoreCase = true)
    val secondShelfAppName = remember(appMap, secondShelfPkg) {
        appMap[secondShelfPkg]?.name ?: if (isVokaSelected) "VOKA" else "Избранное"
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF090D16), Color(0xFF131B2E), Color(0xFF0A0E17))
    )

    Box(modifier = Modifier.fillMaxSize().background(backgroundBrush)) {
        if (wallpaperPath != null) {
            Image(
                painter = rememberAsyncImagePainter(File(wallpaperPath!!)),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(modifier = Modifier.fillMaxSize().background(Color(0x88080B12)))
        }

        Row(modifier = Modifier.fillMaxSize()) {
            LeftUtilityStrip(
                weather = weatherData,
                onVoiceSearchClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Скажите название фильма или видео...")
                    }
                    try {
                        voiceLauncher.launch(intent)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Голосовой ввод не поддерживается", Toast.LENGTH_SHORT).show()
                    }
                },
                onWeatherClick = { showLauncherSettingsModal = true }
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(top = 16.dp, bottom = 0.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Box(modifier = Modifier.padding(horizontal = 28.dp)) {
                    TopStatusBar(
                        onOpenLauncherSettings = { showLauncherSettingsModal = true },
                        onOpenTvSettings = { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    YouTubeThreeTileShelf(
                        items = youtubeItems,
                        onItemClick = { item -> TvContentRepository.openContentItem(context, item) }
                    )

                    ContentShelfRow(
                        title = "$secondShelfAppName • Избранные каналы",
                        accentColor = Color(0xFF00B0FF),
                        items = secondShelfItems,
                        actionLabel = if (isVokaSelected) "Каналы ★" else "Сменить программу",
                        secondaryActionLabel = if (isVokaSelected) "Другая программа" else null,
                        onActionClick = {
                            if (isVokaSelected) showVokaChannelsModal = true else showSelectShelfSourceModal = true
                        },
                        onSecondaryActionClick = { showSelectShelfSourceModal = true },
                        onItemClick = { item -> TvContentRepository.openContentItem(context, item) }
                    )
                }

                WebOsBottomDock(
                    dockApps = dockApps,
                    onAppClick = { pkg -> AppRepository.launchApp(context, pkg) },
                    onAppLongClick = { app -> contextDockApp = app },
                    onAddMoreClick = { showEditDockModal = true },
                    onAllAppsClick = { showAllAppsModal = true }
                )
            }
        }

        LauncherModalsHost(
            allApps = allApps,
            dockPackages = dockPackages,
            secondShelfPkg = secondShelfPkg,
            vokaFavChannelIds = vokaFavChannelIds,
            weatherData = weatherData,
            showAllAppsModal = showAllAppsModal,
            showEditDockModal = showEditDockModal,
            showSelectShelfSourceModal = showSelectShelfSourceModal,
            showVokaChannelsModal = showVokaChannelsModal,
            showLauncherSettingsModal = showLauncherSettingsModal,
            contextDockApp = contextDockApp,
            onUpdateDockPackages = { dockPackages = it },
            onUpdateSecondShelfPkg = { secondShelfPkg = it },
            onUpdateVokaChannels = { vokaFavChannelIds = it },
            onUpdateWeather = { weatherData = it },
            onUpdateWallpaper = { wallpaperPath = it },
            onCloseAllApps = { showAllAppsModal = false },
            onCloseEditDock = { showEditDockModal = false },
            onCloseSelectShelf = { showSelectShelfSourceModal = false },
            onCloseVokaChannels = { showVokaChannelsModal = false },
            onCloseSettings = { showLauncherSettingsModal = false },
            onCloseContextMenu = { contextDockApp = null }
        )
    }
}
// === [КОНЕЦ БЛОКА 2] ===
// === [БЛОК 3: ДИСПЕТЧЕР МОДАЛЬНЫХ ОКОН] ===
@Composable
fun LauncherModalsHost(
    allApps: List<AppItem>,
    dockPackages: List<String>,
    secondShelfPkg: String,
    vokaFavChannelIds: List<String>,
    weatherData: WeatherData?,
    showAllAppsModal: Boolean,
    showEditDockModal: Boolean,
    showSelectShelfSourceModal: Boolean,
    showVokaChannelsModal: Boolean,
    showLauncherSettingsModal: Boolean,
    contextDockApp: AppItem?,
    onUpdateDockPackages: (List<String>) -> Unit,
    onUpdateSecondShelfPkg: (String) -> Unit,
    onUpdateVokaChannels: (List<String>) -> Unit,
    onUpdateWeather: (WeatherData?) -> Unit,
    onUpdateWallpaper: (String?) -> Unit,
    onCloseAllApps: () -> Unit,
    onCloseEditDock: () -> Unit,
    onCloseSelectShelf: () -> Unit,
    onCloseVokaChannels: () -> Unit,
    onCloseSettings: () -> Unit,
    onCloseContextMenu: () -> Unit
) {
    val context = LocalContext.current

    if (showAllAppsModal) {
        AllAppsDialog(
            apps = allApps,
            onDismiss = onCloseAllApps,
            onAppClick = { pkg ->
                onCloseAllApps()
                AppRepository.launchApp(context, pkg)
            }
        )
    }

    if (showEditDockModal) {
        EditFavoritesDialog(
            title = "Выберите приложения для нижней ленты",
            allApps = allApps,
            selectedPackages = dockPackages,
            onToggle = { pkg ->
                onUpdateDockPackages(AppRepository.toggleDockApp(context, pkg, dockPackages))
            },
            onDismiss = onCloseEditDock
        )
    }

    if (showSelectShelfSourceModal) {
        EditFavoritesDialog(
            title = "Выберите программу для полки избранного",
            allApps = allApps,
            selectedPackages = listOf(secondShelfPkg),
            onToggle = { pkg ->
                onUpdateSecondShelfPkg(pkg)
                TvContentRepository.setSecondShelfPackage(context, pkg)
                onCloseSelectShelf()
            },
            onDismiss = onCloseSelectShelf
        )
    }

    if (showVokaChannelsModal) {
        VokaChannelsDialog(
            selectedChannelIds = vokaFavChannelIds,
            onToggleChannel = { chId ->
                onUpdateVokaChannels(TvContentRepository.toggleVokaChannel(context, chId, vokaFavChannelIds))
            },
            onDismiss = onCloseVokaChannels
        )
    }

    if (showLauncherSettingsModal) {
        LauncherSettingsDialog(
            currentWeather = weatherData,
            onWeatherUpdated = onUpdateWeather,
            onWallpaperChanged = onUpdateWallpaper,
            onDismiss = onCloseSettings
        )
    }

    contextDockApp?.let { targetApp ->
        AppContextMenuDialog(
            app = targetApp,
            onMoveLeft = {
                onUpdateDockPackages(AppRepository.moveDockApp(context, targetApp.packageName, -1, dockPackages))
            },
            onMoveRight = {
                onUpdateDockPackages(AppRepository.moveDockApp(context, targetApp.packageName, 1, dockPackages))
            },
            onRemove = {
                onUpdateDockPackages(AppRepository.toggleDockApp(context, targetApp.packageName, dockPackages))
                onCloseContextMenu()
            },
            onAppInfo = {
                onCloseContextMenu()
                AppRepository.openAppSettings(context, targetApp.packageName)
            },
            onDismiss = onCloseContextMenu
        )
    }
}
// === [КОНЕЦ БЛОКА 3] ===

// === [БЛОК 4: ЛЕВАЯ ВЕРТИКАЛЬНАЯ ПОЛОСКА (ПОГОДА, МИКРОФОН, СЕТЬ, ДИСК И RAM)] ===
@Composable
fun LeftUtilityStrip(
    weather: WeatherData?,
    onVoiceSearchClick: () -> Unit,
    onWeatherClick: () -> Unit
) {
    val context = LocalContext.current
    var networkSpeedText by remember { mutableStateOf("0 КБ/с") }
    var freeRamPercent by remember { mutableIntStateOf(SystemUtils.getFreeRamPercent(context)) }
    var freeDiskText by remember { mutableStateOf(SystemUtils.getFreeDiskSpaceText()) }

    // Живой замер скорости сети, свободного места на диске и RAM каждые 2 секунды
    LaunchedEffect(Unit) {
        var lastBytes = SystemUtils.getTotalRxTxBytes()
        while (true) {
            delay(2000L)
            val currentBytes = SystemUtils.getTotalRxTxBytes()
            val delta = ((currentBytes - lastBytes) / 2L).coerceAtLeast(0L)
            lastBytes = currentBytes
            networkSpeedText = SystemUtils.formatNetworkSpeed(delta)
            freeRamPercent = SystemUtils.getFreeRamPercent(context)
            freeDiskText = SystemUtils.getFreeDiskSpaceText()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(86.dp)
            .background(Color(0xB3090D16))
            .border(width = 1.dp, color = Color(0x1FFFFFFF))
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // 1. ПОГОДА (Барановичи / выбранный город)
        TvAirMouseButton(
            onClick = onWeatherClick,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
        ) { isActive ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isActive) Color(0xFF0288D1) else Color(0x22FFFFFF))
                    .border(
                        width = if (isActive) 2.5.dp else 1.dp,
                        color = if (isActive) Color.White else Color(0x22FFFFFF),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Cloud,
                    contentDescription = "Погода",
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (weather != null) "${weather.tempC}°C" else "--°",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = weather?.city ?: "Барановичи",
                    fontSize = 10.sp,
                    color = Color(0xFFCBD5E1),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 2. МИКРОФОН (Голосовой поиск)
        TvAirMouseButton(
            onClick = onVoiceSearchClick,
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(50))
        ) { isActive ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isActive) Color(0xFFE53935) else Color(0xFF1E293B))
                    .border(
                        width = if (isActive) 3.dp else 1.5.dp,
                        color = if (isActive) Color.White else Color(0x44FFFFFF),
                        shape = RoundedCornerShape(50)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Голосовой поиск",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // 3. ИНДИКАТОР СКОРОСТИ СЕТИ
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x1AFFFFFF))
                .padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Speed,
                contentDescription = "Скорость сети",
                tint = Color(0xFF4ADE80),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = networkSpeedText,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Сеть",
                fontSize = 9.sp,
                color = Color(0xFF94A3B8)
            )
        }

        // 4. СВОБОДНОЕ МЕСТО НА ДИСКЕ
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x1AFFFFFF))
                .padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.Storage,
                contentDescription = "Свободно на диске",
                tint = Color(0xFF38BDF8),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = freeDiskText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Диск",
                fontSize = 9.sp,
                color = Color(0xFF94A3B8)
            )
        }

        // 5. ОЧИСТКА ПАМЯТИ (RAM)
        TvAirMouseButton(
            onClick = {
                val afterRam = SystemUtils.cleanRam(context)
                freeRamPercent = afterRam
                Toast.makeText(context, "Память очищена • Свободно $afterRam%", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
        ) { isActive ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isActive) Color(0xFF2E7D32) else Color(0x22FFFFFF))
                    .border(
                        width = if (isActive) 2.5.dp else 1.dp,
                        color = if (isActive) Color.White else Color(0x22FFFFFF),
                        shape = RoundedCornerShape(12.dp)
                    )
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.CleaningServices,
                    contentDescription = "Очистить RAM",
                    tint = Color(0xFFFACC15),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$freeRamPercent%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text(
                    text = "RAM",
                    fontSize = 9.sp,
                    color = Color(0xFFCBD5E1)
                )
            }
        }
    }
}
// === [КОНЕЦ БЛОКА 4] ===


// === [БЛОК 5: ВЕРХНЯЯ ПАНЕЛЬ В СТИЛЕ XIAOMI И 3 ПЛИТКИ YOUTUBE] ===
@Composable
fun TopStatusBar(
    onOpenLauncherSettings: () -> Unit,
    onOpenTvSettings: () -> Unit
) {
    val context = LocalContext.current
    val profileName = remember { SystemUtils.getProfileName(context) }
    var currentTime by remember { mutableStateOf("") }
    var currentDate by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFormat = SimpleDateFormat("EE, d MMM.", Locale("ru"))
        while (true) {
            val now = Date()
            currentTime = timeFormat.format(now)
            currentDate = dateFormat.format(now).replaceFirstChar { it.uppercase() }
            delay(1000L)
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(top = 6.dp)
        ) {
            Text(
                text = currentTime,
                fontSize = 32.sp,
                fontWeight = FontWeight.Light,
                color = Color.White
            )
            Text(
                text = currentDate,
                fontSize = 14.sp,
                color = Color(0xFF94A3B8),
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }

        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            XiaomiCircleActionButton(
                icon = Icons.Default.Notifications,
                label = "Уведомления",
                onClick = { SystemUtils.openNotifications(context) }
            )

            XiaomiCircleActionButton(
                icon = Icons.Default.Input,
                label = "Входы",
                onClick = { SystemUtils.openTvInputs(context) }
            )

            XiaomiCircleActionButton(
                icon = Icons.Default.Usb,
                label = "USB",
                onClick = { SystemUtils.openUsbStorage(context) }
            )

            XiaomiCircleActionButton(
                icon = Icons.Default.Settings,
                label = "Настройки",
                onClick = onOpenTvSettings
            )

            XiaomiCircleActionButton(
                icon = Icons.Default.Tune,
                label = "Меню",
                onClick = onOpenLauncherSettings
            )

            XiaomiProfileButton(
                profileName = profileName,
                onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_SYNC_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (_: Exception) {
                        onOpenTvSettings()
                    }
                }
            )
        }
    }
}

@Composable
fun XiaomiCircleActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    TvAirMouseButton(onClick = onClick) { isActive ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(74.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (isActive) Color.White else Color(0x1FFFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (isActive) Color(0xFF0F172A) else Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (isActive) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = label,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun XiaomiProfileButton(
    profileName: String,
    onClick: () -> Unit
) {
    val initial = profileName.firstOrNull()?.uppercase() ?: "X"
    TvAirMouseButton(onClick = onClick) { isActive ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(86.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (isActive) Color.White else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF7E57C2)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initial,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            if (isActive) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = profileName,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun YouTubeThreeTileShelf(
    items: List<ContentCardItem>,
    onItemClick: (ContentCardItem) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .background(Color(0xFFFF0000), shape = RoundedCornerShape(2.dp))
            )
            Text(
                text = "YouTube • Часто просматриваемые",
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items.take(3).forEach { card ->
                ContentPosterCard(
                    item = card,
                    accentColor = Color(0xFFFF0000),
                    modifier = Modifier
                        .weight(1f)
                        .height(114.dp),
                    onClick = { onItemClick(card) }
                )
            }
        }
    }
}
// === [КОНЕЦ БЛОКА 5] ===


// === [БЛОК 6: ПОЛКА КАНАЛОВ VOKA И КАРТОЧКА КОНТЕНТА] ===
@Composable
fun ContentShelfRow(
    title: String,
    accentColor: Color,
    items: List<ContentCardItem>,
    actionLabel: String? = null,
    secondaryActionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    onSecondaryActionClick: (() -> Unit)? = null,
    onItemClick: (ContentCardItem) -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(16.dp)
                        .background(accentColor, shape = RoundedCornerShape(2.dp))
                )
                Text(
                    text = title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (actionLabel != null && onActionClick != null) {
                    TvAirMouseButton(
                        onClick = onActionClick,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    ) { isActive ->
                        Text(
                            text = actionLabel,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            modifier = Modifier
                                .background(if (isActive) Color(0xFF0288D1) else Color(0x33FFFFFF))
                                .border(
                                    width = if (isActive) 2.5.dp else 0.dp,
                                    color = Color.White,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }
                if (secondaryActionLabel != null && onSecondaryActionClick != null) {
                    TvAirMouseButton(
                        onClick = onSecondaryActionClick,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    ) { isActive ->
                        Text(
                            text = secondaryActionLabel,
                            fontSize = 12.sp,
                            color = Color.White,
                            modifier = Modifier
                                .background(if (isActive) Color(0xFF0288D1) else Color(0x22FFFFFF))
                                .border(
                                    width = if (isActive) 2.5.dp else 0.dp,
                                    color = Color.White,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }

        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        coroutineScope.launch { listState.scrollBy(-delta) }
                    }
                ),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(items, key = { it.id }) { card ->
                ContentPosterCard(
                    item = card,
                    accentColor = accentColor,
                    modifier = Modifier
                        .width(184.dp)
                        .height(96.dp),
                    onClick = { onItemClick(card) }
                )
            }
        }
    }
}

@Composable
fun ContentPosterCard(
    item: ContentCardItem,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    TvAirMouseButton(
        onClick = onClick,
        modifier = modifier.clip(RoundedCornerShape(12.dp))
    ) { isActive ->
        val scale by animateFloatAsState(targetValue = if (isActive) 1.06f else 1.0f, label = "cardScale")
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(
                    if (isActive) {
                        Brush.linearGradient(colors = listOf(Color(0xFF1E3A5F), Color(0xFF13253E)))
                    } else {
                        Brush.linearGradient(colors = listOf(Color(0xFF182234), Color(0xFF0F1624)))
                    }
                )
                .border(
                    width = if (isActive) 3.5.dp else 1.dp,
                    color = if (isActive) Color(0xFF38BDF8) else Color(0x28FFFFFF),
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            if (!item.posterUri.isNullOrEmpty()) {
                Image(
                    painter = rememberAsyncImagePainter(item.posterUri),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xE6080B12))
                            )
                        )
                )
            } else {
                Icon(
                    imageVector = Icons.Default.LiveTv,
                    contentDescription = null,
                    tint = if (isActive) Color.White else accentColor.copy(alpha = 0.55f),
                    modifier = Modifier
                        .size(36.dp)
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
            ) {
                Text(
                    text = item.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.subtitle.isNotEmpty()) {
                    Text(
                        text = item.subtitle,
                        fontSize = 11.sp,
                        color = Color(0xFFCBD5E1),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
// === [КОНЕЦ БЛОКА 6] ===
// === [БЛОК 7: НИЖНИЙ ДОК В СТИЛЕ LG WEBOS (НАКЛОННЫЕ ЛЕНТЫ И СТРЕЛКИ)] ===
@Composable
fun WebOsBottomDock(
    dockApps: List<AppItem>,
    onAppClick: (String) -> Unit,
    onAppLongClick: (AppItem) -> Unit,
    onAddMoreClick: () -> Unit,
    onAllAppsClick: () -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }

    val webOsPalette = remember {
        listOf(
            Color(0xFFE53935),
            Color(0xFF1E88E5),
            Color(0xFF00ACC1),
            Color(0xFF43A047),
            Color(0xFF8E24AA),
            Color(0xFFFB8C00),
            Color(0xFFD81B60),
            Color(0xFF3949AB)
        )
    }

    LaunchedEffect(Unit) {
        firstFocus.requestFocus()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(185.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        WebOsArrowButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = "Влево",
            onClick = {
                coroutineScope.launch {
                    val target = (listState.firstVisibleItemIndex - 2).coerceAtLeast(0)
                    listState.animateScrollToItem(target)
                }
            }
        )

        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .offset(x = (-10).dp)
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        coroutineScope.launch {
                            listState.scrollBy(-delta)
                        }
                    }
                ),
            horizontalArrangement = Arrangement.spacedBy((-14).dp),
            verticalAlignment = Alignment.Bottom
        ) {
            itemsIndexed(dockApps, key = { _, app -> app.packageName }) { index, app ->
                val cardColor = webOsPalette[index % webOsPalette.size]
                WebOsRibbonTile(
                    title = app.name,
                    accentColor = cardColor,
                    modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                    onClick = { onAppClick(app.packageName) },
                    onLongClick = { onAppLongClick(app) }
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(app.icon),
                        contentDescription = app.name,
                        modifier = Modifier.size(52.dp)
                    )
                }
            }
        }

        WebOsArrowButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Вправо",
            modifier = Modifier.offset(x = (-12).dp),
            onClick = {
                coroutineScope.launch {
                    val target = (listState.firstVisibleItemIndex + 2).coerceAtMost(
                        (dockApps.size - 1).coerceAtLeast(0)
                    )
                    listState.animateScrollToItem(target)
                }
            }
        )

        WebOsRibbonTile(
            title = "Добавить",
            accentColor = Color(0xFF263238),
            widthDp = 100,
            modifier = Modifier.offset(x = (-16).dp),
            onClick = onAddMoreClick
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Добавить",
                tint = Color.White,
                modifier = Modifier.size(36.dp)
            )
        }

        WebOsRibbonTile(
            title = "Все приложения",
            accentColor = Color(0xFF0277BD),
            widthDp = 114,
            modifier = Modifier.offset(x = (-30).dp),
            onClick = onAllAppsClick
        ) {
            Icon(
                imageVector = Icons.Default.Apps,
                contentDescription = "Все приложения",
                tint = Color.White,
                modifier = Modifier.size(38.dp)
            )
        }
    }
}
// === [КОНЕЦ БЛОКА 7] ===
// === [БЛОК 8: ГЕОМЕТРИЯ WEBOS И ЯРКАЯ ПОДСВЕТКА КНОПОК] ===
class WebOsSlantShape(private val slantPx: Float = 22f) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path().apply {
            moveTo(slantPx, 0f)
            lineTo(size.width, 0f)
            lineTo(size.width - slantPx, size.height)
            lineTo(0f, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvAirMouseButton(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable (isActive: Boolean) -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isHovered by interactionSource.collectIsHoveredAsState()
    val isActive = isFocused || isHovered

    Box(
        modifier = modifier
            .focusable(interactionSource = interactionSource)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        content(isActive)
    }
}

@Composable
fun WebOsRibbonTile(
    title: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    widthDp: Int = 118,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    iconContent: @Composable () -> Unit
) {
    val slantShape = remember { WebOsSlantShape(slantPx = 22f) }

    TvAirMouseButton(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .width(widthDp.dp)
            .height(166.dp)
            .zIndex(1f)
    ) { isActive ->
        val scale by animateFloatAsState(targetValue = if (isActive) 1.10f else 1.0f, label = "scale")
        val offsetY by animateFloatAsState(targetValue = if (isActive) -14f else 0f, label = "offset")

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (isActive) 20f else 1f)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = offsetY
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(slantShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accentColor,
                            accentColor.copy(alpha = 0.88f)
                        )
                    )
                )
                .border(
                    width = if (isActive) 4.dp else 1.dp,
                    color = if (isActive) Color.White else Color(0x55000000),
                    shape = slantShape
                )
        ) {
            // Яркий световой блик при фокусе пульта или курсора аэромыши
            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x33FFFFFF))
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.height(8.dp))

                Box(
                    modifier = Modifier.size(52.dp),
                    contentAlignment = Alignment.Center
                ) {
                    iconContent()
                }

                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                    color = Color.White,
                    maxLines = 2,
                    lineHeight = 15.sp,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 2.dp)
                )
            }
        }
    }
}

@Composable
fun WebOsArrowButton(
    icon: ImageVector,
    contentDescription: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val slantShape = remember { WebOsSlantShape(slantPx = 22f) }

    TvAirMouseButton(
        onClick = onClick,
        modifier = modifier
            .width(50.dp)
            .height(166.dp)
            .zIndex(2f)
    ) { isActive ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(slantShape)
                .background(if (isActive) Color(0xFF0288D1) else Color(0xCC161B26))
                .border(
                    width = if (isActive) 3.5.dp else 1.dp,
                    color = if (isActive) Color.White else Color(0x44FFFFFF),
                    shape = slantShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
// === [КОНЕЦ БЛОКА 8] ===

// === [БЛОК 9: ОКНА «ВСЕ ПРИЛОЖЕНИЯ» И «ВЫБОР ПРОГРАММ»] ===
@Composable
fun GridAppCard(
    title: String,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit
) {
    TvAirMouseButton(
        onClick = onClick,
        modifier = Modifier
            .size(116.dp)
            .clip(RoundedCornerShape(14.dp))
    ) { isActive ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    when {
                        isSelected && isActive -> Color(0xFF0288D1)
                        isSelected -> Color(0xFF01579B)
                        isActive -> Color(0xFF283549)
                        else -> Color(0xFF161D2B)
                    }
                )
                .border(
                    width = if (isActive) 3.5.dp else 1.dp,
                    color = if (isActive) Color.White else Color(0x22FFFFFF),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                    iconContent()
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = title,
                    fontSize = 12.sp,
                    color = Color.White,
                    maxLines = 2,
                    lineHeight = 14.sp,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun AllAppsDialog(
    apps: List<AppItem>,
    onDismiss: () -> Unit,
    onAppClick: (String) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090D16))
                .padding(horizontal = 40.dp, vertical = 28.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Все приложения (${apps.size})",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    TvAirMouseButton(
                        onClick = onDismiss,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    ) { isActive ->
                        Text(
                            text = "✕ Закрыть",
                            fontSize = 16.sp,
                            color = Color.White,
                            modifier = Modifier
                                .background(if (isActive) Color(0xFFE53935) else Color(0x33FFFFFF))
                                .border(if (isActive) 2.5.dp else 0.dp, Color.White, RoundedCornerShape(10.dp))
                                .padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 118.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        GridAppCard(
                            title = app.name,
                            onClick = { onAppClick(app.packageName) }
                        ) {
                            Image(
                                painter = rememberAsyncImagePainter(app.icon),
                                contentDescription = app.name,
                                modifier = Modifier.size(50.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditFavoritesDialog(
    title: String,
    allApps: List<AppItem>,
    selectedPackages: List<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090D16))
                .padding(horizontal = 40.dp, vertical = 28.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = title,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    TvAirMouseButton(
                        onClick = onDismiss,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    ) { isActive ->
                        Text(
                            text = "✓ Готово",
                            fontSize = 16.sp,
                            color = Color.White,
                            modifier = Modifier
                                .background(if (isActive) Color(0xFF43A047) else Color(0xFF2E7D32))
                                .border(if (isActive) 2.5.dp else 0.dp, Color.White, RoundedCornerShape(10.dp))
                                .padding(horizontal = 24.dp, vertical = 10.dp)
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 118.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(allApps, key = { it.packageName }) { app ->
                        val isSelected = selectedPackages.contains(app.packageName)
                        GridAppCard(
                            title = app.name,
                            isSelected = isSelected,
                            onClick = { onToggle(app.packageName) }
                        ) {
                            Image(
                                painter = rememberAsyncImagePainter(app.icon),
                                contentDescription = app.name,
                                modifier = Modifier.size(50.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
// === [КОНЕЦ БЛОКА 9] ===
// === [БЛОК 10: ВЫБОР КАНАЛОВ VOKA И КОНТЕКСТНОЕ МЕНЮ] ===
@Composable
fun VokaChannelsDialog(
    selectedChannelIds: List<String>,
    onToggleChannel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090D16))
                .padding(horizontal = 40.dp, vertical = 28.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "VOKA • Выберите избранные каналы",
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    TvAirMouseButton(
                        onClick = onDismiss,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    ) { isActive ->
                        Text(
                            text = "✓ Готово",
                            fontSize = 16.sp,
                            color = Color.White,
                            modifier = Modifier
                                .background(if (isActive) Color(0xFF43A047) else Color(0xFF2E7D32))
                                .border(if (isActive) 2.5.dp else 0.dp, Color.White, RoundedCornerShape(10.dp))
                                .padding(horizontal = 24.dp, vertical = 10.dp)
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 180.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(TvContentRepository.ALL_VOKA_CHANNELS, key = { it.id }) { channel ->
                        val isFav = selectedChannelIds.contains(channel.id)
                        TvAirMouseButton(
                            onClick = { onToggleChannel(channel.id) },
                            modifier = Modifier
                                .height(74.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) { isActive ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(if (isFav) Color(0xFF0277BD) else Color(0xFF161D2B))
                                    .border(
                                        width = if (isActive) 3.dp else 1.dp,
                                        color = if (isActive) Color.White else Color(0x33FFFFFF),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text(
                                        text = channel.name,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                    Text(
                                        text = channel.category,
                                        fontSize = 11.sp,
                                        color = Color(0xFFCBD5E1)
                                    )
                                }
                                Icon(
                                    imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = null,
                                    tint = if (isFav) Color(0xFFFACC15) else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AppContextMenuDialog(
    app: AppItem,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRemove: () -> Unit,
    onAppInfo: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .width(340.dp)
                .background(Color(0xFF141B29), shape = RoundedCornerShape(16.dp))
                .border(1.dp, Color(0x44FFFFFF), shape = RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = app.name,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(bottom = 6.dp)
            )
            ContextMenuOption(text = "◀  Сдвинуть влево", onClick = onMoveLeft)
            ContextMenuOption(text = "Сдвинуть вправо  ▶", onClick = onMoveRight)
            ContextMenuOption(text = "✕  Убрать из списка", isDanger = true, onClick = onRemove)
            ContextMenuOption(text = "ℹ  О приложении / Удалить APK", onClick = onAppInfo)
            ContextMenuOption(text = "Закрыть меню", onClick = onDismiss)
        }
    }
}

@Composable
fun ContextMenuOption(
    text: String,
    isDanger: Boolean = false,
    onClick: () -> Unit
) {
    TvAirMouseButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
    ) { isActive ->
        Text(
            text = text,
            fontSize = 15.sp,
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    when {
                        isDanger && isActive -> Color(0xFFD32F2F)
                        isActive -> Color(0xFF0288D1)
                        else -> Color(0xFF1F293B)
                    }
                )
                .border(if (isActive) 2.5.dp else 0.dp, Color.White, RoundedCornerShape(10.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}
// === [КОНЕЦ БЛОКА 10] ===


// === [БЛОК 11: ДВУХПАНЕЛЬНОЕ МЕНЮ НАСТРОЕК ПРОГРАММЫ] ===
@Composable
fun LauncherSettingsDialog(
    currentWeather: WeatherData?,
    onWeatherUpdated: (WeatherData?) -> Unit,
    onWallpaperChanged: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF090D16))
                .padding(horizontal = 44.dp, vertical = 28.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Верхний заголовок и кнопка закрытия
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Настройки YVS TV Launcher",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    TvAirMouseButton(
                        onClick = onDismiss,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    ) { isActive ->
                        Text(
                            text = "✕ Закрыть",
                            fontSize = 16.sp,
                            color = Color.White,
                            modifier = Modifier
                                .background(if (isActive) Color(0xFFE53935) else Color(0x33FFFFFF))
                                .border(if (isActive) 2.5.dp else 0.dp, Color.White, RoundedCornerShape(10.dp))
                                .padding(horizontal = 22.dp, vertical = 10.dp)
                        )
                    }
                }

                // Двухпанельный контент: слева меню разделов, справа активная панель
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    // ЛЕВАЯ КОЛОНКА ВКЛАДОК
                    Column(
                        modifier = Modifier
                            .width(250.dp)
                            .fillMaxHeight()
                            .background(Color(0xFF111827), shape = RoundedCornerShape(16.dp))
                            .border(1.dp, Color(0x22FFFFFF), shape = RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SettingsTabButton(
                            icon = Icons.Default.Home,
                            title = "Система и Запуск",
                            isSelected = selectedTab == 0,
                            onClick = { selectedTab = 0 }
                        )
                        SettingsTabButton(
                            icon = Icons.Default.Cloud,
                            title = "Погода и Город",
                            isSelected = selectedTab == 1,
                            onClick = { selectedTab = 1 }
                        )
                        SettingsTabButton(
                            icon = Icons.Default.Wallpaper,
                            title = "Обои и Фон",
                            isSelected = selectedTab == 2,
                            onClick = { selectedTab = 2 }
                        )
                    }

                    // ПРАВАЯ ПАНЕЛЬ НАСТРОЕК
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(Color(0xFF141B29), shape = RoundedCornerShape(16.dp))
                            .border(1.dp, Color(0x28FFFFFF), shape = RoundedCornerShape(16.dp))
                            .padding(24.dp)
                    ) {
                        when (selectedTab) {
                            0 -> SystemAndUpdateTabContent()
                            1 -> WeatherCityTabContent(
                                currentWeather = currentWeather,
                                onWeatherUpdated = onWeatherUpdated
                            )
                            2 -> WallpaperTabContent(onWallpaperChanged = onWallpaperChanged)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsTabButton(
    icon: ImageVector,
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    TvAirMouseButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
    ) { isActive ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    when {
                        isActive -> Color(0xFF0288D1)
                        isSelected -> Color(0xFF1E3A5F)
                        else -> Color.Transparent
                    }
                )
                .border(
                    width = if (isActive) 2.5.dp else 0.dp,
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = if (isSelected || isActive) FontWeight.Bold else FontWeight.Medium,
                color = Color.White
            )
        }
    }
}
// === [КОНЕЦ БЛОКА 11] ===


// === [БЛОК 12: ВКЛАДКИ «СИСТЕМА И ЗАПУСК» И «ОБОИ И ФОН»] ===
@Composable
fun SystemAndUpdateTabContent() {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var githubUser by remember { mutableStateOf(SystemUtils.getGithubUser(context)) }
    var updateStatus by remember { mutableStateOf("Репозиторий: wipperbar/YVS-tv-launcher") }
    var isUpdating by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "Система и запуск при старте ТВ",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            TvAirMouseButton(
                onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (_: Exception) {
                        val selector = Intent(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_HOME) }
                        context.startActivity(Intent.createChooser(selector, "Выберите главный экран").apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
                },
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) { isActive ->
                Text(
                    text = "1. Назначить по умолчанию",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .background(if (isActive) Color(0xFF0288D1) else Color(0xFF1E3A5F))
                        .border(if (isActive) 2.5.dp else 1.dp, Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }

            TvAirMouseButton(
                onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    } catch (_: Exception) {
                        context.startActivity(Intent(Settings.ACTION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        })
                    }
                },
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) { isActive ->
                Text(
                    text = "2. Служба «Домик» (Спец. возможности)",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .background(if (isActive) Color(0xFF0288D1) else Color(0xFF1E3A5F))
                        .border(if (isActive) 2.5.dp else 1.dp, Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x22FFFFFF))
        )

        Text(
            text = "Обновление программы с GitHub",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = githubUser,
                onValueChange = { githubUser = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF38BDF8),
                    unfocusedBorderColor = Color(0x55FFFFFF)
                ),
                modifier = Modifier.width(220.dp)
            )

            TvAirMouseButton(
                onClick = {
                    if (!isUpdating && githubUser.isNotBlank()) {
                        SystemUtils.saveGithubUser(context, githubUser)
                        isUpdating = true
                        updateStatus = "Поиск свежего релиза..."
                        coroutineScope.launch {
                            val release = SystemUtils.checkGitHubUpdate(githubUser)
                            if (release != null) {
                                updateStatus = "Скачивание ${release.tagName}..."
                                val ok = SystemUtils.downloadAndInstallApk(context, release.apkUrl)
                                updateStatus = if (ok) "Запуск установки ${release.tagName}" else "Ошибка загрузки APK"
                            } else {
                                updateStatus = "Релизы не найдены"
                            }
                            isUpdating = false
                        }
                    }
                },
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) { isActive ->
                Text(
                    text = if (isUpdating) "Загрузка..." else "Проверить и обновить",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .background(if (isActive) Color(0xFF43A047) else Color(0xFF2E7D32))
                        .border(if (isActive) 2.5.dp else 1.dp, Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }
        }

        Text(
            text = updateStatus,
            fontSize = 14.sp,
            color = Color(0xFF94A3B8)
        )
    }
}

@Composable
fun WallpaperTabContent(
    onWallpaperChanged: (String?) -> Unit
) {
    val context = LocalContext.current
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val savedPath = SystemUtils.saveWallpaperFromUri(context, uri)
            if (savedPath != null) {
                onWallpaperChanged(savedPath)
                Toast.makeText(context, "Фоновая картинка обновлена", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Text(
            text = "Фоновая картинка рабочего стола",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Выберите любую картинку с внутренней памяти телевизора или USB-флешки.",
            fontSize = 15.sp,
            color = Color(0xFF94A3B8)
        )

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            TvAirMouseButton(
                onClick = {
                    try {
                        imagePicker.launch("image/*")
                    } catch (_: Exception) {
                        Toast.makeText(context, "Файловый менеджер не найден", Toast.LENGTH_SHORT).show()
                    }
                },
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) { isActive ->
                Text(
                    text = "Выбрать картинку",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .background(if (isActive) Color(0xFF0288D1) else Color(0xFF1E3A5F))
                        .border(if (isActive) 2.5.dp else 1.dp, Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                )
            }

            TvAirMouseButton(
                onClick = {
                    SystemUtils.clearWallpaper(context)
                    onWallpaperChanged(null)
                    Toast.makeText(context, "Установлен стандартный фон", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) { isActive ->
                Text(
                    text = "Сбросить на темный фон",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .background(if (isActive) Color(0xFFD32F2F) else Color(0x33FFFFFF))
                        .border(if (isActive) 2.5.dp else 1.dp, Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 24.dp, vertical = 14.dp)
                )
            }
        }
    }
}
// === [КОНЕЦ БЛОКА 12] ===





// === [БЛОК 13: ВКЛАДКА «ПОГОДА И ГОРОД» С БЫСТРЫМ ВЫБОРОМ] ===
@Composable
fun WeatherCityTabContent(
    currentWeather: WeatherData?,
    onWeatherUpdated: (WeatherData?) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val quickCities = remember {
        listOf(
            Triple("Барановичи", 53.1327, 26.0139),
            Triple("Брест", 52.0975, 23.6877),
            Triple("Минск", 53.9006, 27.5590),
            Triple("Гродно", 53.6694, 23.8131),
            Triple("Гомель", 52.4345, 30.9754),
            Triple("Витебск", 55.1904, 30.2049),
            Triple("Могилев", 53.8945, 30.3307)
        )
    }

    var cityInput by remember { mutableStateOf(currentWeather?.city ?: "Барановичи") }
    var statusText by remember {
        mutableStateOf(
            if (currentWeather != null) "${currentWeather.city}: ${currentWeather.tempC}°C"
            else "Выбран город: Барановичи"
        )
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = "Быстрый выбор города",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )

        // Кнопки быстрого выбора городов без набора текста
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(quickCities) { (name, lat, lon) ->
                val isCurrent = (currentWeather?.city ?: "Барановичи").equals(name, ignoreCase = true)
                TvAirMouseButton(
                    onClick = {
                        cityInput = name
                        statusText = "Обновление погоды для $name..."
                        SystemUtils.saveCity(context, name, lat, lon)
                        coroutineScope.launch {
                            val updated = SystemUtils.fetchWeather(context)
                            if (updated != null) {
                                onWeatherUpdated(updated)
                                statusText = "${updated.city}: ${updated.tempC}°C"
                            }
                        }
                    },
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                ) { isActive ->
                    Text(
                        text = name,
                        fontSize = 14.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        color = Color.White,
                        modifier = Modifier
                            .background(
                                when {
                                    isActive -> Color(0xFF0288D1)
                                    isCurrent -> Color(0xFF01579B)
                                    else -> Color(0xFF1F293B)
                                }
                            )
                            .border(if (isActive) 2.5.dp else 1.dp, Color.White, RoundedCornerShape(10.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(Color(0x22FFFFFF))
        )

        Text(
            text = "Или введите любой другой город",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            OutlinedTextField(
                value = cityInput,
                onValueChange = { cityInput = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF38BDF8),
                    unfocusedBorderColor = Color(0x55FFFFFF)
                ),
                modifier = Modifier.width(260.dp)
            )

            TvAirMouseButton(
                onClick = {
                    if (cityInput.isNotBlank()) {
                        statusText = "Поиск города..."
                        coroutineScope.launch {
                            val res = SystemUtils.searchCityAndSave(context, cityInput)
                            if (res != null) {
                                onWeatherUpdated(res)
                                statusText = "Установлен: ${res.city} (${res.tempC}°C)"
                            } else {
                                statusText = "Город не найден"
                            }
                        }
                    }
                },
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) { isActive ->
                Text(
                    text = "Найти и сохранить",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier
                        .background(if (isActive) Color(0xFF0288D1) else Color(0xFF1E3A5F))
                        .border(if (isActive) 2.5.dp else 1.dp, Color.White, RoundedCornerShape(12.dp))
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                )
            }
        }

        Text(
            text = statusText,
            fontSize = 15.sp,
            color = Color(0xFF38BDF8)
        )
    }
}
// === [КОНЕЦ БЛОКА 13] ===


