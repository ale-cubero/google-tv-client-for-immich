/*
 * TV client for Immich — a read-only Android TV client for a self-hosted Immich server.
 * Copyright (C) 2026 Alejandro Cubero
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package com.immichtv.ui.home

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.Button
import androidx.tv.material3.Card
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.immichtv.BuildConfig
import com.immichtv.ui.common.AssetThumbnail
import com.immichtv.ui.common.CardFocus
import com.immichtv.ui.common.EmptyState
import com.immichtv.ui.common.ErrorState
import com.immichtv.ui.common.LoadingState
import com.immichtv.ui.common.QrCode
import com.immichtv.ui.common.ReturnFocus
import com.immichtv.ui.common.rememberReturnFocus
import com.immichtv.ui.common.brandButtonColors
import com.immichtv.ui.i18n.Language
import com.immichtv.ui.i18n.LocalStrings
import com.immichtv.ui.theme.AppColors
import com.immichtv.ui.theme.AppDimens
import com.immichtv.ui.theme.HomeTileSize
import com.immichtv.ui.theme.TextSize
import com.immichtv.ui.theme.ThemeMode
import com.immichtv.ui.theme.screenBackground
import kotlinx.coroutines.delay
import com.immichtv.domain.Album
import com.immichtv.domain.Asset
import com.immichtv.domain.Memory
import com.immichtv.domain.Person
import com.immichtv.domain.Place
import com.immichtv.domain.SlideshowPrefs

private const val REPO_URL = "https://github.com/ale-cubero/google-tv-client-for-immich"

@Composable
fun HomeScreen(
    onOpenTimeline: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenViewer: () -> Unit,
    onOpenAlbum: (id: String, title: String) -> Unit,
    onOpenPerson: (id: String, name: String) -> Unit,
    onOpenPlace: (city: String) -> Unit,
    onChangeServer: () -> Unit,
    onLoggedOut: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val slideshowPrefs by viewModel.slideshowPrefs.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val textSize by viewModel.textSize.collectAsStateWithLifecycle()
    val homeTileSize by viewModel.homeTileSize.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    var showMenu by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showSlideshowSettings by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }
    var showLanguage by remember { mutableStateOf(false) }
    // Closing the Settings menu or one of its dialogs returns focus to the Settings button, where
    // the user opened it (otherwise Compose drops it on the first focusable, Timeline).
    val settingsFocus = remember { FocusRequester() }
    // The tile or button that opened another screen, re-focused when the user comes Back. Kept out
    // here (not in HomeContent) so it also survives a stale-data reload, as does the scroll position.
    val returnFocus = rememberReturnFocus()
    val listState = rememberLazyListState()
    val overlayOpen = showMenu || showAbout || showSlideshowSettings || showAppearance || showLanguage
    var overlayWasOpen by remember { mutableStateOf(false) }
    LaunchedEffect(overlayOpen) {
        if (overlayOpen) {
            overlayWasOpen = true
        } else if (overlayWasOpen) {
            overlayWasOpen = false
            runCatching { settingsFocus.requestFocus() }
        }
    }

    // Home stays on the back stack for the whole session — refresh stale data when it resurfaces.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) viewModel.refreshIfStale()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .screenBackground(),
    ) {
        when (val s = state) {
            is HomeUiState.Loading -> LoadingState(LocalStrings.current.homeLoading)
            is HomeUiState.Error -> ErrorState(s.message, onRetry = viewModel::load)
            is HomeUiState.Ready -> CompositionLocalProvider(LocalTileScale provides homeTileSize.scale) {
                HomeContent(
                    data = s.data,
                    openAssets = viewModel::openAssets,
                    onOpenTimeline = onOpenTimeline,
                    onOpenSearch = onOpenSearch,
                    onOpenViewer = onOpenViewer,
                    onOpenAlbum = onOpenAlbum,
                    onOpenPerson = onOpenPerson,
                    onOpenPlace = onOpenPlace,
                    loadPlaceThumbnail = viewModel::placeThumbnail,
                    onOpenSettings = { showMenu = true },
                    settingsFocus = settingsFocus,
                    returnFocus = returnFocus,
                    listState = listState,
                    onRetry = viewModel::load,
                )
            }
        }

        if (showMenu) {
            SettingsMenu(
                onChangeServer = { showMenu = false; onChangeServer() },
                onRefresh = { showMenu = false; viewModel.load() },
                onAppearance = { showMenu = false; showAppearance = true },
                onLanguage = { showMenu = false; showLanguage = true },
                onSlideshow = { showMenu = false; showSlideshowSettings = true },
                onLogout = { showMenu = false; viewModel.logout(onLoggedOut) },
                onAbout = { showMenu = false; showAbout = true },
                onDismiss = { showMenu = false },
            )
        }
        if (showAppearance) {
            AppearanceDialog(
                mode = themeMode,
                onSelect = viewModel::setThemeMode,
                textSize = textSize,
                onSelectTextSize = viewModel::setTextSize,
                tileSize = homeTileSize,
                onSelectTileSize = viewModel::setHomeTileSize,
                onDismiss = { showAppearance = false },
            )
        }
        if (showLanguage) {
            LanguageDialog(
                current = language,
                onSelect = viewModel::setLanguage,
                onDismiss = { showLanguage = false },
            )
        }
        if (showSlideshowSettings) {
            SlideshowSettingsDialog(
                prefs = slideshowPrefs,
                onSave = viewModel::saveSlideshowPrefs,
                onDismiss = { showSlideshowSettings = false },
            )
        }
        if (showAbout) AboutDialog(onDismiss = { showAbout = false })
    }
}

@Composable
private fun HomeContent(
    data: HomeData,
    openAssets: (List<Asset>, Int, Boolean) -> Unit,
    onOpenTimeline: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenViewer: () -> Unit,
    onOpenAlbum: (String, String) -> Unit,
    onOpenPerson: (String, String) -> Unit,
    onOpenPlace: (String) -> Unit,
    loadPlaceThumbnail: suspend (String) -> String,
    onOpenSettings: () -> Unit,
    settingsFocus: FocusRequester,
    returnFocus: ReturnFocus,
    listState: LazyListState,
    onRetry: () -> Unit,
) {
    val isEmpty = data == HomeData()
    val timelineFocus = remember { FocusRequester() }
    val str = LocalStrings.current
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = AppDimens.overscanV, bottom = 60.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            // Header row: Timeline on the left, Settings on the right. Part of the scrolling
            // content so nothing floats over the rails.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = AppDimens.overscanH, end = AppDimens.overscanH, bottom = 8.dp),
            ) {
                Button(
                    onClick = onOpenTimeline,
                    modifier = Modifier.height(TopBarHeight).focusRequester(timelineFocus),
                    colors = brandButtonColors(),
                ) {
                    Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(TopBarIcon))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(str.timeline)
                }
                Spacer(modifier = Modifier.weight(1f))
                SearchBar(
                    onClick = { returnFocus.remember("search"); onOpenSearch() },
                    modifier = returnFocus.modifierFor("search").width(420.dp),
                )
                Spacer(modifier = Modifier.weight(1f))
                ChromeButton(
                    Icons.Filled.Settings,
                    str.settings,
                    onClick = onOpenSettings,
                    modifier = Modifier.focusRequester(settingsFocus),
                )
            }
        }

        if (isEmpty) {
            item {
                EmptyState(
                    title = str.homeEmptyTitle,
                    subtitle = str.emptyLibrarySubtitle,
                    modifier = Modifier.fillMaxWidth().height(400.dp),
                )
            }
        }

        if (data.memories.isNotEmpty()) item {
            Rail(str.railOnThisDay) {
                itemsIndexed(data.memories) { _, memory ->
                    val key = "memory:${memory.id}"
                    MemoryTile(memory, returnFocus.modifierFor(key)) {
                        returnFocus.remember(key)
                        openAssets(memory.assets, 0, true)
                        onOpenViewer()
                    }
                }
            }
        } else if (HomeRail.MEMORIES in data.failed) item {
            FailedRail(str.railOnThisDay, onRetry)
        }

        if (data.recent.isNotEmpty()) item {
            Rail(str.railRecent) {
                itemsIndexed(data.recent) { index, asset ->
                    val key = "recent:${asset.id}"
                    AssetTile(asset, returnFocus.modifierFor(key)) {
                        returnFocus.remember(key)
                        openAssets(data.recent, index, false)
                        onOpenViewer()
                    }
                }
            }
        } else if (HomeRail.RECENT in data.failed) item {
            FailedRail(str.railRecent, onRetry)
        }

        if (data.albums.isNotEmpty()) item {
            Rail(str.railAlbums) {
                itemsIndexed(data.albums) { _, album ->
                    val key = "album:${album.id}"
                    AlbumTile(album, returnFocus.modifierFor(key)) {
                        returnFocus.remember(key)
                        onOpenAlbum(album.id, album.name)
                    }
                }
            }
        } else if (HomeRail.ALBUMS in data.failed) item {
            FailedRail(str.railAlbums, onRetry)
        }

        if (data.people.isNotEmpty()) item {
            Rail(str.railPeople) {
                itemsIndexed(data.people) { _, person ->
                    val key = "person:${person.id}"
                    PersonTile(person, returnFocus.modifierFor(key)) {
                        returnFocus.remember(key)
                        onOpenPerson(person.id, person.name)
                    }
                }
            }
        } else if (HomeRail.PEOPLE in data.failed) item {
            FailedRail(str.railPeople, onRetry)
        }

        if (data.places.isNotEmpty()) item {
            Rail(str.railPlaces) {
                itemsIndexed(data.places) { _, place ->
                    val key = "place:${place.city}"
                    PlaceTile(place, loadPlaceThumbnail, returnFocus.modifierFor(key)) {
                        returnFocus.remember(key)
                        onOpenPlace(place.city)
                    }
                }
            }
        } else if (HomeRail.PLACES in data.failed) item {
            FailedRail(str.railPlaces, onRetry)
        }

        if (data.videos.isNotEmpty()) item {
            Rail(str.railVideos) {
                itemsIndexed(data.videos) { index, asset ->
                    val key = "video:${asset.id}"
                    AssetTile(asset, returnFocus.modifierFor(key)) {
                        returnFocus.remember(key)
                        openAssets(data.videos, index, false)
                        onOpenViewer()
                    }
                }
            }
        } else if (HomeRail.VIDEOS in data.failed) item {
            FailedRail(str.railVideos, onRetry)
        }
    }

    // Deterministic initial focus so the app always opens on the Timeline button. Home is rebuilt
    // when the user comes Back from another screen: return to whatever opened it instead.
    LaunchedEffect(Unit) {
        if (!returnFocus.restore()) runCatching { timelineFocus.requestFocus() }
    }
}

/**
 * Clickable for the hand-styled controls here, which draw their own focus state (fill + border).
 * The default indication would add a rectangular 10%-black focus overlay over the rounded shape —
 * invisible on dark, a grey square on the light theme.
 */
