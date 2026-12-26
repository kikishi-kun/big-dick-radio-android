package com.example.ui.components

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.StudioBlue
import com.example.ui.theme.TextSecondary

enum class VideoSourceType(val label: String) {
    YOUTUBE("YouTube"),
    VIMEO("Vimeo"),
    TWITCH("Twitch"),
    DAILYMOTION("Dailymotion"),
    DIRECT_VIDEO("Direct Video"),
    WEB("Web Link"),
}

data class ParsedVideoSource(
    val type: VideoSourceType,
    val originalUrl: String,
    val embedUrl: String?,
    val baseOrigin: String,
    val videoId: String? = null,
)

object VideoSourceParser {
    private val youtubeRegex = Regex(
        """(?:(?:m\.|music\.|www\.)?youtube\.com/(?:watch\?.*?v=|embed/|shorts/|live/|v/)|youtu\.be/)([A-Za-z0-9_-]{11})""",
        RegexOption.IGNORE_CASE,
    )
    private val vimeoRegex = Regex(
        """vimeo\.com/(?:video/)?(\d+)""",
        RegexOption.IGNORE_CASE,
    )
    private val twitchVodRegex = Regex(
        """twitch\.tv/videos/(\d+)""",
        RegexOption.IGNORE_CASE,
    )
    private val twitchChannelRegex = Regex(
        """twitch\.tv/([A-Za-z0-9_]+)(?:\?.*)?$""",
        RegexOption.IGNORE_CASE,
    )
    private val dailymotionRegex = Regex(
        """(?:dailymotion\.com/video/|dai\.ly/)([A-Za-z0-9]+)""",
        RegexOption.IGNORE_CASE,
    )

    const val DEFAULT_APP_PACKAGE = "com.aistudio.bbcradio2.kxtmvr"

    private fun buildAppOrigin(appPackageName: String): String {
        val cleanPackage = appPackageName.trim().lowercase().ifBlank { DEFAULT_APP_PACKAGE }
        return "https://$cleanPackage"
    }

    private fun encodeUrlParam(value: String): String =
        java.net.URLEncoder.encode(value, "UTF-8")

    fun shouldAllowInlineNavigation(
        targetUrl: String,
        isMainFrame: Boolean,
        sourceType: VideoSourceType,
        allowedHost: String = "",
    ): Boolean {
        val parsedTarget = runCatching { java.net.URI(targetUrl) }.getOrNull() ?: return false
        val scheme = parsedTarget.scheme.orEmpty().lowercase()
        if (scheme != "https" && scheme != "http") return false
        val host = parsedTarget.host.orEmpty().lowercase()
        val path = parsedTarget.path.orEmpty().lowercase()

        if (!isMainFrame) {
            return true
        }

        return when (sourceType) {
            VideoSourceType.YOUTUBE -> {
                (host == "www.youtube.com" || host == "youtube.com" ||
                    host == "www.youtube-nocookie.com" || host == "youtube-nocookie.com") &&
                    path.startsWith("/embed/")
            }
            VideoSourceType.VIMEO -> host == "player.vimeo.com"
            VideoSourceType.TWITCH -> host == "player.twitch.tv"
            VideoSourceType.DAILYMOTION -> {
                (host == "www.dailymotion.com" || host == "dailymotion.com") &&
                    path.startsWith("/embed/")
            }
            VideoSourceType.DIRECT_VIDEO -> false
            VideoSourceType.WEB -> allowedHost.isNotBlank() && host == allowedHost.lowercase()
        }
    }

