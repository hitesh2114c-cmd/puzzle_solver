package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.SettingsAccessibility
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bot.BotOverlayStatus
import com.example.bot.BotStateBus
import com.example.bot.DragSpeed
import com.example.bot.SolveLogEntry
import com.example.puzzle.ClueShape
import com.example.ui.components.ClueShapeBadgePreview
import com.example.ui.theme.AmberPulse
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.PuzzlePalette

@Composable
fun BotHubScreen(
    onNavigateToSandbox: () -> Unit,
    onNavigateToAnalyzer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isConnected by BotStateBus.isServiceConnected.collectAsStateWithLifecycle()
    val overlayStatus by BotStateBus.status.collectAsStateWithLifecycle()
    val settings by BotStateBus.settings.collectAsStateWithLifecycle()
    val history by BotStateBus.history.collectAsStateWithLifecycle()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                BotHeroCard(
                    isConnected = isConnected,
                    overlayStatus = overlayStatus,
                    showFloatingPill = settings.showFloatingPill,
                    onOpenAccessibilitySettings = {
                        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        context.startActivity(intent)
                    },
                    onToggleFloatingPill = {
                        BotStateBus.updateSettings { it.copy(showFloatingPill = !it.showFloatingPill) }
                    },
                    onTrySandbox = onNavigateToSandbox,
                    onOpenAnalyzer = onNavigateToAnalyzer,
                )
            }

            item {
                PipelineStripCard()
            }

            item {
                ClueRulesLegendCard()
            }

            item {
                BotControlsCard(
                    autoDraw = settings.autoDrawOnSingleClick,
                    previewBeforeDrag = settings.showPreviewBeforeDrag,
                    dragSpeed = settings.dragSpeed,
                    onToggleAutoDraw = { enabled ->
                        BotStateBus.updateSettings { it.copy(autoDrawOnSingleClick = enabled) }
                    },
                    onTogglePreview = { enabled ->
                        BotStateBus.updateSettings { it.copy(showPreviewBeforeDrag = enabled) }
                    },
                    onSelectSpeed = { speed ->
                        BotStateBus.updateSettings { it.copy(dragSpeed = speed) }
                    },
                )
            }

            item {
                Text(
                    text = "Verification Log",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            if (history.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(28.dp),
                            )
                            Text(
                                text = "No solved boards logged yet",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Tap ⚡ Solve on the floating bot pill, or test the AI Bot in Sandbox or Analyzer.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(history, key = { it.id }) { entry ->
                    SolveHistoryCard(entry = entry)
                }
            }
        }
    }
}

@Composable
private fun BotHeroCard(
    isConnected: Boolean,
    overlayStatus: BotOverlayStatus,
    showFloatingPill: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onToggleFloatingPill: () -> Unit,
    onTrySandbox: () -> Unit,
    onOpenAnalyzer: () -> Unit,
) {
    val accentColor by animateColorAsState(
        targetValue = if (isConnected) EmeraldMint else NeonCyan,
        label = "bot_accent"
    )

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(
            width = 1.5.dp,
            brush = Brush.linearGradient(
                listOf(accentColor.copy(alpha = 0.85f), ElectricBlue.copy(alpha = 0.45f))
            )
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = "GridBot AI engine",
                            tint = accentColor,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "GridBot AI",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                        Text(
                            text = "1-Click Screen Puzzle Solver",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = if (isConnected) "BOT LIVE" else "READY",
                            style = MaterialTheme.typography.labelSmall,
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }

            Text(
                text = if (isConnected) {
                    "Floating ⚡ Solve pill is active (${overlayStatus::class.simpleName}). Open any puzzle game and tap ⚡ Solve once to read, self-verify, and auto-draw the solution."
                } else {
                    "Enable GridBot AI in Android Accessibility Settings to float a 1-click ⚡ Solve pill over your puzzle game, or test immediately in Sandbox."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = if (isConnected) onToggleFloatingPill else onOpenAccessibilitySettings,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("enable_bot_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SettingsAccessibility,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            !isConnected -> "Enable Bot Overlay"
                            showFloatingPill -> "Hide Floating Pill"
                            else -> "Show Floating Pill"
                        }
                    )
                }

                OutlinedButton(
                    onClick = onTrySandbox,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("quick_sandbox_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GridView,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Sandbox")
                }
            }

            if (!isConnected) {
                OutlinedButton(
                    onClick = onOpenAnalyzer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("quick_analyzer_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Analyze Screenshot with Gemini Vision")
                }
            }
        }
    }
}

