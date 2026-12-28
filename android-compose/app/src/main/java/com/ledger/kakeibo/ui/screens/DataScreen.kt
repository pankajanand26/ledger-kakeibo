package com.ledger.kakeibo.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ledger.kakeibo.model.*
import com.ledger.kakeibo.ui.theme.EditorialFamily
import com.ledger.kakeibo.ui.theme.LocalLedgerPalette
import com.ledger.kakeibo.ui.theme.NumFamily

@Composable
fun DataScreen(
    state: AppState,
    onSetCurrency: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onExportMonthCsv: () -> Unit,
    onExportAllCsv: () -> Unit,
    onExportJson: () -> Unit,
    onShareSummary: () -> Unit,
    onResetDemo: () -> Unit,
    onClearAll: () -> Unit
) {
    val p = LocalLedgerPalette.current
    var confirmReset by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Data & preferences", fontFamily = EditorialFamily, fontSize = 26.sp, color = p.ink)
                Text("Stored offline on your device inside app-private JSON storage.", fontSize = 12.sp, color = p.muted)
            }
        }

        // Theme Mode
        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(12.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Appearance", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = p.ink)
                Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(p.surfaceSubtle).padding(3.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val sel = state.themeOption == mode
                        Box(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(if (sel) p.surface else p.surfaceSubtle).clickable { onSetThemeMode(mode) }.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) { Text(mode.label, fontSize = 12.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal, color = if (sel) p.ink else p.muted) }
                    }
                }
            }
        }

        // Currency
        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(12.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Display currency", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = p.ink)
                Text("Changes symbol and number grouping without converting figures.", fontSize = 12.sp, color = p.muted)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CurrencyOption.entries.forEach { cur ->
                        FilterChip(
                            selected = state.currencyOption == cur,
                            onClick = { onSetCurrency(cur.code) },
                            label = { Text(cur.label, fontSize = 12.sp) }
                        )
                    }
                }
            }
        }

        // Export via Android Sharesheet
        item {
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(12.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Export & backup", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = p.ink)
                Text("Share spreadsheets, full backups, or your Kakeibo reflection summary.", fontSize = 12.sp, color = p.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onExportMonthCsv, shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f)) {
                        Text("Month CSV", fontSize = 12.sp, color = p.ink)
                    }
                    OutlinedButton(onClick = onExportAllCsv, shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f)) {
                        Text("All CSV", fontSize = 12.sp, color = p.ink)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onExportJson, shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f)) {
                        Text("Backup JSON", fontSize = 12.sp, color = p.ink)
                    }
                    OutlinedButton(onClick = onShareSummary, shape = RoundedCornerShape(8.dp), modifier = Modifier.weight(1f)) {
                        Text("Share summary", fontSize = 12.sp, color = p.ink)
                    }
                }
            }
        }

        // Data management
        item {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 72.dp).clip(RoundedCornerShape(12.dp)).background(p.surface).border(1.dp, p.border, RoundedCornerShape(12.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "${state.transactions.size} entries · ${state.recurring.size} rules · ${state.categories.size} categories",
                    fontFamily = NumFamily, fontSize = 12.sp, color = p.muted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            if (!confirmReset) confirmReset = true
                            else { confirmReset = false; onResetDemo() }
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) { Text(if (confirmReset) "Tap to confirm" else "Reset demo", fontSize = 12.sp, color = p.ink) }
                    OutlinedButton(
                        onClick = {
                            if (!confirmClear) confirmClear = true
                            else { confirmClear = false; onClearAll() }
                        },
                        shape = RoundedCornerShape(8.dp)
                    ) { Text(if (confirmClear) "Tap to wipe" else "Clear all", fontSize = 12.sp, color = p.error) }
                }
            }
        }
    }
}