private fun Modifier.chromeClickable(onClick: () -> Unit) =
    clickable(interactionSource = null, indication = null, onClick = onClick)

/**
 * Dismisses an overlay when its scrim is tapped (touch or mouse). Unlike `clickable`, the scrim
 * doesn't become focusable: if it were, the first Back press would move focus from the panel onto
 * the invisible scrim (Compose treats Back as "exit the focus group"), and only a second Back
 * would close the overlay.
 */
@Composable
private fun Modifier.dismissOnTapOutside(onDismiss: () -> Unit): Modifier {
    val dismiss by rememberUpdatedState(onDismiss)
    return pointerInput(Unit) { detectTapGestures { dismiss() } }
}

// Shared by the three header controls so Timeline / Search / Settings sit on one line.
private val TopBarHeight = 40.dp
private val TopBarIcon = 20.dp

@Composable
private fun SearchBar(onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(AppDimens.radiusLg)
    val border = if (focused) MaterialTheme.colorScheme.primary else AppColors.chromeBorder
    val fg = if (focused) MaterialTheme.colorScheme.onBackground else AppColors.onChrome
    // Filled on focus so it reads as an actionable button (it opens the search screen).
    val bg = if (focused) AppColors.menuFocus else AppColors.chromeBg
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .height(TopBarHeight)
            .onFocusChanged { focused = it.isFocused }
            .chromeClickable(onClick)
            .background(bg, shape)
            .border(if (focused) 2.dp else 1.dp, border, shape)
            .padding(horizontal = 20.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(TopBarIcon),
        )
        Text(
            text = LocalStrings.current.searchHint,
            color = fg,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(TopBarIcon),
        )
    }
}