    fun parse(rawUrl: String, appPackageName: String = DEFAULT_APP_PACKAGE): ParsedVideoSource {
        val url = rawUrl.trim()
        val isHttp = url.startsWith("https://", ignoreCase = true) ||
            url.startsWith("http://", ignoreCase = true)
        if (!isHttp) {
            return ParsedVideoSource(VideoSourceType.WEB, url, null, buildAppOrigin(appPackageName))
        }

        youtubeRegex.find(url)?.groupValues?.getOrNull(1)?.let { id ->
            val appOrigin = buildAppOrigin(appPackageName)
            val encodedOrigin = encodeUrlParam(appOrigin)
            return ParsedVideoSource(
                type = VideoSourceType.YOUTUBE,
                originalUrl = url,
                embedUrl = "https://www.youtube.com/embed/$id?autoplay=1&playsinline=1&controls=1&fs=1&rel=0&enablejsapi=1&origin=$encodedOrigin&widget_referrer=$encodedOrigin",
                baseOrigin = "$appOrigin/",
                videoId = id,
            )
        }

        vimeoRegex.find(url)?.groupValues?.getOrNull(1)?.let { id ->
            return ParsedVideoSource(
                type = VideoSourceType.VIMEO,
                originalUrl = url,
                embedUrl = "https://player.vimeo.com/video/$id?autoplay=1&dnt=1&api=1",
                baseOrigin = "https://player.vimeo.com",
                videoId = id,
            )
        }

        twitchVodRegex.find(url)?.groupValues?.getOrNull(1)?.let { vodId ->
            return ParsedVideoSource(
                type = VideoSourceType.TWITCH,
                originalUrl = url,
                embedUrl = "https://player.twitch.tv/?video=$vodId&parent=localhost&autoplay=true",
                baseOrigin = "https://localhost",
                videoId = vodId,
            )
        }

        twitchChannelRegex.find(url)?.groupValues?.getOrNull(1)?.let { channel ->
            if (!channel.equals("directory", ignoreCase = true) && !channel.equals("downloads", ignoreCase = true)) {
                return ParsedVideoSource(
                    type = VideoSourceType.TWITCH,
                    originalUrl = url,
                    embedUrl = "https://player.twitch.tv/?channel=$channel&parent=localhost&autoplay=true",
                    baseOrigin = "https://localhost",
                    videoId = channel,
                )
            }
        }

        dailymotionRegex.find(url)?.groupValues?.getOrNull(1)?.let { id ->
            return ParsedVideoSource(
                type = VideoSourceType.DAILYMOTION,
                originalUrl = url,
                embedUrl = "https://www.dailymotion.com/embed/video/$id?autoplay=1",
                baseOrigin = "https://www.dailymotion.com",
                videoId = id,
            )
        }

        val lowerNoQuery = url.substringBefore("?").lowercase()
        if (
            lowerNoQuery.endsWith(".mp4") ||
            lowerNoQuery.endsWith(".webm") ||
            lowerNoQuery.endsWith(".m3u8") ||
            lowerNoQuery.endsWith(".mov")
        ) {
            return ParsedVideoSource(
                type = VideoSourceType.DIRECT_VIDEO,
                originalUrl = url,
                embedUrl = url,
                baseOrigin = "https://localhost",
            )
        }

        return ParsedVideoSource(
            type = VideoSourceType.WEB,
            originalUrl = url,
            embedUrl = url,
            baseOrigin = "https://localhost",
        )
    }

    private fun formatTwitchTime(seconds: Long): String {
        val h = seconds / 3600L
        val m = (seconds % 3600L) / 60L
        val s = seconds % 60L
        return "${h}h${m}m${s}s"
    }

    fun buildTimedEmbedUrl(source: ParsedVideoSource, startSeconds: Long): String {
        val base = source.embedUrl.orEmpty()
        val safeStart = startSeconds.coerceAtLeast(0L)
        if (safeStart <= 2L) return base
        return when (source.type) {
            VideoSourceType.YOUTUBE -> "$base&start=$safeStart"
            VideoSourceType.VIMEO -> "$base#t=${safeStart}s"
            VideoSourceType.TWITCH -> if (base.contains("video=")) "$base&time=${formatTwitchTime(safeStart)}" else base
            VideoSourceType.DAILYMOTION -> "$base&start=$safeStart"
            else -> base
        }
    }

