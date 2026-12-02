package com.locstudio.autoreup.ui.components

import android.net.Uri
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.locstudio.autoreup.R
import com.locstudio.autoreup.ui.theme.NeoPalette
import java.io.File

@OptIn(UnstableApi::class)
@Composable
fun VideoPreviewPlayer(
    filePath: String,
    modifier: Modifier = Modifier,
    isPaused: Boolean = false
) {
    val context = LocalContext.current

    val player = remember(filePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(filePath))))
            repeatMode = Player.REPEAT_MODE_ALL
            playWhenReady = !isPaused
            volume = 1f
            prepare()
        }
    }

    LaunchedEffect(player, isPaused) {
        player.playWhenReady = !isPaused
        if (isPaused) {
            player.pause()
        } else {
            player.play()
        }
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .widthIn(max = 260.dp)
            .aspectRatio(9f / 16f)
            .clip(shape)
            .background(Color.Black)
            .border(2.5.dp, NeoPalette.Ink, shape)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = true
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    this.player = player
                }
            },
            update = { view ->
                view.player = player
            }
        )
    }
}

/**
 * TextureView-backed looping player without playback controls so draggable Compose
 * watermark overlays render crisply above the video frame without SurfaceView z-fighting.
 */
@OptIn(UnstableApi::class)
@Composable
fun TextureVideoStage(
    filePath: String,
    isMuted: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val player = remember(filePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(File(filePath))))
            repeatMode = Player.REPEAT_MODE_ALL
            playWhenReady = true
            volume = if (isMuted) 0f else 1f
            prepare()
        }
    }

    LaunchedEffect(player, isMuted) {
        player.volume = if (isMuted) 0f else 1f
    }

    DisposableEffect(player) {
        onDispose {
            player.release()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            (LayoutInflater.from(ctx).inflate(R.layout.view_texture_player, null) as PlayerView).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                this.player = player
            }
        },
        update = { view ->
            view.player = player
        }
    )
}
