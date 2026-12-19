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

import com.immichtv.data.prefs.SettingsRepository
import com.immichtv.data.remote.AssetDto
import com.immichtv.data.remote.ExifDto
import com.immichtv.data.remote.IdsFilterDto
import com.immichtv.data.remote.ImmichApi
import com.immichtv.data.remote.SearchAssetsDto
import com.immichtv.data.remote.SearchFilterDto
import com.immichtv.data.remote.SearchMetadataRequest
import com.immichtv.data.remote.SmartSearchRequest
import com.immichtv.data.remote.TimeBucketAssetsDto
import com.immichtv.data.remote.ValueFilterDto
import com.immichtv.domain.Album
import com.immichtv.domain.AlbumContent
import com.immichtv.domain.Asset
import com.immichtv.domain.AssetDetail
import com.immichtv.domain.BucketMeta
import com.immichtv.domain.Memory
import com.immichtv.domain.Person
import com.immichtv.domain.Place
import com.immichtv.ui.i18n.stringsFor
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Repository layer: returns domain models, never lets DTOs leak upward.
 */
@Singleton
class ImmichRepository @Inject constructor(
    private val api: ImmichApi,
    private val settings: SettingsRepository,
) {
    /** True if ping + token validation both succeed against the currently-staged settings. */
    suspend fun validateConnection(): Result<Unit> = runCatching {
        api.ping()
        val token = api.validateToken()
        check(token.authStatus) { "API key rejected by server" }
    }

    suspend fun getAlbums(): List<Album> {
        val collator = java.text.Collator.getInstance(settings.languageSnapshot.toLocale())
        return api.getAlbums()
            .map {
                Album(
                    id = it.id,
                    name = it.albumName,
                    assetCount = it.assetCount,
                    thumbnailUrl = it.albumThumbnailAssetId?.let(::thumbnailUrl).orEmpty(),
                )
            }
            .sortedWith { a, b -> collator.compare(a.name, b.name) } // locale-aware alphabetical
    }

    /** "On this day" memories for TODAY, newest first, titled by how long ago. */
    suspend fun getMemories(): List<Memory> {
        val thisYear = Year.now().value
        val strings = stringsFor(settings.languageSnapshot)
        // Ask for today's memories only (local calendar date). Immich 3.x validates `for` as a bare
        // YYYY-MM-DD and 400s on a full datetime; older servers accept it too. Recomputed on every
        // load, so the rail follows the current day.
        val today = LocalDate.now().toString()
        val dateFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(settings.languageSnapshot.toLocale())
        return api.getMemories(forDate = today)
            .filter { it.assets.isNotEmpty() }
            .map { dto ->
                val yearsAgo = (thisYear - dto.data.year).coerceAtLeast(0)
                val assets = dto.assets.map { it.toDomain() }
                // Cover's capture day; fall back to today's month/day in the memory's year.
                val day = runCatching { LocalDate.parse(assets.first().dateTime.take(10)) }
                    .getOrElse { LocalDate.now().withYear(dto.data.year.coerceAtLeast(1)) }
                Memory(
                    id = dto.id,
                    title = if (yearsAgo == 0) strings.memoryThisYear else strings.memoryYearsAgo(yearsAgo),
                    assets = assets,
                    subtitle = "${day.format(dateFormat)} · ${strings.items(assets.size)}",
                )
            }
    }

    /** Named people for the People rail (with face thumbnails). */
    suspend fun getPeople(): List<Person> =
        api.getPeople().people
            .filter { it.name.isNotBlank() }
            .map { Person(id = it.id, name = it.name, thumbnailUrl = personThumbnailUrl(it.id)) }

    /** Newest month's assets, for the Recent rail. */
    suspend fun getRecentAssets(): List<Asset> {
        val newest = api.getBuckets(albumId = null).firstOrNull() ?: return emptyList()
        return getBucketAssets(newest.timeBucket)
    }

    /** Most recent real videos for the Videos rail (excludes hidden Motion Photo clips). */
    suspend fun getVideos(limit: Int = 40): List<Asset> =
        searchMetadata(AssetQuery(type = "VIDEO"), limit).map { it.toDomain() }

    /** All of one person's normally-visible assets (excludes hidden Motion Photo clips). */
    suspend fun getPersonAssets(personId: String): List<Asset> =
        searchMetadata(AssetQuery(personId = personId), MAX_COLLECTION_ASSETS).map { it.toDomain() }

    /** Immich smart (CLIP) search: semantic "context" search + object/scene recognition. */
    suspend fun searchSmart(query: String, limit: Int = 100): List<Asset> {
        val request = if (usesStructuredSearch()) {
            SmartSearchRequest(query = query.trim(), size = limit, filter = AssetQuery().toFilter())
        } else {
            SmartSearchRequest(query = query.trim(), size = limit, visibility = TIMELINE)
        }
        return api.searchSmart(request).assets.items.map { it.toDomain() }
    }

    /**
     * Geographic places (cities) for the Places rail. Uses `search/suggestions?type=city`, which
     * returns EVERY city (the explore group is only a curated subset), then fetches one representative
     * thumbnail per city in parallel. Falls back to the explore group if suggestions is unavailable.
     */
    suspend fun getPlaces(): List<Place> {
        val collator = java.text.Collator.getInstance(settings.languageSnapshot.toLocale())
        val cities = runCatching { api.getSearchSuggestions(type = "city") }
            .getOrDefault(emptyList())
            .filter { it.isNotBlank() }
            .distinct()
        // Names only, sorted — thumbnails load lazily per tile ([getPlaceThumbnail]) so a library with
        // hundreds of cities doesn't stall the Home screen on one big burst of searches.
        if (cities.isEmpty()) return explorePlaces(collator)
        return cities.map { Place(city = it, thumbnailUrl = "") }
            .sortedWith { a, b -> collator.compare(a.city, b.city) }
    }

    /** A representative thumbnail for one city (its newest normally-visible asset), or "" if none. */
    suspend fun getPlaceThumbnail(city: String): String {
        val id = runCatching {
            searchMetadata(AssetQuery(city = city), limit = 1).firstOrNull()?.id
        }.getOrNull()
        return id?.let(::thumbnailUrl).orEmpty()
    }

    /** Fallback places from the explore `exifInfo.city` group (a curated subset). */
    private suspend fun explorePlaces(collator: java.text.Collator): List<Place> =
        api.getExplore()
            .firstOrNull { it.fieldName == "exifInfo.city" }
            ?.items
            ?.filter { it.value.isNotBlank() }
            ?.map { Place(city = it.value, thumbnailUrl = thumbnailUrl(it.data.id)) }
            ?.sortedWith { a, b -> collator.compare(a.city, b.city) }
            .orEmpty()

    /** All normally-visible assets taken in one city. */
    suspend fun getPlaceAssets(city: String): List<Asset> =
        searchMetadata(AssetQuery(city = city), MAX_COLLECTION_ASSETS).map { it.toDomain() }

    /**
     * What a metadata search looks for. Always limited to normally-visible ("timeline") assets, which
     * excludes hidden Motion Photo clips.
     */
    private data class AssetQuery(
        val type: String? = null,
        val personId: String? = null,
        val city: String? = null,
    ) {
        fun toFilter() = SearchFilterDto(
            type = type?.let(::ValueFilterDto),
            personIds = personId?.let { IdsFilterDto(all = listOf(it)) },
            city = city?.let(::ValueFilterDto),
            visibility = ValueFilterDto(TIMELINE),
        )

        fun toFlatRequest(size: Int, page: Int) = SearchMetadataRequest(
            size = size,
            type = type,
            personIds = personId?.let { listOf(it) },
            city = city,
            visibility = TIMELINE,
            page = page,
        )
    }

    /**
     * Up to [limit] newest assets matching [query], fetched page by page: by cursor on Immich ≥ 4,
     * by page number on older servers.
     */
    private suspend fun searchMetadata(query: AssetQuery, limit: Int): List<AssetDto> {
        val structured = usesStructuredSearch()
        return collectSearchPages(limit) { size, cursor, page ->
            val request = if (structured) {
                SearchMetadataRequest(size = size, filter = query.toFilter(), cursor = cursor)
            } else {
                query.toFlatRequest(size, page)
            }
            api.searchMetadata(request).assets
        }
    }

    /** Server URL → whether it takes the Immich ≥ 4 search shape. Only successful checks are cached. */
    @Volatile private var searchShape: Pair<String, Boolean>? = null

    /**
     * True when the server is Immich 4 or newer, so searches send a structured `filter` and page by
     * `cursor`. Older servers get the flat fields: Immich 4 still accepts those, but a 3.0/3.1 server
     * would silently ignore `filter` and return the whole library. If the version can't be read, the
     * flat shape is used without caching the answer.
     */
    private suspend fun usesStructuredSearch(): Boolean {
        val baseUrl = settings.snapshot.baseUrl
        searchShape?.let { (url, structured) -> if (url == baseUrl) return structured }
        val major = runCatching { api.getServerVersion().major }.getOrNull() ?: return false
        return (major >= 4).also { searchShape = baseUrl to it }
    }

    /** Full EXIF + people detail for the viewer's metadata panel. */
    suspend fun getAssetDetail(assetId: String): AssetDetail {
        val dto = api.getAssetDetail(assetId)
        val exif = dto.exifInfo
        return AssetDetail(
            fileName = dto.originalFileName,
            dateTaken = formatDate(exif?.dateTimeOriginal ?: dto.fileCreatedAt),
            camera = listOfNotNull(exif?.make, exif?.model).joinToString(" ").trim(),
            lens = exif?.lensModel?.trim().orEmpty(),
            exposure = formatExposure(exif),
            dimensions = formatDimensions(exif),
            location = listOfNotNull(exif?.city, exif?.state, exif?.country)
                .filter { it.isNotBlank() }.joinToString(", "),
            people = dto.people.map { it.name.trim() }.filter { it.isNotBlank() },
        )
    }

    private fun formatDate(iso: String): String = runCatching {
        OffsetDateTime.parse(iso).format(
            DateTimeFormatter.ofPattern("MMM d, yyyy · HH:mm", Locale.getDefault()),
        )
    }.getOrDefault("")

    private fun formatExposure(exif: ExifDto?): String {
        if (exif == null) return ""
        return listOfNotNull(
            exif.fNumber?.let { "ƒ/$it" },
            exif.exposureTime?.let { "$it s" },
            exif.iso?.let { "ISO $it" },
            exif.focalLength?.let { "${it}mm" },
        ).joinToString("  ·  ")
    }

    private fun formatDimensions(exif: ExifDto?): String {
        if (exif == null) return ""
        val wh = if (exif.exifImageWidth != null && exif.exifImageHeight != null) {
            "${exif.exifImageWidth} × ${exif.exifImageHeight}"
        } else {
            ""
        }
        val mb = exif.fileSizeInByte?.let { "%.1f MB".format(it / 1_048_576.0) } ?: ""
        return listOf(wh, mb).filter { it.isNotBlank() }.joinToString("  ·  ")
    }

    suspend fun getAlbumContent(albumId: String): AlbumContent {
        // Album detail carries the name; its assets live in the timeline bucket API (Immich 3.x).
        val meta = api.getAlbum(albumId)
        val buckets = api.getBuckets(albumId = albumId)
        val assets = buckets.flatMap { bucket ->
            api.getBucket(timeBucket = bucket.timeBucket, albumId = albumId).toAssets()
        }
        return AlbumContent(id = meta.id, name = meta.albumName, assets = assets)
    }

    /**
     * All month buckets for the whole library (newest first), with flat grid indices precomputed.
     * A few KB even for 200k assets — this defines the timeline's scroll extent up front.
     */
    suspend fun getTimelineBuckets(): List<BucketMeta> {
        var flatIndex = 0
        val locale = settings.languageSnapshot.toLocale()
        return api.getBuckets(albumId = null).map { dto ->
            val year = dto.timeBucket.take(4).toIntOrNull() ?: 0
            val monthIdx = dto.timeBucket.drop(5).take(2).toIntOrNull() ?: 1
            // Locale-aware month name (java.time gives lowercase in some locales — capitalize).
            val monthName = runCatching {
                java.time.Month.of(monthIdx)
                    .getDisplayName(java.time.format.TextStyle.FULL, locale)
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
            }.getOrDefault("")
            val meta = BucketMeta(
                timeBucket = dto.timeBucket,
                count = dto.count,
                flatIndex = flatIndex,
                year = year,
                label = "$monthName $year",
            )
            flatIndex += 1 + dto.count // 1 header row + one item per asset
            meta
        }
    }

    /** Lazily fetch one month's assets (columnar bucket → domain assets). */
    suspend fun getBucketAssets(timeBucket: String): List<Asset> =
        api.getBucket(timeBucket = timeBucket, albumId = null).toAssets()

    private fun TimeBucketAssetsDto.toAssets(): List<Asset> =
        id.mapIndexed { i, assetId ->
            val video = !isImage.getOrElse(i) { true }
            val motionClipId = livePhotoVideoId.getOrNull(i)
            Asset(
                id = assetId,
                isVideo = video,
                fileName = "",
                thumbnailUrl = thumbnailUrl(assetId),
                previewUrl = previewUrl(assetId),
                videoUrl = if (video) videoPlaybackUrl(assetId) else "",
                motionVideoUrl = if (!video && motionClipId != null) videoPlaybackUrl(motionClipId) else "",
                duration = if (video) formatDuration(duration.getOrNull(i)) else "",
            )
        }

    private fun AssetDto.toDomain(): Asset {
        val video = type.equals("VIDEO", ignoreCase = true)
        return Asset(
            id = id,
            isVideo = video,
            fileName = originalFileName,
            thumbnailUrl = thumbnailUrl(id),
            previewUrl = previewUrl(id),
            videoUrl = if (video) videoPlaybackUrl(id) else "",
            motionVideoUrl = if (!video && livePhotoVideoId != null) videoPlaybackUrl(livePhotoVideoId) else "",
            duration = if (video) formatDuration(duration) else "",
            dateTime = localDateTime.orEmpty(),
        )
    }

    private fun personThumbnailUrl(personId: String): String =
        assetUrl("api/people/$personId/thumbnail") { this }

    /** `{base}/api/assets/{id}/thumbnail?size=thumbnail` — small WebP grid cell. */
    private fun thumbnailUrl(assetId: String): String =
        assetUrl("api/assets/$assetId/thumbnail") { addQueryParameter("size", "thumbnail") }

    /** `{base}/api/assets/{id}/thumbnail?size=preview` — ~1440p JPEG for the full-screen viewer. */
    private fun previewUrl(assetId: String): String =
        assetUrl("api/assets/$assetId/thumbnail") { addQueryParameter("size", "preview") }

    /** `{base}/api/assets/{id}/video/playback` — ExoPlayer media source (server picks direct/transcode). */
    private fun videoPlaybackUrl(assetId: String): String =
        assetUrl("api/assets/$assetId/video/playback") { this }

    private inline fun assetUrl(
        path: String,
        query: okhttp3.HttpUrl.Builder.() -> okhttp3.HttpUrl.Builder,
    ): String {
        val base = settings.snapshot.baseUrl.toHttpUrlOrNull() ?: return ""
        return base.newBuilder().addPathSegments(path).query().build().toString()
    }
}