    fun buildEmbedHtml(source: ParsedVideoSource, startSeconds: Long = 0L): String {
        val timedUrl = buildTimedEmbedUrl(source, startSeconds)
        val safeUrl = TextUtils.htmlEncode(timedUrl)
        val initialStart = startSeconds.coerceAtLeast(0L)
        return when (source.type) {
            VideoSourceType.YOUTUBE -> """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0"/>
                  <meta name="referrer" content="strict-origin-when-cross-origin"/>
                  <style>
                    html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}
                    iframe{position:fixed;inset:0;width:100%;height:100%;border:0;}
                  </style>
                </head>
                <body>
                  <iframe
                    id="ytplayer"
                    src="$safeUrl"
                    allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
                    referrerpolicy="strict-origin-when-cross-origin"
                    allowfullscreen>
                  </iframe>
                  <script>
                    (function() {
                      var initialStartSec = $initialStart;
                      var pageLoadMs = Date.now();
                      var player = null;
                      var didInitialSync = false;
                      var hasError = false;

                      function notifyMuted(muted) {
                        if (window.AndroidPlayerBridge && typeof window.AndroidPlayerBridge.onAutoplayMuted === 'function') {
                          window.AndroidPlayerBridge.onAutoplayMuted(!!muted);
                        }
                      }

                      function notifyEnded() {
                        if (window.AndroidPlayerBridge && typeof window.AndroidPlayerBridge.onVideoEnded === 'function') {
                          window.AndroidPlayerBridge.onVideoEnded();
                        }
                      }

                      function computeTargetSec(baseSec) {
                        if (baseSec <= 2) return 0;
                        return baseSec + Math.floor((Date.now() - pageLoadMs) / 1000);
                      }

                      function ensurePlaying() {
                        if (hasError || !player || typeof player.playVideo !== 'function') return;
                        try { player.playVideo(); } catch (e) {}
                        setTimeout(function() {
                          if (hasError) return;
                          try {
                            var st = typeof player.getPlayerState === 'function' ? player.getPlayerState() : -1;
                            if (st !== 1 && st !== 3 && st !== 0) {
                              if (typeof player.mute === 'function') player.mute();
                              player.playVideo();
                              notifyMuted(true);
                            }
                          } catch (e) {}
                        }, 1500);
                      }

                      window.__studioUnmute = function() {
                        if (!player) return;
                        try {
                          if (typeof player.unMute === 'function') player.unMute();
                          if (typeof player.setVolume === 'function') player.setVolume(100);
                          if (typeof player.playVideo === 'function') player.playVideo();
                        } catch (e) {}
                        notifyMuted(false);
                      };

                      window.__studioSyncTime = function(targetSec) {
                        if (hasError || !player || typeof player.getCurrentTime !== 'function') return;
                        try {
                          var dur = typeof player.getDuration === 'function' ? player.getDuration() : 0;
                          if (dur > 0 && targetSec >= dur - 3) return;
                          var cur = player.getCurrentTime() || 0;
                          if (targetSec > 2 && Math.abs(cur - targetSec) > 4) {
                            player.seekTo(targetSec, true);
                          }
                          var st = typeof player.getPlayerState === 'function' ? player.getPlayerState() : -1;
                          if (st !== 1 && st !== 3) {
                            ensurePlaying();
                          }
                        } catch (e) {}
                      };

                      window.onYouTubeIframeAPIReady = function() {
                        try {
                          player = new YT.Player('ytplayer', {
                            events: {
                              onReady: function(event) {
                                try {
                                  if (!didInitialSync) {
                                    didInitialSync = true;
                                    var target = computeTargetSec(initialStartSec);
                                    var dur = typeof event.target.getDuration === 'function' ? event.target.getDuration() : 0;
                                    if (target > 2 && (dur <= 0 || target < dur - 3)) {
                                      if (dur > 0) {
                                        event.target.seekTo(target, true);
                                      }
                                    }
                                  }
                                } catch (e) {}
                                ensurePlaying();
                              },
                              onStateChange: function(event) {
                                if (event.data === 1) {
                                  hasError = false;
                                  try {
                                    if (typeof event.target.isMuted === 'function' && !event.target.isMuted()) {
                                      notifyMuted(false);
                                    }
                                  } catch (e) {}
                                } else if (event.data === 0) {
                                  notifyEnded();
                                }
                              },
                              onError: function() {
                                hasError = true;
                              }
                            }
                          });
                        } catch (e) {}
                      };

                      var tag = document.createElement('script');
                      tag.src = 'https://www.youtube.com/iframe_api';
                      document.head.appendChild(tag);
                    })();
                  </script>
                </body>
                </html>
            """.trimIndent()

            VideoSourceType.DIRECT_VIDEO -> """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0"/>
                  <style>
                    html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;display:flex;align-items:center;justify-content:center;}
                    video{width:100%;height:100%;object-fit:contain;background:#000;}
                  </style>
                </head>
                <body>
                  <video id="v" src="$safeUrl" controls autoplay playsinline></video>
                  <script>
                    (function() {
                      var v = document.getElementById('v');
                      var initialStartSec = $initialStart;
                      var pageLoadMs = Date.now();
                      var didSeek = false;

                      function notifyMuted(muted) {
                        if (window.AndroidPlayerBridge && typeof window.AndroidPlayerBridge.onAutoplayMuted === 'function') {
                          window.AndroidPlayerBridge.onAutoplayMuted(!!muted);
                        }
                      }

                      function tryPlay() {
                        var p = v.play();
                        if (p && typeof p.catch === 'function') {
                          p.catch(function() {
                            v.muted = true;
                            notifyMuted(true);
                            v.play().catch(function() {});
                          });
                        }
                      }

                      v.addEventListener('loadedmetadata', function() {
                        if (!didSeek && initialStartSec > 2 && isFinite(v.duration) && v.duration > 0) {
                          var target = initialStartSec + Math.floor((Date.now() - pageLoadMs) / 1000);
                          if (target < v.duration - 2) {
                            v.currentTime = target;
                          }
                          didSeek = true;
                        }
                        tryPlay();
                      });

                      v.addEventListener('ended', function() {
                        if (window.AndroidPlayerBridge && typeof window.AndroidPlayerBridge.onVideoEnded === 'function') {
                          window.AndroidPlayerBridge.onVideoEnded();
                        }
                      });

                      window.__studioUnmute = function() {
                        v.muted = false;
                        notifyMuted(false);
                        v.play().catch(function() {});
                      };

                      window.__studioSyncTime = function(sec) {
                        if (isFinite(v.duration) && v.duration > 0 && sec >= v.duration - 2) return;
                        if (sec > 2 && Math.abs((v.currentTime || 0) - sec) > 4) {
                          v.currentTime = sec;
                        }
                        if (v.paused) tryPlay();
                      };

                      tryPlay();
                    })();
                  </script>
                </body>
                </html>
            """.trimIndent()

            else -> """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta name="viewport" content="width=device-width,initial-scale=1.0,maximum-scale=1.0"/>
                  <meta name="referrer" content="strict-origin-when-cross-origin"/>
                  <style>
                    html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}
                    iframe{position:fixed;inset:0;width:100%;height:100%;border:0;}
                  </style>
                </head>
                <body>
                  <iframe
                    id="embedframe"
                    src="$safeUrl"
                    allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
                    referrerpolicy="strict-origin-when-cross-origin"
                    allowfullscreen>
                  </iframe>
                  <script>
                    (function() {
                      var f = document.getElementById('embedframe');
                      f.addEventListener('load', function() {
                        try {
                          f.contentWindow.postMessage(JSON.stringify({ method: 'play' }), '*');
                        } catch (e) {}
                      });
                    })();
                  </script>
                </body>
                </html>
            """.trimIndent()
        }
    }
}