/** Outlined header-style button (Settings, the failed-rail Retry): fills on focus. */
@Composable
private fun ChromeButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(AppDimens.radiusLg)
    val border = if (focused) MaterialTheme.colorScheme.primary else AppColors.chromeBorder
    val fg = if (focused) MaterialTheme.colorScheme.onBackground else AppColors.onChrome
    val bg = if (focused) AppColors.menuFocus else AppColors.chromeBg
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .height(TopBarHeight)
            .onFocusChanged { focused = it.isFocused }
            .chromeClickable(onClick)
            .background(bg, shape)
            .border(if (focused) 2.dp else 1.dp, border, shape)
            .padding(horizontal = 18.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(TopBarIcon),
        )
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun SettingsMenu(
    onChangeServer: () -> Unit,
    onRefresh: () -> Unit,
    onAppearance: () -> Unit,
    onLanguage: () -> Unit,
    onSlideshow: () -> Unit,
    onLogout: () -> Unit,
    onAbout: () -> Unit,
    onDismiss: () -> Unit,
) {
    val str = LocalStrings.current
    BackHandler(enabled = true, onBack = onDismiss)
    val firstItem = remember { FocusRequester() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.scrim)
            .dismissOnTapOutside(onDismiss),
        contentAlignment = Alignment.TopEnd,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .padding(top = 84.dp, end = 48.dp)
                .width(360.dp)
                .background(AppColors.panel, RoundedCornerShape(14.dp))
                .border(1.dp, AppColors.outline, RoundedCornerShape(14.dp))
                .padding(10.dp),
        ) {
            MenuItem(str.menuChangeServer, Icons.Filled.Dns, Modifier.focusRequester(firstItem), onChangeServer)
            MenuItem(str.menuRefresh, Icons.Filled.Refresh, onClick = onRefresh)
            MenuItem(str.menuAppearance, Icons.Filled.Palette, onClick = onAppearance)
            MenuItem(str.menuLanguage, Icons.Filled.Language, onClick = onLanguage)
            MenuItem(str.menuSlideshow, Icons.Filled.Slideshow, onClick = onSlideshow)
            MenuItem(str.menuLogout, Icons.AutoMirrored.Filled.Logout, onClick = onLogout)
            MenuItem(str.menuAbout, Icons.Filled.Info, onClick = onAbout)
        }
    }
    LaunchedEffect(Unit) { runCatching { firstItem.requestFocus() } }
}

