package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Tab
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.browser.BookmarkItem
import com.example.browser.BrowserTab
import com.example.browser.CommandFilter
import com.example.browser.HistoryItem
import com.example.browser.SearchEngine
import com.example.browser.UrlUtils

@Composable
fun UnifiedCommandSearchOverlay(
    query: String,
    activeFilter: CommandFilter,
    allTabs: List<BrowserTab>,
    bookmarks: List<BookmarkItem>,
    history: List<HistoryItem>,
    searchEngine: SearchEngine,
    onQueryChange: (String) -> Unit,
    onFilterChange: (CommandFilter) -> Unit,
    onSubmitQuery: (String) -> Unit,
    onSearchInNewTab: (String) -> Unit,
    onSelectTab: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onOpenUrlInNewTab: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val normalized = query.trim().lowercase()

    val matchingTabs = remember(allTabs, normalized) {
        if (normalized.isEmpty()) allTabs
        else allTabs.filter {
            it.title.lowercase().contains(normalized) || it.url.lowercase().contains(normalized)
        }
    }

    val matchingBookmarks = remember(bookmarks, normalized) {
        if (normalized.isEmpty()) bookmarks
        else bookmarks.filter {
            it.title.lowercase().contains(normalized) || it.url.lowercase().contains(normalized)
        }
    }

    val matchingHistory = remember(history, normalized) {
        if (normalized.isEmpty()) history.take(15)
        else history.filter {
            it.title.lowercase().contains(normalized) || it.url.lowercase().contains(normalized)
        }.take(25)
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Top Command Search Pill (matches Image 1 right phone!)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        width = 1.5.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(16.dp),
                    )
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(10.dp))
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            if (query.isNotBlank()) onSubmitQuery(query)
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                        .testTag("command_search_input"),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(R.string.command_search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        inner()
                    },
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "⌘K",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                    )
                }
            }

            IconButton(
                onClick = {
                    if (query.isNotEmpty()) onQueryChange("") else onClose()
                },
                modifier = Modifier.testTag("command_search_close"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.close),
                )
            }
        }

        // Results List
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Instant Google / URL action row when user types
            if (query.isNotBlank()) {
                item(key = "direct_search") {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSubmitQuery(query) }
                            .testTag("command_direct_search_row"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Pesquisar no ${searchEngine.displayName}: \"$query\"",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = UrlUtils.resolveInput(query, searchEngine),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    // Dedicated 1-tap "Search in new tab" row
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSearchInNewTab(query) }
                            .testTag("command_search_new_tab_row"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Pesquisar no Google em nova aba: \"$query\"",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }

            // Section: ABAS ABERTAS
            if ((activeFilter == CommandFilter.ALL || activeFilter == CommandFilter.TABS) &&
                matchingTabs.isNotEmpty()
            ) {
                item(key = "hdr_tabs") {
                    CommandSectionHeader(
                        icon = Icons.Outlined.Tab,
                        title = stringResource(R.string.open_tabs_header),
                        count = matchingTabs.size,
                    )
                }
                items(matchingTabs, key = { "tab_${it.id}" }) { tab ->
                    CommandResultRow(
                        title = tab.title.ifBlank { UrlUtils.formatAddressLabel(tab.url).ifBlank { "Nova aba" } },
                        subtitle = UrlUtils.formatAddressLabel(tab.url).ifBlank { "Página inicial" },
                        leading = { TabFaviconBadge(tab = tab, isActive = false, size = 28.dp) },
                        trailingIcon = Icons.AutoMirrored.Rounded.ArrowForward,
                        trailingTint = MaterialTheme.colorScheme.primary,
                        onClick = { onSelectTab(tab.id) },
                    )
                }
            }

            // Section: FAVORITOS
            if ((activeFilter == CommandFilter.ALL || activeFilter == CommandFilter.BOOKMARKS) &&
                matchingBookmarks.isNotEmpty()
            ) {
                item(key = "hdr_bookmarks") {
                    Spacer(modifier = Modifier.height(6.dp))
                    CommandSectionHeader(
                        icon = Icons.Outlined.BookmarkBorder,
                        title = stringResource(R.string.bookmarks_header),
                        count = matchingBookmarks.size,
                    )
                }
                items(matchingBookmarks, key = { "bm_${it.url}" }) { item ->
                    CommandResultRow(
                        title = item.title,
                        subtitle = UrlUtils.formatAddressLabel(item.url),
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        },
                        trailingIcon = Icons.Rounded.Bookmark,
                        trailingTint = MaterialTheme.colorScheme.primary,
                        onClick = { onOpenUrl(item.url) },
                        onOpenNewTab = { onOpenUrlInNewTab(item.url) },
                    )
                }
            }

            // Section: HISTÓRICO
            if ((activeFilter == CommandFilter.ALL || activeFilter == CommandFilter.HISTORY) &&
                matchingHistory.isNotEmpty()
            ) {
                item(key = "hdr_history") {
                    Spacer(modifier = Modifier.height(6.dp))
                    CommandSectionHeader(
                        icon = Icons.Outlined.History,
                        title = stringResource(R.string.history_header),
                        count = matchingHistory.size,
                    )
                }
                items(matchingHistory, key = { "hist_${it.url}_${it.visitedAt}" }) { item ->
                    CommandResultRow(
                        title = item.title,
                        subtitle = UrlUtils.formatAddressLabel(item.url),
                        leading = {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        },
                        onClick = { onOpenUrl(item.url) },
                        onOpenNewTab = { onOpenUrlInNewTab(item.url) },
                    )
                }
            }

            val totalShown = when (activeFilter) {
                CommandFilter.ALL -> matchingTabs.size + matchingBookmarks.size + matchingHistory.size
                CommandFilter.TABS -> matchingTabs.size
                CommandFilter.BOOKMARKS -> matchingBookmarks.size
                CommandFilter.HISTORY -> matchingHistory.size
            }
            if (totalShown == 0 && query.isNotBlank()) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.no_command_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp),
                    )
                }
            }
        }

        // Bottom Category Filter Pills (Tudo • Abas • Favoritos • Histórico) matching Image 1!
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val filters = listOf(
                CommandFilter.ALL to R.string.filter_all,
                CommandFilter.TABS to R.string.filter_tabs,
                CommandFilter.BOOKMARKS to R.string.filter_bookmarks,
                CommandFilter.HISTORY to R.string.filter_history,
            )
            items(filters, key = { it.first.name }) { (filter, labelRes) ->
                val selected = filter == activeFilter
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .clickable { onFilterChange(filter) }
                        .testTag("command_filter_${filter.name.lowercase()}"),
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CommandSectionHeader(
    icon: ImageVector,
    title: String,
    count: Int,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "$count ${if (count == 1) "resultado" else "resultados"}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CommandResultRow(
    title: String,
    subtitle: String,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    onOpenNewTab: (() -> Unit)? = null,
    trailingIcon: ImageVector? = null,
    trailingTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onOpenNewTab != null) {
            IconButton(onClick = onOpenNewTab) {
                Icon(
                    imageVector = Icons.Rounded.OpenInNew,
                    contentDescription = "Abrir em nova aba",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        } else if (trailingIcon != null) {
            Box(modifier = Modifier.padding(end = 8.dp)) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = trailingTint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}
