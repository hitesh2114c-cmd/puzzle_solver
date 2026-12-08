package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puzzle.PuzzleBoard
import com.example.puzzle.SamplePuzzles
import com.example.puzzle.VerificationReport
import com.example.ui.AnalyzerUiState
import com.example.ui.GridBotViewModel
import com.example.ui.components.PuzzleBoardCanvas
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.CoralAlert
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan

@Composable
fun AnalyzerScreen(
    viewModel: GridBotViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.analyzerState.collectAsStateWithLifecycle()
    var showBoardPreview by remember { mutableStateOf(true) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                viewModel.analyzeImageUri(context, uri)
            }
        }
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "AI Vision Screen Analyzer",
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = "Upload any puzzle screenshot or test our Gemini Vision + Self-Verification pipeline on a reference board.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("pick_screenshot_button"),
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Pick Puzzle Screenshot")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.analyzePresetWithAi(SamplePuzzles.reference8x8()) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("analyze_ref_8x8_button"),
                            ) {
                                Text("Test 8×8 Vision")
                            }
                            OutlinedButton(
                                onClick = { viewModel.analyzePresetWithAi(SamplePuzzles.reference7x7()) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("analyze_ref_7x7_button"),
                            ) {
                                Text("Test 7×7 Vision")
                            }
                        }
                    }
                }
            }

            when (val current = state) {
                AnalyzerUiState.Idle -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(28.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Psychology,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(36.dp),
                                )
                                Text(
                                    text = "Ready to Read & Verify",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                Text(
                                    text = "Pick a screenshot above or tap Test 8×8 / 7×7 Vision to watch Gemini read the shapes and verify the solution.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                is AnalyzerUiState.Running -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        strokeWidth = 2.5.dp,
                                    )
                                    Column {
                                        Text(current.sourceLabel, style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            current.phase.label,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = NeonCyan,
                                        )
                                    }
                                }
                                Image(
                                    bitmap = current.bitmap.asImageBitmap(),
                                    contentDescription = "Puzzle screenshot being analyzed",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.Black),
                                )
                            }
                        }
                    }
                }

                is AnalyzerUiState.Solved -> {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = showBoardPreview,
                                onClick = { showBoardPreview = true },
                                label = { Text("Solved Board (${current.board.rows}×${current.board.cols})") },
                                modifier = Modifier.testTag("toggle_solved_board"),
                            )
                            FilterChip(
                                selected = !showBoardPreview,
                                onClick = { showBoardPreview = false },
                                label = { Text("Source Screenshot") },
                                modifier = Modifier.testTag("toggle_source_screenshot"),
                            )
                        }
                    }

                    item {
                        if (showBoardPreview) {
                            PuzzleBoardCanvas(
                                board = current.board,
                                regions = current.solveResult.regions,
                                interactive = false,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            Image(
                                bitmap = current.bitmap.asImageBitmap(),
                                contentDescription = "Analyzed puzzle screenshot",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(
                                        (current.bitmap.width.toFloat() / current.bitmap.height.toFloat())
                                            .coerceIn(0.5f, 1.8f)
                                    )
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.Black),
                            )
                        }
                    }

                    item {
                        VerificationAuditCard(
                            report = current.solveResult.verification,
                            elapsedMs = current.solveResult.elapsedMs,
                            selfCorrected = current.selfCorrected,
                            aiNotes = current.board.aiNotes,
                        )
                    }
                }

                is AnalyzerUiState.Unsolvable -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CoralAlert)
                                    Text("Verification Blocked Auto-Solve", style = MaterialTheme.typography.titleMedium)
                                }
                                Text(
                                    text = current.reason,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                val parsed = current.board
                                if (parsed != null) {
                                    Text(
                                        text = "Tap any clue badge below to cycle its shape (ANY / SQUARE / HOR / VER) and re-solve:",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    val parsedBoard = current.board
                    if (parsedBoard != null) {
                        item {
                            PuzzleBoardCanvas(
                                board = parsedBoard,
                                regions = emptyList(),
                                interactive = false,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        item {
                            ClueFixList(
                                board = parsedBoard,
                                onCycleShape = { clueId -> viewModel.cycleClueShapeAndResolve(clueId) },
                            )
                        }
                    }
                }

                is AnalyzerUiState.Error -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            border = BorderStroke(1.dp, CoralAlert.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CoralAlert)
                                Text(
                                    text = current.message,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VerificationAuditCard(
    report: VerificationReport,
    elapsedMs: Long,
    selfCorrected: Boolean,
    aiNotes: String,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, EmeraldMint.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = EmeraldMint)
                    Text("Self-Verification Audit", style = MaterialTheme.typography.titleMedium)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EmeraldMint.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "${elapsedMs}ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldMint,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (selfCorrected) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AmberPulse.copy(alpha = 0.14f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AmberPulse, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Bot detected an initial conflict and self-corrected via 2nd Vision pass.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AmberPulse,
                        )
                    }
                }
            }

            if (aiNotes.isNotBlank()) {
                Text(
                    text = aiNotes,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            report.checks.forEach { check ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = if (check.passed) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (check.passed) EmeraldMint else CoralAlert,
                        modifier = Modifier.size(18.dp),
                    )
                    Column {
                        Text(check.label, style = MaterialTheme.typography.labelLarge)
                        Text(
                            check.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ClueFixList(
    board: PuzzleBoard,
    onCycleShape: (Int) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Detected Clues (${board.clues.size})", style = MaterialTheme.typography.titleMedium)
            board.clues.forEach { clue ->
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCycleShape(clue.id) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Cell (${clue.row}, ${clue.col}) • Value: ${clue.number ?: "Undefined"}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = clue.shape.shortTag,
                            style = MaterialTheme.typography.labelMedium,
                            color = NeonCyan,
                        )
                    }
                }
            }
        }
    }
}
