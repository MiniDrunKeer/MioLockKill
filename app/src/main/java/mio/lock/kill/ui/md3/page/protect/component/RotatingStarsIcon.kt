package mio.lock.kill.ui.md3.page.protect.component

import androidx.compose.animation.core.*
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.path

@Composable
fun RotatingStarsIcon(
    modifier: Modifier = Modifier,
    primaryColor: Color,
    secondaryColor: Color
) {
    val infiniteTransition = rememberInfiniteTransition(label = "taichi")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart),
        label = "rotation"
    )

    // 根据你提供的 XML 生成矢量图，并且传入双色
    val taichiVector = ImageVector.Builder(
        name = "Taichi",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // 1. 左边深色底盘
        path(fill = SolidColor(primaryColor)) {
            moveTo(12f, 1f)
            arcToRelative(11f, 11f, 0f, true, false, 0f, 22f)
            arcToRelative(11f, 11f, 0f, true, false, 0f, -22f)
        }
        // 2. 右边浅色底盘
        path(fill = SolidColor(secondaryColor)) {
            moveTo(12f, 1f)
            arcToRelative(11f, 11f, 0f, false, true, 0f, 22f)
            arcToRelative(5.5f, 5.5f, 0f, false, true, 0f, -11f)
            arcToRelative(5.5f, 5.5f, 0f, false, false, 0f, -11f)
            close()
        }
        // 3. 上方深色圆点
        path(fill = SolidColor(primaryColor)) {
            moveTo(12f, 5.5f)
            arcToRelative(1.6f, 1.6f, 0f, true, false, 0f, 3.2f)
            arcToRelative(1.6f, 1.6f, 0f, true, false, 0f, -3.2f)
        }
        // 4. 下方浅色圆点
        path(fill = SolidColor(secondaryColor)) {
            moveTo(12f, 15.3f)
            arcToRelative(1.6f, 1.6f, 0f, true, false, 0f, 3.2f)
            arcToRelative(1.6f, 1.6f, 0f, true, false, 0f, -3.2f)
        }
    }.build()

    Image(
        imageVector = taichiVector,
        contentDescription = "随机化太极",
        modifier = modifier.rotate(rotation)
    )
}
