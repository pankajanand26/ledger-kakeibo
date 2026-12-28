package com.ledger.kakeibo;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class SmartParser {
    public static class Result {
        public String title, type, categoryId, account;
        public Double amount;
        public LocalDate date;
        public Models.Pillar pillar;
        public List<String> tags = new ArrayList<>();
    }

    private static final Pattern PILLAR_PAT = Pattern.compile("!(need|needs|want|wants|culture|unexpected)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TAG_PAT = Pattern.compile("#([a-zA-Z0-9_-]+)");
    private static final Pattern AMT_PAT = Pattern.compile("([+-]?)(?:[₹$€£¥]\\s*)?(\\d+(?:,\\d{2,3})*(?:\\.\\d{1,2})?)");

    private static final String[][] KW = {
        {"dining", "expense", "coffee", "espresso", "cafe", "tea", "chai", "lunch", "dinner", "brunch", "bakery", "pizza", "bistro", "restaurant", "swiggy", "zomato"},
        {"groceries", "expense", "grocer", "market", "produce", "milk", "veggies", "basket", "blinkit", "zepto"},
        {"transport", "expense", "uber", "ola", "cab", "metro", "fuel", "petrol", "gas", "ride", "auto", "bus", "parking"},
        {"utilities", "expense", "electric", "fiber", "broadband", "wifi", "water", "power", "phone", "bill"},
        {"housing", "expense", "rent", "lease", "mortgage", "maintenance"},
        {"health", "expense", "pharmacy", "doctor", "dental", "clinic", "gym", "medicine", "health"},
        {"subscriptions", "expense", "netflix", "spotify", "icloud", "cloud", "subscription", "prime"},
        {"books", "expense", "book", "course", "notebook", "ink", "class", "museum", "concert"},
        {"travel", "expense", "flight", "train", "rail", "hotel", "trip", "airport"},
        {"unexpected", "expense", "repair", "puncture", "gift", "fine", "emergency"},
        {"shopping", "expense", "shoes", "jacket", "shirt", "clothes", "amazon", "lamp"},
        {"salary", "income", "salary", "payroll", "paycheck"},
        {"freelance", "income", "freelance", "client", "invoice", "workshop", "retainer"}
    };

    public static Result parse(String raw, List<Models.Category> categories, LocalDate fallback) {
        if (raw == null || raw.trim().isEmpty()) return null;
        String w = raw.trim();
        Result r = new Result();
        r.type = "expense";
        r.date = fallback;
        r.account = "UPI";

        Matcher pm = PILLAR_PAT.matcher(w);
        StringBuffer sb = new StringBuffer();
        while (pm.find()) {
            String k = pm.group(1).toLowerCase(Locale.US);
            r.pillar = k.startsWith("need") ? Models.Pillar.NEED : (k.startsWith("want") ? Models.Pillar.WANT : Models.Pillar.fromId(k));
            pm.appendReplacement(sb, " ");
        }
        pm.appendTail(sb);
        w = sb.toString();

        Matcher tm = TAG_PAT.matcher(w);
        sb = new StringBuffer();
        while (tm.find()) {
            String low = tm.group(1).toLowerCase(Locale.US);
            Models.Category found = null;
            for (Models.Category c : categories) {
                if (c.id.equalsIgnoreCase(low) || c.name.replace(" ", "").equalsIgnoreCase(low)) { found = c; break; }
            }
            if (found != null && r.categoryId == null) {
                r.categoryId = found.id;
                r.type = found.type;
            } else if (Models.Pillar.fromId(low) != null) {
                r.pillar = Models.Pillar.fromId(low);
            } else {
                r.tags.add(low);
            }
            tm.appendReplacement(sb, " ");
        }
        tm.appendTail(sb);
        w = sb.toString();

        if (w.matches("(?i).*\\byesterday\\b.*")) {
            r.date = LocalDate.now().minusDays(1);
            w = w.replaceAll("(?i)\\byesterday\\b", " ");
        } else if (w.matches("(?i).*\\btoday\\b.*")) {
            r.date = LocalDate.now();
            w = w.replaceAll("(?i)\\btoday\\b", " ");
        }

        if (w.matches("(?i).*\\b(cc|credit)\\b.*")) { r.account = "Credit Card"; w = w.replaceAll("(?i)\\b(cc|credit)\\b", " "); }
        else if (w.matches("(?i).*\\b(dc|debit)\\b.*")) { r.account = "Debit Card"; w = w.replaceAll("(?i)\\b(dc|debit)\\b", " "); }
        else if (w.matches("(?i).*\\bcash\\b.*")) { r.account = "Cash"; w = w.replaceAll("(?i)\\bcash\\b", " "); }
        else if (w.matches("(?i).*\\bbank\\b.*")) { r.account = "Bank"; w = w.replaceAll("(?i)\\bbank\\b", " "); }
        else if (w.matches("(?i).*\\bupi\\b.*")) { r.account = "UPI"; w = w.replaceAll("(?i)\\bupi\\b", " "); }

        Matcher am = AMT_PAT.matcher(w);
        if (am.find()) {
            if ("+".equals(am.group(1))) r.type = "income";
            try { r.amount = Models.round2(Double.parseDouble(am.group(2).replace(",", ""))); } catch (Exception ignored) {}
            w = w.substring(0, am.start()) + " " + w.substring(am.end());
        }

        r.title = w.replaceAll("\\s+", " ").trim();
        if (r.categoryId == null && !r.title.isEmpty()) {
            String low = r.title.toLowerCase(Locale.US);
            outer:
            for (String[] spec : KW) {
                for (int i = 2; i < spec.length; i++) {
                    if (low.contains(spec[i])) {
                        r.categoryId = spec[0];
                        if ("income".equals(spec[1])) r.type = "income";
                        break outer;
                    }
                }
            }
        }
        if (r.categoryId == null) r.categoryId = "income".equals(r.type) ? "freelance" : "dining";
        if ("income".equals(r.type)) {
            r.pillar = null;
        } else if (r.pillar == null) {
            for (Models.Category c : categories) if (c.id.equals(r.categoryId)) { r.pillar = c.pillar; break; }
            if (r.pillar == null) r.pillar = Models.Pillar.WANT;
        }
        return r;
    }
}
