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

import com.immichtv.data.formatDuration
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Decodes sample Immich v4 responses (src/test/resources/immich-v4, shaped after the v4.0.0
 * OpenAPI spec) with the app's real [ImmichJson] config, one test per endpoint the app calls.
 *
 * When a server upgrade changes a response shape: update the fixture to the new shape first, then
 * let these tests say which DTO no longer parses or now maps to the wrong value.
 */
class ImmichV4ParsingTest {

    private inline fun <reified T> fixture(name: String): T {
        val text = javaClass.classLoader!!.getResourceAsStream("immich-v4/$name")
            ?.bufferedReader()?.use { it.readText() }
            ?: error("missing fixture immich-v4/$name")
        return ImmichJson.decodeFromString(text)
    }

    @Test fun `server ping`() {
        assertEquals("pong", fixture<PingDto>("server-ping.json").res)
    }

    @Test fun `auth validateToken`() {
        assertTrue(fixture<ValidateTokenDto>("auth-validate-token.json").authStatus)
    }

    @Test fun `albums list - null description and null thumbnail are tolerated`() {
        val albums = fixture<List<AlbumDto>>("albums.json")
        assertEquals(2, albums.size)
        assertEquals("Summer 2025", albums[0].albumName)
        assertEquals(128, albums[0].assetCount)
        assertEquals("1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d", albums[0].albumThumbnailAssetId)
        assertNull(albums[1].albumThumbnailAssetId)
        assertEquals(0, albums[1].assetCount)
    }

    @Test fun `album detail has no assets array in v4`() {
        val album = fixture<AlbumDetailDto>("album-detail.json")
        assertEquals("Summer 2025", album.albumName)
        // Album contents come from the timeline bucket API; the detail payload carries none.
        assertTrue(album.assets.isEmpty())
    }

    @Test fun `timeline buckets`() {
        val buckets = fixture<List<TimeBucketDto>>("timeline-buckets.json")
        assertEquals(listOf("2025-08-01", "2025-07-01"), buckets.map { it.timeBucket })
        assertEquals(42, buckets[0].count)
    }

    @Test fun `timeline bucket - columnar arrays stay aligned`() {
        val b = fixture<TimeBucketAssetsDto>("timeline-bucket.json")
        assertEquals(3, b.id.size)
        assertEquals(b.id.size, b.isImage.size)
        assertEquals(b.id.size, b.livePhotoVideoId.size)
        assertEquals(b.id.size, b.duration.size)
        assertEquals(listOf(true, false, true), b.isImage)
        assertNull(b.livePhotoVideoId[0])
        assertEquals("4d5e6f7a-8b9c-4d0e-9f2a-3b4c5d6e7f8a", b.livePhotoVideoId[2])
        // v4 durations are integer milliseconds (null for stills).
        assertEquals("", formatDuration(b.duration[0]))
        assertEquals("2:34", formatDuration(b.duration[1]))
    }

    @Test fun `asset detail - image with exif and a person with null name`() {
        val a = fixture<AssetDetailDto>("asset-detail-image.json")
        assertEquals("IMAGE", a.type)
        assertEquals("PXL_20250712_162005123.jpg", a.originalFileName)
        assertEquals("2025-07-12T14:20:05.123Z", a.fileCreatedAt)
        val exif = a.exifInfo!!
        assertEquals("Google", exif.make)
        assertEquals("Pixel 9", exif.model)
        assertNull(exif.lensModel)
        assertEquals(1.68, exif.fNumber!!, 0.0001)
        assertEquals(6.9, exif.focalLength!!, 0.0001)
        assertEquals(49, exif.iso)
        assertEquals("1/1000", exif.exposureTime)
        assertEquals(4080, exif.exifImageWidth)
        assertEquals(3072, exif.exifImageHeight)
        assertEquals(3_254_112L, exif.fileSizeInByte)
        assertEquals("Madrid", exif.city)
        assertEquals("Spain", exif.country)
        assertEquals(listOf("Ana", ""), a.people.map { it.name }) // v4: name may be null → ""
    }

    @Test fun `asset detail - video with all-null exif`() {
        val a = fixture<AssetDetailDto>("asset-detail-video.json")
        assertEquals("VIDEO", a.type)
        val exif = a.exifInfo!!
        assertNull(exif.make)
        assertNull(exif.fNumber)
        assertNull(exif.iso)
        assertNull(exif.fileSizeInByte)
        assertTrue(a.people.isEmpty())
    }

    @Test fun `memories - on_this_day and birthday`() {
        val memories = fixture<List<MemoryDto>>("memories.json")
        assertEquals(listOf("on_this_day", "birthday"), memories.map { it.type })
        assertEquals(2025, memories[0].data.year)
        assertEquals(2020, memories[1].data.year)
        assertEquals(2, memories[0].assets.size)
        val video = memories[0].assets[1]
        assertEquals("VIDEO", video.type)
        assertEquals("2:34", formatDuration(video.duration))
        assertEquals("4d5e6f7a-8b9c-4d0e-9f2a-3b4c5d6e7f8a", memories[1].assets[0].livePhotoVideoId)
    }

    @Test fun `people - null name and null thumbnailPath fall back to empty`() {
        val res = fixture<PeopleResponseDto>("people.json")
        assertEquals(3, res.total)
        assertEquals(listOf("Ana", "", ""), res.people.map { it.name })
        assertEquals(listOf("/thumbs/p1.jpeg", "", ""), res.people.map { it.thumbnailPath })
    }

    @Test fun `search metadata - items parse alongside nextCursor`() {
        val items = fixture<SearchResponseDto>("search-metadata.json").assets.items
        assertEquals(3, items.size)
        val (img, vid, live) = items
        assertEquals("IMAGE", img.type)
        assertEquals("", formatDuration(img.duration))
        assertEquals("2025-07-12T16:20:05.123Z", img.localDateTime)
        assertEquals("VIDEO", vid.type)
        assertEquals("2:34", formatDuration(vid.duration))
        assertEquals("4d5e6f7a-8b9c-4d0e-9f2a-3b4c5d6e7f8a", live.livePhotoVideoId)
    }

    @Test fun `search smart - empty result`() {
        assertTrue(fixture<SearchResponseDto>("search-smart.json").assets.items.isEmpty())
    }

    @Test fun `search explore - city group`() {
        val groups = fixture<List<ExploreGroupDto>>("search-explore.json")
        val cities = groups.single { it.fieldName == "exifInfo.city" }
        assertEquals(listOf("Madrid", "Lisbon"), cities.items.map { it.value })
        assertEquals("1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d", cities.items[0].data.id)
    }

    @Test fun `search suggestions - cities`() {
        assertEquals(listOf("Lisbon", "Madrid", "Paris"), fixture<List<String>>("search-suggestions-city.json"))
    }
}
