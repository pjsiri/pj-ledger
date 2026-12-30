package com.pj.ledger.ui.navigation

import androidx.compose.animation.core.tween
import kotlinx.coroutines.launch
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ScrollState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.pj.ledger.ui.settings.*
import com.pj.ledger.ui.theme.LocalLedgerColors
import com.pj.ledger.ui.theme.palette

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
    Settings("Settings", Glyph.Settings),
    Backups("Backup & Recovery", Glyph.Cloud),
    Local("Local storage", Glyph.Archive),
    Drive("Google Drive", Glyph.Cloud)
}

private val tabs = listOf(Page.Overview, Page.Income, Page.Expenses, Page.Worth, Page.More)
private val shortLabels = mapOf(
    Page.Overview to "Home", Page.Expenses to "Costs", Page.Worth to "Worth"
)

private val planning = listOf(Page.Goals, Page.Investments, Page.Debt, Page.Scenarios)
private val management = listOf(Page.Backups, Page.Settings)
private val secondary = planning + management + listOf(Page.Local, Page.Drive)

@Composable
internal fun LedgerApp(
    settings: DisplaySettings,
    storageError: Boolean,
    toggleVisibility: () -> Unit,
    setTheme: (ThemeMode) -> Unit,
    setAccent: (AccentTheme) -> Unit = {},
    recovery: RecoveryViewModel? = null,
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

    var incomeTab by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    val positions = tabs.associateWith { rememberScrollState() }
    val scope = rememberCoroutineScope()
    fun openIncome(index: Int) {
        incomeTab = index
        scope.launch { positions.getValue(Page.Income).scrollTo(0) }
        openTab(Page.Income)
    }
    val selections = remember { ChartSelections() }
    CompositionLocalProvider(LocalAmountsHidden provides settings.hidden, LocalChartSelections provides selections) {
        Scaffold(
            modifier = Modifier.dismissChartsOnTap(selections),
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            selected = page == tab || (tab == Page.More && page in secondary),
                            onClick = { if (tab != page) openTab(tab) },
                            icon = { GlyphIcon(tab.icon) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.secondary,
                                selectedTextColor = MaterialTheme.colorScheme.secondary,
                                indicatorColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                            ),
                            label = { TabLabel(tab) }
                        )
                    }
                }
            }
        ) { padding ->
            NavHost(nav, startDestination = Page.Overview.name,
                enterTransition = { fadeIn(tween(160)) },
                exitTransition = { fadeOut(tween(100)) },
                predictivePopEnterTransition = { fadeIn(tween(160)) },
                predictivePopExitTransition = { fadeOut(tween(100)) },
                modifier = Modifier
                .fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                Page.entries.forEach { screen ->
                    composable(screen.name) {
                        val scroll = positions[screen] ?: rememberScrollState()
                        Column(Modifier.fillMaxSize()) {
                            if (screen != Page.More) PageHeader(screen, scroll, settings.hidden, toggleVisibility) { nav.popBackStack() }
                            PageContent(scroll, screen == Page.More) {
                                if (storageError) Text("Display preferences unavailable. Check device storage.",
                                    color = MaterialTheme.colorScheme.error)
                                when (screen) {
                                    Page.Overview -> com.pj.ledger.ui.overview.OverviewScreen(
                                        openInvestments = { nav.navigate(Page.Investments.name) },
                                        openWorth = { openTab(Page.Worth) },
                                        openIncome = { openIncome(0) },
                                        openCareer = { openIncome(1) },
                                        openGoals = { openTab(Page.More); nav.navigate(Page.Goals.name) },
                                        openDebt = { openTab(Page.More); nav.navigate(Page.Debt.name) }
                                    )
                                    Page.Income -> com.pj.ledger.ui.income.IncomeScreen(incomeTab) { incomeTab = it }
                                    Page.Expenses -> com.pj.ledger.ui.expenses.ExpensesScreen()
                                    Page.Worth -> com.pj.ledger.ui.networth.NetWorthScreen {
                                        openTab(Page.More)
                                        nav.navigate(Page.Debt.name)
                                    }
                                    Page.Goals -> com.pj.ledger.ui.goals.GoalsScreen(openInvestments = { nav.navigate(Page.Investments.name) })
                                    Page.Investments -> com.pj.ledger.ui.networth.InvestmentScreen()
                                    Page.Debt -> com.pj.ledger.ui.debt.DebtScreen { openIncome(0) }
                                    Page.More -> {
                                        if (!settings.hidden) com.pj.ledger.ui.settings.ProfileHeader(settings) {
                                            nav.navigate(Page.Settings.name) { launchSingleTop = true }
                                        }
                                        fun open(item: Page) {
                                            nav.navigate(item.name) { launchSingleTop = true }
                                        }
                                        Menu(planning, ::open)
                                        Menu(management, ::open)
                                    }
                                    Page.Settings -> {
                                        Appearance(settings.theme, setTheme, settings.accent, setAccent)
                                        security()
                                    }
                                    Page.Backups, Page.Local, Page.Drive -> {
                                        if (settings.hidden) Text("Show amounts to manage financial files.")
                                        else if (recovery != null) {
                                            val state by recovery.backupState.collectAsState()
                                            val destination = when (screen) {
                                                Page.Local -> BackupPage.Local
                                                Page.Drive -> BackupPage.Drive
                                                else -> BackupPage.Hub
                                            }
                                            BackupScreen(recovery, state, settings.lastBackup, destination,
                                                openLocal = { nav.navigate(Page.Local.name) { launchSingleTop = true } },
                                                openDrive = { nav.navigate(Page.Drive.name) { launchSingleTop = true } }
                                            )
                                        }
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

private const val COLLAPSE_DP = 10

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
        .heightIn(min = (58 - COLLAPSE_DP * fraction).dp)
        .padding(start = if (page in secondary) 4.dp else 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (page in secondary) {
            IconButton(onClick = back, modifier = Modifier.semantics {
                contentDescription = when (page) {
                    Page.Local, Page.Drive -> "Back to backups"
                    Page.Investments -> "Back"
                    else -> "Back to More"
                }
            }) { GlyphIcon(Glyph.Back) }
        }
        if (home) {
            LedgerMark((38 - 8 * fraction).dp)
            Spacer(Modifier.width(10.dp))
        }
        val size = MaterialTheme.typography.headlineMedium.fontSize.value
        Text(when (page) {
            Page.Overview -> "PJ’s Ledger"
            Page.Goals -> "Savings goals"
            else -> page.label
        }, Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            fontSize = (size - (size - 20) * fraction).sp,
            fontWeight = FontWeight.SemiBold, maxLines = if (page == Page.Backups) 2 else 1, overflow = TextOverflow.Ellipsis)
        IconButton(onClick = toggleVisibility, modifier = Modifier.semantics {
            contentDescription = if (hidden) "Show amounts" else "Hide amounts"
        }) { GlyphIcon(if (hidden) Glyph.Mask else Glyph.Eye) }
    }
}

@Composable
private fun PageContent(scroll: ScrollState, profilePage: Boolean, content: @Composable ColumnScope.() -> Unit) {
    // Keep the scroll range stable as the header gives space back to the page.
    val collapse = if (profilePage) 0.dp else COLLAPSE_DP.dp * collapseFraction(scroll)
    Column(Modifier.fillMaxSize().verticalScroll(scroll)
        .padding(start = 16.dp, end = 16.dp, top = if (profilePage) 12.dp else 2.dp, bottom = 16.dp + collapse),
        verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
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
                    Page.Backups -> AccentTheme.Blue.palette().primary(LocalLedgerColors.current.isDark)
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
private fun Appearance(
    theme: ThemeMode,
    setTheme: (ThemeMode) -> Unit,
    accent: AccentTheme,
    setAccent: (AccentTheme) -> Unit
) {
    Text("Appearance", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        ThemeMode.entries.forEachIndexed { index, mode ->
            SegmentedButton(
                selected = theme == mode,
                onClick = { setTheme(mode) },
                shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                icon = {}
            ) { Text(if (mode == ThemeMode.System) "System" else mode.label) }
        }
    }
    AccentPicker(accent, setAccent)
}

@Composable
private fun AccentPicker(accent: AccentTheme, setAccent: (AccentTheme) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isDark = LocalLedgerColors.current.isDark
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(
            Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Accent colour",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant
                )
                TextButton(
                    onClick = { setAccent(AccentTheme.Default) },
                    enabled = accent != AccentTheme.Default,
                    modifier = Modifier.semantics { contentDescription = "Reset accent colour to default" }
                ) { Text("Reset") }
            }
            FlowRow(
                Modifier.fillMaxWidth().padding(end = 8.dp).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AccentTheme.entries.forEach { option ->
                    val selected = accent == option
                    val palette = option.palette()
                    val swatch = palette.primary(isDark)
                    val checkColor = if (isDark) palette.darkOnPrimary else palette.lightOnPrimary
                    Surface(
                        shape = RoundedCornerShape(100),
                        color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
                        contentColor = if (selected) colors.onSecondaryContainer else colors.onSurface,
                        border = BorderStroke(
                            if (selected) 1.5.dp else 1.dp,
                            if (selected) colors.primary else colors.outlineVariant
                        ),
                        modifier = Modifier
                            .heightIn(min = 44.dp)
                            .selectable(
                                selected = selected,
                                role = Role.RadioButton,
                                onClick = { setAccent(option) }
                            )
                            .semantics { contentDescription = "${option.label} accent" }
                    ) {
                        Row(
                            Modifier.padding(start = 10.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                Modifier
                                    .size(20.dp)
                                    .background(swatch, CircleShape)
                                    .border(1.dp, colors.onSurface.copy(alpha = 0.14f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Canvas(Modifier.size(12.dp)) {
                                        val path = Path().apply {
                                            moveTo(size.width * 0.18f, size.height * 0.52f)
                                            lineTo(size.width * 0.42f, size.height * 0.76f)
                                            lineTo(size.width * 0.84f, size.height * 0.26f)
                                        }
                                        drawPath(
                                            path,
                                            checkColor,
                                            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                        )
                                    }
                                }
                            }
                            Text(
                                option.label,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
