package com.a1kansius.myapplication

import android.content.ComponentName
import androidx.compose.ui.graphics.ImageBitmap

data class AppItem(
    val originalLabel: String,
    val displayLabel: String,
    val packageName: String,
    val componentName: ComponentName,
    val icon: ImageBitmap,
    val isCustomized: Boolean = false,
    val isHidden: Boolean = false,
)
