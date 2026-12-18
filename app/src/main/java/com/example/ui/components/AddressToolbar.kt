package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.browser.BrowserTab
import com.example.browser.UrlUtils
import com.example.ui.theme.PrivateAccent
import com.example.ui.theme.PrivateSurfaceDark
import com.example.ui.theme.ShieldWarning

@Composable
fun AddressToolbar(
    activeTab: BrowserTab,
    isAdBlockActiveForPage: Boolean,
    isBookmarked: Boolean,
    onNavigateInput: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReloadOrStop: () -> Unit,
    onHome: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenShield: () -> Unit,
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
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }
    var textValue by remember(activeTab.id) { mutableStateOf(activeTab.url) }
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(activeTab.url, isFocused) {
        if (!isFocused) {
            textValue = activeTab.url
        }
    }

    val surfaceColor = if (activeTab.isPrivate) {
        PrivateSurfaceDark
    } else {
        MaterialTheme.colorScheme.surface
    }

    val fieldContainerColor = if (activeTab.isPrivate) {
        Color(0xFF231D36)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    val accentColor = if (activeTab.isPrivate) PrivateAccent else MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(surfaceColor)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val isWide = maxWidth >= 600.dp

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isWide) {
                    IconButton(
                        onClick = onBack,
                        enabled = activeTab.canGoBack || !activeTab.isHomePage,
                        modifier = Modifier.testTag("toolbar_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onForward,
                        enabled = activeTab.canGoForward,
                        modifier = Modifier.testTag("toolbar_forward_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = stringResource(R.string.forward),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    IconButton(
                        onClick = onHome,
                        modifier = Modifier.testTag("toolbar_home_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = stringResource(R.string.home),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(6.dp))
                }

                // Omnibox Pill
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(fieldContainerColor)
                        .border(
                            width = if (isFocused) 1.5.dp else 1.dp,
                            color = if (isFocused) {
                                accentColor
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
                            },
                            shape = RoundedCornerShape(24.dp),
                        )
                        .padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val leadingIcon = when {
                        isFocused -> Icons.Rounded.Search
                        activeTab.isHomePage -> Icons.Rounded.Search
                        UrlUtils.isSecure(activeTab.url) -> Icons.Rounded.Lock
                        else -> Icons.Rounded.Public
                    }
                    val leadingTint = when {
                        activeTab.isPrivate -> PrivateAccent
                        !isFocused && !activeTab.isHomePage && UrlUtils.isSecure(activeTab.url) ->
                            MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        tint = leadingTint,
                        modifier = Modifier.size(18.dp),
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        val displayValue = when {
                            isFocused -> textValue
                            activeTab.isHomePage -> ""
                            else -> UrlUtils.formatAddressLabel(activeTab.url)
                        }
                        BasicTextField(
                            value = displayValue,
                            onValueChange = { textValue = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = if (activeTab.isPrivate) Color.White
                                else MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(accentColor),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go,
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = {
                                    onNavigateInput(textValue)
                                    focusManager.clearFocus()
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    isFocused = focusState.isFocused
                                    if (focusState.isFocused) {
                                        textValue = activeTab.url
                                    }
                                }
                                .testTag("omnibox_input"),
                            decorationBox = { inner ->
                                if (displayValue.isEmpty()) {
                                    Text(
                                        text = stringResource(R.string.search_or_url),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (activeTab.isPrivate) {
                                            Color.White.copy(alpha = 0.6f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                inner()
                            },
                        )
                    }

                    if (isFocused && textValue.isNotEmpty()) {
                        IconButton(
                            onClick = { textValue = "" },
                            modifier = Modifier.testTag("clear_omnibox_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Clear,
                                contentDescription = stringResource(R.string.clear_input),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        // Integrated AdBlock Shield button with live blocked counter pill
                        Box(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(onClick = onOpenShield)
                                .padding(horizontal = 8.dp)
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
                                    modifier = Modifier.size(18.dp),
                                )
                                if (activeTab.blockedCount > 0 && isAdBlockActiveForPage) {
                                    Text(
                                        text = if (activeTab.blockedCount > 99) {
                                            "99+"
                                        } else {
                                            activeTab.blockedCount.toString()
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }

                        if (!activeTab.isHomePage) {
                            IconButton(
                                onClick = onReloadOrStop,
                                modifier = Modifier.testTag("reload_button"),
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
                                    tint = if (activeTab.isPrivate) Color.White
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp),
                                )
                            }
                        }
                    }
                }

                if (isWide) {
                    IconButton(
                        onClick = onToggleBookmark,
                        enabled = !activeTab.isHomePage,
                        modifier = Modifier.testTag("toolbar_bookmark_button"),
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) {
                                Icons.Rounded.Bookmark
                            } else {
                                Icons.Outlined.BookmarkBorder
                            },
                            contentDescription = stringResource(R.string.bookmark),
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                // Overflow Menu
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("overflow_menu_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.menu),
                            tint = if (activeTab.isPrivate) Color.White
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.new_tab)) },
                            leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onNewTab()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.private_tab)) },
                            leadingIcon = {
                                Icon(Icons.Rounded.VisibilityOff, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onNewPrivateTab()
                            },
                        )
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.bookmarks)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.BookmarkBorder, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenBookmarks()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.history)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.History, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenHistory()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.import_export_data)) },
                            leadingIcon = {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenImportExport()
                            },
                        )
                        if (!activeTab.isHomePage) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.find_in_page)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Search, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onOpenFindInPage()
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (activeTab.isDesktopMode) {
                                            "✓ ${stringResource(R.string.desktop_site)}"
                                        } else {
                                            stringResource(R.string.desktop_site)
                                        }
                                    )
                                },
                                leadingIcon = {
                                    Icon(Icons.Outlined.DesktopWindows, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onToggleDesktopMode()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Share, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onShare()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.copy_link)) },
                                leadingIcon = {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                                },
                                onClick = {
                                    menuExpanded = false
                                    onCopyLink()
                                },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings)) },
                            leadingIcon = {
                                Icon(Icons.Outlined.Settings, contentDescription = null)
                            },
                            onClick = {
                                menuExpanded = false
                                onOpenSettings()
                            },
                        )
                    }
                }
            }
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
                PrivateAccent.copy(alpha = 0.25f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            },
        )
    }
}

@Composable
fun CompactBottomNavBar(
    canGoBack: Boolean,
    canGoForward: Boolean,
    isHomePage: Boolean,
    isBookmarked: Boolean,
    isPrivate: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onToggleBookmark: () -> Unit,
    onNewTab: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgColor = if (isPrivate) PrivateSurfaceDark else MaterialTheme.colorScheme.surface
    Surface(
        color = bgColor,
        tonalElevation = 2.dp,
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
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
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
                IconButton(
                    onClick = onHome,
                    modifier = Modifier.testTag("bottom_home_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = stringResource(R.string.home),
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(
                    onClick = onToggleBookmark,
                    enabled = !isHomePage,
                    modifier = Modifier.testTag("bottom_bookmark_button"),
                ) {
                    Icon(
                        imageVector = if (isBookmarked) {
                            Icons.Rounded.Bookmark
                        } else {
                            Icons.Outlined.BookmarkBorder
                        },
                        contentDescription = stringResource(R.string.bookmark),
                        tint = if (isBookmarked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.size(22.dp),
                    )
                }
                IconButton(
                    onClick = onNewTab,
                    modifier = Modifier.testTag("bottom_new_tab_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.new_tab),
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}
