package com.ledger.kakeibo;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;

public final class LedgerStore {
    private static final String FILE_NAME = "ledger_kakeibo_state.json";

    public static Models.AppState load(Context ctx) {
        File f = new File(ctx.getFilesDir(), FILE_NAME);
        if (f.exists()) {
            try {
                byte[] data = new byte[(int) f.length()];
                try (FileInputStream fis = new FileInputStream(f)) {
                    int read = 0;
                    while (read < data.length) {
                        int n = fis.read(data, read, data.length - read);
                        if (n <= 0) break;
                        read += n;
                    }
                }
                return fromJson(new String(data, StandardCharsets.UTF_8));
            } catch (Exception ignored) {}
        }
        Models.AppState seed = Models.seed(LocalDate.now());
        save(ctx, seed);
        return seed;
    }

    public static void save(Context ctx, Models.AppState s) {
        try {
            File tmp = new File(ctx.getFilesDir(), FILE_NAME + ".tmp");
            File target = new File(ctx.getFilesDir(), FILE_NAME);
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(toJson(s).getBytes(StandardCharsets.UTF_8));
            }
            tmp.renameTo(target);
        } catch (Exception ignored) {}
    }

    public static String toJson(Models.AppState s) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("version", 2);
        root.put("currency", s.currency);
        root.put("monthlyBudget", s.monthlyBudget);
        root.put("rolloverEnabled", s.rolloverEnabled);
        root.put("themeMode", s.themeMode);

        JSONArray cats = new JSONArray();
        for (Models.Category c : s.categories) {
            JSONObject o = new JSONObject();
            o.put("id", c.id); o.put("name", c.name); o.put("type", c.type);
            o.put("pillar", c.pillar == null ? JSONObject.NULL : c.pillar.id);
            o.put("budget", c.budget);
            cats.put(o);
        }
        root.put("categories", cats);

        JSONArray txs = new JSONArray();
        for (Models.Tx t : s.transactions) {
            JSONObject o = new JSONObject();
            o.put("id", t.id); o.put("date", t.date); o.put("type", t.type); o.put("title", t.title);
            o.put("amount", t.amount); o.put("categoryId", t.categoryId);
            o.put("pillar", t.pillar == null ? JSONObject.NULL : t.pillar.id);
            o.put("account", t.account); o.put("status", t.status); o.put("notes", t.notes);
            o.put("recurringId", t.recurringId == null ? JSONObject.NULL : t.recurringId);
            JSONArray tags = new JSONArray();
            for (String tg : t.tags) tags.put(tg);
            o.put("tags", tags);
            JSONArray sp = new JSONArray();
            for (Models.SplitLine sl : t.splits) {
                JSONObject so = new JSONObject();
                so.put("categoryId", sl.categoryId); so.put("amount", sl.amount);
                sp.put(so);
            }
            o.put("splits", sp);
            txs.put(o);
        }
        root.put("transactions", txs);

        JSONArray recs = new JSONArray();
        for (Models.Recurring r : s.recurring) {
            JSONObject o = new JSONObject();
            o.put("id", r.id); o.put("type", r.type); o.put("title", r.title);
            o.put("amount", r.amount); o.put("categoryId", r.categoryId);
            o.put("pillar", r.pillar == null ? JSONObject.NULL : r.pillar.id);
            o.put("account", r.account); o.put("cadence", r.cadence.id);
            o.put("nextDue", r.nextDue); o.put("paused", r.paused);
            recs.put(o);
        }
        root.put("recurring", recs);

        JSONObject refl = new JSONObject();
        for (Map.Entry<String, String> e : s.reflections.entrySet()) refl.put(e.getKey(), e.getValue());
        root.put("reflections", refl);
        return root.toString(2);
    }

    private static Models.AppState fromJson(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        Models.AppState s = new Models.AppState();
        s.currency = root.optString("currency", "INR");
        s.monthlyBudget = root.optDouble("monthlyBudget", 80000);
        s.rolloverEnabled = root.optBoolean("rolloverEnabled", false);
        s.themeMode = root.optString("themeMode", "system");

        JSONArray cats = root.optJSONArray("categories");
        if (cats != null) {
            for (int i = 0; i < cats.length(); i++) {
                JSONObject o = cats.getJSONObject(i);
                s.categories.add(new Models.Category(
                    o.getString("id"), o.getString("name"), o.optString("type", "expense"),
                    o.isNull("pillar") ? null : Models.Pillar.fromId(o.optString("pillar")),
                    o.optDouble("budget", 0)
                ));
            }
        }
        if (s.categories.isEmpty()) s.categories = Models.defaultCategories();

        JSONArray txs = root.optJSONArray("transactions");
        if (txs != null) {
            for (int i = 0; i < txs.length(); i++) {
                JSONObject o = txs.getJSONObject(i);
                Models.Tx t = new Models.Tx();
                t.id = o.getString("id"); t.date = o.getString("date"); t.type = o.optString("type", "expense");
                t.title = o.getString("title"); t.amount = o.optDouble("amount", 0);
                t.categoryId = o.optString("categoryId", "dining");
                t.pillar = o.isNull("pillar") ? null : Models.Pillar.fromId(o.optString("pillar"));
                t.account = o.optString("account", "UPI"); t.status = o.optString("status", "cleared");
                t.notes = o.optString("notes", "");
                t.recurringId = o.isNull("recurringId") ? null : o.optString("recurringId");
                JSONArray tg = o.optJSONArray("tags");
                if (tg != null) for (int j = 0; j < tg.length(); j++) t.tags.add(tg.getString(j));
                JSONArray sp = o.optJSONArray("splits");
                if (sp != null) for (int j = 0; j < sp.length(); j++) {
                    JSONObject so = sp.getJSONObject(j);
                    t.splits.add(new Models.SplitLine(so.getString("categoryId"), so.getDouble("amount")));
                }
                s.transactions.add(t);
            }
        }

        JSONArray recs = root.optJSONArray("recurring");
        if (recs != null) {
            for (int i = 0; i < recs.length(); i++) {
                JSONObject o = recs.getJSONObject(i);
                Models.Recurring r = new Models.Recurring();
                r.id = o.getString("id"); r.type = o.optString("type", "expense");
                r.title = o.getString("title"); r.amount = o.optDouble("amount", 0);
                r.categoryId = o.optString("categoryId", "housing");
                r.pillar = o.isNull("pillar") ? null : Models.Pillar.fromId(o.optString("pillar"));
                r.account = o.optString("account", "Bank");
                r.cadence = Models.Cadence.fromId(o.optString("cadence"));
                r.nextDue = o.getString("nextDue");
                r.paused = o.optBoolean("paused", false);
                s.recurring.add(r);
            }
        }

        JSONObject refl = root.optJSONObject("reflections");
        if (refl != null) {
            Iterator<String> keys = refl.keys();
            while (keys.hasNext()) { String k = keys.next(); s.reflections.put(k, refl.optString(k, "")); }
        }
        return s;
    }

    private static String csvCell(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) return "\"" + v.replace("\"", "\"\"") + "\"";
        return v;
    }

    public static String exportCsv(Models.AppState s, List<Models.Tx> rows) {
        StringBuilder sb = new StringBuilder("date,title,amount,type,pillar,category,account,status,tags,notes\n");
        List<Models.Tx> sorted = new ArrayList<>(rows);
        sorted.sort((a, b) -> b.date.compareTo(a.date));
        for (Models.Tx t : sorted) {
            Models.Pillar p = s.pillarOf(t);
            sb.append(csvCell(t.date)).append(',')
              .append(csvCell(t.title)).append(',')
              .append(t.amount).append(',')
              .append(csvCell(t.type)).append(',')
              .append(csvCell(p == null ? "" : p.id)).append(',')
              .append(csvCell(s.catById(t.categoryId).name)).append(',')
              .append(csvCell(t.account)).append(',')
              .append(csvCell(t.status)).append(',')
              .append(csvCell(String.join(";", t.tags))).append(',')
              .append(csvCell(t.notes)).append('\n');
        }
        return sb.toString();
    }

    public static String kakeiboSummary(Models.AppState s, YearMonth ym) {
        Models.Currency cur = s.cur();
        Models.SafeStats st = s.safeStats(ym, LocalDate.now());
        EnumMap<Models.Pillar, Double> pt = s.pillarTotals(ym);
        StringBuilder sb = new StringBuilder();
        sb.append("# ledger · kakeibo — ").append(Models.labelLong(ym)).append('\n');
        sb.append("- Safe-to-spend: ").append(cur.fmt(st.perDay, false, false, false)).append("/day (").append(st.daysLeft).append("d left)\n");
        sb.append("- Income: ").append(cur.fmt(st.income, false, false, false))
          .append(" · Spent: ").append(cur.fmt(st.spent, false, false, false))
          .append(" · Net: ").append(cur.fmt(st.net, false, true, false)).append('\n');
        sb.append("- No-spend days: ").append(st.noSpend).append(" (best streak ").append(st.bestStreak).append("d)\n\n");
        sb.append("Pillars:\n");
        for (Models.Pillar p : Models.Pillar.values()) {
            sb.append("- ").append(p.label).append(" (").append(p.jp).append("): ").append(cur.fmt(pt.get(p), false, false, false)).append('\n');
        }
        String note = s.reflections.get(ym.toString());
        if (note != null && !note.trim().isEmpty()) {
            sb.append("\nReflection: ").append(note.trim()).append('\n');
        }
        return sb.toString();
    }
}
