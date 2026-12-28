package com.ledger.kakeibo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.data.LedgerRepository
import com.ledger.kakeibo.model.*
import com.ledger.kakeibo.ui.components.CommandSheet
import com.ledger.kakeibo.ui.components.DaySheet
import com.ledger.kakeibo.ui.components.EntrySheet
import com.ledger.kakeibo.ui.components.RecurringSheet
import com.ledger.kakeibo.ui.screens.*
import com.ledger.kakeibo.ui.theme.EditorialFamily
import com.ledger.kakeibo.ui.theme.LedgerTheme
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import com.ledger.kakeibo.ui.theme.NumFamily
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private data class NavTab(val label: String, val icon: ImageVector)

@Composable
fun LedgerApp(repository: LedgerRepository) {
    var state by remember { mutableStateOf(repository.load()) }
    var activeTab by remember { mutableIntStateOf(0) }
    var ym by remember { mutableStateOf(YearMonth.now()) }
    var selectedDay by remember { mutableStateOf(LocalDate.now()) }

    var searchQuery by remember { mutableStateOf("") }
    var pillarFilter by remember { mutableStateOf<Pillar?>(null) }
    var incomeOnly by remember { mutableStateOf(false) }

    var showCmdSheet by remember { mutableStateOf(false) }
    var showEntrySheet by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<Transaction?>(null) }
    var entryDefaultDate by remember { mutableStateOf(LocalDate.now()) }
    var showDaySheet by remember { mutableStateOf<LocalDate?>(null) }
    var showRecSheet by remember { mutableStateOf(false) }
    var editingRec by remember { mutableStateOf<RecurringRule?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    fun commit(newState: AppState) {
        state = newState
        repository.save(newState)
    }

    fun toast(msg: String, undoAction: (() -> Unit)? = null) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val res = snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = if (undoAction != null) "Undo" else null,
                duration = if (undoAction != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (res == SnackbarResult.ActionPerformed && undoAction != null) {
                undoAction()
            }
        }
    }

    LedgerTheme(themeMode = state.themeOption) {
        val p = LocalLedgerPalette.current
        val dueCount = state.dueRecurringCount()
        val tabs = listOf(
            NavTab("Cashbook", Icons.Default.Home),
            NavTab("Calendar", Icons.Default.DateRange),
            NavTab("Pillars", Icons.Default.List),
            NavTab("Recurring", Icons.Default.Refresh),
            NavTab("Data", Icons.Default.Settings)
        )

        Scaffold(
            containerColor = p.bg,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        containerColor = p.surface,
                        contentColor = p.ink,
                        actionColor = p.ink,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(1.dp, p.border, RoundedCornerShape(10.dp))
                    )
                }
            },
            topBar = {
                Column(modifier = Modifier.fillMaxWidth().background(p.bg).statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.clickable { activeTab = 0; ym = YearMonth.now() }
                        ) {
                            Text("ledger", fontFamily = EditorialFamily, fontSize = 21.sp, fontWeight = FontWeight.Medium, color = p.ink)
                            Text("kakeibo", fontFamily = EditorialFamily, fontStyle = FontStyle.Italic, fontSize = 12.sp, color = p.muted, modifier = Modifier.padding(bottom = 2.dp))
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            // Command trigger icon
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(p.surface)
                                    .border(1.dp, p.border, RoundedCornerShape(8.dp))
                                    .clickable { showCmdSheet = true },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Search, contentDescription = "Command bar", tint = p.ink, modifier = Modifier.size(18.dp))
                            }

                            // Month stepper
                            Row(
                                modifier = Modifier
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(p.surface)
                                    .border(1.dp, p.border, RoundedCornerShape(8.dp)),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { ym = ym.minusMonths(1) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "Previous month", tint = p.muted, modifier = Modifier.size(18.dp))
                                }
                                Text(
                                    text = ym.labelShort(),
                                    fontFamily = NumFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = p.ink,
                                    modifier = Modifier
                                        .clickable { ym = YearMonth.now() }
                                        .padding(horizontal = 4.dp)
                                )
                                IconButton(onClick = { ym = ym.plusMonths(1) }, modifier = Modifier.size(28.dp)) {
                                    Icon(Icons.Default.KeyboardArrowRight, contentDescription = "Next month", tint = p.muted, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = p.border)
                }
            },
            floatingActionButton = {
                if (activeTab <= 1) {
                    FloatingActionButton(
                        onClick = {
                            editingTx = null
                            entryDefaultDate = if (activeTab == 1) selectedDay else LocalDate.now()
                            showEntrySheet = true
                        },
                        containerColor = p.ink,
                        contentColor = p.surface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Log entry")
                    }
                }
            },
            bottomBar = {
                Column(modifier = Modifier.background(p.surface).navigationBarsPadding()) {
                    HorizontalDivider(color = p.border)
                    NavigationBar(
                        containerColor = p.surface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.height(64.dp)
                    ) {
                        tabs.forEachIndexed { idx, tab ->
                            val selected = activeTab == idx
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = idx },
                                icon = {
                                    if (idx == 3 && dueCount > 0) {
                                        BadgedBox(badge = { Badge(containerColor = p.warning, contentColor = p.bg) { Text(dueCount.toString(), fontSize = 10.sp) } }) {
                                            Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(20.dp))
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = tab.label, modifier = Modifier.size(20.dp))
                                    }
                                },
                                label = { Text(tab.label, fontSize = 10.sp, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = p.ink,
                                    selectedTextColor = p.ink,
                                    unselectedIconColor = p.muted,
                                    unselectedTextColor = p.muted,
                                    indicatorColor = p.surfaceSubtle
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                when (activeTab) {
                    0 -> CashbookScreen(
                        state = state,
                        ym = ym,
                        searchQuery = searchQuery,
                        pillarFilter = pillarFilter,
                        incomeOnly = incomeOnly,
                        onSearchChange = { searchQuery = it },
                        onPillarFilter = { pil, inc -> pillarFilter = pil; incomeOnly = inc },
                        onEditTx = { tx -> editingTx = tx; showEntrySheet = true },
                        onOpenPillars = { activeTab = 2 },
                        onOpenRecurring = { activeTab = 3 },
                        onUpdateReflection = { note ->
                            val map = state.reflections.toMutableMap().apply { put(ym.toString(), note) }
                            commit(state.copy(reflections = map))
                        }
                    )
                    1 -> CalendarScreen(
                        state = state,
                        ym = ym,
                        selectedDay = selectedDay,
                        onSelectDay = { d -> selectedDay = d; showDaySheet = d }
                    )
                    2 -> PillarsScreen(
                        state = state,
                        ym = ym,
                        onUpdateMonthlyLimit = { lim ->
                            commit(state.copy(settings = state.settings.copy(monthlyBudget = lim)))
                            toast("Monthly budget updated")
                        },
                        onToggleRollover = { on ->
                            commit(state.copy(settings = state.settings.copy(rolloverEnabled = on)))
                        },
                        onUpdateCategoryCap = { id, cap ->
                            val updated = state.categories.map { if (it.id == id) it.copy(budget = cap) else it }
                            commit(state.copy(categories = updated))
                            toast("Category cap updated")
                        },
                        onAddCategory = { name, pil, cap ->
                            val cat = Category(newId("cat"), name, TxType.EXPENSE, pil, cap)
                            commit(state.copy(categories = state.categories + cat))
                            toast("Added \"$name\" to ${pil.label}")
                        }
                    )
                    3 -> RecurringScreen(
                        state = state,
                        onAddRule = { editingRec = null; showRecSheet = true },
                        onEditRule = { r -> editingRec = r; showRecSheet = true },
                        onPostRule = { rule ->
                            val prev = state
                            val txDate = if (LocalDate.parse(rule.nextDue).isAfter(LocalDate.now())) LocalDate.now().toString() else rule.nextDue
                            val tx = Transaction(
                                date = txDate, type = rule.type, title = rule.title, amount = rule.amount,
                                categoryId = rule.categoryId, pillar = rule.pillar, account = rule.account,
                                tags = listOf("recurring"), notes = "Posted from ${rule.cadence.label.lowercase()} rule", recurringId = rule.id
                            )
                            val updatedRules = state.recurring.map {
                                if (it.id == rule.id) it.copy(nextDue = it.cadence.advance(LocalDate.parse(it.nextDue)).toString()) else it
                            }
                            commit(state.copy(transactions = state.transactions + tx, recurring = updatedRules))
                            toast("Posted \"${rule.title}\"") { commit(prev) }
                        },
                        onPostAllDue = {
                            val prev = state
                            val today = LocalDate.now()
                            val due = state.recurring.filter { !it.paused && !LocalDate.parse(it.nextDue).isAfter(today) }
                            val newTxs = due.map { r ->
                                Transaction(
                                    date = r.nextDue, type = r.type, title = r.title, amount = r.amount,
                                    categoryId = r.categoryId, pillar = r.pillar, account = r.account,
                                    tags = listOf("recurring"), notes = "Posted from ${r.cadence.label.lowercase()} rule", recurringId = r.id
                                )
                            }
                            val dueIds = due.map { it.id }.toSet()
                            val updatedRules = state.recurring.map {
                                if (it.id in dueIds) it.copy(nextDue = it.cadence.advance(LocalDate.parse(it.nextDue)).toString()) else it
                            }
                            commit(state.copy(transactions = state.transactions + newTxs, recurring = updatedRules))
                            toast("Posted ${newTxs.size} recurring bills") { commit(prev) }
                        },
                        onSkipRule = { rule ->
                            val updated = state.recurring.map {
                                if (it.id == rule.id) it.copy(nextDue = it.cadence.advance(LocalDate.parse(it.nextDue)).toString()) else it
                            }
                            commit(state.copy(recurring = updated))
                            toast("Skipped cycle for \"${rule.title}\"")
                        },
                        onTogglePause = { rule ->
                            val updated = state.recurring.map { if (it.id == rule.id) it.copy(paused = !it.paused) else it }
                            commit(state.copy(recurring = updated))
                        },
                        onDeleteRule = { rule ->
                            val prev = state
                            commit(state.copy(recurring = state.recurring.filterNot { it.id == rule.id }))
                            toast("Deleted \"${rule.title}\"") { commit(prev) }
                        }
                    )
                    4 -> DataScreen(
                        state = state,
                        onSetCurrency = { code ->
                            commit(state.copy(settings = state.settings.copy(currency = code)))
                            toast("Currency set to $code")
                        },
                        onSetThemeMode = { mode ->
                            commit(state.copy(settings = state.settings.copy(themeMode = mode.id)))
                        },
                        onExportMonthCsv = {
                            repository.shareFile("ledger-$ym.csv", repository.exportCsv(state, state.monthTransactions(ym)), "text/csv")
                        },
                        onExportAllCsv = {
                            repository.shareFile("ledger-all.csv", repository.exportCsv(state, state.transactions), "text/csv")
                        },
                        onExportJson = {
                            repository.shareFile("ledger-backup-${LocalDate.now()}.json", repository.serializeState(state), "application/json")
                        },
                        onShareSummary = {
                            repository.shareText("Kakeibo Summary — ${ym.labelLong()}", repository.buildKakeiboSummary(state, ym))
                        },
                        onResetDemo = {
                            commit(SeedData.create())
                            ym = YearMonth.now()
                            toast("Demo data restored")
                        },
                        onClearAll = {
                            commit(state.copy(transactions = emptyList(), recurring = emptyList(), reflections = emptyMap()))
                            toast("All data cleared")
                        }
                    )
                }
            }
        }

        // Modal Sheets
        if (showCmdSheet) {
            CommandSheet(
                state = state,
                onDismiss = { showCmdSheet = false },
                onQuickLog = { tx ->
                    val prev = state
                    commit(state.copy(transactions = state.transactions + tx))
                    ym = tx.yearMonth()
                    activeTab = 0
                    toast("Logged \"${tx.title}\" (${state.currencyOption.format(tx.amount)})") { commit(prev) }
                },
                onSetMonthlyLimit = { v ->
                    commit(state.copy(settings = state.settings.copy(monthlyBudget = v)))
                    toast("Monthly limit set to ${state.currencyOption.format(v)}")
                },
                onSetCategoryBudget = { id, v ->
                    commit(state.copy(categories = state.categories.map { if (it.id == id) it.copy(budget = v) else it }))
                    toast("${state.categoryById(id).name} cap updated")
                },
                onSetCurrency = { code ->
                    commit(state.copy(settings = state.settings.copy(currency = code)))
                    toast("Currency set to $code")
                },
                onFilterCashbook = { q, pil ->
                    searchQuery = q
                    pillarFilter = pil
                    incomeOnly = false
                    activeTab = 0
                },
                onNavigateTab = { activeTab = it },
                onOpenNewEntry = { editingTx = null; entryDefaultDate = LocalDate.now(); showEntrySheet = true },
                onOpenTodayDrawer = { selectedDay = LocalDate.now(); showDaySheet = LocalDate.now() }
            )
        }

        if (showEntrySheet) {
            EntrySheet(
                state = state,
                existing = editingTx,
                defaultDate = entryDefaultDate,
                onDismiss = { showEntrySheet = false; editingTx = null },
                onSave = { tx ->
                    val prev = state
                    val exists = state.transactions.any { it.id == tx.id }
                    val updated = if (exists) state.transactions.map { if (it.id == tx.id) tx else it } else state.transactions + tx
                    commit(state.copy(transactions = updated))
                    ym = tx.yearMonth()
                    toast(if (exists) "Entry updated" else "Logged \"${tx.title}\"") { commit(prev) }
                },
                onDelete = { tx ->
                    val prev = state
                    commit(state.copy(transactions = state.transactions.filterNot { it.id == tx.id }))
                    toast("Deleted \"${tx.title}\"") { commit(prev) }
                },
                onDuplicate = { tx ->
                    val copy = tx.copy(id = newId("tx"), date = LocalDate.now().toString())
                    commit(state.copy(transactions = state.transactions + copy))
                    toast("Duplicated \"${tx.title}\" for today")
                }
            )
        }

        showDaySheet?.let { d ->
            DaySheet(
                state = state,
                date = d,
                onDismiss = { showDaySheet = null },
                onQuickLog = { tx ->
                    val prev = state
                    commit(state.copy(transactions = state.transactions + tx))
                    toast("Logged \"${tx.title}\"") { commit(prev) }
                },
                onOpenFullNew = { targetDate -> editingTx = null; entryDefaultDate = targetDate; showEntrySheet = true },
                onEditTx = { tx -> editingTx = tx; showEntrySheet = true },
                onPostRule = { rule ->
                    val prev = state
                    val tx = Transaction(
                        date = rule.nextDue, type = rule.type, title = rule.title, amount = rule.amount,
                        categoryId = rule.categoryId, pillar = rule.pillar, account = rule.account,
                        tags = listOf("recurring"), recurringId = rule.id
                    )
                    val updated = state.recurring.map {
                        if (it.id == rule.id) it.copy(nextDue = it.cadence.advance(LocalDate.parse(it.nextDue)).toString()) else it
                    }
                    commit(state.copy(transactions = state.transactions + tx, recurring = updated))
                    toast("Posted \"${rule.title}\"") { commit(prev) }
                }
            )
        }

        if (showRecSheet) {
            RecurringSheet(
                state = state,
                existing = editingRec,
                onDismiss = { showRecSheet = false; editingRec = null },
                onSave = { rule ->
                    val exists = state.recurring.any { it.id == rule.id }
                    val updated = if (exists) state.recurring.map { if (it.id == rule.id) rule else it } else state.recurring + rule
                    commit(state.copy(recurring = updated))
                    toast(if (exists) "Rule updated" else "Added \"${rule.title}\"")
                }
            )
        }
    }
}
