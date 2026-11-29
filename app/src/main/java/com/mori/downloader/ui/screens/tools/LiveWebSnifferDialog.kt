package com.mori.downloader.ui.screens.tools

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mori.downloader.data.tools.NetworkToolsEngine
import com.mori.downloader.data.tools.SniffedMediaItem

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LiveWebSnifferDialog(
    initialUrl: String,
    networkEngine: NetworkToolsEngine,
    capturedCount: Int,
    onMediaCaptured: (SniffedMediaItem) -> Unit,
    onDismiss: () -> Unit,
) {
    var address by remember {
        mutableStateOf(
            initialUrl.trim().let {
                when {
                    it.isBlank() -> "https://example.com"
                    it.startsWith("http") -> it
                    else -> "https://$it"
                }
            }
        )
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var localCaptureCount by remember { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("live_sniffer_back_btn"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Tutup browser")
                    }
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small,
                    )
                    IconButton(
                        onClick = {
                            val target = if (address.startsWith("http")) address else "https://$address"
                            webViewRef?.loadUrl(target)
                        },
                        modifier = Modifier.testTag("live_sniffer_go_btn"),
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat ulang URL")
                    }
                }

                if (isLoading) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Tertangkap: $localCaptureCount baru (Total: $capturedCount)",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("live_sniffer_done_btn"),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Lihat Daftar")
                        }
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false

                            val bridge = object {
                                @JavascriptInterface
                                fun reportMedia(url: String, kind: String) {
                                    if (url.startsWith("http") && !networkEngine.isAdOrTracker(url)) {
                                        localCaptureCount++
                                        onMediaCaptured(SniffedMediaItem(url, kind, "DOM Langsung"))
                                    }
                                }
                            }
                            addJavascriptInterface(bridge, "AlisaSniffer")

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                                    isLoading = true
                                    if (!url.isNullOrBlank()) address = url
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    view?.evaluateJavascript(
                                        """
                                        (function() {
                                          try {
                                            document.querySelectorAll('video, video source').forEach(function(el) {
                                              var s = el.currentSrc || el.src;
                                              if (s && s.indexOf('http') === 0) AlisaSniffer.reportMedia(s, 'video');
                                            });
                                            document.querySelectorAll('audio, audio source').forEach(function(el) {
                                              var s = el.currentSrc || el.src;
                                              if (s && s.indexOf('http') === 0) AlisaSniffer.reportMedia(s, 'audio');
                                            });
                                          } catch(e) {}
                                        })();
                                        """.trimIndent(),
                                        null
                                    )
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): WebResourceResponse? {
                                    val reqUrl = request?.url?.toString().orEmpty()
                                    if (reqUrl.startsWith("http") && !networkEngine.isAdOrTracker(reqUrl)) {
                                        val lower = reqUrl.lowercase().substringBefore('?')
                                        val kind = when {
                                            lower.endsWith(".mp4") || lower.endsWith(".webm") || lower.endsWith(".m3u8") -> "video"
                                            lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav") || lower.endsWith(".ogg") -> "audio"
                                            else -> null
                                        }
                                        if (kind != null) {
                                            localCaptureCount++
                                            onMediaCaptured(SniffedMediaItem(reqUrl, kind, "Jaringan"))
                                        }
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }
                            }

                            loadUrl(address)
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}
