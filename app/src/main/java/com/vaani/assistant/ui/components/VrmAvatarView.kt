package com.vaani.assistant.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.vaani.assistant.R
import com.vaani.assistant.data.model.AvatarEmotion
import com.vaani.assistant.data.model.AvatarPose
import com.vaani.assistant.data.model.CameraFraming
import com.vaani.assistant.data.model.VoicePhase
import com.vaani.assistant.ui.theme.VaaniColors
import java.io.File

/**
 * Offline Three.js + @pixiv/three-vrm 3D Avatar Showcase (v9.8).
 * Uses an OPAQUE theme-matched WebGL surface (alpha: false, preserveDrawingBuffer: true)
 * so Android 12–16 GPUs (Nothing OS / Adreno / Mali) ALWAYS render crisp 3D frames inside
 * clipped Compose shapes with ZERO blank transparent-compositor bugs!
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
    var modelLoaded by remember { mutableStateOf(false) }
    var errorDiag by remember { mutableStateOf<String?>(null) }

    val studioBgHex = if (VaaniColors.IsLight) "FAF0EE" else "171A24"
    val studioBgInt = if (VaaniColors.IsLight) AndroidColor.parseColor("#FAF0EE") else AndroidColor.parseColor("#171A24")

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

    LaunchedEffect(isReady, studioBgHex) {
        if (isReady) {
            webViewRef?.evaluateJavascript("window.vaaniSetBg('#$studioBgHex');", null)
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

    val infinite = rememberInfiniteTransition(label = "frame_halo")
    val glowPulse by infinite.animateFloat(
        initialValue = 0.72f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_pulse"
    )

    val outerShape = RoundedCornerShape(34.dp)
    val innerShape = RoundedCornerShape(28.dp)
    val accent = VaaniColors.DustyRed
    val frameTint = when {
        voicePhase == VoicePhase.LISTENING -> accent
        emotion == AvatarEmotion.SHY || emotion == AvatarEmotion.LOVE -> Color(0xFFE96F96)
        voicePhase == VoicePhase.SPEAKING -> VaaniColors.Sage
        else -> accent
    }

    // Cute Double-Halo Collectible Showcase Frame
    Box(
        modifier = modifier
            .size(size)
            .shadow(
                elevation = if (VaaniColors.IsLight) 16.dp else 10.dp,
                shape = outerShape,
                ambientColor = frameTint.copy(alpha = 0.28f),
                spotColor = frameTint.copy(alpha = 0.34f)
            )
            .clip(outerShape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        frameTint.copy(alpha = 0.55f * glowPulse),
                        Color.White.copy(alpha = if (VaaniColors.IsLight) 0.92f else 0.22f),
                        frameTint.copy(alpha = 0.40f * glowPulse)
                    )
                )
            )
            .padding(3.5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(innerShape)
                .background(Color(studioBgInt))
                .border(
                    width = 1.5.dp,
                    color = Color.White.copy(alpha = if (VaaniColors.IsLight) 0.95f else 0.18f),
                    shape = innerShape
                )
        ) {
            // Live 3D WebView (opaque theme-matched surface = works on ALL Android GPUs!)
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(studioBgInt)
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
                                    post {
                                        if (ok) {
                                            modelLoaded = true
                                            errorDiag = null
                                        } else {
                                            modelLoaded = false
                                            errorDiag = msg.take(60)
                                        }
                                    }
                                }

                                @JavascriptInterface
                                fun onDoubleTap() {
                                    post { onDoubleTap() }
                                }
                            },
                            "VaaniBridge"
                        )

                        webChromeClient = object : WebChromeClient() {
                            override fun onConsoleMessage(msg: ConsoleMessage?): Boolean {
                                if (msg?.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                                    val txt = msg.message().orEmpty()
                                    if (txt.isNotBlank() && !modelLoaded) {
                                        post { errorDiag = txt.take(60) }
                                    }
                                }
                                return true
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest
                            ): WebResourceResponse? {
                                val res = assetLoader.shouldInterceptRequest(request.url) ?: return null
                                val path = request.url.path.orEmpty().lowercase()
                                when {
                                    path.endsWith(".js") || path.endsWith(".mjs") -> res.mimeType = "application/javascript"
                                    path.endsWith(".html") -> res.mimeType = "text/html"
                                    path.endsWith(".vrm") || path.endsWith(".glb") -> res.mimeType = "application/octet-stream"
                                }
                                return res
                            }
                        }

                        val customFlag = if (!useBuiltinAnime && modelFile.exists()) "1" else "0"
                        loadUrl("https://appassets.androidplatform.net/assets/vrm_viewer.html?char=$characterTag&custom=$customFlag&bg=$studioBgHex")
                        webViewRef = this
                    }
                }
            )

            // Fallback portrait ON TOP while 3D initializes — guarantees ZERO blank box ever!
            AnimatedVisibility(
                visible = !modelLoaded,
                exit = fadeOut(tween(280)),
                modifier = Modifier.fillMaxSize()
            ) {
                Image(
                    painter = painterResource(R.drawable.vaani_base),
                    contentDescription = "Bhumika preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Tiny diagnostic pill ONLY if a WebGL/JS error occurs
            errorDiag?.let { err ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xCC000000))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(err, color = Color.White, fontSize = 9.sp, maxLines = 1)
                }
            }

            // Cute corner floating sparkle / heart badge
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = if (VaaniColors.IsLight) 0.85f else 0.16f))
                    .border(0.8.dp, frameTint.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (emotion == AvatarEmotion.SHY || emotion == AvatarEmotion.LOVE) {
                        Icons.Rounded.Favorite
                    } else {
                        Icons.Rounded.AutoAwesome
                    },
                    contentDescription = null,
                    tint = frameTint,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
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
