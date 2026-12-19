package mio.lock.kill.ui.md3.page.setting.component

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val GroupCornerLarge = 20.dp
val GroupCornerSmall = 4.dp

enum class ItemPosition {
    First, Middle, Last, Single;

    val isFirst: Boolean get() = this == First || this == Single
    val isLast: Boolean get() = this == Last || this == Single
}

fun groupShape(position: ItemPosition): Shape = RoundedCornerShape(
    topStart = if (position.isFirst) GroupCornerLarge else GroupCornerSmall,
    topEnd = if (position.isFirst) GroupCornerLarge else GroupCornerSmall,
    bottomStart = if (position.isLast) GroupCornerLarge else GroupCornerSmall,
    bottomEnd = if (position.isLast) GroupCornerLarge else GroupCornerSmall,
)

@Composable
fun animatedGroupShape(
    position: ItemPosition,
    animationSpec: AnimationSpec<Dp> = tween(280)
): Shape {
    val topStart by animateDpAsState(
        targetValue = if (position.isFirst) GroupCornerLarge else GroupCornerSmall,
        animationSpec = animationSpec, label = "topStart"
    )
    val topEnd by animateDpAsState(
        targetValue = if (position.isFirst) GroupCornerLarge else GroupCornerSmall,
        animationSpec = animationSpec, label = "topEnd"
    )
    val bottomStart by animateDpAsState(
        targetValue = if (position.isLast) GroupCornerLarge else GroupCornerSmall,
        animationSpec = animationSpec, label = "bottomStart"
    )
    val bottomEnd by animateDpAsState(
        targetValue = if (position.isLast) GroupCornerLarge else GroupCornerSmall,
        animationSpec = animationSpec, label = "bottomEnd"
    )
    return RoundedCornerShape(topStart, topEnd, bottomStart, bottomEnd)
}