// === [БЛОК 1: ИМПОРТЫ И ТОЧКА ВХОДА] ===
package com.yvs.tvlauncher

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
// === [БЛОК 2: ГЛАВНЫЙ ЭКРАН И УПРАВЛЕНИЕ ОКНАМИ] ===
enum class ListTarget { TOP_FAVORITES, BOTTOM_DOCK }

data class ContextTarget(val app: AppItem, val target: ListTarget)

@Composable
fun YvsLauncherApp() {
    val context = LocalContext.current
    val allApps = remember { AppRepository.getInstalledApps(context) }

    var dockPackages by remember {
        mutableStateOf(AppRepository.getDockPackages(context, allApps))
    }
    var topFavoritePackages by remember {
        mutableStateOf(AppRepository.getTopFavoritePackages(context, allApps))
    }

    var showAllAppsModal by remember { mutableStateOf(false) }
    var editTargetModal by remember { mutableStateOf<ListTarget?>(null) }
    var contextTarget by remember { mutableStateOf<ContextTarget?>(null) }

    DisposableEffect(Unit) {
        MainActivity.onHomePressedCallback = {
            contextTarget = null
            editTargetModal = null
            showAllAppsModal = false
        }
        onDispose {
            MainActivity.onHomePressedCallback = null
        }
    }

    BackHandler(enabled = true) {
        when {
            contextTarget != null -> contextTarget = null
            editTargetModal != null -> editTargetModal = null
            showAllAppsModal -> showAllAppsModal = false
        }
    }

    val appMap = remember(allApps) { allApps.associateBy { it.packageName } }
    val dockApps = remember(appMap, dockPackages) { dockPackages.mapNotNull { appMap[it] } }
    val topFavoriteApps = remember(appMap, topFavoritePackages) { topFavoritePackages.mapNotNull { appMap[it] } }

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
                .padding(top = 24.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Верхняя панель статуса
            Box(modifier = Modifier.padding(horizontal = 40.dp)) {
                TopStatusBar(
                    onOpenSettings = { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                )
            }

            // 2. Отдельный блок "Избранное" над нижней лентой меню
            TopFavoritesSection(
                favoriteApps = topFavoriteApps,
                onAppClick = { pkg -> AppRepository.launchApp(context, pkg) },
                onAppLongClick = { app -> contextTarget = ContextTarget(app, ListTarget.TOP_FAVORITES) },
                onAddClick = { editTargetModal = ListTarget.TOP_FAVORITES }
            )

            // 3. Нижняя наклонная лента в стиле LG webOS без отступов + зафиксированные "+" и "Все приложения"
            WebOsBottomDock(
                dockApps = dockApps,
                onAppClick = { pkg -> AppRepository.launchApp(context, pkg) },
                onAppLongClick = { app -> contextTarget = ContextTarget(app, ListTarget.BOTTOM_DOCK) },
                onAddMoreClick = { editTargetModal = ListTarget.BOTTOM_DOCK },
                onAllAppsClick = { showAllAppsModal = true }
            )
        }

        // Полноэкранное окно "Все приложения"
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

        // Полноэкранное окно выбора приложений для верхнего "Избранного" или нижней ленты
        editTargetModal?.let { target ->
            val currentSelection = if (target == ListTarget.TOP_FAVORITES) topFavoritePackages else dockPackages
            val titleText = if (target == ListTarget.TOP_FAVORITES) {
                "Выберите приложения для блока «Избранное»"
            } else {
                "Выберите приложения для нижней ленты"
            }
            EditFavoritesDialog(
                title = titleText,
                allApps = allApps,
                selectedPackages = currentSelection,
                onToggle = { pkg ->
                    if (target == ListTarget.TOP_FAVORITES) {
                        topFavoritePackages = AppRepository.toggleTopFavorite(context, pkg, topFavoritePackages)
                    } else {
                        dockPackages = AppRepository.toggleDockApp(context, pkg, dockPackages)
                    }
                },
                onDismiss = { editTargetModal = null }
            )
        }

        // Контекстное меню перемещения/удаления плитки
        contextTarget?.let { item ->
            AppContextMenuDialog(
                app = item.app,
                onMoveLeft = {
                    if (item.target == ListTarget.TOP_FAVORITES) {
                        topFavoritePackages = AppRepository.moveTopFavorite(context, item.app.packageName, -1, topFavoritePackages)
                    } else {
                        dockPackages = AppRepository.moveDockApp(context, item.app.packageName, -1, dockPackages)
                    }
                },
                onMoveRight = {
                    if (item.target == ListTarget.TOP_FAVORITES) {
                        topFavoritePackages = AppRepository.moveTopFavorite(context, item.app.packageName, 1, topFavoritePackages)
                    } else {
                        dockPackages = AppRepository.moveDockApp(context, item.app.packageName, 1, dockPackages)
                    }
                },
                onRemove = {
                    if (item.target == ListTarget.TOP_FAVORITES) {
                        topFavoritePackages = AppRepository.toggleTopFavorite(context, item.app.packageName, topFavoritePackages)
                    } else {
                        dockPackages = AppRepository.toggleDockApp(context, item.app.packageName, dockPackages)
                    }
                    contextTarget = null
                },
                onAppInfo = {
                    contextTarget = null
                    AppRepository.openAppSettings(context, item.app.packageName)
                },
                onDismiss = { contextTarget = null }
            )
        }
    }
}
// === [КОНЕЦ БЛОКА 2] ===
// === [БЛОК 3: ВЕРХНЯЯ ПАНЕЛЬ И ОТДЕЛЬНЫЙ БЛОК «ИЗБРАННОЕ»] ===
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
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = currentTime,
                fontSize = 36.sp,
                fontWeight = FontWeight.Light,
                color = Color.White
            )
            Text(
                text = currentDate,
                fontSize = 15.sp,
                color = Color(0xFF94A3B8),
                modifier = Modifier.padding(bottom = 6.dp)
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
fun TopFavoritesSection(
    favoriteApps: List<AppItem>,
    onAppClick: (String) -> Unit,
    onAppLongClick: (AppItem) -> Unit,
    onAddClick: () -> Unit
) {
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 40.dp)
    ) {
        Text(
            text = "Избранное",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFE2E8F0),
            modifier = Modifier.padding(bottom = 12.dp)
        )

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
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(favoriteApps, key = { "top_${it.packageName}" }) { app ->
                TopFavoriteCard(
                    title = app.name,
                    onClick = { onAppClick(app.packageName) },
                    onLongClick = { onAppLongClick(app) }
                ) {
                    Image(
                        painter = rememberAsyncImagePainter(app.icon),
                        contentDescription = app.name,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }

            item {
                TopFavoriteCard(
                    title = "Добавить",
                    onClick = onAddClick
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Добавить в избранное",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TopFavoriteCard(
    title: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    iconContent: @Composable () -> Unit
) {
    TvAirMouseButton(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = Modifier
            .width(156.dp)
            .height(76.dp)
            .clip(RoundedCornerShape(14.dp))
    ) { isActive ->
        val scale by animateFloatAsState(targetValue = if (isActive) 1.06f else 1.0f, label = "favScale")
        Row(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .background(if (isActive) Color(0xFF28354D) else Color(0xCC161E2E))
                .border(
                    width = if (isActive) 2.5.dp else 1.dp,
                    color = if (isActive) Color(0xFF38BDF8) else Color(0x22FFFFFF),
                    shape = RoundedCornerShape(14.dp)
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                iconContent()
            }
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
// === [КОНЕЦ БЛОКА 3] ===
// === [БЛОК 4: НИЖНИЙ ДОК В СТИЛЕ LG WEBOS (НАКЛОННЫЕ ЛЕНТЫ ВПЛОТНУЮ)] ===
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
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        // Левая кнопка-стрелка "<"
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

        // Наклонная лента избранного без отступов (вплотную, как в webOS)
        LazyRow(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        coroutineScope.launch {
                            listState.scrollBy(-delta)
                        }
                    }
                ),
            // Отрицательный отступ компенсирует наклон параллелограмма, чтобы плитки стояли без зазоров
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
                        modifier = Modifier.size(54.dp)
                    )
                }
            }
        }

        // Правая кнопка-стрелка ">"
        WebOsArrowButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "Вправо",
            onClick = {
                coroutineScope.launch {
                    val target = (listState.firstVisibleItemIndex + 2).coerceAtMost(
                        (dockApps.size - 1).coerceAtLeast(0)
                    )
                    listState.animateScrollToItem(target)
                }
            }
        )

        Spacer(modifier = Modifier.width(6.dp))

        // ЗАФИКСИРОВАННАЯ СПРАВА КНОПКА "+" (Добавить/убрать)
        WebOsRibbonTile(
            title = "Добавить",
            accentColor = Color(0xFF263238),
            widthDp = 104,
            onClick = onAddMoreClick
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Добавить",
                tint = Color.White,
                modifier = Modifier.size(38.dp)
            )
        }

        // ЗАФИКСИРОВАННАЯ САМОЙ ПОСЛЕДНЕЙ СПРАВА КНОПКА "Все приложения" (вплотную к "+")
        WebOsRibbonTile(
            title = "Все приложения",
            accentColor = Color(0xFF0277BD),
            widthDp = 118,
            modifier = Modifier.offset(x = (-14).dp),
            onClick = onAllAppsClick
        ) {
            Icon(
                imageVector = Icons.Default.Apps,
                contentDescription = "Все приложения",
                tint = Color.White,
                modifier = Modifier.size(40.dp)
            )
        }
    }
}
// === [КОНЕЦ БЛОКА 4] ===
// === [БЛОК 5: ГЕОМЕТРИЯ НАКЛОНА WEBOS И КОМПОНЕНТЫ АЭРОМЫШИ] ===
class WebOsSlantShape(private val slantPx: Float = 24f) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path().apply {
            // Верхняя грань сдвинута вправо, нижняя влево — фирменный наклон LG webOS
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
    widthDp: Int = 122,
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
            .height(185.dp)
            .zIndex(1f)
    ) { isActive ->
        val scale by animateFloatAsState(targetValue = if (isActive) 1.08f else 1.0f, label = "scale")
        val offsetY by animateFloatAsState(targetValue = if (isActive) -14f else 0f, label = "offset")

        Box(
            modifier = Modifier
                .fillMaxSize()
                .zIndex(if (isActive) 10f else 1f)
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
                    width = if (isActive) 3.dp else 1.dp,
                    color = if (isActive) Color.White else Color(0x33000000),
                    shape = slantShape
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Spacer(modifier = Modifier.height(14.dp))

                Box(
                    modifier = Modifier.size(56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    iconContent()
                }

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
            .width(36.dp)
            .height(185.dp)
            .clip(RoundedCornerShape(8.dp))
    ) { isActive ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isActive) Color(0xEE2C3545) else Color(0xAA161B26))
                .border(
                    width = if (isActive) 2.dp else 1.dp,
                    color = if (isActive) Color.White else Color(0x33FFFFFF),
                    shape = RoundedCornerShape(8.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
// === [КОНЕЦ БЛОКА 5] ===
// === [БЛОК 6: ПОЛНОЭКРАННЫЕ МОДАЛЬНЫЕ ОКНА И КОНТЕКСТНОЕ МЕНЮ] ===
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
                .padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}
// === [КОНЕЦ БЛОКА 6] ===
