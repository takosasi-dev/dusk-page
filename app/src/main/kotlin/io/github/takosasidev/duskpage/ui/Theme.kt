package io.github.takosasidev.duskpage.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.takosasidev.duskpage.core.AppSettings
import io.github.takosasidev.duskpage.core.DarkMode
import io.github.takosasidev.duskpage.core.FontSize
import io.github.takosasidev.duskpage.core.LineSpacing
import io.github.takosasidev.duskpage.core.Mood
import io.github.takosasidev.duskpage.core.ThemeColorMode

/** 気分 1〜5 の色。高い方を派手にせず、低い方を暗くしすぎない、穏やかな並びにしている。 */
private val MoodPalette = listOf(
    Color(0xFF7A8BA8), Color(0xFF7FA7B5), Color(0xFF9DB89A), Color(0xFFD9B66A), Color(0xFFE39A6B),
)

fun moodColor(level: Int): Color = MoodPalette[(level - 1).coerceIn(0, MoodPalette.lastIndex)]

/**
 * 気分のアイコン。絵文字は使わず、円を下から満たす量で段階を表す(色が見分けにくくても量で分かる)。
 * 気分を付けていないときは、輪郭だけの円になる。
 */
@Composable
fun MoodIcon(level: Int?, modifier: Modifier = Modifier, iconSize: Dp = 24.dp) {
    val color = if (level != null) moodColor(level) else MaterialTheme.colorScheme.outline
    val label = "気分 " + (level?.let(Mood::label) ?: "未記入")
    Canvas(modifier.size(iconSize).semantics { contentDescription = label }) {
        val stroke = size.minDimension * 0.09f
        val radius = size.minDimension / 2f - stroke
        if (level != null) {
            clipRect(top = size.height * (1f - level / Mood.MAX.toFloat())) { drawCircle(color, radius) }
        }
        drawCircle(color, radius, style = Stroke(stroke))
    }
}

/** 手動で選べるテーマの色。壁紙の色を使えない端末(Android 11 以前)の色も兼ねる。 */
val ManualThemeColors: List<Pair<String, Color>> = listOf(
    "藍" to Color(0xFF4A5A8C),
    "深緑" to Color(0xFF3F6B5C),
    "葡萄" to Color(0xFF6B5080),
    "煉瓦" to Color(0xFF9A5B45),
    "灰青" to Color(0xFF55707F),
    "苔" to Color(0xFF6B7445),
)

@Composable
fun isDark(settings: AppSettings): Boolean = when (settings.darkMode) {
    DarkMode.SYSTEM -> isSystemInDarkTheme()
    DarkMode.LIGHT -> false
    DarkMode.DARK -> true
}

@Composable
fun DuskPageTheme(settings: AppSettings, dark: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme: ColorScheme =
        if (settings.themeColorMode == ThemeColorMode.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            schemeFromSeed(settings.manualThemeColor?.let { Color(it) } ?: ManualThemeColors.first().second, dark)
        }
    MaterialTheme(colorScheme = scheme, content = content)
}

// shortcut: 種の色から primary の系統だけを差し替える簡易の配色。全体をそろえた配色が要るようになったら、配色の部品を足す。
private fun schemeFromSeed(seed: Color, dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme().copy(
        primary = seed.lighten(0.45f),
        onPrimary = Color.Black,
        primaryContainer = seed.darken(0.35f),
        onPrimaryContainer = seed.lighten(0.7f),
        secondary = seed.lighten(0.3f),
    )
} else {
    lightColorScheme().copy(
        primary = seed,
        onPrimary = Color.White,
        primaryContainer = seed.lighten(0.75f),
        onPrimaryContainer = seed.darken(0.5f),
        secondary = seed.darken(0.15f),
    )
}

private fun Color.lighten(f: Float) =
    Color(red + (1f - red) * f, green + (1f - green) * f, blue + (1f - blue) * f, alpha)

private fun Color.darken(f: Float) = Color(red * (1f - f), green * (1f - f), blue * (1f - f), alpha)

/** 本文の字の大きさと行間(設定で変えられる)。 */
fun bodyTextStyle(settings: AppSettings): TextStyle {
    val size = when (settings.fontSize) {
        FontSize.SMALL -> 14
        FontSize.MEDIUM -> 16
        FontSize.LARGE -> 19
    }
    val spacing = when (settings.lineSpacing) {
        LineSpacing.COMPACT -> 1.35f
        LineSpacing.NORMAL -> 1.6f
        LineSpacing.RELAXED -> 1.9f
    }
    return TextStyle(fontSize = size.sp, lineHeight = (size * spacing).sp)
}
