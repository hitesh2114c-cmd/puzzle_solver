package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puzzle.SamplePuzzles
import com.example.ui.GridBotViewModel
import com.example.ui.components.PuzzleBoardCanvas
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan

@Composable
fun SandboxScreen(
    viewModel: GridBotViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.sandboxState.collectAsStateWithLifecycle()
    val presets = SamplePuzzles.allPresets()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Interactive Puzzle Sandbox",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "Drag across cells to solve manually, or tap 1-Click AI Bot Solve to watch Gemini Vision read, verify, and solve the board.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    presets.forEach { preset ->
                        val shortName = when (preset.id) {
                            "ref_8x8" -> "Ref 8×8"
                            "ref_7x7" -> "Ref 7×7"
                            else -> "All Shapes 7×7"
                        }
                        FilterChip(
                            selected = state.board.id == preset.id,
                            onClick = { viewModel.selectSandboxBoard(preset) },
                            label = { Text(shortName) },
                            modifier = Modifier.testTag("preset_chip_${preset.id}"),
                        )
                    }
                    FilterChip(
                        selected = state.board.id.startsWith("gen_"),
                        onClick = { viewModel.generateNewSandboxBoard(7, 7) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("New Random") },
                        modifier = Modifier.testTag("preset_chip_random"),
                    )
                }
            }

            item {
                PuzzleBoardCanvas(
                    board = state.board,
                    regions = state.userRegions,
                    interactive = !state.isBotSolving,
                    onRegionDragged = { r1, c1, r2, c2 ->
                        viewModel.placeManualRegion(r1, c1, r2, c2)
                    },
                    onCellTapped = { r, c ->
                        viewModel.removeSandboxRegionAt(r, c)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { viewModel.solveSandboxWithAiBot() },
                        enabled = !state.isBotSolving,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeonCyan,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("sandbox_ai_solve_button"),
                    ) {
                        if (state.isBotSolving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(state.botPhase?.label ?: "Working...")
                        } else {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("1-Click AI Bot Solve")
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.clearSandboxRegions() },
                        enabled = !state.isBotSolving && state.userRegions.isNotEmpty(),
                        modifier = Modifier
                            .height(50.dp)
                            .testTag("sandbox_clear_button"),
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear board", modifier = Modifier.size(18.dp))
                    }
                }
            }

            val err = state.errorMessage
            if (err != null) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CoralAlert)
                            Text(err, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            val report = state.verificationReport
            if (report != null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(
                            1.dp,
                            if (report.passed) EmeraldMint.copy(alpha = 0.6f) else CoralAlert.copy(alpha = 0.6f)
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = if (report.passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (report.passed) EmeraldMint else CoralAlert,
                            )
                            Column {
                                Text(
                                    text = if (report.passed) "Puzzle Verified & Solved!" else "Check Failed",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = report.summary,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
