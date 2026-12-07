package com.maxarcher.launcher

import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.maxarcher.launcher.ui.home.components.HomeBasicInformation
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class WeatherPresentationUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun unconfiguredWeatherDoesNotShowCachedResult() {
        showWeather(
            weatherConfigured = false,
            weatherIconSvg = WEATHER_ICON,
            weatherTemperature = "22°C",
        )

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        composeRule.onNodeWithContentDescription(
            label = context.getString(R.string.weather_not_configured),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(
            text = context.getString(R.string.weather_temperature_unavailable),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(text = "22°C").assertDoesNotExist()
        assertDateAndTemperatureBaselines(
            temperature = context.getString(R.string.weather_temperature_unavailable),
        )
    }

    @Test
    fun incompleteWeatherResultShowsFailedState() {
        showWeather(
            weatherConfigured = true,
            weatherIconSvg = null,
            weatherTemperature = "22°C",
        )

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        composeRule.onNodeWithContentDescription(
            label = context.getString(R.string.weather_unavailable),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(
            text = context.getString(R.string.weather_temperature_unavailable),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(text = "22°C").assertDoesNotExist()
        assertDateAndTemperatureBaselines(
            temperature = context.getString(R.string.weather_temperature_unavailable),
        )
    }

    @Test
    fun completeWeatherResultShowsItsIconAndTemperature() {
        showWeather(
            weatherConfigured = true,
            weatherIconSvg = WEATHER_ICON,
            weatherTemperature = "22°C",
        )

        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        composeRule.onNodeWithContentDescription(
            label = context.getString(R.string.weather_icon_and_temperature),
        ).assertIsDisplayed()
        composeRule.onNodeWithText(text = "22°C").assertIsDisplayed()
        val pixels = composeRule.onNodeWithContentDescription(
            label = context.getString(R.string.weather_icon_and_temperature),
            useUnmergedTree = true,
        ).captureToImage().toPixelMap()
        val fill = pixels[pixels.width / 2, pixels.height / 2]
        assertEquals("Icon fill must be visible", 1f, fill.red, 0.02f)
        assertEquals("Icon fill must be visible", 1f, fill.green, 0.02f)
        assertEquals("Icon fill must be visible", 1f, fill.blue, 0.02f)
        val outside = pixels[pixels.width - 2, pixels.height - 2]
        assertEquals("Outside the path must retain the background", 0f, outside.red, 0.02f)
        assertEquals("Outside the path must retain the background", 0f, outside.green, 0.02f)
        assertEquals("Outside the path must retain the background", 0f, outside.blue, 0.02f)
        assertDateAndTemperatureBaselines(temperature = "22°C")
    }

    private fun assertDateAndTemperatureBaselines(temperature: String) {
        val date = composeRule.onNodeWithTag(testTag = "home_date", useUnmergedTree = true)
        val weather = composeRule.onNodeWithText(text = temperature, useUnmergedTree = true)
        assertEquals(
            "Date and temperature must share their placed text baseline",
            baselineInRoot(date),
            baselineInRoot(weather),
            1f,
        )
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val expectedHeight = context.resources.getDimension(R.dimen.home_date_height)
        assertEquals(expectedHeight, date.fetchSemanticsNode().boundsInRoot.height, 1f)
        val weatherRow = composeRule.onNodeWithTag(testTag = "home_weather")
            .fetchSemanticsNode().boundsInRoot
        assertEquals(expectedHeight, weatherRow.height, 1f)
        assertEquals(
            "Weather row must stay vertically centered with the date",
            date.fetchSemanticsNode().boundsInRoot.top,
            weatherRow.top,
            1f,
        )
    }

    private fun baselineInRoot(node: SemanticsNodeInteraction): Float {
        val semantics = node.fetchSemanticsNode()
        return composeRule.runOnIdle {
            assertTrue("Text must be placed", semantics.layoutInfo.isPlaced)
            val coordinates = semantics.layoutInfo.coordinates
            assertTrue("Text must be attached", coordinates.isAttached)

            val action = semantics.config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action
                ?: throw AssertionError("Text must expose a text layout result")
            val results = mutableListOf<TextLayoutResult>()
            assertTrue("Text layout result must be available", action(results))
            assertEquals("Expected one text layout result", 1, results.size)
            val result = results.single()
            assertTrue("Text baseline must be finite", result.firstBaseline.isFinite())
            assertEquals("Text layout size mismatch", result.size, coordinates.size)

            // Plain Text places its inner layout at the text drawing origin.
            // localToRoot includes the outer wrapContentHeight placement offset.
            coordinates.localToRoot(Offset(x = 0f, y = result.firstBaseline)).y
        }
    }

    private fun showWeather(
        weatherConfigured: Boolean,
        weatherIconSvg: String?,
        weatherTemperature: String?,
    ) {
        composeRule.setContent {
            Launcher4MaxTheme {
                HomeBasicInformation(
                    editMode = false,
                    accessibilityLockController = EmptyAccessibilityLockController,
                    onRequestEditMode = {},
                    modifier = Modifier.background(Color.Black),
                    showWeather = true,
                    weatherConfigured = weatherConfigured,
                    weatherIconSvg = weatherIconSvg,
                    weatherTemperature = weatherTemperature,
                    clock = { ZonedDateTime.parse("2026-12-02T12:00:00Z") },
                )
            }
        }
    }

    private companion object {
        const val WEATHER_ICON = """<svg viewBox="0 0 10 10"><path d="M2 2H8V8H2Z"/></svg>"""
    }
}
