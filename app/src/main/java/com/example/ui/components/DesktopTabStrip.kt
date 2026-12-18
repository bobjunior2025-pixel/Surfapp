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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Public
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
import com.example.ui.theme.PrivateSurfaceDark

@Composable
fun DesktopTabStrip(
    tabs: List<BrowserTab>,
    activeTabId: String,
    isActivePrivate: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onNewTab: () -> Unit,
    onOpenTabOverview: () -> Unit,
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

    val activeTabSurfaceColor = if (isActivePrivate) {
        PrivateSurfaceDark
    } else {
        MaterialTheme.colorScheme.surface
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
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
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                itemsIndexed(
                    items = tabs,
                    key = { _, tab -> tab.id },
                ) { index, tab ->
                    val isActive = tab.id == activeTabId
                    val nextIsActive = tabs.getOrNull(index + 1)?.id == activeTabId
                    val showDivider = !isActive && !nextIsActive && index < tabs.lastIndex

                    DesktopTabItem(
                        tab = tab,
                        isActive = isActive,
                        showTrailingDivider = showDivider,
                        activeSurfaceColor = activeTabSurfaceColor,
                        tabWidth = tabWidth,
                        onSelect = { onSelectTab(tab.id) },
                        onClose = { onCloseTab(tab.id) },
                    )
                }
            }

            // Pinned desktop-style "+" New Tab button
            IconButton(
                onClick = onNewTab,
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .testTag("new_tab_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.new_tab),
                    tint = if (isActivePrivate) {
                        Color.White.copy(alpha = 0.9f)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(22.dp),
                )
            }

            // Tab overview counter badge (handy when many tabs are open)
            Box(
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenTabOverview)
                    .testTag("tab_overview_button"),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = RoundedCornerShape(7.dp),
                    color = Color.Transparent,
                    border = BorderStroke(
                        width = 1.6.dp,
                        color = if (isActivePrivate) {
                            PrivateAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ),
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 24.dp, height = 22.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (tabs.size > 99) "∞" else tabs.size.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isActivePrivate) {
                                Color.White
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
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
    showTrailingDivider: Boolean,
    activeSurfaceColor: Color,
    tabWidth: Dp,
    onSelect: () -> Unit,
    onClose: () -> Unit,
) {
    val tabShape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
    val accentColor = when {
        tab.isPrivate -> PrivateAccent
        else -> MaterialTheme.colorScheme.primary
    }

    val backgroundColor = when {
        isActive -> activeSurfaceColor
        else -> Color.Transparent
    }

    val label = when {
        tab.title.isNotBlank() -> tab.title
        tab.url.isNotBlank() -> UrlUtils.formatAddressLabel(tab.url)
        tab.isPrivate -> stringResource(R.string.private_tab)
        else -> stringResource(R.string.new_tab)
    }

    Row(
        modifier = Modifier
            .height(48.dp)
            .width(tabWidth)
            .testTag(if (isActive) "active_browser_tab" else "inactive_browser_tab"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(tabShape)
                .background(backgroundColor)
                .clickable(onClick = onSelect),
        ) {
            // Subtle PC-style top accent bar on active tab
            if (isActive) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(accentColor)
                        .align(Alignment.TopCenter)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (tab.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = accentColor,
                    )
                } else {
                    val icon = when {
                        tab.isPrivate -> Icons.Rounded.VisibilityOff
                        tab.isHomePage -> Icons.Rounded.Home
                        else -> Icons.Rounded.Public
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = when {
                            isActive && tab.isPrivate -> PrivateAccent
                            isActive -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(15.dp),
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                    color = when {
                        isActive && tab.isPrivate -> Color.White
                        isActive -> MaterialTheme.colorScheme.onSurface
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                // Accessible 48dp close target while keeping inner visual sleek
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("close_tab_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = stringResource(R.string.close_tab),
                        tint = if (isActive) {
                            if (tab.isPrivate) Color.White.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        },
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        if (showTrailingDivider) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(20.dp)
                    .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))
            )
        }
    }
}
