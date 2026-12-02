package com.maxarcher.launcher

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import com.maxarcher.launcher.platform.icons.LauncherIconAppearance
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import com.maxarcher.launcher.ui.components.guardSurfaceMultiTouch
import com.maxarcher.launcher.ui.settings.EmptySettingsPlatform
import com.maxarcher.launcher.ui.settings.SettingsPage
import com.maxarcher.launcher.ui.settings.SettingsPlatform
import com.maxarcher.launcher.ui.settings.SettingsScreen
import com.maxarcher.launcher.ui.drawer.DrawerDisplaySettings
import com.maxarcher.launcher.ui.drawer.DrawerDisplaySettingsReadState
import com.maxarcher.launcher.ui.drawer.DrawerDisplaySettingsStore
import com.maxarcher.launcher.ui.drawer.DrawerDragPreviewOverlay
import com.maxarcher.launcher.ui.drawer.DrawerScreen
import com.maxarcher.launcher.ui.home.HomeCoordinator

internal enum class AppSurface {
    Home,
    Drawer,
}

private data class ActionSheetSelection(
    val entry: LaunchableEntry,
    val source: ApplicationActionSheetSource,
)

private data class FavoriteAddTarget(
    val containerId: String?,
    val containerType: FavoriteContainerType,
    val label: String,
    val provisional: Boolean,
    val homeBottomAppBar: Boolean = false,
    val remainingPlaces: Int? = null,
)

private const val DRAWER_MOVEMENT_PER_GESTURE_DP = 1.5f
private const val TARGET_FLING_THRESHOLD_DP_PER_SECOND = 1_000f

internal fun drawerGestureProgress(
    displacementPx: Float,
    fullGestureDistancePx: Float,
): Float = (displacementPx / fullGestureDistancePx).coerceIn(0f, 1f)

internal fun drawerInteractiveDisplacement(gestureDisplacementPx: Float): Float =
    gestureDisplacementPx * DRAWER_MOVEMENT_PER_GESTURE_DP

internal fun transitionTarget(
    origin: AppSurface,
    gestureDisplacementPx: Float,
    completionThresholdPx: Float,
    targetVelocity: Float,
    targetFlingThresholdPx: Float,
): AppSurface {
    val completes = gestureDisplacementPx >= completionThresholdPx ||
        targetVelocity >= targetFlingThresholdPx
    return if (completes) {
        if (origin == AppSurface.Home) AppSurface.Drawer else AppSurface.Home
    } else {
        origin
    }
}

@Composable
internal fun Launcher4MaxApp(systemHomeEvents: MutableSharedFlow<Unit>? = null) {
    val context = LocalContext.current
    val graph = remember(context) {
        // Hosts without the Launcher4Max application (previews, some test environments) fall
        // back to a graph scoped to this composition.
        (context.applicationContext as? Launcher4MaxApplication)?.appGraph
            ?: AppGraph(context = context)
    }
    Launcher4MaxApp(
        systemHomeEvents = systemHomeEvents,
        inventoryLoader = graph.inventoryLoader,
        entryLauncher = graph.entryLauncher,
        favoriteStore = graph.favoriteStore,
        drawerDisplaySettingsStore = graph.drawerDisplaySettingsStore,
        quickActionBindingsStore = graph.quickActionBindingsStore,
        iconShapeSettingsStore = graph.iconShapeSettingsStore,
        weatherSettingsStore = graph.weatherSettingsStore,
        weatherRuntimeState = graph.weatherRuntimeState,
        defaultLauncherPromptStore = graph.defaultLauncherPromptStore,
        informationLauncher = graph.informationLauncher,
        uninstallLauncher = graph.uninstallLauncher,
        shortcutController = graph.shortcutController,
        settingsPlatform = graph.settingsPlatform,
        licenseText = graph.licenseText,
        thirdPartyNoticesText = graph.thirdPartyNoticesText,
        accessibilityLockController = graph.accessibilityLockController,
    )
}

