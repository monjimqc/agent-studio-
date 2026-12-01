package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AspectRatioSelector
import com.example.ui.theme.GeminiBlue
import com.example.ui.theme.GeminiCyan
import com.example.ui.theme.GeminiGold
import com.example.ui.theme.GeminiPurple
import com.example.ui.viewmodel.StudioUiState
import com.example.ui.viewmodel.StudioViewModel

@Composable
fun CreativeMediaScreen(
    viewModel: StudioViewModel,
    uiState: StudioUiState,
    modifier: Modifier = Modifier
) {
    var subTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Image Generation", "Veo Video", "Lyria Music")

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        TabRow(
            selectedTabIndex = subTab,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .testTag("creative_sub_tabs")
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = subTab == index,
                    onClick = { subTab = index },
                    text = { Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                    icon = {
                        val icon = when (index) {
                            0 -> Icons.Default.Image
                            1 -> Icons.Default.Movie
                            else -> Icons.Default.MusicNote
                        }
                        Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        when (subTab) {
            0 -> ImageGeneratorSection(viewModel, uiState)
            1 -> VideoGeneratorSection(viewModel, uiState)
            2 -> MusicGeneratorSection(viewModel, uiState)
        }
    }
}

@Composable
fun ImageGeneratorSection(
    viewModel: StudioViewModel,
    uiState: StudioUiState
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = GeminiPurple)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Image Creation & Aspect Ratio",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (uiState.isProImage) "Model: gemini-3-pro-image-preview (Studio Quality)" else "Model: gemini-3.1-flash-image-preview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Pro Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Studio Quality (Gemini 3 Pro)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = uiState.isProImage,
                    onCheckedChange = { viewModel.toggleProImage(it) },
                    modifier = Modifier.testTag("pro_image_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Aspect Ratio Selector
            AspectRatioSelector(
                selectedRatio = uiState.selectedAspectRatio,
                onSelectRatio = { viewModel.setAspectRatio(it) }
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Prompt
            OutlinedTextField(
                value = uiState.imagePrompt,
                onValueChange = { viewModel.updateImagePrompt(it) },
                label = { Text("Image Prompt") },
                placeholder = { Text("e.g. A futuristic glass observatory atop an alpine peak at sunset") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("image_prompt_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { viewModel.generateImage() },
                enabled = uiState.imagePrompt.isNotBlank() && !uiState.isImageLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generate_image_button")
            ) {
                if (uiState.isImageLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Synthesizing Image...")
                } else {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generate Image (${uiState.selectedAspectRatio})")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Display Box
            val ratioFloat = when (uiState.selectedAspectRatio) {
                "2:3" -> 2f / 3f
                "3:2" -> 3f / 2f
                "3:4" -> 3f / 4f
                "4:3" -> 4f / 3f
                "9:16" -> 9f / 16f
                "16:9" -> 16f / 9f
                "21:9" -> 21f / 9f
                else -> 1f
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratioFloat.coerceIn(0.5f, 2.3f))
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .testTag("image_preview_box")
            ) {
                if (!uiState.generatedImageBase64.isNullOrBlank()) {
                    val decodedBytes = Base64.decode(uiState.generatedImageBase64, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Generated Image",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.imageDescription ?: "Image preview will appear here (${uiState.selectedAspectRatio})",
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
fun VideoGeneratorSection(
    viewModel: StudioViewModel,
    uiState: StudioUiState
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Movie, contentDescription = null, tint = GeminiCyan)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Veo 3.1 Video Generation",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Model: veo-3.1-fast-generate-preview",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Aspect Ratio selection (16:9 or 9:16)
            Text(
                text = "Veo Video Aspect Ratio (Mandatory 16:9 or 9:16)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                listOf("16:9" to "Landscape", "9:16" to "Portrait").forEach { (ratio, label) ->
                    FilterChip(
                        selected = uiState.videoAspectRatio == ratio,
                        onClick = { viewModel.setVideoAspectRatio(ratio) },
                        label = { Text("$ratio ($label)") },
                        modifier = Modifier.testTag("video_aspect_$ratio")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = uiState.videoPrompt,
                onValueChange = { viewModel.updateVideoPrompt(it) },
                label = { Text("Video Prompt") },
                placeholder = { Text("e.g. A neon hologram of a cybernetic tiger walking in rainfall") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_prompt_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = { viewModel.generateVideo(animateFromImage = false) },
                    enabled = uiState.videoPrompt.isNotBlank() && !uiState.isVideoLoading,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("generate_video_button")
                ) {
                    if (uiState.isVideoLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Default.Movie, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Text to Video", fontSize = 12.sp)
                    }
                }

                Button(
                    onClick = { viewModel.generateVideo(animateFromImage = true) },
                    enabled = uiState.videoPrompt.isNotBlank() && !uiState.isVideoLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = GeminiCyan),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("animate_image_button")
                ) {
                    Icon(Icons.Default.Animation, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Animate Photo", fontSize = 12.sp)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Result
            AnimatedVisibility(visible = uiState.videoResult != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Veo Generation Status",
                            fontWeight = FontWeight.Bold,
                            color = GeminiCyan,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.videoResult ?: "",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MusicGeneratorSection(
    viewModel: StudioViewModel,
    uiState: StudioUiState
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = GeminiGold)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Lyria 3 Music Generation",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (uiState.isProMusic) "Model: lyria-3-pro-preview (Full Tracks)" else "Model: lyria-3-clip-preview (Short Clips up to 30s)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Pro Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Full Length Track (Lyria 3 Pro)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = uiState.isProMusic,
                    onCheckedChange = { viewModel.toggleProMusic(it) },
                    modifier = Modifier.testTag("pro_music_switch")
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = uiState.musicPrompt,
                onValueChange = { viewModel.updateMusicPrompt(it) },
                label = { Text("Music Prompt") },
                placeholder = { Text("e.g. Atmospheric synthwave soundtrack with retro pulse drums") },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("music_prompt_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { viewModel.generateMusic() },
                enabled = uiState.musicPrompt.isNotBlank() && !uiState.isMusicLoading,
                colors = ButtonDefaults.buttonColors(containerColor = GeminiGold),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("generate_music_button")
            ) {
                if (uiState.isMusicLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Composing Soundtrack...")
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Generate Music")
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            AnimatedVisibility(visible = uiState.musicResult != null) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Lyria Composition Ready",
                            fontWeight = FontWeight.Bold,
                            color = GeminiGold,
                            fontSize = 12.sp
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = uiState.musicResult ?: "",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
