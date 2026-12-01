package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.MicNone
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AspectRatioOption
import com.example.data.model.PredefinedPersonas
import com.example.data.model.StudioTab
import com.example.data.model.SystemPersona
import com.example.ui.theme.GeminiBlue
import com.example.ui.theme.GeminiCoral
import com.example.ui.theme.GeminiCyan
import com.example.ui.theme.GeminiGold
import com.example.ui.theme.GeminiPurple
import com.example.ui.viewmodel.StudioUiState

@Composable
fun StudioHeader(
    currentTab: StudioTab,
    selectedModel: String,
    isThinkingMode: Boolean = false,
    isOfflineMode: Boolean = false,
    preferCacheFirst: Boolean = false,
    cachedCount: Int = 0,
    onOpenCacheSettings: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(GeminiPurple, GeminiBlue, GeminiCyan)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = "Gemini Studio",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Gemini Studio",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = currentTab.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Offline / Cache-First Status Badge
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = when {
                            isOfflineMode -> GeminiCoral.copy(alpha = 0.18f)
                            preferCacheFirst -> GeminiCyan.copy(alpha = 0.18f)
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(enabled = onOpenCacheSettings != null) {
                                onOpenCacheSettings?.invoke()
                            }
                            .testTag("network_cache_status_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    isOfflineMode -> Icons.Default.CloudOff
                                    preferCacheFirst -> Icons.Default.Bolt
                                    else -> Icons.Default.Storage
                                },
                                contentDescription = if (isOfflineMode) "Offline Mode" else "Local DataStore Cache",
                                tint = when {
                                    isOfflineMode -> GeminiCoral
                                    preferCacheFirst -> GeminiCyan
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = when {
                                    isOfflineMode -> "Offline ($cachedCount)"
                                    preferCacheFirst -> "Turbo ($cachedCount)"
                                    else -> "Cache: $cachedCount"
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = when {
                                    isOfflineMode -> GeminiCoral
                                    preferCacheFirst -> GeminiCyan
                                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        }
                    }

                    // Active Model Pill
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isThinkingMode) GeminiGold.copy(alpha = 0.2f) else MaterialTheme.colorScheme.primaryContainer,
                        border = if (isThinkingMode) androidx.compose.foundation.BorderStroke(1.dp, GeminiGold) else null,
                        modifier = Modifier.testTag("model_indicator_pill")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = if (isThinkingMode) Icons.Default.Psychology else Icons.Default.AutoAwesome,
                                contentDescription = "Model Status",
                                tint = if (isThinkingMode) GeminiGold else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isThinkingMode) "HIGH" else selectedModel.removePrefix("gemini-").removeSuffix("-preview"),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (isThinkingMode) GeminiGold else MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    if (onOpenCacheSettings != null) {
                        IconButton(
                            onClick = onOpenCacheSettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_session_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Session & Offline Cache Settings",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionCacheBottomSheet(
    uiState: StudioUiState,
    onDismiss: () -> Unit,
    onToggleOfflineCache: (Boolean) -> Unit,
    onTogglePreferCacheFirst: (Boolean) -> Unit,
    onToggleForceOffline: (Boolean) -> Unit,
    onSelectTtlHours: (Int) -> Unit,
    onClearCache: () -> Unit,
    onResetSettings: () -> Unit
) {
    val ttlOptions = listOf(6 to "6h", 24 to "24h", 72 to "3d", 168 to "7d")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("session_cache_bottom_sheet")
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Storage,
                        contentDescription = null,
                        tint = GeminiCyan
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "DataStore Session & Offline Cache",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "L1 Memory + L2 Jetpack DataStore Persistence",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Metrics Card
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp)
                ) {
                    MetricBadge(
                        label = "Cached AI",
                        value = "${uiState.cachedResponseCount}",
                        accent = GeminiBlue
                    )
                    MetricBadge(
                        label = "Cache Hits",
                        value = "${uiState.cacheHitCount}",
                        accent = GeminiCyan
                    )
                    MetricBadge(
                        label = "Last Lookup",
                        value = uiState.lastCacheLatencyMs?.let { "${it}ms" } ?: "—",
                        accent = GeminiGold
                    )
                    MetricBadge(
                        label = "Network",
                        value = if (uiState.isOfflineMode) "Offline" else "Online",
                        accent = if (uiState.isOfflineMode) GeminiCoral else GeminiCyan
                    )
                }
            }

            // Toggles
            SettingToggleRow(
                title = "Enable Local AI Response Cache",
                subtitle = "Persist AI outputs in DataStore for offline recovery",
                checked = uiState.offlineCacheEnabled,
                onCheckedChange = onToggleOfflineCache,
                testTag = "switch_offline_cache"
            )

            SettingToggleRow(
                title = "Cache-First Turbo Retrieval",
                subtitle = "Serve cached AI matches in <1ms before calling network",
                checked = uiState.preferOfflineCacheFirst,
                onCheckedChange = onTogglePreferCacheFirst,
                testTag = "switch_cache_first"
            )

            SettingToggleRow(
                title = "Offline Simulation Mode",
                subtitle = "Force offline routing to test cached responses & resiliency",
                checked = uiState.forceOfflineMode,
                onCheckedChange = onToggleForceOffline,
                testTag = "switch_force_offline"
            )

            HorizontalDivider()

            Column {
                Text(
                    text = "Cache Freshness TTL (Online Mode)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    ttlOptions.forEach { (hours, label) ->
                        FilterChip(
                            selected = uiState.cacheTtlHours == hours,
                            onClick = { onSelectTtlHours(hours) },
                            label = { Text(label) },
                            modifier = Modifier.testTag("ttl_chip_$hours")
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 16.dp)
            ) {
                OutlinedButton(
                    onClick = onClearCache,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = GeminiCoral),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("clear_ai_cache_button")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Clear Cache")
                }

                Button(
                    onClick = onResetSettings,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("reset_session_button")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Reset Session")
                }
            }
        }
    }
}

