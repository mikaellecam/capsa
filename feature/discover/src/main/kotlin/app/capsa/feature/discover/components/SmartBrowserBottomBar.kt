package app.capsa.feature.discover.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.model.SearchSite

@Composable
internal fun SmartBrowserProgressDivider(
    isLoadingPage: Boolean,
    pageProgress: Int,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    if (isLoadingPage && pageProgress in 1..99) {
        LinearProgressIndicator(
            progress = { pageProgress / 100f },
            color = colors.accent,
            trackColor = colors.surfaceHigh,
            modifier = modifier
                .fillMaxWidth()
                .height(2.dp),
        )
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(0.75.dp)
                .background(colors.border),
        )
    }
}

@Composable
internal fun SmartBrowserBottomBar(
    sites: List<SearchSite>,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    onSelectSite: (SearchSite) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .border(0.75.dp, colors.border)
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onGoBack,
                enabled = canGoBack,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = if (canGoBack) colors.onSurface else colors.borderStrong,
                    modifier = Modifier.size(18.dp),
                )
            }
            IconButton(
                onClick = onGoForward,
                enabled = canGoForward,
                modifier = Modifier.size(34.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Forward",
                    tint = if (canGoForward) colors.onSurface else colors.borderStrong,
                    modifier = Modifier.size(18.dp),
                )
            }

            Spacer(modifier = Modifier.width(4.dp))

            sites.forEach { site ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceHigh)
                        .border(0.75.dp, colors.border, CircleShape)
                        .clickable { onSelectSite(site) }
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = site.name,
                        color = colors.onSurface,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
