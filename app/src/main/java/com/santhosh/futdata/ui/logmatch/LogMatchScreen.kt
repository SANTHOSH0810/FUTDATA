package com.santhosh.futdata.ui.logmatch

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.santhosh.futdata.data.local.Shot
import com.santhosh.futdata.ui.theme.GoalGold
import com.santhosh.futdata.ui.theme.LimeAccent
import com.santhosh.futdata.ui.tryit.ShotLocationPicker
import com.santhosh.futdata.ui.viewmodel.FutDataViewModel
import kotlinx.coroutines.launch

private val CardShape = RoundedCornerShape(16.dp)
private val BODY_PARTS = listOf("Foot", "Head")
private val SHOT_TYPES = listOf("Open Play", "Free Kick", "Corner")
private val GOAL_OPTIONS = listOf("No", "Yes")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogMatchScreen(
    viewModel: FutDataViewModel,
    matchId: Long,
    onFinish: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val matches by viewModel.matches.collectAsState()
    val allShots by viewModel.shots.collectAsState()
    val match = matches.find { it.id == matchId }
    val shotsSoFar = allShots.filter { it.matchId == matchId }

    var shotX by remember { mutableFloatStateOf(0f) }
    var shotY by remember { mutableFloatStateOf(0f) }
    var hasLocation by remember { mutableStateOf(false) }
    var isHomeTeam by remember { mutableStateOf(true) }
    var playerName by remember { mutableStateOf("") }
    var minuteText by remember { mutableStateOf("") }
    var bodyPart by remember { mutableStateOf(BODY_PARTS[0]) }
    var shotType by remember { mutableStateOf(SHOT_TYPES[0]) }
    var isGoal by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    val homeTeamName = match?.homeTeam ?: "Home"
    val awayTeamName = match?.awayTeam ?: "Away"
    val selectedTeamName = if (isHomeTeam) homeTeamName else awayTeamName

    val suggestions = shotsSoFar
        .filter { it.team == selectedTeamName && it.playerName != "Unknown" }
        .map { it.playerName }
        .distinct()

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    fun saveCurrentShot() {
        viewModel.addManualShot(
            matchId = matchId,
            playerName = playerName,
            team = selectedTeamName,
            minute = minuteText.toIntOrNull() ?: 0,
            x = shotX,
            y = shotY,
            bodyPart = bodyPart,
            shotType = shotType,
            isGoal = isGoal
        )
        hasLocation = false
        playerName = ""
        minuteText = ""
        isGoal = false
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text("You have a shot that isn't added yet.") },
            confirmButton = {
                TextButton(onClick = {
                    showUnsavedDialog = false
                    saveCurrentShot()
                    onFinish()
                }) { Text("Add and finish") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        showUnsavedDialog = false
                        hasLocation = false
                        onFinish()
                    }) { Text("Discard") }
                    TextButton(onClick = { showUnsavedDialog = false }) { Text("Cancel") }
                }
            }
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("$homeTeamName vs $awayTeamName") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                ShotLocationPicker(
                    x = if (hasLocation) shotX else null,
                    y = if (hasLocation) shotY else null,
                    onTap = { x, y -> shotX = x; shotY = y; hasLocation = true }
                )
            }

            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CardShape,
                    elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(text = "Team", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            listOf(homeTeamName to true, awayTeamName to false).forEachIndexed { index, (label, home) ->
                                SegmentedButton(
                                    selected = isHomeTeam == home,
                                    onClick = { isHomeTeam = home },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                                    colors = SegmentedButtonDefaults.colors(activeContainerColor = LimeAccent, activeContentColor = Color.Black)
                                ) {
                                    Text(label)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = playerName,
                            onValueChange = { playerName = it },
                            label = { Text("Player (optional)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (suggestions.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(suggestions) { name ->
                                    AssistChip(onClick = { playerName = name }, label = { Text(name) })
                                }
                            }
                        }

                        OutlinedTextField(
                            value = minuteText,
                            onValueChange = { minuteText = it.filter { c -> c.isDigit() } },
                            label = { Text("Minute (optional)") },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(text = "Contact", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            BODY_PARTS.forEachIndexed { index, part ->
                                SegmentedButton(
                                    selected = bodyPart == part,
                                    onClick = { bodyPart = part },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = BODY_PARTS.size),
                                    colors = SegmentedButtonDefaults.colors(activeContainerColor = LimeAccent, activeContentColor = Color.Black)
                                ) {
                                    Text(part)
                                }
                            }
                        }

                        Text(text = "Shot type", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SHOT_TYPES.forEachIndexed { index, type ->
                                SegmentedButton(
                                    selected = shotType == type,
                                    onClick = { shotType = type },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = SHOT_TYPES.size),
                                    colors = SegmentedButtonDefaults.colors(activeContainerColor = LimeAccent, activeContentColor = Color.Black)
                                ) {
                                    Text(type)
                                }
                            }
                        }

                        Text(text = "Goal?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            GOAL_OPTIONS.forEachIndexed { index, option ->
                                SegmentedButton(
                                    selected = isGoal == (option == "Yes"),
                                    onClick = { isGoal = option == "Yes" },
                                    shape = SegmentedButtonDefaults.itemShape(index = index, count = GOAL_OPTIONS.size),
                                    colors = SegmentedButtonDefaults.colors(activeContainerColor = LimeAccent, activeContentColor = Color.Black)
                                ) {
                                    Text(option)
                                }
                            }
                        }

                        if (!hasLocation) {
                            Text(
                                text = "Tap the pitch above to place the shot.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                saveCurrentShot()
                                scope.launch { snackbarHostState.showSnackbar("Shot added") }
                            },
                            enabled = hasLocation,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Add shot")
                        }
                    }
                }
            }

            item {
                Text(text = "Shots logged (${shotsSoFar.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            items(shotsSoFar.sortedByDescending { it.id }) { shot ->
                LoggedShotRow(shot = shot, onDelete = { viewModel.deleteShot(shot.id) })
            }

            item {
                Button(
                    onClick = {
                        if (hasLocation) {
                            showUnsavedDialog = true
                        } else {
                            onFinish()
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Finish")
                }
            }
        }
    }
}

@Composable
private fun LoggedShotRow(shot: Shot, onDelete: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${shot.playerName} (${shot.team})",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
                val minuteLabel = if (shot.minute > 0) "${shot.minute}' - " else ""
                Text(
                    text = "$minuteLabel${shot.bodyPart} - ${shot.shotType}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "%.2f xG".format(shot.myXg ?: 0f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (shot.isGoal) GoalGold else LimeAccent
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Delete shot")
            }
        }
    }
}
