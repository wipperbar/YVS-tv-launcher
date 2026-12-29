// === [БЛОК 1: ИМПОРТЫ И ТОЧКА ВХОДА] ===
package com.yvs.tvlauncher

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.rememberAsyncImagePainter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            YvsLauncherApp()
        }
    }
}
// === [КОНЕЦ БЛОКА 1] ===


// === [БЛОК 2: ГЛАВНЫЙ ЭКРАН И УПРАВЛЕНИЕ ОКНАМИ] ===
@Composable
fun YvsLauncherApp() {
    val context = LocalContext.current
    val allApps = remember { AppRepository.getInstalledApps(context) }
    var favoritePackages by remember {
        mutableStateOf(AppRepository.getFavoritePackages(context, allApps))
    }

    var showAllAppsModal by remember { mutableStateOf(false) }
    var showEditFavoritesModal by remember { mutableStateOf(false) }
    var contextMenuApp by remember { mutableStateOf<AppItem?>(null) }

    // Сохраняем строгий порядок избранного, заданный пользователем
    val favoriteApps = remember(allApps, favoritePackages) {
        val appMap = allApps.associateBy { it.packageName }
        favoritePackages.mapNotNull { appMap[it] }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF090D16),
            Color(0xFF131B2E),
            Color(0xFF0A0E17)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 28.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Верхняя панель (Часы, дата, настройки)
            Box(modifier = Modifier.padding(horizontal = 44.dp)) {
                TopStatusBar(
                    onOpenSettings = { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                )
            }

            // Центральное приветствие / логотип
            Box(modifier = Modifier.padding(horizontal = 44.dp)) {
                GreetingSection()
            }

            // Нижний док в стиле LG webOS с зафиксированными кнопками "+" и "Все приложения" справа
            WebOsBottomDock(
                favoriteApps = favoriteApps,
                onAppClick = { pkg -> AppRepository.launchApp(context, pkg) },
                onAppLongClick = { app -> contextMenuApp = app },
                onAddMoreClick = { showEditFavoritesModal = true },
                onAllAppsClick = { showAllAppsModal = true }
            )
        }

        // Окно "Все приложения"
        if (showAllAppsModal) {
            AllAppsDialog(
                apps = allApps,
                onDismiss = { showAllAppsModal = false },
                onAppClick = { pkg ->
                    showAllAppsModal = false
                    AppRepository.launchApp(context, pkg)
                }
            )
        }

        // Окно настройки избранного (+)
        if (showEditFavoritesModal) {
            EditFavoritesDialog(
                allApps = allApps,
                favoritePackages = favoritePackages,
                onToggle = { pkg ->
                    favoritePackages = AppRepository.toggleFavorite(context, pkg, favoritePackages)
                },
                onDismiss = { showEditFavoritesModal = false }
            )
        }

        // Контекстное меню плитки (перемещение влево/вправо, удаление)
        contextMenuApp?.let { targetApp ->
            AppContextMenuDialog(
                app = targetApp,
                onMoveLeft = {
                    favoritePackages = AppRepository.moveFavorite(context, targetApp.packageName, -1, favoritePackages)
                },
                onMoveRight = {
                    favoritePackages = AppRepository.moveFavorite(context, targetApp.packageName, 1, favoritePackages)
                },
                onRemove = {
                    favoritePackages = AppRepository.toggleFavorite(context, targetApp.packageName, favoritePackages)
                    contextMenuApp = null
                },
                onAppInfo = {
                    contextMenuApp = null
                    AppRepository.openAppSettings(context, targetApp.packageName)
                },
                onDismiss = { contextMenuApp = null }
            )
        }
    }
}
// === [КОНЕЦ БЛОКА 2] ===


// === [БЛОК 3: ВЕРХНЯЯ ПАНЕЛЬ И ПРИВЕТСТВИЕ] ===
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TopStatusBar(onOpenSettings: () -> Unit) {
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
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = currentTime,
                fontSize = 36.sp,
                fontWeight = FontWeight.Light,
                color = Color.White
            )
            Text(
                text = currentDate,
                fontSize = 14.sp,
                color = Color(0xFF94A3B8)
            )
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Wifi,
                contentDescription = "Wi-Fi",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            TvAirMouseButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(50))
            ) { isActive ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(if (isActive) Color(0x4438BDF8) else Color(0x22FFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Настройки",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun GreetingSection() {
    val greeting = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Доброе утро!"
            in 12..17 -> "Добрый день!"
            in 18..22 -> "Добрый вечер!"
            else -> "Доброй ночи!"
        }
    }

    Column {
        Text(
            text = greeting,
            fontSize = 40.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Удерживайте ОК на плитке, чтобы переместить или убрать её",
            fontSize = 15.sp,
            color = Color(0xFF94A3B8)
        )
    }
}
// === [КОНЕЦ БЛОКА 3] ===


