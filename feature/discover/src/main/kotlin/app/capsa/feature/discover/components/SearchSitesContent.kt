package app.capsa.feature.discover.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.SearchSite
import app.capsa.core.model.SearchSites

@Composable
internal fun SearchSitesContent(
    showComics: Boolean,
    sites: SearchSites,
    onSetDefault: (SearchSite) -> Unit,
    onAdd: (SearchSite) -> Unit,
    onRemove: (SearchSite) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current
    var adding by rememberSaveable { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 36.dp),
    ) {
        item(key = "intro") {
            Text(
                text = if (showComics) {
                    "Read online searches the selected site. After you read a chapter on a new site, " +
                        "Capsa offers to add it here."
                } else {
                    "Find in Browser searches the selected site."
                },
                color = colors.muted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            )
        }
        items(sites.all, key = { it.urlTemplate }) { site ->
            SearchSiteRow(
                site = site,
                isDefault = site == sites.default,
                onSelect = { onSetDefault(site) },
                onRemove = if (site in sites.custom) ({ onRemove(site) }) else null,
            )
        }
        item(key = "add") {
            TextButton(onClick = { adding = true }) {
                Icon(imageVector = Icons.Rounded.Add, contentDescription = null, tint = colors.accent)
                Text(text = "Add a site", color = colors.accent, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    if (adding) {
        AddSearchSiteDialog(
            onAdd = { site ->
                onAdd(site)
                adding = false
            },
            onDismiss = { adding = false },
        )
    }
}

@Composable
private fun SearchSiteRow(
    site: SearchSite,
    isDefault: Boolean,
    onSelect: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    val colors = LocalCapsaColors.current

    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f)
                .selectable(selected = isDefault, role = Role.RadioButton, onClick = onSelect)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            RadioButton(selected = isDefault, onClick = null)
            Column {
                Text(text = site.name, color = colors.onSurface, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = site.homeUrl.removePrefix("https://"),
                    color = colors.muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove ${site.name}",
                    tint = colors.muted,
                )
            }
        }
    }
}

@Composable
private fun AddSearchSiteDialog(
    onAdd: (SearchSite) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current
    var name by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    val template = address.trim()
    val isValid = SearchSite.isValidTemplate(template)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        titleContentColor = colors.onSurface,
        textContentColor = colors.muted,
        title = { Text("Add a site") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Search for any word on the site, copy the address of the results page, " +
                        "then replace your word with ${SearchSite.QUERY}.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    singleLine = true,
                    label = { Text("Search address") },
                    placeholder = { Text("https://example.org/search?q=${SearchSite.QUERY}") },
                    isError = template.isNotEmpty() && !isValid,
                    supportingText = { Text("Starts with https:// and contains ${SearchSite.QUERY}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && isValid,
                onClick = { onAdd(SearchSite(name.trim(), template)) },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
