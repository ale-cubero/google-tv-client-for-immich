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

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Decodes responses captured from a real Immich server with the app's DTOs. Skipped unless run with
 * `-Pimmich.responses.dir=<folder>` (see scripts/capture_immich_responses.py), so CI stays offline.
 * Value checks live in [ImmichV4ParsingTest]; this one proves real payloads still parse.
 */
class ImmichLiveResponsesTest {

    private val dir = System.getProperty("immich.responses.dir")?.let(::File)

    private val decoders: Map<String, KSerializer<*>> = mapOf(
        "server-ping.json" to PingDto.serializer(),
        "auth-validate-token.json" to ValidateTokenDto.serializer(),
        "albums.json" to ListSerializer(AlbumDto.serializer()),
        "album-detail.json" to AlbumDetailDto.serializer(),
        "timeline-buckets.json" to ListSerializer(TimeBucketDto.serializer()),
        "timeline-bucket.json" to TimeBucketAssetsDto.serializer(),
        "asset-detail-image.json" to AssetDetailDto.serializer(),
        "asset-detail-video.json" to AssetDetailDto.serializer(),
        "memories.json" to ListSerializer(MemoryDto.serializer()),
        "people.json" to PeopleResponseDto.serializer(),
        "search-metadata.json" to SearchResponseDto.serializer(),
        "search-smart.json" to SearchResponseDto.serializer(),
        "search-explore.json" to ListSerializer(ExploreGroupDto.serializer()),
        "search-suggestions-city.json" to ListSerializer(String.serializer()),
    )

    @Test fun `captured server responses decode`() {
        assumeTrue("set -Pimmich.responses.dir to run", dir != null)
        val found = decoders.filterKeys { File(dir, it).exists() }
        assertTrue("no captured responses in $dir", found.isNotEmpty())
        val failures = found.mapNotNull { (name, serializer) ->
            runCatching { ImmichJson.decodeFromString(serializer, File(dir, name).readText()) }
                .exceptionOrNull()?.let { "$name: ${it.message}" }
        }
        println("Decoded ${found.size - failures.size}/${found.size} captured responses from $dir")
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun `timeline bucket columns stay aligned`() {
        assumeTrue(dir != null && File(dir, "timeline-bucket.json").exists())
        val b = ImmichJson.decodeFromString(TimeBucketAssetsDto.serializer(), File(dir, "timeline-bucket.json").readText())
        assertTrue(b.id.isNotEmpty())
        assertTrue(listOf(b.isImage.size, b.livePhotoVideoId.size, b.duration.size).all { it == b.id.size })
    }
}
