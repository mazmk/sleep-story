package com.mazmk.sleepstory

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.mazmk.sleepstory.features.AppDetailScreen
import com.mazmk.sleepstory.features.AppsScreen
import com.mazmk.sleepstory.features.InsightsScreen
import com.mazmk.sleepstory.features.NightScreen
import com.mazmk.sleepstory.features.OverviewScreen
import com.mazmk.sleepstory.features.SettingsScreen
import com.mazmk.sleepstory.features.SleepScreen
import com.mazmk.sleepstory.features.TimelineScreen
import com.mazmk.sleepstory.features.WellbeingViewModel
import com.mazmk.sleepstory.ui.rememberFormat
import java.time.LocalDate
import com.mazmk.sleepstory.ui.R as UiR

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
                    label = { SectionLabel(stringResource(section.label)) },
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

/** Five labels share the width of a phone, so very large text would break them in the middle of a word. */
@Composable
private fun SectionLabel(text: String) {
    val style = LocalTextStyle.current
    val scale = (MAX_LABEL_SCALE / LocalDensity.current.fontScale).coerceAtMost(1f)
    Text(text, style = style.copy(fontSize = style.fontSize * scale), maxLines = 1, softWrap = false)
}

private const val MAX_LABEL_SCALE = 1.15f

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
                title = {
                    // A section's name can be large; dates and app names need the room.
                    val style = with(MaterialTheme.typography) { if (onBack == null) headlineMedium else titleLarge }
                    Text(title, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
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