/** Most assets a Person or Place screen loads (the search API returns at most 1,000 per page). */
internal const val MAX_COLLECTION_ASSETS = 10_000
internal const val SEARCH_PAGE_SIZE = 1_000
private const val TIMELINE = "timeline"

/**
 * Fetch search pages until [limit] items are collected or the server reports no more. [fetch] gets
 * the page size (constant across pages, so page-number paging stays aligned), the previous page's
 * `nextCursor` (null for the first page) and a 1-based page number; a server answers to one or the
 * other.
 */
internal suspend fun collectSearchPages(
    limit: Int,
    fetch: suspend (size: Int, cursor: String?, page: Int) -> SearchAssetsDto,
): List<AssetDto> {
    if (limit <= 0) return emptyList()
    val size = minOf(limit, SEARCH_PAGE_SIZE)
    val items = ArrayList<AssetDto>()
    var cursor: String? = null
    var page = 1
    while (items.size < limit) {
        val result = fetch(size, cursor, page)
        items += result.items
        cursor = result.nextCursor
        val hasMore = cursor != null || result.nextPage != null
        if (!hasMore || result.items.isEmpty()) break
        page++
    }
    return if (items.size > limit) items.subList(0, limit).toList() else items
}

/**
 * Normalize Immich's inconsistent `duration` — a "H:MM:SS.mmm" string in some payloads, a number
 * of MILLISECONDS in others (verified against a live v3 server), or null — into a compact badge
 * label: "2:34" or "1:02:34". Empty when unknown/zero.
 */
internal fun formatDuration(raw: kotlinx.serialization.json.JsonPrimitive?): String {
    raw ?: return ""
    val totalSeconds: Long = if (raw.isString) {
        val parts = raw.content.substringBefore('.').split(':')
        if (parts.size != 3) return ""
        val (h, m, s) = parts.map { it.toLongOrNull() ?: return "" }
        h * 3600 + m * 60 + s
    } else {
        val ms = raw.content.toDoubleOrNull() ?: return ""
        (ms / 1000).toLong()
    }
    if (totalSeconds <= 0) return ""
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