@Composable
private fun MenuItem(
    text: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .chromeClickable(onClick)
            .background(
                if (focused) AppColors.menuFocus else Color.Transparent,
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        val fg = if (focused) MaterialTheme.colorScheme.onBackground else AppColors.textSecondary
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = text,
            color = fg,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Composable
private fun SlideshowSettingsDialog(
    prefs: SlideshowPrefs,
    onSave: (SlideshowPrefs) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true, onBack = onDismiss)
    val str = LocalStrings.current
    val firstFocus = remember { FocusRequester() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.scrim)
            .dismissOnTapOutside(onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .background(AppColors.panel, RoundedCornerShape(16.dp))
                .border(1.dp, AppColors.outline, RoundedCornerShape(16.dp))
                .padding(horizontal = 36.dp, vertical = 30.dp),
        ) {
            Text(
                text = str.slideshowTitle,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = str.slideshowInterval,
                color = AppColors.textSecondary,
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(3, 6, 10).forEachIndexed { i, seconds ->
                    OptionChip(
                        label = "${seconds}s",
                        selected = prefs.intervalSeconds == seconds,
                        modifier = if (i == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        onClick = { onSave(prefs.copy(intervalSeconds = seconds)) },
                    )
                }
            }
            Text(
                text = str.slideshowOrder,
                color = AppColors.textSecondary,
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OptionChip(
                    label = str.slideshowInOrder,
                    selected = !prefs.shuffle,
                    onClick = { onSave(prefs.copy(shuffle = false)) },
                )
                OptionChip(
                    label = str.slideshowShuffle,
                    selected = prefs.shuffle,
                    onClick = { onSave(prefs.copy(shuffle = true)) },
                )
            }
            Text(
                text = str.slideshowNote,
                color = AppColors.textTertiary,
                style = MaterialTheme.typography.bodySmall,
            )
            Button(onClick = onDismiss, colors = brandButtonColors()) { Text(str.actionDone) }
        }
    }
    LaunchedEffect(Unit) { runCatching { firstFocus.requestFocus() } }
}

@Composable
private fun AppearanceDialog(
    mode: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    textSize: TextSize,
    onSelectTextSize: (TextSize) -> Unit,
    tileSize: HomeTileSize,
    onSelectTileSize: (HomeTileSize) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true, onBack = onDismiss)
    val str = LocalStrings.current
    // Picking a size/theme re-provides a static CompositionLocal (typography/colors), which
    // recomposes the WHOLE tree and can bounce D-pad focus out of the dialog onto the content behind
    // the scrim — leaving the user unable to pick again or press Done. After each change, pull focus
    // back onto the just-selected chip, retrying because the full-tree relayout can outlast a frame
    // (and only while the dialog has actually lost focus, so we never fight the user's navigation).
    val themeFocus = remember { FocusRequester() }
    val textFocus = remember { FocusRequester() }
    val tileFocus = remember { FocusRequester() }
    var dialogHasFocus by remember { mutableStateOf(true) }
    var lastMode by remember { mutableStateOf(mode) }
    var lastText by remember { mutableStateOf(textSize) }
    var lastTile by remember { mutableStateOf(tileSize) }
    suspend fun restoreFocus(target: FocusRequester) {
        repeat(20) {
            delay(30)
            if (!dialogHasFocus) runCatching { target.requestFocus() }
        }
    }
    LaunchedEffect(mode) {
        if (mode != lastMode) { lastMode = mode; restoreFocus(themeFocus) }
    }
    LaunchedEffect(textSize) {
        if (textSize != lastText) { lastText = textSize; restoreFocus(textFocus) }
    }
    LaunchedEffect(tileSize) {
        if (tileSize != lastTile) { lastTile = tileSize; restoreFocus(tileFocus) }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.scrim)
            .dismissOnTapOutside(onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .background(AppColors.panel, RoundedCornerShape(16.dp))
                .border(1.dp, AppColors.outline, RoundedCornerShape(16.dp))
                .onFocusChanged { dialogHasFocus = it.hasFocus }
                .padding(horizontal = 36.dp, vertical = 30.dp),
        ) {
            Text(
                text = str.appearanceTitle,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = str.themeLabel,
                color = AppColors.textSecondary,
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IconOptionChip(
                    label = str.themeDark,
                    icon = Icons.Filled.DarkMode,
                    selected = mode == ThemeMode.DARK,
                    modifier = if (mode == ThemeMode.DARK) Modifier.focusRequester(themeFocus) else Modifier,
                    onClick = { onSelect(ThemeMode.DARK) },
                )
                IconOptionChip(
                    label = str.themeLight,
                    icon = Icons.Filled.LightMode,
                    selected = mode == ThemeMode.LIGHT,
                    modifier = if (mode == ThemeMode.LIGHT) Modifier.focusRequester(themeFocus) else Modifier,
                    onClick = { onSelect(ThemeMode.LIGHT) },
                )
            }
            Text(
                text = str.textSizeLabel,
                color = AppColors.textSecondary,
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OptionChip(
                    label = str.textSizeSmall,
                    selected = textSize == TextSize.SMALL,
                    modifier = if (textSize == TextSize.SMALL) Modifier.focusRequester(textFocus) else Modifier,
                    onClick = { onSelectTextSize(TextSize.SMALL) },
                )
                OptionChip(
                    label = str.textSizeNormal,
                    selected = textSize == TextSize.NORMAL,
                    modifier = if (textSize == TextSize.NORMAL) Modifier.focusRequester(textFocus) else Modifier,
                    onClick = { onSelectTextSize(TextSize.NORMAL) },
                )
                OptionChip(
                    label = str.textSizeLarge,
                    selected = textSize == TextSize.LARGE,
                    modifier = if (textSize == TextSize.LARGE) Modifier.focusRequester(textFocus) else Modifier,
                    onClick = { onSelectTextSize(TextSize.LARGE) },
                )
            }
            Text(
                text = str.homeTilesLabel,
                color = AppColors.textSecondary,
                style = MaterialTheme.typography.labelLarge,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    HomeTileSize.SMALL to str.textSizeSmall,
                    HomeTileSize.NORMAL to str.textSizeNormal,
                    HomeTileSize.LARGE to str.textSizeLarge,
                ).forEach { (size, label) ->
                    OptionChip(
                        label = label,
                        selected = tileSize == size,
                        modifier = if (tileSize == size) Modifier.focusRequester(tileFocus) else Modifier,
                        onClick = { onSelectTileSize(size) },
                    )
                }
            }
            Button(onClick = onDismiss, colors = brandButtonColors()) { Text(str.actionDone) }
        }
    }
    // Open focused on the currently-selected theme chip.
    LaunchedEffect(Unit) { runCatching { themeFocus.requestFocus() } }
}

