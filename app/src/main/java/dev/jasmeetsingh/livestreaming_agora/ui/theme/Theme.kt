package dev.jasmeetsingh.livestreaming_agora.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = Red500,
    onPrimary = White,
    primaryContainer = Red700,
    onPrimaryContainer = Red400,
    secondary = Blue500,
    onSecondary = White,
    background = Dark900,
    onBackground = Gray100,
    surface = Dark800,
    onSurface = Gray100,
    surfaceVariant = Dark700,
    onSurfaceVariant = Gray400,
    outline = Dark600,
    error = Red500,
    onError = White,
    tertiary = Green500,
    onTertiary = White
)
@Composable
fun LiveStreamingAgoraTheme(
    content: @Composable () -> Unit

) {

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = Dark900.toArgb()
            window.navigationBarColor = Dark900.toArgb()
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = DarkColorScheme,
        typography = Typography,
        content = content
    )
}