/*
 * SPDX-FileCopyrightText: The LineageOS Project
 * SPDX-FileCopyrightText: crDroid Android Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.updater.data.source.network

import android.content.Context
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import org.lineageos.updater.R
import org.lineageos.updater.data.UpdateChannel
import org.lineageos.updater.data.UserPreferencesRepository
import org.lineageos.updater.deviceinfo.DeviceInfoUtils
import java.io.IOException
import java.util.concurrent.TimeUnit

class UpdatesNetworkDataSource(
    private val context: Context,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    private val serverUrl: String
        get() {
            val base = context.getString(R.string.updater_server_url)
            require(base.startsWith("https://")) {
                "Update server URL must use HTTPS: $base"
            }
            val resolved = base.replace("{device}", DeviceInfoUtils.device)
            return if (userPreferencesRepository.getUpdateChannelBlocking() == UpdateChannel.TESTING &&
                resolved.endsWith(".json") &&
                // A device whose build already points at a testing feed (a30s_testing.json
                // is overlaid per product, not per preference) must not be sent asking for
                // a30s_testing_testing.json: the channel toggle would turn a working feed
                // into a 404 on exactly the builds where the user is most likely to touch it.
                !resolved.endsWith("_testing.json")
            ) {
                resolved.removeSuffix(".json") + "_testing.json"
            } else {
                resolved
            }
        }

    private val client = OkHttpClient.Builder()
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    fun fetchUpdates(): List<NetworkUpdate> {
        val request = Request.Builder()
            .url(serverUrl)
            .build()

        val responseBody = client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unexpected HTTP status: ${response.code}")
            }

            response.body?.string() ?: throw IOException("Empty response body")
        }

        return json.decodeFromString<NetworkUpdateResponse>(responseBody).response
    }
}
