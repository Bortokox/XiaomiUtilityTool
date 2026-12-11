package io.github.bortokox.xiaomiutilitytool.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Orange = Color(0xFFFF6900)

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(primary = Orange)
        else -> lightColorScheme(primary = Orange)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

fun safetyColor(s: io.github.bortokox.xiaomiutilitytool.data.Safety): Color = when (s) {
    io.github.bortokox.xiaomiutilitytool.data.Safety.RECOMMENDED -> Color(0xFF2E7D32)
    io.github.bortokox.xiaomiutilitytool.data.Safety.ADVANCED -> Color(0xFF1565C0)
    io.github.bortokox.xiaomiutilitytool.data.Safety.EXPERT -> Color(0xFFEF6C00)
    io.github.bortokox.xiaomiutilitytool.data.Safety.UNSAFE -> Color(0xFFC62828)
}
