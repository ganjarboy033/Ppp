package com.mori.downloader.ui.screens.tools

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mori.downloader.ui.components.AlisaCard
import com.mori.downloader.ui.components.MoriSectionHeader

@Composable
fun ToolsScreen(
    viewModel: ToolsViewModel,
    onShowToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val activeTool = state.activeTool

    if (activeTool != null) {
        BackHandler { viewModel.openTool(null) }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (activeTool == null) {
                MoriSectionHeader(
                    title = "Alat & Utilitas",
                    subtitle = "11 utilitas media lokal, remix 8D & pencarian jaringan",
                )

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 164.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(MoriTool.entries, key = { it.id }) { tool ->
                        AlisaCard(
                            onClick = { viewModel.openTool(tool) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tool_card_${tool.id}"),
                        ) {
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = toolIcon(tool),
                                        contentDescription = tool.title,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = tool.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tool.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { viewModel.openTool(null) },
                        modifier = Modifier.testTag("tool_back_btn"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali ke Daftar Alat")
                    }
                    Spacer(Modifier.width(4.dp))
                    Column {
                        Text(activeTool.title, style = MaterialTheme.typography.titleLarge)
                        Text(activeTool.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 84.dp),
                ) {
                    when (activeTool) {
                        MoriTool.VIDEO_COMPRESSOR -> VideoCompressorPanel(state, viewModel)
                        MoriTool.AUDIO_EXTRACTOR -> AudioExtractorPanel(state, viewModel)
                        MoriTool.FPS_CONVERTER -> FpsConverterPanel(state, viewModel)
                        MoriTool.IMAGE_CONVERTER -> ImageConverterPanel(state, viewModel)
                        MoriTool.PDF_COMPRESSOR -> PdfCompressorPanel(state, viewModel)
                        MoriTool.MIXTOOLS_STUDIO -> MixToolsStudioPanel(state, viewModel)
                        MoriTool.WEB_SNIFFER -> WebSnifferPanel(state, viewModel, onShowToast)
                        MoriTool.SAFELINKU -> SafelinkuPanel(state, viewModel, onShowToast)
                        MoriTool.TIKTOK_FINDER -> TikTokFinderPanel(state, viewModel, onShowToast)
                        MoriTool.ANIME_SEARCH -> AnimeSearchPanel(state, viewModel)
                        MoriTool.USERNAME_CHECKER -> UsernameCheckerPanel(state, viewModel)
                    }
                }
            }
        }
    }
}

private fun toolIcon(tool: MoriTool): ImageVector = when (tool) {
    MoriTool.VIDEO_COMPRESSOR -> Icons.Default.Compress
    MoriTool.AUDIO_EXTRACTOR -> Icons.Default.AudioFile
    MoriTool.FPS_CONVERTER -> Icons.Default.Speed
    MoriTool.IMAGE_CONVERTER -> Icons.Default.Image
    MoriTool.PDF_COMPRESSOR -> Icons.Default.PictureAsPdf
    MoriTool.MIXTOOLS_STUDIO -> Icons.Default.GraphicEq
    MoriTool.WEB_SNIFFER -> Icons.Default.Radar
    MoriTool.SAFELINKU -> Icons.Default.Link
    MoriTool.TIKTOK_FINDER -> Icons.Default.PersonSearch
    MoriTool.ANIME_SEARCH -> Icons.Default.ImageSearch
    MoriTool.USERNAME_CHECKER -> Icons.Default.AlternateEmail
}
