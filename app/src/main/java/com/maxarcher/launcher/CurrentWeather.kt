package com.maxarcher.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.util.Log
import androidx.core.content.getSystemService
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import org.json.JSONObject

internal data class CurrentWeather(
    val conditionCode: String,
    val conditionText: String,
    val temperatureText: String,
    val attributions: List<String>,
    val iconSvg: String? = null,
)

internal class CurrentWeatherRequest(
    context: Context,
    private val apiHost: String = BuildConfig.QWEATHER_API_HOST,
    private val apiKey: String = BuildConfig.QWEATHER_API_KEY,
) {
    private val locationManager = context.applicationContext.getSystemService<LocationManager>()

    @SuppressLint("MissingPermission")
    fun hasCurrentLocation(): Boolean =
        locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) != null ||
            locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER) != null

    fun isLocationEnabled(): Boolean =
        locationManager?.isLocationEnabled == true

    @SuppressLint("MissingPermission")
    fun requestCurrent(): CurrentWeather? {
        val location = locationManager?.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            ?: locationManager?.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: return null
        return request(location)
    }

    private fun request(location: Location): CurrentWeather? {
        if (apiHost.isBlank() || apiKey.isBlank()) return null
        val latitude = String.format(Locale.US, "%.2f", location.latitude)
        val longitude = String.format(Locale.US, "%.2f", location.longitude)
        val url = "https://$apiHost/weather/v1/current/$latitude/$longitude"
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MILLIS
            readTimeout = TIMEOUT_MILLIS
            setRequestProperty("X-QW-Api-Key", apiKey)
            setRequestProperty("Accept-Encoding", "gzip")
        }
        Log.i(
            LOG_TAG,
            "request method=GET url=$url header=X-QW-Api-Key present " +
                "header=Accept-Encoding:gzip",
        )
        return try {
            val status = connection.responseCode
            val stream = if (status in HTTP_SUCCESS_RANGE) {
                connection.inputStream
            } else {
                connection.errorStream
            }
            val body = stream?.buffered()?.use { input ->
                val encoding = connection.contentEncoding
                val source = if (encoding.equals("gzip", ignoreCase = true)) {
                    java.util.zip.GZIPInputStream(input)
                } else {
                    input
                }
                source.bufferedReader().readText()
            }.orEmpty()
            Log.i(LOG_TAG, "response status=$status")
            body.chunked(LOG_CHUNK_LENGTH).forEachIndexed { index, chunk ->
                Log.i(LOG_TAG, "response body $index=$chunk")
            }
            val weather = if (status in HTTP_SUCCESS_RANGE) parseCurrentWeather(body) else null
            val iconUrl = weather?.conditionCode?.let(::qweatherIconUrl)
            if (weather == null || iconUrl == null) {
                null
            } else {
                val iconSvg = loadWeatherIcon(iconUrl)
                weather.copy(iconSvg = iconSvg).takeIf { iconSvg != null }
            }
        } catch (error: Exception) {
            Log.i(LOG_TAG, "request failed message=${error.message}")
            null
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val LOG_TAG = "CurrentWeather"
        const val LOG_CHUNK_LENGTH = 3_000
        const val TIMEOUT_MILLIS = WEATHER_REQUEST_TIMEOUT_MILLIS
        val HTTP_SUCCESS_RANGE = WEATHER_HTTP_SUCCESS_RANGE
    }
}

private const val WEATHER_REQUEST_TIMEOUT_MILLIS = 10_000
private val WEATHER_HTTP_SUCCESS_RANGE = 200..299

internal fun qweatherIconUrl(conditionCode: String): String? {
    if (!conditionCode.matches(Regex("\\d{3}"))) return null
    return "https://cdn.jsdelivr.net/npm/qweather-icons@1.3.2/icons/$conditionCode.svg"
}

private fun loadWeatherIcon(url: String): String? = try {
    val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = WEATHER_REQUEST_TIMEOUT_MILLIS
        readTimeout = WEATHER_REQUEST_TIMEOUT_MILLIS
        setRequestProperty("Accept-Encoding", "gzip")
    }
    try {
        if (connection.responseCode !in WEATHER_HTTP_SUCCESS_RANGE) {
            null
        } else {
            val body = connection.inputStream.buffered().use { input ->
                val source = if (
                    connection.contentEncoding.equals("gzip", ignoreCase = true)
                ) {
                    java.util.zip.GZIPInputStream(input)
                } else {
                    input
                }
                source.bufferedReader().readText()
            }
            body.takeIf { it.contains("<path") }
        }
    } finally {
        connection.disconnect()
    }
} catch (_: Exception) {
    null
}

internal fun parseCurrentWeather(body: String): CurrentWeather? = try {
    val json = JSONObject(body)
    val condition = json.getJSONObject("condition")
    val temperature = json.getJSONObject("temperature")
    if (temperature.getString("unit") != "°C") {
        null
    } else {
        val metadata = json.optJSONObject("metadata")
        val attributionJson = metadata?.optJSONArray("attributions")
        val attributions = buildList {
            if (attributionJson != null) {
                for (index in 0 until attributionJson.length()) {
                    val attribution = attributionJson.optString(index)
                    if (attribution.isNotBlank()) add(attribution)
                }
            }
        }
        CurrentWeather(
            conditionCode = condition.getString("code"),
            conditionText = condition.optString("text"),
            temperatureText = temperature.getDouble("value").toInt().toString() +
                temperature.getString("unit"),
            attributions = attributions,
        )
    }
} catch (_: Exception) {
    null
}

internal data class CachedCurrentWeather(
    val weather: CurrentWeather,
    val refreshedAtMillis: Long,
)

internal class CurrentWeatherCache(context: Context) {
    private val file = context.applicationContext.filesDir.resolve("current-weather.json")

    fun read(): CachedCurrentWeather? = try {
        if (!file.isFile) {
            null
        } else {
            val json = JSONObject(file.readText())
            CachedCurrentWeather(
                weather = CurrentWeather(
                    conditionCode = json.getString("conditionCode"),
                    conditionText = json.optString("conditionText"),
                    temperatureText = json.getString("temperatureText"),
                    attributions = json.optJSONArray("attributions")?.let { values ->
                        List(values.length(), values::optString).filter(String::isNotBlank)
                    }.orEmpty(),
                    iconSvg = json.optString("iconSvg").takeIf(String::isNotBlank),
                ),
                refreshedAtMillis = json.getLong("refreshedAtMillis"),
            )
        }
    } catch (_: Exception) {
        null
    }

    fun write(cache: CachedCurrentWeather) {
        val attributions = org.json.JSONArray()
        cache.weather.attributions.forEach(attributions::put)
        file.writeText(
            JSONObject()
                .put("conditionCode", cache.weather.conditionCode)
                .put("conditionText", cache.weather.conditionText)
                .put("temperatureText", cache.weather.temperatureText)
                .put("iconSvg", cache.weather.iconSvg.orEmpty())
                .put("attributions", attributions)
                .put("refreshedAtMillis", cache.refreshedAtMillis)
                .toString(),
        )
    }
}
