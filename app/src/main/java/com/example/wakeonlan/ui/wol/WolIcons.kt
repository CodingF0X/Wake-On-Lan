package com.example.wakeonlan.ui.wol

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun MenuGlyph(
    tint: Color,
    description: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .iconDescription(description)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val left = this.size.width * 0.16f
                val right = this.size.width * 0.84f
                val ys = floatArrayOf(0.28f, 0.50f, 0.72f)
                for (fraction in ys) {
                    val y = this.size.height * fraction
                    drawLine(
                        color = tint,
                        start = Offset(left, y),
                        end = Offset(right, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            },
    )
}

@Composable
fun AddGlyph(
    tint: Color,
    description: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .iconDescription(description)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val cx = this.size.width / 2f
                val cy = this.size.height / 2f
                val half = this.size.minDimension * 0.30f
                drawLine(
                    color = tint,
                    start = Offset(cx - half, cy),
                    end = Offset(cx + half, cy),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(cx, cy - half),
                    end = Offset(cx, cy + half),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            },
    )
}

@Composable
fun BackArrowGlyph(
    tint: Color,
    description: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .iconDescription(description)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val w = this.size.width
                val h = this.size.height
                val cy = h * 0.5f
                val startX = w * 0.22f
                val endX = w * 0.78f
                val headSize = w * 0.22f
                drawLine(
                    color = tint,
                    start = Offset(startX, cy),
                    end = Offset(endX, cy),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(startX, cy),
                    end = Offset(startX + headSize, cy - headSize),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(startX, cy),
                    end = Offset(startX + headSize, cy + headSize),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            },
    )
}

@Composable
fun ServerDeviceGlyph(
    tint: Color,
    description: String?,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .iconDescription(description)
            .drawBehind {
                val stroke = 1.8.dp.toPx()
                val w = this.size.width
                val h = this.size.height
                val radius = CornerRadius(2.dp.toPx(), 2.dp.toPx())

                // Monitor screen
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.08f, h * 0.20f),
                    size = Size(w * 0.54f, h * 0.42f),
                    cornerRadius = radius,
                    style = Stroke(width = stroke),
                )
                // Monitor stand
                drawLine(
                    color = tint,
                    start = Offset(w * 0.35f, h * 0.62f),
                    end = Offset(w * 0.35f, h * 0.77f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.22f, h * 0.77f),
                    end = Offset(w * 0.48f, h * 0.77f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                // Server tower beside monitor
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.69f, h * 0.32f),
                    size = Size(w * 0.24f, h * 0.46f),
                    cornerRadius = radius,
                    style = Stroke(width = stroke),
                )
                drawCircle(
                    color = tint,
                    radius = 1.4.dp.toPx(),
                    center = Offset(w * 0.81f, h * 0.64f),
                )
            },
    )
}

@Composable
fun PowerSymbolGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .drawBehind {
                val strokeWidth = 4.5.dp.toPx()
                val w = this.size.width
                val h = this.size.height
                val inset = strokeWidth * 1.4f
                val arcSize = Size(w - inset * 2f, h - inset * 2f)

                drawArc(
                    color = tint,
                    startAngle = -52f,
                    sweepAngle = 284f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
                drawLine(
                    color = tint,
                    start = Offset(w / 2f, inset * 0.45f),
                    end = Offset(w / 2f, h * 0.48f),
                    strokeWidth = strokeWidth,
                    cap = StrokeCap.Round,
                )
            },
    )
}

@Composable
fun WarningGlyph(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val w = this.size.width
                val h = this.size.height
                val triangle = Path().apply {
                    moveTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.88f, h * 0.82f)
                    lineTo(w * 0.12f, h * 0.82f)
                    close()
                }
                drawPath(
                    path = triangle,
                    color = tint,
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.50f, h * 0.38f),
                    end = Offset(w * 0.50f, h * 0.58f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = tint,
                    radius = 1.3.dp.toPx(),
                    center = Offset(w * 0.50f, h * 0.70f),
                )
            },
    )
}

@Composable
fun DeleteGlyph(
    tint: Color,
    description: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .iconDescription(description)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val w = this.size.width
                val h = this.size.height

                // Lid bar
                drawLine(
                    color = tint,
                    start = Offset(w * 0.18f, h * 0.27f),
                    end = Offset(w * 0.82f, h * 0.27f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                // Lid handle
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.38f, h * 0.15f),
                    size = Size(w * 0.24f, h * 0.12f),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                    style = Stroke(width = stroke),
                )
                // Bin body
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.26f, h * 0.27f),
                    size = Size(w * 0.48f, h * 0.57f),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
                // Vertical slats inside bin
                drawLine(
                    color = tint,
                    start = Offset(w * 0.42f, h * 0.41f),
                    end = Offset(w * 0.42f, h * 0.70f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.58f, h * 0.41f),
                    end = Offset(w * 0.58f, h * 0.70f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            },
    )
}

@Composable
fun EditGlyph(
    tint: Color,
    description: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .iconDescription(description)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val w = this.size.width
                val h = this.size.height

                // Diagonal pen body + tip
                val penPath = Path().apply {
                    moveTo(w * 0.18f, h * 0.82f)
                    lineTo(w * 0.22f, h * 0.62f)
                    lineTo(w * 0.68f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.32f)
                    lineTo(w * 0.38f, h * 0.78f)
                    close()
                }
                drawPath(
                    path = penPath,
                    color = tint,
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
                // Collar line near tip/eraser
                drawLine(
                    color = tint,
                    start = Offset(w * 0.58f, h * 0.26f),
                    end = Offset(w * 0.74f, h * 0.42f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            },
    )
}

@Composable
fun LogsGlyph(
    tint: Color,
    description: String?,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .iconDescription(description)
            .drawBehind {
                val stroke = 2.dp.toPx()
                val w = this.size.width
                val h = this.size.height

                // Document outline
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.18f, h * 0.14f),
                    size = Size(w * 0.64f, h * 0.72f),
                    cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
                // Three log lines inside document
                val ys = floatArrayOf(0.36f, 0.51f, 0.66f)
                for (index in ys.indices) {
                    val y = h * ys[index]
                    val endX = if (index == ys.lastIndex) w * 0.58f else w * 0.68f
                    drawLine(
                        color = tint,
                        start = Offset(w * 0.32f, y),
                        end = Offset(endX, y),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            },
    )
}

@Composable
fun PasteGlyph(
    tint: Color,
    description: String?,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
) {
    Spacer(
        modifier = modifier
            .size(size)
            .iconDescription(description)
            .drawBehind {
                val stroke = 1.8.dp.toPx()
                val w = this.size.width
                val h = this.size.height

                // Clipboard body
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.22f, h * 0.20f),
                    size = Size(w * 0.56f, h * 0.66f),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
                // Clipboard top clip
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.36f, h * 0.12f),
                    size = Size(w * 0.28f, h * 0.14f),
                    cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx()),
                    style = Stroke(width = stroke, join = StrokeJoin.Round),
                )
                // Content lines inside clipboard
                drawLine(
                    color = tint,
                    start = Offset(w * 0.34f, h * 0.46f),
                    end = Offset(w * 0.66f, h * 0.46f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = tint,
                    start = Offset(w * 0.34f, h * 0.64f),
                    end = Offset(w * 0.60f, h * 0.64f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            },
    )
}

private fun Modifier.iconDescription(description: String?): Modifier =
    if (description != null) {
        semantics { contentDescription = description }
    } else {
        this
    }
