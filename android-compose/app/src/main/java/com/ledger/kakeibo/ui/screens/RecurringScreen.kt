package com.ledger.kakeibo.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.*
import com.ledger.kakeibo.ui.components.DottedLeaderRow
import com.ledger.kakeibo.ui.theme.EditorialFamily
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import com.ledger.kakeibo.ui.theme.NumFamily
import java.time.LocalDate

@Composable
fun RecurringScreen(
    state: AppState,
    onAddRule: () -> Unit,
    onEditRule: (RecurringRule) -> Unit,
    onPostRule: (RecurringRule) -> Unit,
    onPostAllDue: () -> Unit,
    onSkipRule: (RecurringRule) -> Unit,
    onTogglePause: (RecurringRule) -> Unit,
    onDeleteRule: (RecurringRule) -> Unit
) {
    val p = LocalLedgerPalette.current
    val cur = state.currencyOption
    val today = LocalDate.now()
    val active = state.recurring.filter { !it.paused }
    val monthlyExp = round2(active.filter { it.type == TxType.EXPENSE }.sumOf { it.amount * it.cadence.monthlyMultiplier })
    val monthlyInc = round2(active.filter { it.type == TxType.INCOME }.sumOf { it.amount * it.cadence.monthlyMultiplier })
    val dueCount = state.dueRecurringCount(today)
    val sorted = state.recurring.sortedWith(compareBy<RecurringRule> { it.paused }.thenBy { it.nextDue })

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Recurring", fontFamily = EditorialFamily, fontSize = 26.sp, color = p.ink)
                Text("Upcoming bills in the active month are deducted automatically from Safe-to-Spend.", fontSize = 12.sp, color = p.muted)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("Committed / mo", fontSize = 11.sp, color = p.muted)
                        Text(cur.format(monthlyExp), fontFamily = NumFamily, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink)
                    }
                    Column {
                        Text("Recurring income", fontSize = 11.sp, color = p.muted)
                        Text(cur.format(monthlyInc), fontFamily = NumFamily, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.success)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Net fixed", fontSize = 11.sp, color = p.muted)
                        Text(cur.format(monthlyInc - monthlyExp, signed = true), fontFamily = NumFamily, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dueCount > 0) {
                        Button(
                            onClick = onPostAllDue,
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.surface)
                        ) { Text("Post all due ($dueCount)", fontSize = 12.sp) }
                    }
                    OutlinedButton(onClick = onAddRule, shape = RoundedCornerShape(8.dp)) {
                        Text("+ New rule", fontSize = 12.sp, color = p.ink)
                    }
                }
                HorizontalDivider(color = p.border)
            }
        }

        items(sorted, key = { it.id }) { rule ->
            val dueDate = LocalDate.parse(rule.nextDue)
            val isOverdue = !rule.paused && dueDate.isBefore(today)
            val isDueToday = !rule.paused && dueDate == today
            val badge = when {
                rule.paused -> "paused"
                isOverdue -> "overdue"
                isDueToday -> "pending"
                else -> null
            }
            Column(modifier = Modifier.alpha(if (rule.paused) 0.55f else 1f)) {
                DottedLeaderRow(
                    leftText = rule.title,
                    rightText = (if (rule.type == TxType.INCOME) "+" else "−") + cur.format(rule.amount),
                    dotColor = p.pillarColor(rule.pillar),
                    badge = badge,
                    rightColor = if (rule.type == TxType.INCOME) p.success else p.ink,
                    subtitle = "Next ${rule.nextDue} (${rule.cadence.label}) · ${state.categoryById(rule.categoryId).name} · ${rule.account}",
                    onClick = { onEditRule(rule) }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                    if (!rule.paused) {
                        TextButton(onClick = { onPostRule(rule) }) {
                            Text(if (isOverdue || isDueToday) "Post" else "Log now", fontSize = 12.sp, color = p.ink, fontWeight = FontWeight.Medium)
                        }
                    }
                    TextButton(onClick = { onSkipRule(rule) }) { Text("Skip", fontSize = 12.sp, color = p.muted) }
                    TextButton(onClick = { onTogglePause(rule) }) { Text(if (rule.paused) "Resume" else "Pause", fontSize = 12.sp, color = p.muted) }
                    TextButton(onClick = { onDeleteRule(rule) }) { Text("Delete", fontSize = 12.sp, color = p.error) }
                }
                HorizontalDivider(color = p.border)
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}
