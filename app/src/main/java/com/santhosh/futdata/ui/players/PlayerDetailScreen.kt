package com.santhosh.futdata.ui.players

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.ui.model.ActivityHeatmapUiModel
import com.santhosh.futdata.ui.model.KeyPassArrow
import com.santhosh.futdata.ui.model.MatchUiModel
import com.santhosh.futdata.ui.model.PlayerUiModel
import com.santhosh.futdata.ui.theme.GoalGold
import com.santhosh.futdata.ui.theme.LimeAccent
import com.santhosh.futdata.ui.theme.MissGreyLight
import com.santhosh.futdata.ui.theme.PitchGreenContainerDark
import com.santhosh.futdata.ui.viewmodel.FutDataViewModel
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private val CardShape = RoundedCornerShape(16.dp)
private const val PITCH_LENGTH = 120f
private const val PITCH_WIDTH = 80f
private const val HALF_PITCH_START = 60f
private const val MIN_SHOT_RADIUS_DP = 6f
private const val HEATMAP_COLS = 12
private const val HEATMAP_ROWS = 8

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerDetailScreen(
    viewModel: FutDataViewModel,
    playerId: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val players by viewModel.players.collectAsState()
    val allShots by viewModel.shots.collectAsState()
    val matches by viewModel.matches.collectAsState()
    val player = players.find { it.id == playerId }

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = { Text(player?.name ?: "Player") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        if (player == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                Text(
                    text = "Player not found",
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            val shots = allShots.filter { it.playerName == player.name }
            val xgPerShot = if (shots.isEmpty()) 0.0 else player.totalXg / shots.size
            val keyPassArrows by remember(player.name) { viewModel.keyPassArrows(player.name) }
                .collectAsState(initial = emptyList())
            val activityHeatmap by remember(player.name) { viewModel.activityHeatmap(player.name) }
                .collectAsState(initial = null)
            val luckSentence by remember(player.name) { viewModel.playerLuck(player.name) }
                .collectAsState(initial = null)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { PlayerHeaderCard(player) }
                item { PlayerStatRow(player, xgPerShot) }
                item { PlayerChanceCreationCard(player, keyPassArrows) }
                item { PlayerActivityHeatmapCard(activityHeatmap) }
                item { PlayerShotMapCard(shots, matches) }
                item { PlayerInsightCard(player, luckSentence) }
            }
        }
    }
}

@Composable
private fun PlayerHeaderCard(player: PlayerUiModel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(
                text = player.name,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = player.team,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlayerStatRow(player: PlayerUiModel, xgPerShot: Double) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            BigStat(label = "Shots", value = player.shots.toString())
            BigStat(label = "Goals", value = player.goals.toString())
            BigStat(label = "xG", value = "%.2f".format(player.totalXg))
            BigStat(label = "xG/Shot", value = "%.2f".format(xgPerShot))
        }
    }
}

