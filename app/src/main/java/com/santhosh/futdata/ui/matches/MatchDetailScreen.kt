package com.santhosh.futdata.ui.matches

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.ui.model.DeservedResultUiModel
import com.santhosh.futdata.ui.model.MatchSummaryUiModel
import com.santhosh.futdata.ui.model.MatchUiModel
import com.santhosh.futdata.ui.model.PassNetworkEdge
import com.santhosh.futdata.ui.model.PassNetworkNode
import com.santhosh.futdata.ui.model.PassNetworkTeam
import com.santhosh.futdata.ui.model.PassNetworkUiModel
import com.santhosh.futdata.ui.model.TeamStatRow
import com.santhosh.futdata.ui.model.TeamStatsUiModel
import com.santhosh.futdata.ui.theme.GoalGold
import com.santhosh.futdata.ui.theme.LimeAccent
import com.santhosh.futdata.ui.theme.MissGrey
import com.santhosh.futdata.ui.theme.MissGreyLight
import com.santhosh.futdata.ui.viewmodel.FutDataViewModel
import kotlin.math.max
import kotlin.math.sqrt

private val CardShape = RoundedCornerShape(16.dp)
private const val PITCH_LENGTH = 120f
private const val PITCH_WIDTH = 80f
private const val MIN_SHOT_RADIUS_DP = 6f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchDetailScreen(
    viewModel: FutDataViewModel,
    matchId: Long,
    onBack: () -> Unit,
    onAddShots: (Long) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val matches by viewModel.matches.collectAsState()
    val allShots by viewModel.shots.collectAsState()
    val match = matches.find { it.id == matchId }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete this match?") },
            text = { Text("This removes the match, its shots and its players. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteMatch(matchId)
                    onBack()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = { Text(match?.let { "${it.homeTeam} vs ${it.awayTeam}" } ?: "Match") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        if (match == null) {
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                Text(
                    text = "Match not found",
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(16.dp)
                )
            }
        } else {
            val homeShots = allShots.filter { it.matchId == matchId && it.team == match.homeTeam }
            val awayShots = allShots.filter { it.matchId == matchId && it.team == match.awayTeam }
            val homeXg = homeShots.sumOf { (it.myXg ?: 0f).toDouble() }
            val awayXg = awayShots.sumOf { (it.myXg ?: 0f).toDouble() }
            val teamStats by remember(matchId) { viewModel.teamStats(matchId) }.collectAsState(initial = null)
            val passNetwork by remember(matchId) { viewModel.passNetwork(matchId) }.collectAsState(initial = null)
            val matchSummary by remember(matchId) { viewModel.matchSummary(matchId) }.collectAsState(initial = null)
            val deservedResult by remember(matchId) { viewModel.deservedResult(matchId) }.collectAsState(initial = null)
            val matchLuck by remember(matchId) { viewModel.matchLuck(matchId) }.collectAsState(initial = null)

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item { MatchHeaderCard(match = match, homeXg = homeXg, awayXg = awayXg) }
                item { MatchSummaryCard(summary = matchSummary) }
                item { DeservedResultCard(deservedResult = deservedResult, teamLuck = matchLuck) }
                item { ShotMapCard(match = match, homeShots = homeShots, awayShots = awayShots) }
                item { XgTimelineCard(match = match, homeShots = homeShots, awayShots = awayShots) }
                item {
                    StatComparisonCard(
                        match = match,
                        homeShots = homeShots,
                        awayShots = awayShots,
                        homeXg = homeXg,
                        awayXg = awayXg
                    )
                }
                item { TeamStatsCard(teamStats = teamStats) }
                item { PassNetworkCard(match = match, passNetwork = passNetwork) }
                if (match.source == "manual") {
                    item {
                        Button(
                            onClick = { onAddShots(matchId) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Add shots")
                        }
                    }
                    item {
                        OutlinedButton(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Delete match")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchHeaderCard(match: MatchUiModel, homeXg: Double, awayXg: Double) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = match.homeTeam,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.Center) {
                    Text(
                        text = "${match.homeScore}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = LimeAccent
                    )
                    Text(
                        text = " - ",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${match.awayScore}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = GoalGold
                    )
                }
                Text(
                    text = match.awayTeam,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "%.2f xG".format(homeXg),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = LimeAccent,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "%.2f xG".format(awayXg),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = GoalGold,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun MatchSummaryCard(summary: MatchSummaryUiModel?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Match summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            when (summary) {
                null -> Unit
                MatchSummaryUiModel.NoShots -> {
                    Text(
                        text = "No shots recorded for this match yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is MatchSummaryUiModel.Available -> {
                    summary.sentences.forEachIndexed { index, sentence ->
                        if (index > 0) Spacer(modifier = Modifier.height(8.dp))
                        Text(text = "•  $sentence", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun DeservedResultCard(deservedResult: DeservedResultUiModel?, teamLuck: List<Pair<String, String>>?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Deserved result", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            when (deservedResult) {
                null -> Unit
                DeservedResultUiModel.NoShots -> {
                    Text(
                        text = "No shots recorded for this match yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is DeservedResultUiModel.Available -> {
                    DeservedResultBar(deservedResult)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(text = deservedResult.sentence, style = MaterialTheme.typography.bodyMedium)
                    teamLuck?.forEach { (team, sentence) ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "$team: $sentence",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeservedResultBar(result: DeservedResultUiModel.Available) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(5.dp))
    ) {
        val homeWidth = size.width * (result.homeWinPct / 100.0).toFloat()
        val drawWidth = size.width * (result.drawPct / 100.0).toFloat()
        drawRect(color = LimeAccent, size = Size(homeWidth, size.height))
        drawRect(color = MissGrey, topLeft = Offset(homeWidth, 0f), size = Size(drawWidth, size.height))
        drawRect(
            color = GoalGold,
            topLeft = Offset(homeWidth + drawWidth, 0f),
            size = Size(size.width - homeWidth - drawWidth, size.height)
        )
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = "${"%.0f".format(result.homeWinPct)}% ${result.homeTeam}",
            style = MaterialTheme.typography.bodySmall,
            color = LimeAccent
        )
        Text(
            text = "${"%.0f".format(result.drawPct)}% draw",
            style = MaterialTheme.typography.bodySmall,
            color = MissGrey
        )
        Text(
            text = "${"%.0f".format(result.awayWinPct)}% ${result.awayTeam}",
            style = MaterialTheme.typography.bodySmall,
            color = GoalGold
        )
    }
}

private data class PlottedShot(val x: Float, val y: Float, val isGoal: Boolean, val xg: Float, val isHome: Boolean)

private fun List<Shot>.toPlotted(flip: Boolean, isHome: Boolean): List<PlottedShot> = map { shot ->
    val xg = shot.myXg ?: 0f
    if (flip) {
        PlottedShot(PITCH_LENGTH - shot.x, PITCH_WIDTH - shot.y, shot.isGoal, xg, isHome)
    } else {
        PlottedShot(shot.x, shot.y, shot.isGoal, xg, isHome)
    }
}

@Composable
private fun ShotMapCard(match: MatchUiModel, homeShots: List<Shot>, awayShots: List<Shot>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Shot Map", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            if (homeShots.isEmpty() && awayShots.isEmpty()) {
                EmptyPitch()
            } else {
                val plotted = homeShots.toPlotted(flip = false, isHome = true) +
                    awayShots.toPlotted(flip = true, isHome = false)
                val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                val missColor = MissGreyLight
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(PITCH_LENGTH / PITCH_WIDTH)
                ) {
                    drawPitchLines(lineColor)
                    val sx = size.width / PITCH_LENGTH
                    val sy = size.height / PITCH_WIDTH
                    plotted.forEach { shot ->
                        val radius = MIN_SHOT_RADIUS_DP.dp.toPx() + 16.dp.toPx() * sqrt(shot.xg.coerceAtLeast(0f))
                        val center = Offset(shot.x * sx, shot.y * sy)
                        val outlineColor = if (shot.isHome) LimeAccent else GoalGold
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
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendRing(color = LimeAccent, label = match.homeTeam)
                    LegendRing(color = GoalGold, label = match.awayTeam)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Outline colour shows the team.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontStyle = FontStyle.Italic
                )
            }
        }
    }
}

private fun DrawScope.drawPitchLines(color: Color) {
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
private fun EmptyPitch() {
    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f)
    Box(modifier = Modifier.fillMaxWidth().aspectRatio(PITCH_LENGTH / PITCH_WIDTH)) {
        Canvas(modifier = Modifier.fillMaxSize()) { drawPitchLines(lineColor) }
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No shots recorded for this match yet",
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
private fun LegendRing(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).border(width = 1.5.dp, color = color, shape = CircleShape))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun cumulativeSteps(shots: List<Shot>, maxMinute: Float): List<Offset> {
    val sorted = shots.sortedBy { it.minute }
    val points = mutableListOf(Offset(0f, 0f))
    var cumulative = 0f
    for (shot in sorted) {
        points += Offset(shot.minute.toFloat(), cumulative)
        cumulative += shot.myXg ?: 0f
        points += Offset(shot.minute.toFloat(), cumulative)
    }
    points += Offset(maxMinute, cumulative)
    return points
}

private fun goalMarkers(shots: List<Shot>): List<Offset> {
    val sorted = shots.sortedBy { it.minute }
    var cumulative = 0f
    val markers = mutableListOf<Offset>()
    for (shot in sorted) {
        cumulative += shot.myXg ?: 0f
        if (shot.isGoal) markers += Offset(shot.minute.toFloat(), cumulative)
    }
    return markers
}

@Composable
private fun XgTimelineCard(match: MatchUiModel, homeShots: List<Shot>, awayShots: List<Shot>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Cumulative xG", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))

            if (homeShots.isEmpty() && awayShots.isEmpty()) {
                Text(
                    text = "No shots recorded for this match yet",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp)
                )
            } else {
                val maxMinute = max(90, (homeShots + awayShots).maxOfOrNull { it.minute } ?: 90).toFloat()
                val homeSteps = cumulativeSteps(homeShots, maxMinute)
                val awaySteps = cumulativeSteps(awayShots, maxMinute)
                val maxCum = max(
                    homeSteps.maxOf { it.y },
                    awaySteps.maxOf { it.y }
                ).coerceAtLeast(0.1f)
                val homeGoals = goalMarkers(homeShots)
                val awayGoals = goalMarkers(awayShots)
                val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)

                Canvas(modifier = Modifier.fillMaxWidth().height(180.dp)) {
                    fun mapPoint(p: Offset) = Offset(
                        p.x / maxMinute * size.width,
                        size.height - (p.y / maxCum * size.height)
                    )

                    drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                    val halfX = 45f / maxMinute * size.width
                    drawLine(gridColor, Offset(halfX, 0f), Offset(halfX, size.height), strokeWidth = 1.dp.toPx())

                    fun drawStepLine(points: List<Offset>, color: Color) {
                        val path = Path()
                        points.forEachIndexed { index, p ->
                            val mapped = mapPoint(p)
                            if (index == 0) path.moveTo(mapped.x, mapped.y) else path.lineTo(mapped.x, mapped.y)
                        }
                        drawPath(path, color = color, style = Stroke(width = 2.5.dp.toPx()))
                    }

                    drawStepLine(homeSteps, LimeAccent)
                    drawStepLine(awaySteps, GoalGold)

                    homeGoals.forEach { drawCircle(LimeAccent, radius = 5.dp.toPx(), center = mapPoint(it)) }
                    awayGoals.forEach { drawCircle(GoalGold, radius = 5.dp.toPx(), center = mapPoint(it)) }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendDot(color = LimeAccent, label = match.homeTeam)
                    LegendDot(color = GoalGold, label = match.awayTeam)
                }
            }
        }
    }
}

@Composable
private fun StatComparisonCard(
    match: MatchUiModel,
    homeShots: List<Shot>,
    awayShots: List<Shot>,
    homeXg: Double,
    awayXg: Double
) {
    val homeGoals = homeShots.count { it.isGoal }
    val awayGoals = awayShots.count { it.isGoal }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Stat Comparison", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            TeamStatRowView(
                TeamStatRow.SplitBar(
                    label = "Shots",
                    homeValue = homeShots.size.toString(),
                    awayValue = awayShots.size.toString(),
                    homeFraction = splitFraction(homeShots.size.toDouble(), awayShots.size.toDouble())
                )
            )
            TeamStatRowView(
                TeamStatRow.SplitBar(
                    label = "Goals",
                    homeValue = homeGoals.toString(),
                    awayValue = awayGoals.toString(),
                    homeFraction = splitFraction(homeGoals.toDouble(), awayGoals.toDouble())
                )
            )
            TeamStatRowView(
                TeamStatRow.SplitBar(
                    label = "xG",
                    homeValue = "%.2f".format(homeXg),
                    awayValue = "%.2f".format(awayXg),
                    homeFraction = splitFraction(homeXg, awayXg)
                )
            )
        }
    }
}

private fun splitFraction(home: Double, away: Double): Float =
    if (home + away <= 0.0) 0.5f else (home / (home + away)).toFloat()

@Composable
private fun TeamStatsCard(teamStats: TeamStatsUiModel?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Team stats", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            when (teamStats) {
                null -> Unit
                TeamStatsUiModel.ManualMatch -> {
                    Text(
                        text = "Not available for manually logged matches.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TeamStatsUiModel.NoEventData -> {
                    Text(
                        text = "Re-import this match to see team stats.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is TeamStatsUiModel.Available -> {
                    teamStats.rows.forEach { row ->
                        TeamStatRowView(row)
                    }
                }
            }
        }
    }
}

@Composable
private fun TeamStatRowView(row: TeamStatRow) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = row.homeValue,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = LimeAccent,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = row.label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = row.awayValue,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = GoalGold,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        when (row) {
            is TeamStatRow.SplitBar -> {
                val homeFraction = row.homeFraction.coerceIn(0.05f, 0.95f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                ) {
                    val homeWidth = size.width * homeFraction
                    drawRect(color = LimeAccent, size = Size(homeWidth, size.height))
                    drawRect(color = GoalGold, topLeft = Offset(homeWidth, 0f), size = Size(size.width - homeWidth, size.height))
                }
            }
            is TeamStatRow.DualBar -> {
                val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.15f)
                SingleFillBar(fraction = row.homeFraction, fillColor = LimeAccent, trackColor = trackColor)
                Spacer(modifier = Modifier.height(3.dp))
                SingleFillBar(fraction = row.awayFraction, fillColor = GoalGold, trackColor = trackColor)
            }
        }
    }
}

/** One full-width bar filled from 0 to `fraction` (each team's own share of 100%, independent of the other). */
@Composable
private fun SingleFillBar(fraction: Float, fillColor: Color, trackColor: Color) {
    val clamped = fraction.coerceIn(0f, 1f)
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(RoundedCornerShape(3.dp))
    ) {
        drawRect(color = trackColor, size = size)
        drawRect(color = fillColor, size = Size(size.width * clamped, size.height))
    }
}

