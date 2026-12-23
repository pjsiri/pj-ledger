package com.pj.ledger.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.*
import com.pj.ledger.data.preferences.*
import com.pj.ledger.ui.components.*
import com.pj.ledger.ui.theme.Wine

private enum class Page(val label: String, val icon: Glyph, val empty: String = "") {
    Overview("Overview", Glyph.Grid),
    Income("Income", Glyph.In, "Employment history and additional income will appear here."),
    Expenses("Expenses", Glyph.Out, "Recurring costs and category totals will appear here."),
    Worth("Net Worth", Glyph.Bars, "Assets, liabilities and monthly snapshots will appear here."),
    More("More", Glyph.More),
    Goals("Goals", Glyph.Flag, "Savings targets and contribution plans will appear here."),
    Debt("Debt", Glyph.Card, "Loan balances and repayment projections will appear here."),
    Scenarios("Scenarios", Glyph.Paths, "Compare proposed changes without editing your records."),
    Settings("Settings", Glyph.Settings)
}

private val tabs = listOf(Page.Overview, Page.Income, Page.Expenses, Page.Worth, Page.More)
private val extras = listOf(Page.Goals, Page.Debt, Page.Scenarios, Page.Settings)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerApp(
    settings: DisplaySettings,
    storageError: Boolean,
    toggleVisibility: () -> Unit,
    setTheme: (ThemeMode) -> Unit
) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val page = Page.valueOf(entry?.destination?.route ?: Page.Overview.name)
    fun openTab(target: Page) {
        nav.navigate(target.name) {
            popUpTo(Page.Overview.name)
            launchSingleTop = true
        }
    }

    CompositionLocalProvider(LocalAmountsHidden provides settings.hidden) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    title = { Text("PJ’s Ledger", style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = {
                        if (page in extras) {
                            IconButton(onClick = { nav.popBackStack() },
                                modifier = Modifier.semantics { contentDescription = "Back to More" }) {
                                GlyphIcon(Glyph.Back)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = toggleVisibility, modifier = Modifier.semantics {
                            contentDescription = if (settings.hidden) "Show amounts" else "Hide amounts"
                        }) { GlyphIcon(if (settings.hidden) Glyph.Mask else Glyph.Eye) }
                    }
                )
            },
            bottomBar = {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = page == tab || (tab == Page.More && page in extras),
                            onClick = { if (tab != page) openTab(tab) },
                            icon = { GlyphIcon(tab.icon) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { padding ->
            NavHost(nav, startDestination = Page.Overview.name, modifier = Modifier
                .fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                Page.entries.forEach { screen ->
                    composable(screen.name) {
                        Column(
                            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(screen.label, style = MaterialTheme.typography.headlineMedium)
                            if (storageError) Text("Display preferences unavailable. Check device storage.",
                                color = MaterialTheme.colorScheme.error)
                            when (screen) {
                                Page.Overview -> Overview(::openTab)
                                Page.More -> Menu(extras) { nav.navigate(it.name) { launchSingleTop = true } }
                                Page.Settings -> Appearance(settings.theme, setTheme)
                                else -> Panel {
                                    Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        GlyphIcon(screen.icon)
                                        Text(screen.empty, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
        Column(content = content)
    }
}

@Composable
private fun Overview(open: (Page) -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), color = Wine, contentColor = Color.White) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Total net income", style = MaterialTheme.typography.titleMedium)
            Amount(null, MaterialTheme.typography.displaySmall)
            HorizontalDivider(color = Color.White.copy(alpha = 0.25f))
            Text("Monthly average · NZD", style = MaterialTheme.typography.bodyMedium)
        }
    }
    Text("Monthly cash flow", style = MaterialTheme.typography.titleMedium)
    Panel {
        listOf("Total expenses", "Net savings").forEachIndexed { index, name ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 18.dp))
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f))
                Amount(null, MaterialTheme.typography.titleMedium)
            }
        }
    }
    Text("Your accounts", style = MaterialTheme.typography.titleMedium)
    Menu(listOf(Page.Income, Page.Expenses, Page.Worth), open)
}

@Composable
private fun Menu(items: List<Page>, open: (Page) -> Unit) {
    Panel {
        items.forEachIndexed { index, item ->
            if (index > 0) HorizontalDivider(Modifier.padding(start = 66.dp))
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { open(item) }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                val colors = MaterialTheme.colorScheme
                val accent = when (item) {
                    Page.Income, Page.Goals -> colors.secondary
                    Page.Expenses, Page.Debt -> colors.tertiary
                    else -> colors.primary
                }
                Surface(shape = RoundedCornerShape(12.dp), color = accent.copy(alpha = 0.10f), contentColor = accent) {
                    Box(Modifier.padding(7.dp)) { GlyphIcon(item.icon) }
                }
                Text(item.label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                GlyphIcon(Glyph.Next)
            }
        }
    }
}

@Composable
private fun Appearance(theme: ThemeMode, setTheme: (ThemeMode) -> Unit) {
    Text("Appearance", style = MaterialTheme.typography.titleMedium)
    Panel {
        Column(Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { mode ->
                Row(Modifier.fillMaxWidth().selectable(theme == mode, role = Role.RadioButton,
                    onClick = { setTheme(mode) }).padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(mode.label, Modifier.weight(1f))
                    RadioButton(selected = theme == mode, onClick = null)
                }
            }
        }
    }
    Text("Use the eye button on any screen to hide or show amounts. Your choice is saved on this device.",
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