// === [БЛОК 4: НИЖНИЙ ДОК В СТИЛЕ LG WEBOS] ===
@Composable
fun WebOsBottomDock(
    favoriteApps: List<AppItem>,
    onAppClick: (String) -> Unit,
    onAppLongClick: (AppItem) -> Unit,
    onAddMoreClick: () -> Unit,
    onAllAppsClick: () -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }

    // Палитра ярких карточек в стиле LG webOS
    val webOsPalette = remember {
        listOf(
            Color(0xFFE53935), // Красный
            Color(0xFF1E88E5), // Синий
            Color(0xFF00ACC1), // Бирюзовый
            Color(0xFF43A047), // Зеленый
            Color(0xFF8E24AA), // Фиолетовый
            Color(0xFFFB8C00), // Оранжевый
            Color(0xFFD81B60), // Малиновый
            Color(0xFF3949AB)  // Индиго
        )
    }

    LaunchedEffect(Unit) {
        firstFocus.requestFocus()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(210.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        // Левая кнопка-стрелка прокрутки "<"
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

        // Прокручиваемый ряд избранных приложений
        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            itemsIndexed(favoriteApps, key = { _, app -> app.packageName }) { index, app ->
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
                        modifier = Modifier.size(56.dp)
                    )
                }
            }
        }

        // Правая кнопка-стрелка прокрутки ">"
        WebOsArrowButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Вправо",
            onClick = {
                coroutineScope.launch {
                    val target = (listState.firstVisibleItemIndex + 2).coerceAtMost(
                        (favoriteApps.size - 1).coerceAtLeast(0)
                    )
                    listState.animateScrollToItem(target)
                }
            }
        )

        Spacer(modifier = Modifier.width(12.dp))

        // ЗАФИКСИРОВАННАЯ СПРАВА КНОПКА "+" (Добавить/убрать)
        WebOsRibbonTile(
            title = "Добавить",
            accentColor = Color(0xFF263238),
            widthDp = 96,
            onClick = onAddMoreClick
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Добавить",
                tint = Color.White,
                modifier = Modifier.size(40.dp)
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        // ЗАФИКСИРОВАННАЯ САМОЙ ПОСЛЕДНЕЙ СПРАВА КНОПКА "Все приложения"
        WebOsRibbonTile(
            title = "Все приложения",
            accentColor = Color(0xFF0277BD),
            widthDp = 114,
            onClick = onAllAppsClick
        ) {
            Icon(
                imageVector = Icons.Default.Apps,
                contentDescription = "Все приложения",
                tint = Color.White,
                modifier = Modifier.size(42.dp)
            )
        }
    }
}
// === [КОНЕЦ БЛОКА 4] ===

// === [БЛОК 5: КОМПОНЕНТЫ ПЛИТОК WEBOS И ПОДДЕРЖКА АЭРОМЫШИ] ===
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
    widthDp: Int = 116,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    iconContent: @Composable () -> Unit
) {
    TvAirMouseButton(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier
            .width(widthDp.dp)
            .height(185.dp)
    ) { isActive ->
        val scale by animateFloatAsState(targetValue = if (isActive) 1.08f else 1.0f, label = "scale")
        val offsetY by animateFloatAsState(targetValue = if (isActive) -12f else 0f, label = "offset")

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationY = offsetY
                    transformOrigin = TransformOrigin(0.5f, 1f)
                }
                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            accentColor,
                            accentColor.copy(alpha = 0.85f)
                        )
                    )
                )
                .border(
                    width = if (isActive) 3.dp else 0.dp,
                    color = if (isActive) Color.White else Color.Transparent,
                    shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                )
                .padding(10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                // Иконка приложения
                Box(
                    modifier = Modifier.size(60.dp),
                    contentAlignment = Alignment.Center
                ) {
                    iconContent()
                }

                // Название в нижней части ленты (как на LG webOS)
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    maxLines = 2,
                    lineHeight = 15.sp,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
        }
    }
}

