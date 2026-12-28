package com.ledger.kakeibo.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.ledger.kakeibo.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.YearMonth

class LedgerRepository(private val context: Context) {
    private val file: File = File(context.filesDir, "ledger_kakeibo_state.json")

    fun load(): AppState {
        return try {
            if (!file.exists()) {
                val seed = SeedData.create()
                save(seed)
                seed
            } else {
                parseState(file.readText(Charsets.UTF_8))
            }
        } catch (_: Exception) {
            val seed = SeedData.create()
            save(seed)
            seed
        }
    }

    fun save(state: AppState) {
        try {
            val tmp = File(context.filesDir, "ledger_kakeibo_state.json.tmp")
            tmp.writeText(serializeState(state), Charsets.UTF_8)
            tmp.renameTo(file)
        } catch (_: Exception) {
            // Keep app responsive even if disk write fails transiently.
        }
    }

    fun serializeState(state: AppState): String {
        val root = JSONObject()
        root.put("version", 2)

        val settings = JSONObject().apply {
            put("currency", state.settings.currency)
            put("monthlyBudget", state.settings.monthlyBudget)
            put("rolloverEnabled", state.settings.rolloverEnabled)
            put("themeMode", state.settings.themeMode)
        }
        root.put("settings", settings)

        val cats = JSONArray()
        state.categories.forEach { c ->
            cats.put(JSONObject().apply {
                put("id", c.id)
                put("name", c.name)
                put("type", c.type.id)
                put("pillar", c.pillar?.id ?: JSONObject.NULL)
                put("budget", c.budget)
            })
        }
        root.put("categories", cats)

        val txs = JSONArray()
        state.transactions.forEach { t ->
            val tags = JSONArray().also { arr -> t.tags.forEach { arr.put(it) } }
            val splits = JSONArray().also { arr ->
                t.splits.forEach { s ->
                    arr.put(JSONObject().apply {
                        put("categoryId", s.categoryId)
                        put("amount", s.amount)
                    })
                }
            }
            txs.put(JSONObject().apply {
                put("id", t.id)
                put("date", t.date)
                put("type", t.type.id)
                put("title", t.title)
                put("amount", t.amount)
                put("categoryId", t.categoryId)
                put("pillar", t.pillar?.id ?: JSONObject.NULL)
                put("account", t.account)
                put("status", t.status.id)
                put("tags", tags)
                put("notes", t.notes)
                put("splits", splits)
                put("recurringId", t.recurringId ?: JSONObject.NULL)
            })
        }
        root.put("transactions", txs)

        val recs = JSONArray()
        state.recurring.forEach { r ->
            recs.put(JSONObject().apply {
                put("id", r.id)
                put("type", r.type.id)
                put("title", r.title)
                put("amount", r.amount)
                put("categoryId", r.categoryId)
                put("pillar", r.pillar?.id ?: JSONObject.NULL)
                put("account", r.account)
                put("cadence", r.cadence.id)
                put("nextDue", r.nextDue)
                put("paused", r.paused)
            })
        }
        root.put("recurring", recs)

        val refl = JSONObject()
        state.reflections.forEach { (k, v) -> refl.put(k, v) }
        root.put("reflections", refl)

        return root.toString(2)
    }

