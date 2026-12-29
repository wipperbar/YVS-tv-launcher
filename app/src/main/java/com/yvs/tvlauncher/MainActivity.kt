// === [БЛОК 1: ИМПОРТЫ И ТОЧКА ВХОДА] ===
package com.yvs.tvlauncher

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.tv.material3.*
import coil.compose.rememberAsyncImagePainter
import kotlinx.coroutines.delay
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
// === [БЛОК 2: ГЛАВНЫЙ КОНТЕЙНЕР И ФОН] ===
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun YvsLauncherApp() {
    val context = LocalContext.current
    val allApps = remember { AppRepository.getInstalledApps(context) }
    var favoritePackages by remember {
        mutableStateOf(AppRepository.getFavoritePackages(context, allApps))
    }

    var selectedTab by remember { mutableIntStateOf(1) }
    var showAllAppsModal by remember { mutableStateOf(false) }
    var showEditFavoritesModal by remember { mutableStateOf(false) }

    val favoriteApps = remember(allApps, favoritePackages) {
        allApps.filter { favoritePackages.contains(it.packageName) }
    }

    val backgroundBrush = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF1A233A),
            Color(0xFF3E2F4C),
            Color(0xFF5D3A46),
            Color(0xFF141824),
            Color(0xFF0A0D14)
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundBrush)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationSidebar(
                selectedTab = selectedTab,
                onTabSelected = { tabIndex ->
                    selectedTab = tabIndex
                    when (tabIndex) {
                        0 -> showAllAppsModal = true
                        3 -> context.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 40.dp, vertical = 28.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                TopStatusBar(
                    onOpenSettings = { context.startActivity(Intent(Settings.ACTION_SETTINGS)) }
                )

                GreetingSection()

                BottomAppsDock(
                    favoriteApps = favoriteApps,
                    onAllAppsClick = { showAllAppsModal = true },
                    onAppClick = { pkg -> AppRepository.launchApp(context, pkg) },
                    onAddMoreClick = { showEditFavoritesModal = true }
                )
            }
        }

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
    }
}
// === [КОНЕЦ БЛОКА 2] ===
// === [БЛОК 3: ЛЕВАЯ БОКОВАЯ ПАНЕЛЬ] ===
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun NavigationSidebar(
    selectedTab: Int,
    onTabSelected: (Int) -> Unit
) {
    val navIcons = listOf(
        Icons.Default.Search,
        Icons.Default.Home,
        Icons.Default.Tv,
        Icons.Default.Settings
    )

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(74.dp)
            .background(Color(0x990B0E17)),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(32.dp))

        Box(
            modifier = Modifier
                .size(38.dp)
                .background(Color(0xFF28354D), shape = RoundedCornerShape(50)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = "Профиль",
                tint = Color(0xFF90CAF9),
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(modifier = Modifier.height(48.dp))

        navIcons.forEachIndexed { index, icon ->
            val isSelected = selectedTab == index
            Surface(
                onClick = { onTabSelected(index) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (isSelected) Color(0x333B82F6) else Color.Transparent,
                    focusedContainerColor = Color(0x553B82F6)
                ),
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(0.dp))
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .fillMaxHeight()
                                .background(Color(0xFF38BDF8))
                                .align(Alignment.CenterStart)
                        )
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (isSelected) Color.White else Color(0xFF94A3B8),
                        modifier = Modifier
                            .size(24.dp)
                            .align(Alignment.Center)
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}
// === [КОНЕЦ БЛОКА 3] ===
// === [БЛОК 4: ВЕРХНЯЯ ПАНЕЛЬ ЧАСОВ И СТАТУСА] ===
@OptIn(ExperimentalTvMaterial3Api::class)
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
        verticalAlignment = Alignment.Top
    ) {
        Column {
            Text(
                text = currentTime,
                fontSize = 38.sp,
                fontWeight = FontWeight.Light,
                color = Color.White
            )
            Text(
                text = currentDate,
                fontSize = 14.sp,
                color = Color(0xFFCBD5E1)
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
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color(0x55FFFFFF))
            )
            Icon(
                imageVector = Icons.Default.Tv,
                contentDescription = "Входы",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(18.dp)
                    .background(Color(0x55FFFFFF))
            )
            Surface(
                onClick = onOpenSettings,
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent,
                    focusedContainerColor = Color(0x33FFFFFF)
                ),
                shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(50)),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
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
// === [КОНЕЦ БЛОКА 4] ===
// === [БЛОК 5: ЦЕНТРАЛЬНОЕ ПРИВЕТСТВИЕ] ===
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

    Column(modifier = Modifier.padding(bottom = 16.dp)) {
        Text(
            text = greeting,
            fontSize = 42.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Выберите приложение или откройте\nлюбимый контент",
            fontSize = 18.sp,
            color = Color(0xFFE2E8F0),
            lineHeight = 24.sp
        )
    }
}
// === [КОНЕЦ БЛОКА 5] ===

// === [БЛОК 6: НИЖНИЙ РЯД ПРИЛОЖЕНИЙ (ДОК)] ===
@Composable
fun BottomAppsDock(
    favoriteApps: List<AppItem>,
    onAllAppsClick: () -> Unit,
    onAppClick: (String) -> Unit,
    onAddMoreClick: () -> Unit
) {
    val firstItemFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        firstItemFocus.requestFocus()
    }

    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        item {
            DockTile(
                title = "Все приложения",
                isPrimary = true,
                modifier = Modifier.focusRequester(firstItemFocus),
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

        items(favoriteApps, key = { it.packageName }) { app ->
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

        item {
            DockTile(
                title = "Ещё",
                onClick = onAddMoreClick
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "Ещё",
                    tint = Color.White,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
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

