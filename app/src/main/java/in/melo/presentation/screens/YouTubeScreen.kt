package `in`.melo.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import `in`.melo.R
import `in`.melo.data.youtube.YouTubeVideoItem
import `in`.melo.data.youtube.YouTubeWeb
import `in`.melo.presentation.components.MiniPlayerHeight
import `in`.melo.presentation.icons.MeloIcons
import `in`.melo.presentation.viewmodel.PlayerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Results already fetched in this session, so coming back to the tab does not search again. */
private val searches = HashMap<String, List<YouTubeVideoItem>>()

/** The YouTube tab: search YouTube videos and open them in the video player. */
@Composable
fun YouTubeScreen(ui: PlayerViewModel, paddingValues: PaddingValues) {
    val defaultQuery = stringResource(R.string.youtube_default_query)
    var input by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    val effective = query.trim().ifEmpty { defaultQuery }
    var results by remember(effective) { mutableStateOf(searches[effective]) }
    var failed by remember(effective) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val hasSong by ui.derivedHasSong.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current

    LaunchedEffect(effective, attempt) {
        if (results != null) return@LaunchedEffect
        failed = false
        try {
            val found = withContext(Dispatchers.IO) { YouTubeWeb.search(effective) }
            searches[effective] = found
            results = found
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }

    val bottom = paddingValues.calculateBottomPadding() + 24.dp + if (hasSong) MiniPlayerHeight else 0.dp
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            placeholder = { Text(stringResource(R.string.youtube_search_hint)) },
            leadingIcon = { Icon(MeloIcons.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { query = input; focus.clearFocus() }),
        )
        val list = results
        when {
            list != null && list.isEmpty() -> Message(stringResource(R.string.youtube_empty))
            list != null -> LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = bottom),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                items(list, key = { it.id }) { video -> VideoCard(video) { ui.watchVideo(video.id) } }
            }
            failed -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.youtube_error), color = MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = { attempt++ }) { Text(stringResource(R.string.melo_retry)) }
            }
            else -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(24.dp))
}

/** A large card: the thumbnail with its length, then the title and the channel. */
@Composable
internal fun VideoCard(video: YouTubeVideoItem, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)) {
        Thumbnail(video, Modifier.fillMaxWidth())
        Text(
            video.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp),
        )
        Text(
            subtitle(video), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** A compact row for the videos under the player: a small thumbnail beside the title. */
@Composable
internal fun VideoRow(video: YouTubeVideoItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Thumbnail(video, Modifier.width(160.dp))
        Column(Modifier.weight(1f)) {
            Text(
                video.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle(video), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Thumbnail(video: YouTubeVideoItem, modifier: Modifier) {
    Box(modifier.aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color.DarkGray)) {
        AsyncImage(model = video.thumbnail, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        video.duration?.let { length ->
            Text(
                length, color = Color.White, style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
            )
        }
    }
}

private fun subtitle(video: YouTubeVideoItem): String = listOfNotNull(video.channel.takeIf(String::isNotBlank), video.views).joinToString(" · ")
