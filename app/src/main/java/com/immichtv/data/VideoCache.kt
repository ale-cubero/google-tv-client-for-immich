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

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import dagger.hilt.android.qualifiers.ApplicationContext
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/** Disk budget for cached video bytes; least recently played videos are evicted first. */
private const val VIDEO_CACHE_BYTES = 512L * 1024 * 1024

/**
 * On-disk cache for video and motion-clip bytes, so a looping video (REPEAT_MODE_ONE starts a new
 * load from byte 0 on every loop) and a re-opened video are read from disk instead of downloaded
 * again. Requests still go through the shared [OkHttpClient] (read-only rule, host rewrite and
 * `x-api-key`), and cache keys are the full playback URL, which includes the server's host.
 *
 * Only one [SimpleCache] may own a directory per process, hence the singleton. It is created
 * lazily on first use: its constructor reads the index from disk, and the first use is on
 * ExoPlayer's playback thread (or on IO from [clear]), never on the main thread.
 */
@OptIn(UnstableApi::class)
@Singleton
class VideoCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
) {
    private val cache: SimpleCache by lazy {
        SimpleCache(
            context.cacheDir.resolve("video_cache"),
            LeastRecentlyUsedCacheEvictor(VIDEO_CACHE_BYTES),
            StandaloneDatabaseProvider(context),
        )
    }

    /** Data source factory for ExoPlayer: serve cached ranges from disk, fetch the rest over HTTP. */
    fun dataSourceFactory(): DataSource.Factory {
        val upstream = OkHttpDataSource.Factory(okHttpClient)
        return DataSource.Factory {
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstream)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .createDataSource()
        }
    }

    /** Drop every cached video (logout). Blocking: call off the main thread. */
    fun clear() {
        for (key in cache.keys.toList()) {
            runCatching { cache.removeResource(key) }
        }
    }
}
