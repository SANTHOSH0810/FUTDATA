package com.santhosh.futdata.ui.players

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.santhosh.futdata.ui.components.PlayerCard
import com.santhosh.futdata.ui.theme.LimeAccent
import com.santhosh.futdata.ui.viewmodel.FutDataViewModel

private enum class PlayerSort(val label: String) {
    XG("xG"),
    XA("xA"),
    XG_PLUS_XA("xG + xA")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerListScreen(
    viewModel: FutDataViewModel,
    onPlayerClick: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val players by viewModel.players.collectAsState()
    var sortMode by remember { mutableStateOf(PlayerSort.XG) }
    val sortedPlayers = remember(players, sortMode) {
        when (sortMode) {
            PlayerSort.XG -> players.sortedByDescending { it.totalXg }
            PlayerSort.XA -> players.sortedByDescending { it.totalXa }
            PlayerSort.XG_PLUS_XA -> players.sortedByDescending { it.totalXg + it.totalXa }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = { Text("Players") },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerSort.values().forEach { sort ->
                        FilterChip(
                            selected = sortMode == sort,
                            onClick = { sortMode = sort },
                            label = { Text(sort.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = LimeAccent,
                                selectedLabelColor = Color.Black
                            )
                        )
                    }
                }
            }
            items(sortedPlayers) { player ->
                PlayerCard(player = player, onClick = { onPlayerClick(player.id) })
            }
        }
    }
}
