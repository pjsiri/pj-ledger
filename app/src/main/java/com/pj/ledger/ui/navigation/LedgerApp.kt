package com.pj.ledger.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.*
import com.pj.ledger.data.preferences.*
import com.pj.ledger.ui.components.*

private enum class Page(val label: String, val icon: Glyph) {
    Overview("Overview", Glyph.Grid),
    Income("Income", Glyph.In),
    Expenses("Expenses", Glyph.Out),
    Worth("Net Worth", Glyph.Bars),
    More("More", Glyph.More),
    Goals("Goals", Glyph.Flag),
    Investments("Investments", Glyph.Bars),
    Debt("Debt", Glyph.Card),
    Scenarios("Scenarios", Glyph.Paths),
    Settings("Settings", Glyph.Settings)
}

private val tabs = listOf(Page.Overview, Page.Income, Page.Expenses, Page.Worth, Page.More)
private val shortLabels = mapOf(
    Page.Overview to "Home", Page.Expenses to "Costs", Page.Worth to "Worth"
)

private val extras = listOf(Page.Goals, Page.Investments, Page.Debt, Page.Scenarios, Page.Settings)

@Composable
fun LedgerApp(
    settings: DisplaySettings,
    storageError: Boolean,
    toggleVisibility: () -> Unit,
    setTheme: (ThemeMode) -> Unit,
    security: @Composable () -> Unit = {}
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

    val selections = remember { ChartSelections() }
    CompositionLocalProvider(LocalAmountsHidden provides settings.hidden, LocalChartSelections provides selections) {
        Scaffold(
            modifier = Modifier.dismissChartsOnTap(selections),
            bottomBar = {
                NavigationBar {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = page == tab || (tab == Page.More && page in extras),
                            onClick = { if (tab != page) openTab(tab) },
                            icon = { GlyphIcon(tab.icon) },
                            label = { TabLabel(tab) }
                        )
                    }
                }
            }
        ) { padding ->
            NavHost(nav, startDestination = Page.Overview.name,
                enterTransition = { fadeIn(tween(160)) },
                exitTransition = { fadeOut(tween(100)) },
                modifier = Modifier
                .fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                Page.entries.forEach { screen ->
                    composable(screen.name) {
                        val scroll = rememberScrollState()
                        Column(Modifier.fillMaxSize()) {
                            PageHeader(screen, scroll, settings.hidden, toggleVisibility) { nav.popBackStack() }
                            PageContent(scroll) {
                                if (storageError) Text("Display preferences unavailable. Check device storage.",
                                    color = MaterialTheme.colorScheme.error)
                                when (screen) {
                                    Page.Overview -> com.pj.ledger.ui.overview.OverviewScreen(
                                        openInvestments = { nav.navigate(Page.Investments.name) },
                                        openWorth = { openTab(Page.Worth) },
                                        openIncome = { openTab(Page.Income) },
                                        openGoals = { openTab(Page.More); nav.navigate(Page.Goals.name) },
                                        openDebt = { openTab(Page.More); nav.navigate(Page.Debt.name) }
                                    )
                                    Page.Income -> com.pj.ledger.ui.income.IncomeScreen()
                                    Page.Expenses -> com.pj.ledger.ui.expenses.ExpensesScreen()
                                    Page.Worth -> com.pj.ledger.ui.networth.NetWorthScreen {
                                        openTab(Page.More)
                                        nav.navigate(Page.Debt.name)
                                    }
                                    Page.Goals -> com.pj.ledger.ui.goals.GoalsScreen(openInvestments = { nav.navigate(Page.Investments.name) })
                                    Page.Investments -> com.pj.ledger.ui.networth.InvestmentScreen()
                                    Page.Debt -> com.pj.ledger.ui.debt.DebtScreen { openTab(Page.Income) }
                                    Page.More -> Menu(extras) { nav.navigate(it.name) { launchSingleTop = true } }
                                    Page.Settings -> {
                                        Appearance(settings.theme, setTheme)
                                        security()
                                    }
                                    Page.Scenarios -> com.pj.ledger.ui.scenarios.ScenariosScreen()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private const val COLLAPSE_DP = 20

@Composable
private fun collapseFraction(scroll: ScrollState): Float {
    val limit = with(LocalDensity.current) { COLLAPSE_DP.dp.toPx() }
    val progress by remember(scroll, limit) {
        derivedStateOf { (scroll.value / limit).coerceIn(0f, 1f) }
    }
    return progress
}

@Composable
private fun PageHeader(
    page: Page, scroll: ScrollState, hidden: Boolean,
    toggleVisibility: () -> Unit, back: () -> Unit
) {
    val fraction = collapseFraction(scroll)
    val home = page == Page.Overview
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth()
        .background(androidx.compose.ui.graphics.lerp(colors.background, colors.surface, fraction))
        .heightIn(min = (76 - COLLAPSE_DP * fraction).dp)
        .padding(start = if (page in extras) 4.dp else 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (page in extras) {
            IconButton(onClick = back, modifier = Modifier.semantics {
                contentDescription = if (page == Page.Investments) "Back" else "Back to More"
            }) { GlyphIcon(Glyph.Back) }
        }
        if (home) {
            LedgerMark((38 - 8 * fraction).dp)
            Spacer(Modifier.width(10.dp))
        }
        val size = if (home) 24f else 28f
        Text(when (page) {
            Page.Overview -> "PJ’s Ledger"
            Page.Goals -> "Savings goals"
            else -> page.label
        }, Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineSmall,
            fontSize = (size - (size - 20) * fraction).sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = toggleVisibility, modifier = Modifier.semantics {
            contentDescription = if (hidden) "Show amounts" else "Hide amounts"
        }) { GlyphIcon(if (hidden) Glyph.Mask else Glyph.Eye) }
    }
}

@Composable
private fun PageContent(scroll: ScrollState, content: @Composable ColumnScope.() -> Unit) {
    // Keep the scroll range stable as the header gives space back to the page.
    val collapse = COLLAPSE_DP.dp * collapseFraction(scroll)
    Column(Modifier.fillMaxSize().verticalScroll(scroll)
        .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp + collapse),
        verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
}

@Composable
private fun TabLabel(tab: Page) {
    val style = LocalTextStyle.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints {
        val width = measurer.measure(tab.label, style, maxLines = 1).size.width
        val label = if (width > constraints.maxWidth) shortLabels[tab] ?: tab.label else tab.label
        val semantics = if (label == tab.label) Modifier else Modifier.semantics {
            contentDescription = tab.label
        }
        Text(label, semantics, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
