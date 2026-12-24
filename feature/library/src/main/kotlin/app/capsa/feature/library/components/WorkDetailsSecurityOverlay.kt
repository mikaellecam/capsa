package app.capsa.feature.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.SecurityStatus

@Composable
internal fun WorkDetailsSecurityOverlay(
    report: SecurityReport?,
    onDismiss: () -> Unit,
    onOpenReader: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = report != null,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        if (report != null) {
            val canOpenWork = report.status == SecurityStatus.VERIFIED ||
                report.status == SecurityStatus.SANITIZED
            SecurityGateBannerCard(
                report = report,
                onDismiss = onDismiss,
                autoDismiss = true,
                onOpenWork = if (canOpenWork) onOpenReader else null,
            )
        }
    }
}
