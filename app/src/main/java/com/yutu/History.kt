package com.yutu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yutu.icons.AppIcons

/**
 * The full watch-history page ("See all" from Library), in YouTube's shape: newest first,
 * compact rows with an × to remove one, and "Clear all" for the history kept on this phone.
 *
 * Signed in, the default list is the account's own YouTube history (pageable, read-only here);
 * "This device" switches to YUTU's local copy, which can be edited and cleared without
 * talking to undocumented YouTube endpoints.
 */
@Composable
fun HistoryScreen(
    lib: LibraryData,
    contentPadding: PaddingValues,
    onOpen: (VideoItem) -> Unit,
    scrollToTop: Int = 0,
) {
    val signedIn = Account.signedIn
    var deviceOnly by remember(signedIn) { mutableStateOf(!signedIn) }
    val accountMode = signedIn && !deviceOnly
    LaunchedEffect(accountMode) { if (accountMode) lib.history.ensureLoaded() }

    val top = pageBodyTop()
    val listState = rememberLazyListState()
    val state = rememberScrollToTop(scrollToTop, listState)
    val videos = if (accountMode) lib.history.videos else WatchHistory.videos
    var confirmClear by remember { mutableStateOf(false) }

    val nearEnd by remember {
        derivedStateOf {
            val last = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= listState.layoutInfo.totalItemsCount - 4
        }
    }
    LaunchedEffect(nearEnd, videos.size, accountMode) {
        if (accountMode && nearEnd && videos.isNotEmpty()) lib.history.loadMore()
    }
    LaunchedEffect(lib.history.generation) { if (accountMode) listState.scrollToItem(0) }

    PullToRefresh(
        enabled = accountMode,
        refreshing = lib.history.refreshing,
        onRefresh = lib.history::refresh,
        topPadding = top,
    ) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            LazyColumn(state = state, contentPadding = contentPadding.withTop(top)) {
                item(key = "history-title") {
                    LargePageTitle(
                        stringResource(R.string.ui_history),
                        fontSize = LargePageTitleCompactFontSize,
                        barAligned = false,
                    )
                }
                if (signedIn) {
                    item(key = "history-source") {
                        PillSegmentedControl(
                            options = listOf(
                                stringResource(R.string.ui_history_account),
                                stringResource(R.string.ui_history_device),
                            ),
                            selectedIndex = if (deviceOnly) 1 else 0,
                            onSelect = { deviceOnly = it == 1 },
                            modifier = Modifier.padding(start = PageGutter, end = PageGutter, bottom = 4.dp),
                        )
                    }
                }
                if (!accountMode && videos.isNotEmpty()) {
                    item(key = "history-clear") {
                        Row(Modifier.fillMaxWidth().padding(end = 12.dp)) {
                            Spacer(Modifier.weight(1f))
                            TextLink(stringResource(R.string.ui_history_clear_all)) { confirmClear = true }
                        }
                    }
                }
                items(videos, key = { it.id }) { video ->
                    HistoryRow(
                        video,
                        onClick = { onOpen(video) },
                        onRemove = if (accountMode) null else ({ WatchHistory.remove(video.id) }),
                    )
                }
                // Unkeyed trailing items, as in FeedList: a keyed loader would hold scroll.
                when {
                    accountMode && lib.history.error != null && videos.isEmpty() -> item {
                        EmptyState(
                            icon = AppIcons.CloudOff,
                            title = stringResource(R.string.ui_feed_error_title),
                            body = lib.history.error.orEmpty(),
                            action = { PillButton(stringResource(R.string.ui_try_again), onClick = { lib.history.refresh() }) },
                        )
                    }
                    accountMode && (lib.history.loading || lib.history.hasMore) -> item {
                        Box(Modifier.padding(horizontal = PageGutter)) { MoreVideoSkeletons(count = 2) }
                    }
                    videos.isEmpty() && (!accountMode || !lib.history.loading) -> item {
                        EmptyState(
                            icon = AppIcons.History,
                            title = stringResource(R.string.ui_history),
                            body = if (accountMode) stringResource(R.string.ui_history_empty)
                            else stringResource(R.string.ui_history_local_empty),
                        )
                    }
                }
            }
            PageTopFade(listState)
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.ui_history_clear_title)) },
            text = { Text(stringResource(R.string.ui_history_clear_body)) },
            confirmButton = {
                TextButton(onClick = { WatchHistory.clear(); confirmClear = false }) {
                    Text(stringResource(R.string.ui_history_clear))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.ui_cancel)) }
            },
        )
    }
}

@Composable
private fun HistoryRow(
    video: VideoItem,
    onClick: () -> Unit,
    onRemove: (() -> Unit)?,
) {
    val c = MaterialTheme.colorScheme
    Box(Modifier.padding(horizontal = PageGutter)) {
        VideoRow(video, onClick = onClick) {
            if (onRemove != null) {
                Box(
                    Modifier.size(40.dp).pressable(onClick = onRemove),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Close,
                        stringResource(R.string.ui_history_remove),
                        tint = c.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
