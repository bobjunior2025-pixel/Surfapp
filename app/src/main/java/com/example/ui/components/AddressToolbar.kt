package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.browser.BookmarkItem
import com.example.browser.BrowserTab
import com.example.browser.DefaultShortcuts
import com.example.browser.UrlUtils
import com.example.ui.theme.PrivateAccent
import com.example.ui.theme.PrivateSurfaceDark
import com.example.ui.theme.ShieldWarning

@Composable
fun AddressToolbar(
    activeTab: BrowserTab,
    isAdBlockActiveForPage: Boolean,
    isBookmarked: Boolean,
    showBookmarksBar: Boolean,
    bookmarks: List<BookmarkItem>,
    onOpenCommandSearch: () -> Unit,
    onReloadOrStop: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenShield: () -> Unit,
    onHome: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenAllBookmarks: () -> Unit,
    modifier: Modifier = Modifier,
    detectedVideoCount: Int = 0,
    onOpenVideos: (() -> Unit)? = null,
    trailingMenuContent: (@Composable () -> Unit)? = null,
) {
    val surfaceColor = if (activeTab.isPrivate) {
        PrivateSurfaceDark
    } else {
        MaterialTheme.colorScheme.surface
    }

    val fieldColor = if (activeTab.isPrivate) {
        Color(0xFF231D36)
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }

    val accentColor = if (activeTab.isPrivate) PrivateAccent else MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(surfaceColor)
    ) {
        // Slim PC-style Address Bar: Lock • Domain • Shield • Refresh • Star • (optional Menu)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(fieldColor)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                    )
                    .clickable(onClick = onOpenCommandSearch)
                    .padding(start = 10.dp)
                    .testTag("omnibox_input"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val leadingIcon = when {
                    activeTab.isHomePage -> Icons.Rounded.Search
                    UrlUtils.isOfflineArchive(activeTab.url) -> Icons.Rounded.OfflinePin
                    UrlUtils.isSecure(activeTab.url) -> Icons.Rounded.Lock
                    else -> Icons.Rounded.Public
                }
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (!activeTab.isHomePage &&
                        (UrlUtils.isSecure(activeTab.url) || UrlUtils.isOfflineArchive(activeTab.url))
                    ) {
                        accentColor
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(16.dp),
                )

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    text = if (activeTab.isHomePage) {
                        stringResource(R.string.search_or_url)
                    } else {
                        UrlUtils.formatAddressLabel(activeTab.url)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (activeTab.isHomePage) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )

                // Live AdBlock Shield button inside the address bar
                Box(
                    modifier = Modifier
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenShield)
                        .padding(horizontal = 7.dp)
                        .testTag("adblock_shield_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = stringResource(R.string.adblock_shield),
                            tint = if (isAdBlockActiveForPage) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                ShieldWarning
                            },
                            modifier = Modifier.size(15.dp),
                        )
                        if (activeTab.blockedCount > 0 && isAdBlockActiveForPage) {
                            Text(
                                text = if (activeTab.blockedCount > 99) {
                                    "99+"
                                } else {
                                    activeTab.blockedCount.toString()
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (!activeTab.isHomePage && detectedVideoCount > 0 && onOpenVideos != null) {
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenVideos)
                            .padding(horizontal = 6.dp)
                            .testTag("toolbar_video_download_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VideoLibrary,
                                contentDescription = stringResource(R.string.video_download_badge),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = detectedVideoCount.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (!activeTab.isHomePage) {
                    Box(
                        modifier = Modifier
                            .height(38.dp)
                            .width(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onReloadOrStop)
                            .testTag("reload_button"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (activeTab.isLoading) {
                                Icons.Rounded.Close
                            } else {
                                Icons.Rounded.Refresh
                            },
                            contentDescription = stringResource(
                                if (activeTab.isLoading) R.string.stop else R.string.reload
                            ),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .height(38.dp)
                    .width(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !activeTab.isHomePage, onClick = onToggleBookmark)
                    .testTag("toolbar_bookmark_button"),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isBookmarked) {
                        Icons.Rounded.Bookmark
                    } else {
                        Icons.Outlined.BookmarkBorder
                    },
                    contentDescription = stringResource(R.string.bookmark),
                    tint = when {
                        activeTab.isHomePage -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                        isBookmarked -> accentColor
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(19.dp),
                )
            }

            trailingMenuContent?.invoke()
        }

        // Signature PC-style Bookmarks Bar right below address bar (Image 2!)
        AnimatedVisibility(visible = showBookmarksBar) {
            BookmarksBar(
                bookmarks = bookmarks,
                onHome = onHome,
                onOpenUrl = onOpenUrl,
                onOpenAllBookmarks = onOpenAllBookmarks,
            )
        }

        AnimatedVisibility(visible = activeTab.isLoading && activeTab.progress in 1..99) {
            LinearProgressIndicator(
                progress = { (activeTab.progress / 100f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp),
                color = accentColor,
                trackColor = Color.Transparent,
            )
        }

        HorizontalDivider(
            thickness = 0.75.dp,
            color = if (activeTab.isPrivate) {
                PrivateAccent.copy(alpha = 0.28f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        )
    }
}

@Composable
private fun BookmarksBar(
    bookmarks: List<BookmarkItem>,
    onHome: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenAllBookmarks: () -> Unit,
) {
    val barItems = buildList {
        bookmarks.take(6).forEach { bm ->
            add(Triple(bm.title, bm.url, bm.title.take(1).uppercase()))
        }
        DefaultShortcuts.list.forEach { sc ->
            if (none { it.second == sc.url }) {
                add(Triple(sc.label, sc.url, sc.shortCode))
            }
        }
    }.take(8)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .padding(start = 6.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LazyRow(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item(key = "home_shortcut") {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onHome)
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .testTag("bookmarks_bar_home"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.home),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }

            items(barItems, key = { it.second }) { (label, url, shortCode) ->
                val host = UrlUtils.extractHost(url)
                val dotColor = when {
                    host.contains("youtube") -> Color(0xFFFF2B2B)
                    host.contains("github") -> Color(0xFF4F5D6B)
                    host.contains("g1.globo") -> Color(0xFFC4170C)
                    host.contains("google") -> Color(0xFF1F6FEB)
                    host.contains("wikipedia") -> Color(0xFFDADED8)
                    host.contains("duckduckgo") -> Color(0xFFFF7A30)
                    else -> MaterialTheme.colorScheme.primary
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenUrl(url) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(14.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(dotColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = shortCode.take(1).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (host.contains("wikipedia")) Color(0xFF101410) else Color.White,
                        )
                    }
                    Text(
                        text = label.take(14),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        IconButton(
            onClick = onOpenAllBookmarks,
            modifier = Modifier.testTag("bookmarks_bar_more"),
        ) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = stringResource(R.string.bookmarks),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
