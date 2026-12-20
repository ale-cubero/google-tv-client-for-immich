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
package com.immichtv.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Puts focus back on the item that opened another screen (the viewer, an album, …) when the user
 * comes Back.
 *
 * Navigation Compose disposes a destination's composition while another screen is on top of it and
 * rebuilds it on Back: everything held in plain `remember` (FocusRequesters, focusRestorer's memory)
 * is gone, and the screen's "initial focus" effect runs again — landing on the first item, or on
 * whatever Compose finds first when that item is scrolled out. Only `rememberSaveable` state
 * survives, so the opener's key is kept there and re-focused on the rebuilt screen.
 *
 * Usage: call [remember] with a stable key when an item is clicked, give that item [modifierFor]
 * its key, and in the screen's initial-focus effect try [restore] before the default target.
 */
class ReturnFocus internal constructor(private val savedKey: MutableState<String?>) {
    private val requester = FocusRequester()
    private var targetFocused by mutableStateOf(false)

    /** Records [key] as the item to return to. Call it from the item's onClick. */
    fun remember(key: String) {
        savedKey.value = key
    }

    /** Attaches the restore target to the item whose key was recorded; a no-op for every other item. */
    fun modifierFor(key: String): Modifier =
        if (savedKey.value == key) {
            Modifier
                .focusRequester(requester)
                .onFocusChanged { targetFocused = it.isFocused }
        } else {
            Modifier
        }

    /**
     * Re-focuses the recorded item, retrying for a few frames while a lazy list restores its scroll
     * position and composes the item. Returns false (so the caller falls back to its default focus)
     * when nothing was recorded or the item never shows up.
     */
    suspend fun restore(): Boolean {
        if (savedKey.value == null) return false
        repeat(RESTORE_FRAMES) {
            if (targetFocused) return true
            // Throws while the item isn't composed (FocusRequester not attached yet).
            runCatching { requester.requestFocus() }
            withFrameNanos { }
        }
        return targetFocused
    }

    private companion object {
        const val RESTORE_FRAMES = 30
    }
}

@Composable
fun rememberReturnFocus(): ReturnFocus {
    val savedKey = rememberSaveable { mutableStateOf<String?>(null) }
    return remember(savedKey) { ReturnFocus(savedKey) }
}
