package com.krys006.medicationalarm.data

import com.krys006.medicationalarm.BuildConfig
import com.krys006.medicationalarm.domain.Versions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL

sealed interface UpdateState {
    data object Unknown : UpdateState
    data object Checking : UpdateState
    data object Latest : UpdateState
    data class Ready(val version: String, val url: String) : UpdateState
    data class Failed(val reason: String) : UpdateState
}

object Updates {
    private const val LATEST = "https://api.github.com/repos/krys006/medication-alarm/releases/latest"
    const val PAGE = "https://github.com/krys006/medication-alarm/releases/latest"

    suspend fun check(): UpdateState = withContext(Dispatchers.IO) {
        try {
            val c = URL(LATEST).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            try {
                when (c.responseCode) {
                    200 -> parse(c.inputStream.bufferedReader().readText(), BuildConfig.VERSION_NAME)
                    404 -> UpdateState.Failed("The download page isn't public yet.")
                    else -> UpdateState.Failed("GitHub didn't answer. Try again later.")
                }
            } finally {
                c.disconnect()
            }
        } catch (_: Exception) {
            UpdateState.Failed("Couldn't check. Are you online?")
        }
    }

    internal fun parse(body: String, current: String): UpdateState {
        val release = Json.parseToJsonElement(body).jsonObject
        val tag = release.getValue("tag_name").jsonPrimitive.content
        if (!Versions.isNewer(tag, current)) return UpdateState.Latest
        val apk = release["assets"]?.jsonArray?.map { it.jsonObject }
            ?.firstOrNull { it.getValue("name").jsonPrimitive.content.endsWith(".apk") }
            ?.getValue("browser_download_url")?.jsonPrimitive?.content
        return UpdateState.Ready(tag.removePrefix("v"), apk ?: PAGE)
    }
}