private class StagePlayerJsBridge(
    private val mainHandler: Handler,
    private val onAutoplayMutedChanged: (Boolean) -> Unit,
    private val onVideoEndedCallback: () -> Unit,
) {
    @JavascriptInterface
    fun onAutoplayMuted(muted: Boolean) {
        mainHandler.post { onAutoplayMutedChanged(muted) }
    }

    @JavascriptInterface
    fun onVideoEnded() {
        mainHandler.post { onVideoEndedCallback() }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun StageVideoPlayer(
    url: String,
    title: String,
    playbackKey: String = url,
    startPositionSeconds: Long = 0L,
    syncRevision: Long = 0L,
    onVideoEnded: (() -> Unit)? = null,
    isInPipMode: Boolean = false,
    keepAliveInPip: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val parsed = remember(url, context.packageName) { VideoSourceParser.parse(url, context.packageName) }
    val latestOnVideoEnded by rememberUpdatedState(onVideoEnded)
    val latestIsInPipMode by rememberUpdatedState(isInPipMode)
    val latestKeepAliveInPip by rememberUpdatedState(keepAliveInPip)
    var isMutedByAutoplay by remember(playbackKey) { mutableStateOf(false) }

    if (parsed.embedUrl == null) {
        Box(
            modifier = modifier
                .background(Color.Black)
                .testTag("stage_video_fallback"),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = "Can't embed this link directly",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                )
                Button(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(parsed.originalUrl)))
                        }
                    },
                ) {
                    Text("Open link")
                }
            }
        }
        return
    }

    val parsedHost = remember(parsed.originalUrl) {
        runCatching { Uri.parse(parsed.originalUrl).host.orEmpty().lowercase() }.getOrDefault("")
    }
    val latestParsedType by rememberUpdatedState(parsed.type)
    val latestParsedHost by rememberUpdatedState(parsedHost)
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val jsBridge = remember(mainHandler) {
        StagePlayerJsBridge(
            mainHandler = mainHandler,
            onAutoplayMutedChanged = { muted -> isMutedByAutoplay = muted },
            onVideoEndedCallback = { latestOnVideoEnded?.invoke() },
        )
    }

    val webView = remember(context) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            setBackgroundColor(AndroidColor.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            settings.setSupportMultipleWindows(false)
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(this, true) }
            addJavascriptInterface(jsBridge, "AndroidPlayerBridge")
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val target = request?.url ?: return false
                    val allowInline = VideoSourceParser.shouldAllowInlineNavigation(
                        targetUrl = target.toString(),
                        isMainFrame = request.isForMainFrame,
                        sourceType = latestParsedType,
                        allowedHost = latestParsedHost,
                    )
                    if (!allowInline) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, target))
                        }
                        return true
                    }
                    return false
                }
            }
            onResume()
        }
    }

    DisposableEffect(lifecycleOwner, webView, context) {
        val hostActivity = context.findActivity()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START,
                Lifecycle.Event.ON_RESUME,
                -> webView.onResume()
                Lifecycle.Event.ON_PAUSE -> {
                    val inPip = latestIsInPipMode ||
                        latestKeepAliveInPip ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && hostActivity?.isInPictureInPictureMode == true)
                    if (!inPip) {
                        webView.onPause()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && hostActivity?.isInPictureInPictureMode == true
                    if (!inPip) {
                        webView.onPause()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(webView) {
        onDispose {
            webView.removeJavascriptInterface("AndroidPlayerBridge")
            webView.stopLoading()
            webView.loadUrl("about:blank")
            webView.onPause()
            webView.destroy()
        }
    }

    // Live resync on the same video without reloading the iframe
    LaunchedEffect(syncRevision) {
        if (syncRevision > 0L && webView.tag == playbackKey) {
            val sec = startPositionSeconds.coerceAtLeast(0L)
            webView.evaluateJavascript(
                "window.__studioSyncTime && window.__studioSyncTime($sec);",
                null,
            )
        }
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { webView },
            update = { view ->
                val currentTag = view.tag as? String
                if (currentTag != playbackKey) {
                    view.tag = playbackKey
                    isMutedByAutoplay = false
                    if (parsed.type == VideoSourceType.WEB) {
                        view.loadUrl(parsed.originalUrl)
                    } else {
                        val html = VideoSourceParser.buildEmbedHtml(parsed, startPositionSeconds)
                        view.loadDataWithBaseURL(parsed.baseOrigin, html, "text/html", "UTF-8", null)
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("stage_video_player"),
        )

        if (isMutedByAutoplay && !isInPipMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .minimumInteractiveComponentSize()
                    .clickable {
                        isMutedByAutoplay = false
                        webView.evaluateJavascript("window.__studioUnmute && window.__studioUnmute();", null)
                    }
                    .testTag("stage_unmute_chip"),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.82f),
                    border = BorderStroke(1.dp, StudioBlue.copy(alpha = 0.75f)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeOff,
                            contentDescription = "Tap to unmute video",
                            tint = StudioBlue,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Tap to unmute",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

