package com.haven.app.ui.news

import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebSettings
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.haven.app.data.model.NewsArticle
import com.haven.app.ui.theme.Motion

@Composable
fun ArticleWebViewOverlay(
    article: NewsArticle?,
    onDismiss: () -> Unit
) {
    BackHandler(enabled = article != null) { onDismiss() }

    // Retain the last non-null article so the exit animation still has content to show
    // instead of going blank the instant `article` is set back to null.
    var lastArticle by remember { mutableStateOf(article) }
    LaunchedEffect(article) { if (article != null) lastArticle = article }

    AnimatedVisibility(
        visible = article != null,
        enter = slideInVertically(initialOffsetY = { it }, animationSpec = Motion.overlayEnter) +
            fadeIn(animationSpec = Motion.fadeIn),
        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = Motion.overlayExit) +
            fadeOut(animationSpec = Motion.fadeOut)
    ) {
        val current = lastArticle ?: return@AnimatedVisibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = current.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Keyed on the URL so each article gets a fresh WebView that loads exactly once in
                // `factory`. The previous `update { if (webView.url != current.url) loadUrl(...) }`
                // could loop: news links (Google News especially) redirect, so after loading,
                // webView.url no longer equals the article URL and every recomposition re-triggered
                // the load. A new WebView per article also avoids carrying page state between them.
                key(current.url) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                // JavaScript stays on — most news sites render nothing without it —
                                // so everything around it is locked down instead: no reading local
                                // files or content providers, no silently-downgraded HTTP subresources
                                // on an HTTPS page, and Safe Browsing left on.
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                settings.safeBrowsingEnabled = true
                                webViewClient = object : WebViewClient() {
                                    // Only allow navigation within http/https — blocks scheme
                                    // hijacking (intent://, file://, javascript:, etc.) from
                                    // article pages or their embedded content.
                                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                                        val scheme = request.url.scheme?.lowercase()
                                        return scheme != "http" && scheme != "https"
                                    }
                                }
                                loadUrl(current.url)
                            }
                        },
                        onRelease = { it.destroy() }
                    )
                }
            }
        }
    }
}
