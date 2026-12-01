package com.vigo.photostudio.ui.components

import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vigo.photostudio.ui.theme.VigoColors

/** Rung phản hồi nhẹ; tự bỏ qua nếu người dùng tắt rung chạm trong hệ thống. */
object Haptics {
    fun tap(view: View) {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun confirm(view: View) {
        val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS
        view.performHapticFeedback(type)
    }

    fun reject(view: View) {
        val type = if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        view.performHapticFeedback(type)
    }
}

/** Người dùng (hoặc môi trường test) đã tắt hiệu ứng chuyển động của hệ thống. */
@Composable
fun animationsDisabled(): Boolean {
    val context = LocalContext.current
    return remember {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
}

/** Co nhẹ khi nhấn, bật lại bằng lò xo. */
fun Modifier.pressScale(interaction: InteractionSource, pressedScale: Float = 0.95f): Modifier = composed {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Nhấn được, có hiệu ứng co giãn + rung nhẹ. */
fun Modifier.bouncyClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    this
        .pressScale(interaction)
        .clickable(interaction, LocalIndication.current, enabled = enabled) {
            Haptics.tap(view)
            onClick()
        }
}

/** Nút chính có co giãn và rung phản hồi. */
@Composable
fun VigoButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    outlined: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val view = LocalView.current
    val click = { Haptics.tap(view); onClick() }
    val content: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, maxLines = 1)
        }
    }
    if (outlined) {
        OutlinedButton(click, modifier.pressScale(interaction), enabled = enabled, interactionSource = interaction) { content() }
    } else {
        Button(click, modifier.pressScale(interaction), enabled = enabled, interactionSource = interaction) { content() }
    }
}

/**
 * Xuất hiện lần lượt: mờ → rõ, trượt lên, phóng nhẹ; trễ theo [index].
 * Ẩn cho tới khi [start] = true; [skip] = true thì hiện ngay (đã chạy rồi / tắt hiệu ứng).
 */
fun Modifier.staggeredEntrance(index: Int, start: Boolean = true, skip: Boolean = false, distance: Dp = 22.dp): Modifier = composed {
    val progress = remember { Animatable(if (skip) 1f else 0f) }
    LaunchedEffect(start, skip) {
        if (skip) progress.snapTo(1f)
        else if (start) progress.animateTo(1f, tween(durationMillis = 460, delayMillis = 55 * index, easing = FastOutSlowInEasing))
    }
    graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * distance.toPx()
        val sc = 0.94f + 0.06f * p
        scaleX = sc; scaleY = sc
    }
}

/** Vòng tròn + dấu tick tự vẽ — dùng khi xuất ảnh thành công. */
@Composable
fun SuccessCheck(modifier: Modifier = Modifier, color: Color = VigoColors.Success) {
    // Tắt hiệu ứng hệ thống → hiện ngay dấu tick hoàn chỉnh
    val still = animationsDisabled()
    val ring = remember { Animatable(if (still) 1f else 0f) }
    val tick = remember { Animatable(if (still) 1f else 0f) }
    val pop = remember { Animatable(if (still) 1f else 0.6f) }
    LaunchedEffect(Unit) {
        if (!still) pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow))
    }
    LaunchedEffect(Unit) {
        if (still) return@LaunchedEffect
        ring.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        tick.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
    }
    Canvas(modifier.size(72.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
        val stroke = size.minDimension * 0.08f
        drawCircle(color.copy(alpha = 0.12f))
        drawArc(
            color, startAngle = -90f, sweepAngle = 360f * ring.value, useCenter = false,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )
        val path = Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.68f)
            lineTo(size.width * 0.73f, size.height * 0.36f)
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val partial = Path()
        measure.getSegment(0f, measure.length * tick.value, partial, true)
        drawPath(partial, color, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}
