package app.nightsky.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import app.nightsky.R
import app.nightsky.core.Gate
import app.nightsky.quiet.NotifyScreen

enum class Tab(val label: Int, val dots: List<String>) {
    TODAY(R.string.tab_today, listOf("00100", "01010", "10101", "01010", "00100")),
    LOOK(R.string.tab_look, listOf("01110", "11100", "11000", "11100", "01110")),
    APPS(R.string.tab_apps, listOf("11011", "11011", "00000", "11011", "11011")),
    RULES(R.string.tab_rules, listOf("11111", "01110", "00100", "01110", "11111")),
    ALERTS(R.string.tab_alerts, listOf("00100", "01110", "01110", "11111", "00100")),
}

@Composable
fun Home(gate: Gate, resumes: Int, tab: Tab, icons: Boolean, go: (Tab, Boolean) -> Unit) {
    val rev by gate.settings.rev.collectAsState()
    // Settings change through rev; permissions and pauses change while the app is away.
    val tick = rev * 1_000_000 + resumes
    val saved = rememberSaveableStateHolder()
    BackHandler(icons || tab != Tab.TODAY) { go(if (icons) Tab.LOOK else Tab.TODAY, false) }
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = Color.Black) {
                Tab.entries.forEach { t ->
                    val selected = t == tab
                    NavigationBarItem(
                        selected, onClick = { go(t, false) },
                        icon = { DotIcon(t.dots, if (selected) Color.White else Soft) },
                        label = { Text(stringResource(t.label), maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(selectedTextColor = Color.White, unselectedTextColor = Soft),
                    )
                }
            }
        },
    ) { inset ->
        Box(Modifier.fillMaxSize().padding(inset).consumeWindowInsets(inset).imePadding()) {
            saved.SaveableStateProvider(if (icons) "icons" else tab.name) {
                when {
                    icons -> IconsPage { go(Tab.LOOK, false) }
                    tab == Tab.TODAY -> TodayPage(gate, tick)
                    tab == Tab.LOOK -> LookPage(gate, tick) { go(Tab.LOOK, true) }
                    tab == Tab.APPS -> AppsPage(gate, tick, resumes)
                    tab == Tab.RULES -> RulesPage(gate, tick)
                    else -> NotifyScreen(Modifier.fillMaxSize())
                }
            }
        }
    }
}