@Composable
private fun MetricBadge(
    label: String,
    value: String,
    accent: Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = accent
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
fun StudioBottomBar(
    currentTab: StudioTab,
    onTabSelected: (StudioTab) -> Unit,
    modifier: Modifier = Modifier
) {
    NavigationBar(
        modifier = modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .testTag("bottom_navigation_bar")
    ) {
        StudioTab.values().forEach { tab ->
            val isSelected = currentTab == tab
            NavigationBarItem(
                selected = isSelected,
                onClick = { onTabSelected(tab) },
                icon = {
                    val icon = when (tab) {
                        StudioTab.CHAT -> if (isSelected) Icons.Default.ChatBubble else Icons.Outlined.ChatBubbleOutline
                        StudioTab.CREATIVE -> Icons.Default.AutoAwesome
                        StudioTab.VISION -> if (isSelected) Icons.Default.Visibility else Icons.Outlined.Visibility
                        StudioTab.AUDIO -> if (isSelected) Icons.Default.Mic else Icons.Outlined.MicNone
                        StudioTab.GROUNDING -> if (isSelected) Icons.Default.TravelExplore else Icons.Outlined.TravelExplore
                        StudioTab.MADAWI -> if (isSelected) Icons.Default.Science else Icons.Outlined.Science
                    }
                    Icon(imageVector = icon, contentDescription = tab.label)
                },
                label = {
                    Text(
                        text = tab.label,
                        maxLines = 1,
                        fontSize = 10.sp
                    )
                },
                modifier = Modifier.testTag("nav_item_${tab.name.lowercase()}")
            )
        }
    }
}

@Composable
fun AspectRatioSelector(
    selectedRatio: String,
    onSelectRatio: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = "Aspect Ratio",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(AspectRatioOption.values()) { opt ->
                val isSelected = selectedRatio == opt.ratioValue
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectRatio(opt.ratioValue) },
                    label = { Text(opt.label, fontSize = 12.sp) },
                    modifier = Modifier.testTag("aspect_ratio_${opt.label}")
                )
            }
        }
    }
}

@Composable
fun ModelSelectorDropdown(
    selectedModel: String,
    onModelSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val models = listOf(
        "gemini-3.5-flash" to "General Tasks (Default)",
        "gemini-3.1-pro-preview" to "Complex Reasoning",
        "gemini-3.1-flash-lite" to "Low-Latency Fast"
    )

    Box(modifier = modifier) {
        AssistChip(
            onClick = { expanded = true },
            label = {
                Text(
                    text = "Model: $selectedModel",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            },
            modifier = Modifier.testTag("model_selector_chip")
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            models.forEach { (modelId, desc) ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(text = modelId, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(text = desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    onClick = {
                        onModelSelected(modelId)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
fun PersonaSelectorChips(
    selectedPersona: SystemPersona,
    onPersonaSelected: (SystemPersona) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = "Chatbot Role & System Instruction",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(PredefinedPersonas.list) { persona ->
                val isSelected = selectedPersona.id == persona.id
                FilterChip(
                    selected = isSelected,
                    onClick = { onPersonaSelected(persona) },
                    label = { Text(persona.name, fontSize = 12.sp) },
                    modifier = Modifier.testTag("persona_chip_${persona.id}")
                )
            }
        }
    }
}
