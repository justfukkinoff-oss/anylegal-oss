package ai.anylegal.prose.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF1F2A37),
    onPrimary = Color(0xFFFDFBF7),
    secondary = Color(0xFF8A5A1F),
    tertiary = Color(0xFFB58B3B),
    background = Color(0xFFF8F5F0),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFEDE7DD),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF5C86B),
    onPrimary = Color(0xFF1F2A37),
    secondary = Color(0xFFE0B66A),
    tertiary = Color(0xFFD8C9A8),
    background = Color(0xFF12161C),
    surface = Color(0xFF1A2029),
    surfaceVariant = Color(0xFF28313D),
)

@Composable
fun AnyLegalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        typography = Typography(),
        content = content,
    )
}
