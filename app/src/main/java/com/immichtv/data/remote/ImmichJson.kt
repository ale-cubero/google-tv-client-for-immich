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

import kotlinx.serialization.json.Json

/**
 * The one Json config used to talk to Immich. Lives here (not inline in NetworkModule) so the DTO
 * parsing tests decode server fixtures with exactly the settings the app uses.
 *
 * - ignoreUnknownKeys: DTOs declare only the fields we consume.
 * - coerceInputValues: a `null` sent for a non-null field with a default falls back to the default
 *   (Immich v4 made many string fields nullable, e.g. person `name` and `thumbnailPath`).
 * - explicitNulls = false: omit null request fields (e.g. search filters) instead of sending null.
 */
val ImmichJson: Json = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    explicitNulls = false
}
