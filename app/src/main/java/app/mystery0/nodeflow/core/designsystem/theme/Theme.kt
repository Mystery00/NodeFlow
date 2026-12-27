package app.mystery0.nodeflow.core.designsystem.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import app.mystery0.nodeflow.core.model.AppSettings
import app.mystery0.nodeflow.core.model.ThemeMode

internal val LightColors = ColorScheme(
    primary = FlowBlue40,
    onPrimary = Color.White,
    primaryContainer = FlowBlue90,
    onPrimaryContainer = FlowBlue10,
    inversePrimary = FlowBlue80,
    secondary = FlowTeal40,
    onSecondary = Color.White,
    secondaryContainer = FlowTeal90,
    onSecondaryContainer = FlowTeal10,
    tertiary = FlowGreen40,
    onTertiary = Color.White,
    tertiaryContainer = FlowGreen90,
    onTertiaryContainer = FlowGreen10,
    error = FlowError40,
    onError = Color.White,
    errorContainer = FlowError90,
    onErrorContainer = FlowError10,
    background = FlowNeutral98,
    onBackground = FlowNeutral10,
    surface = FlowNeutral98,
    onSurface = FlowNeutral10,
    surfaceVariant = FlowNeutralVariant90,
    onSurfaceVariant = FlowNeutralVariant30,
    surfaceTint = FlowBlue40,
    inverseSurface = FlowNeutral20,
    inverseOnSurface = FlowNeutral95,
    outline = FlowNeutralVariant50,
    outlineVariant = FlowNeutralVariant80,
    scrim = Color.Black,
    surfaceBright = FlowNeutral98,
    surfaceDim = FlowNeutral87,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = FlowNeutral96,
    surfaceContainer = FlowNeutral94,
    surfaceContainerHigh = FlowNeutral92,
    surfaceContainerHighest = FlowNeutral90,
    primaryFixed = FlowBlue90,
    primaryFixedDim = FlowBlue80,
    onPrimaryFixed = FlowBlue10,
    onPrimaryFixedVariant = FlowBlue30,
    secondaryFixed = FlowTeal90,
    secondaryFixedDim = FlowTeal80,
    onSecondaryFixed = FlowTeal10,
    onSecondaryFixedVariant = FlowTeal30,
    tertiaryFixed = FlowGreen90,
    tertiaryFixedDim = FlowGreen80,
    onTertiaryFixed = FlowGreen10,
    onTertiaryFixedVariant = FlowGreen30,
)

// 固定色角色和遮罩在两种模式下保持一致。
internal val DarkColors = LightColors.copy(
    primary = FlowBlue80,
    onPrimary = FlowBlue20,
    primaryContainer = FlowBlue30,
    onPrimaryContainer = FlowBlue90,
    inversePrimary = FlowBlue40,
    secondary = FlowTeal80,
    onSecondary = FlowTeal20,
    secondaryContainer = FlowTeal30,
    onSecondaryContainer = FlowTeal90,
    tertiary = FlowGreen80,
    onTertiary = FlowGreen20,
    tertiaryContainer = FlowGreen30,
    onTertiaryContainer = FlowGreen90,
    error = FlowError80,
    onError = FlowError20,
    errorContainer = FlowError30,
    onErrorContainer = FlowError90,
    background = FlowNeutral6,
    onBackground = FlowNeutral90,
    surface = FlowNeutral6,
    onSurface = FlowNeutral90,
    surfaceVariant = FlowNeutralVariant30,
    onSurfaceVariant = FlowNeutralVariant80,
    surfaceTint = FlowBlue80,
    inverseSurface = FlowNeutral90,
    inverseOnSurface = FlowNeutral20,
    outline = FlowNeutralVariant60,
    outlineVariant = FlowNeutralVariant30,
    surfaceBright = FlowNeutral24,
    surfaceDim = FlowNeutral6,
    surfaceContainerLowest = FlowNeutral4,
    surfaceContainerLow = FlowNeutral10,
    surfaceContainer = FlowNeutral12,
    surfaceContainerHigh = FlowNeutral17,
    surfaceContainerHighest = FlowNeutral22,
)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext?.findActivity()
    else -> null
}

internal fun resolveDarkTheme(themeMode: ThemeMode, systemInDarkTheme: Boolean): Boolean =
    when (themeMode) {
        ThemeMode.System -> systemInDarkTheme
        ThemeMode.Light -> false
        ThemeMode.Dark -> true
    }

@Composable
fun NodeFlowTheme(
    settings: AppSettings,
    content: @Composable () -> Unit,
) {
    val darkTheme = resolveDarkTheme(settings.themeMode, isSystemInDarkTheme())
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }
    val colorScheme = when {
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = colorScheme,
        typography = NodeFlowTypography,
        shapes = NodeFlowShapes,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
            content = content,
        )
    }
}