@Composable
fun WebOsArrowButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    TvAirMouseButton(
        onClick = onClick,
        modifier = Modifier
            .width(38.dp)
            .height(185.dp)
            .clip(RoundedCornerShape(10.dp))
    ) { isActive ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isActive) Color(0xEE2C3545) else Color(0xAA161B26))
                .border(
                    width = if (isActive) 2.dp else 1.dp,
                    color = if (isActive) Color.White else Color(0x33FFFFFF),
                    shape = RoundedCornerShape(10.dp)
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
// === [КОНЕЦ БЛОКА 5] ===


// === [БЛОК 6: МОДАЛЬНЫЕ ОКНА И КОНТЕКСТНОЕ МЕНЮ ПЛИТКИ] ===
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
            .size(112.dp)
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
                    width = if (isActive) 2.5.dp else 1.dp,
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
                Box(modifier = Modifier.size(48.dp), contentAlignment = Alignment.Center) {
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
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF50B0F19), shape = RoundedCornerShape(20.dp))
                .padding(28.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Все установленные приложения",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    TvAirMouseButton(
                        onClick = onDismiss,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    ) { isActive ->
                        Text(
                            text = "Закрыть",
                            color = Color.White,
                            modifier = Modifier
                                .background(if (isActive) Color(0xFFE53935) else Color(0x33FFFFFF))
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 114.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        GridAppCard(
                            title = app.name,
                            onClick = { onAppClick(app.packageName) }
                        ) {
                            Image(
                                painter = rememberAsyncImagePainter(app.icon),
                                contentDescription = app.name,
                                modifier = Modifier.size(48.dp)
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
    allApps: List<AppItem>,
    favoritePackages: List<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF50B0F19), shape = RoundedCornerShape(20.dp))
                .padding(28.dp)
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Выберите приложения для главного экрана",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    TvAirMouseButton(
                        onClick = onDismiss,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp))
                    ) { isActive ->
                        Text(
                            text = "Готово",
                            color = Color.White,
                            modifier = Modifier
                                .background(if (isActive) Color(0xFF43A047) else Color(0xFF2E7D32))
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }
                }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 114.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(allApps, key = { it.packageName }) { app ->
                        val isFav = favoritePackages.contains(app.packageName)
                        GridAppCard(
                            title = app.name,
                            isSelected = isFav,
                            onClick = { onToggle(app.packageName) }
                        ) {
                            Image(
                                painter = rememberAsyncImagePainter(app.icon),
                                contentDescription = app.name,
                                modifier = Modifier.size(48.dp)
                            )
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
            ContextMenuOption(text = "✕  Удалить из избранного", isDanger = true, onClick = onRemove)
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
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}
// === [КОНЕЦ БЛОКА 6] ===


// === [БЛОК 7: КВАДРАТНАЯ ПЛИТКА ПРИЛОЖЕНИЯ] ===
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun DockTile(
    title: String,
    modifier: Modifier = Modifier,
    isPrimary: Boolean = false,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.size(104.dp),
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(16.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isPrimary) Color(0xFF1D4ED8) else Color(0xCC161B26),
            focusedContainerColor = if (isPrimary) Color(0xFF2563EB) else Color(0xFF232B3B)
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(2.5.dp, Color(0xFF60A5FA)),
                shape = RoundedCornerShape(16.dp)
            )
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.07f)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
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
// === [КОНЕЦ БЛОКА 7] ===

// === [БЛОК 8: МОДАЛЬНЫЕ ОКНА (ВСЕ ПРИЛОЖЕНИЯ И ИЗБРАННОЕ)] ===
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun AllAppsDialog(
    apps: List<AppItem>,
    onDismiss: () -> Unit,
    onAppClick: (String) -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF20D111A), shape = RoundedCornerShape(20.dp))
                .padding(32.dp)
        ) {
            Column {
                Text(
                    text = "Все установленные приложения",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 20.dp)
                )
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(apps, key = { it.packageName }) { app ->
                        DockTile(
                            title = app.name,
                            onClick = { onAppClick(app.packageName) }
                        ) {
                            Image(
                                painter = rememberAsyncImagePainter(app.icon),
                                contentDescription = app.name,
                                modifier = Modifier.size(46.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun EditFavoritesDialog(
    allApps: List<AppItem>,
    favoritePackages: List<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF20D111A), shape = RoundedCornerShape(20.dp))
                .padding(32.dp)
        ) {
            Column {
                Text(
                    text = "Выберите приложения для главного экрана",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 110.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(allApps, key = { it.packageName }) { app ->
                        val isFav = favoritePackages.contains(app.packageName)
                        DockTile(
                            title = app.name,
                            isPrimary = isFav,
                            onClick = { onToggle(app.packageName) }
                        ) {
                            Image(
                                painter = rememberAsyncImagePainter(app.icon),
                                contentDescription = app.name,
                                modifier = Modifier.size(46.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
// === [КОНЕЦ БЛОКА 8] ===