@Composable
private fun PipelineStripCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Autonomous 4-Stage Pipeline",
                style = MaterialTheme.typography.titleMedium,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PipelineStepChip("1. Read", Icons.Rounded.Visibility, NeonCyan, Modifier.weight(1f))
                PipelineStepChip("2. Solve", Icons.Rounded.AutoAwesome, ElectricBlue, Modifier.weight(1f))
                PipelineStepChip("3. Verify", Icons.Rounded.VerifiedUser, AmberPulse, Modifier.weight(1f))
                PipelineStepChip("4. Draw", Icons.Rounded.TouchApp, EmeraldMint, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PipelineStepChip(
    label: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun ClueRulesLegendCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Recognized Tile Shapes & Rules",
                style = MaterialTheme.typography.titleMedium,
            )
            LegendRow(
                shape = ClueShape.ANY,
                color = PuzzlePalette[1],
                number = 6,
                title = "Open-Box / 4-Flap Clue",
                subtitle = "Bright center with 4 duller side tabs — covers any rectangle (or any area if blank)."
            )
            LegendRow(
                shape = ClueShape.SQUARE,
                color = PuzzlePalette[4],
                number = 4,
                title = "Solid Square Clue",
                subtitle = "Clean rounded square without outer tabs — covers a Square only (W = H)."
            )
            LegendRow(
                shape = ClueShape.HORIZONTAL,
                color = PuzzlePalette[5],
                number = 3,
                title = "Horizontal Pill Clue",
                subtitle = "Wider than tall — covers a Horizontal rectangle only (W > H)."
            )
            LegendRow(
                shape = ClueShape.VERTICAL,
                color = PuzzlePalette[0],
                number = null,
                title = "Vertical / Blank Clue",
                subtitle = "Taller than wide (H > W). No number = undefined area in the required shape!"
            )
        }
    }
}

@Composable
private fun LegendRow(
    shape: ClueShape,
    color: Color,
    number: Int?,
    title: String,
    subtitle: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ClueShapeBadgePreview(
            shape = shape,
            color = color,
            number = number,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF06080E))
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun BotControlsCard(
    autoDraw: Boolean,
    previewBeforeDrag: Boolean,
    dragSpeed: DragSpeed,
    onToggleAutoDraw: (Boolean) -> Unit,
    onTogglePreview: (Boolean) -> Unit,
    onSelectSpeed: (DragSpeed) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Bot Execution Settings",
                style = MaterialTheme.typography.titleMedium,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Auto-Solve on Single Click", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Automatically drag all verified rectangles on screen after solving",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoDraw,
                    onCheckedChange = onToggleAutoDraw,
                    modifier = Modifier.testTag("switch_auto_draw"),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Flash Verified Solution Preview", style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Highlight verified rectangles briefly over the board before dragging",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = previewBeforeDrag,
                    onCheckedChange = onTogglePreview,
                    modifier = Modifier.testTag("switch_preview"),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text("Gesture Drag Speed", style = MaterialTheme.typography.labelLarge)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DragSpeed.entries.forEach { speed ->
                        FilterChip(
                            selected = dragSpeed == speed,
                            onClick = { onSelectSpeed(speed) },
                            label = { Text("${speed.label} (${speed.durationMs}ms)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("speed_chip_${speed.name.lowercase()}"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SolveHistoryCard(entry: SolveLogEntry) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Verified solve",
                tint = EmeraldMint,
                modifier = Modifier.size(24.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "${entry.gridLabel} • ${entry.regionCount} regions",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    if (entry.selfCorrected) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = AmberPulse.copy(alpha = 0.16f),
                        ) {
                            Text(
                                text = "SELF-CORRECTED",
                                style = MaterialTheme.typography.labelSmall,
                                color = AmberPulse,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Text(
                    text = "${entry.source} • solved in ${entry.solveMs}ms",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
