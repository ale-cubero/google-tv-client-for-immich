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

import com.immichtv.data.prefs.SettingsRepository
import kotlinx.serialization.Serializable
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.Route
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Immich's public demo server (https://demo.immich.app), which anyone can use to try the app — and
 * which Google Play reviewers use to sign in. The demo's database is restored from a snapshot every
 * few hours, so no API key survives there; demo mode signs in with the public demo login instead.
 */
object DemoServer {
    const val BASE_URL = "https://demo.immich.app"
    private const val HOST = "demo.immich.app"

    // Public credentials, printed on the demo's own login page. Not a secret.
    const val EMAIL = "demo@immich.app"
    const val PASSWORD = "demo"

    const val LOGIN_PATH = "/api/auth/login"

    /** Immich's header for a session (login) token, as opposed to `x-api-key`. */
    const val TOKEN_HEADER = "x-immich-user-token"

    /** True only for exactly `https://demo.immich.app` (no other port or sub-path). */
    fun isDemoBase(baseUrl: String): Boolean {
        val url = baseUrl.toHttpUrlOrNull() ?: return false
        return url.scheme == "https" && url.host.equals(HOST, ignoreCase = true) &&
            url.port == 443 && url.encodedPath == "/"
    }
}

@Serializable
internal data class DemoLoginRequest(val email: String, val password: String)

@Serializable
internal data class DemoLoginResponse(val accessToken: String = "")

/**
 * Holds the demo session token and renews it. Installed as the shared client's [Authenticator]:
 * when a request in demo mode gets a 401 (no token yet, or the demo was reset and the session is
 * gone), it logs in again once — serialized, so a burst of parallel 401s causes one login — and
 * retries the request. [AuthInterceptor] attaches the current token to every demo request.
 *
 * The token is kept in memory only: after an app restart the first request logs in again.
 */
@Singleton
class DemoSession @Inject constructor(
    private val settings: SettingsRepository,
    private val client: dagger.Lazy<OkHttpClient>, // Lazy: the client itself depends on this
) : Authenticator {

    @Volatile
    var token: String = ""
        private set

    @Volatile
    private var tokenAtMs: Long = 0L

    private val lock = Any()

    override fun authenticate(route: Route?, response: Response): Request? {
        val s = settings.snapshot
        if (!s.demoMode || !DemoServer.isDemoBase(s.baseUrl)) return null
        val request = response.request
        // A failed login must not trigger another login; and retry any request only once.
        if (request.url.encodedPath == DemoServer.LOGIN_PATH) return null
        if (response.priorResponse != null) return null

        // The token the failed request carried (added by the network interceptor).
        val sent = response.networkResponse?.request?.header(DemoServer.TOKEN_HEADER)
            ?: request.header(DemoServer.TOKEN_HEADER)
        synchronized(lock) {
            if (shouldLogin(token, System.currentTimeMillis() - tokenAtMs, sent)) {
                token = login() ?: return null
                tokenAtMs = System.currentTimeMillis()
            }
        }
        return request
    }

    private fun login(): String? = runCatching {
        val body = ImmichJson.encodeToString(DemoLoginRequest.serializer(), DemoLoginRequest(DemoServer.EMAIL, DemoServer.PASSWORD))
            .toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url(DemoServer.BASE_URL + DemoServer.LOGIN_PATH).post(body).build()
        client.get().newCall(request).execute().use { r ->
            if (!r.isSuccessful) return@use null
            val text = r.body?.string() ?: return@use null
            ImmichJson.decodeFromString(DemoLoginResponse.serializer(), text).accessToken.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    internal companion object {
        /** A token newer than this is assumed valid when we can't tell which token a 401 carried. */
        const val FRESH_MS = 15_000L

        /**
         * Log in again unless another request already renewed the token since this one was sent.
         * [sent] is the token the failed request carried, or null if unknown.
         */
        fun shouldLogin(current: String, currentAgeMs: Long, sent: String?): Boolean = when {
            current.isBlank() -> true
            sent != null -> sent == current // stale token was ours → renew; otherwise just retry
            else -> currentAgeMs > FRESH_MS
        }
    }
}
