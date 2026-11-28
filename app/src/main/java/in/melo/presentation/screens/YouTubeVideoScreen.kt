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
            val source = DefaultMediaSourceFactory(OkHttpDataSource.Factory(YouTubeMusic.http).setUserAgent(resolved.userAgent))
            ExoPlayer.Builder(context).setMediaSourceFactory(source).build().apply {
                setMediaItem(MediaItem.fromUri(resolved.url))
                prepare()
                playWhenReady = true
            }
        }
    }
    DisposableEffect(player) { onDispose { player?.release() } }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { navController.popBackStack() }) {
                Icon(imageVector = MeloIcons.ArrowBack, contentDescription = stringResource(R.string.video_back))
            }
        }
        Box(
            Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            when {
                player != null -> AndroidView(
                    factory = { PlayerView(it).apply { useController = true } },
                    update = { view -> view.player = player },
                    modifier = Modifier.fillMaxSize(),
                )
                failed -> Text(stringResource(R.string.video_unavailable), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(16.dp))
                else -> CircularProgressIndicator(color = MaterialTheme.colorScheme.onSurface)
            }
        }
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