private enum class PassNetworkSide { HOME, AWAY }
private const val PASS_NODE_MIN_RADIUS_DP = 9f
private const val PASS_NODE_MAX_EXTRA_RADIUS_DP = 5f
private const val PASS_NODE_FILL_ALPHA = 0.85f
private const val PASS_EDGE_MIN_WIDTH_DP = 1.5f
private const val PASS_EDGE_MAX_EXTRA_WIDTH_DP = 2.5f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PassNetworkCard(match: MatchUiModel, passNetwork: PassNetworkUiModel?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Pass network", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(12.dp))
            when (passNetwork) {
                null -> Unit
                PassNetworkUiModel.ManualMatch -> {
                    Text(
                        text = "Not available for manually logged matches.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PassNetworkUiModel.NoEventData -> {
                    Text(
                        text = "Re-import this match to see the pass network.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                is PassNetworkUiModel.Available -> {
                    var side by remember(match.id) { mutableStateOf(PassNetworkSide.HOME) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = side == PassNetworkSide.HOME,
                            onClick = { side = PassNetworkSide.HOME },
                            label = { Text(match.homeTeam) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LimeAccent,
                                selectedLabelColor = Color.Black
                            )
                        )
                        FilterChip(
                            selected = side == PassNetworkSide.AWAY,
                            onClick = { side = PassNetworkSide.AWAY },
                            label = { Text(match.awayTeam) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = GoalGold,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    val team = if (side == PassNetworkSide.HOME) passNetwork.home else passNetwork.away
                    val teamColor = if (side == PassNetworkSide.HOME) LimeAccent else GoalGold
                    if (team.nodes.isEmpty()) {
                        Text(
                            text = "No completed passes recorded for this team.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        PassNetworkSection(team = team, teamColor = teamColor)
                    }
                }
            }
        }
    }
}

private data class PassNetworkScreenNode(val node: PassNetworkNode, val center: Offset, val radiusPx: Float)

@Composable
private fun PassNetworkSection(team: PassNetworkTeam, teamColor: Color) {
    var selectedRank by remember(team) { mutableStateOf<Int?>(null) }
    PassNetworkPitch(
        team = team,
        teamColor = teamColor,
        selectedRank = selectedRank,
        onNodeTap = { rank -> selectedRank = if (selectedRank == rank) null else rank }
    )
    Spacer(modifier = Modifier.height(8.dp))
    PassNetworkLegend(team = team, teamColor = teamColor, selectedRank = selectedRank)
}

@Composable
private fun PassNetworkPitch(
    team: PassNetworkTeam,
    teamColor: Color,
    selectedRank: Int?,
    onNodeTap: (Int) -> Unit
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val lineColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
    val textMeasurer = rememberTextMeasurer()
    val maxInvolvement = team.nodes.maxOf { it.involvement }
    val maxEdgeCount = team.edges.maxOfOrNull { it.count } ?: 1

    val screenNodes = remember(team, canvasSize) {
        if (canvasSize.width == 0 || canvasSize.height == 0) {
            emptyList()
        } else {
            val sx = canvasSize.width / PITCH_LENGTH
            val sy = canvasSize.height / PITCH_WIDTH
            team.nodes.map { node ->
                val radiusDp = PASS_NODE_MIN_RADIUS_DP +
                    PASS_NODE_MAX_EXTRA_RADIUS_DP * sqrt(node.involvement.toFloat() / maxInvolvement)
                PassNetworkScreenNode(
                    node = node,
                    center = Offset(node.x * sx, node.y * sy),
                    radiusPx = radiusDp
                )
            }
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(PITCH_LENGTH / PITCH_WIDTH)
            .clipToBounds()
            .onSizeChanged { canvasSize = it }
            .pointerInput(screenNodes) {
                detectTapGestures { tapOffset ->
                    val hit = screenNodes.minByOrNull { (tapOffset - it.center).getDistance() }
                        ?.takeIf { (tapOffset - it.center).getDistance() <= it.radiusPx.dp.toPx() + 8.dp.toPx() }
                    hit?.let { onNodeTap(it.node.rank) }
                }
            }
    ) {
        drawPitchLines(lineColor)

        team.edges.forEach { edge ->
            val from = screenNodes.find { it.node.rank == edge.fromRank }
            val to = screenNodes.find { it.node.rank == edge.toRank }
            if (from == null || to == null) return@forEach
            val isHighlighted = selectedRank != null && (edge.fromRank == selectedRank || edge.toRank == selectedRank)
            val isDimmed = selectedRank != null && !isHighlighted
            val widthDp = PASS_EDGE_MIN_WIDTH_DP + PASS_EDGE_MAX_EXTRA_WIDTH_DP * (edge.count.toFloat() / maxEdgeCount)
            drawLine(
                color = teamColor.copy(alpha = if (isDimmed) 0.15f else 0.85f),
                start = from.center,
                end = to.center,
                strokeWidth = widthDp.dp.toPx()
            )
        }

        // Most-involved players (biggest circles) drawn last so their numbers stay on top of overlaps.
        screenNodes.sortedBy { it.node.involvement }.forEach { screenNode ->
            val rank = screenNode.node.rank
            val isSelected = rank == selectedRank
            val isConnectedToSelection = selectedRank != null && team.edges.any {
                (it.fromRank == selectedRank && it.toRank == rank) || (it.toRank == selectedRank && it.fromRank == rank)
            }
            val isDimmed = selectedRank != null && !isSelected && !isConnectedToSelection
            val radiusPx = screenNode.radiusPx.dp.toPx()

            drawCircle(
                color = teamColor.copy(alpha = if (isDimmed) 0.3f else PASS_NODE_FILL_ALPHA),
                radius = radiusPx,
                center = screenNode.center
            )
            drawCircle(
                color = Color.Black.copy(alpha = if (isDimmed) 0.3f else 0.8f),
                radius = radiusPx,
                center = screenNode.center,
                style = Stroke(width = 1.dp.toPx())
            )

            val label = rank.toString()
            val measured = textMeasurer.measure(
                text = label,
                style = TextStyle(color = Color.Black, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            )
            drawText(
                textLayoutResult = measured,
                topLeft = Offset(
                    screenNode.center.x - measured.size.width / 2f,
                    screenNode.center.y - measured.size.height / 2f
                ),
                alpha = if (isDimmed) 0.4f else 1f
            )
        }

        // "Attacking ->" direction label, top-left of the pitch (raw StatsBomb coordinates, not flipped).
        val arrowLabel = textMeasurer.measure(
            text = "Attacking →",
            style = TextStyle(color = lineColor, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        )
        drawText(textLayoutResult = arrowLabel, topLeft = Offset(6.dp.toPx(), 6.dp.toPx()))
    }
}

@Composable
private fun PassNetworkLegend(team: PassNetworkTeam, teamColor: Color, selectedRank: Int?) {
    Column {
        team.nodes.sortedBy { it.rank }.forEach { node ->
            val isSelected = node.rank == selectedRank
            Text(
                text = "${node.rank}. ${node.playerName}",
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected) teamColor else MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}
