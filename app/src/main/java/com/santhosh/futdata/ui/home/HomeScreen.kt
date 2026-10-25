package com.santhosh.futdata.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import com.santhosh.futdata.ui.components.MatchCard
import com.santhosh.futdata.ui.components.PlayerCard
import com.santhosh.futdata.ui.components.SectionHeader
import com.santhosh.futdata.ui.viewmodel.FutDataViewModel
import com.santhosh.futdata.ui.viewmodel.ImportUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: FutDataViewModel,
    onSeeAllMatches: () -> Unit,
    onSeeAllPlayers: () -> Unit,
    onMatchClick: (Long) -> Unit,
    onPlayerClick: (Long) -> Unit,
    onLogMatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val matches by viewModel.matches.collectAsState()
    val players by viewModel.players.collectAsState()
    val importState by viewModel.importState.collectAsState()
    val lineupPrompt by viewModel.lineupPrompt.collectAsState()
    val lineupImportState by viewModel.lineupImportState.collectAsState()

    val pickFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importFile(it) } }

    val pickLineupsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val matchId = lineupPrompt?.matchId
        if (uri != null && matchId != null) {
            viewModel.importLineupsFile(matchId, uri)
        } else {
            viewModel.dismissLineupPrompt()
        }
    }

    LaunchedEffect(importState) {
        when (val state = importState) {
            is ImportUiState.Success -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.consumeImportState()
            }
            is ImportUiState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.consumeImportState()
            }
            else -> Unit
        }
    }

    LaunchedEffect(lineupImportState) {
        when (val state = lineupImportState) {
            is ImportUiState.Success -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.consumeLineupImportState()
            }
            is ImportUiState.Error -> {
                snackbarHostState.showSnackbar(state.message)
                viewModel.consumeLineupImportState()
            }
            else -> Unit
        }
    }

    if (lineupPrompt != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissLineupPrompt() },
            title = { Text("Import lineups too?") },
            text = { Text("Add the full squad for this match from a separate lineups file, if you have one.") },
            confirmButton = {
                TextButton(onClick = { pickLineupsLauncher.launch(arrayOf("application/json")) }) {
                    Text("Import lineups")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissLineupPrompt() }) {
                    Text("Skip")
                }
            }
        )
    }

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = { Text("FUT DATA") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(16.dp)) {
                    Button(
                        onClick = { pickFileLauncher.launch(arrayOf("application/json")) },
                        enabled = importState !is ImportUiState.Loading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (importState is ImportUiState.Loading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Importing...")
                        } else {
                            Icon(Icons.Filled.UploadFile, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Import Match File")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = onLogMatch,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Log a Match")
                    }
                }
            }

            item {
                SectionHeader(title = "Recent Matches", onSeeAllClick = onSeeAllMatches)
            }
            items(matches.take(3)) { match ->
                MatchCard(
                    match = match,
                    onClick = { onMatchClick(match.id) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }

            item {
                SectionHeader(title = "Recent Players", onSeeAllClick = onSeeAllPlayers)
            }
            items(players.take(3)) { player ->
                PlayerCard(
                    player = player,
                    onClick = { onPlayerClick(player.id) },
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
