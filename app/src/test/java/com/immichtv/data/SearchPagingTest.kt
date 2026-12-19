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
package com.immichtv.data

import com.immichtv.data.remote.AssetDto
import com.immichtv.data.remote.SearchAssetsDto
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SearchPagingTest {

    private fun assets(from: Int, count: Int) = (from until from + count).map { AssetDto(id = "a$it") }

    @Test fun followsCursorPastTheThousandItemPageLimit() = runBlocking {
        val cursors = mutableListOf<String?>()
        val result = collectSearchPages(limit = MAX_COLLECTION_ASSETS) { size, cursor, _ ->
            cursors += cursor
            assertEquals(SEARCH_PAGE_SIZE, size)
            when (cursor) {
                null -> SearchAssetsDto(assets(0, 1000), nextCursor = "c1")
                "c1" -> SearchAssetsDto(assets(1000, 1000), nextCursor = "c2")
                else -> SearchAssetsDto(assets(2000, 250), nextCursor = null)
            }
        }
        assertEquals(listOf(null, "c1", "c2"), cursors)
        assertEquals(2250, result.size)
        assertEquals((0 until 2250).map { "a$it" }, result.map { it.id })
    }

    @Test fun followsPageNumbersOnOlderServers() = runBlocking {
        val pages = mutableListOf<Int>()
        val result = collectSearchPages(limit = MAX_COLLECTION_ASSETS) { _, cursor, page ->
            assertEquals(null, cursor)
            pages += page
            if (page < 3) SearchAssetsDto(assets((page - 1) * 1000, 1000), nextPage = "${page + 1}")
            else SearchAssetsDto(assets(2000, 10))
        }
        assertEquals(listOf(1, 2, 3), pages)
        assertEquals(2010, result.size)
    }

    @Test fun stopsAtTheLimit() = runBlocking {
        var calls = 0
        val result = collectSearchPages(limit = 1500) { size, _, _ ->
            calls++
            assertEquals(1000, size) // constant page size keeps page-number paging aligned
            SearchAssetsDto(assets(calls * 1000, 1000), nextCursor = "more")
        }
        assertEquals(2, calls)
        assertEquals(1500, result.size)
    }

    @Test fun smallLimitIsOneSmallPage() = runBlocking {
        val sizes = mutableListOf<Int>()
        val result = collectSearchPages(limit = 1) { size, _, _ ->
            sizes += size
            SearchAssetsDto(assets(0, 1), nextCursor = "more")
        }
        assertEquals(listOf(1), sizes)
        assertEquals(1, result.size)
    }

    @Test fun emptyPageEndsPagingEvenWithACursor() = runBlocking {
        var calls = 0
        val result = collectSearchPages(limit = 100) { _, _, _ ->
            calls++
            SearchAssetsDto(emptyList(), nextCursor = "stuck")
        }
        assertEquals(1, calls)
        assertEquals(0, result.size)
    }
}
