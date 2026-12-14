package com.comfyui.mobile.ui.theme

import android.app.Activity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

// ── 全局立体灰黑渐变卡片样式 ──
val StudioCardGradient: Brush = Brush.linearGradient(
    colors = listOf(Color(0xFF2E2E36), Color(0xFF1F1F26), Color(0xFF17171C))
)

val StudioHeroCardGradient: Brush = Brush.linearGradient(
    colors = listOf(Color(0xFF383842), Color(0xFF24242B), Color(0xFF1A1A20))
)

val StudioCardBorder: BorderStroke = BorderStroke(
    width = 0.75.dp,
    brush = Brush.linearGradient(
        colors = listOf(Color.White.copy(alpha = 0.18f), Color(0xFF282830), Color.White.copy(alpha = 0.04f))
    )
)

val StudioHeroCardBorder: BorderStroke = BorderStroke(
    width = 1.dp,
    brush = Brush.linearGradient(
        colors = listOf(Color.White.copy(alpha = 0.28f), Color(0xFF34343D), Color.White.copy(alpha = 0.04f))
    )
)

@Composable
fun StudioCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    isHero: Boolean = false,
    borderOverride: BorderStroke? = null,
    shadowElevation: Dp = if (isHero) 10.dp else 4.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Surface(
        shape = shape,
        color = Color.Transparent,
        border = borderOverride ?: if (isHero) StudioHeroCardBorder else StudioCardBorder,
        shadowElevation = shadowElevation,
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.background(if (isHero) StudioHeroCardGradient else StudioCardGradient),
            content = content
        )
    }
}

// ── 暗黑深紫主题配色 ──
private val DarkColorScheme = darkColorScheme(
    primary = PrimaryPurple,
    onPrimary = BackgroundDark,
    primaryContainer = PrimaryPurpleBg,
    onPrimaryContainer = PrimaryPurpleLight,

    secondary = AccentCyan,
    onSecondary = Color.Black,
    secondaryContainer = AccentCyanBg,
    onSecondaryContainer = AccentCyan,

    tertiary = SemanticRose,
    onTertiary = Color.White,

    background = BackgroundDark,
    onBackground = TextPrimary,

    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceElevated,
    onSurfaceVariant = TextSecondary,

    outline = BorderDefault,
    outlineVariant = BorderSubtle,

    error = SemanticRose,
    onError = Color.White,
    errorContainer = SemanticRoseBg,
    onErrorContainer = SemanticRose,
)

// ── Typography ──
val AppTypography = Typography(
    headlineLarge = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
    ),
    headlineMedium = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
    ),
    headlineSmall = TextStyle(
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 28.sp,
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    titleSmall = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
    ),
)

@Composable
fun ComfyUIMobileTheme(
    darkTheme: Boolean = true,  // 默认暗黑模式
    content: @Composable () -> Unit
) {
    val colorScheme = DarkColorScheme  // 统一使用深色主题

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = BackgroundDark.toArgb()
            window.navigationBarColor = BackgroundDark.toArgb()
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = false
            controller.isAppearanceLightNavigationBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}
