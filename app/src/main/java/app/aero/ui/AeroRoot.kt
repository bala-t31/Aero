package app.aero.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import app.aero.AppContainer
import app.aero.R
import app.aero.data.Place
import app.aero.ui.components.AmbientBackground
import app.aero.ui.components.GlassTabBar
import app.aero.ui.components.TabItem
import app.aero.ui.screens.AirSheet
import app.aero.ui.screens.DaySheet
import app.aero.ui.screens.DiaryScreen
import app.aero.ui.screens.ForecastScreen
import app.aero.ui.screens.MapScreen
import app.aero.ui.screens.NowScreen
import app.aero.ui.screens.Onboarding
import app.aero.ui.screens.PlacesSheet
import app.aero.ui.screens.SettingsScreen
import app.aero.ui.screens.StandbyScreen
import app.aero.ui.screens.UpdateDialog
import app.aero.ui.theme.Aero
import app.aero.ui.theme.AeroMotion
import app.aero.update.UpdateState
import app.aero.util.rememberHaptics
import app.aero.widget.AeroWidgets
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Whether the status bar should use light icons (true over the sky, false on light pages). */
object SystemBars {
    val lightIcons = androidx.compose.runtime.mutableStateOf(true)
}

private val Tabs = listOf(
    TabItem("Now", R.drawable.ic_tab_now),
    TabItem("10-Day", R.drawable.ic_today),
    TabItem("Radar", R.drawable.ic_map),
    TabItem("Diary", R.drawable.ic_diary),
)

