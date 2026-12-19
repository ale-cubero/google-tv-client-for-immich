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

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

/**
 * Hand-written DTOs for the ~handful of Immich endpoints we use (deliberately NOT codegen'd
 * from the OpenAPI spec). Only fields we consume are declared; unknown JSON keys are ignored
 * by the Json config in NetworkModule.
 */

@Serializable
data class PingDto(
    val res: String = "",
)

@Serializable
data class ValidateTokenDto(
    val authStatus: Boolean = false,
)

@Serializable
data class AlbumDto(
    val id: String,
    val albumName: String = "",
    val assetCount: Int = 0,
    val albumThumbnailAssetId: String? = null,
)

@Serializable
data class MemoryDto(
    val id: String,
    val type: String = "",
    val memoryAt: String = "",
    val data: MemoryDataDto = MemoryDataDto(),
    val assets: List<AssetDto> = emptyList(),
)

@Serializable
data class MemoryDataDto(val year: Int = 0)

@Serializable
data class PeopleResponseDto(
    val people: List<PersonDto> = emptyList(),
    val total: Int = 0,
)

@Serializable
data class PersonDto(
    val id: String,
    val name: String = "",
    val thumbnailPath: String = "",
)

/**
 * `POST /api/search/metadata` body. Two request shapes, never mixed (Immich ≥ 4 rejects a request
 * that combines them):
 *  - Immich ≥ 4: [filter] + [cursor] (`nextCursor` from the previous page). This is the only shape
 *    that pages by cursor.
 *  - Older servers: the flat fields ([type], [personIds], [city], [visibility]) + [page]. Deprecated
 *    since Immich 3.2; a 3.0/3.1 server would silently drop an unknown [filter] and return the
 *    whole library, which is why the repository picks the shape from the server's version.
 * Every field is null by default and nulls are omitted (`explicitNulls = false`); [size] has no
 * default so it is always sent.
 */
@Serializable
data class SearchMetadataRequest(
    val size: Int,
    val filter: SearchFilterDto? = null,
    val cursor: String? = null,
    val type: String? = null,
    val personIds: List<String>? = null,
    val city: String? = null, // filter by geographic place (Immich "Places")
    // "timeline" = only normally-visible assets; excludes hidden Motion Photo video clips
    // (Samsung/Apple/Google live photos), which have no thumbnails of their own.
    val visibility: String? = null,
    val page: Int? = null,
)

/**
 * Immich ≥ 4 structured search filter (`SearchFilter` in the API). Only the conditions the app uses
 * are declared; the server rejects unknown keys here, so names must match the API exactly.
 */
@Serializable
data class SearchFilterDto(
    val type: ValueFilterDto? = null,
    val personIds: IdsFilterDto? = null,
    val city: ValueFilterDto? = null,
    val visibility: ValueFilterDto? = null,
)

/** `{"eq": value}` — an exact-match condition on an enum or string field. */
@Serializable
data class ValueFilterDto(val eq: String)

/** `{"all": [ids]}` — assets linked to every listed id (same meaning as the old flat `personIds`). */
@Serializable
data class IdsFilterDto(val all: List<String>)

/** `GET /api/server/version` — used to pick the search request shape. */
@Serializable
data class ServerVersionDto(
    val major: Int = 0,
    val minor: Int = 0,
    val patch: Int = 0,
)

/**
 * `GET /api/search/explore` — grouped "explore" data. We use the `exifInfo.city` group for the
 * Places rail: each item is a city name plus a representative asset (for its thumbnail).
 */
@Serializable
data class ExploreGroupDto(
    val fieldName: String = "",
    val items: List<ExploreItemDto> = emptyList(),
)

@Serializable
data class ExploreItemDto(
    val value: String = "",
    val data: AssetDto,
)

/**
 * Immich smart (CLIP) search — semantic "context" search + object/scene recognition. Same response
 * shape as metadata search, and the same two request shapes (see [SearchMetadataRequest]): [filter]
 * on Immich ≥ 4, flat [visibility] on older servers. `visibility = timeline` excludes hidden Motion
 * Photo video clips.
 */
@Serializable
data class SmartSearchRequest(
    val query: String,
    val size: Int,
    val filter: SearchFilterDto? = null,
    val visibility: String? = null,
)

@Serializable
data class SearchResponseDto(val assets: SearchAssetsDto = SearchAssetsDto())

/**
 * One page of search results. Immich ≥ 4 (structured requests) sets [nextCursor] while more
 * results remain; older servers (flat requests) set [nextPage] instead. Both are null on the last page.
 */
@Serializable
data class SearchAssetsDto(
    val items: List<AssetDto> = emptyList(),
    val nextCursor: String? = null,
    val nextPage: String? = null,
)

@Serializable
data class AssetDetailDto(
    val id: String,
    val type: String = "IMAGE",
    val originalFileName: String = "",
    val fileCreatedAt: String = "",
    // NOTE: `duration` is intentionally omitted — Immich returns it as null for photos but as a
    // number for videos, so a typed field mismatches and fails parsing (it's ignored via
    // ignoreUnknownKeys). It's unused by the metadata panel anyway.
    val exifInfo: ExifDto? = null,
    val people: List<PersonRefDto> = emptyList(),
)

@Serializable
data class ExifDto(
    val make: String? = null,
    val model: String? = null,
    val lensModel: String? = null,
    val fNumber: Double? = null,
    val focalLength: Double? = null,
    val iso: Int? = null,
    val exposureTime: String? = null,
    val exifImageWidth: Int? = null,
    val exifImageHeight: Int? = null,
    val fileSizeInByte: Long? = null,
    val city: String? = null,
    val state: String? = null,
    val country: String? = null,
    val dateTimeOriginal: String? = null,
)

@Serializable
data class PersonRefDto(val id: String, val name: String = "")

@Serializable
data class AlbumDetailDto(
    val id: String,
    val albumName: String = "",
    val assets: List<AssetDto> = emptyList(),
)

@Serializable
data class AssetDto(
    val id: String,
    val type: String = "IMAGE", // "IMAGE" | "VIDEO"
    @SerialName("originalFileName") val originalFileName: String = "",
    val livePhotoVideoId: String? = null, // set on motion-photo stills → the hidden motion clip
    // Local capture time ("YYYY-MM-DDT…"); used to jump from the viewer to this asset's day in the
    // timeline. Absent on timeline-bucket assets (columnar payload), so the jump button is hidden there.
    val localDateTime: String? = null,
    // Immich formats duration inconsistently ("H:MM:SS.mmm" string, number of seconds, or null) —
    // take the raw primitive and normalize in the repository. (A typed String? failed parsing before.)
    val duration: JsonPrimitive? = null,
)

/** One entry from `GET /api/timeline/buckets` — a month and its asset count. */
@Serializable
data class TimeBucketDto(
    val timeBucket: String,
    val count: Int = 0,
)

/**
 * `GET /api/timeline/bucket` in Immich 3.x returns a COLUMNAR payload: each field is an array,
 * indexed in parallel (id[i] ↔ isImage[i] ↔ …). Only the columns we use are declared; the rest
 * (visibility, city, country, …) are ignored. This SoA layout is what keeps the timeline light.
 */
@Serializable
data class TimeBucketAssetsDto(
    val id: List<String> = emptyList(),
    val isImage: List<Boolean> = emptyList(),
    val livePhotoVideoId: List<String?> = emptyList(),
    val duration: List<JsonPrimitive?> = emptyList(), // per-asset video duration (see AssetDto.duration)
)
