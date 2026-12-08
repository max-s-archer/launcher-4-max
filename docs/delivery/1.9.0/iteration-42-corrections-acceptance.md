# Iteration 42: Corrections and Acceptance

> Applicable version contract: [1.9.0 delivery](delivery.md). The delivery authorizes in-scope implementation. It does not authorize commits, pushes, tags, or publication.

## Objective

Record the post-1.8.0 corrections already present in source history and complete the version's final acceptance without adding a feature.

## Product and version references

- Product-contract baseline: `323030cf1a4a9102a4fd3607bdd493d90365a915`
- Applicable product documents: [Drawer presentation](../../product/presentation/drawer.md), [Drawer behavior](../../product/surfaces/drawer.md), [Home behavior](../../product/surfaces/home.md)
- Applicable version contract: [delivery.md](delivery.md)
- All linked product documents are read at the recorded baseline.

## Observable outcome

The Drawer index bubble, index-drag behavior, and Home favorite presentation already present in source history remain correct after integration with current weather. The author accepts the complete 1.9.0 journey.

## Included work

- The index-bubble contrast correction in `530833712c5502af7b89cb32fe9e55c2a89756f2`, pending acceptance in this version.
- The index-drag correction in `92338493c383a3c0b8950b5ecfeb8754fd4d4c47`, pending acceptance in this version.
- The favorite-surface correction in `22ad33fb44556a3017fdaa82005e6c27741703d1`, pending acceptance in this version.
- The structural cleanup in `8d5bc49f9cc0a5785d7d9df44b0730de25f4c2af`, `49b0a8d31b78c78464cd0d95dbd4b43268b88901`, `4ce5779fc3b8d42403131b483180302d3852f4c8`, `ebfc08a6c5b84ff5419a62901424019d9e682c05`, `c14810be846f15f759a4c251bedc3847f0656de8`, `7609ca035dda1a1b9959f014182e87fed556c04b`, and `cae74c13eb19a8b50cd27211bbc4cd75b22e1dda`, pending acceptance in this version.
- Small defect fixes found while validating Iteration 41, when they preserve an existing contract and add no capability.
- The Settings entry and page title use the accepted label `Basic information simple weather` in `29d77be536677ab43407cbeb15104a3f7603e5be`, pending primary-device acceptance.
- Final primary-device acceptance of weather, Home, Drawer, and Settings.

## Excluded work

- A new weather capability or visual behavior not defined by Iteration 41.
- Reworking the completed structural cleanup into a new architecture.

## Technical change areas

Drawer index presentation and gesture handling, Home favorite presentation, shared UI cleanup, regression tests, and delivery evidence.

## Dependencies and sequence

This iteration follows Iteration 41. It may record corrections already present in history, but version acceptance happens only after weather integration.

## Migration and compatibility impact

None identified. Corrections must preserve existing saved data and behavior.

## Security, privacy, permission, and licensing impact

None beyond the weather boundary accepted in Iteration 41.

## Risks and unresolved decisions

Closure must not absorb an unrelated feature. Each newly included fix needs its reproduction, contract clause, and result.

## Acceptance criteria

- The completed index bubble and index-drag fixes remain effective and are accepted in this version.
- Existing Home and Drawer behavior remains intact after weather integration.
- Every newly included fix is traceable and adds no product capability.
- The author accepts the integrated primary-device result.

## Validation requirements

Validate the Drawer index, Home favorites, edit mode, backup restore, and the Iteration 41 weather journey on the primary device.

## Related decisions and technical assessments

- [Drawer behavior](../../product/surfaces/drawer.md)
- [Home behavior](../../product/surfaces/home.md)