@Composable
private fun LanguageDialog(
    current: Language,
    onSelect: (Language) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(enabled = true, onBack = onDismiss)
    val str = LocalStrings.current
    val currentFocus = remember { FocusRequester() }
    // Dropdown-style menu anchored under the Settings button (like the Settings menu itself).
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.scrim)
            .dismissOnTapOutside(onDismiss),
        contentAlignment = Alignment.TopEnd,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier
                .padding(top = 84.dp, end = 48.dp)
                .width(300.dp)
                .background(AppColors.panel, RoundedCornerShape(14.dp))
                .border(1.dp, AppColors.outline, RoundedCornerShape(14.dp))
                .padding(vertical = 10.dp),
        ) {
            Text(
                text = str.languageTitle,
                color = AppColors.textSecondary,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            )
            Language.entries.forEach { lang ->
                val selected = current == lang
                LanguageRow(
                    label = lang.displayName,
                    selected = selected,
                    modifier = if (selected) Modifier.focusRequester(currentFocus) else Modifier,
                    // Dropdown behavior: pick and close immediately.
                    onClick = { onSelect(lang); onDismiss() },
                )
            }
        }
    }
    // Open with focus on the current language.
    LaunchedEffect(Unit) { runCatching { currentFocus.requestFocus() } }
}

