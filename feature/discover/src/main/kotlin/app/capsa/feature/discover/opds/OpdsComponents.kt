package app.capsa.feature.discover.opds

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.CapsaCoverArtwork
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.OpdsServer
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

@Composable
internal fun OpdsServerList(
    servers: List<OpdsServer>,
    onOpen: (OpdsServer) -> Unit,
    onAdd: () -> Unit,
    onRemove: (OpdsServer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp)) {
        items(servers, key = { it.url }) { server ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpen(server) }
                        .padding(12.dp),
                ) {
                    Text(text = server.name, color = colors.onSurface, style = MaterialTheme.typography.titleSmall)
                    Text(
                        // Only the host: some servers put a secret key in the rest of the address.
                        text = server.url.toHttpUrlOrNull()?.host.orEmpty(),
                        color = colors.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (server != OpdsServer.GUTENBERG) {
                    IconButton(onClick = { onRemove(server) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove ${server.name}",
                            tint = colors.muted,
                        )
                    }
                }
            }
        }
        item(key = "add") {
            TextButton(onClick = onAdd) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = null, tint = colors.accent)
                Text(text = "Add a server", color = colors.accent, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
internal fun OpdsSearchField(
    onSearch: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialQuery: String = "",
) {
    val colors = LocalCapsaColors.current
    val focusManager = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf(initialQuery) }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        singleLine = true,
        placeholder = { Text("Search this catalog…") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.muted) },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(
            onSearch = {
                focusManager.clearFocus()
                onSearch(query)
            },
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
internal fun OpdsEntryRow(
    entry: OpdsEntry,
    showCover: Boolean,
    isDownloading: Boolean,
    isDownloaded: Boolean,
    onOpen: () -> Unit,
    onDownload: () -> Unit,
    modifier: Modifier = Modifier,
    /** Set when the row stands for a book found outside its library, whose own list is not opened. */
    libraryName: String? = null,
) {
    val colors = LocalCapsaColors.current
    val isFolder = libraryName == null && entry.feedUrl != null
    val canDownload = libraryName != null || entry.download != null
    val onClick = when {
        isFolder -> onOpen
        canDownload && !isDownloading && !isDownloaded -> onDownload
        else -> null
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!isFolder) {
            CapsaCoverArtwork(
                title = entry.title,
                author = entry.subtitle,
                coverLocalPath = null,
                coverRemoteUrl = entry.coverUrl.takeIf { showCover },
                formatBadge = null,
                modifier = Modifier.width(46.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = entry.title,
                color = colors.onSurface,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val details = if (libraryName != null) {
                listOfNotNull(entry.subtitle, libraryName).joinToString(" · ")
            } else if (isFolder) {
                entry.subtitle
            } else {
                val format = entry.download?.let { it.label ?: it.extension.uppercase() } ?: "No format Capsa can open"
                listOfNotNull(entry.subtitle, format).joinToString(" · ")
            }
            if (!details.isNullOrBlank()) {
                Text(
                    text = details,
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        OpdsEntryStatus(isFolder, canDownload, isDownloading, isDownloaded)
    }
}

@Composable
private fun OpdsEntryStatus(
    isFolder: Boolean,
    canDownload: Boolean,
    isDownloading: Boolean,
    isDownloaded: Boolean,
) {
    val colors = LocalCapsaColors.current
    when {
        isFolder -> Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = colors.muted)
        isDownloading -> CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            color = colors.accent,
            strokeWidth = 2.dp,
        )
        isDownloaded -> Icon(Icons.Rounded.Check, contentDescription = "In your library", tint = colors.accent)
        canDownload -> Icon(Icons.Rounded.Download, contentDescription = "Download", tint = colors.accent)
    }
}

@Composable
internal fun AddServerDialog(
    isChecking: Boolean,
    error: String?,
    onAdd: (name: String, address: String, username: String, password: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    var name by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    // Not saveable: that would write the password to disk unencrypted.
    var password by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.muted,
        title = { Text("Add a server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Paste its OPDS address. Calibre, Kavita and Komga show it in their settings or help pages.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    singleLine = true,
                    label = { Text("OPDS address") },
                    placeholder = { Text("https://books.example.org/opds") },
                    isError = error != null,
                    supportingText = when {
                        error != null -> { { Text(error) } }
                        address.trim().startsWith("http://", ignoreCase = true) -> {
                            { Text("Not encrypted: others on your network could read your login. Works only at home.") }
                        }
                        else -> null
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Name (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    singleLine = true,
                    label = { Text("Username (if needed)") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    singleLine = true,
                    label = { Text("Password (if needed)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = address.isNotBlank() && !isChecking,
                onClick = { onAdd(name, address, username, password) },
            ) { Text(if (isChecking) "Checking…" else "Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