@Composable
private fun BigStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = LimeAccent)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PlayerChanceCreationCard(player: PlayerUiModel, arrows: List<KeyPassArrow>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Chance creation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            if (player.isManualOnly) {
                Text(
                    text = "Not available for manually logged matches",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    BigStat(label = "Key passes", value = player.keyPasses.toString())
                    BigStat(label = "Assists", value = player.assists.toString())
                    BigStat(label = "xA", value = "%.2f".format(player.totalXa))
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (arrows.isEmpty()) {
                    Text(
                        text = "No key passes in these matches",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp)
                    )
                } else {
                    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(PITCH_WIDTH / (PITCH_LENGTH - HALF_PITCH_START))
                            .clipToBounds()
                    ) {
                        drawHalfPitchLines(lineColor)
                        val scale = size.width / PITCH_WIDTH
                        arrows.forEach { arrow ->
                            // A key pass can start in the player's own half (off this half-pitch
                            // map); draw it starting from the halfway line instead.
                            val clampedStartX = arrow.startX.coerceAtLeast(HALF_PITCH_START)
                            val start = Offset(arrow.startY * scale, (PITCH_LENGTH - clampedStartX) * scale)
                            val end = Offset(arrow.endY * scale, (PITCH_LENGTH - arrow.endX) * scale)
                            val color = if (arrow.ledToGoal) LimeAccent else MissGreyLight
                            drawArrow(start, end, color)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        LegendDot(color = LimeAccent, label = "Led to goal")
                        LegendDot(color = MissGreyLight, label = "No goal")
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawArrow(start: Offset, end: Offset, color: Color) {
    drawLine(color = color, start = start, end = end, strokeWidth = 2.dp.toPx())

    val arrowLength = 8.dp.toPx()
    val arrowAngle = Math.toRadians(25.0)
    val angle = atan2((end.y - start.y).toDouble(), (end.x - start.x).toDouble())
    val leftWing = Offset(
        x = end.x - (arrowLength * cos(angle - arrowAngle)).toFloat(),
        y = end.y - (arrowLength * sin(angle - arrowAngle)).toFloat()
    )
    val rightWing = Offset(
        x = end.x - (arrowLength * cos(angle + arrowAngle)).toFloat(),
        y = end.y - (arrowLength * sin(angle + arrowAngle)).toFloat()
    )
    val arrowHead = Path().apply {
        moveTo(end.x, end.y)
        lineTo(leftWing.x, leftWing.y)
        lineTo(rightWing.x, rightWing.y)
        close()
    }
    drawPath(path = arrowHead, color = color)
}

@Composable
private fun PlayerActivityHeatmapCard(heatmap: ActivityHeatmapUiModel?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Activity heatmap", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            when (heatmap) {
                null -> Unit
                ActivityHeatmapUiModel.ManualMatch -> {
                    Text(
                        text = "Not available for manually logged matches.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ActivityHeatmapUiModel.NoEventData -> {
                    Text(
                        text = "Re-import this match to see the heatmap.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is ActivityHeatmapUiModel.Available -> {
                    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                    val textMeasurer = rememberTextMeasurer()
                    val maxCount = (heatmap.counts.flatten().maxOrNull() ?: 0).coerceAtLeast(1)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(PITCH_LENGTH / PITCH_WIDTH)
                            .clipToBounds()
                    ) {
                        val cellWidthPx = size.width / HEATMAP_COLS
                        val cellHeightPx = size.height / HEATMAP_ROWS
                        for (col in 0 until HEATMAP_COLS) {
                            for (row in 0 until HEATMAP_ROWS) {
                                val count = heatmap.counts[col][row]
                                if (count <= 0) continue
                                val fraction = (count.toFloat() / maxCount).coerceIn(0f, 1f)
                                val cellColor = lerp(PitchGreenContainerDark, LimeAccent, fraction)
                                    .copy(alpha = fraction)
                                drawRect(
                                    color = cellColor,
                                    topLeft = Offset(col * cellWidthPx, row * cellHeightPx),
                                    size = Size(cellWidthPx, cellHeightPx)
                                )
                            }
                        }
                        drawFullPitchLines(lineColor)

                        val arrowLabel = textMeasurer.measure(
                            text = "Attacking →",
                            style = TextStyle(color = lineColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        )
                        drawText(textLayoutResult = arrowLabel, topLeft = Offset(6.dp.toPx(), 6.dp.toPx()))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = heatmap.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawFullPitchLines(color: Color) {
    val sx = size.width / PITCH_LENGTH
    val sy = size.height / PITCH_WIDTH
    val stroke = 1.5.dp.toPx()
    fun pt(x: Float, y: Float) = Offset(x * sx, y * sy)

    drawRect(color = color, topLeft = Offset.Zero, size = size, style = Stroke(stroke))
    drawLine(color, pt(PITCH_LENGTH / 2, 0f), pt(PITCH_LENGTH / 2, PITCH_WIDTH), strokeWidth = stroke)
    drawCircle(color, radius = 9.15f * sx, center = pt(PITCH_LENGTH / 2, PITCH_WIDTH / 2), style = Stroke(stroke))
    drawRect(color, topLeft = pt(0f, 18f), size = Size(18f * sx, 44f * sy), style = Stroke(stroke))
    drawRect(color, topLeft = pt(102f, 18f), size = Size(18f * sx, 44f * sy), style = Stroke(stroke))
    drawRect(color, topLeft = pt(0f, 30f), size = Size(6f * sx, 20f * sy), style = Stroke(stroke))
    drawRect(color, topLeft = pt(114f, 30f), size = Size(6f * sx, 20f * sy), style = Stroke(stroke))
}

@Composable
private fun PlayerShotMapCard(shots: List<Shot>, matches: List<MatchUiModel>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Shot Map", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            if (shots.isEmpty()) {
                EmptyHalfPitch()
            } else {
                val homeTeamByMatch = matches.associate { it.id to it.homeTeam }
                val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                val missColor = MissGreyLight
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(PITCH_WIDTH / (PITCH_LENGTH - HALF_PITCH_START))
                        .clipToBounds()
                ) {
                    drawHalfPitchLines(lineColor)
                    val scale = size.width / PITCH_WIDTH
                    shots.forEach { shot ->
                        val xg = shot.myXg ?: 0f
                        val radius = MIN_SHOT_RADIUS_DP.dp.toPx() + 16.dp.toPx() * sqrt(xg.coerceAtLeast(0f))
                        val center = Offset(shot.y * scale, (PITCH_LENGTH - shot.x) * scale)
                        val isHome = homeTeamByMatch[shot.matchId] == shot.team
                        val outlineColor = if (isHome) LimeAccent else GoalGold
                        drawCircle(
                            color = (if (shot.isGoal) LimeAccent else missColor).copy(alpha = 0.8f),
                            radius = radius,
                            center = center
                        )
                        drawCircle(
                            color = outlineColor,
                            radius = radius,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendDot(color = LimeAccent, label = "Goal")
                    LegendDot(color = missColor, label = "Miss")
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Bigger circle = better chance.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontStyle = FontStyle.Italic
                )
            }
        }
    }
}

private fun DrawScope.drawHalfPitchLines(color: Color) {
    val scale = size.width / PITCH_WIDTH
    val stroke = 1.5.dp.toPx()

    drawRect(color = color, topLeft = Offset.Zero, size = size, style = Stroke(stroke))
    drawRect(
        color = color,
        topLeft = Offset(18f * scale, 0f),
        size = Size(44f * scale, 18f * scale),
        style = Stroke(stroke)
    )
    drawRect(
        color = color,
        topLeft = Offset(30f * scale, 0f),
        size = Size(20f * scale, 6f * scale),
        style = Stroke(stroke)
    )
    drawLine(
        color = color,
        start = Offset(36f * scale, 0f),
        end = Offset(44f * scale, 0f),
        strokeWidth = stroke * 2
    )
    val centerX = 40f * scale
    val centerY = size.height
    val radius = 9.15f * scale
    drawArc(
        color = color,
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(centerX - radius, centerY - radius),
        size = Size(radius * 2, radius * 2),
        style = Stroke(stroke)
    )
}

@Composable
private fun EmptyHalfPitch() {
    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(PITCH_WIDTH / (PITCH_LENGTH - HALF_PITCH_START))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawHalfPitchLines(lineColor) }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No shots recorded for this player yet",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp)
            )
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(color = color, shape = CircleShape))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PlayerInsightCard(player: PlayerUiModel, luckSentence: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            val goalWord = if (player.goals == 1) "goal" else "goals"
            Text(
                text = "${player.goals} $goalWord from %.1f xG".format(player.totalXg),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            if (luckSentence != null) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = luckSentence,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontStyle = FontStyle.Italic
                )
            }
        }
    }
}