@Composable
private fun LanguageRow(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) MaterialTheme.colorScheme.onBackground else AppColors.textSecondary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .onFocusChanged { focused = it.isFocused }
            .chromeClickable(onClick)
            .background(
                if (focused) AppColors.menuFocus else Color.Transparent,
                RoundedCornerShape(8.dp),
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * A selected chip is filled with primary, so a primary focus border would vanish into it — focus on
 * the selected chip then needs a contrasting (text-colored) ring to be visible from the couch.
 */
@Composable
private fun chipBorderColor(selected: Boolean, focused: Boolean) = when {
    focused && selected -> MaterialTheme.colorScheme.onSurface
    focused -> MaterialTheme.colorScheme.primary
    else -> AppColors.outline
}

@Composable
private fun IconOptionChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        selected -> MaterialTheme.colorScheme.primary
        focused -> AppColors.menuFocus
        else -> Color.Transparent
    }
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .chromeClickable(onClick)
            .background(bg, RoundedCornerShape(18.dp))
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = chipBorderColor(selected, focused),
                shape = RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 18.dp, vertical = 10.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
        Text(text = label, color = fg, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        selected -> MaterialTheme.colorScheme.primary
        focused -> AppColors.menuFocus
        else -> Color.Transparent
    }
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = modifier
            .onFocusChanged { focused = it.isFocused }
            .chromeClickable(onClick)
            .background(bg, RoundedCornerShape(18.dp))
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = chipBorderColor(selected, focused),
                shape = RoundedCornerShape(18.dp),
            )
            .padding(horizontal = 18.dp, vertical = 8.dp),
    ) {
        Text(text = label, color = fg, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    BackHandler(enabled = true, onBack = onDismiss)
    val str = LocalStrings.current
    val closeFocus = remember { FocusRequester() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.scrim)
            .dismissOnTapOutside(onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(28.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .widthIn(max = 680.dp)
                .background(AppColors.panel, RoundedCornerShape(16.dp))
                .border(1.dp, AppColors.outline, RoundedCornerShape(16.dp))
                .padding(horizontal = 40.dp, vertical = 36.dp),
        ) {
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "TV client for Immich",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = str.version(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                    color = AppColors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                )
                AboutRow(str.aboutDeveloper, "Alejandro Cubero")
                AboutRow(str.aboutLicense, "GNU AGPL-3.0")
                AboutRow(str.aboutGithub, REPO_URL.removePrefix("https://"))
                Text(
                    text = str.aboutDescription,
                    color = AppColors.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.padding(top = 10.dp).focusRequester(closeFocus),
                    colors = brandButtonColors(),
                ) { Text(str.aboutClose) }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QrCode(content = REPO_URL)
                Text(
                    text = str.aboutScan,
                    color = AppColors.textTertiary,
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
    // Focus the Close button so the dialog is immediately dismissable with OK or Back.
    LaunchedEffect(Unit) { runCatching { closeFocus.requestFocus() } }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row {
        Text(
            text = "$label:  ",
            color = AppColors.textTertiary,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
private fun Rail(
    title: String,
    content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit,
) {
    // Keep the focused tile ~18% from the left edge instead of riding the right edge before it
    // scrolls (same pivot feel as the timeline grid).
    val pivotSpec = remember {
        object : BringIntoViewSpec {
            override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) =
                offset - containerSize * 0.18f
        }
    }
    Column(modifier = Modifier.padding(vertical = AppDimens.railSpacing / 2)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = AppDimens.overscanH, bottom = 12.dp),
        )
        CompositionLocalProvider(LocalBringIntoViewSpec provides pivotSpec) {
            LazyRow(
                // Restore the last-focused tile when returning to this rail.
                modifier = Modifier.focusRestorer(),
                contentPadding = PaddingValues(horizontal = AppDimens.overscanH),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
        }
    }
}

/**
 * A rail whose fetch failed: keeps the title so the section doesn't silently vanish, with a short
 * note and a focusable Retry (reloads Home) so it's still D-pad operable.
 */
@Composable
private fun FailedRail(title: String, onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .padding(vertical = AppDimens.railSpacing / 2)
            .padding(horizontal = AppDimens.overscanH),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.CloudOff,
                contentDescription = null,
                tint = AppColors.error,
                modifier = Modifier.size(TopBarIcon),
            )
            Text(
                text = LocalStrings.current.railLoadFailed,
                color = AppColors.textSecondary,
                style = MaterialTheme.typography.bodyLarge,
            )
            ChromeButton(Icons.Filled.Refresh, LocalStrings.current.retry, onClick = onRetry)
        }
    }
}

/** Scale for the Home tiles, from the user's Home thumbnail size ([HomeTileSize]). */
private val LocalTileScale = staticCompositionLocalOf { HomeTileSize.NORMAL.scale }

@Composable
private fun AssetTile(asset: Asset, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val s = LocalTileScale.current
    Card(
        onClick = onClick,
        border = CardFocus.border(),
        scale = CardFocus.scale(),
        modifier = modifier.size(180.dp * s),
    ) {
        AssetThumbnail(asset, modifier = Modifier.fillMaxSize())
    }
}

@Composable
private fun AlbumTile(album: Album, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // Overlay style (like Places/Memories): name + count sit over the thumbnail on a gradient,
    // inside the card so they scale with the image and are never covered.
    val s = LocalTileScale.current
    Card(
        onClick = onClick,
        border = CardFocus.border(),
        scale = CardFocus.scale(),
        modifier = modifier.size(200.dp * s),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(AppColors.placeholder)) {
            AsyncImage(
                model = album.thumbnailUrl,
                contentDescription = album.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp * s)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))),
            )
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                Text(
                    text = album.name,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = LocalStrings.current.items(album.assetCount),
                    color = Color(0xFFDFE3E7),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun PersonTile(person: Person, modifier: Modifier = Modifier, onClick: () -> Unit) {
    // Overlay style (like Places/Memories): name over the avatar on a gradient, inside the card.
    val s = LocalTileScale.current
    Card(
        onClick = onClick,
        border = CardFocus.border(),
        scale = CardFocus.scale(),
        modifier = modifier.size(140.dp * s),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(AppColors.placeholder)) {
            AsyncImage(
                model = person.thumbnailUrl,
                contentDescription = person.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp * s)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))),
            )
            Text(
                text = person.name,
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.align(Alignment.BottomStart).padding(12.dp),
            )
        }
    }
}

