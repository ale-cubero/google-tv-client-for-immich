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

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** Request bodies as the app's Json (NetworkModule) encodes them. Immich 4 rejects mixed shapes. */
class SearchRequestJsonTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Test fun structuredMetadataRequestHasNoDeprecatedFields() {
        val body = SearchMetadataRequest(
            size = 1000,
            filter = SearchFilterDto(
                personIds = IdsFilterDto(all = listOf("p1")),
                visibility = ValueFilterDto("timeline"),
            ),
            cursor = "abc",
        )
        assertEquals(
            """{"size":1000,"filter":{"personIds":{"all":["p1"]},"visibility":{"eq":"timeline"}},"cursor":"abc"}""",
            json.encodeToString(body),
        )
    }

    @Test fun firstStructuredPageSendsNoCursor() {
        val body = SearchMetadataRequest(size = 40, filter = SearchFilterDto(type = ValueFilterDto("VIDEO")))
        assertEquals("""{"size":40,"filter":{"type":{"eq":"VIDEO"}}}""", json.encodeToString(body))
    }

    @Test fun flatMetadataRequestForOlderServers() {
        val body = SearchMetadataRequest(size = 1000, city = "Madrid", visibility = "timeline", page = 2)
        assertEquals(
            """{"size":1000,"city":"Madrid","visibility":"timeline","page":2}""",
            json.encodeToString(body),
        )
    }

    @Test fun smartRequestAlwaysSendsSizeAndVisibility() {
        assertEquals(
            """{"query":"dog","size":100,"filter":{"visibility":{"eq":"timeline"}}}""",
            json.encodeToString(
                SmartSearchRequest(query = "dog", size = 100, filter = SearchFilterDto(visibility = ValueFilterDto("timeline"))),
            ),
        )
        assertEquals(
            """{"query":"dog","size":100,"visibility":"timeline"}""",
            json.encodeToString(SmartSearchRequest(query = "dog", size = 100, visibility = "timeline")),
        )
    }

    @Test fun readsNextCursor() {
        val page = json.decodeFromString<SearchResponseDto>(
            """{"assets":{"count":1,"items":[{"id":"a1","type":"IMAGE"}],"nextCursor":"c2","nextPage":null}}""",
        )
        assertEquals("c2", page.assets.nextCursor)
        assertEquals(null, page.assets.nextPage)
        assertEquals(listOf("a1"), page.assets.items.map { it.id })
    }
}
