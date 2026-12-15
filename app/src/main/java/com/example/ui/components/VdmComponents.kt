package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmoledBlack
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.MonoMetricSmall
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StrongBorder
import com.example.ui.theme.SurfaceBase
import com.example.ui.theme.SurfaceHigh
import com.example.ui.theme.SurfaceLow
import com.example.ui.theme.TrackBackground

fun categoryIcon(category: String): ImageVector = when (category.lowercase()) {
    "video" -> Icons.Outlined.Movie
    "music" -> Icons.Outlined.MusicNote
    "archives" -> Icons.Outlined.FolderZip
    "documents" -> Icons.Outlined.Description
    "images" -> Icons.Outlined.Image
    "software" -> Icons.Outlined.Android
    else -> Icons.Outlined.InsertDriveFile
}

@Composable
fun MonochromeHairlineCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    activeBorder: Boolean = false,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = if (elevated) SurfaceBase else SurfaceLow,
        border = BorderStroke(
            width = 1.dp,
            color = if (activeBorder) PureWhite else HairlineBorder
        ),
        content = content
    )
}

@Composable
fun MonochromePillTag(
    text: String,
    inverted: Boolean = false,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (inverted) PureWhite else SurfaceHigh)
            .border(1.dp, if (inverted) PureWhite else StrongBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text.uppercase(),
            style = MonoMetricSmall,
            color = if (inverted) AmoledBlack else PureWhite,
            maxLines = 1
        )
    }
}

@Composable
fun MonochromeProgressBar(
    progress: Float,
    indeterminate: Boolean = false,
    paused: Boolean = false,
    height: Dp = 2.dp,
    modifier: Modifier = Modifier
) {
    val clamped = progress.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height))
    ) {
        drawRect(color = TrackBackground, size = size)
        if (indeterminate) {
            drawRect(
                color = PureWhite.copy(alpha = 0.45f),
                topLeft = Offset(size.width * 0.2f, 0f),
                size = size.copy(width = size.width * 0.35f)
            )
        } else if (clamped > 0f) {
            drawRect(
                color = if (paused) InkMuted else PureWhite,
                size = size.copy(width = size.width * clamped)
            )
        }
    }
}

@Composable
fun SpeedTelemetryChart(
    samples: List<Long>,
    modifier: Modifier = Modifier
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AmoledBlack)
            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp, vertical = 10.dp)
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Subtle horizontal measurement grid lines
        for (i in 1..3) {
            val y = h * (i / 4f)
            drawLine(
                color = HairlineBorder,
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
        }

        val data = if (samples.size < 2) listOf(0L, 0L) else samples
        val maxVal = (data.maxOrNull() ?: 1L).coerceAtLeast(1024L).toFloat()
        val stepX = w / (data.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()

        data.forEachIndexed { index, value ->
            val x = index * stepX
            val normalized = (value.toFloat() / maxVal).coerceIn(0f, 1f)
            val y = h - (normalized * (h - 6f)) - 3f
            if (index == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    PureWhite.copy(alpha = 0.22f),
                    PureWhite.copy(alpha = 0.0f)
                )
            )
        )
        drawPath(
            path = linePath,
            color = PureWhite,
            style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun MonochromeEmptyStateArt(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {}
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        // Minimalist Swiss geometric vector emblem
        Canvas(modifier = Modifier.size(72.dp)) {
            val cx = size.width / 2f
            val stroke = Stroke(width = 3f, cap = StrokeCap.Square)
            drawRect(
                color = HairlineBorder,
                topLeft = Offset(4f, 4f),
                size = size.copy(width = size.width - 8f, height = size.height - 8f),
                style = stroke
            )
            // Segmented downward velocity lines
            drawLine(PureWhite, Offset(cx, size.height * 0.2f), Offset(cx, size.height * 0.62f), strokeWidth = 4f)
            drawLine(PureWhite, Offset(cx - 14f, size.height * 0.48f), Offset(cx, size.height * 0.64f), strokeWidth = 4f)
            drawLine(PureWhite, Offset(cx + 14f, size.height * 0.48f), Offset(cx, size.height * 0.64f), strokeWidth = 4f)
            drawLine(InkMuted, Offset(size.width * 0.26f, size.height * 0.76f), Offset(size.width * 0.74f, size.height * 0.76f), strokeWidth = 3f)
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = PureWhite
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = InkSecondary
        )
        Spacer(Modifier.height(20.dp))
        actions()
    }
}

@Composable
fun SectionHeaderLabel(
    text: String,
    trailing: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = text.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = InkMuted
        )
        trailing()
    }
}