@Composable
fun AeroRoot(container: AppContainer) {
    val c = Aero.colors
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    val settings by container.settings.settings.collectAsStateWithLifecycle()
    val saved by container.places.saved.collectAsStateWithLifecycle()
    val current by container.places.current.collectAsStateWithLifecycle()
    val updateState by container.updater.state.collectAsStateWithLifecycle()
    val places: List<Place> = remember(saved, current, settings.useLocation) {
        listOfNotNull(current.takeIf { settings.useLocation }) + saved
    }

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showPlaces by rememberSaveable { mutableStateOf(false) }
    var placesFocus by remember { mutableStateOf(false) }
    var showStandby by rememberSaveable { mutableStateOf(false) }
    var openDay by remember { mutableStateOf<Pair<String, LocalDate>?>(null) }
    var openAir by remember { mutableStateOf<String?>(null) }

    val pager = rememberPagerState { places.size.coerceAtLeast(1) }
    val selected = pager.currentPage.coerceIn(0, (places.size - 1).coerceAtLeast(0))
    LaunchedEffect(places.size) {
        if (pager.currentPage >= places.size && places.isNotEmpty()) pager.scrollToPage(places.size - 1)
    }
    var lastPage by remember { mutableIntStateOf(0) }
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage != lastPage) { haptics.tick(); lastPage = pager.currentPage }
    }

    // While visible: re-locate, refresh what's on screen, keep widgets in step.
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch {
                runCatching { container.refreshPrimary() }
                runCatching { AeroWidgets.refreshAll(container.appContext) }
            }
            while (true) {
                delay(10 * 60_000L)
                runCatching { container.refreshPrimary() }
            }
        }
    }

    if (!settings.onboarded || places.isEmpty()) {
        if (showPlaces) {
            PlacesSheet(container, settings, places, autoFocus = true, onOpen = { showPlaces = false }, onBack = { showPlaces = false })
            if (places.isNotEmpty()) LaunchedEffect(Unit) {
                container.settings.update { it.copy(onboarded = true) }
                showPlaces = false
            }
        } else {
            Onboarding(
                container,
                onChooseCity = { placesFocus = true; showPlaces = true },
                onDone = { container.settings.update { it.copy(onboarded = true) } },
            )
        }
        return
    }

    val overSky = showStandby || (tab == 0 && !showSettings && !showPlaces && openDay == null && openAir == null)
    androidx.compose.runtime.SideEffect { SystemBars.lightIcons.value = c.isDark || overSky }

    BackHandler(enabled = showStandby) { showStandby = false }
    BackHandler(enabled = !showStandby && (openDay != null || openAir != null)) { openDay = null; openAir = null }
    BackHandler(enabled = !showStandby && openDay == null && openAir == null && (showSettings || showPlaces)) { showSettings = false; showPlaces = false }
    BackHandler(enabled = !showStandby && openDay == null && openAir == null && !showSettings && !showPlaces && tab != 0) { tab = 0 }

    AmbientBackground(glow = c.accent, modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(220, delayMillis = 40)) + scaleIn(AeroMotion.smooth(), initialScale = 0.985f)) togetherWith fadeOut(tween(110))
            },
            label = "tabs",
        ) { page ->
            when (page) {
                0 -> NowScreen(
                    container = container, settings = settings, places = places, pager = pager,
                    update = updateState,
                    onUpdate = {
                        haptics.confirm()
                        if (updateState is UpdateState.Ready) container.updater.install() else container.updater.download()
                    },
                    onSettings = { showSettings = true },
                    onPlaces = { placesFocus = false; showPlaces = true },
                    onStandby = { showStandby = true },
                    onDay = { p, d -> openDay = p.id to d },
                    onAir = { p -> openAir = p.id },
                    onForecast = { tab = 1 },
                    onDiary = { tab = 3 },
                )
                1 -> ForecastScreen(container, settings, places, selected, onSelect = { scope.launch { pager.scrollToPage(it) } }) { p, d -> openDay = p.id to d }
                2 -> MapScreen(container, settings, places.getOrNull(selected))
                else -> DiaryScreen(container, settings, places, selected, onSelect = { scope.launch { pager.scrollToPage(it) } })
            }
        }

        GlassTabBar(
            tabs = Tabs,
            selected = tab,
            onSelect = { tab = it },
            sideIcon = R.drawable.ic_list,
            onSide = { placesFocus = false; showPlaces = true },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )

        Overlay(showPlaces) {
            PlacesSheet(
                container, settings, places, autoFocus = placesFocus,
                onOpen = { i ->
                    showPlaces = false
                    tab = 0
                    scope.launch { pager.scrollToPage(i) }
                },
                onBack = { showPlaces = false },
            )
        }
        Overlay(showSettings) {
            SettingsScreen(container, settings, onChange = { container.settings.update(it) }, onBack = { showSettings = false })
        }

        val weather by container.weather.data.collectAsStateWithLifecycle()
        val dayValue = openDay
        val lastDay = remember { mutableStateOf<Pair<String, LocalDate>?>(null) }
        if (dayValue != null) lastDay.value = dayValue
        Overlay(dayValue != null) {
            lastDay.value?.let { (pid, d) ->
                val p = places.firstOrNull { it.id == pid }
                if (p != null) DaySheet(weather[pid], p, d, settings) { openDay = null }
            }
        }
        val airValue = openAir
        val lastAir = remember { mutableStateOf<String?>(null) }
        if (airValue != null) lastAir.value = airValue
        Overlay(airValue != null) {
            lastAir.value?.let { pid ->
                val p = places.firstOrNull { it.id == pid }
                if (p != null) AirSheet(weather[pid], p, settings) { openAir = null }
            }
        }

        AnimatedVisibility(showStandby, enter = fadeIn(tween(400)), exit = fadeOut(tween(250))) {
            val p = places.getOrNull(selected)
            StandbyScreen(p, p?.let { weather[it.id] }, settings) { showStandby = false }
        }

        // In-app update pop-up (once per version; the Now banner stays until updated).
        val available = (updateState as? UpdateState.Available)?.update
        var popupHidden by remember(available?.version) {
            mutableStateOf(available == null || container.updater.popupDismissed(available.version))
        }
        AnimatedVisibility(
            visible = available != null && !popupHidden,
            enter = fadeIn(tween(220)) + scaleIn(AeroMotion.lively(), initialScale = 0.9f),
            exit = fadeOut(tween(160)),
        ) {
            val shown = remember { mutableStateOf(available) }
            if (available != null) shown.value = available
            shown.value?.let { u ->
                UpdateDialog(
                    update = u,
                    onUpdate = {
                        popupHidden = true
                        container.updater.download()
                    },
                    onLater = {
                        popupHidden = true
                        container.updater.dismissPopup(u.version)
                    },
                )
            }
        }
    }
}

@Composable
private fun Overlay(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInHorizontally(AeroMotion.snappy<IntOffset>()) { it } + fadeIn(tween(200)),
        exit = slideOutHorizontally(AeroMotion.snappy<IntOffset>()) { it } + fadeOut(tween(180)),
    ) {
        Box(Modifier.fillMaxSize()) { content() }
    }
}
