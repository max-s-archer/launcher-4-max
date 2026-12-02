# Launcher4Max 1.9.0 Delivery

> Semantic source: English. Chinese counterpart: [delivery.zh-CN.md](delivery.zh-CN.md).
>
> This delivery is in progress. It authorizes Iteration 41 implementation only. It does not authorize commits, pushes, tags, or publication.

## Version intent

`1.9.0` adds current weather and then closes the small behavior corrections and structural cleanup already accumulated after 1.8.0. Weather remains inside the V1 fixed-presentation layer. It is not an entry into V2.

## Delivery level

`Author daily-use baseline`, as defined by [release governance](../../release.md). Version identity is not allocated by this planning record.

## Product references

- [Home behavior](../../product/surfaces/home.md)
- [Settings behavior](../../product/surfaces/settings.md)
- [Home presentation](../../product/presentation/home.md)
- [Settings presentation](../../product/presentation/settings.md)
- [Drawer behavior](../../product/surfaces/drawer.md)
- [Drawer presentation](../../product/presentation/drawer.md)
- [Privacy](../../product/features/privacy.md)

## Included scope and user journey

The author can enable current weather, see an icon and Celsius temperature beside the date, and open a selected weather application. The Weather settings page shows the required QWeather attribution. The second iteration records the accepted post-1.8.0 fixes and performs the version's final acceptance without adding another feature.

## Exclusions

- Forecasts, alerts, air quality, and a weather-detail page.
- A public proxy, backend, account system, manual city, geofencing, or automatic provider switching.
- A new capability layer or `2.0.0`.
- New product behavior discovered during closure.

## Technical approach and risks

Iteration 41 depends on the accepted weather contract. Iteration 42 follows it and may record only fixes that preserve the accepted behavior. The remaining weather visual measurements are presentation parameters and do not block the planned iteration boundary.

Primary risks are location-permission handling, keeping the API Key out of public source and artifacts, and preventing closure from absorbing a new feature.

## Included iterations

| Iteration | Status | Updated | Basis |
| --- | --- | --- | --- |
| [Iteration 41: Current Weather](iteration-41-current-weather.md) | `Completed` | 2026-12-01 | The author accepted the six-slice weather result on the primary device. |
| [Iteration 42: Corrections and Acceptance](iteration-42-corrections-acceptance.md) | `Planned` | 2026-11-30 | The author requested one later iteration for small fixes, completed fixes, and final acceptance. |

## Iteration evidence and results

### Iteration 41: Current Weather

[Contract](iteration-41-current-weather.md). Status: `Completed`. The author authorized implementation on 2026-11-30. Slices 1-6 deliver the Weather settings page, weather application selection, the local Key and precise-location boundary, one current-weather request, the cache with 30-minute refresh and three retries, and the persisted switch, application, and backup section. A static review on 2026-12-01 moved the location check ahead of the 30-minute gates and kept the failed-round timestamp across Activity recreation. The author accepted the compiled result and the device behavior on 2026-12-01. Follow-up owner: project author. Final author decision: accepted.

### Iteration 42: Corrections and Acceptance

[Contract](iteration-42-corrections-acceptance.md). Status: `Planned`. The post-1.8.0 fixes exist in source history, but this version has not yet accepted them. Follow-up owner: project author. Final author decision: not applicable yet.

## Dependencies and sequence

Iteration 42 depends on the integrated result of Iteration 41 and on the already landed post-1.8.0 corrections. The sequence does not bind work to a branch, terminal, or contributor.

## Validation

The author validates both iterations on the primary physical device. Unperformed checks remain `Not run`, `Unavailable`, or `Unknown`.

## Artifact and release requirements

This planning record allocates no `versionName`, `versionCode`, tag, or GitHub Release.

## Known limitations and legacy issues

- The final weather row-height tuning remains for Iteration 42 validation; the accepted values are recorded in the presentation contract.
- Broader device coverage remains unknown until performed.

## Completion criteria

- Both iterations are `Completed` with author acceptance.
- The selected weather and correction boundaries have no unresolved material mismatch.
- Version identity and validation evidence are recorded before a formal artifact is declared.
- The implementation and applicable delivery documentation are committed and synchronized to the author-designated shared Git history.

## Completion result

No version result exists. This version is planned as of 2026-11-30.
