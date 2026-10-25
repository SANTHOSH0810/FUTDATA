package com.santhosh.futdata.ui.tryit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.santhosh.futdata.ui.theme.LimeAccent
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

private val CardShape = RoundedCornerShape(16.dp)
private const val SHOT_TYPE_PREFIX = "shot_type_"

private data class Metric(val logLoss: Double, val brierScore: Double, val rocAuc: Double)
private data class CalibrationPoint(val meanPredicted: Double, val observedRate: Double, val count: Int)
private data class TrainingInfo(
    val trainMatches: Int,
    val testMatches: Int,
    val trainShots: Int,
    val testShots: Int,
    val goalRate: Double
)

private data class ModelInfo(
    val coefficients: Map<String, Double>,
    val ourModel: Metric,
    val statsbombXg: Metric,
    val naiveBaseline: Metric,
    val calibration: List<CalibrationPoint>,
    val training: TrainingInfo
)

private fun loadModelInfo(context: android.content.Context): ModelInfo {
    val coefJson = JSONObject(
        context.assets.open("coefficients.json").bufferedReader().use { it.readText() }
    )
    val names = coefJson.getJSONArray("feature_names")
    val coefs = coefJson.getJSONArray("coefficients")
    val coefficients = (0 until names.length()).associate { names.getString(it) to coefs.getDouble(it) }

    val metricsJson = JSONObject(
        context.assets.open("metrics.json").bufferedReader().use { it.readText() }
    )
    val metrics = metricsJson.getJSONObject("metrics")
    fun metric(key: String): Metric {
        val m = metrics.getJSONObject(key)
        return Metric(m.getDouble("log_loss"), m.getDouble("brier_score"), m.getDouble("roc_auc"))
    }

    val calibrationArr = metricsJson.getJSONArray("calibration_curve")
    val calibration = (0 until calibrationArr.length()).map { i ->
        val p = calibrationArr.getJSONObject(i)
        CalibrationPoint(p.getDouble("mean_predicted"), p.getDouble("observed_rate"), p.getInt("count"))
    }

    val trainShots = metricsJson.getInt("n_train_shots")
    val testShots = metricsJson.getInt("n_test_shots")

    // naive_baseline_rate is the TRAINING-set goal rate (y_train.mean() in train.py).
    // Combine it with the test-set goal counts implied by the calibration curve
    // (observed_rate * count is exact per bin, since observed_rate is itself a
    // mean of 0/1 outcomes) to get the true overall rate across all shots.
    val trainGoals = metricsJson.getDouble("naive_baseline_rate") * trainShots
    val testGoals = calibration.sumOf { it.observedRate * it.count }
    val overallGoalRate = (trainGoals + testGoals) / (trainShots + testShots)

    val training = TrainingInfo(
        trainMatches = metricsJson.getInt("n_train_matches"),
        testMatches = metricsJson.getInt("n_test_matches"),
        trainShots = trainShots,
        testShots = testShots,
        goalRate = overallGoalRate
    )

    return ModelInfo(
        coefficients = coefficients,
        ourModel = metric("our_model"),
        statsbombXg = metric("statsbomb_xg"),
        naiveBaseline = metric("naive_baseline"),
        calibration = calibration,
        training = training
    )
}

@Composable
fun ModelInfoSection(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val info = remember { runCatching { loadModelInfo(context) } }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Model information",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        info.fold(
            onSuccess = { data ->
                FeatureEffectsCard(data.coefficients)
                ModelQualityCard(data.ourModel, data.statsbombXg, data.naiveBaseline)
                CalibrationCard(data.calibration)
                TrainingDataCard(data.training)
            },
            onFailure = { e -> ModelInfoErrorCard(e) }
        )
    }
}

