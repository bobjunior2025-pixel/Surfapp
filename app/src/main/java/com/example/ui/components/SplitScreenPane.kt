package com.example.ui.components

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.browser.ActiveSplitPane
import com.example.browser.BookmarkItem
import com.example.browser.BrowserTab
import com.example.browser.SearchEngine
import com.example.browser.SplitScreenState
import com.example.browser.UrlUtils
import com.example.browser.WebViewManager

@Composable
fun SplitScreenWorkspace(
    splitState: SplitScreenState,
    leftTab: BrowserTab,
    rightTab: BrowserTab,
    webViewManager: WebViewManager,
    adBlockEnabled: Boolean,
    totalBlockedAllTime: Long,
    searchEngine: SearchEngine,
    bookmarks: List<BookmarkItem>,
    onFocusPane: (ActiveSplitPane) -> Unit,
    onDragRatio: (Float) -> Unit,
    onSwapPanes: () -> Unit,
    onCloseSplit: () -> Unit,
    onNavigateInTab: (tabId: String, input: String) -> Unit,
    onOpenShield: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }

        Row(modifier = Modifier.fillMaxSize()) {
            // Left Pane
            SingleSplitPane(
                tab = leftTab,
                isFocused = splitState.focusedPane == ActiveSplitPane.LEFT,
                webViewManager = webViewManager,
                adBlockEnabled = adBlockEnabled,
                totalBlockedAllTime = totalBlockedAllTime,
                searchEngine = searchEngine,
                bookmarks = bookmarks,
                onFocus = { onFocusPane(ActiveSplitPane.LEFT) },
                onSwap = onSwapPanes,
                onClose = onCloseSplit,
                onNavigateInput = { onNavigateInTab(leftTab.id, it) },
                onOpenShield = onOpenShield,
                showTrailingActions = false,
                modifier = Modifier
                    .weight(splitState.splitRatio.coerceIn(0.28f, 0.72f))
                    .fillMaxHeight(),
            )

            // Vertical divider with neon handle
            Box(
                modifier = Modifier
                    .width(2.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
            )

            // Right Pane
            SingleSplitPane(
                tab = rightTab,
                isFocused = splitState.focusedPane == ActiveSplitPane.RIGHT,
                webViewManager = webViewManager,
                adBlockEnabled = adBlockEnabled,
                totalBlockedAllTime = totalBlockedAllTime,
                searchEngine = searchEngine,
                bookmarks = bookmarks,
                onFocus = { onFocusPane(ActiveSplitPane.RIGHT) },
                onSwap = onSwapPanes,
                onClose = onCloseSplit,
                onNavigateInput = { onNavigateInTab(rightTab.id, it) },
                onOpenShield = onOpenShield,
                showTrailingActions = true,
                modifier = Modifier
                    .weight((1f - splitState.splitRatio).coerceIn(0.28f, 0.72f))
                    .fillMaxHeight(),
            )
        }

        // Draggable circular "< >" handle centered over the divider (matches Image 1!)
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .padding(start = maxWidth * splitState.splitRatio - 24.dp)
                .width(48.dp)
                .pointerInput(totalWidthPx) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        onDragRatio(dragAmount / totalWidthPx)
                    }
                }
                .testTag("split_drag_handle"),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                shadowElevation = 6.dp,
            ) {
                Box(
                    modifier = Modifier.size(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = "Redimensionar tela dividida",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SingleSplitPane(
    tab: BrowserTab,
    isFocused: Boolean,
    webViewManager: WebViewManager,
    adBlockEnabled: Boolean,
    totalBlockedAllTime: Long,
    searchEngine: SearchEngine,
    bookmarks: List<BookmarkItem>,
    onFocus: () -> Unit,
    onSwap: () -> Unit,
    onClose: () -> Unit,
    onNavigateInput: (String) -> Unit,
    onOpenShield: () -> Unit,
    showTrailingActions: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onFocus),
    ) {
        // Active focus bar indicator
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(
                    if (isFocused) MaterialTheme.colorScheme.primary
                    else Color.Transparent
                )
        )

        // Compact pane header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TabFaviconBadge(tab = tab, isActive = isFocused, size = 16.dp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = tab.title.ifBlank {
                    UrlUtils.formatAddressLabel(tab.url).ifBlank { "Nova aba" }
                },
                style = MaterialTheme.typography.labelMedium,
                color = if (isFocused) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (showTrailingActions) {
                IconButton(onClick = onSwap) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = stringResource(R.string.swap_panes),
                        modifier = Modifier.size(16.dp),
                    )
                }
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.exit_split_screen),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (tab.isHomePage) {
                NewTabHomePage(
                    isPrivate = tab.isPrivate,
                    adBlockEnabled = adBlockEnabled,
                    totalBlockedAllTime = totalBlockedAllTime,
                    searchEngine = searchEngine,
                    bookmarks = bookmarks,
                    onSearch = onNavigateInput,
                    onOpenUrl = onNavigateInput,
                    onOpenShield = onOpenShield,
                )
            } else {
                AndroidView(
                    factory = { ctx -> FrameLayout(ctx) },
                    update = { container ->
                        val wv = webViewManager.getOrCreate(tab)
                        if (container.getChildAt(0) !== wv) {
                            container.removeAllViews()
                            (wv.parent as? ViewGroup)?.removeView(wv)
                            container.addView(
                                wv,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                ),
                            )
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
