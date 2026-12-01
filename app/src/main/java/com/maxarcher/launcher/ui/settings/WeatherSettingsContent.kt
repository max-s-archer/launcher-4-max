package com.maxarcher.launcher.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.maxarcher.launcher.R
import com.maxarcher.launcher.ui.home.components.HomeBasicInformation
import com.maxarcher.launcher.EmptyAccessibilityLockController

@Composable
internal fun WeatherSettingsContent(
    enabled: Boolean,
    weatherConfigured: Boolean,
    weatherConditionText: String?,
    weatherIconSvg: String?,
    weatherTemperature: String?,
    weatherAttributions: List<String>,
    onEnabledChange: (Boolean) -> Unit,
    applicationLabel: String?,
    onSelectApplication: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("weather_settings_page"),
    ) {
        val description = stringResource(R.string.weather_enable)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(dimensionResource(R.dimen.settings_primary_one_line_min_height))
                .padding(horizontal = dimensionResource(R.dimen.style_settings_panel_row_inset))
                .testTag("weather_enabled"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = description,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.titleMedium,
            )
            Switch(
                checked = enabled,
                onCheckedChange = onEnabledChange,
                modifier = Modifier.semantics { contentDescription = description },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clipToBounds()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(
                            requireUnconsumed = false,
                            pass = PointerEventPass.Initial,
                        ).consume()
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            event.changes.forEach { change -> change.consume() }
                        } while (event.changes.any { it.pressed })
                    }
                },
        ) {
            val windowInset = dimensionResource(
                R.dimen.home_bottom_app_bar_preview_window_inset,
            )
            val windowCorner = dimensionResource(
                R.dimen.home_bottom_app_bar_preview_window_corner_radius,
            )
            Box(
                modifier = Modifier
                    .padding(all = windowInset)
                    .fillMaxSize()
                    .clipToBounds()
                    .drawWithContent {
                        drawRoundRect(
                            color = Color.Transparent,
                            cornerRadius = CornerRadius(windowCorner.toPx()),
                            blendMode = BlendMode.Clear,
                        )
                        drawContent()
                    }
                    .testTag("weather_preview_window"),
            ) {
                HomeBasicInformation(
                    editMode = false,
                    accessibilityLockController = EmptyAccessibilityLockController,
                    onRequestEditMode = {},
                    showWeather = enabled,
                    weatherConfigured = weatherConfigured,
                    weatherConditionText = weatherConditionText,
                    weatherIconSvg = weatherIconSvg,
                    weatherTemperature = weatherTemperature,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("weather_preview"),
                )
            }
        }
        Text(
            text = buildString {
                append(stringResource(R.string.weather_provider))
                weatherAttributions.forEach { attribution ->
                    append('\n')
                    append(attribution)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensionResource(R.dimen.style_settings_panel_row_inset))
                .testTag("weather_provider"),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text = applicationLabel
                ?: stringResource(R.string.weather_application_not_selected),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onSelectApplication)
                .padding(horizontal = dimensionResource(R.dimen.style_settings_panel_row_inset))
                .testTag("weather_application"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(dimensionResource(R.dimen.icon_shape_settings_bottom_margin)))
    }
}
