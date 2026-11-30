package io.github.takosasidev.duskpage.ui

import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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

/** 壁紙の色を使うか。使えない端末(Android 11 以前)では、選んだ色(無ければ最初の色)になる。 */
fun usesDynamicColor(settings: AppSettings): Boolean =
    settings.themeColorMode == ThemeColorMode.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** 壁紙の色を使わないときの配色。画面とホーム画面のウィジェットで同じ物を使う。 */
fun manualColorScheme(settings: AppSettings, dark: Boolean): ColorScheme =
    schemeFromSeed(settings.manualThemeColor?.let { Color(it) } ?: ManualThemeColors.first().second, dark)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DuskPageTheme(settings: AppSettings, dark: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme: ColorScheme =
        if (usesDynamicColor(settings) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } else {
            manualColorScheme(settings, dark)
        }
    MaterialExpressiveTheme(colorScheme = scheme, content = content)
}

/**
 * 種の色からの配色。primary の系統に加えて、背景・カード・トーンの地にも種の色を薄く混ぜる
 * (混ぜないと標準の紫がかった灰色が残り、カードが沈んで見える)。
 * shortcut: 色相を保った正式なトーンの計算はしない。そろえたくなったら material-color-utilities を足す
 */
private fun schemeFromSeed(seed: Color, dark: Boolean): ColorScheme {
    val base = if (dark) Color(0xFF111317) else Color.White
    fun tint(f: Float) = lerp(base, seed, f)
    return if (dark) {
        darkColorScheme().copy(
            primary = seed.lighten(0.45f),
            // 真っ黒だとスイッチのつまみなどが浮くので、種の色のごく暗い色にする
            onPrimary = seed.darken(0.65f),
            primaryContainer = seed.darken(0.35f),
            onPrimaryContainer = seed.lighten(0.7f),
            secondary = seed.lighten(0.3f),
            secondaryContainer = tint(0.32f),
            onSecondaryContainer = seed.lighten(0.78f),
            tertiaryContainer = tint(0.24f),
            onTertiaryContainer = seed.lighten(0.78f),
            onSurface = Color(0xFFE3E2E8),
            onBackground = Color(0xFFE3E2E8),
            onSurfaceVariant = lerp(Color(0xFFC4C6CF), seed, 0.15f),
            outline = lerp(Color(0xFF8E9099), seed, 0.2f),
            outlineVariant = tint(0.28f),
            background = tint(0.03f),
            surface = tint(0.03f),
            surfaceVariant = tint(0.16f),
            surfaceTint = seed.lighten(0.45f),
            surfaceContainerLowest = base,
            surfaceContainerLow = tint(0.06f),
            surfaceContainer = tint(0.09f),
            surfaceContainerHigh = tint(0.12f),
            surfaceContainerHighest = tint(0.16f),
        )
    } else {
        lightColorScheme().copy(
            primary = seed,
            onPrimary = Color.White,
            primaryContainer = seed.lighten(0.75f),
            onPrimaryContainer = seed.darken(0.5f),
            secondary = seed.darken(0.15f),
            secondaryContainer = tint(0.2f),
            onSecondaryContainer = seed.darken(0.6f),
            tertiaryContainer = tint(0.14f),
            onTertiaryContainer = seed.darken(0.6f),
            onSurface = Color(0xFF1A1B20),
            onBackground = Color(0xFF1A1B20),
            onSurfaceVariant = lerp(Color(0xFF44464F), seed, 0.2f),
            outline = lerp(Color(0xFF757780), seed, 0.2f),
            outlineVariant = tint(0.22f),
            background = tint(0.02f),
            surface = tint(0.02f),
            surfaceVariant = tint(0.1f),
            surfaceTint = seed,
            surfaceContainerLowest = base,
            surfaceContainerLow = tint(0.04f),
            surfaceContainer = tint(0.06f),
            surfaceContainerHigh = tint(0.08f),
            surfaceContainerHighest = tint(0.1f),
        )
    }
}

/**
 * タグなどの色を「淡い地」と「濃い前景」の組にする。濃いベタ塗りより落ち着いて見え、
 * 前景は地に対して読める濃さにする(ライトは黒へ、ダークは白へ寄せる)。
 */
@Composable
fun tagTones(color: Color): Pair<Color, Color> {
    val surface = MaterialTheme.colorScheme.surface
    return if (surface.luminance() < 0.5f) {
        lerp(surface, color, 0.3f) to lerp(color, Color.White, 0.55f)
    } else {
        lerp(surface, color, 0.18f) to lerp(color, Color.Black, 0.4f)
    }
}

/** まとまったリストの 1 枚の角。端だけ大きく丸め、間は小さくする(Android 16 の設定の画面と同じ形)。 */
fun groupShape(index: Int, count: Int): Shape {
    val big = 24.dp
    val small = 6.dp
    val top = if (index == 0) big else small
    val bottom = if (index == count - 1) big else small
    return RoundedCornerShape(topStart = top, topEnd = top, bottomStart = bottom, bottomEnd = bottom)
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
    // 日本語の文章は、欧文の既定(1.5 倍前後)より行を空けた方が読みやすい
    val spacing = when (settings.lineSpacing) {
        LineSpacing.COMPACT -> 1.45f
        LineSpacing.NORMAL -> 1.75f
        LineSpacing.RELAXED -> 2.05f
    }
    return TextStyle(fontSize = size.sp, lineHeight = (size * spacing).sp)
}
