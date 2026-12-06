package com.mistdream.mistnote.ui.editor

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.mistdream.mistnote.markdown.luminanceApprox
import org.json.JSONObject

fun isMermaidLanguage(language: String): Boolean =
    language.trim().equals("mermaid", ignoreCase = true)

const val DEFAULT_MERMAID_TEMPLATE =
    "flowchart TD\n    A[开始] --> B{条件判断}\n    B -->|是| C[执行任务]\n    B -->|否| D[结束]"

private class MermaidJsBridge(
    private val mainHandler: Handler,
    private val onRenderedHeight: (Float) -> Unit,
    private val onRenderError: (String) -> Unit
) {
    @JavascriptInterface
    fun onRendered(cssHeightPx: Float) {
        mainHandler.post { onRenderedHeight(cssHeightPx) }
    }

    @JavascriptInterface
    fun onError(message: String) {
        mainHandler.post { onRenderError(message) }
    }
}

private fun Color.toCssHex(): String {
    val rgb = toArgb() and 0xFFFFFF
    return String.format("#%06X", rgb)
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MermaidDiagramView(
    code: String,
    isDark: Boolean,
    primaryColor: Color,
    surfaceColor: Color,
    onSurfaceColor: Color,
    outlineColor: Color,
    interactiveZoom: Boolean = false,
    modifier: Modifier = Modifier
) {
    val trimmedCode = code.trim()
    var renderedHeightDp by remember { mutableStateOf(160.dp) }
    var renderError by remember(trimmedCode) { mutableStateOf<String?>(null) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }

    val primaryHex = remember(primaryColor) { primaryColor.toCssHex() }
    val surfaceHex = remember(surfaceColor) { surfaceColor.toCssHex() }
    val onSurfaceHex = remember(onSurfaceColor) { onSurfaceColor.toCssHex() }
    val outlineHex = remember(outlineColor) { outlineColor.toCssHex() }
    val nodeBgHex = remember(isDark) { if (isDark) "#2A303C" else "#EEF2FA" }
    val clusterBgHex = remember(isDark) { if (isDark) "#1E222B" else "#F7F9FD" }
    val themeSig = "$isDark|$primaryHex|$surfaceHex|$onSurfaceHex|$outlineHex|$interactiveZoom"

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.let { wv ->
                wv.stopLoading()
                wv.removeJavascriptInterface("MistMermaid")
                wv.destroy()
            }
            webViewRef = null
        }
    }

    val bridge = remember {
        MermaidJsBridge(
            mainHandler = mainHandler,
            onRenderedHeight = { h ->
                renderError = null
                renderedHeightDp = (h + 16f).coerceIn(72f, 640f).dp
            },
            onRenderError = { msg ->
                renderError = msg.ifBlank { "Mermaid 语法解析失败" }
            }
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        val boxModifier = if (interactiveZoom) {
            Modifier.fillMaxSize()
        } else {
            Modifier
                .fillMaxWidth()
                .height(renderedHeightDp)
        }

        Box(modifier = boxModifier) {
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(AndroidColor.TRANSPARENT)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = false
                        settings.allowFileAccess = true
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        if (interactiveZoom) {
                            settings.setSupportZoom(true)
                            settings.builtInZoomControls = true
                            settings.displayZoomControls = false
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                        } else {
                            isVerticalScrollBarEnabled = false
                            isHorizontalScrollBarEnabled = false
                            settings.setSupportZoom(false)
                            settings.builtInZoomControls = false
                        }
                        addJavascriptInterface(bridge, "MistMermaid")
                        webViewRef = this
                    }
                },
                update = { wv ->
                    val desiredKey = "$themeSig::$trimmedCode"
                    if (wv.tag != desiredKey) {
                        wv.tag = desiredKey
                        val html = buildMermaidHtml(
                            code = trimmedCode,
                            isDark = isDark,
                            primaryHex = primaryHex,
                            surfaceHex = surfaceHex,
                            onSurfaceHex = onSurfaceHex,
                            outlineHex = outlineHex,
                            nodeBgHex = nodeBgHex,
                            clusterBgHex = clusterBgHex,
                            interactiveZoom = interactiveZoom
                        )
                        wv.loadDataWithBaseURL(
                            "file:///android_asset/",
                            html,
                            "text/html",
                            "UTF-8",
                            null
                        )
                    }
                },
                onRelease = { wv ->
                    wv.stopLoading()
                    wv.removeJavascriptInterface("MistMermaid")
                    wv.destroy()
                    if (webViewRef === wv) webViewRef = null
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        renderError?.let { err ->
            Spacer(Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "图表语法提示：$err",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun FullScreenMermaidPreviewOverlay(
    code: String,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val colorScheme = MaterialTheme.colorScheme
    val isDark = colorScheme.background.luminanceApprox() < 0.35f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(85f)
            .background(colorScheme.surface.copy(alpha = 0.98f))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        MermaidDiagramView(
            code = code,
            isDark = isDark,
            primaryColor = colorScheme.primary,
            surfaceColor = colorScheme.surface,
            onSurfaceColor = colorScheme.onSurface,
            outlineColor = colorScheme.outlineVariant,
            interactiveZoom = true,
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 56.dp, bottom = 16.dp, start = 8.dp, end = 8.dp)
        )

        Surface(
            onClick = onDismiss,
            shape = CircleShape,
            color = colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
        ) {
            Text(
                text = "关闭预览",
                style = MaterialTheme.typography.labelLarge,
                color = colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}

private fun buildMermaidHtml(
    code: String,
    isDark: Boolean,
    primaryHex: String,
    surfaceHex: String,
    onSurfaceHex: String,
    outlineHex: String,
    nodeBgHex: String,
    clusterBgHex: String,
    interactiveZoom: Boolean
): String {
    val quotedCode = JSONObject.quote(code)
    val overflowCss = if (interactiveZoom) "auto" else "hidden"
    val bodyMinHeight = if (interactiveZoom) "100vh" else "auto"
    val svgWidthStyle = if (interactiveZoom) "max-width:none;" else "max-width:100%;height:auto;"

    return """
<!DOCTYPE html>
<html>
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=${if (interactiveZoom) "yes" else "no"}" />
<style>
  html, body {
    margin: 0;
    padding: 0;
    background: transparent;
    overflow: $overflowCss;
    color: $onSurfaceHex;
    font-family: sans-serif;
  }
  #wrap {
    display: flex;
    justify-content: center;
    align-items: ${if (interactiveZoom) "center" else "flex-start"};
    min-height: $bodyMinHeight;
    padding: ${if (interactiveZoom) "16px" else "6px 4px"};
    box-sizing: border-box;
  }
  #graph svg {
    $svgWidthStyle
    display: block;
  }
</style>
<script src="file:///android_asset/mermaid.min.js"></script>
</head>
<body>
<div id="wrap"><div id="graph"></div></div>
<script>
(async function() {
  try {
    if (!window.mermaid) {
      if (window.MistMermaid) window.MistMermaid.onError("Mermaid 渲染库未加载");
      return;
    }
    mermaid.initialize({
      startOnLoad: false,
      securityLevel: 'strict',
      theme: 'base',
      darkMode: $isDark,
      themeVariables: {
        primaryColor: '$nodeBgHex',
        primaryTextColor: '$onSurfaceHex',
        primaryBorderColor: '$primaryHex',
        lineColor: '$primaryHex',
        secondaryColor: '$clusterBgHex',
        tertiaryColor: '$surfaceHex',
        background: 'transparent',
        mainBkg: '$nodeBgHex',
        nodeBorder: '$primaryHex',
        clusterBkg: '$clusterBgHex',
        clusterBorder: '$outlineHex',
        titleColor: '$onSurfaceHex',
        edgeLabelBackground: '$surfaceHex',
        textColor: '$onSurfaceHex'
      }
    });
    const src = $quotedCode;
    const result = await mermaid.render('mist_mmd_' + Date.now(), src);
    const el = document.getElementById('graph');
    el.innerHTML = result.svg;
    requestAnimationFrame(() => {
      const rect = document.getElementById('wrap').getBoundingClientRect();
      const h = Math.max(72, Math.ceil(rect.height));
      if (window.MistMermaid) window.MistMermaid.onRendered(h);
    });
  } catch (e) {
    const msg = (e && e.message) ? String(e.message) : String(e);
    if (window.MistMermaid) window.MistMermaid.onError(msg);
  }
})();
</script>
</body>
</html>
    """.trimIndent()
}
