package com.ningyvu.mteam.ui.screens.social

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SocialScreen(
    viewModel: SocialViewModel,
    webBaseUrl: String,
    scrollToTopTrigger: Int = 0,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val surfaceBgColor = MaterialTheme.colorScheme.background.toArgb()

    val normalizedBase = remember(webBaseUrl) { webBaseUrl.trimEnd('/') }
    val primaryHost = remember(normalizedBase) {
        Uri.parse(normalizedBase).host?.lowercase().orEmpty()
    }

    var loadProgress by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var currentUrl by remember { mutableStateOf("") }
    var pageError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lastRequestedUrl by remember { mutableStateOf("") }

    val activeTargetUrl = remember(normalizedBase, state.activeTab) {
        "$normalizedBase${state.activeTab.webPath}"
    }

    val isLoginPage = remember(currentUrl) {
        currentUrl.contains("/login", ignoreCase = true)
    }

    LaunchedEffect(Unit) {
        viewModel.refreshStats()
    }

    // Navigate WebView when user switches sub-tabs
    LaunchedEffect(activeTargetUrl, webViewRef) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (lastRequestedUrl != activeTargetUrl) {
            lastRequestedUrl = activeTargetUrl
            pageError = null
            wv.loadUrl(activeTargetUrl)
        }
    }

    // Re-tapping active bottom tab scrolls WebView smoothly to top
    LaunchedEffect(scrollToTopTrigger) {
        if (scrollToTopTrigger > 0) {
            webViewRef?.evaluateJavascript(
                "window.scrollTo({top: 0, behavior: 'smooth'});",
                null,
            )
        }
    }

    BackHandler(enabled = canGoBack) {
        webViewRef?.goBack()
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.statusBars,
        topBar = {
            TopAppBar(
                title = { Text("消息与好友", fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    if (canGoBack) {
                        IconButton(onClick = { webViewRef?.goBack() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回上一页")
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val composeUrl = "$normalizedBase/message/post"
                            lastRequestedUrl = composeUrl
                            pageError = null
                            webViewRef?.loadUrl(composeUrl)
                        },
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "写私信")
                    }
                    IconButton(
                        onClick = {
                            pageError = null
                            webViewRef?.reload()
                            viewModel.refreshStats()
                        },
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新")
                    }
                    IconButton(
                        onClick = {
                            val urlToOpen = currentUrl.ifBlank { activeTargetUrl }
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(urlToOpen)))
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "在浏览器中打开")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            TabRow(selectedTabIndex = state.activeTab.ordinal) {
                SocialTab.entries.forEach { tab ->
                    val badgeCount = when (tab) {
                        SocialTab.INBOX -> state.stats.unreadPm
                        SocialTab.SYSTEM -> state.stats.unreadSystem
                        else -> 0
                    }
                    Tab(
                        selected = state.activeTab == tab,
                        onClick = {
                            val target = "$normalizedBase${tab.webPath}"
                            if (state.activeTab == tab) {
                                // Re-tapping active sub-tab returns directly to that box's root page
                                lastRequestedUrl = target
                                pageError = null
                                webViewRef?.loadUrl(target)
                                viewModel.refreshStats()
                            } else {
                                viewModel.selectTab(tab)
                            }
                        },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 13.sp,
                                )
                                if (badgeCount > 0) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.error,
                                        shape = CircleShape,
                                    ) {
                                        Text(
                                            text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                                            color = MaterialTheme.colorScheme.onError,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
            }

            // Helpful banner shown only when M-Team redirects to /login for first-time web session
            AnimatedVisibility(visible = isLoginPage) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "站内信与好友需使用网页登录态，登录一次后会自动保存状态",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }

            if (isLoading && loadProgress in 1..99) {
                LinearProgressIndicator(
                    progress = { loadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            setBackgroundColor(surfaceBgColor)

                            val cookieManager = CookieManager.getInstance()
                            cookieManager.setAcceptCookie(true)
                            cookieManager.setAcceptThirdPartyCookies(this, true)

                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                setSupportZoom(true)
                                builtInZoomControls = true
                                displayZoomControls = false
                                cacheMode = WebSettings.LOAD_DEFAULT
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                                // Use standard mobile Chrome UA without the "; wv" token
                                userAgentString = userAgentString.replace("; wv", "")
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadProgress = newProgress
                                    isLoading = newProgress < 100
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                ): Boolean {
                                    val uri = request?.url ?: return false
                                    val scheme = uri.scheme?.lowercase().orEmpty()
                                    if (scheme != "http" && scheme != "https") {
                                        runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                        }
                                        return true
                                    }
                                    val host = uri.host?.lowercase().orEmpty()
                                    val isInAppAllowed = isMTeamOrAuthHost(host, primaryHost)
                                    if (!isInAppAllowed) {
                                        runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                        }
                                        return true
                                    }
                                    return false
                                }

                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    isLoading = true
                                    pageError = null
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                    canGoBack = view?.canGoBack() == true
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    loadProgress = 100
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    runCatching { CookieManager.getInstance().flush() }
                                    viewModel.scheduleStatsRefresh()
                                }

                                override fun doUpdateVisitedHistory(
                                    view: WebView?,
                                    url: String?,
                                    isReload: Boolean,
                                ) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                    canGoBack = view?.canGoBack() == true
                                    // SPA route change (e.g. clicking into /message/read marks item read)
                                    if (!isReload) {
                                        viewModel.scheduleStatsRefresh()
                                    }
                                }

                                override fun onReceivedError(
                                    view: WebView?,
                                    request: WebResourceRequest?,
                                    error: WebResourceError?,
                                ) {
                                    if (request?.isForMainFrame == true) {
                                        isLoading = false
                                        pageError = error?.description?.toString()?.takeIf { it.isNotBlank() }
                                            ?: "页面加载失败，请检查网络连接"
                                    }
                                }
                            }

                            webViewRef = this
                            lastRequestedUrl = activeTargetUrl
                            loadUrl(activeTargetUrl)
                        }
                    },
                    update = { wv ->
                        wv.setBackgroundColor(surfaceBgColor)
                    },
                )

                pageError?.let { errMsg ->
                    Surface(
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                modifier = Modifier.size(48.dp),
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = errMsg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                FilledTonalButton(
                                    onClick = {
                                        pageError = null
                                        webViewRef?.loadUrl(activeTargetUrl)
                                    },
                                ) {
                                    Text("重新加载")
                                }
                                FilledTonalButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(activeTargetUrl)),
                                            )
                                        }
                                    },
                                ) {
                                    Text("浏览器打开")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal fun isMTeamOrAuthHost(host: String, primaryHost: String): Boolean {
    if (host.isBlank()) return true
    if (host == primaryHost) return true
    if (host.endsWith(".m-team.cc") || host == "m-team.cc") return true
    if (host.endsWith(".m-team.io") || host == "m-team.io") return true
    // Allow standard Cloudflare challenge/auth hosts if needed during normal interactive login
    if (host.endsWith(".cloudflare.com") || host == "challenges.cloudflare.com") return true
    return false
}
