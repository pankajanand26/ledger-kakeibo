package com.ledger.kakeibo.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.*
import com.ledger.kakeibo.ui.theme.EditorialFamily
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import com.ledger.kakeibo.ui.theme.NumFamily
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaySheet(
    state: AppState,
    date: LocalDate,
    onDismiss: () -> Unit,
    onQuickLog: (Transaction) -> Unit,
    onOpenFullNew: (LocalDate) -> Unit,
    onEditTx: (Transaction) -> Unit,
    onPostRule: (RecurringRule) -> Unit
) {
    val p = LocalLedgerPalette.current
    val cur = state.currencyOption
    val ymd = date.toString()
    val dayTxs = state.transactions.filter { it.date == ymd }
    val daySpent = round2(dayTxs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount })
    val dayInc = round2(dayTxs.filter { it.type == TxType.INCOME }.sumOf { it.amount })
    val dueHere = state.recurring.filter { !it.paused && it.nextDue == ymd }
    var quickInput by remember { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = p.surface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = p.border) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(date.editorialLabel(), fontFamily = EditorialFamily, fontSize = 19.sp, color = p.ink)
                    Text(
                        text = "$ymd · Spent ${cur.format(daySpent)}" + if (dayInc > 0) " · In ${cur.format(dayInc)}" else "",
                        fontFamily = NumFamily,
                        fontSize = 12.sp,
                        color = p.muted
                    )
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close", tint = p.muted) }
            }

            // Inline Quick Log on this date
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = quickInput,
                    onValueChange = { quickInput = it },
                    singleLine = true,
                    placeholder = { Text("Tea 140 #want", fontSize = 12.sp, color = p.placeholder) },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val parsed = SmartParser.parse(quickInput, state.categories, date)
                        if (parsed != null && parsed.amount != null && parsed.title.isNotEmpty()) {
                            onQuickLog(
                                Transaction(
                                    date = ymd,
                                    type = parsed.type,
                                    title = parsed.title,
                                    amount = parsed.amount,
                                    categoryId = parsed.categoryId,
                                    pillar = parsed.pillar,
                                    account = parsed.account,
                                    tags = parsed.tags
                                )
                            )
                            quickInput = ""
                        }
                    },
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.surface)
                ) { Text("Log", fontSize = 12.sp) }
            }

            if (dueHere.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Due on this day", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = p.warning)
                    dueHere.forEach { rule ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(p.surfaceSubtle)
                                .border(1.dp, p.border, RoundedCornerShape(8.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${rule.title} · ${cur.format(rule.amount)}", fontSize = 12.sp, color = p.ink, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onPostRule(rule) }) { Text("Post", fontSize = 12.sp, color = p.ink) }
                        }
                    }
                }
            }

            HorizontalDivider(color = p.border)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("${dayTxs.size} entr${if (dayTxs.size == 1) "y" else "ies"}", fontSize = 12.sp, color = p.muted)
                TextButton(onClick = { onDismiss(); onOpenFullNew(date) }) { Text("+ Full form", fontSize = 12.sp, color = p.ink) }
            }

            if (dayTxs.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                    Text("No-spend day.", fontFamily = EditorialFamily, fontStyle = FontStyle.Italic, fontSize = 15.sp, color = p.muted)
                }
            } else {
                Column {
                    dayTxs.forEach { tx ->
                        TransactionLeaderRow(state = state, tx = tx) {
                            onDismiss()
                            onEditTx(tx)
                        }
                        HorizontalDivider(color = p.border.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}
