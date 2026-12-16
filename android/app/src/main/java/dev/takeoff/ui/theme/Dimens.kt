package dev.takeoff.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Immutable
object Dimens {
    val space0 = 0.dp
    val space1 = 1.dp
    val space2 = 2.dp
    val space4 = 4.dp
    val space6 = 6.dp
    val space8 = 8.dp
    val space10 = 10.dp
    val space12 = 12.dp
    val space14 = 14.dp
    val space16 = 16.dp
    val space18 = 18.dp
    val space20 = 20.dp
    val space24 = 24.dp
    val space32 = 32.dp
}

@Immutable
object Radii {
    val r4 = 4.dp
    val r6 = 6.dp
    val r8 = 8.dp
    val r10 = 10.dp
    val r12 = 12.dp
    val r14 = 14.dp
    val r16 = 16.dp
    val r18 = 18.dp
    val r20 = 20.dp
    val r24 = 24.dp
    val r28 = 28.dp
    val r32 = 32.dp
}

fun getGroupedItemShape(
    index: Int,
    total: Int,
    outerRadius: Dp = Radii.r20,
    innerRadius: Dp = Radii.r6,
): Shape {
    if (total <= 1) return RoundedCornerShape(outerRadius)
    return when (index) {
        0 -> RoundedCornerShape(
            topStart = outerRadius,
            topEnd = outerRadius,
            bottomStart = innerRadius,
            bottomEnd = innerRadius,
        )
        total - 1 -> RoundedCornerShape(
            topStart = innerRadius,
            topEnd = innerRadius,
            bottomStart = outerRadius,
            bottomEnd = outerRadius,
        )
        else -> RoundedCornerShape(innerRadius)
    }
}
