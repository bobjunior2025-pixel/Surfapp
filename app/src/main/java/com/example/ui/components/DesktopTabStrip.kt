package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.browser.BrowserTab
import com.example.browser.UrlUtils
import com.example.ui.theme.PrivateAccent
import com.example.ui.theme.PrivateChromeDark
import com.example.ui.theme.SurfInkOnNeon
import com.example.ui.theme.SurfNeonLime

@Composable
fun DesktopTabStrip(
    tabs: List<BrowserTab>,
    activeTabId: String,
    isActivePrivate: Boolean,
    isSplitScreenEnabled: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onToggleSplitScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val activeIndex = tabs.indexOfFirst { it.id == activeTabId }.coerceAtLeast(0)

    LaunchedEffect(activeIndex, tabs.size) {
        listState.animateScrollToItem(activeIndex)
    }

    val trayColor = if (isActivePrivate) {
        PrivateChromeDark
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(trayColor)
    ) {
        val isWide = maxWidth >= 600.dp
        val tabWidth: Dp = if (isWide) 216.dp else 156.dp

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(start = 6.dp, top = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            LazyRow(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                itemsIndexed(
                    items = tabs,
                    key = { _, tab -> tab.id },
                ) { _, tab ->
                    val isActive = tab.id == activeTabId
                    DesktopTabItem(
                        tab = tab,
                        isActive = isActive,
                        tabWidth = tabWidth,
                        onSelect = { onSelectTab(tab.id) },
                        onClose = { onCloseTab(tab.id) },
                    )
                }
            }

            // Compact Split-Screen toggle in the tab tray
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onToggleSplitScreen)
                    .testTag("tabstrip_split_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Splitscreen,
                    contentDescription = stringResource(R.string.split_screen),
                    tint = if (isSplitScreenEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(17.dp),
                )
            }

            // Compact circular outlined "+" New Tab button
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(36.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onNewTab)
                    .testTag("new_tab_button"),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline,
                    ),
                ) {
                    Box(
                        modifier = Modifier.size(26.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.new_tab),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopTabItem(
    tab: BrowserTab,
    isActive: Boolean,
    tabWidth: Dp,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    val tabShape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)

    // Signature neon lime-green active tab with crisp dark ink
    val bgColor = when {
        isActive && tab.isPrivate -> PrivateAccent
        isActive -> SurfNeonLime
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    }

    val contentColor = when {
        isActive -> SurfInkOnNeon
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    val label = when {
        tab.title.isNotBlank() -> tab.title
        tab.url.isNotBlank() -> UrlUtils.formatAddressLabel(tab.url)
        tab.isPrivate -> stringResource(R.string.private_tab)
        else -> stringResource(R.string.new_tab)
    }

    Box(
        modifier = Modifier
            .height(34.dp)
            .width(tabWidth)
            .clip(tabShape)
            .background(bgColor)
            .clickable(onClick = onSelect)
            .testTag(if (isActive) "active_browser_tab" else "inactive_browser_tab"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tab.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.8.dp,
                    color = if (isActive) SurfInkOnNeon else MaterialTheme.colorScheme.primary,
                )
            } else {
                TabFaviconBadge(
                    tab = tab,
                    isActive = isActive,
                    size = 15.dp,
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(30.dp)
                    .clickable(onClick = onClose)
                    .testTag("close_tab_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = stringResource(R.string.close_tab),
                    tint = if (isActive) SurfInkOnNeon.copy(alpha = 0.85f)
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}

@Composable
fun TabFaviconBadge(
    tab: BrowserTab,
    isActive: Boolean,
    size: Dp = 18.dp,
) {
    val host = UrlUtils.extractHost(tab.url)
    val badgeColor = when {
        tab.isPrivate -> if (isActive) SurfInkOnNeon else PrivateAccent
        host.contains("youtube") -> Color(0xFFFF2B2B)
        host.contains("github") -> Color(0xFF2B3137)
        host.contains("google") -> Color(0xFF1F6FEB)
        host.contains("wikipedia") -> Color(0xFFE5E7E4)
        host.contains("g1.globo") -> Color(0xFFC4170C)
        host.contains("reddit") -> Color(0xFFFF4500)
        isActive -> SurfInkOnNeon
        else -> MaterialTheme.colorScheme.outline
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(5.dp))
            .background(badgeColor),
        contentAlignment = Alignment.Center,
    ) {
        when {
            tab.isPrivate -> Icon(
                imageVector = Icons.Rounded.VisibilityOff,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(11.dp),
            )
            tab.isHomePage -> Icon(
                imageVector = Icons.Rounded.Home,
                contentDescription = null,
                tint = if (isActive) SurfNeonLime else Color.White,
                modifier = Modifier.size(11.dp),
            )
            else -> {
                val letter = (tab.title.ifBlank { host }).take(1).uppercase()
                val textTint = if (host.contains("wikipedia")) Color(0xFF101410) else Color.White
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = textTint,
                )
            }
        }
    }
}
