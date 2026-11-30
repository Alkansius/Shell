package com.a1kansius.myapplication

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import com.a1kansius.myapplication.ui.theme.ShellTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: LauncherViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        viewModel = ViewModelProvider(this)[LauncherViewModel::class.java]

        setContent {
            ShellTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Black,
                ) {
                    LauncherScreen(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun LauncherScreen(viewModel: LauncherViewModel) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val apps by viewModel.apps.collectAsState()
    val hiddenApps by viewModel.hiddenApps.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val wallpaperBitmap by viewModel.wallpaperBitmap.collectAsState()
    val wallpaperBlur by viewModel.wallpaperBlur.collectAsState()
    val wallpaperDim by viewModel.wallpaperDim.collectAsState()

    val gridState = rememberLazyGridState()
    val focusRequester = remember { FocusRequester() }

    var appBeingEdited by remember { mutableStateOf<AppItem?>(null) }
    var showHiddenAppsDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }

    // Search state & gesture
    var isSearchActive by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var pullDownOffset by remember { mutableFloatStateOf(0f) }

    val displayedApps = remember(searchQuery, apps) {
        if (searchQuery.isBlank()) {
            apps
        } else {
            apps.filter {
                it.displayLabel.contains(searchQuery, ignoreCase = true) ||
                    it.packageName.contains(searchQuery, ignoreCase = true)
            }
        }
    }

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri: Uri? ->
        uri?.let { viewModel.setWallpaperFromUri(it) }
    }

    // Pull down scroll connection for triggering search
    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y > 0 && !isSearchActive && gridState.firstVisibleItemIndex == 0) {
                    pullDownOffset += available.y
                    if (pullDownOffset > 60f) {
                        isSearchActive = true
                        pullDownOffset = 0f
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y < 0) {
                    pullDownOffset = 0f
                }
                return Offset.Zero
            }
        }
    }

    // Auto-focus search text field when search opens
    LaunchedEffect(isSearchActive) {
        if (isSearchActive) {
            focusRequester.requestFocus()
        }
    }

    // Back handling: close search first, then scroll to top if needed
    BackHandler(enabled = isSearchActive) {
        isSearchActive = false
        searchQuery = ""
        focusManager.clearFocus()
    }

    val canScrollBack by remember {
        derivedStateOf {
            !isSearchActive && (gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0)
        }
    }

    BackHandler(enabled = canScrollBack) {
        coroutineScope.launch {
            gridState.animateScrollToItem(0)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .nestedScroll(nestedScrollConnection)
            .pointerInput(isSearchActive) {
                if (!isSearchActive) {
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount > 20f && gridState.firstVisibleItemIndex == 0) {
                            isSearchActive = true
                        }
                    }
                }
            },
    ) {
        // Custom Wallpaper with Blur & Dim
        if (wallpaperBitmap != null) {
            Image(
                bitmap = wallpaperBitmap!!,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (wallpaperBlur > 0.5f) {
                            Modifier.blur(wallpaperBlur.dp)
                        } else {
                            Modifier
                        }
                    ),
                contentScale = ContentScale.Crop,
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = wallpaperDim)),
            )
        }

        val insets = WindowInsets.systemBars.asPaddingValues()

        if (isLoading && apps.isEmpty()) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = Color(0xFF00A2E8),
            )
        } else {
            val topGridPadding = if (isSearchActive) {
                insets.calculateTopPadding() + 68.dp
            } else {
                insets.calculateTopPadding() + 16.dp
            }

            if (isSearchActive && displayedApps.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = topGridPadding + 40.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Text(
                        text = "Нічого не знайдено за запитом \"$searchQuery\"",
                        color = Color(0xFF888888),
                        fontSize = 14.sp,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = topGridPadding,
                        bottom = insets.calculateBottomPadding() + 24.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    items(
                        items = displayedApps,
                        key = { "${it.packageName}/${it.componentName.className}" },
                    ) { app ->
                        N9AppGridItem(
                            app = app,
                            onClick = {
                                if (isSearchActive) {
                                    focusManager.clearFocus()
                                }
                                launchApp(context, app)
                            },
                            onLongClick = { appBeingEdited = app },
                        )
                    }
                }
            }
        }

        // Nokia N9 Swipe-Down Search Bar
        AnimatedVisibility(
            visible = isSearchActive,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(
                    top = insets.calculateTopPadding() + 8.dp,
                    start = 16.dp,
                    end = 16.dp,
                )
                .fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(Color(0xFF13282F))
                    .border(1.5.dp, Color(0xFF275460), CircleShape)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "🔍",
                    fontSize = 14.sp,
                    modifier = Modifier.padding(end = 8.dp),
                )

                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                    ),
                    cursorBrush = SolidColor(Color(0xFF00A2E8)),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester),
                    decorationBox = { innerTextField ->
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Пошук додатків...",
                                color = Color(0xFF888888),
                                fontSize = 15.sp,
                            )
                        }
                        innerTextField()
                    },
                )

                Spacer(modifier = Modifier.width(6.dp))

                N9PillButton(
                    text = "✕",
                    onClick = {
                        isSearchActive = false
                        searchQuery = ""
                        focusManager.clearFocus()
                    },
                    containerColor = Color(0xFF1E1E1E),
                    contentColor = Color(0xFFAAAAAA),
                    borderColor = Color(0xFF333333),
                    height = 30.dp,
                    modifier = Modifier.width(36.dp),
                )
            }
        }

        // Edit App Dialog on Long Press
        appBeingEdited?.let { app ->
            EditAppDialog(
                app = app,
                hasHiddenApps = hiddenApps.isNotEmpty(),
                hiddenAppsCount = hiddenApps.size,
                onDismiss = { appBeingEdited = null },
                onSaveName = { newName ->
                    viewModel.renameApp(app.packageName, newName)
                    appBeingEdited = null
                },
                onResetName = {
                    viewModel.resetAppLabel(app.packageName)
                    appBeingEdited = null
                },
                onHideApp = {
                    viewModel.setAppHidden(app.packageName, true)
                    appBeingEdited = null
                },
                onOpenAppInfo = {
                    appBeingEdited = null
                    openAppInfo(context, app.packageName)
                },
                onUninstall = {
                    appBeingEdited = null
                    uninstallApp(context, app.packageName)
                },
                onOpenWallpaper = {
                    appBeingEdited = null
                    showWallpaperDialog = true
                },
                onOpenHiddenApps = {
                    appBeingEdited = null
                    showHiddenAppsDialog = true
                },
            )
        }

        // Hidden Apps Management Dialog
        if (showHiddenAppsDialog) {
            HiddenAppsDialog(
                hiddenApps = hiddenApps,
                onDismiss = { showHiddenAppsDialog = false },
                onUnhideApp = { packageName ->
                    viewModel.setAppHidden(packageName, false)
                },
            )
        }

        // Wallpaper Settings Dialog
        if (showWallpaperDialog) {
            WallpaperSettingsDialog(
                hasCustomWallpaper = wallpaperBitmap != null,
                wallpaperBlur = wallpaperBlur,
                wallpaperDim = wallpaperDim,
                onDismiss = { showWallpaperDialog = false },
                onPickWallpaper = {
                    wallpaperPicker.launch("image/*")
                },
                onResetWallpaper = {
                    viewModel.removeCustomWallpaper()
                },
                onBlurChange = { viewModel.setWallpaperBlur(it) },
                onDimChange = { viewModel.setWallpaperDim(it) },
            )
        }
    }
}

