package com.ledger.kakeibo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.*
import com.ledger.kakeibo.ui.theme.EditorialFamily
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import com.ledger.kakeibo.ui.theme.NumFamily
import java.time.YearMonth
import kotlin.math.roundToInt

@Composable
fun PillarsScreen(
    state: AppState,
    ym: YearMonth,
    onUpdateMonthlyLimit: (Double) -> Unit,
    onToggleRollover: (Boolean) -> Unit,
    onUpdateCategoryCap: (String, Double) -> Unit,
    onAddCategory: (String, Pillar, Double) -> Unit
) {
    val p = LocalLedgerPalette.current
    val cur = state.currencyOption
    val stats = state.safeToSpend(ym)
    val pTot = state.pillarTotals(ym)
    val catMap = state.categoryExpenseTotals(ym)
    val expCats = state.categories.filter { it.type == TxType.EXPENSE }

    var editingMonthly by remember { mutableStateOf(false) }
    var editingCat by remember { mutableStateOf<Category?>(null) }
    var newCatName by remember { mutableStateOf("") }
    var newCatPillar by remember { mutableStateOf(Pillar.WANT) }
    var newCatCap by remember { mutableStateOf("3000") }

    if (editingMonthly) {
        BudgetEditDialog(
            title = "Monthly budget limit",
            initial = stats.budget,
            symbol = cur.symbol,
            onDismiss = { editingMonthly = false },
            onSave = { onUpdateMonthlyLimit(it); editingMonthly = false }
        )
    }
    editingCat?.let { cat ->
        BudgetEditDialog(
            title = "${cat.name} monthly cap",
            initial = cat.budget,
            symbol = cur.symbol,
            onDismiss = { editingCat = null },
            onSave = { onUpdateCategoryCap(cat.id, it); editingCat = null }
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pillars & budgets", fontFamily = EditorialFamily, fontSize = 26.sp, color = p.ink)
                Text("Four Kakeibo pillars organize spending into mindful intent.", fontSize = 12.sp, color = p.muted)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.clickable { editingMonthly = true }) {
                        Text("Monthly limit (tap to edit)", fontSize = 11.sp, color = p.muted)
                        Text(cur.format(stats.budget), fontFamily = NumFamily, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = p.ink)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Rollover", fontSize = 12.sp, color = p.ink)
                        Switch(checked = state.settings.rolloverEnabled, onCheckedChange = onToggleRollover)
                    }
                }
                HorizontalDivider(color = p.border)
            }
        }

        // 2x2 Pillar Cards
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Pillar.entries.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { pil ->
                            val cats = expCats.filter { it.pillar == pil }
                            val cap = cats.sumOf { state.effectiveCategoryBudget(it, ym) }
                            val spent = pTot[pil] ?: 0.0
                            val pct = if (cap > 0) ((spent / cap) * 100.0).roundToInt() else 0
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(p.surface)
                                    .border(1.dp, p.border, RoundedCornerShape(12.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                                    Text(pil.label, fontFamily = EditorialFamily, fontSize = 16.sp, color = p.ink)
                                    Text(pil.jp, fontSize = 11.sp, color = p.muted)
                                }
                                Text(cur.format(spent), fontFamily = NumFamily, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = if (cap > 0 && spent > cap) p.error else p.ink)
                                Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(p.surfaceSubtle)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((pct / 100f).coerceIn(0f, 1f))
                                            .fillMaxHeight()
                                            .background(if (pct >= 100) p.error else p.pillarColor(pil))
                                    )
                                }
                                Text(if (cap > 0) "$pct% of ${cur.format(cap, compact = true, trimZero = true)}" else "No cap", fontFamily = NumFamily, fontSize = 11.sp, color = p.muted)
                            }
                        }
                    }
                }
            }
        }

        // Category Caps by Pillar
        Pillar.entries.forEach { pil ->
            val cats = expCats.filter { it.pillar == pil }
            if (cats.isNotEmpty()) {
                item(key = "pil_${pil.id}") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(p.surface)
                            .border(1.dp, p.border, RoundedCornerShape(12.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column {
                            Text(pil.label, fontFamily = EditorialFamily, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = p.ink)
                            Text(pil.desc, fontSize = 11.sp, color = p.muted)
                        }
                        cats.forEach { cat ->
                            val spent = catMap[cat.id] ?: 0.0
                            val eff = state.effectiveCategoryBudget(cat, ym)
                            val pct = if (eff > 0) ((spent / eff) * 100.0).roundToInt() else 0
                            val carry = maxOf(0.0, round2(eff - cat.budget))
                            Column(
                                modifier = Modifier.fillMaxWidth().clickable { editingCat = cat },
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Box(Modifier.size(7.dp).clip(CircleShape).background(p.pillarColor(pil)))
                                        Text(cat.name, fontSize = 13.sp, color = p.ink)
                                        if (carry > 0) Text("+${cur.format(carry, compact = true, trimZero = true)}", fontFamily = NumFamily, fontSize = 10.sp, color = p.success)
                                    }
                                    Text("${cur.format(spent)} / ${cur.format(cat.budget, trimZero = true)}", fontFamily = NumFamily, fontSize = 12.sp, color = p.muted)
                                }
                                Box(modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(4.dp)).background(p.surfaceSubtle)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((pct / 100f).coerceIn(0f, 1f))
                                            .fillMaxHeight()
                                            .background(when { pct >= 100 -> p.error; pct >= 82 -> p.warning; else -> p.pillarColor(pil) })
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Add Category Card
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(p.surface)
                    .border(1.dp, p.border, RoundedCornerShape(12.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Add category", fontFamily = EditorialFamily, fontSize = 15.sp, color = p.ink)
                OutlinedTextField(value = newCatName, onValueChange = { newCatName = it }, singleLine = true, label = { Text("Name") }, placeholder = { Text("Pets, Ceramics...") }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pillar.entries.forEach { pil ->
                        val sel = newCatPillar == pil
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (sel) p.surfaceSubtle else p.bg)
                                .border(1.dp, if (sel) p.ink else p.border, RoundedCornerShape(6.dp))
                                .clickable { newCatPillar = pil }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(pil.label, fontSize = 11.sp, color = if (sel) p.ink else p.muted, maxLines = 1) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newCatCap,
                        onValueChange = { newCatCap = it },
                        singleLine = true,
                        label = { Text("Monthly cap") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (newCatName.isNotBlank()) {
                                onAddCategory(newCatName.trim(), newCatPillar, maxOf(0.0, newCatCap.toDoubleOrNull() ?: 0.0))
                                newCatName = ""
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = p.ink, contentColor = p.surface),
                        modifier = Modifier.padding(top = 6.dp)
                    ) { Text("Add") }
                }
            }
        }
    }
}

@Composable
private fun BudgetEditDialog(
    title: String,
    initial: Double,
    symbol: String,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit
) {
    var text by remember { mutableStateOf(if (initial == 0.0) "" else initial.toLong().toString()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontFamily = EditorialFamily, fontSize = 18.sp) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Limit ($symbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(maxOf(0.0, round2(text.toDoubleOrNull() ?: 0.0))) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
