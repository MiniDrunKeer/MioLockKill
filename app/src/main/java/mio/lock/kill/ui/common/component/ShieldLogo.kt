package mio.lock.kill.ui.common.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun ShieldLogo(
    size: Dp = 80.dp,
    modifier: Modifier = Modifier
) {
    val primaryColor = Color(0xFF4A90E2)
    
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        
        val shieldPath = Path().apply {
            moveTo(w * 0.5f, h * 0.06f)
            lineTo(w * 0.16f, h * 0.22f)
            lineTo(w * 0.16f, h * 0.47f)
            cubicTo(w * 0.16f, h * 0.66f, w * 0.29f, h * 0.85f, w * 0.5f, h * 0.94f)
            cubicTo(w * 0.71f, h * 0.85f, w * 0.84f, h * 0.66f, w * 0.84f, h * 0.47f)
            lineTo(w * 0.84f, h * 0.22f)
            close()
        }
        drawPath(shieldPath, color = primaryColor)
        
        val innerPath = Path().apply {
            moveTo(w * 0.5f, h * 0.19f)
            lineTo(w * 0.28f, h * 0.30f)
            lineTo(w * 0.28f, h * 0.47f)
            cubicTo(w * 0.28f, h * 0.62f, w * 0.38f, h * 0.78f, w * 0.5f, h * 0.85f)
            cubicTo(w * 0.62f, h * 0.78f, w * 0.72f, h * 0.62f, w * 0.72f, h * 0.47f)
            lineTo(w * 0.72f, h * 0.30f)
            close()
        }
        drawPath(innerPath, color = Color.White.copy(alpha = 0.78f))
    }
}