/**
 * App grid item in authentic Nokia N9 / MeeGo Harmattan style:
 * Circular dark-teal badge with a cyan-teal border, containing the icon,
 * and a crisp white label below.
 */
@Composable
fun N9AppGridItem(
    app: AppItem,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "item_press_scale",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color(0xFF13282F))
                .border(1.5.dp, Color(0xFF275460), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = app.icon,
                contentDescription = app.displayLabel,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp)),
                contentScale = ContentScale.Fit,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = app.displayLabel,
            color = Color(0xFFEDEDED),
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
        )
    }
}

/**
 * Dialog for editing app properties (rename, hide, app info, uninstall, wallpaper settings)
 */
@Composable
fun EditAppDialog(
    app: AppItem,
    hasHiddenApps: Boolean,
    hiddenAppsCount: Int,
    onDismiss: () -> Unit,
    onSaveName: (String) -> Unit,
    onResetName: () -> Unit,
    onHideApp: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onOpenWallpaper: () -> Unit,
    onOpenHiddenApps: () -> Unit,
) {
    var editedName by remember(app) { mutableStateOf(app.displayLabel) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        titleContentColor = Color.White,
        textContentColor = Color(0xFFCCCCCC),
        shape = RoundedCornerShape(20.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF13282F))
                    .border(1.5.dp, Color(0xFF275460), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = app.icon,
                    contentDescription = app.displayLabel,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(9.dp)),
                )
            }
        },
        title = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Редагування програми",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                if (app.isCustomized) {
                    Text(
                        text = "Оригінал: ${app.originalLabel}",
                        fontSize = 11.sp,
                        color = Color(0xFF888888),
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    label = { Text("Назва програми", color = Color(0xFFAAAAAA)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF00A2E8),
                        unfocusedBorderColor = Color(0xFF444444),
                        cursorColor = Color(0xFF00A2E8),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    N9PillButton(
                        text = "Зберегти",
                        onClick = { onSaveName(editedName) },
                        containerColor = Color(0xFF00A2E8),
                        contentColor = Color.White,
                        borderColor = Color(0xFF00A2E8),
                        modifier = Modifier.weight(1f),
                    )

                    if (app.isCustomized) {
                        N9PillButton(
                            text = "Скинути",
                            onClick = onResetName,
                            containerColor = Color(0xFF242729),
                            contentColor = Color(0xFFAAAAAA),
                            borderColor = Color(0xFF444444),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFF2C2C2C))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    N9PillButton(
                        text = "Шпалери та блюр",
                        onClick = onOpenWallpaper,
                        containerColor = Color(0xFF13282F),
                        contentColor = Color(0xFF00A2E8),
                        borderColor = Color(0xFF275460),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (hasHiddenApps) {
                        N9PillButton(
                            text = "Приховані програми ($hiddenAppsCount)",
                            onClick = onOpenHiddenApps,
                            containerColor = Color(0xFF22272A),
                            contentColor = Color(0xFFECECEC),
                            borderColor = Color(0xFF354045),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    N9PillButton(
                        text = "Про програму",
                        onClick = onOpenAppInfo,
                        containerColor = Color(0xFF22272A),
                        contentColor = Color(0xFFECECEC),
                        borderColor = Color(0xFF354045),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    N9PillButton(
                        text = "Приховати з лаунчера",
                        onClick = onHideApp,
                        containerColor = Color(0xFF2B2418),
                        contentColor = Color(0xFFFFB74D),
                        borderColor = Color(0xFF554425),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    N9PillButton(
                        text = "Видалити програму",
                        onClick = onUninstall,
                        containerColor = Color(0xFF2D1919),
                        contentColor = Color(0xFFFF6666),
                        borderColor = Color(0xFF592727),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            N9PillButton(
                text = "Закрити",
                onClick = onDismiss,
                containerColor = Color(0xFF1E1E1E),
                contentColor = Color(0xFF888888),
                borderColor = Color(0xFF333333),
                height = 38.dp,
                modifier = Modifier.width(110.dp),
            )
        },
    )
}

/**
 * Dialog to adjust Wallpaper (pick, reset, blur, dim)
 */
@Composable
fun WallpaperSettingsDialog(
    hasCustomWallpaper: Boolean,
    wallpaperBlur: Float,
    wallpaperDim: Float,
    onDismiss: () -> Unit,
    onPickWallpaper: () -> Unit,
    onResetWallpaper: () -> Unit,
    onBlurChange: (Float) -> Unit,
    onDimChange: (Float) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        titleContentColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Налаштування шпалер",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                N9PillButton(
                    text = "Вибрати фото з галереї",
                    onClick = onPickWallpaper,
                    containerColor = Color(0xFF00A2E8),
                    contentColor = Color.White,
                    borderColor = Color(0xFF00A2E8),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (hasCustomWallpaper) {
                    N9PillButton(
                        text = "Скинути до чорного N9",
                        onClick = onResetWallpaper,
                        containerColor = Color(0xFF2D1919),
                        contentColor = Color(0xFFFF6666),
                        borderColor = Color(0xFF592727),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    HorizontalDivider(color = Color(0xFF2C2C2C))

                    // Blur slider
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Розмиття (Блюр)", color = Color.White, fontSize = 13.sp)
                            Text(
                                "${wallpaperBlur.toInt()} dp",
                                color = Color(0xFF00A2E8),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = wallpaperBlur,
                            onValueChange = onBlurChange,
                            valueRange = 0f..30f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF00A2E8),
                                activeTrackColor = Color(0xFF00A2E8),
                                inactiveTrackColor = Color(0xFF333333),
                            ),
                        )
                    }

                    // Dim slider
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text("Затемнення", color = Color.White, fontSize = 13.sp)
                            Text(
                                "${(wallpaperDim * 100).toInt()}%",
                                color = Color(0xFF00A2E8),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Slider(
                            value = wallpaperDim,
                            onValueChange = onDimChange,
                            valueRange = 0f..0.85f,
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFF00A2E8),
                                activeTrackColor = Color(0xFF00A2E8),
                                inactiveTrackColor = Color(0xFF333333),
                            ),
                        )
                    }
                } else {
                    Text(
                        text = "Зараз активний класичний чорний фон Nokia N9. Виберіть фото, щоб увімкнути налаштування блюру та затемнення.",
                        fontSize = 12.sp,
                        color = Color(0xFF888888),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            N9PillButton(
                text = "Закрити",
                onClick = onDismiss,
                containerColor = Color(0xFF1E1E1E),
                contentColor = Color(0xFF888888),
                borderColor = Color(0xFF333333),
                height = 38.dp,
                modifier = Modifier.width(110.dp),
            )
        },
    )
}

/**
 * Dialog to view and restore hidden apps
 */
@Composable
fun HiddenAppsDialog(
    hiddenApps: List<AppItem>,
    onDismiss: () -> Unit,
    onUnhideApp: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        titleContentColor = Color.White,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = "Приховані програми",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            if (hiddenApps.isEmpty()) {
                Text("Немає прихованих програм", color = Color(0xFF888888))
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(hiddenApps, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF242424))
                                .padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                bitmap = app.icon,
                                contentDescription = app.displayLabel,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = app.displayLabel,
                                color = Color.White,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            N9PillButton(
                                text = "Показати",
                                onClick = { onUnhideApp(app.packageName) },
                                containerColor = Color(0xFF13282F),
                                contentColor = Color(0xFF00A2E8),
                                borderColor = Color(0xFF275460),
                                height = 34.dp,
                                modifier = Modifier.width(92.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            N9PillButton(
                text = "Закрити",
                onClick = onDismiss,
                containerColor = Color(0xFF1E1E1E),
                contentColor = Color(0xFF888888),
                borderColor = Color(0xFF333333),
                height = 38.dp,
                modifier = Modifier.width(110.dp),
            )
        },
    )
}

/**
 * Reusable pill-shaped button adhering to Nokia N9 aesthetics.
 */
@Composable
fun N9PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = Color(0xFF22272A),
    contentColor: Color = Color.White,
    borderColor: Color = Color(0xFF333E43),
    height: androidx.compose.ui.unit.Dp = 42.dp,
) {
    Button(
        onClick = onClick,
        modifier = modifier
            .height(height),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
        border = BorderStroke(1.dp, borderColor),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
    ) {
        Text(
            text = text,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

fun launchApp(context: Context, app: AppItem) {
    try {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(app.packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(launchIntent)
            return
        }
    } catch (e: Exception) {
        Log.e("Launcher", "Error launching via getLaunchIntentForPackage", e)
    }

    try {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            component = app.componentName
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
        }
        context.startActivity(intent)
        return
    } catch (e: Exception) {
        Log.e("Launcher", "Error launching via component Intent", e)
    }

    try {
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        launcherApps?.startMainActivity(app.componentName, Process.myUserHandle(), null, null)
    } catch (e: Exception) {
        Log.e("Launcher", "Error launching via LauncherApps", e)
    }
}

fun openAppInfo(context: Context, packageName: String) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", packageName, null)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}

fun uninstallApp(context: Context, packageName: String) {
    try {
        val intent = Intent(Intent.ACTION_DELETE).apply {
            data = "package:$packageName".toUri()
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    } catch (_: Exception) {
    }
}
