package com.vongzh.holler.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Popover 气泡外形：圆角矩形主体 + 底部一枚指向锚点的小三角。
 *
 * 主体与小三角用 [PathOperation.Union] 合并成一条连续轮廓，
 * 保证填充渐变、1dp 高光描边与投影在接缝处完全连续。
 */
internal class PopoverBubbleShape(
    private val anchorX: Float,
    private val cornerDp: Float,
    private val arrowHalfWidthDp: Float,
    private val arrowHeightDp: Float,
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        with(density) {
            val corner = cornerDp.dp.toPx()
            val arrowH = arrowHeightDp.dp.toPx()
            val arrowHalf = arrowHalfWidthDp.dp.toPx()
            val bodyBottom = (size.height - arrowH).coerceAtLeast(corner)

            val body = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = 0f,
                        top = 0f,
                        right = size.width,
                        bottom = bodyBottom,
                        cornerRadius = CornerRadius(corner, corner),
                    )
                )
            }

            val minX = corner + arrowHalf
            val maxX = (size.width - corner - arrowHalf).coerceAtLeast(minX)
            val ax = anchorX.coerceIn(minX, maxX)

            val arrow = Path().apply {
                moveTo(ax - arrowHalf, bodyBottom - 1f)
                lineTo(ax + arrowHalf, bodyBottom - 1f)
                lineTo(ax, size.height)
                close()
            }

            val outline = Path().apply { op(body, arrow, PathOperation.Union) }
            Outline.Generic(outline)
        }
}

/** 玻璃饰面光效参数。 */
internal class GlassStyle(
    val fillColors: List<Color>,
    val sheen: Color,
    val specular: Color,
    val underGlow: Color,
    val edgeColors: List<Color>,
    val innerRim: Color,
)

private fun Shape.toPath(size: Size, density: Density): Path =
    when (val o = createOutline(size, LayoutDirection.Ltr, density)) {
        is Outline.Generic -> o.path
        is Outline.Rounded -> Path().apply { addRoundRect(o.roundRect) }
        is Outline.Rectangle -> Path().apply { addRect(o.rect) }
    }

/** 在 [shape] 的轮廓上自绘玻璃饰面（缓存轮廓 Path）。 */
internal fun Modifier.glassFinish(shape: Shape, style: GlassStyle): Modifier = drawWithCache {
    val outline = shape.toPath(size, this)
    onDrawBehind {
        val w = size.width
        val h = size.height
        drawPath(outline, Brush.verticalGradient(style.fillColors, 0f, h))
        clipPath(outline) {
            if (style.sheen.alpha > 0f) {
                drawRect(
                    Brush.verticalGradient(
                        listOf(style.sheen, Color.Transparent),
                        startY = 0f,
                        endY = h * 0.56f,
                    )
                )
            }
            if (style.specular.alpha > 0f) {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(style.specular, Color.Transparent),
                        center = Offset(w * 0.22f, -h * 0.18f),
                        radius = w * 0.62f,
                    )
                )
            }
            if (style.underGlow.alpha > 0f) {
                drawRect(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, style.underGlow),
                        startY = h * 0.70f,
                        endY = h,
                    )
                )
            }
        }
        drawPath(
            outline,
            Brush.verticalGradient(style.edgeColors, 0f, h),
            style = Stroke(1.2.dp.toPx()),
        )
        if (style.innerRim.alpha > 0f) {
            clipPath(outline) {
                drawPath(outline, style.innerRim, style = Stroke(2.5.dp.toPx()))
            }
        }
    }
}
