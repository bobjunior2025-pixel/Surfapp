package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Splitscreen
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.PrivateSurfaceDark

@Composable
fun BrowserBottomBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    isHomePage: Boolean,
    isSplitScreenEnabled: Boolean,
    tabCount: Int,
    isPrivate: Boolean,
    isDesktopMode: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onOpenSessions: () -> Unit,
    onToggleSplitScreen: () -> Unit,
    onOpenTabOverview: () -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val bgColor = if (isPrivate) PrivateSurfaceDark else MaterialTheme.colorScheme.surfaceContainerLowest

    Surface(
        color = bgColor,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    enabled = canGoBack || !isHomePage,
                    modifier = Modifier.testTag("bottom_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.back),
                        modifier = Modifier.size(22.dp),
                    )
                }

                IconButton(
                    onClick = onForward,
                    enabled = canGoForward,
                    modifier = Modifier.testTag("bottom_forward_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.forward),
                        modifier = Modifier.size(22.dp),
                    )
                }

                // Glowing Home / Sessions Hub button (matches Image 2!)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenSessions)
                        .testTag("bottom_home_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = stringResource(R.string.sessions),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }

                // Split Screen Toggle (matches Image 1 center phone!)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onToggleSplitScreen)
                        .testTag("bottom_split_screen_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (isSplitScreenEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    Color.Transparent
                                }
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Splitscreen,
                            contentDescription = stringResource(R.string.split_screen),
                            tint = if (isSplitScreenEnabled) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Tab count badge (matches Image 2!)
                Box(
                    modifier = Modifier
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
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                    ) {
                        Box(
                            modifier = Modifier.size(23.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = if (tabCount > 99) "∞" else tabCount.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                // More / Overflow Menu
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("overflow_menu_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.menu),
                            modifier = Modifier.size(22.dp),
                        )
                    }

                    PaperSurfOverflowMenu(
                        expanded = menuExpanded,
                        isHomePage = isHomePage,
                        isDesktopMode = isDesktopMode,
                        isSplitScreenEnabled = isSplitScreenEnabled,
                        onDismiss = { menuExpanded = false },
                        onNewTab = onNewTab,
                        onNewPrivateTab = onNewPrivateTab,
                        onToggleSplitScreen = onToggleSplitScreen,
                        onOpenBookmarks = onOpenBookmarks,
                        onOpenHistory = onOpenHistory,
                        onOpenImportExport = onOpenImportExport,
                        onOpenFindInPage = onOpenFindInPage,
                        onToggleDesktopMode = onToggleDesktopMode,
                        onShare = onShare,
                        onCopyLink = onCopyLink,
                        onOpenSettings = onOpenSettings,
                    )
                }
            }
        }
    }
}

@Composable
fun HubBottomBar(
    onOpenBrowser: () -> Unit,
    onNewTab: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HubNavItem(
                    icon = Icons.Rounded.Home,
                    label = stringResource(R.string.home),
                    selected = false,
                    onClick = onOpenBrowser,
                    testTag = "hub_nav_home",
                )
                HubNavItem(
                    icon = Icons.Outlined.GridView,
                    label = stringResource(R.string.sessions),
                    selected = true,
                    onClick = {},
                    testTag = "hub_nav_sessions",
                )

                // Center circular neon-bordered "+" button (Image 1!)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onNewTab)
                        .testTag("hub_new_tab_button"),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                    ) {
                        Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.new_tab),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }

                HubNavItem(
                    icon = Icons.Outlined.BookmarkBorder,
                    label = stringResource(R.string.bookmarks),
                    selected = false,
                    onClick = onOpenBookmarks,
                    testTag = "hub_nav_bookmarks",
                )
                HubNavItem(
                    icon = Icons.Rounded.MoreHoriz,
                    label = stringResource(R.string.menu),
                    selected = false,
                    onClick = onOpenSettings,
                    testTag = "hub_nav_more",
                )
            }
        }
    }
}

@Composable
private fun HubNavItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = tint,
        )
    }
}

@Composable
private fun PaperSurfOverflowMenu(
    expanded: Boolean,
    isHomePage: Boolean,
    isDesktopMode: Boolean,
    isSplitScreenEnabled: Boolean,
    onDismiss: () -> Unit,
    onNewTab: () -> Unit,
    onNewPrivateTab: () -> Unit,
    onToggleSplitScreen: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenImportExport: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onShare: () -> Unit,
    onCopyLink: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
    ) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.new_tab)) },
            onClick = { onDismiss(); onNewTab() },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.private_tab)) },
            onClick = { onDismiss(); onNewPrivateTab() },
        )
        DropdownMenuItem(
            text = {
                Text(
                    stringResource(
                        if (isSplitScreenEnabled) R.string.exit_split_screen else R.string.split_screen
                    )
                )
            },
            onClick = { onDismiss(); onToggleSplitScreen() },
        )
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(R.string.bookmarks)) },
            onClick = { onDismiss(); onOpenBookmarks() },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.history)) },
            onClick = { onDismiss(); onOpenHistory() },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.import_export_data)) },
            onClick = { onDismiss(); onOpenImportExport() },
        )
        if (!isHomePage) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.find_in_page)) },
                onClick = { onDismiss(); onOpenFindInPage() },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        if (isDesktopMode) "✓ ${stringResource(R.string.desktop_site)}"
                        else stringResource(R.string.desktop_site)
                    )
                },
                onClick = { onDismiss(); onToggleDesktopMode() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.share)) },
                onClick = { onDismiss(); onShare() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.copy_link)) },
                onClick = { onDismiss(); onCopyLink() },
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(stringResource(R.string.settings)) },
            onClick = { onDismiss(); onOpenSettings() },
        )
    }
}
