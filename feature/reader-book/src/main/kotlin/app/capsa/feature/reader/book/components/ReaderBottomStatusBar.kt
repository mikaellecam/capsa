package app.capsa.feature.reader.book.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.capsa.core.model.ReaderStatusBarConfig
import app.capsa.core.model.ReaderStatusBarItem
import app.capsa.feature.reader.book.BookReaderUiState
import app.capsa.feature.reader.book.computeBookCurrentPageIndex
import app.capsa.feature.reader.book.computeBookTotalPages
import kotlinx.coroutines.delay
import java.util.Date

@Composable
internal fun ReaderBottomStatusBar(
    uiState: BookReaderUiState,
    palette: ReaderChromePalette,
    modifier: Modifier = Modifier,
) {
    val config = uiState.readerPrefs.statusBar
    if (!config.enabled || config.allItems.isEmpty()) return

    val context = LocalContext.current
    val needsClock = remember(config) { ReaderStatusBarItem.CLOCK in config.allItems }
    val needsBattery = remember(config) { ReaderStatusBarItem.BATTERY in config.allItems }

    val clockLabel = if (needsClock) rememberLiveClockLabel(context) else ""
    val batteryPercent = if (needsBattery) rememberLiveBatteryPercent(context) else null

    val data = remember(
        uiState.bookTitle,
        uiState.unitLabel,
        uiState.currentIndex,
        uiState.totalUnits,
        uiState.currentVirtualPage,
        uiState.totalVirtualPages,
        uiState.chapterPageCounts,
        uiState.isPdf,
        clockLabel,
        batteryPercent,
    ) {
        buildLiveStatusBarData(uiState, clockLabel, batteryPercent)
    }

    ReaderStatusBarStrip(
        config = config,
        data = data,
        backgroundColor = palette.canvasBg,
        textColor = palette.muted.copy(alpha = 0.78f),
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(bottom = 6.dp),
    )
}

@Composable
internal fun ReaderStatusBarStrip(
    config: ReaderStatusBarConfig,
    data: ReaderStatusBarData,
    backgroundColor: Color,
    textColor: Color,
    modifier: Modifier = Modifier,
) {
    val leftText = remember(config.leftItems, data) {
        ReaderStatusBarFormatter.formatSlot(config.leftItems, data)
    }
    val centerText = remember(config.centerItems, data) {
        ReaderStatusBarFormatter.formatSlot(config.centerItems, data)
    }
    val rightText = remember(config.rightItems, data) {
        ReaderStatusBarFormatter.formatSlot(config.rightItems, data)
    }
    if (leftText.isEmpty() && centerText.isEmpty() && rightText.isEmpty()) return

    val textStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 11.sp,
        fontFeatureSettings = "tnum",
    )

    val hasSides = leftText.isNotEmpty() || rightText.isNotEmpty()
    Box(
        modifier = modifier
            .background(backgroundColor)
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        if (!hasSides) {
            Text(
                text = centerText,
                color = textColor,
                style = textStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center),
            )
        } else if (centerText.isEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = leftText,
                    color = textColor,
                    style = textStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = rightText,
                    color = textColor,
                    style = textStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = leftText,
                    color = textColor,
                    style = textStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = centerText,
                    color = textColor,
                    style = textStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1.2f),
                )
                Text(
                    text = rightText,
                    color = textColor,
                    style = textStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

private fun buildLiveStatusBarData(
    uiState: BookReaderUiState,
    clockLabel: String,
    batteryPercent: Int?,
): ReaderStatusBarData {
    val bookTotal = if (uiState.isPdf) {
        uiState.totalUnits.coerceAtLeast(1)
    } else {
        computeBookTotalPages(
            totalUnits = uiState.totalUnits,
            currentIndex = uiState.currentIndex,
            currentChapterPages = uiState.totalVirtualPages,
            chapterPageCounts = uiState.chapterPageCounts,
        )
    }
    val bookPage = if (uiState.isPdf) {
        (uiState.currentIndex + 1).coerceIn(1, bookTotal)
    } else {
        computeBookCurrentPageIndex(
            currentIndex = uiState.currentIndex,
            currentVirtualPage = uiState.currentVirtualPage,
            currentChapterPages = uiState.totalVirtualPages,
            chapterPageCounts = uiState.chapterPageCounts,
        ) + 1
    }
    return ReaderStatusBarData(
        bookTitle = uiState.bookTitle,
        chapterTitle = uiState.unitLabel,
        chapterNumber = uiState.currentIndex + 1,
        totalChapters = uiState.totalUnits.coerceAtLeast(1),
        chapterPage = if (uiState.isPdf) bookPage else uiState.currentVirtualPage + 1,
        chapterTotalPages = if (uiState.isPdf) bookTotal else uiState.totalVirtualPages.coerceAtLeast(1),
        bookPage = bookPage,
        bookTotalPages = bookTotal,
        isPdf = uiState.isPdf,
        clockLabel = clockLabel,
        batteryPercent = batteryPercent,
    )
}

@Composable
private fun rememberLiveClockLabel(context: Context): String {
    var formatted by remember(context) { mutableStateOf(formatCurrentTime(context)) }
    LaunchedEffect(context) {
        while (true) {
            formatted = formatCurrentTime(context)
            val now = System.currentTimeMillis()
            val delayMs = (MINUTE_MS - (now % MINUTE_MS)).coerceIn(1_000L, MINUTE_MS)
            delay(delayMs)
        }
    }
    return formatted
}

private fun formatCurrentTime(context: Context): String =
    DateFormat.getTimeFormat(context).format(Date())

@Composable
private fun rememberLiveBatteryPercent(context: Context): Int? {
    var percent by remember(context) { mutableStateOf(readBatteryPercent(context)) }
    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level >= 0 && scale > 0) {
                    percent = ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
                }
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = runCatching { context.registerReceiver(receiver, filter) }.getOrNull()
        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        if (level >= 0 && scale > 0) {
            percent = ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
    return percent
}

private fun readBatteryPercent(context: Context): Int? {
    val manager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return null
    val level = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    return level.takeIf { it in 0..100 }
}

private const val MINUTE_MS = 60_000L
