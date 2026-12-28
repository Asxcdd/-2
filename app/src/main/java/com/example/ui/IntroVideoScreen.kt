package com.example.ui

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface as ComposeSurface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import kotlinx.coroutines.delay
import java.util.concurrent.atomic.AtomicBoolean

private val IntroBackdropNavy = Color(0xFF051329)

@Composable
fun IntroVideoScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnFinished by rememberUpdatedState(onFinished)
    val finishedOnce = remember { AtomicBoolean(false) }

    val mediaPlayerRef = remember { arrayOfNulls<MediaPlayer>(1) }
    val surfaceRef = remember { arrayOfNulls<Surface>(1) }
    val isPreparedRef = remember { AtomicBoolean(false) }
    var isPreparedState by remember { mutableStateOf(false) }
    var videoDurationMs by remember { mutableIntStateOf(6_000) }
    val isLifecycleResumedRef = remember {
        AtomicBoolean(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    val finishIntro = remember {
        {
            if (finishedOnce.compareAndSet(false, true)) {
                runCatching {
                    val player = mediaPlayerRef[0]
                    if (player != null && isPreparedRef.get() && player.isPlaying) {
                        player.pause()
                    }
                }
                latestOnFinished()
            }
        }
    }

    val releasePlayer = remember {
        {
            isPreparedRef.set(false)
            runCatching {
                mediaPlayerRef[0]?.apply {
                    setOnPreparedListener(null)
                    setOnCompletionListener(null)
                    setOnErrorListener(null)
                    if (isPlaying) stop()
                    reset()
                    release()
                }
            }
            mediaPlayerRef[0] = null
            runCatching { surfaceRef[0]?.release() }
            surfaceRef[0] = null
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isLifecycleResumedRef.set(true)
                    val player = mediaPlayerRef[0]
                    if (player != null && isPreparedRef.get() && !finishedOnce.get()) {
                        runCatching {
                            if (!player.isPlaying) player.start()
                        }
                    }
                }

                Lifecycle.Event.ON_PAUSE -> {
                    isLifecycleResumedRef.set(false)
                    val player = mediaPlayerRef[0]
                    if (player != null && isPreparedRef.get()) {
                        runCatching {
                            if (player.isPlaying) player.pause()
                        }
                    }
                }

                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            releasePlayer()
        }
    }

    // Safety fallback so playback issues on unusual devices never trap the user,
    // without cutting the video short when emulator startup takes a couple seconds.
    LaunchedEffect(isPreparedState, videoDurationMs) {
        val timeoutMs = if (isPreparedState) videoDurationMs + 3_000L else 12_000L
        delay(timeoutMs)
        finishIntro()
    }

    val skipLabel = stringResource(R.string.intro_skip_button)
    val skipCd = stringResource(R.string.intro_skip_content_description)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(IntroBackdropNavy)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = true
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            if (finishedOnce.get()) return
                            releasePlayer()

                            val videoUri = Uri.parse(
                                "android.resource://${context.packageName}/${R.raw.gigatak_intro}"
                            )
                            val videoSurface = Surface(surfaceTexture)
                            surfaceRef[0] = videoSurface

                            val player = MediaPlayer()
                            mediaPlayerRef[0] = player

                            try {
                                player.setAudioAttributes(
                                    AudioAttributes.Builder()
                                        .setUsage(AudioAttributes.USAGE_MEDIA)
                                        .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                        .build()
                                )
                                player.setSurface(videoSurface)
                                player.setDataSource(context, videoUri)
                                player.isLooping = false
                                player.setVolume(1f, 1f)

                                player.setOnVideoSizeChangedListener { _, vw, vh ->
                                    applyCenterCropTransform(this@apply, vw, vh)
                                }
                                player.setOnPreparedListener { mp ->
                                    isPreparedRef.set(true)
                                    val duration = runCatching { mp.duration }.getOrDefault(6_000)
                                    videoDurationMs = if (duration > 0) duration else 6_000
                                    isPreparedState = true
                                    applyCenterCropTransform(
                                        this@apply,
                                        mp.videoWidth,
                                        mp.videoHeight
                                    )
                                    if (isLifecycleResumedRef.get() && !finishedOnce.get()) {
                                        runCatching { mp.start() }
                                    }
                                }
                                player.setOnCompletionListener {
                                    post { finishIntro() }
                                }
                                player.setOnErrorListener { _, _, _ ->
                                    post { finishIntro() }
                                    true
                                }
                                player.prepareAsync()
                            } catch (_: Exception) {
                                releasePlayer()
                                post { finishIntro() }
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surfaceTexture: SurfaceTexture,
                            width: Int,
                            height: Int
                        ) {
                            val player = mediaPlayerRef[0]
                            if (player != null && isPreparedRef.get()) {
                                applyCenterCropTransform(
                                    this@apply,
                                    player.videoWidth,
                                    player.videoHeight
                                )
                            }
                        }

                        override fun onSurfaceTextureDestroyed(
                            surfaceTexture: SurfaceTexture
                        ): Boolean {
                            releasePlayer()
                            return true
                        }

                        override fun onSurfaceTextureUpdated(surfaceTexture: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .minimumInteractiveComponentSize()
                .clickable(
                    role = Role.Button,
                    onClick = { finishIntro() }
                )
                .semantics { contentDescription = skipCd }
                .testTag("skip_intro_button"),
            contentAlignment = Alignment.Center
        ) {
            ComposeSurface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Black.copy(alpha = 0.28f),
                contentColor = Color.White
            ) {
                Text(
                    text = skipLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
                )
            }
        }
    }
}

private fun applyCenterCropTransform(
    textureView: TextureView,
    videoWidth: Int,
    videoHeight: Int
) {
    val viewWidth = textureView.width.toFloat()
    val viewHeight = textureView.height.toFloat()
    if (viewWidth <= 0f || viewHeight <= 0f || videoWidth <= 0 || videoHeight <= 0) return

    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val viewRatio = viewWidth / viewHeight

    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewRatio / videoRatio
    }

    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewWidth / 2f, viewHeight / 2f)
    textureView.setTransform(matrix)
}
