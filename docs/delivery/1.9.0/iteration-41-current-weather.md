# Iteration 41: Current Weather

> Applicable version contract: [1.9.0 delivery](delivery.md). This planned contract does not authorize implementation, commits, pushes, tags, or publication.

## Objective

Deliver the accepted current-weather presentation, weather settings, and QWeather attribution without adding weather details.

## Product and version references

- Product-contract baseline: `323030cf1a4a9102a4fd3607bdd493d90365a915`
- Applicable product documents: [Home behavior](../../product/surfaces/home.md), [Settings behavior](../../product/surfaces/settings.md), [Home presentation](../../product/presentation/home.md), [Settings presentation](../../product/presentation/settings.md), [Privacy](../../product/features/privacy.md)
- Applicable version contract: [delivery.md](delivery.md)
- All linked product documents are read at the recorded baseline.

## Observable outcome

The author can turn weather on, grant precise location permission, and see one weather icon and Celsius temperature beside the date. The Weather settings page shows `QWeather` and the complete returned attribution. Selecting the Home weather target opens the selected weather application.

## Included work

- Weather master switch, current-location request, and QWeather request boundary.
- Developer-supplied local API Key configuration, with no Key in public source or artifacts.
- Fresh, failed, and unconfigured states, including three retries and cached-result restoration.
- Weather application selection, backup behavior, and privacy disclosure.
- Presentation parameters that remain `To be decided` may be completed during implementation without changing behavior.

## Excluded work

- Forecasts, alerts, air quality, manual city selection, and automatic provider switching.
- A public proxy, backend, account, or bundled developer API Key.

## Technical change areas

Home basic information, Weather settings, location permission, weather cache, backup, privacy text, and network access.

## Dependencies and sequence

This is the first 1.9.0 iteration. Iteration 42 consumes its integrated result.

## Migration and compatibility impact

Existing installations default weather to off. Backup compatibility follows the accepted Settings contract.

## Security, privacy, permission, and licensing impact

The feature requests precise location only when a local QWeather Key exists. It sends location coordinates and no other location information. Public source and artifacts contain no Key by default.

## Risks and unresolved decisions

Exact visual measurements remain `To be decided`. They do not change the accepted behavior boundary.

## Acceptance criteria

- Home shows only the icon and temperature and opens the selected application.
- Attribution remains visible on the Weather settings page, including while the switch is off.
- Permission denial, revocation, system-location off, failure, and restart follow the contract.
- No Key or personal credential is committed.

## Validation requirements

Validate configuration, permission, refresh, failure, attribution, application selection, backup restore, and offline behavior on the primary device.

## Related decisions and technical assessments

- [Home behavior](../../product/surfaces/home.md)
- [Privacy](../../product/features/privacy.md)
