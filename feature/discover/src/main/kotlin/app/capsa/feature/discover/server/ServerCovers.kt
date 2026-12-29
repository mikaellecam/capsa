package app.capsa.feature.discover.server

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.source.server.CapsaServerClient
import app.capsa.source.server.ServerTitle
import coil3.ImageLoader
import coil3.compose.AsyncImage

/** What it takes to show the images of one server. */
internal class ServerCovers(val client: CapsaServerClient, val imageLoader: ImageLoader)

internal const val GRID_COVER_WIDTH = 360

/** The server's image over a drawn cover, which stays when there is none. */
@Composable
internal fun ServerCover(title: ServerTitle, covers: ServerCovers, width: Int, modifier: Modifier = Modifier) {
    Box(modifier = modifier) {
        CapsaCoverArtwork(
            title = title.name,
            author = title.authors.firstOrNull(),
            coverLocalPath = null,
            coverRemoteUrl = null,
            formatBadge = null,
            modifier = Modifier.fillMaxWidth(),
        )
        title.cover?.let { cover ->
            AsyncImage(
                model = covers.client.coverUrl(cover, width),
                // The title is written next to it.
                contentDescription = null,
                imageLoader = covers.imageLoader,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().clip(RoundedCornerShape(12.dp)),
            )
        }
    }
}
