package com.example.notifilter.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class LaunchableApp(val pkg: String, val label: String)

/** 앱 이름/아이콘 조회와 캐시 */
object AppInfo {
    private val labels = ConcurrentHashMap<String, String>()
    private val bitmaps = LruCache<String, Bitmap>(150)

    fun label(ctx: Context, pkg: String): String = labels.getOrPut(pkg) {
        val pm = ctx.packageManager
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
    }

    fun bitmap(ctx: Context, pkg: String): Bitmap? {
        bitmaps.get(pkg)?.let { return it }
        return runCatching {
            ctx.packageManager.getApplicationIcon(pkg).toBitmap(128, 128)
        }.getOrNull()?.also { bitmaps.put(pkg, it) }
    }

    fun launchableApps(ctx: Context): List<LaunchableApp> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val collator = Collator.getInstance(Locale.KOREAN)
        return ctx.packageManager.queryIntentActivities(intent, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != ctx.packageName }
            .map { LaunchableApp(it, label(ctx, it)) }
            .sortedWith(compareBy(collator) { it.label })
    }
}

@Composable
fun AppIcon(pkg: String, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) { AppInfo.bitmap(ctx, pkg)?.asImageBitmap() }
    }
    Box(modifier.size(size)) {
        val bmp = img
        if (bmp != null) {
            Image(bmp, contentDescription = null, modifier = Modifier.fillMaxSize())
        } else {
            Icon(
                Icons.Outlined.Android, contentDescription = null,
                modifier = Modifier.fillMaxSize(), tint = MaterialTheme.colorScheme.outline
            )
        }
    }
}
