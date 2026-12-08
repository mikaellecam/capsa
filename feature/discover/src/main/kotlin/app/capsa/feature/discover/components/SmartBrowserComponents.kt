package app.capsa.feature.discover.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.designsystem.LocalCapsaColors

@Composable
internal fun SmartBrowserTopChrome(
    addressInput: String,
    isHttps: Boolean,
    isLoadingPage: Boolean,
    blockedCount: Int,
    sessionMessage: String?,
    onBack: () -> Unit,
    onAddressChange: (String) -> Unit,
    onNavigateGo: () -> Unit,
    onReloadOrStop: () -> Unit,
    onClearSession: () -> Unit,
    onDismissSessionMessage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalCapsaColors.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .statusBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SmartBrowserAddressRow(
            addressInput = addressInput,
            isHttps = isHttps,
            isLoadingPage = isLoadingPage,
            onBack = onBack,
            onAddressChange = onAddressChange,
            onNavigateGo = onNavigateGo,
            onReloadOrStop = onReloadOrStop,
        )

        SmartBrowserSecurityRow(
            blockedCount = blockedCount,
            onClearSession = onClearSession,
        )

        if (sessionMessage != null) {
            SessionClearedBanner(
                message = sessionMessage,
                onDismiss = onDismissSessionMessage,
            )
        }
    }
}

@Composable
private fun SmartBrowserAddressRow(
    addressInput: String,
    isHttps: Boolean,
    isLoadingPage: Boolean,
    onBack: () -> Unit,
    onAddressChange: (String) -> Unit,
    onNavigateGo: () -> Unit,
    onReloadOrStop: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.border, CircleShape),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Close Smart Browser",
                tint = colors.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceLow)
                .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = if (isHttps) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = if (isHttps) "HTTPS" else "HTTP",
                tint = if (isHttps) colors.verified else colors.sanitized,
                modifier = Modifier.size(14.dp),
            )

            BasicTextField(
                value = addressInput,
                onValueChange = onAddressChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall.copy(
                    color = colors.onSurface,
                    fontFamily = FontFamily.Monospace,
                ),
                cursorBrush = SolidColor(colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onNavigateGo() }),
                modifier = Modifier.weight(1f),
            )
        }

        IconButton(
            onClick = onReloadOrStop,
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.border, CircleShape),
        ) {
            Icon(
                imageVector = if (isLoadingPage) Icons.Rounded.Close else Icons.Rounded.Refresh,
                contentDescription = if (isLoadingPage) "Stop loading" else "Reload",
                tint = colors.onSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SmartBrowserSecurityRow(
    blockedCount: Int,
    onClearSession: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.verified.copy(alpha = 0.14f))
                    .border(0.75.dp, colors.verified.copy(alpha = 0.35f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = "Blocked trackers and ads",
                    tint = colors.verified,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = "$blockedCount blocked",
                    color = colors.verified,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }

            Text(
                text = "EPUB · CBZ · PDF Gate",
                color = colors.muted,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 11.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceHigh)
                .border(0.75.dp, colors.border, CircleShape)
                .clickable(onClick = onClearSession)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = "Clear Session",
                color = colors.onSurface,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.SansSerif,
                    fontWeight = FontWeight.SemiBold,
                ),
            )
        }
    }
}

@Composable
private fun SessionClearedBanner(
    message: String,
    onDismiss: () -> Unit,
) {
    val colors = LocalCapsaColors.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(colors.verified.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            color = colors.verified,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Dismiss",
            tint = colors.verified,
            modifier = Modifier
                .size(14.dp)
                .clickable(onClick = onDismiss),
        )
    }
}
