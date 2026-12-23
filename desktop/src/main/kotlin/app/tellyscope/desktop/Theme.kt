// SPDX-License-Identifier: GPL-3.0-only
package app.tellyscope.desktop

import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.text.style.TextDirection
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The phone takes its colours from the wallpaper; these are the warm red ones, in Material's dark tones. */
private val Colors = darkColorScheme(
    primary = Color(0xFFFFB4A9),
    onPrimary = Color(0xFF561E18),
    primaryContainer = Color(0xFF73342D),
    onPrimaryContainer = Color(0xFFFFDAD5),
    inversePrimary = Color(0xFF904A42),
    secondary = Color(0xFFE7BDB7),
    onSecondary = Color(0xFF442925),
    secondaryContainer = Color(0xFF5D3F3B),
    onSecondaryContainer = Color(0xFFFFDAD5),
    tertiary = Color(0xFFDFC38C),
    onTertiary = Color(0xFF3E2E04),
    tertiaryContainer = Color(0xFF574419),
    onTertiaryContainer = Color(0xFFFCDFA6),
    background = Color(0xFF1A1110),
    onBackground = Color(0xFFF1DEDC),
    surface = Color(0xFF1A1110),
    onSurface = Color(0xFFF1DEDC),
    surfaceVariant = Color(0xFF534341),
    onSurfaceVariant = Color(0xFFD8C2BE),
    inverseSurface = Color(0xFFF1DEDC),
    inverseOnSurface = Color(0xFF392E2C),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFFA08C89),
    outlineVariant = Color(0xFF534341),
    surfaceBright = Color(0xFF423735),
    surfaceDim = Color(0xFF1A1110),
    surfaceContainerLowest = Color(0xFF140C0B),
    surfaceContainerLow = Color(0xFF231918),
    surfaceContainer = Color(0xFF271D1C),
    surfaceContainerHigh = Color(0xFF322826),
    surfaceContainerHighest = Color(0xFF3D3231),
)

/** Android's Roboto, when the build found Android Studio's copy to bundle; else the Windows font. */
@OptIn(ExperimentalTextApi::class)
private val Roboto: FontFamily? by lazy {
    if (Model::class.java.getResource("/fonts/Roboto-Regular.ttf") == null) null
    else FontFamily(
        listOf(400, 500, 700).map { weight ->
            Font("fonts/Roboto-Regular.ttf", FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))
        },
    )
}

private fun typography(): Typography {
    val base = Typography()
    val f = Roboto
    // Each line's own direction: an English line under Arabic keeps its full stop at its end.
    fun TextStyle.ours() = copy(fontFamily = f ?: fontFamily, textDirection = TextDirection.Content)
    return Typography(
        headlineLarge = base.headlineLarge.ours(),
        headlineMedium = base.headlineMedium.ours(),
        headlineSmall = base.headlineSmall.ours(),
        titleLarge = base.titleLarge.ours(),
        titleMedium = base.titleMedium.ours(),
        titleSmall = base.titleSmall.ours(),
        bodyLarge = base.bodyLarge.ours(),
        bodyMedium = base.bodyMedium.ours(),
        bodySmall = base.bodySmall.ours(),
        labelLarge = base.labelLarge.ours(),
        labelMedium = base.labelMedium.ours(),
        labelSmall = base.labelSmall.ours(),
    )
}

@Composable
fun TellyscopeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = typography(), content = content)
}

/** Material's nine-sided "cookie", the tile behind a TV's icon. */
val Cookie = GenericShape { size, _ ->
    val cx = size.width / 2
    val cy = size.height / 2
    val steps = 180
    for (i in 0..steps) {
        val a = 2 * PI * i / steps - PI / 2
        val r = 1 - 0.045 * (1 - cos(9 * (a + PI / 2)))
        val x = (cx + cx * r * cos(a)).toFloat()
        val y = (cy + cy * r * sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}
