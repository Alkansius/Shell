package com.a1kansius.myapplication

import android.app.Application
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.core.graphics.createBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = AppPreferences(application)

    private val _apps = MutableStateFlow<List<AppItem>>(emptyList())
    val apps: StateFlow<List<AppItem>> = _apps.asStateFlow()

    private val _hiddenApps = MutableStateFlow<List<AppItem>>(emptyList())
    val hiddenApps: StateFlow<List<AppItem>> = _hiddenApps.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Wallpaper state
    private val _wallpaperBitmap = MutableStateFlow<ImageBitmap?>(null)
    val wallpaperBitmap: StateFlow<ImageBitmap?> = _wallpaperBitmap.asStateFlow()

    private val _wallpaperBlur = MutableStateFlow(prefs.getWallpaperBlur())
    val wallpaperBlur: StateFlow<Float> = _wallpaperBlur.asStateFlow()

    private val _wallpaperDim = MutableStateFlow(prefs.getWallpaperDim())
    val wallpaperDim: StateFlow<Float> = _wallpaperDim.asStateFlow()

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            loadApps()
        }
    }

    init {
        loadApps()
        loadWallpaper()
        registerPackageReceiver()
    }

    fun loadApps() {
        viewModelScope.launch {
            _isLoading.value = true
            val (visible, hidden) = withContext(Dispatchers.Default) {
                queryAllApps()
            }
            _apps.value = visible
            _hiddenApps.value = hidden
            _isLoading.value = false
        }
    }

    private fun loadWallpaper() {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                loadWallpaperFromStorage()
            }
            _wallpaperBitmap.value = bitmap
        }
    }

    fun setWallpaperFromUri(uri: Uri) {
        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                saveWallpaperFromUri(uri)
            }
            if (bitmap != null) {
                prefs.setHasCustomWallpaper(true)
                _wallpaperBitmap.value = bitmap
            }
        }
    }

    fun removeCustomWallpaper() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val file = File(getApplication<Application>().filesDir, "custom_wallpaper.jpg")
                if (file.exists()) {
                    file.delete()
                }
            }
            prefs.setHasCustomWallpaper(false)
            _wallpaperBitmap.value = null
        }
    }

    fun setWallpaperBlur(blur: Float) {
        _wallpaperBlur.value = blur
        prefs.setWallpaperBlur(blur)
    }

    fun setWallpaperDim(dim: Float) {
        _wallpaperDim.value = dim
        prefs.setWallpaperDim(dim)
    }

    private fun loadWallpaperFromStorage(): ImageBitmap? {
        if (!prefs.hasCustomWallpaper()) return null
        val file = File(getApplication<Application>().filesDir, "custom_wallpaper.jpg")
        if (!file.exists()) return null
        return try {
            val bmp = BitmapFactory.decodeFile(file.absolutePath)
            bmp?.asImageBitmap()
        } catch (_: Exception) {
            null
        }
    }

    private fun saveWallpaperFromUri(uri: Uri): ImageBitmap? {
        val context = getApplication<Application>()
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)

                val maxDim = 1920
                var sampleSize = 1
                if (bounds.outHeight > maxDim || bounds.outWidth > maxDim) {
                    val halfHeight = bounds.outHeight / 2
                    val halfWidth = bounds.outWidth / 2
                    while ((halfHeight / sampleSize) >= maxDim && (halfWidth / sampleSize) >= maxDim) {
                        sampleSize *= 2
                    }
                }

                val decodeOptions = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                if (bmp != null) {
                    val file = File(context.filesDir, "custom_wallpaper.jpg")
                    FileOutputStream(file).use { out ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    }
                    bmp.asImageBitmap()
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    fun renameApp(packageName: String, newLabel: String) {
        prefs.setCustomLabel(packageName, newLabel)
        loadApps()
    }

    fun resetAppLabel(packageName: String) {
        prefs.setCustomLabel(packageName, null)
        loadApps()
    }

    fun setAppHidden(packageName: String, isHidden: Boolean) {
        prefs.setAppHidden(packageName, isHidden)
        loadApps()
    }

    private fun queryAllApps(): Pair<List<AppItem>, List<AppItem>> {
        val context = getApplication<Application>()
        val pm = context.packageManager
        val myPackageName = context.packageName
        val hiddenPackages = prefs.getHiddenPackages()

        val density = context.resources.displayMetrics.densityDpi
        val iconSizePx = (context.resources.displayMetrics.density * 64).toInt().coerceAtLeast(128)

        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
        val userHandle = Process.myUserHandle()
        val activityList = try {
            launcherApps?.getActivityList(null, userHandle)
        } catch (_: Exception) {
            null
        }

        val allItems = if (!activityList.isNullOrEmpty()) {
            activityList
                .asSequence()
                .filter { it.applicationInfo.packageName != myPackageName }
                .map { info ->
                    val pkgName = info.applicationInfo.packageName
                    val origLabel = info.label?.toString()?.trim()?.ifEmpty { pkgName } ?: pkgName
                    val customLabel = prefs.getCustomLabel(pkgName)
                    val displayLabel = customLabel ?: origLabel
                    val isCustom = customLabel != null
                    val isHidden = hiddenPackages.contains(pkgName)

                    val drawable = try {
                        info.getIcon(density) ?: pm.defaultActivityIcon
                    } catch (_: Exception) {
                        pm.defaultActivityIcon
                    }
                    val bitmap = drawableToBitmap(drawable, iconSizePx)

                    AppItem(
                        originalLabel = origLabel,
                        displayLabel = displayLabel,
                        packageName = pkgName,
                        componentName = info.componentName,
                        icon = bitmap.asImageBitmap(),
                        isCustomized = isCustom,
                        isHidden = isHidden,
                    )
                }
                .toList()
        } else {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    intent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            }

            resolveInfos
                .asSequence()
                .filter { it.activityInfo.packageName != myPackageName }
                .map { resolveInfo ->
                    val pkgName = resolveInfo.activityInfo.packageName
                    val origLabel = resolveInfo.loadLabel(pm).toString().trim().ifEmpty {
                        resolveInfo.activityInfo.name
                    }
                    val customLabel = prefs.getCustomLabel(pkgName)
                    val displayLabel = customLabel ?: origLabel
                    val isCustom = customLabel != null
                    val isHidden = hiddenPackages.contains(pkgName)
                    val component = ComponentName(pkgName, resolveInfo.activityInfo.name)

                    val drawable = try {
                        resolveInfo.loadIcon(pm) ?: pm.defaultActivityIcon
                    } catch (_: Exception) {
                        pm.defaultActivityIcon
                    }
                    val bitmap = drawableToBitmap(drawable, iconSizePx)

                    AppItem(
                        originalLabel = origLabel,
                        displayLabel = displayLabel,
                        packageName = pkgName,
                        componentName = component,
                        icon = bitmap.asImageBitmap(),
                        isCustomized = isCustom,
                        isHidden = isHidden,
                    )
                }
                .toList()
        }

        val visible = allItems.filter { !it.isHidden }.sortedBy { it.displayLabel.lowercase() }
        val hidden = allItems.filter { it.isHidden }.sortedBy { it.displayLabel.lowercase() }

        return Pair(visible, hidden)
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if ((drawable is BitmapDrawable) && (drawable.bitmap != null)) {
            val bmp = drawable.bitmap
            if (bmp.width == sizePx && bmp.height == sizePx) {
                return bmp
            }
        }
        val bitmap = createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap
    }

    private fun registerPackageReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(
            getApplication(),
            packageReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    override fun onCleared() {
        super.onCleared()
        try {
            getApplication<Application>().unregisterReceiver(packageReceiver)
        } catch (_: Exception) {
        }
    }
}