@Composable
private fun ModelInfoErrorCard(error: Throwable) {
    InfoCard(title = "Model information unavailable") {
        Text(
            text = "Couldn't load coefficients.json or metrics.json: ${error.message ?: error::class.simpleName}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun directionText(coefficient: Double, ifPositive: String, ifNegative: String): String =
    if (coefficient >= 0) ifPositive else ifNegative

private fun shotTypeText(label: String, coefficient: Double): String {
    val text = when {
        abs(coefficient) < 0.02 -> "about the same xG as open play"
        coefficient > 0 -> "higher xG than open play"
        else -> "lower xG than open play"
    }
    return "$label: $text"
}

@Composable
private fun FeatureEffectsCard(coefficients: Map<String, Double>) {
    val distance = coefficients["distance"] ?: 0.0
    val angle = coefficients["angle"] ?: 0.0
    val isHeader = coefficients["is_header"] ?: 0.0
    val freeKick = coefficients["${SHOT_TYPE_PREFIX}Free Kick"] ?: 0.0
    val corner = coefficients["${SHOT_TYPE_PREFIX}Corner"] ?: 0.0

    InfoCard(title = "What the model looks at") {
        BulletLine(directionText(distance, "Farther from goal: higher xG", "Closer to goal: higher xG"))
        BulletLine(directionText(angle, "Wider angle: higher xG", "Wider angle: lower xG"))
        BulletLine(directionText(isHeader, "Header: higher xG than foot", "Header: lower xG than foot"))
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Shot type (vs. open play)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        BulletLine(shotTypeText("Free kick", freeKick))
        BulletLine(shotTypeText("Corner", corner))
    }
}

@Composable
private fun BulletLine(text: String) {
    Text(
        text = "•  $text",
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(top = 2.dp)
    )
}

@Composable
private fun ModelQualityCard(ourModel: Metric, statsbombXg: Metric, naiveBaseline: Metric) {
    InfoCard(title = "How good is it") {
        TableHeaderRow()
        TableRow("Log loss", ourModel.logLoss, statsbombXg.logLoss, naiveBaseline.logLoss)
        TableRow("Brier score", ourModel.brierScore, statsbombXg.brierScore, naiveBaseline.brierScore)
        TableRow("ROC AUC", ourModel.rocAuc, statsbombXg.rocAuc, naiveBaseline.rocAuc)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Lower log loss and Brier are better. Higher AUC is better.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontStyle = FontStyle.Italic
        )
    }
}

@Composable
private fun TableHeaderRow() {
    Row(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        TableCell(text = "", weight = 1.2f)
        TableCell(text = "Ours", weight = 1f, bold = true, color = LimeAccent)
        TableCell(text = "StatsBomb", weight = 1f, bold = true)
        TableCell(text = "Naive", weight = 1f, bold = true)
    }
}

@Composable
private fun TableRow(label: String, ours: Double, statsbomb: Double, naive: Double) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        TableCell(text = label, weight = 1.2f, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TableCell(text = "%.3f".format(ours), weight = 1f, color = LimeAccent)
        TableCell(text = "%.3f".format(statsbomb), weight = 1f)
        TableCell(text = "%.3f".format(naive), weight = 1f)
    }
}

@Composable
private fun RowScope.TableCell(
    text: String,
    weight: Float,
    bold: Boolean = false,
    color: Color = Color.Unspecified
) {
    Text(
        text = text,
        modifier = Modifier.weight(weight),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = color,
        textAlign = TextAlign.Start
    )
}

@Composable
private fun CalibrationCard(points: List<CalibrationPoint>) {
    InfoCard(title = "Calibration") {
        if (points.isEmpty()) {
            Text(
                text = "No calibration data available.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            val rawMax = points.maxOf { maxOf(it.meanPredicted, it.observedRate) }
            val axisMax = (ceil((rawMax * 10).toFloat()) / 10f).coerceAtLeast(0.1f)
            val maxCount = points.maxOf { it.count }.coerceAtLeast(1)

            val axisColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            val diagonalColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            val textMeasurer = rememberTextMeasurer()
            val labelStyle = TextStyle(fontSize = MaterialTheme.typography.labelSmall.fontSize, color = axisColor)

            Text(
                text = "Actual goal rate",
                style = MaterialTheme.typography.labelSmall,
                color = axisColor
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(top = 8.dp, bottom = 28.dp, start = 40.dp, end = 12.dp)
            ) {
                val stroke = 1.5.dp.toPx()
                // Axes
                drawLine(axisColor, Offset(0f, size.height), Offset(size.width, size.height), stroke)
                drawLine(axisColor, Offset(0f, 0f), Offset(0f, size.height), stroke)

                // Dashed diagonal (perfect calibration)
                drawLine(
                    color = diagonalColor,
                    start = Offset(0f, size.height),
                    end = Offset(size.width, 0f),
                    strokeWidth = stroke,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )

                // Tick labels at 0, half, max on both axes
                listOf(0f, axisMax / 2f, axisMax).forEach { value ->
                    val fraction = value / axisMax
                    val label = "%.2f".format(value)
                    val measured = textMeasurer.measure(label, labelStyle)

                    // x-axis labels (below), clamped so they stay within the canvas width.
                    // Drawn from the pre-measured TextLayoutResult (not the text+style
                    // overload) because that overload re-constrains layout to the space
                    // remaining between topLeft and this DrawScope's own size — since
                    // topLeft.y here is past size.height, that remaining height goes
                    // negative and the text silently gets zero-height and never shows.
                    val xLabelX = (fraction * size.width - measured.size.width / 2f)
                        .coerceIn(0f, (size.width - measured.size.width).coerceAtLeast(0f))
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(xLabelX, size.height + 6.dp.toPx())
                    )

                    // y-axis labels (left)
                    drawText(
                        textLayoutResult = measured,
                        topLeft = Offset(-measured.size.width - 6.dp.toPx(), (1f - fraction) * size.height - measured.size.height / 2f)
                    )
                }

                // Points, sized by sample count (radius capped so dense bins don't overlap)
                val minRadius = 3.dp.toPx()
                val maxRadius = 7.dp.toPx()
                points.forEach { point ->
                    val px = (point.meanPredicted / axisMax).toFloat() * size.width
                    val py = size.height - (point.observedRate / axisMax).toFloat() * size.height
                    val radius = minRadius + (maxRadius - minRadius) * sqrt(point.count.toFloat() / maxCount)
                    drawCircle(color = LimeAccent, radius = radius, center = Offset(px, py))
                }
            }
            Text(
                text = "Predicted xG",
                style = MaterialTheme.typography.labelSmall,
                color = axisColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Point size = sample count.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Points near the diagonal mean the predicted chances match reality.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontStyle = FontStyle.Italic
            )
        }
    }
}

@Composable
private fun TrainingDataCard(training: TrainingInfo) {
    val totalMatches = training.trainMatches + training.testMatches
    val totalShots = training.trainShots + training.testShots
    InfoCard(title = "Training data") {
        BulletLine("Matches: $totalMatches (${training.trainMatches} train / ${training.testMatches} test)")
        BulletLine("Shots: $totalShots (${training.trainShots} train / ${training.testShots} test)")
        BulletLine("Goal rate: %.1f%%".format(training.goalRate * 100))
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}