@Composable
private fun PlaceTile(
    place: Place,
    loadThumbnail: suspend (String) -> String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // A labeled location banner (like memories): city name over the representative photo. The label
    // is inside the card, so it scales with the image and is never covered.
    // Thumbnail loads lazily once the tile is composed (in view), keyed by city.
    val thumbnailUrl by produceState(place.thumbnailUrl, place.city) {
        if (value.isBlank()) value = loadThumbnail(place.city)
    }
    val s = LocalTileScale.current
    Card(
        onClick = onClick,
        border = CardFocus.border(),
        scale = CardFocus.scale(),
        modifier = modifier.width(240.dp * s).height(150.dp * s),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(AppColors.placeholder)) {
            AsyncImage(
                model = thumbnailUrl,
                contentDescription = place.city,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp * s)
                    .align(Alignment.BottomCenter)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.LocationOn,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = place.city,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MemoryTile(memory: Memory, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val s = LocalTileScale.current
    Card(
        onClick = onClick,
        border = CardFocus.border(),
        scale = CardFocus.scale(),
        modifier = modifier.width(280.dp * s).height(160.dp * s),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(AppColors.placeholder)) {
            memory.assets.firstOrNull()?.let { cover ->
                AssetThumbnail(cover, modifier = Modifier.fillMaxSize())
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(88.dp * s)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000))),
                    ),
            )
            Column(modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                Text(
                    text = memory.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (memory.subtitle.isNotEmpty()) {
                    Text(
                        text = memory.subtitle,
                        color = Color(0xFFDFE3E7),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
