package `in`.melo.presentation.screens

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.navigation.NavHostController
import `in`.melo.R
import `in`.melo.data.youtube.YouTubeMusic
import `in`.melo.data.youtube.YouTubeStream
import `in`.melo.data.youtube.YouTubeWatchPage
import `in`.melo.data.youtube.YouTubeWeb
import `in`.melo.presentation.navigation.Screen
import `in`.melo.presentation.navigation.navigateSafely
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import `in`.melo.presentation.icons.MeloIcons
import `in`.melo.presentation.viewmodel.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * The picture of a YouTube video, from its muxed stream. Audio playback pauses while it is open,
 * since the video carries its own sound.
 */
@OptIn(UnstableApi::class)
@Composable
fun YouTubeVideoScreen(ui: PlayerViewModel, navController: NavHostController, videoId: String) {
    val context = LocalContext.current
    var stream by remember(videoId) { mutableStateOf<YouTubeStream?>(null) }
    var failed by remember(videoId) { mutableStateOf(false) }
    var page by remember(videoId) { mutableStateOf<YouTubeWatchPage?>(null) }
    LaunchedEffect(videoId) {
        page = withContext(Dispatchers.IO) { runCatching { YouTubeWeb.watch(videoId) }.getOrNull() }
    }
    LaunchedEffect(videoId) {
        if (ui.stablePlayerState.value.isPlaying) ui.playPause()
        try {
            stream = withContext(Dispatchers.IO) { YouTubeMusic.video(videoId) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val player = remember(stream) {
        stream?.let { resolved ->
            // The address only works with the user agent of the client that obtained it.
            val http = OkHttpDataSource.Factory(YouTubeMusic.http).setUserAgent(resolved.userAgent)
            val source = DefaultMediaSourceFactory(`in`.melo.playback.RangedHttpDataSource.Factory(http))
            // Audio focus: the music player and the video pause each other instead of playing together.
            val audio = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build()
            ExoPlayer.Builder(context).setMediaSourceFactory(source).setAudioAttributes(audio, true).build().apply {
                setMediaItem(MediaItem.fromUri(resolved.url))
                prepare()
                playWhenReady = true
            }
        }
    }
    DisposableEffect(player) { onDispose { player?.release() } }

    // Full screen: from the player's button (locks landscape) or by turning the phone sideways.
    val activity = remember(context) { context.findActivity() }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val immersive = fullscreen || landscape
    DisposableEffect(fullscreen) {
        activity?.requestedOrientation =
            if (fullscreen) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
    DisposableEffect(immersive) {
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (immersive) {
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        } else bars?.show(WindowInsetsCompat.Type.systemBars())
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    BackHandler(enabled = fullscreen) { fullscreen = false }

    val picture: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier.background(Color.Black), contentAlignment = Alignment.Center) {
            when {
                player != null -> AndroidView(
                    factory = {
                        PlayerView(it).apply {
                            useController = true
                            keepScreenOn = true
                            setFullscreenButtonClickListener { wanted -> fullscreen = wanted }
                        }
                    },
                    update = { view -> view.player = player; view.setFullscreenButtonState(immersive) },
                    modifier = Modifier.fillMaxSize(),
                )
                failed -> Text(stringResource(R.string.video_unavailable), color = Color.White, modifier = Modifier.padding(16.dp))
                else -> CircularProgressIndicator(color = Color.White)
            }
        }
    }
    if (immersive) {
        picture(Modifier.fillMaxSize())
        return
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(imageVector = MeloIcons.ArrowBack, contentDescription = stringResource(R.string.video_back))
            }
        }
        picture(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        val related = page?.related.orEmpty()
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            page?.title?.let { title ->
                item(key = "title") {
                    Column {
                        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
                        page?.channel?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            if (related.isNotEmpty()) item(key = "next") {
                Text(stringResource(R.string.youtube_up_next), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            items(related, key = { it.id }) { video ->
                VideoRow(video) { navController.navigateSafely(Screen.YouTubeVideo.createRoute(video.id)) }
            }
        }
    }
}
