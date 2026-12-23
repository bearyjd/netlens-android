package com.ventouxlabs.netlens.feature.wifi.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ventouxlabs.netlens.core.network.DisplayText
import com.ventouxlabs.netlens.feature.wifi.model.WifiNetwork
import kotlin.math.exp

@Composable
fun ChannelGraph(
    networks: List<WifiNetwork>,
    connectedBssid: String?,
    modifier: Modifier = Modifier,
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary
    val outlineColor = MaterialTheme.colorScheme.outline
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val textMeasurer = rememberTextMeasurer()
    val layout = remember(networks) { channelGraphLayout(networks) }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(200.dp),
    ) {
        if (layout == null) return@Canvas

        val padding = 40.dp.toPx()
        val graphWidth = size.width - padding * 2
        val graphHeight = size.height - padding * 2

        val minDbm = -100f
        val maxDbm = -30f
        val dbmRange = maxDbm - minDbm

        drawAxisLines(padding, graphWidth, graphHeight, outlineColor)
        drawChannelLabels(textMeasurer, labelColor, padding, graphWidth, graphHeight, layout)
        drawDbmLabels(
            textMeasurer, labelColor, padding, graphHeight,
            minDbm, maxDbm,
        )

        layout.curves.forEach { curve ->
            val network = curve.network
            val isConnected = network.bssid == connectedBssid
            val color = if (isConnected) primaryColor else tertiaryColor.copy(alpha = 0.6f)
            val fillColor = color.copy(alpha = if (isConnected) 0.3f else 0.15f)

            val centerX = padding + layout.fraction(curve.centre) * graphWidth
            val signalNorm = ((network.level - minDbm) / dbmRange).coerceIn(0f, 1f)
            val peakY = padding + graphHeight * (1f - signalNorm)

            val halfWidthPx = curve.width / layout.width * graphWidth / 2f

            val path = buildCurvePath(centerX, peakY, halfWidthPx, padding + graphHeight)
            drawPath(path, fillColor)
            drawPath(path, color, style = Stroke(width = 2.dp.toPx()))

            val layoutResult = textMeasurer.measure(
                channelLabel(network.ssid),
                TextStyle(fontSize = 9.sp, color = color),
            )
            drawText(
                layoutResult,
                topLeft = Offset(
                    x = centerX - layoutResult.size.width / 2f,
                    y = peakY - layoutResult.size.height - 2.dp.toPx(),
                ),
            )
        }
    }
}

/** The SSID drawn over a curve: flattened, then cut to fit. `?` stands for a hidden network. */
internal fun channelLabel(ssid: String): String {
    val name = DisplayText.flatten(ssid) ?: "?"
    if (name.codePointCount(0, name.length) <= 10) return name
    // Cut between code points: take() counts UTF-16 units and can leave half a surrogate pair.
    return name.substring(0, name.offsetByCodePoints(0, 9)) + "…"
}

private fun buildCurvePath(
    centerX: Float,
    peakY: Float,
    halfWidthPx: Float,
    baselineY: Float,
): Path {
    val path = Path()
    val steps = 40
    for (i in 0..steps) {
        val t = (i.toFloat() / steps) * 2f - 1f
        val x = centerX + t * halfWidthPx
        val gaussianY = baselineY - (baselineY - peakY) * exp((-t * t * 4f).toDouble()).toFloat()
        if (i == 0) path.moveTo(x, gaussianY) else path.lineTo(x, gaussianY)
    }
    return path
}

private fun DrawScope.drawAxisLines(
    padding: Float,
    graphWidth: Float,
    graphHeight: Float,
    color: Color,
) {
    drawLine(
        color = color,
        start = Offset(padding, padding),
        end = Offset(padding, padding + graphHeight),
        strokeWidth = 1.dp.toPx(),
    )
    drawLine(
        color = color,
        start = Offset(padding, padding + graphHeight),
        end = Offset(padding + graphWidth, padding + graphHeight),
        strokeWidth = 1.dp.toPx(),
    )
}

private fun DrawScope.drawChannelLabels(
    textMeasurer: TextMeasurer,
    color: Color,
    padding: Float,
    graphWidth: Float,
    graphHeight: Float,
    layout: ChannelGraphLayout,
) {
    // At a large font size neighbouring labels would run together, so one that has no room is left out.
    var freeFrom = Float.NEGATIVE_INFINITY
    layout.ticks.forEach { tick ->
        val x = padding + layout.fraction(tick.position) * graphWidth
        val layoutResult = textMeasurer.measure(
            "${tick.channel}",
            TextStyle(fontSize = 9.sp, color = color),
        )
        val left = x - layoutResult.size.width / 2f
        if (left < freeFrom) return@forEach
        freeFrom = left + layoutResult.size.width + 1.dp.toPx()
        drawText(layoutResult, topLeft = Offset(x = left, y = padding + graphHeight + 4.dp.toPx()))
    }
}

private fun DrawScope.drawDbmLabels(
    textMeasurer: TextMeasurer,
    color: Color,
    padding: Float,
    graphHeight: Float,
    minDbm: Float,
    maxDbm: Float,
) {
    val dbmRange = maxDbm - minDbm
    val dbmSteps = listOf(-30, -50, -70, -90)
    dbmSteps.forEach { dbm ->
        val norm = (dbm - minDbm) / dbmRange
        val y = padding + graphHeight * (1f - norm)
        val layoutResult = textMeasurer.measure(
            "$dbm",
            TextStyle(fontSize = 8.sp, color = color),
        )
        drawText(
            layoutResult,
            topLeft = Offset(
                x = padding - layoutResult.size.width - 4.dp.toPx(),
                y = y - layoutResult.size.height / 2f,
            ),
        )
    }
}
