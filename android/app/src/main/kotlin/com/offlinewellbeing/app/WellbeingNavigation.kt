package com.offlinewellbeing.app

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.offlinewellbeing.features.AppDetailScreen
import com.offlinewellbeing.features.AppsScreen
import com.offlinewellbeing.features.InsightsScreen
import com.offlinewellbeing.features.NightScreen
import com.offlinewellbeing.features.OverviewScreen
import com.offlinewellbeing.features.SettingsScreen
import com.offlinewellbeing.features.SleepScreen
import com.offlinewellbeing.features.TimelineScreen
import com.offlinewellbeing.features.WellbeingViewModel
import com.offlinewellbeing.ui.rememberFormat
import java.time.LocalDate
import com.offlinewellbeing.ui.R as UiR

private enum class Section(val route: String, val label: Int, val icon: Int) {
    OVERVIEW("overview", R.string.section_overview, UiR.drawable.ic_overview),
    SLEEP("sleep", R.string.section_sleep, UiR.drawable.ic_sleep),
    APPS("apps", R.string.section_apps, UiR.drawable.ic_apps),
    TIMELINE("timeline", R.string.section_timeline, UiR.drawable.ic_timeline),
    INSIGHTS("insights", R.string.section_insights, UiR.drawable.ic_insights),
}

/** A bottom bar on phones and a side rail on larger screens. */
@Composable
fun WellbeingNavigation(model: WellbeingViewModel) {
    val controller = rememberNavController()
    val entry by controller.currentBackStackEntryAsState()
    val labels by model.labels.collectAsStateWithLifecycle()
    val format = rememberFormat()
    val route = entry?.destination?.route
    // Detail screens belong to the section they were opened from.
    val current = Section.entries.firstOrNull { route?.substringBefore('/') == it.route }
        ?: Section.entries.firstOrNull { controller.previousBackStackEntry?.destination?.route == it.route }
        ?: Section.OVERVIEW

    val openNight = { date: LocalDate -> controller.navigate("night/$date") }
    val openApp = { app: String, date: LocalDate -> controller.navigate("app/$app/$date") }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Section.entries.forEach { section ->
                item(
                    selected = current == section,
                    onClick = {
                        controller.navigate(section.route) {
                            popUpTo(controller.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = { Icon(painterResource(section.icon), contentDescription = null) },
                    label = { Text(stringResource(section.label)) },
                )
            }
        },
    ) {
        NavHost(controller, startDestination = Section.OVERVIEW.route) {
            Section.entries.forEach { section ->
                composable(section.route) {
                    Page(stringResource(section.label), onSettings = { controller.navigate("settings") }) { padding ->
                        when (section) {
                            Section.OVERVIEW -> OverviewScreen(model, padding, openNight, openApp)
                            Section.SLEEP -> SleepScreen(model, padding, openNight)
                            Section.APPS -> AppsScreen(model, padding, openApp)
                            Section.TIMELINE -> TimelineScreen(model, padding)
                            Section.INSIGHTS -> InsightsScreen(model, padding)
                        }
                    }
                }
            }
            composable("night/{date}") {
                val date = LocalDate.parse(it.arguments!!.getString("date"))
                Page(format.day(date), onBack = { controller.popBackStack() }) { padding -> NightScreen(model, date, padding) }
            }
            composable("app/{app}/{date}") {
                val app = it.arguments!!.getString("app")!!
                val date = LocalDate.parse(it.arguments!!.getString("date"))
                Page(labels[app] ?: app, onBack = { controller.popBackStack() }) { padding -> AppDetailScreen(model, app, date, padding) }
            }
            composable("settings") {
                Page(stringResource(R.string.settings), onBack = { controller.popBackStack() }) { padding ->
                    SettingsScreen(model, BuildConfig.VERSION_NAME, padding)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) { Icon(painterResource(UiR.drawable.ic_back), stringResource(R.string.back)) }
                    }
                },
                actions = {
                    if (onSettings != null) {
                        IconButton(onClick = onSettings) {
                            Icon(painterResource(UiR.drawable.ic_settings), stringResource(R.string.settings))
                        }
                    }
                },
            )
        },
        content = content,
    )
}
