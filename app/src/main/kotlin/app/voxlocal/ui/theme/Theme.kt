package app.voxlocal.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Ink = Color(0xFF0F3D3E)
private val Paper = Color(0xFFF4F7F7)
private val InkText = Color(0xFF12201F)

private val LightColors = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    background = Paper,
    surface = Paper,
    onBackground = InkText,
    onSurface = InkText,
)

@Composable
fun VoxLocalTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        content = content,
    )
}
