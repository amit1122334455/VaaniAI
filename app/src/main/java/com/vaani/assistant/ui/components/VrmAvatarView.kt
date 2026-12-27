package com.vaani.assistant.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.View
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.AvatarPose
import com.vaani.assistant.data.model.CameraFraming
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.theme.VaaniColors
import java.io.File

/**
 * Hardware-accelerated offline Three.js + @pixiv/three-vrm 3D Avatar stage.
 * Serves both bundled assets and user-imported .vrm / .glb models cleanly via
 * WebViewAssetLoader (https://appassets.androidplatform.net) with zero CORS issues.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun VrmAvatarView(
    modelFile: File,
    modelVersion: Int,
    emotion: AvatarEmotion,
    voicePhase: VoicePhase,
    mouthAmplitude: Float,
    pose: AvatarPose = AvatarPose.NATURAL,
    framing: CameraFraming = CameraFraming.BUST,
    accentHex: Long = 0xFFD65C56,
    size: Dp = 240.dp,
    useBuiltinAnime: Boolean = false,
    characterTag: String = "bhumika",
    onDoubleTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isReady by remember { mutableStateOf(false) }

    val assetLoader = remember(modelFile.parentFile) {
        val builder = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
        modelFile.parentFile?.let { dir ->
            if (!dir.exists()) dir.mkdirs()
            builder.addPathHandler("/models/", WebViewAssetLoader.InternalStoragePathHandler(context, dir))
        }
        builder.build()
    }

    val modelUrl = remember(modelFile.absolutePath, modelVersion) {
        "https://appassets.androidplatform.net/models/${modelFile.name}?v=$modelVersion"
    }

    LaunchedEffect(isReady, modelUrl, useBuiltinAnime, characterTag) {
        if (isReady) {
            if (!useBuiltinAnime && modelFile.exists()) {
                webViewRef?.evaluateJavascript("window.vaaniLoadModel('$modelUrl');", null)
            } else {
                webViewRef?.evaluateJavascript("window.vaaniShowBuiltinAnime('$characterTag');", null)
            }
        }
    }

    LaunchedEffect(isReady, emotion) {
        if (isReady) {
            webViewRef?.evaluateJavascript("window.vaaniSetEmotion('${emotion.tag}');", null)
        }
    }

    LaunchedEffect(isReady, voicePhase) {
        if (isReady) {
            webViewRef?.evaluateJavascript("window.vaaniSetVoicePhase('${voicePhase.name.lowercase()}');", null)
        }
    }

    LaunchedEffect(isReady, mouthAmplitude) {
        if (isReady) {
            val clamped = mouthAmplitude.coerceIn(0f, 1f)
            webViewRef?.evaluateJavascript("window.vaaniSetMouth($clamped);", null)
        }
    }

    LaunchedEffect(isReady, pose) {
        if (isReady) {
            webViewRef?.evaluateJavascript("window.vaaniSetPose('${pose.tag}');", null)
        }
    }

    LaunchedEffect(isReady, framing) {
        if (isReady) {
            webViewRef?.evaluateJavascript("window.vaaniSetFraming('${framing.tag}');", null)
        }
    }

    LaunchedEffect(isReady, accentHex) {
        if (isReady) {
            val hex = String.format("%06X", (accentHex and 0xFFFFFF))
            webViewRef?.evaluateJavascript("window.vaaniSetAccent('#$hex');", null)
        }
    }

    val borderColor = when {
        voicePhase == VoicePhase.LISTENING -> VaaniColors.DustyRed.copy(alpha = 0.72f)
        emotion == AvatarEmotion.SHY || emotion == AvatarEmotion.LOVE -> androidx.compose.ui.graphics.Color(0x99E07D82)
        voicePhase == VoicePhase.SPEAKING -> VaaniColors.Sage.copy(alpha = 0.55f)
        else -> VaaniColors.Border
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(22.dp))
            .background(VaaniColors.Background)
            .border(1.4.dp, borderColor, RoundedCornerShape(22.dp))
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setLayerType(View.LAYER_TYPE_HARDWARE, null)
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mediaPlaybackRequiresUserGesture = false

                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun onReady() {
                                post { isReady = true }
                            }

                            @JavascriptInterface
                            fun onModelLoaded(ok: Boolean, msg: String) {
                                // Ready
                            }

                            @JavascriptInterface
                            fun onDoubleTap() {
                                post { onDoubleTap() }
                            }
                        },
                        "VaaniBridge"
                    )

                    webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest
                        ): WebResourceResponse? {
                            return assetLoader.shouldInterceptRequest(request.url)
                        }
                    }

                    loadUrl("https://appassets.androidplatform.net/assets/vrm_viewer.html")
                    webViewRef = this
                }
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                removeJavascriptInterface("VaaniBridge")
                destroy()
            }
            webViewRef = null
        }
    }
}
