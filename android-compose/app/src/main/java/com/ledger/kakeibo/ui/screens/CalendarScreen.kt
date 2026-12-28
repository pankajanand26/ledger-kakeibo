package com.ledger.kakeibo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.*
import com.ledger.kakeibo.ui.theme.EditorialFamily
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import com.ledger.kakeibo.ui.theme.NumFamily
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun CalendarScreen(
    state: AppState,
    ym: YearMonth,
    selectedDay: LocalDate,
    onSelectDay: (LocalDate) -> Unit
) {
    val p = LocalLedgerPalette.current
    val cur = state.currencyOption
    val today = LocalDate.now()
    val stats = state.safeToSpend(ym, today)
    val txs = state.monthTransactions(ym)

    val byDayExp = mutableMapOf<LocalDate, Double>()
    val byDayInc = mutableMapOf<LocalDate, Double>()
    txs.forEach { tx ->
        val d = tx.localDate()
        if (tx.type == TxType.EXPENSE) byDayExp[d] = round2((byDayExp[d] ?: 0.0) + tx.amount)
        else byDayInc[d] = round2((byDayInc[d] ?: 0.0) + tx.amount)
    }

    val dueDays = state.recurring.filter { !it.paused && YearMonth.from(LocalDate.parse(it.nextDue)) == ym }
        .map { LocalDate.parse(it.nextDue) }.toSet()

    val nonZero = byDayExp.values.filter { it > 0.0 }.sorted()
    val refMax = if (nonZero.isNotEmpty()) maxOf(1000.0, nonZero[(nonZero.size * 0.82).toInt().coerceAtMost(nonZero.lastIndex)]) else 2500.0
    val peak = byDayExp.maxByOrNull { it.value }

    fun heatAlpha(exp: Double): Float {
        if (exp <= 0.0) return 0f
        val r = exp / refMax
        return when {
            r < 0.35 -> 0.07f
            r < 0.7 -> 0.14f
            r < 1.1 -> 0.22f
            else -> 0.32f
        }
    }

    val firstDay = ym.atDay(1)
    val monOffset = firstDay.dayOfWeek.value - 1 // Mon=0..Sun=6
    val cells = mutableListOf<LocalDate?>()
    repeat(monOffset) { cells.add(null) }
    for (d in 1..ym.lengthOfMonth()) cells.add(ym.atDay(d))
    while (cells.size % 7 != 0) cells.add(null)
    val weeks = cells.chunked(7)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(ym.labelLong(), fontFamily = EditorialFamily, fontSize = 26.sp, color = p.ink)
                Text("Tap any day to open its cashbook drawer or quick-log an entry.", fontSize = 12.sp, color = p.muted)
                Row(modifier = Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("No-spend", fontSize = 11.sp, color = p.muted)
                        Text("${stats.noSpendDays}d", fontFamily = NumFamily, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = p.ink)
                    }
                    Column {
                        Text("Best streak", fontSize = 11.sp, color = p.muted)
                        Text("${stats.bestStreak}d", fontFamily = NumFamily, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = p.ink)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Peak day", fontSize = 11.sp, color = p.muted)
                        Text(
                            peak?.let { "${it.key.dayOfMonth} · ${cur.format(it.value, compact = true, trimZero = true)}" } ?: "—",
                            fontFamily = NumFamily, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = p.ink
                        )
                    }
                }
                HorizontalDivider(color = p.border)
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { lbl ->
                        Text(lbl, fontSize = 11.sp, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
                weeks.forEach { week ->
                    val weekSum = week.filterNotNull().sumOf { byDayExp[it] ?: 0.0 }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            week.forEach { d ->
                                if (d == null) {
                                    Spacer(Modifier.weight(1f).height(62.dp))
                                } else {
                                    val exp = byDayExp[d] ?: 0.0
                                    val inc = byDayInc[d] ?: 0.0
                                    val isToday = d == today
                                    val isSel = d == selectedDay
                                    val isFuture = d.isAfter(today)
                                    val hasDue = d in dueDays
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(62.dp)
                                            .alpha(if (isFuture) 0.55f else 1f)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(p.surface)
                                            .background(p.ink.copy(alpha = heatAlpha(exp)))
                                            .border(if (isSel) 1.5.dp else 1.dp, if (isSel) p.ink else p.border, RoundedCornerShape(8.dp))
                                            .clickable { onSelectDay(d) }
                                            .padding(5.dp)
                                    ) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = d.dayOfMonth.toString(),
                                                fontFamily = NumFamily,
                                                fontSize = 11.sp,
                                                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                                textDecoration = if (isToday) TextDecoration.Underline else TextDecoration.None,
                                                color = if (isToday) p.ink else p.muted
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                if (inc > 0) Box(Modifier.size(5.dp).clip(CircleShape).background(p.success))
                                                if (hasDue) Box(Modifier.size(5.dp).clip(CircleShape).background(p.warning))
                                            }
                                        }
                                        Text(
                                            text = if (exp > 0) cur.format(exp, compact = true, trimZero = true) else if (!isFuture) "·" else "",
                                            fontFamily = NumFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (exp > 0) p.ink else p.muted,
                                            maxLines = 1,
                                            modifier = Modifier.align(Alignment.BottomStart)
                                        )
                                    }
                                }
                            }
                        }
                        if (weekSum > 0) {
                            Text(
                                text = "Week total ${cur.format(weekSum, compact = true, trimZero = true)}",
                                fontFamily = NumFamily,
                                fontSize = 10.sp,
                                color = p.muted,
                                textAlign = TextAlign.End,
                                modifier = Modifier.fillMaxWidth().padding(end = 2.dp, bottom = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        // Legend
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 72.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Quiet", fontSize = 11.sp, color = p.muted)
                    listOf(0f, 0.07f, 0.14f, 0.22f, 0.32f).forEach { a ->
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(p.surface)
                                .background(p.ink.copy(alpha = a))
                                .border(1.dp, p.border, RoundedCornerShape(3.dp))
                        )
                    }
                    Text("High", fontSize = 11.sp, color = p.muted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(p.success))
                        Text("Income", fontSize = 11.sp, color = p.muted)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(p.warning))
                        Text("Bill due", fontSize = 11.sp, color = p.muted)
                    }
                }
            }
        }
    }
}
