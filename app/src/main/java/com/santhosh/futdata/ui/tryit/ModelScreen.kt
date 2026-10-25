package com.santhosh.futdata.ui.tryit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.santhosh.futdata.ml.XgModel
import com.santhosh.futdata.ui.theme.LimeAccent
import kotlin.math.roundToInt

private val CardShape = RoundedCornerShape(16.dp)
private const val DEFAULT_X = 108f
private const val DEFAULT_Y = 40f

private val BODY_PARTS = listOf("Foot", "Head")
private val SHOT_TYPES = listOf("Open Play", "Free Kick", "Corner")

// StatsBomb pitch coordinates are in yards; this is for display only.
private const val YARDS_TO_METRES = 0.9144

@Composable
fun ModelScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val xgModel = remember { XgModel.load(context) }

    var shotX by remember { mutableFloatStateOf(DEFAULT_X) }
    var shotY by remember { mutableFloatStateOf(DEFAULT_Y) }
    var bodyPart by remember { mutableStateOf(BODY_PARTS[0]) }
    var shotType by remember { mutableStateOf(SHOT_TYPES[0]) }

    val xg = xgModel.predict(shotX.toDouble(), shotY.toDouble(), bodyPart, shotType)
    val (distance, angle) = xgModel.distanceAndAngle(shotX.toDouble(), shotY.toDouble())

    val isLandscape = LocalConfiguration.current.screenWidthDp > LocalConfiguration.current.screenHeightDp
    val landscapeToolHeight = (LocalConfiguration.current.screenHeightDp * 0.65f).dp

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item { ModelHeader() }

        item {
            if (isLandscape) {
                Row(modifier = Modifier.fillMaxWidth().height(landscapeToolHeight)) {
                    ShotLocationPicker(
                        x = shotX,
                        y = shotY,
                        onTap = { x, y -> shotX = x; shotY = y },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ShotControlsCard(bodyPart, { bodyPart = it }, shotType, { shotType = it })
                        XgResultCard(xg, distance, angle)
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ShotLocationPicker(
                        x = shotX,
                        y = shotY,
                        onTap = { x, y -> shotX = x; shotY = y }
                    )
                    ShotControlsCard(bodyPart, { bodyPart = it }, shotType, { shotType = it })
                    XgResultCard(xg, distance, angle)
                }
            }
        }

        item { ModelInfoSection() }
    }
}

@Composable
private fun ModelHeader() {
    Column {
        Text(
            text = "Try the model",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Tap where the shot was taken.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ShotControlsCard(
    bodyPart: String,
    onBodyPartChange: (String) -> Unit,
    shotType: String,
    onShotTypeChange: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Contact", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                BODY_PARTS.forEachIndexed { index, part ->
                    SegmentedButton(
                        selected = bodyPart == part,
                        onClick = { onBodyPartChange(part) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = BODY_PARTS.size),
                        colors = SegmentedButtonDefaults.colors(activeContainerColor = LimeAccent, activeContentColor = Color.Black)
                    ) {
                        Text(part)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = "Shot type", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(8.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SHOT_TYPES.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = shotType == type,
                        onClick = { onShotTypeChange(type) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = SHOT_TYPES.size),
                        colors = SegmentedButtonDefaults.colors(activeContainerColor = LimeAccent, activeContentColor = Color.Black)
                    ) {
                        Text(type)
                    }
                }
            }
        }
    }
}

@Composable
private fun XgResultCard(xg: Double, distance: Double, angleRadians: Double) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            val percent = (xg * 100).roundToInt()
            Text(
                text = "%.2f xG".format(xg),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = LimeAccent
            )
            Text(
                text = "$percent% chance of a goal",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            val distanceMetres = distance * YARDS_TO_METRES
            Text(
                text = "Distance to goal: %.1f m · Angle: %.0f°".format(distanceMetres, Math.toDegrees(angleRadians)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "The model doesn't see defenders or the goalkeeper.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontStyle = FontStyle.Italic
            )
        }
    }
}
