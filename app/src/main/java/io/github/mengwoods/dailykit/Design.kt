package io.github.mengwoods.dailykit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private val daylight = lightColorScheme(
    primary = Color(0xFF00685D), onPrimary = Color.White,
    primaryContainer = Color(0xFFC2F1E5), onPrimaryContainer = Color(0xFF003B34),
    secondary = Color(0xFF41655F), secondaryContainer = Color(0xFFCCEEE5),
    onSecondaryContainer = Color(0xFF083F38),
    background = Color(0xFFF3F7F6), onBackground = Color(0xFF152825),
    surface = Color.White, onSurface = Color(0xFF152825),
    surfaceContainer = Color(0xFFEAF2EF), surfaceContainerHigh = Color(0xFFF5FAF8),
    surfaceVariant = Color(0xFFE5EEEB), onSurfaceVariant = Color(0xFF49605B),
    outline = Color(0xFF6A807A), outlineVariant = Color(0xFFD4E3DE),
    surfaceTint = Color(0xFF00685D)
)

private val midnight = darkColorScheme(
    primary = Color(0xFF81D7C6), onPrimary = Color(0xFF003830),
    primaryContainer = Color(0xFF154D45), onPrimaryContainer = Color(0xFFC2F1E5),
    secondary = Color(0xFFA3CFC5), secondaryContainer = Color(0xFF204D46),
    onSecondaryContainer = Color(0xFFD8FFF5),
    background = Color(0xFF0D1716), onBackground = Color(0xFFE1EFEB),
    surface = Color(0xFF162321), onSurface = Color(0xFFE1EFEB),
    surfaceContainer = Color(0xFF1E302C), surfaceContainerHigh = Color(0xFF243733),
    surfaceVariant = Color(0xFF293C38), onSurfaceVariant = Color(0xFFB6CAC4),
    outline = Color(0xFF869F98), outlineVariant = Color(0xFF354B46),
    surfaceTint = Color(0xFF81D7C6)
)

@Composable
fun DailyTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) midnight else daylight,
        shapes = Shapes(extraSmall = RoundedCornerShape(14.dp), small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp), large = RoundedCornerShape(22.dp)),
        content = content)
}

@Composable
fun Completion(done: Int, total: Int) {
    val progress by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total,
        tween(280), label = "Completed items")
    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(),
        trackColor = MaterialTheme.colorScheme.outlineVariant, drawStopIndicator = {})
}

@Composable
fun EmptyState(icon: ImageVector, title: String, hint: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
            Icon(icon, null, Modifier.padding(18.dp).size(28.dp))
        }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(hint, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
