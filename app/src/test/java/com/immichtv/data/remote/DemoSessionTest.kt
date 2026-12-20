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
package com.immichtv.data.remote

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoSessionTest {

    @Test
    fun `only the exact demo base url counts as the demo server`() {
        assertTrue(DemoServer.isDemoBase("https://demo.immich.app"))
        assertTrue(DemoServer.isDemoBase("https://demo.immich.app/"))
        assertTrue(DemoServer.isDemoBase("https://DEMO.immich.app"))
        assertFalse(DemoServer.isDemoBase("http://demo.immich.app"))
        assertFalse(DemoServer.isDemoBase("https://demo.immich.app:8443"))
        assertFalse(DemoServer.isDemoBase("https://demo.immich.app/immich"))
        assertFalse(DemoServer.isDemoBase("https://demo.immich.app.evil.example"))
        assertFalse(DemoServer.isDemoBase("https://photos.example.com"))
        assertFalse(DemoServer.isDemoBase(""))
    }

    @Test
    fun `logs in when there is no token yet`() {
        assertTrue(DemoSession.shouldLogin(current = "", currentAgeMs = 0, sent = null))
    }

    @Test
    fun `logs in again when the request carried the current token`() {
        // The demo was reset: our token is gone server-side.
        assertTrue(DemoSession.shouldLogin(current = "t1", currentAgeMs = 60_000, sent = "t1"))
        assertTrue(DemoSession.shouldLogin(current = "t1", currentAgeMs = 0, sent = "t1"))
    }

    @Test
    fun `just retries when another request already renewed the token`() {
        assertFalse(DemoSession.shouldLogin(current = "t2", currentAgeMs = 1_000, sent = "t1"))
    }

    @Test
    fun `unknown sent token - retries with a fresh token, renews an old one`() {
        assertFalse(DemoSession.shouldLogin(current = "t1", currentAgeMs = 1_000, sent = null))
        assertTrue(DemoSession.shouldLogin(current = "t1", currentAgeMs = DemoSession.FRESH_MS + 1, sent = null))
    }
}
