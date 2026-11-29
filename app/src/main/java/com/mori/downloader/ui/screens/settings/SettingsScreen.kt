package com.mori.downloader.ui.screens.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mori.downloader.BuildConfig
import com.mori.downloader.ui.components.AlisaCard
import com.mori.downloader.ui.components.MoriSectionHeader

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenGuide: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activePage by viewModel.activePage.collectAsStateWithLifecycle()
    val cacheSize by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val latencyText by viewModel.latencyText.collectAsStateWithLifecycle()
    val isCheckingLatency by viewModel.isCheckingLatency.collectAsStateWithLifecycle()
    val isCheckingUpdate by viewModel.isCheckingUpdate.collectAsStateWithLifecycle()
    val isCheckingScraper by viewModel.isCheckingScraper.collectAsStateWithLifecycle()
    val updateResult by viewModel.updateResult.collectAsStateWithLifecycle()
    val remoteSkins by viewModel.remoteSkins.collectAsStateWithLifecycle()
    val isLoadingSkins by viewModel.isLoadingSkinCatalog.collectAsStateWithLifecycle()
    val isInstallingSkin by viewModel.isInstallingSkin.collectAsStateWithLifecycle()

    if (activePage != null) {
        BackHandler { viewModel.openPage(null) }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (activePage == null) {
                MoriSectionHeader(
                    title = "Pengaturan",
                    subtitle = "Sesuaikan tampilan skin, penyimpanan, privasi & server scraper",
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SettingsMenuItem(
                        icon = Icons.Default.Palette,
                        title = "Tampilan, Tema & Skin",
                        subtitle = if (settings.darkMode) "Mode Gelap • Skin: ${settings.activeSkinId}" else "Mode Terang • Skin: ${settings.activeSkinId}",
                        tag = "settings_menu_look",
                        onClick = { viewModel.openPage(SettingsSubPage.LOOK_FEEL) },
                    )
                    SettingsMenuItem(
                        icon = Icons.Default.Folder,
                        title = "Penyimpanan & Unduhan",
                        subtitle = "${settings.downloadSubfolder} • ${settings.concurrentLimit} unduhan serentak",
                        tag = "settings_menu_storage",
                        onClick = { viewModel.openPage(SettingsSubPage.STORAGE) },
                    )
                    SettingsMenuItem(
                        icon = Icons.Default.Security,
                        title = "Umum, Pemutaran & Privasi",
                        subtitle = if (settings.privacyLockEnabled) "Terkunci (${settings.lockType.label})" else "Tempel otomatis, Pratinjau langsung & Kunci",
                        tag = "settings_menu_privacy",
                        onClick = { viewModel.openPage(SettingsSubPage.GENERAL_PRIVACY) },
                    )
                    SettingsMenuItem(
                        icon = Icons.Default.Wifi,
                        title = "Jaringan, Server & Scraper",
                        subtitle = "Server: ${serverLabel(settings.preferredServer)} • Scraper v${settings.scraperManifestVersion}",
                        tag = "settings_menu_network",
                        onClick = { viewModel.openPage(SettingsSubPage.NETWORK) },
                    )
                    SettingsMenuItem(
                        icon = Icons.Default.Info,
                        title = "Tentang & Bantuan",
                        subtitle = "Alisa v${BuildConfig.VERSION_NAME} • KruzenLab & Panduan",
                        tag = "settings_menu_about",
                        onClick = { viewModel.openPage(SettingsSubPage.ABOUT) },
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = { viewModel.openPage(null) },
                        modifier = Modifier.testTag("settings_back_btn"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali ke Pengaturan")
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(activePage!!.title, style = MaterialTheme.typography.titleLarge)
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 84.dp),
                ) {
                    when (activePage!!) {
                        SettingsSubPage.LOOK_FEEL -> LookAndFeelSubPage(
                            settings = settings,
                            remoteSkins = remoteSkins,
                            isLoadingSkins = isLoadingSkins,
                            isInstallingSkin = isInstallingSkin,
                            vm = viewModel,
                        )
                        SettingsSubPage.STORAGE -> StorageSubPage(settings, cacheSize, viewModel)
                        SettingsSubPage.GENERAL_PRIVACY -> GeneralAndPrivacySubPage(settings, viewModel)
                        SettingsSubPage.NETWORK -> NetworkSubPage(settings, latencyText, isCheckingLatency, isCheckingScraper, viewModel)
                        SettingsSubPage.ABOUT -> AboutSubPage(isCheckingUpdate, viewModel, onOpenGuide)
                    }
                }
            }
        }
    }

    updateResult?.let { upd ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissUpdateDialog() },
            title = { Text(if (upd.isNewer) "Pembaruan Tersedia (${upd.latestTag})" else "Versi Terbaru (${upd.latestTag})") },
            text = {
                Text(
                    if (upd.notes.isNotBlank()) upd.notes
                    else "Versi terpasang saat ini: v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissUpdateDialog()
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(upd.releaseUrl)))
                        }
                    }
                ) { Text("Lihat Rilis") }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissUpdateDialog() }) { Text("Tutup") }
            },
        )
    }
}

private fun serverLabel(code: String): String = when (code) {
    "1" -> "Server 1"
    "2" -> "Server 2"
    "3" -> "Server Aixi"
    else -> "Tanya Setiap Kali"
}

@Composable
private fun SettingsMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
) {
    AlisaCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag(tag),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
