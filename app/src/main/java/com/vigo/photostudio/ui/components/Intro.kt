package com.vigo.photostudio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vigo.photostudio.ui.theme.VigoColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private val EaseOutBack = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

/**
 * Hiệu ứng mở app (~1.6 s): viền khung ảnh thẻ tự vẽ, đầu và vai bật lên,
 * chữ VIGO trượt vào, sau đó cả lớp phóng nhẹ và mờ dần để lộ trang chủ.
 * Chạm để bỏ qua. Tự bỏ qua khi hệ thống tắt hiệu ứng chuyển động.
 */
@Composable
fun IntroOverlay(onReveal: () -> Unit = {}, onFinished: () -> Unit) {
    val frame = remember { Animatable(0f) }
    val portrait = remember { Animatable(0f) }
    val title = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { frame.animateTo(1f, tween(620, easing = FastOutSlowInEasing)) }
            launch { portrait.animateTo(1f, tween(520, delayMillis = 360, easing = EaseOutBack)) }
            launch { title.animateTo(1f, tween(480, delayMillis = 600, easing = LinearOutSlowInEasing)) }
        }
        kotlinx.coroutines.delay(260)
        onReveal()
        exit.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        Modifier
            .fillMaxSize()
            .testTag("intro")
            .graphicsLayer {
                alpha = 1f - exit.value
                val s = 1f + 0.08f * exit.value
                scaleX = s; scaleY = s
            }
            .background(VigoColors.Background)
            .pointerInput(Unit) { detectTapAnywhere { onReveal(); onFinished() } },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(132.dp)) {
                val w = size.width * 0.66f
                val h = size.height * 0.84f
                val left = (size.width - w) / 2f
                val top = (size.height - h) / 2f
                val r = w * 0.16f
                val stroke = size.minDimension * 0.045f

                // Nền thẻ hiện dần theo tiến độ vẽ viền
                drawRoundRect(
                    VigoColors.Primary.copy(alpha = 0.14f * frame.value),
                    Offset(left, top), Size(w, h), CornerRadius(r, r),
                )
                // Viền khung tự vẽ
                val path = Path().apply {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(left, top, left + w, top + h, CornerRadius(r, r)))
                }
                val pm = PathMeasure().apply { setPath(path, false) }
                val seg = Path()
                pm.getSegment(0f, pm.length * frame.value, seg, true)
                drawPath(seg, VigoColors.Primary, style = Stroke(stroke, cap = StrokeCap.Round))

                // Đầu + vai bật lên
                val p = portrait.value
                if (p > 0f) {
                    val cx = size.width / 2f
                    val headR = w * 0.17f * p
                    val headY = top + h * 0.38f
                    drawCircle(VigoColors.Primary, headR, Offset(cx, headY))
                    val shoulderW = w * 0.66f * p
                    val shoulderTop = top + h * 0.62f + (1f - p) * h * 0.1f
                    drawRoundRect(
                        VigoColors.Primary,
                        Offset(cx - shoulderW / 2f, shoulderTop),
                        Size(shoulderW, (top + h - stroke * 1.6f) - shoulderTop),
                        CornerRadius(shoulderW / 2f, shoulderW / 2f),
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "VIGO",
                fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 6.sp, color = VigoColors.Text,
                modifier = Modifier.graphicsLayer {
                    alpha = title.value
                    translationY = (1f - title.value) * 24.dp.toPx()
                },
            )
            Text(
                "PHOTO STUDIO",
                style = MaterialTheme.typography.labelLarge, letterSpacing = 4.sp, color = VigoColors.Primary,
                modifier = Modifier.graphicsLayer {
                    alpha = (title.value * 1.4f - 0.4f).coerceIn(0f, 1f)
                    translationY = (1f - title.value) * 36.dp.toPx()
                },
            )
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.detectTapAnywhere(onTap: () -> Unit) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent()
            if (e.changes.any { it.pressed }) {
                e.changes.forEach { it.consume() }
                onTap()
                return@awaitPointerEventScope
            }
        }
    }
}