    private fun parseState(json: String): AppState {
        val root = JSONObject(json)
        val sObj = root.optJSONObject("settings")
        val settings = AppSettings(
            currency = sObj?.optString("currency", "INR") ?: "INR",
            monthlyBudget = sObj?.optDouble("monthlyBudget", 80000.0) ?: 80000.0,
            rolloverEnabled = sObj?.optBoolean("rolloverEnabled", false) ?: false,
            themeMode = sObj?.optString("themeMode", ThemeMode.SYSTEM.id) ?: ThemeMode.SYSTEM.id
        )

        val catsArr = root.optJSONArray("categories") ?: JSONArray()
        val cats = buildList {
            for (i in 0 until catsArr.length()) {
                val o = catsArr.getJSONObject(i)
                add(
                    Category(
                        id = o.getString("id"),
                        name = o.getString("name"),
                        type = TxType.fromId(o.optString("type")),
                        pillar = if (o.isNull("pillar")) null else Pillar.fromId(o.optString("pillar")),
                        budget = o.optDouble("budget", 0.0)
                    )
                )
            }
        }.ifEmpty { SeedData.defaultCategories() }

        val txsArr = root.optJSONArray("transactions") ?: JSONArray()
        val txs = buildList {
            for (i in 0 until txsArr.length()) {
                val o = txsArr.getJSONObject(i)
                val tagArr = o.optJSONArray("tags") ?: JSONArray()
                val tags = (0 until tagArr.length()).map { tagArr.getString(it) }
                val splitArr = o.optJSONArray("splits") ?: JSONArray()
                val splits = (0 until splitArr.length()).map {
                    val so = splitArr.getJSONObject(it)
                    SplitLine(so.getString("categoryId"), so.getDouble("amount"))
                }
                add(
                    Transaction(
                        id = o.getString("id"),
                        date = o.getString("date"),
                        type = TxType.fromId(o.optString("type")),
                        title = o.getString("title"),
                        amount = o.getDouble("amount"),
                        categoryId = o.getString("categoryId"),
                        pillar = if (o.isNull("pillar")) null else Pillar.fromId(o.optString("pillar")),
                        account = o.optString("account", "UPI"),
                        status = TxStatus.fromId(o.optString("status")),
                        tags = tags,
                        notes = o.optString("notes", ""),
                        splits = splits,
                        recurringId = if (o.isNull("recurringId")) null else o.optString("recurringId")
                    )
                )
            }
        }

        val recArr = root.optJSONArray("recurring") ?: JSONArray()
        val recs = buildList {
            for (i in 0 until recArr.length()) {
                val o = recArr.getJSONObject(i)
                add(
                    RecurringRule(
                        id = o.getString("id"),
                        type = TxType.fromId(o.optString("type")),
                        title = o.getString("title"),
                        amount = o.getDouble("amount"),
                        categoryId = o.getString("categoryId"),
                        pillar = if (o.isNull("pillar")) null else Pillar.fromId(o.optString("pillar")),
                        account = o.optString("account", "Bank"),
                        cadence = Cadence.fromId(o.optString("cadence")),
                        nextDue = o.getString("nextDue"),
                        paused = o.optBoolean("paused", false)
                    )
                )
            }
        }

        val reflObj = root.optJSONObject("reflections") ?: JSONObject()
        val refl = mutableMapOf<String, String>()
        reflObj.keys().forEach { k -> refl[k] = reflObj.optString(k, "") }

        return AppState(settings, cats, txs, recs, refl)
    }

    fun exportCsv(state: AppState, rows: List<Transaction>): String {
        fun cell(v: String): String =
            if (v.any { it == ',' || it == '"' || it == '\n' }) "\"${v.replace("\"", "\"\"")}\"" else v

        val header = "date,title,amount,type,pillar,category,account,status,tags,notes"
        val body = rows.sortedByDescending { it.date }.joinToString("\n") { t ->
            listOf(
                t.date,
                t.title,
                t.amount.toString(),
                t.type.id,
                state.pillarOf(t)?.id ?: "",
                state.categoryById(t.categoryId).name,
                t.account,
                t.status.id,
                t.tags.joinToString(";"),
                t.notes
            ).joinToString(",") { cell(it) }
        }
        return "$header\n$body"
    }

    fun buildKakeiboSummary(state: AppState, ym: YearMonth): String {
        val cur = state.currencyOption
        val s = state.safeToSpend(ym)
        val pt = state.pillarTotals(ym)
        val lines = mutableListOf(
            "# ledger · kakeibo — ${ym.labelLong()}",
            "- Safe-to-spend: ${cur.format(s.perDay)}/day (${s.daysLeft}d left)",
            "- Income: ${cur.format(s.income)} · Spent: ${cur.format(s.spent)} · Net: ${cur.format(s.net, signed = true)}",
            "- No-spend days: ${s.noSpendDays} (best streak ${s.bestStreak}d)",
            "",
            "Pillars:"
        )
        Pillar.entries.forEach { p ->
            lines.add("- ${p.label} (${p.jp}): ${cur.format(pt[p] ?: 0.0)}")
        }
        state.reflections[ym.toString()]?.takeIf { it.isNotBlank() }?.let {
            lines.add("")
            lines.add("Reflection: $it")
        }
        return lines.joinToString("\n")
    }

    fun shareFile(filename: String, content: String, mimeType: String) {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val out = File(dir, filename)
        out.writeText(content, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", out)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Export $filename"))
    }

    fun shareText(title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }
}