@Composable
internal fun Launcher4MaxApp(
    systemHomeEvents: MutableSharedFlow<Unit>? = null,
    inventoryLoader: LaunchableInventoryLoader,
    entryLauncher: LaunchableEntryLauncher = LaunchableEntryLauncher { false },
    favoriteStore: FavoriteStore? = null,
    drawerDisplaySettingsStore: DrawerDisplaySettingsStore? = null,
    quickActionBindingsStore: QuickActionBindingsStore? = null,
    iconShapeSettingsStore: IconShapeSettingsStore? = null,
    weatherSettingsStore: WeatherSettingsStore? = null,
    weatherRuntimeState: WeatherRuntimeState? = null,
    defaultLauncherPromptStore: DefaultLauncherPromptStore? = null,
    onDrawerDisplaySettingsSaveFailure: (() -> Unit)? = null,
    informationLauncher: ApplicationInformationLauncher = ApplicationInformationLauncher { false },
    uninstallLauncher: ApplicationUninstallLauncher = EmptyApplicationUninstallLauncher,
    shortcutController: ApplicationShortcutController = EmptyApplicationShortcutController,
    settingsPlatform: SettingsPlatform = EmptySettingsPlatform,
    licenseText: String = "",
    thirdPartyNoticesText: String = "",
    accessibilityLockController: AccessibilityLockController = EmptyAccessibilityLockController,
) {
    val androidContext = LocalContext.current
    val weatherConfigured = BuildConfig.QWEATHER_API_KEY.isNotBlank()
    fun hasPreciseLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            androidContext,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val homeFavoriteListState = rememberLazyListState()
    val drawerListState = rememberLazyListState()
    val fullGestureDistancePx = with(density) {
        dimensionResource(R.dimen.drawer_transition_full_gesture_distance).toPx()
    }
    val completionThresholdPx = with(density) {
        dimensionResource(R.dimen.drawer_entry_drag_threshold).toPx()
    }
    val targetFlingThresholdPx = with(density) {
        TARGET_FLING_THRESHOLD_DP_PER_SECOND.dp.toPx()
    }
    var settledSurface by remember { mutableStateOf(AppSurface.Home) }
    var drawerActivated by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var drawerOffsetPx by remember { mutableFloatStateOf(0f) }
    var containerHeightPx by remember { mutableFloatStateOf(0f) }
    var gestureDisplacementPx by remember { mutableFloatStateOf(0f) }
    var drawerTransitionOwnsGesture by remember { mutableStateOf(false) }
    var homeTransitionOwnsGesture by remember { mutableStateOf(false) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    val effectiveFavoriteStore = favoriteStore ?: remember { InMemoryFavoriteStore() }
    val favoriteState by effectiveFavoriteStore.state.collectAsStateWithLifecycle()
    val effectiveDrawerDisplaySettingsStore = drawerDisplaySettingsStore ?: remember(
        androidContext,
    ) {
        DrawerDisplaySettingsStore(context = androidContext)
    }
    val drawerDisplaySettingsState by effectiveDrawerDisplaySettingsStore.state
        .collectAsStateWithLifecycle()
    val effectiveQuickActionBindingsStore = quickActionBindingsStore ?: remember(
        androidContext,
    ) {
        QuickActionBindingsStore(context = androidContext)
    }
    val quickActionBindingsState by effectiveQuickActionBindingsStore.state
        .collectAsStateWithLifecycle()
    val quickActionBindings =
        (quickActionBindingsState as? QuickActionBindingsReadState.Readable)
            ?.bindings
            ?: QuickActionBindings()
    val effectiveIconShapeSettingsStore = iconShapeSettingsStore ?: remember(
        androidContext,
    ) {
        IconShapeSettingsStore(context = androidContext)
    }
    val iconShapeSettingsState by effectiveIconShapeSettingsStore.state
        .collectAsStateWithLifecycle()
    val iconShapeSettings =
        (iconShapeSettingsState as? IconShapeSettingsReadState.Readable)
            ?.settings
            ?: IconShapeSettings()
    val effectiveWeatherSettingsStore = weatherSettingsStore ?: remember(
        androidContext,
    ) {
        WeatherSettingsStore(context = androidContext)
    }
    val weatherRuntime = weatherRuntimeState ?: remember { WeatherRuntimeState() }
    var iconShapeSaveInFlight by remember { mutableStateOf(false) }
    var iconShapeSaveFailureToken by remember { mutableIntStateOf(0) }
    val effectiveDefaultLauncherPromptStore = defaultLauncherPromptStore ?: remember(
        androidContext,
    ) {
        DefaultLauncherPromptStore(context = androidContext)
    }
    val defaultLauncherPromptSession = remember { DefaultLauncherPromptSession() }
    var showDefaultLauncherPrompt by remember { mutableStateOf(false) }
    val currentSettingsPlatform by rememberUpdatedState(settingsPlatform)
    val currentPromptStore by rememberUpdatedState(effectiveDefaultLauncherPromptStore)
    val favoriteEditor = remember(
        key1 = effectiveFavoriteStore,
        calculation = { HomeFavoriteEditor(store = effectiveFavoriteStore) },
    )
    var homeSafeWidthDp by remember { mutableFloatStateOf(0f) }
    val settingsBackupController = remember(
        androidContext,
        effectiveFavoriteStore,
        effectiveDrawerDisplaySettingsStore,
        effectiveQuickActionBindingsStore,
        effectiveIconShapeSettingsStore,
        effectiveWeatherSettingsStore,
    ) {
        val favoritesAccess = effectiveFavoriteStore as? BackupFavoritesAccess
        val settingsAccess = effectiveDrawerDisplaySettingsStore as? BackupSettingsAccess
        val bindingsAccess = effectiveQuickActionBindingsStore as? BackupBindingsAccess
        if (favoritesAccess == null || settingsAccess == null || bindingsAccess == null) {
            null
        } else {
            SettingsBackupController(
                context = androidContext,
                favorites = favoritesAccess,
                settings = settingsAccess,
                bindings = bindingsAccess,
                iconShape = effectiveIconShapeSettingsStore,
                weather = effectiveWeatherSettingsStore,
                hasPreciseLocationPermission = { hasPreciseLocationPermission() },
                homeSafeWidthDp = { homeSafeWidthDp.takeIf { width -> width > 0f } },
            )
        }
    }
    val removalSnackbarHostState = remember(calculation = { SnackbarHostState() })
    val inventoryCoordinator = remember(inventoryLoader) {
        LaunchableInventoryCoordinator(inventoryLoader)
    }
    val inventoryState by inventoryCoordinator.state.collectAsStateWithLifecycle()
    var favoriteAvailability by remember {
        mutableStateOf<Map<LaunchableIdentity, FavoriteAvailability>>(emptyMap())
    }
    var actionSheetSelection by remember { mutableStateOf<ActionSheetSelection?>(null) }
    var rootOriginInWindow by remember { mutableStateOf(Offset.Zero) }
    var drawerDisplaySettingsCandidate by remember {
        mutableStateOf<DrawerDisplaySettings?>(null)
    }
    var drawerDisplaySettingsSaving by remember { mutableStateOf(false) }
    var favoriteAddTarget by remember { mutableStateOf<FavoriteAddTarget?>(null) }
    var favoriteSelectionJourneyActive by remember { mutableStateOf(false) }
    var favoriteSelection by remember { mutableStateOf<List<LaunchableIdentity>>(emptyList()) }
    var favoriteSelectionSaving by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var settingsPage by remember { mutableStateOf(SettingsPage.Root) }
    var weatherEnabled by remember { mutableStateOf(false) }
    var weatherApplication by remember { mutableStateOf<LaunchableIdentity?>(null) }
    var weatherApplicationSelectionOpen by remember { mutableStateOf(false) }
    var weatherLocationDenied by remember { mutableStateOf(false) }
    var currentWeather by remember { mutableStateOf<CurrentWeather?>(null) }
    var weatherRefreshedAtMillis by remember { mutableLongStateOf(0L) }
    var weatherRequestInFlight by remember { mutableStateOf(false) }
    var weatherSettingsLoadRetried by remember { mutableStateOf(false) }
    val weatherCache = remember(androidContext) { CurrentWeatherCache(androidContext) }
    val weatherRequest = remember(androidContext) { CurrentWeatherRequest(androidContext) }
    fun requestCurrentWeather(force: Boolean = false) {
        if (!weatherEnabled || !weatherConfigured || weatherRequestInFlight) return
        // Location availability is checked before the 30-minute gates so turning the system
        // location service off always shows the failed state on the next foreground return.
        if (!weatherRequest.isLocationEnabled() || !weatherRequest.hasCurrentLocation()) {
            val wasUnavailable = weatherRuntime.locationUnavailable
            currentWeather = null
            weatherRuntime.locationUnavailable = true
            if (!wasUnavailable || force) {
                Toast.makeText(
                    androidContext,
                    R.string.weather_location_unavailable,
                    Toast.LENGTH_SHORT,
                ).show()
            }
            return
        }
        val locationRecovered = weatherRuntime.locationUnavailable
        weatherRuntime.locationUnavailable = false
        val now = System.currentTimeMillis()
        val fresh = weatherRefreshedAtMillis > 0L &&
            now - weatherRefreshedAtMillis <= WEATHER_REFRESH_INTERVAL_MILLIS
        val failureRoundAtMillis = weatherRuntime.failureRoundAtMillis
        val failedRoundActive = failureRoundAtMillis > 0L &&
            now - failureRoundAtMillis <= WEATHER_REFRESH_INTERVAL_MILLIS
        // A recovered location starts one request immediately, like turning the switch on.
        if (!force && !locationRecovered && (fresh || failedRoundActive)) return
        weatherRequestInFlight = true
        scope.launch {
            val weather = withContext(Dispatchers.IO) {
                var result: CurrentWeather? = null
                repeat(WEATHER_ATTEMPT_LIMIT) { attempt ->
                    if (result == null) {
                        result = weatherRequest.requestCurrent()
                    }
                }
                result
            }
            weatherRequestInFlight = false
            if (!weatherEnabled) return@launch
            if (weather == null) {
                currentWeather = null
                weatherRuntime.failureRoundAtMillis = System.currentTimeMillis()
            } else {
                val refreshedAt = System.currentTimeMillis()
                currentWeather = weather
                weatherRefreshedAtMillis = refreshedAt
                weatherRuntime.failureRoundAtMillis = 0L
                withContext(Dispatchers.IO) {
                    weatherCache.write(
                        CachedCurrentWeather(weather, refreshedAt),
                    )
                }
            }
        }
    }
    fun persistWeatherSettings() {
        val settings = WeatherSettings(
            enabled = weatherEnabled,
            application = weatherApplication,
        )
        scope.launch {
            if (!effectiveWeatherSettingsStore.replace(settings)) {
                Toast.makeText(
                    androidContext,
                    R.string.weather_settings_save_failure,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }
    // React to the system location service changing while Home stays in the foreground.
    DisposableEffect(androidContext, lifecycleOwner) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (!weatherEnabled || !weatherConfigured) return
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    requestCurrentWeather()
                } else if (!weatherRequest.isLocationEnabled()) {
                    // Record an unavailable location without a background request; the next
                    // foreground pass shows the failed state and refreshes once it returns.
                    currentWeather = null
                    weatherRuntime.locationUnavailable = true
                }
            }
        }
        ContextCompat.registerReceiver(
            androidContext,
            receiver,
            IntentFilter().apply {
                addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
                addAction(LocationManager.MODE_CHANGED_ACTION)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onDispose { androidContext.unregisterReceiver(receiver) }
    }
    // Read the cached result and the saved settings in one sequence so a restored switch that
    // is still inside the refresh interval does not start a redundant request.
    LaunchedEffect(weatherCache, effectiveWeatherSettingsStore) {
        val cached = withContext(Dispatchers.IO) { weatherCache.read() }
        if (cached != null && currentWeather == null) {
            currentWeather = cached.weather
            weatherRefreshedAtMillis = cached.refreshedAtMillis
        }
        if (
            effectiveWeatherSettingsStore.state.value is
            WeatherSettingsReadState.Loading
        ) {
            effectiveWeatherSettingsStore.load()
        }
        // The store is the durable source. Applying its readable state also covers a backup
        // restore, which writes the store without the Settings screen reflecting it locally.
        effectiveWeatherSettingsStore.state.collect { state ->
            // A failed read is retried once; a second failure keeps the switch off instead of
            // blocking backup export and restore for the whole session.
            if (state is WeatherSettingsReadState.ReadFailure) {
                if (!weatherSettingsLoadRetried) {
                    weatherSettingsLoadRetried = true
                    effectiveWeatherSettingsStore.load()
                }
                return@collect
            }
            if (state !is WeatherSettingsReadState.Readable) return@collect
            val settings = state.settings
            // A persisted switch that is on without precise location permission follows the
            // revocation result: it turns off instead of showing weather.
            val lacksPermission = settings.enabled && weatherConfigured &&
                !hasPreciseLocationPermission()
            val applied = if (lacksPermission) settings.copy(enabled = false) else settings
            val enabling = applied.enabled && !weatherEnabled
            weatherEnabled = applied.enabled
            weatherApplication = applied.application
            if (lacksPermission) {
                persistWeatherSettings()
                Toast.makeText(
                    androidContext,
                    R.string.weather_location_permission_revoked,
                    Toast.LENGTH_SHORT,
                ).show()
            }
            if (enabling) requestCurrentWeather()
        }
    }
    val weatherLocationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            weatherEnabled = true
            weatherLocationDenied = false
            persistWeatherSettings()
            requestCurrentWeather(force = true)
        } else {
            weatherEnabled = false
            weatherLocationDenied = true
            persistWeatherSettings()
            Toast.makeText(
                androidContext,
                R.string.weather_location_permission_denied,
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
    var homeBottomAppBarState by remember { mutableStateOf(HomeBottomAppBarState()) }
    var homeBottomAppBarSaveInFlight by remember { mutableStateOf(false) }
    var homeBottomAppBarExpanded by remember { mutableStateOf(false) }
    var externalLaunchPendingReturn by remember { mutableStateOf(false) }
    var inventoryRefreshPendingReturn by remember { mutableStateOf(false) }
    var shortcutOwner by remember { mutableStateOf<LaunchableIdentity?>(null) }
    var applicationShortcuts by remember { mutableStateOf(emptyList<ApplicationShortcut>()) }
    val homeActivationGuard = remember { RapidActivationGuard() }
    val unavailableFavoriteMessage = stringResource(R.string.favorite_application_unavailable)
    val launchFailureMessage = stringResource(R.string.application_unable_to_open)
    val favoritesChangedMessage = stringResource(R.string.favorites_changed_edit_ended)
    val inventoryFailureMessage = stringResource(R.string.inventory_update_failed_edit_ended)
    val addToListLabel = stringResource(R.string.drawer_selection_add_to_list)
    val createListLabel = stringResource(R.string.drawer_selection_create_list)
    val addToFavoriteBarLabel = stringResource(R.string.drawer_selection_add_to_favorite_bar)
    val addToHomeBottomAppBarLabel = stringResource(R.string.home_bottom_app_bar_add)
    val createFavoriteBarLabel = stringResource(
        R.string.drawer_selection_create_favorite_bar,
    )
    val durableDrawerDisplaySettings =
        (drawerDisplaySettingsState as? DrawerDisplaySettingsReadState.Readable)?.settings
    val presentedDrawerDisplaySettings = drawerDisplaySettingsCandidate
        ?: durableDrawerDisplaySettings
        ?: DrawerDisplaySettings()
    val drawerDisplaySettingsReady =
        drawerDisplaySettingsState !is DrawerDisplaySettingsReadState.Loading
    val drawerDisplaySettingsMutationEnabled =
        drawerDisplaySettingsState is DrawerDisplaySettingsReadState.Readable &&
            !drawerDisplaySettingsSaving
    val homeCoordinator = remember(
        androidContext,
        scope,
        effectiveFavoriteStore,
        favoriteEditor,
    ) {
        HomeCoordinator(
            context = androidContext,
            scope = scope,
            favoriteStore = effectiveFavoriteStore,
            favoriteEditor = favoriteEditor,
        )
    }
    homeCoordinator.updateFavoriteState(favoriteState)
    val persistedHomeBottomAppBarState =
        (favoriteState as? FavoriteReadState.Readable)
            ?.orderedAggregate
            ?.homeBottomAppBar
    // Preview follows the local selection. The saved aggregate is applied only before a
    // selection and after a failed save, so a successful write does not redraw the preview.
    LaunchedEffect(persistedHomeBottomAppBarState) {
        if (!homeBottomAppBarSaveInFlight && persistedHomeBottomAppBarState != null) {
            homeBottomAppBarState = persistedHomeBottomAppBarState
        }
    }

    LaunchedEffect(
        key1 = drawerDisplaySettingsState,
        key2 = drawerDisplaySettingsCandidate,
        key3 = drawerDisplaySettingsSaving,
    ) {
        if (!drawerDisplaySettingsSaving &&
            drawerDisplaySettingsCandidate != null &&
            durableDrawerDisplaySettings == drawerDisplaySettingsCandidate
        ) {
            drawerDisplaySettingsCandidate = null
        }
    }

    fun removeHomeFavorite(identity: LaunchableIdentity, offerUndo: Boolean = true) {
        if (favoriteEditor.isSaving) return
        scope.launch(
            block = {
                val saved = favoriteEditor.remove(identity = identity)
                if (saved && !offerUndo) favoriteEditor.invalidateUndo()
                homeCoordinator.refreshEditMembership()
                if (!saved) {
                    Toast.makeText(androidContext, R.string.favorite_remove_failed, Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    HomeRemovalFeedback(
        editor = favoriteEditor,
        hostState = removalSnackbarHostState,
        currentBarCapacity = { bar ->
            // Read live width and transaction state after inventory validation.
            val width = homeSafeWidthDp
            if (!width.isFinite() || width <= 0f) {
                null
            } else {
                homeBottomAppBarCapacity(
                    resources = androidContext.resources,
                    safeWidthDp = width,
                    iconSize = bar.iconSize,
                )
            }
        },
        revalidate = { snapshot ->
            val inventory = (inventoryCoordinator.state.value
                as? LaunchableInventoryState.Content)?.snapshot
            if (inventory == null) {
                false
            } else {
                val resolved = inventoryCoordinator.resolveFavorites(
                    identities = snapshot.identities,
                    snapshot = inventory,
                )
                favoriteEditor.reconcileAvailability(availability = resolved)
                resolved.values.none { it == FavoriteAvailability.ConfirmedRemoved }
            }
        },
        onRestored = homeCoordinator::refreshEditMembership,
    )

    LaunchedEffect(favoriteState) {
        (favoriteState as? FavoriteReadState.Readable)?.orderedAggregate?.let {
            favoriteEditor.observeComposition(it)
        }
    }

    // The graph performs the one process-wide read before the first frame; this effect
    // only covers hosts with composition-scoped stores and leaves committed state alone.
    LaunchedEffect(effectiveFavoriteStore) {
        if (effectiveFavoriteStore.state.value is FavoriteReadState.Loading) {
            effectiveFavoriteStore.load()
        }
    }

    LaunchedEffect(key1 = effectiveDrawerDisplaySettingsStore) {
        if (
            effectiveDrawerDisplaySettingsStore.state.value is
            DrawerDisplaySettingsReadState.Loading
        ) {
            effectiveDrawerDisplaySettingsStore.load()
        }
    }

    LaunchedEffect(effectiveIconShapeSettingsStore) {
        if (
            effectiveIconShapeSettingsStore.state.value is
            IconShapeSettingsReadState.Loading
        ) {
            effectiveIconShapeSettingsStore.load()
        }
    }

    LaunchedEffect(inventoryCoordinator, effectiveIconShapeSettingsStore) {
        var lastAppearance: LauncherIconAppearance? = null
        effectiveIconShapeSettingsStore.state.collect { state ->
            if (state is IconShapeSettingsReadState.Loading) return@collect
            val appearance = effectiveIconShapeSettingsStore.lastSuccessfulSettings.iconAppearance()
            if (lastAppearance != appearance) {
                lastAppearance = appearance
                // Keep collecting successful saves while a previous inventory load is suspended.
                launch {
                    inventoryCoordinator.load(
                        showLoading = false,
                        preserveContentOnFailure = true,
                    )
                }
            }
        }
    }

    LaunchedEffect(actionSheetSelection?.entry, shortcutController) {
        shortcutOwner = null
        applicationShortcuts = emptyList()
        val entry = actionSheetSelection?.entry ?: return@LaunchedEffect
        val loaded = shortcutController.load(entry)
        if (actionSheetSelection?.entry?.identity == entry.identity) {
            shortcutOwner = entry.identity
            applicationShortcuts = loaded
        }
    }
    LaunchedEffect(favoriteState) {
        val state = favoriteState
        if (state !is FavoriteReadState.Readable &&
            actionSheetSelection?.source == ApplicationActionSheetSource.Home
        ) {
            actionSheetSelection = null
        }
        if (homeCoordinator.editMode) {
            val readable = state as? FavoriteReadState.Readable
            if (readable == null) {
                homeCoordinator.dismissEditMode()
                Toast.makeText(androidContext, inventoryFailureMessage, Toast.LENGTH_SHORT).show()
            } else if (readable.identities.toSet() != homeCoordinator.editMembership) {
                homeCoordinator.dismissEditMode()
                Toast.makeText(androidContext, favoritesChangedMessage, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(homeCoordinator.editMode) {
        if (!homeCoordinator.editMode) {
            favoriteEditor.invalidateApplicationUndo()
            homeBottomAppBarExpanded = false
        }
    }

    LaunchedEffect(favoriteState, homeCoordinator.openStyleModuleId) {
        val openId = homeCoordinator.openStyleModuleId
        val moduleIds = (favoriteState as? FavoriteReadState.Readable)
            ?.orderedModules
            ?.mapTo(mutableSetOf(), OrderedFavoriteModule::id)
            .orEmpty()
        if (openId != null && openId !in moduleIds) {
            homeCoordinator.clearEditSelection()
        }
    }

    LaunchedEffect(inventoryState) {
        if (homeCoordinator.editMode && inventoryState is LaunchableInventoryState.Error) {
            homeCoordinator.dismissEditMode()
            Toast.makeText(androidContext, inventoryFailureMessage, Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(inventoryState, favoriteAddTarget, favoriteSelectionSaving) {
        if (favoriteAddTarget == null || favoriteSelectionSaving) return@LaunchedEffect
        val content = inventoryState as? LaunchableInventoryState.Content
            ?: return@LaunchedEffect
        val availableIdentities = content.snapshot.entries
            .mapTo(mutableSetOf<LaunchableIdentity>(), LaunchableEntry::identity)
        val temporarilyUnavailable = content.snapshot.profileReadStatus
            .filterValues { it == ProfileInventoryReadStatus.Unavailable }
            .keys
        favoriteSelection = favoriteSelection.filter { identity ->
            identity in availableIdentities || identity.profileSerialNumber in temporarilyUnavailable
        }
    }

    val favoriteMembership = (favoriteState as? FavoriteReadState.Readable)?.identities?.toSet()
    // Availability follows which favorites exist, not their order, so keying on membership keeps a
    // reorder from rebuilding the map and refreshing every row instead of the moved positions.
    LaunchedEffect(
        favoriteMembership,
        inventoryState,
        effectiveFavoriteStore,
        inventoryCoordinator,
        favoriteEditor.undoRemoval,
    ) {
        val identities = favoriteMembership ?: return@LaunchedEffect
        val completeInventory = inventoryState as? LaunchableInventoryState.Content
            ?: return@LaunchedEffect
        val resolved = inventoryCoordinator.resolveFavorites(
            identities = (identities + favoriteEditor.undoRemoval?.identities.orEmpty()).toList(),
            snapshot = completeInventory.snapshot,
        )
        favoriteAvailability = resolved
        favoriteEditor.reconcileAvailability(availability = resolved)
        val confirmedRemovedIdentities = resolved
            .filterValues { it == FavoriteAvailability.ConfirmedRemoved }
            .keys
        if (confirmedRemovedIdentities.isNotEmpty()) {
            effectiveFavoriteStore.removeAll(confirmedRemovedIdentities)
        }
    }

    fun settleTo(target: AppSurface) {
        drawerTransitionOwnsGesture = false
        homeTransitionOwnsGesture = false
        settleJob?.cancel()
        settleJob = scope.launch {
            val startProgress = progress
            val startOffset = drawerOffsetPx
            val targetProgress = if (target == AppSurface.Drawer) 1f else 0f
            val targetOffset = if (target == AppSurface.Drawer) 0f else containerHeightPx
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = spring(),
            ) { fraction, _ ->
                val boundedFraction = fraction.coerceIn(0f, 1f)
                progress = startProgress + ((targetProgress - startProgress) * boundedFraction)
                drawerOffsetPx = startOffset + ((targetOffset - startOffset) * boundedFraction)
            }
            settledSurface = target
            gestureDisplacementPx = 0f
        }
    }

    fun beginGesture(origin: AppSurface) {
        settleJob?.cancel()
        gestureDisplacementPx = if (origin == AppSurface.Home) {
            progress * fullGestureDistancePx
        } else {
            (1f - progress) * fullGestureDistancePx
        }
        if (origin == AppSurface.Home) drawerActivated = true
    }

    fun dragTowardTarget(origin: AppSurface, targetDisplacement: Float) {
        val previousDisplacement = gestureDisplacementPx
        gestureDisplacementPx =
            (gestureDisplacementPx + targetDisplacement).coerceAtLeast(0f)
        val consumedTargetDisplacement = gestureDisplacementPx - previousDisplacement
        val gestureProgress = drawerGestureProgress(
            gestureDisplacementPx,
            fullGestureDistancePx,
        )
        progress = if (origin == AppSurface.Home) gestureProgress else 1f - gestureProgress
        drawerOffsetPx = if (origin == AppSurface.Home) {
            (drawerOffsetPx - drawerInteractiveDisplacement(consumedTargetDisplacement))
                .coerceIn(0f, containerHeightPx)
        } else {
            (drawerOffsetPx + drawerInteractiveDisplacement(consumedTargetDisplacement))
                .coerceIn(0f, containerHeightPx)
        }
    }

    fun finishGesture(origin: AppSurface, targetVelocity: Float) {
        val target = transitionTarget(
            origin = origin,
            gestureDisplacementPx = gestureDisplacementPx,
            completionThresholdPx = completionThresholdPx,
            targetVelocity = targetVelocity,
            targetFlingThresholdPx = targetFlingThresholdPx,
        )
        if (target == AppSurface.Home &&
            favoriteAddTarget != null &&
            !favoriteSelectionSaving
        ) {
            favoriteAddTarget = null
            favoriteSelection = emptyList()
        }
        settleTo(target)
    }

    fun returnToHome() {
        favoriteEditor.invalidateUndo()
        settleJob?.cancel()
        settledSurface = AppSurface.Home
        drawerActivated = false
        progress = 0f
        drawerOffsetPx = containerHeightPx
        gestureDisplacementPx = 0f
        drawerTransitionOwnsGesture = false
        homeTransitionOwnsGesture = false
        actionSheetSelection = null
        settingsOpen = false
        settingsPage = SettingsPage.Root
        weatherApplicationSelectionOpen = false
        homeCoordinator.dismissEditMode()
        // System Home cancels an unpublished one-shot drop before it can persist.
        homeCoordinator.endOneShot()
        homeCoordinator.clearEditSelection()
        if (!favoriteSelectionSaving) {
            favoriteAddTarget = null
            favoriteSelection = emptyList()
        }
    }

    fun closeFavoriteSelection() {
        favoriteAddTarget = null
        favoriteSelection = emptyList()
        favoriteSelectionSaving = false
        settleTo(AppSurface.Home)
    }

    fun beginFavoriteSelection(target: FavoriteAddTarget) {
        favoriteEditor.invalidateApplicationUndo()
        favoriteSelectionJourneyActive = true
        favoriteAddTarget = target
        favoriteSelection = emptyList()
        favoriteSelectionSaving = false
        drawerActivated = true
        settleTo(AppSurface.Drawer)
    }

    fun openExistingModuleSelection(moduleId: String, moduleType: OrderedFavoriteModuleType) {
        if (favoriteEditor.isSaving) return
        val readable = favoriteState as? FavoriteReadState.Readable ?: return
        val modules = readable.orderedAggregate?.modules ?: return
        if (modules.none { it.id == moduleId && it.type == moduleType }) return
        val (containerType, label) = when (moduleType) {
            OrderedFavoriteModuleType.Vertical ->
                FavoriteContainerType.VerticalList to addToListLabel
            OrderedFavoriteModuleType.Ribbon ->
                FavoriteContainerType.FavoriteBar to addToFavoriteBarLabel
        }
        beginFavoriteSelection(
            target = FavoriteAddTarget(
                containerId = moduleId,
                containerType = containerType,
                label = label,
                provisional = false,
            ),
        )
    }

    fun openProvisionalFavoriteSelection() {
        if (favoriteEditor.isSaving) return
        val state = favoriteState
        if (state !is FavoriteReadState.Readable) return
        beginFavoriteSelection(
            target = FavoriteAddTarget(
                containerId = null,
                containerType = FavoriteContainerType.VerticalList,
                label = createListLabel,
                provisional = true,
            ),
        )
    }

    fun openHomeBottomAppBarSelection() {
        if (favoriteEditor.isSaving) return
        val readable = favoriteState as? FavoriteReadState.Readable ?: return
        val bar = readable.orderedAggregate?.homeBottomAppBar ?: return
        val capacity = homeBottomAppBarCapacity(
            resources = androidContext.resources,
            safeWidthDp = homeSafeWidthDp,
            iconSize = bar.iconSize,
        )
        val remainingPlaces = (capacity - bar.identities.size).coerceAtLeast(0)
        if (remainingPlaces == 0) return
        beginFavoriteSelection(
            target = FavoriteAddTarget(
                containerId = null,
                containerType = FavoriteContainerType.FavoriteBar,
                label = addToHomeBottomAppBarLabel,
                provisional = false,
                homeBottomAppBar = true,
                remainingPlaces = remainingPlaces,
            ),
        )
    }

    fun openProvisionalFavoriteBarSelection() {
        if (favoriteEditor.isSaving) return
        if (favoriteState !is FavoriteReadState.Readable) return
        beginFavoriteSelection(
            target = FavoriteAddTarget(
                containerId = null,
                containerType = FavoriteContainerType.FavoriteBar,
                label = createFavoriteBarLabel,
                provisional = true,
            ),
        )
    }

    fun confirmFavoriteSelection() {
        val target = favoriteAddTarget ?: return
        val selected = favoriteSelection
        if (selected.isEmpty() || favoriteSelectionSaving) return
        favoriteSelectionSaving = true
        scope.launch {
            val inventorySnapshot = (inventoryCoordinator.state.value
                as? LaunchableInventoryState.Content)?.snapshot
            val currentInventoryIdentities = inventorySnapshot?.entries
                ?.mapTo(mutableSetOf<LaunchableIdentity>(), LaunchableEntry::identity)
                .orEmpty()
            val unavailableProfileSerials = inventorySnapshot?.profileReadStatus
                ?.filterValues { it == ProfileInventoryReadStatus.Unavailable }
                ?.keys
                .orEmpty()
            fun appendableSelection(aggregate: OrderedFavoriteAggregate): List<LaunchableIdentity> {
                val existing = aggregate.identities.toHashSet()
                return selected.filter { identity ->
                    (identity in currentInventoryIdentities ||
                        identity.profileSerialNumber in unavailableProfileSerials) &&
                        identity !in existing
                }
            }

            var updatedAggregate: OrderedFavoriteAggregate? = null
            var targetInvalid = false
            var addedToModule = false
            val saved = if (target.homeBottomAppBar) {
                var appended = false
                effectiveFavoriteStore.updateOrderedAggregate { aggregate ->
                    val capacity = homeBottomAppBarCapacity(
                        resources = androidContext.resources,
                        safeWidthDp = homeSafeWidthDp,
                        iconSize = aggregate.homeBottomAppBar.iconSize,
                    )
                    val appendable = appendableSelection(aggregate)
                    val capturedPlaces = target.remainingPlaces
                        ?: (capacity - aggregate.homeBottomAppBar.identities.size)
                            .coerceAtLeast(0)
                    if (appendable.size != selected.size ||
                        appendable.size > capturedPlaces ||
                        aggregate.homeBottomAppBar.identities.size + appendable.size > capacity
                    ) {
                        targetInvalid = true
                        aggregate
                    } else {
                        appended = true
                        aggregate.copy(
                            homeBottomAppBar = aggregate.homeBottomAppBar.copy(
                                identities = aggregate.homeBottomAppBar.identities + appendable,
                            ),
                        )
                    }
                } != null && appended
            } else inventorySnapshot?.let {
                favoriteEditor.updateComposition(transform = { aggregate ->
                    val moduleType = when (target.containerType) {
                        FavoriteContainerType.VerticalList -> OrderedFavoriteModuleType.Vertical
                        FavoriteContainerType.FavoriteBar -> OrderedFavoriteModuleType.Ribbon
                    }
                    val container = target.containerId?.let { containerId ->
                        aggregate.modules.firstOrNull {
                            it.id == containerId && it.type == moduleType
                        }
                    }
                    if (target.containerId != null && container == null) {
                        targetInvalid = true
                        return@updateComposition aggregate
                    }
                    val appendable = appendableSelection(aggregate)
                    if (appendable.isEmpty()) {
                        updatedAggregate = aggregate
                        return@updateComposition aggregate
                    }
                    val updatedContainer = container?.copy(
                        identities = container.identities + appendable,
                    ) ?: OrderedFavoriteModule(
                        id = nextOrderedModuleId(
                            prefix = if (target.containerType ==
                                FavoriteContainerType.VerticalList
                            ) {
                                "vertical-list"
                            } else {
                                "favorite-bar"
                            },
                            modules = aggregate.modules,
                        ),
                        type = moduleType,
                        identities = appendable,
                    )
                    val updated = aggregate.copy(
                        modules = if (target.provisional) {
                            aggregate.modules + updatedContainer
                        } else {
                            aggregate.modules.map { existing ->
                                if (existing.id == updatedContainer.id) {
                                    updatedContainer
                                } else {
                                    existing
                                }
                            }
                        },
                    )
                    addedToModule = true
                    updatedAggregate = updated
                    updated
                }) != null && addedToModule
            } ?: false
            if (targetInvalid) {
                favoriteSelectionSaving = false
                Toast.makeText(
                    androidContext,
                    R.string.drawer_drag_unable_to_save_favorite,
                    Toast.LENGTH_SHORT,
                ).show()
                return@launch
            }
            if (saved) {
                favoriteEditor.invalidateUndo()
                updatedAggregate?.let(homeCoordinator::updateEditMembership)
                closeFavoriteSelection()
            } else {
                favoriteSelectionSaving = false
                if (!homeCoordinator.editMode) {
                    favoriteAddTarget = null
                    favoriteSelection = emptyList()
                }
                Toast.makeText(
                    androidContext,
                    R.string.favorite_reorder_unavailable,
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    LaunchedEffect(systemHomeEvents) {
        systemHomeEvents?.collect {
            returnToHome()
            // Consume the replayed event so an Activity recreation does not repeat the
            // return-to-home reset, while a pre-subscription emission stays deliverable.
            systemHomeEvents.resetReplayCache()
        }
    }

    DisposableEffect(inventoryCoordinator) {
        val cacheInvalidationObservation = inventoryCoordinator.observe {
            scope.launch {
                inventoryCoordinator.load(showLoading = false)
            }
        }
        onDispose { cacheInvalidationObservation?.stop() }
    }

    DisposableEffect(key1 = lifecycleOwner, key2 = inventoryCoordinator, key3 = favoriteEditor) {
        var hasResumed = false
        var wasPaused = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    wasPaused = true
                    favoriteEditor.invalidateUndo()
                    homeCoordinator.dismissEditMode()
                    // An external interruption cancels the unpublished one-shot operation.
                    homeCoordinator.endOneShot()
                }
                Lifecycle.Event.ON_RESUME -> {
                    val isDefaultHome = currentSettingsPlatform.isDefaultHome()
                    val dismissedToday = currentPromptStore.isDismissedOn(
                        date = LocalDate.now(),
                    )
                    if (!hasResumed || wasPaused) {
                        showDefaultLauncherPrompt = defaultLauncherPromptSession
                            .evaluateForegroundEntry(
                                isDefaultHome = isDefaultHome,
                                dismissedToday = dismissedToday,
                            )
                    } else if (isDefaultHome) {
                        showDefaultLauncherPrompt = defaultLauncherPromptSession
                            .onBecameDefaultHome()
                    } else {
                        showDefaultLauncherPrompt = defaultLauncherPromptSession.isVisible(
                            isDefaultHome = isDefaultHome,
                        )
                    }
                    if (hasResumed && wasPaused) {
                        if (
                            weatherConfigured &&
                            weatherEnabled &&
                            !hasPreciseLocationPermission()
                        ) {
                            weatherEnabled = false
                            currentWeather = null
                            weatherRuntime.locationUnavailable = false
                            persistWeatherSettings()
                            Toast.makeText(
                                androidContext,
                                R.string.weather_location_permission_revoked,
                                Toast.LENGTH_SHORT,
                            ).show()
                        } else if (weatherConfigured && weatherEnabled) {
                            requestCurrentWeather()
                        }
                        val shouldRefreshInventory = externalLaunchPendingReturn ||
                            inventoryRefreshPendingReturn
                        if (externalLaunchPendingReturn) {
                            returnToHome()
                        }
                        externalLaunchPendingReturn = false
                        inventoryRefreshPendingReturn = false
                        if (shouldRefreshInventory) {
                            scope.launch {
                                if (inventoryCoordinator.state.value is LaunchableInventoryState.Content) {
                                    inventoryCoordinator.load(showLoading = false)
                                }
                            }
                        }
                    }
                    hasResumed = true
                    wasPaused = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val windowInfo = LocalWindowInfo.current
    LaunchedEffect(
        key1 = windowInfo.isWindowFocused,
        block = {
            // A Launcher4Max action sheet is part of the journey; system-owned overlays are not.
            if (!windowInfo.isWindowFocused && actionSheetSelection == null) {
                favoriteEditor.invalidateUndo()
                homeCoordinator.dismissEditMode()
                // A system overlay is not part of the one-shot journey.
                homeCoordinator.endOneShot()
            }
        },
    )

    LaunchedEffect(settledSurface, favoriteAddTarget, settingsOpen) {
        if (settingsOpen ||
            (settledSurface != AppSurface.Home && !favoriteSelectionJourneyActive)
        ) {
            favoriteEditor.invalidateUndo()
        }
        if (settledSurface == AppSurface.Drawer) {
            // Opening the Drawer abandons the one-shot journey and its root preview.
            homeCoordinator.endOneShot()
        }
        if (settledSurface == AppSurface.Home && favoriteAddTarget == null) {
            favoriteSelectionJourneyActive = false
        }
    }

    BackHandler(enabled = favoriteAddTarget != null && !favoriteSelectionSaving) {
        closeFavoriteSelection()
    }

    BackHandler(enabled = favoriteAddTarget != null && favoriteSelectionSaving) {}

    BackHandler(enabled = homeCoordinator.editMode && favoriteAddTarget == null) {
        if (homeCoordinator.openStyleModuleId != null) {
            homeCoordinator.clearEditSelection()
        } else {
            homeCoordinator.dismissEditMode()
        }
    }

    BackHandler(enabled = !homeCoordinator.editMode && !settingsOpen &&
        settledSurface == AppSurface.Home && progress == 0f &&
        actionSheetSelection == null &&
        homeBottomAppBarExpanded
    ) {
        homeBottomAppBarExpanded = false
    }

    BackHandler(enabled = !homeCoordinator.editMode && !settingsOpen &&
        (settledSurface == AppSurface.Drawer || progress > 0f)
    ) {
        settleTo(AppSurface.Home)
    }

    BackHandler(
        enabled = settingsOpen &&
            settingsPage == SettingsPage.Weather &&
            weatherApplicationSelectionOpen,
    ) {
        weatherApplicationSelectionOpen = false
    }

    BackHandler(enabled = settingsOpen && settingsPage != SettingsPage.Root) {
        weatherApplicationSelectionOpen = false
        settingsPage = SettingsPage.Root
    }

    BackHandler(enabled = settingsOpen && settingsPage == SettingsPage.Root) {
        settingsOpen = false
    }

    val gestureModifier = Modifier.pointerInput(
        settledSurface,
        containerHeightPx,
        fullGestureDistancePx,
        completionThresholdPx,
        targetFlingThresholdPx,
    ) {
        val velocityTracker = VelocityTracker()
        var gestureOrigin = settledSurface

        detectVerticalDragGestures(
            onDragStart = { startPosition ->
                gestureOrigin = settledSurface
                beginGesture(gestureOrigin)
                velocityTracker.resetTracking()
                velocityTracker.addPosition(0L, startPosition)
            },
            onVerticalDrag = { change, dragAmount ->
                velocityTracker.addPosition(change.uptimeMillis, change.position)
                val targetDisplacement = if (gestureOrigin == AppSurface.Home) {
                    -dragAmount
                } else {
                    dragAmount
                }
                dragTowardTarget(gestureOrigin, targetDisplacement)
            },
            onDragCancel = {
                settleTo(gestureOrigin)
            },
            onDragEnd = {
                val verticalVelocity = velocityTracker.calculateVelocity().y
                val targetVelocity = if (gestureOrigin == AppSurface.Home) {
                    -verticalVelocity
                } else {
                    verticalVelocity
                }
                finishGesture(gestureOrigin, targetVelocity)
            },
        )
    }

    val currentFavoriteSelectionSaving by rememberUpdatedState(
        favoriteSelectionSaving,
    )
    val drawerNestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput ||
                    currentFavoriteSelectionSaving
                ) {
                    return Offset.Zero
                }
                val shouldTakeOwnership = drawerTransitionOwnsGesture ||
                    (available.y > 0f && !drawerListState.canScrollBackward)
                if (!shouldTakeOwnership) return Offset.Zero
                if (!drawerTransitionOwnsGesture) {
                    beginGesture(AppSurface.Drawer)
                    drawerTransitionOwnsGesture = true
                }
                dragTowardTarget(AppSurface.Drawer, available.y)
                return Offset(x = 0f, y = available.y)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput ||
                    available.y <= 0f ||
                    currentFavoriteSelectionSaving
                ) {
                    return Offset.Zero
                }
                if (!drawerTransitionOwnsGesture) {
                    beginGesture(AppSurface.Drawer)
                    drawerTransitionOwnsGesture = true
                }
                dragTowardTarget(AppSurface.Drawer, available.y)
                return Offset(x = 0f, y = available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (currentFavoriteSelectionSaving) return Velocity.Zero
                if (!drawerTransitionOwnsGesture) return Velocity.Zero
                finishGesture(AppSurface.Drawer, available.y)
                return Velocity(x = 0f, y = available.y)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (currentFavoriteSelectionSaving) return Velocity.Zero
                if (!drawerTransitionOwnsGesture) return Velocity.Zero
                finishGesture(AppSurface.Drawer, available.y)
                return Velocity(x = 0f, y = available.y)
            }
        }
    }

    fun homeTransitionNestedScrollConnection(listState: LazyListState): NestedScrollConnection =
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput ||
                    (!homeTransitionOwnsGesture && available.y >= 0f)
                ) {
                    return Offset.Zero
                }
                if (!homeTransitionOwnsGesture && listState.canScrollForward) {
                    return Offset.Zero
                }
                if (!homeTransitionOwnsGesture) {
                    beginGesture(AppSurface.Home)
                    homeTransitionOwnsGesture = true
                }
                dragTowardTarget(AppSurface.Home, -available.y)
                return Offset(x = 0f, y = available.y)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (source != NestedScrollSource.UserInput || available.y >= 0f) {
                    return Offset.Zero
                }
                if (!homeTransitionOwnsGesture) {
                    beginGesture(AppSurface.Home)
                    homeTransitionOwnsGesture = true
                }
                dragTowardTarget(AppSurface.Home, -available.y)
                return Offset(x = 0f, y = available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!homeTransitionOwnsGesture) return Velocity.Zero
                finishGesture(AppSurface.Home, -available.y)
                return Velocity(x = 0f, y = available.y)
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (!homeTransitionOwnsGesture) return Velocity.Zero
                finishGesture(AppSurface.Home, -available.y)
                return Velocity(x = 0f, y = available.y)
            }
        }

    val homeNestedScrollConnection = remember(homeFavoriteListState) {
        homeTransitionNestedScrollConnection(homeFavoriteListState)
    }

    val drawerPointerSafetyModifier = Modifier.guardSurfaceMultiTouch {
        if (drawerTransitionOwnsGesture) settleTo(AppSurface.Drawer)
    }
    val homePointerSafetyModifier = Modifier.guardSurfaceMultiTouch {
        settleTo(AppSurface.Home)
    }
    val wallpaperPreviewOpen = settingsOpen && (
        settingsPage == SettingsPage.IconShape ||
            settingsPage == SettingsPage.Weather ||
            settingsPage == SettingsPage.HomeBottomAppBar
        )

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { coordinates ->
                rootOriginInWindow = coordinates.positionInWindow()
            }
            .onSizeChanged { size ->
                val previousHeight = containerHeightPx
                containerHeightPx = size.height.toFloat()
                if (settledSurface == AppSurface.Home && progress == 0f &&
                    (drawerOffsetPx == 0f || drawerOffsetPx == previousHeight)
                ) {
                    drawerOffsetPx = containerHeightPx
                }
            },
    ) {
        val homeSafeInsets = WindowInsets.safeDrawing.asPaddingValues()
        val measuredHomeSafeWidthDp = maxWidth -
            homeSafeInsets.calculateLeftPadding(layoutDirection) -
            homeSafeInsets.calculateRightPadding(layoutDirection)
        if (homeSafeWidthDp != measuredHomeSafeWidthDp.value) {
            homeSafeWidthDp = measuredHomeSafeWidthDp.value
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .alpha(
                    if (wallpaperPreviewOpen) {
                        0f
                    } else {
                        (1f - (2f * progress)).coerceIn(0f, 1f)
                    },
                )
                .then(if (wallpaperPreviewOpen) Modifier else homePointerSafetyModifier)
                .then(
                    if (wallpaperPreviewOpen || homeCoordinator.editMode) {
                        Modifier
                    } else {
                        gestureModifier
                    },
                )
                .testTag("home_surface"),
        ) {
            HomeScreen(
                favoriteState = favoriteState,
                favoriteListState = homeFavoriteListState,
                favoriteNestedScrollConnection =
                    homeNestedScrollConnection.takeUnless { homeCoordinator.editMode },
                accessibilityLockController = accessibilityLockController,
                quickActionBindings = quickActionBindings,
                showDefaultLauncherPrompt = showDefaultLauncherPrompt,
                onSelectDefaultLauncherPrompt = {
                    settingsPlatform.openDefaultHomeSettings()
                },
                onDismissDefaultLauncherPrompt = {
                    showDefaultLauncherPrompt = defaultLauncherPromptSession.onDismiss()
                    scope.launch {
                        effectiveDefaultLauncherPromptStore.dismissForLocalDate(
                            date = LocalDate.now(),
                        )
                    }
                },
                drawerDragJourney = homeCoordinator.drawerDragJourney,
                drawerDragTouchInWindow = homeCoordinator.drawerDragTouchPosition,
                drawerDragDropping = homeCoordinator.drawerDragDropping,
                onDrawerDragCommit = homeCoordinator::commitDrawerDrop,
                onDrawerDragJourneyFinished = homeCoordinator::finishDrawerDrag,
                oneShotActive = homeCoordinator.oneShotActive,
                inventoryLoading = inventoryState !is LaunchableInventoryState.Error &&
                    favoriteAvailability.keys.containsAll(favoriteMembership.orEmpty()).not(),
                favoriteAvailability = favoriteAvailability,
                editMode = homeCoordinator.editMode,
                openStyleModuleId = homeCoordinator.openStyleModuleId,
                applicationEditingSaving = favoriteEditor.isSaving,
                onRemoveApplication = { identity -> removeHomeFavorite(identity = identity) },
                onRemoveModule = { moduleId ->
                    if (!favoriteEditor.isSaving) scope.launch {
                        val saved = favoriteEditor.removeModule(moduleId)
                        homeCoordinator.refreshEditMembership()
                        if (!saved) {
                            Toast.makeText(
                                androidContext,
                                R.string.favorite_remove_failed,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                onCommitApplicationOrder = homeCoordinator::commitApplicationOrder,
                removalSnackbarHostState = removalSnackbarHostState,
                onRetryFavorites = { scope.launch { effectiveFavoriteStore.load() } },
                onRequestEditMode = homeCoordinator::requestEditMode,
                onToggleModuleStylePanel = homeCoordinator::toggleModuleStylePanel,
                onLongPressFavorite = { entry ->
                    actionSheetSelection = ActionSheetSelection(
                        entry = entry,
                        source = ApplicationActionSheetSource.Home,
                    )
                },
                onAddFavoritesToList = { id ->
                    openExistingModuleSelection(id, OrderedFavoriteModuleType.Vertical)
                },
                onAddProvisionalFavorites = ::openProvisionalFavoriteSelection,
                onAddFavoritesToBar = { id ->
                    openExistingModuleSelection(id, OrderedFavoriteModuleType.Ribbon)
                },
                onAddProvisionalFavoriteBar = ::openProvisionalFavoriteBarSelection,
                onAddToHomeBottomAppBar = ::openHomeBottomAppBarSelection,
                homeBottomAppBarExpanded = homeBottomAppBarExpanded,
                onHomeBottomAppBarExpandedChange = { homeBottomAppBarExpanded = it },
                onCommitFavoriteComposition = homeCoordinator::commitFavoriteComposition,
                onCommitModuleOrder = favoriteEditor::reorderModules,
                showWeather = weatherEnabled,
                weatherConfigured = weatherConfigured,
                weatherConditionText = currentWeather?.conditionText,
                weatherIconSvg = currentWeather?.iconSvg,
                weatherTemperature = currentWeather?.temperatureText,
                onWeatherClick = {
                    val selected = weatherApplication
                    val entry = (inventoryState as? LaunchableInventoryState.Content)
                        ?.entries
                        ?.firstOrNull { it.identity == selected }
                    when {
                        selected == null -> Toast.makeText(
                            androidContext,
                            R.string.weather_application_not_selected_explanation,
                            Toast.LENGTH_SHORT,
                        ).show()

                        entry == null -> Toast.makeText(
                            androidContext,
                            unavailableFavoriteMessage,
                            Toast.LENGTH_SHORT,
                        ).show()

                        homeActivationGuard.tryAcquire() -> {
                            if (entryLauncher.launch(entry)) {
                                externalLaunchPendingReturn = true
                            } else {
                                Toast.makeText(
                                    androidContext,
                                    launchFailureMessage,
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        }
                    }
                },
                onLaunchFavorite = { availability ->
                    when {
                        availability !is FavoriteAvailability.Available -> {
                            Toast.makeText(
                                androidContext,
                                unavailableFavoriteMessage,
                                Toast.LENGTH_SHORT,
                            ).show()
                        }

                        homeActivationGuard.tryAcquire() -> {
                            if (entryLauncher.launch(availability.entry)) {
                                externalLaunchPendingReturn = true
                            } else {
                                Toast.makeText(
                                    androidContext,
                                    launchFailureMessage,
                                    Toast.LENGTH_SHORT,
                                ).show()
                                scope.launch { inventoryCoordinator.load(showLoading = false) }
                            }
                        }
                    }
                },
            )
        }

        if (drawerActivated) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, drawerOffsetPx.roundToInt()) }
                    .alpha(
                        if (wallpaperPreviewOpen) {
                            0f
                        } else {
                            (2f * progress).coerceIn(0f, 1f)
                        },
                    )
                    .then(if (wallpaperPreviewOpen) Modifier else drawerPointerSafetyModifier)
                    .testTag("drawer_surface"),
            ) {
                DrawerScreen(
                    inventoryLoader = inventoryLoader,
                    appInventoryCoordinator = inventoryCoordinator,
                    entryLauncher = entryLauncher,
                    onExternalLaunch = { externalLaunchPendingReturn = true },
                    onNavigateBack = { settleTo(target = AppSurface.Home) },
                    modifier = Modifier.nestedScroll(drawerNestedScrollConnection),
                    listState = drawerListState,
                    active = !settingsOpen &&
                        (settledSurface == AppSurface.Drawer || progress > 0f),
                    displaySettings = presentedDrawerDisplaySettings,
                    displaySettingsReady = drawerDisplaySettingsReady,
                    displaySettingsMutationEnabled = drawerDisplaySettingsMutationEnabled,
                    onChangeDisplaySettings = { candidateSettings ->
                        val currentSettingsState =
                            effectiveDrawerDisplaySettingsStore.state.value
                        if (!drawerDisplaySettingsSaving &&
                            currentSettingsState is DrawerDisplaySettingsReadState.Readable
                        ) {
                            drawerDisplaySettingsCandidate = candidateSettings
                            drawerDisplaySettingsSaving = true
                            scope.launch(
                                block = {
                                    val saved = effectiveDrawerDisplaySettingsStore.replace(
                                        settings = candidateSettings,
                                    )
                                    if (!saved) {
                                        drawerDisplaySettingsCandidate = null
                                        if (onDrawerDisplaySettingsSaveFailure != null) {
                                            onDrawerDisplaySettingsSaveFailure()
                                        } else {
                                            Toast.makeText(
                                                androidContext,
                                                R.string.drawer_unable_to_save_display_settings,
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    }
                                    drawerDisplaySettingsSaving = false
                                },
                            )
                        }
                    },
                    favoriteSelectionTarget = favoriteAddTarget?.label,
                    favoriteAvailability = favoriteAvailability,
                    onDragToFavoriteStart = { journey ->
                        homeCoordinator.startDrawerDrag(journey).also { started ->
                            if (started) {
                                drawerActivated = true
                                settleTo(target = AppSurface.Home)
                            }
                        }
                    },
                    onDragToFavoriteMove = { position ->
                        homeCoordinator.moveDrawerDrag(position)
                    },
                    onDragToFavoriteEnd = homeCoordinator::endDrawerDrag,
                    favoriteSelection = favoriteSelection,
                    favoriteMembership = favoriteMembership.orEmpty(),
                    favoriteSelectionSaving = favoriteSelectionSaving,
                    favoriteSelectionLimit = favoriteAddTarget?.remainingPlaces,
                    onToggleFavoriteSelection = { identity ->
                        val limit = favoriteAddTarget?.remainingPlaces
                        if (identity !in favoriteMembership.orEmpty() &&
                            !favoriteSelectionSaving &&
                            (identity in favoriteSelection ||
                                limit == null ||
                                favoriteSelection.size < limit)
                        ) {
                            favoriteSelection = if (identity in favoriteSelection) {
                                favoriteSelection - identity
                            } else {
                                favoriteSelection + identity
                            }
                        }
                    },
                    onCancelFavoriteSelection = ::closeFavoriteSelection,
                    onConfirmFavoriteSelection = ::confirmFavoriteSelection,
                    onLongPress = { entry ->
                        actionSheetSelection = ActionSheetSelection(
                            entry = entry,
                            source = ApplicationActionSheetSource.Drawer,
                        )
                    },
                    onOpenSettings = {
                        actionSheetSelection = null
                        settingsOpen = true
                    },
                )
            }
        }

        homeCoordinator.drawerDragJourney?.let { journey ->
            DrawerDragPreviewOverlay(
                journey = journey,
                displaySettings = presentedDrawerDisplaySettings,
                touchInWindow = homeCoordinator.drawerDragTouchPosition,
                rootOriginInWindow = rootOriginInWindow,
            )
        }

        actionSheetSelection?.let { (entry, source) ->
            // Both hosts evaluate the default-launcher state when the sheet opens.
            val isDefaultHome = remember(entry) {
                settingsPlatform.isDefaultHome()
            }
            ApplicationActionSheet(
                entry = entry,
                source = source,
                isDefaultHome = isDefaultHome,
                favoriteState = favoriteState,
                onDismiss = { actionSheetSelection = null },
                onAddFavorite = {
                    scope.launch(
                        block = {
                            if (effectiveFavoriteStore.add(identity = entry.identity)) {
                                favoriteEditor.invalidateUndo()
                            }
                        },
                    )
                    actionSheetSelection = null
                },
                onRemoveFavorite = {
                    if ((favoriteState as? FavoriteReadState.Readable)?.orderedModules != null) {
                        removeHomeFavorite(
                            identity = entry.identity,
                            offerUndo = source == ApplicationActionSheetSource.Home,
                        )
                    } else {
                        scope.launch { effectiveFavoriteStore.remove(entry.identity) }
                    }
                    actionSheetSelection = null
                },
                onEditFavorites = {
                    homeCoordinator.requestEditMode()
                    homeCoordinator.clearEditSelection()
                    actionSheetSelection = null
                },
                favoriteMutationEnabled = !favoriteEditor.isSaving,
                informationLauncher = informationLauncher,
                onInformationOpened = { inventoryRefreshPendingReturn = true },
                uninstallAvailable = source == ApplicationActionSheetSource.Home &&
                    uninstallLauncher.isAvailable(entry = entry),
                onUninstall = { uninstallLauncher.open(entry = entry) },
                onUninstallOpened = { inventoryRefreshPendingReturn = true },
                shortcuts = applicationShortcuts.takeIf {
                    shortcutOwner == entry.identity
                }.orEmpty(),
                onShortcut = { shortcut ->
                    if (shortcutController.launch(shortcut)) {
                        externalLaunchPendingReturn = true
                    }
                    actionSheetSelection = null
                },
            )
        }

        if (settingsOpen) {
            SettingsScreen(
                platform = settingsPlatform,
                licenseText = licenseText,
                thirdPartyNoticesText = thirdPartyNoticesText,
                accessibilityLockController = accessibilityLockController,
                backupController = settingsBackupController,
                bindings = quickActionBindings,
                iconShapeSettings = iconShapeSettings,
                iconShapeSaveInFlight = iconShapeSaveInFlight ||
                    iconShapeSettingsState !is IconShapeSettingsReadState.Readable,
                iconShapeSaveFailureToken = iconShapeSaveFailureToken,
                onCommitIconShapeSettings = { nextSettings ->
                    if (
                        !iconShapeSaveInFlight &&
                        settingsOpen && settingsPage == SettingsPage.IconShape &&
                        effectiveIconShapeSettingsStore.state.value is
                        IconShapeSettingsReadState.Readable
                    ) {
                        // Lock before launch so callbacks in the same frame cannot queue saves.
                        iconShapeSaveInFlight = true
                        scope.launch {
                            try {
                                if (!effectiveIconShapeSettingsStore.replace(nextSettings)) {
                                    iconShapeSaveFailureToken += 1
                                    Toast.makeText(
                                        androidContext,
                                        R.string.icon_shape_save_failure,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } finally {
                                iconShapeSaveInFlight = false
                            }
                        }
                    }
                },
                homeBottomAppBarState = homeBottomAppBarState,
                homeBottomAppBarSaveInFlight = homeBottomAppBarSaveInFlight ||
                    favoriteState !is FavoriteReadState.Readable,
                homeBottomAppBarSafeWidthDp = homeSafeWidthDp,
                onHomeBottomAppBarStateChange = { nextState ->
                    if (
                        !homeBottomAppBarSaveInFlight &&
                        favoriteState is FavoriteReadState.Readable &&
                        nextState != homeBottomAppBarState
                    ) {
                        val previousState = homeBottomAppBarState
                        homeBottomAppBarState = nextState
                        homeBottomAppBarSaveInFlight = true
                        scope.launch {
                            try {
                                val saved = effectiveFavoriteStore.updateOrderedAggregate {
                                    it.copy(homeBottomAppBar = nextState)
                                } != null
                                if (!saved) {
                                    homeBottomAppBarState = previousState
                                    Toast.makeText(
                                        androidContext,
                                        R.string.home_bottom_app_bar_save_failure,
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            } finally {
                                homeBottomAppBarSaveInFlight = false
                            }
                        }
                    }
                },
                onBindQuickAction = { slot, action ->
                    scope.launch {
                        effectiveQuickActionBindingsStore.replace(
                            bindings = quickActionBindings.withSlot(
                                slot = slot,
                                action = action,
                            ),
                        )
                    }
                },
                page = settingsPage,
                weatherEnabled = weatherEnabled,
                weatherConfigured = weatherConfigured,
                weatherConditionText = currentWeather?.conditionText,
                weatherIconSvg = currentWeather?.iconSvg,
                weatherTemperature = currentWeather?.temperatureText,
                weatherAttributions = currentWeather?.attributions.orEmpty(),
                onWeatherEnabledChange = { enabled ->
                    when {
                        !enabled -> {
                            weatherEnabled = false
                            // Keep the last successful result so turning the switch on shows
                            // it before the new request completes.
                            weatherRuntime.locationUnavailable = false
                            persistWeatherSettings()
                        }
                        !weatherConfigured -> {
                            weatherEnabled = true
                            persistWeatherSettings()
                        }
                        hasPreciseLocationPermission() -> {
                            weatherEnabled = true
                            weatherLocationDenied = false
                            persistWeatherSettings()
                            requestCurrentWeather(force = true)
                        }
                        weatherLocationDenied -> Toast.makeText(
                            androidContext,
                            R.string.weather_location_permission_denied,
                            Toast.LENGTH_SHORT,
                        ).show()
                        else -> weatherLocationPermissionLauncher.launch(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                        )
                    }
                },
                weatherApplicationLabel = (
                    inventoryState as? LaunchableInventoryState.Content
                    )?.entries?.firstOrNull { it.identity == weatherApplication }?.label,
                weatherApplicationSelectionOpen = weatherApplicationSelectionOpen,
                weatherInventoryState = inventoryState,
                onOpenWeatherApplicationSelection = {
                    weatherApplicationSelectionOpen = true
                },
                onCancelWeatherApplicationSelection = {
                    weatherApplicationSelectionOpen = false
                },
                onSelectWeatherApplication = { entry ->
                    weatherApplication = entry.identity
                    weatherApplicationSelectionOpen = false
                    persistWeatherSettings()
                },
                onRetryWeatherInventory = {
                    scope.launch { inventoryCoordinator.load(showLoading = false) }
                },
                onPageChange = { settingsPage = it },
                onBack = {
                    if (settingsPage == SettingsPage.Weather && weatherApplicationSelectionOpen) {
                        weatherApplicationSelectionOpen = false
                    } else if (settingsPage != SettingsPage.Root) {
                        weatherApplicationSelectionOpen = false
                        settingsPage = SettingsPage.Root
                    } else {
                        settingsOpen = false
                    }
                },
            )
        }
    }
}

private const val WEATHER_REFRESH_INTERVAL_MILLIS = 30L * 60L * 1_000L
private const val WEATHER_ATTEMPT_LIMIT = 3

private class InMemoryFavoriteStore : FavoriteStore {
    private val mutableState = kotlinx.coroutines.flow.MutableStateFlow<FavoriteReadState>(
        FavoriteReadState.Readable(
            aggregate = FavoriteAggregate(),
            orderedModules = emptyList(),
            orderedAggregate = OrderedFavoriteAggregate(),
        ),
    )
    override val state: kotlinx.coroutines.flow.StateFlow<FavoriteReadState> = mutableState
    override suspend fun load() = Unit
    override suspend fun add(identity: LaunchableIdentity): Boolean {
        return updateOrderedAggregate { aggregate ->
            if (identity in aggregate.identities) return@updateOrderedAggregate aggregate
            val first = aggregate.modules.firstOrNull()
            if (first?.type == OrderedFavoriteModuleType.Vertical) {
                aggregate.copy(
                    modules = listOf(first.copy(identities = first.identities + identity)) +
                        aggregate.modules.drop(1),
                )
            } else {
                aggregate.copy(
                    modules = aggregate.modules + OrderedFavoriteModule(
                        id = nextOrderedModuleId("vertical-list", aggregate.modules),
                        type = OrderedFavoriteModuleType.Vertical,
                        identities = listOf(identity),
                    ),
                )
            }
        } != null
    }
    override suspend fun remove(identity: LaunchableIdentity): Boolean =
        removeAll(setOf(identity))

    override suspend fun removeAll(identities: Set<LaunchableIdentity>): Boolean =
        updateOrderedAggregate { aggregate ->
            identities.fold(aggregate) { current, identity ->
                removeOrderedFavorite(current, identity)
            }
        } != null

    override suspend fun replaceModuleOrder(moduleIds: List<String>): Boolean {
        val current = (mutableState.value as? FavoriteReadState.Readable)
            ?.orderedAggregate ?: return false
        val modulesById = current.modules.associateBy { it.id }
        if (moduleIds.size != modulesById.size ||
            moduleIds.toSet() != modulesById.keys
        ) return false
        return updateOrderedAggregate { aggregate ->
            aggregate.copy(modules = moduleIds.map(modulesById::getValue))
        } != null
    }

    override suspend fun updateOrderedAggregate(
        transform: (OrderedFavoriteAggregate) -> OrderedFavoriteAggregate,
    ): OrderedFavoriteAggregate? {
        val current = (mutableState.value as? FavoriteReadState.Readable)
            ?.orderedAggregate ?: return null
        val updated = transform(current)
        if (!isValidOrderedFavoriteAggregate(updated)) return null
        mutableState.value = FavoriteReadState.Readable(
            aggregate = updated.toLegacyAggregate(),
            orderedModules = updated.modules,
            orderedAggregate = updated,
        )
        return updated
    }
}
