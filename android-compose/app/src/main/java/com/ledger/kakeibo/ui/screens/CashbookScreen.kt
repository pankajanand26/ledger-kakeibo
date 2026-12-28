package com.ledger.kakeibo.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.*
import com.ledger.kakeibo.ui.components.TransactionLeaderRow
import com.ledger.kakeibo.ui.theme.EditorialFamily
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import com.ledger.kakeibo.ui.theme.NumFamily
import java.time.YearMonth
import kotlin.math.abs

enum class GroupMode(val label: String) { WEEK("Week"), DATE("Date"), PILLAR("Pillar") }

@Composable
fun CashbookScreen(
    state: AppState,
    ym: YearMonth,
    searchQuery: String,
    pillarFilter: Pillar?,
    incomeOnly: Boolean,
    onSearchChange: (String) -> Unit,
    onPillarFilter: (Pillar?, Boolean) -> Unit,
    onEditTx: (Transaction) -> Unit,
    onOpenPillars: () -> Unit,
    onOpenRecurring: () -> Unit,
    onUpdateReflection: (String) -> Unit
) {
    val p = LocalLedgerPalette.current
    val cur = state.currencyOption
    val stats = state.safeToSpend(ym)
    val pTotals = state.pillarTotals(ym)
    var groupMode by remember { mutableStateOf(GroupMode.WEEK) }
    var reflectionText by remember(ym, state.reflections[ym.toString()]) {
        mutableStateOf(state.reflections[ym.toString()] ?: "")
    }

    val filtered = remember(state, ym, searchQuery, pillarFilter, incomeOnly) {
        val q = searchQuery.trim().lowercase()
        state.monthTransactions(ym).filter { tx ->
            if (incomeOnly && tx.type != TxType.INCOME) return@filter false
            if (pillarFilter != null && state.pillarOf(tx) != pillarFilter) return@filter false
            if (q.isNotEmpty()) {
                val cat = state.categoryById(tx.categoryId).name.lowercase()
                val pil = state.pillarOf(tx)?.id ?: "income"
                val hay = "${tx.title} $cat $pil ${tx.account} ${tx.tags.joinToString(" ")} ${tx.notes} ${tx.amount}".lowercase()
                if (!hay.contains(q)) return@filter false
            }
            true
        }.sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.id })
    }

    val grouped: List<Triple<String, String, List<Transaction>>> = remember(filtered, groupMode, ym) {
        when (groupMode) {
            GroupMode.WEEK -> filtered.groupBy { weekOfMonth(it.localDate()) }
                .toSortedMap(compareByDescending { it })
                .map { (w, list) -> Triple("Week $w", weekRangeLabel(ym, w), list) }
            GroupMode.DATE -> filtered.groupBy { it.localDate() }
                .toSortedMap(compareByDescending { it })
                .map { (d, list) -> Triple(d.shortLabel(), d.toString(), list) }
            GroupMode.PILLAR -> buildList {
                Pillar.entries.forEach { pil ->
                    val list = filtered.filter { state.pillarOf(it) == pil }
                    if (list.isNotEmpty()) add(Triple(pil.label, pil.jp, list))
                }
                val incs = filtered.filter { it.type == TxType.INCOME }
                if (incs.isNotEmpty()) add(Triple("Income", "収入", incs))
            }
        }
    }

    val pSum = maxOf(1.0, Pillar.entries.sumOf { pTotals[it] ?: 0.0 })
    val paceColor = when {
        stats.actualPct >= 100 -> p.error
        stats.actualPct >= 82 -> p.warning
        else -> p.ink
    }
    val heroSubtitle = when {
        stats.isPastMonth -> if (stats.pool >= 0) "finished under target" else "finished over target"
        stats.isCurrentMonth -> if (stats.perDay >= 0) "safe to spend today" else "over daily target by"
        else -> "planned daily allowance"
    }
    val heroFigure = if (stats.isPastMonth) cur.format(abs(stats.pool)) else cur.format(abs(stats.perDay))

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // #1 Safe-to-Spend Hero
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${ym.labelLong()} · $heroSubtitle",
                    fontFamily = EditorialFamily,
                    fontStyle = FontStyle.Italic,
                    fontSize = 13.sp,
                    color = p.muted
                )
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = heroFigure,
                        fontFamily = EditorialFamily,
                        fontSize = 40.sp,
                        lineHeight = 44.sp,
                        color = if (stats.pool < 0) p.error else p.ink
                    )
                    if (stats.isCurrentMonth && stats.perDay >= 0) {
                        Text(
                            text = "for ${stats.daysLeft}d left",
                            fontFamily = NumFamily,
                            fontSize = 12.sp,
                            color = p.muted,
                            modifier = Modifier.padding(bottom = 7.dp)
                        )
                    }
                }
                // Formula line
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    Text(
                        text = "${cur.format(stats.budget, compact = true, trimZero = true)} budget",
                        fontFamily = NumFamily,
                        fontSize = 11.sp,
                        color = p.muted,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable { onOpenPillars() }
                    )
                    Text("− ${cur.format(stats.spent, compact = true, trimZero = true)} spent", fontFamily = NumFamily, fontSize = 11.sp, color = p.muted)
                    if (stats.upcomingBillsSum > 0) {
                        Text(
                            text = "− ${cur.format(stats.upcomingBillsSum, compact = true, trimZero = true)} bills (${stats.upcomingBillsCount})",
                            fontFamily = NumFamily,
                            fontSize = 11.sp,
                            color = p.warning,
                            textDecoration = TextDecoration.Underline,
                            modifier = Modifier.clickable { onOpenRecurring() }
                        )
                    }
                    if (stats.isCurrentMonth) {
                        Text("÷ ${stats.daysLeft}d", fontFamily = NumFamily, fontSize = 11.sp, color = p.muted)
                    }
                }

                // 3 Quiet Metrics Row
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text("Income", fontSize = 11.sp, color = p.muted)
                        Text(cur.format(stats.income, compact = true, trimZero = true), fontFamily = NumFamily, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = p.success)
                    }
                    Column {
                        Text("Net", fontSize = 11.sp, color = p.muted)
                        Text(cur.format(stats.net, compact = true, trimZero = true, signed = true), fontFamily = NumFamily, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (stats.net < 0) p.error else p.ink)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("No-spend", fontSize = 11.sp, color = p.muted)
                        Text(
                            text = "${stats.noSpendDays}d" + if (stats.currentStreak >= 2) " · ${stats.currentStreak}★" else "",
                            fontFamily = NumFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = p.ink
                        )
                    }
                }

                // Linear Pace Bar with Today Tick
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(modifier = Modifier.fillMaxWidth().height(10.dp), contentAlignment = Alignment.CenterStart) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(p.surfaceSubtle)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth((stats.actualPct / 100f).coerceIn(0f, 1f))
                                    .fillMaxHeight()
                                    .background(paceColor)
                            )
                        }
                        if (stats.isCurrentMonth && stats.budget > 0) {
                            Canvas(modifier = Modifier.fillMaxWidth().height(10.dp)) {
                                val x = size.width * (stats.idealPct / 100f).coerceIn(0f, 1f)
                                drawLine(color = p.muted, start = Offset(x, 0f), end = Offset(x, size.height), strokeWidth = 3f)
                            }
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${stats.actualPct}% of budget used", fontFamily = NumFamily, fontSize = 11.sp, color = p.muted)
                        Text(
                            if (stats.isCurrentMonth) "Day ${stats.daysElapsed}/${stats.daysTotal}" else "${state.monthTransactions(ym).size} entries",
                            fontFamily = NumFamily, fontSize = 11.sp, color = p.muted
                        )
                    }
                }

                // Kakeibo 4-Pillar Stacked Ribbon
                Row(
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp)),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Pillar.entries.forEach { pil ->
                        val w = ((pTotals[pil] ?: 0.0) / pSum).toFloat()
                        if (w > 0f) {
                            Box(
                                modifier = Modifier
                                    .weight(w)
                                    .fillMaxHeight()
                                    .background(p.pillarColor(pil))
                                    .clickable { onPillarFilter(if (pillarFilter == pil) null else pil, false) }
                            )
                        }
                    }
                }

                // Pillar Filter Chips
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val allSel = pillarFilter == null && !incomeOnly
                    MiniPillChip("All", allSel, null) { onPillarFilter(null, false) }
                    Pillar.entries.forEach { pil ->
                        val sel = pillarFilter == pil && !incomeOnly
                        val amt = cur.format(pTotals[pil] ?: 0.0, compact = true, trimZero = true)
                        MiniPillChip("${pil.label} $amt", sel, p.pillarColor(pil)) {
                            onPillarFilter(if (sel) null else pil, false)
                        }
                    }
                    MiniPillChip("Income", incomeOnly, p.success) {
                        onPillarFilter(null, !incomeOnly)
                    }
                }

                HorizontalDivider(color = p.border)
            }
        }

        // Filter + Group Mode Controls
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.surfaceSubtle)
                        .padding(2.dp)
                ) {
                    GroupMode.entries.forEach { mode ->
                        val sel = groupMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) p.surface else p.surfaceSubtle)
                                .clickable { groupMode = mode }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(mode.label, fontSize = 12.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) p.ink else p.muted)
                        }
                    }
                }
                if (searchQuery.isNotEmpty() || pillarFilter != null || incomeOnly) {
                    Text(
                        text = "Clear filter",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = p.ink,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier.clickable {
                            onSearchChange("")
                            onPillarFilter(null, false)
                        }
                    )
                }
            }
        }

        // #5 Kakeibo Dotted-Leader Ledger Groups
        if (grouped.isEmpty()) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("A quiet page.", fontFamily = EditorialFamily, fontStyle = FontStyle.Italic, fontSize = 17.sp, color = p.ink)
                    Spacer(Modifier.height(4.dp))
                    Text("Tap + or search to record an entry.", fontSize = 12.sp, color = p.muted)
                }
            }
        } else {
            grouped.forEach { (heading, meta, list) ->
                val gExp = list.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }
                val gInc = list.filter { it.type == TxType.INCOME }.sumOf { it.amount }
                item(key = "hdr_$heading") {
                    Column(modifier = Modifier.padding(top = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
                                Text(heading, fontFamily = EditorialFamily, fontSize = 17.sp, color = p.ink)
                                Text(meta, fontFamily = NumFamily, fontSize = 11.sp, color = p.muted)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (gInc > 0) Text("+${cur.format(gInc, compact = true, trimZero = true)}", fontFamily = NumFamily, fontSize = 12.sp, color = p.success)
                                if (gExp > 0) Text("−${cur.format(gExp, compact = true, trimZero = true)}", fontFamily = NumFamily, fontSize = 12.sp, color = p.muted)
                            }
                        }
                        HorizontalDivider(thickness = 1.dp, color = p.ink)
                    }
                }
                items(list, key = { it.id }) { tx ->
                    Column {
                        TransactionLeaderRow(state = state, tx = tx) { onEditTx(tx) }
                        HorizontalDivider(color = p.border.copy(alpha = 0.7f))
                    }
                }
            }
        }

        // #5 Kakeibo Monthly Reflection Note
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 72.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HorizontalDivider(color = p.border)
                Text(
                    text = "Reflection · What felt worth it this month?",
                    fontFamily = EditorialFamily,
                    fontStyle = FontStyle.Italic,
                    fontSize = 14.sp,
                    color = p.ink,
                    modifier = Modifier.padding(top = 6.dp)
                )
                OutlinedTextField(
                    value = reflectionText,
                    onValueChange = {
                        reflectionText = it
                        onUpdateReflection(it)
                    },
                    placeholder = { Text("Write a quiet note to your future self...", fontFamily = EditorialFamily, fontStyle = FontStyle.Italic, fontSize = 13.sp, color = p.placeholder) },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = p.ink,
                        unfocusedBorderColor = p.border,
                        focusedContainerColor = p.surface,
                        unfocusedContainerColor = p.surface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun MiniPillChip(
    text: String,
    selected: Boolean,
    dotColor: androidx.compose.ui.graphics.Color?,
    onClick: () -> Unit
) {
    val p = LocalLedgerPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) p.surfaceSubtle else p.bg)
            .border(1.dp, if (selected) p.ink else p.border, RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dotColor != null) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
        }
        Text(text, fontSize = 11.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, color = if (selected) p.ink else p.muted, maxLines = 1)
    }
}
