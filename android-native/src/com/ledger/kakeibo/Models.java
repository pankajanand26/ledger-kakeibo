package com.ledger.kakeibo;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class Models {
    public static final String[] ACCOUNTS = {"UPI", "Bank", "Credit Card", "Debit Card", "Cash"};

    public enum Pillar {
        NEED("need", "Needs", "生存", "Housing, groceries, utilities, transit, health"),
        WANT("want", "Wants", "楽しみ", "Dining, coffee, apparel, streaming, leisure"),
        CULTURE("culture", "Culture", "教養", "Books, travel, courses, events, craft"),
        UNEXPECTED("unexpected", "Unexpected", "特別", "Repairs, gifts, medical surprises, one-offs");

        public final String id, label, jp, desc;
        Pillar(String id, String label, String jp, String desc) {
            this.id = id; this.label = label; this.jp = jp; this.desc = desc;
        }
        public static Pillar fromId(String s) {
            if (s == null) return null;
            for (Pillar p : values()) if (p.id.equalsIgnoreCase(s)) return p;
            return null;
        }
    }

    public enum Cadence {
        WEEKLY("weekly", "Weekly", 52.0 / 12.0),
        BIWEEKLY("biweekly", "Biweekly", 26.0 / 12.0),
        MONTHLY("monthly", "Monthly", 1.0),
        YEARLY("yearly", "Yearly", 1.0 / 12.0);

        public final String id, label;
        public final double monthlyMult;
        Cadence(String id, String label, double monthlyMult) {
            this.id = id; this.label = label; this.monthlyMult = monthlyMult;
        }
        public LocalDate advance(LocalDate d) {
            switch (this) {
                case WEEKLY: return d.plusWeeks(1);
                case BIWEEKLY: return d.plusWeeks(2);
                case YEARLY: return d.plusYears(1);
                default: return d.plusMonths(1);
            }
        }
        public static Cadence fromId(String s) {
            for (Cadence c : values()) if (c.id.equalsIgnoreCase(s)) return c;
            return MONTHLY;
        }
    }

    public enum Currency {
        INR("INR", "₹", "INR (₹)", new Locale("en", "IN"), 0),
        USD("USD", "$", "USD ($)", Locale.US, 2),
        EUR("EUR", "€", "EUR (€)", Locale.GERMANY, 2),
        GBP("GBP", "£", "GBP (£)", Locale.UK, 2),
        JPY("JPY", "¥", "JPY (¥)", Locale.JAPAN, 0);

        public final String code, symbol, label;
        public final Locale locale;
        public final int decimals;
        Currency(String code, String symbol, String label, Locale locale, int decimals) {
            this.code = code; this.symbol = symbol; this.label = label; this.locale = locale; this.decimals = decimals;
        }
        public static Currency fromCode(String c) {
            for (Currency x : values()) if (x.code.equalsIgnoreCase(c)) return x;
            return INR;
        }
        public String fmt(double amt, boolean compact, boolean signed, boolean trimZero) {
            double v = Math.abs(amt);
            String num;
            if (compact && v >= 1000.0) {
                if (this == INR && v >= 100000.0) {
                    double lk = v / 100000.0;
                    num = String.format(Locale.US, lk >= 10 ? "%.0f" : "%.1f", lk).replaceAll("\\.0$", "") + "L";
                } else if (v >= 1000000.0) {
                    num = String.format(Locale.US, "%.1f", v / 1000000.0).replaceAll("\\.0$", "") + "M";
                } else {
                    double k = v / 1000.0;
                    num = String.format(Locale.US, k >= 10 ? "%.0f" : "%.1f", k).replaceAll("\\.0$", "") + "k";
                }
            } else {
                NumberFormat nf = NumberFormat.getNumberInstance(locale);
                boolean hasFrac = Math.abs(v % 1.0) > 0.001;
                int d = hasFrac ? 2 : (trimZero ? 0 : decimals);
                nf.setMinimumFractionDigits(d);
                nf.setMaximumFractionDigits(hasFrac ? 2 : decimals);
                num = nf.format(v);
            }
            String sign = (signed && amt > 0) ? "+" : (amt < 0 ? "−" : "");
            return sign + symbol + num;
        }
    }

    public static class Category {
        public String id, name, type; // "expense" | "income"
        public Pillar pillar;
        public double budget;
        public Category(String id, String name, String type, Pillar pillar, double budget) {
            this.id = id; this.name = name; this.type = type; this.pillar = pillar; this.budget = budget;
        }
    }

    public static class SplitLine {
        public String categoryId;
        public double amount;
        public SplitLine(String categoryId, double amount) { this.categoryId = categoryId; this.amount = amount; }
    }

    public static class Tx {
        public String id, date, type, title, categoryId, account, status, notes, recurringId;
        public double amount;
        public Pillar pillar;
        public List<String> tags = new ArrayList<>();
        public List<SplitLine> splits = new ArrayList<>();

        public Tx copy(String newId, String newDate) {
            Tx c = new Tx();
            c.id = newId; c.date = newDate; c.type = type; c.title = title;
            c.amount = amount; c.categoryId = categoryId; c.pillar = pillar;
            c.account = account; c.status = status; c.notes = notes;
            c.recurringId = recurringId;
            c.tags = new ArrayList<>(tags);
            for (SplitLine s : splits) c.splits.add(new SplitLine(s.categoryId, s.amount));
            return c;
        }
    }

    public static class Recurring {
        public String id, type, title, categoryId, account, nextDue;
        public double amount;
        public Pillar pillar;
        public Cadence cadence = Cadence.MONTHLY;
        public boolean paused;
    }

    public static class SafeStats {
        public double budget, spent, income, net, upcomingSum, pool, perDay;
        public int upcomingCount, daysLeft, daysElapsed, daysTotal, idealPct, actualPct, noSpend, streak, bestStreak;
        public boolean isCurrent, isPast;
    }

    public static class AppState {
        public String currency = "INR";
        public double monthlyBudget = 80000.0;
        public boolean rolloverEnabled = false;
        public String themeMode = "system"; // system | light | dark
        public List<Category> categories = new ArrayList<>();
        public List<Tx> transactions = new ArrayList<>();
        public List<Recurring> recurring = new ArrayList<>();
        public Map<String, String> reflections = new HashMap<>();

        public Currency cur() { return Currency.fromCode(currency); }

        public Category catById(String id) {
            for (Category c : categories) if (c.id.equals(id)) return c;
            return new Category(id, "General", "expense", Pillar.WANT, 0);
        }

        public Pillar pillarOf(Tx t) {
            if ("income".equals(t.type)) return null;
            if (t.pillar != null) return t.pillar;
            Pillar cp = catById(t.categoryId).pillar;
            return cp != null ? cp : Pillar.WANT;
        }

        public List<Tx> monthTxs(YearMonth ym) {
            String prefix = ym.toString();
            List<Tx> out = new ArrayList<>();
            for (Tx t : transactions) if (t.date.startsWith(prefix)) out.add(t);
            return out;
        }

        public int dueCount(LocalDate today) {
            int n = 0;
            String ts = today.toString();
            for (Recurring r : recurring) if (!r.paused && r.nextDue.compareTo(ts) <= 0) n++;
            return n;
        }

        public Map<String, Double> catExpenseTotals(YearMonth ym) {
            Map<String, Double> m = new HashMap<>();
            for (Tx t : monthTxs(ym)) {
                if (!"expense".equals(t.type)) continue;
                if (!t.splits.isEmpty()) {
                    for (SplitLine s : t.splits) m.put(s.categoryId, round2(m.getOrDefault(s.categoryId, 0.0) + s.amount));
                } else {
                    m.put(t.categoryId, round2(m.getOrDefault(t.categoryId, 0.0) + t.amount));
                }
            }
            return m;
        }

        public EnumMap<Pillar, Double> pillarTotals(YearMonth ym) {
            EnumMap<Pillar, Double> m = new EnumMap<>(Pillar.class);
            for (Pillar p : Pillar.values()) m.put(p, 0.0);
            for (Tx t : monthTxs(ym)) {
                if (!"expense".equals(t.type)) continue;
                if (!t.splits.isEmpty()) {
                    for (SplitLine s : t.splits) {
                        Pillar p = catById(s.categoryId).pillar;
                        if (p == null) p = Pillar.WANT;
                        m.put(p, round2(m.get(p) + s.amount));
                    }
                } else {
                    Pillar p = pillarOf(t);
                    if (p == null) p = Pillar.WANT;
                    m.put(p, round2(m.get(p) + t.amount));
                }
            }
            return m;
        }

        public double effectiveCap(Category c, YearMonth ym) {
            if (!rolloverEnabled || c.budget <= 0) return c.budget;
            YearMonth prevYm = ym.minusMonths(1);
            if (monthTxs(prevYm).isEmpty()) return c.budget;
            double spent = catExpenseTotals(prevYm).getOrDefault(c.id, 0.0);
            return round2(c.budget + Math.max(0.0, round2(c.budget - spent)));
        }

        public SafeStats safeStats(YearMonth ym, LocalDate today) {
            SafeStats s = new SafeStats();
            List<Tx> list = monthTxs(ym);
            for (Tx t : list) {
                if ("income".equals(t.type)) s.income += t.amount;
                else s.spent += t.amount;
            }
            s.income = round2(s.income);
            s.spent = round2(s.spent);
            s.net = round2(s.income - s.spent);
            s.budget = monthlyBudget;

            YearMonth curYm = YearMonth.from(today);
            s.isCurrent = ym.equals(curYm);
            s.isPast = ym.isBefore(curYm);
            s.daysTotal = ym.lengthOfMonth();
            s.daysElapsed = s.isCurrent ? today.getDayOfMonth() : s.daysTotal;
            s.daysLeft = s.isCurrent ? Math.max(1, s.daysTotal - today.getDayOfMonth() + 1) : (s.isPast ? 0 : s.daysTotal);

            String endStr = ym.atEndOfMonth().toString();
            String startStr = ym.atDay(1).toString();
            if (!s.isPast) {
                for (Recurring r : recurring) {
                    if (r.paused || !"expense".equals(r.type)) continue;
                    boolean hit = s.isCurrent
                        ? r.nextDue.compareTo(endStr) <= 0
                        : (r.nextDue.compareTo(startStr) >= 0 && r.nextDue.compareTo(endStr) <= 0);
                    if (hit) { s.upcomingSum += r.amount; s.upcomingCount++; }
                }
            }
            s.upcomingSum = round2(s.upcomingSum);
            s.pool = round2(s.budget - s.spent - s.upcomingSum);
            s.perDay = s.daysLeft > 0 ? round2(s.pool / s.daysLeft) : s.pool;
            s.idealPct = s.isCurrent ? (int) Math.round((s.daysElapsed * 100.0) / s.daysTotal) : 100;
            s.actualPct = s.budget > 0 ? (int) Math.round((s.spent * 100.0) / s.budget) : 0;

            Set<String> spendDays = new HashSet<>();
            for (Tx t : list) if ("expense".equals(t.type)) spendDays.add(t.date);
            int run = 0;
            for (int d = 1; d <= s.daysElapsed; d++) {
                if (!spendDays.contains(ym.atDay(d).toString())) {
                    s.noSpend++; run++;
                    if (run > s.bestStreak) s.bestStreak = run;
                } else run = 0;
            }
            s.streak = run;
            return s;
        }
    }

    public static double round2(double v) { return Math.round(v * 100.0) / 100.0; }
    public static String newId(String p) { return p + "_" + UUID.randomUUID().toString().substring(0, 8); }
    public static String labelLong(YearMonth ym) { return ym.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)); }
    public static String labelShort(YearMonth ym) { return ym.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)); }
    public static String editorialDate(LocalDate d) { return d.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US)); }
    public static String shortDate(LocalDate d, LocalDate today) {
        if (d.equals(today)) return "Today";
        if (d.equals(today.minusDays(1))) return "Yesterday";
        return d.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US));
    }
    public static int weekOfMonth(LocalDate d) { return Math.min(5, (d.getDayOfMonth() - 1) / 7 + 1); }
    public static String weekRange(YearMonth ym, int w) {
        int start = (w - 1) * 7 + 1;
        int end = w == 5 ? ym.lengthOfMonth() : Math.min(ym.lengthOfMonth(), w * 7);
        return ym.format(DateTimeFormatter.ofPattern("MMM", Locale.US)) + " " + start + "–" + end;
    }

    public static List<Category> defaultCategories() {
        List<Category> c = new ArrayList<>();
        c.add(new Category("housing", "Housing", "expense", Pillar.NEED, 30000));
        c.add(new Category("groceries", "Groceries", "expense", Pillar.NEED, 12000));
        c.add(new Category("utilities", "Utilities", "expense", Pillar.NEED, 4500));
        c.add(new Category("transport", "Transport", "expense", Pillar.NEED, 5000));
        c.add(new Category("health", "Health", "expense", Pillar.NEED, 4000));
        c.add(new Category("dining", "Dining & Coffee", "expense", Pillar.WANT, 7500));
        c.add(new Category("shopping", "Shopping", "expense", Pillar.WANT, 7000));
        c.add(new Category("subscriptions", "Subscriptions", "expense", Pillar.WANT, 2500));
        c.add(new Category("books", "Books & Learning", "expense", Pillar.CULTURE, 2500));
        c.add(new Category("travel", "Travel", "expense", Pillar.CULTURE, 6000));
        c.add(new Category("unexpected", "Repairs & Gifts", "expense", Pillar.UNEXPECTED, 4000));
        c.add(new Category("salary", "Salary", "income", null, 0));
        c.add(new Category("freelance", "Freelance", "income", null, 0));
        c.add(new Category("other_inc", "Other Income", "income", null, 0));
        return c;
    }

    private static Tx mkTx(YearMonth ym, int day, int maxDay, String type, String title, double amt, String catId, Pillar pil, String acc, String status, String[] tags, String notes) {
        Tx t = new Tx();
        t.id = newId("tx");
        t.date = ym.atDay(Math.min(day, maxDay)).toString();
        t.type = type; t.title = title; t.amount = amt;
        t.categoryId = catId; t.pillar = "income".equals(type) ? null : pil;
        t.account = acc; t.status = status;
        if (tags != null) Collections.addAll(t.tags, tags);
        t.notes = notes == null ? "" : notes;
        return t;
    }

    private static Recurring mkRec(String type, String title, double amt, String catId, Pillar pil, String acc, Cadence cad, String nextDue) {
        Recurring r = new Recurring();
        r.id = newId("rec"); r.type = type; r.title = title; r.amount = amt;
        r.categoryId = catId; r.pillar = "income".equals(type) ? null : pil;
        r.account = acc; r.cadence = cad; r.nextDue = nextDue; r.paused = false;
        return r;
    }

    public static AppState seed(LocalDate today) {
        AppState s = new AppState();
        s.categories = defaultCategories();
        YearMonth m0 = YearMonth.from(today);
        YearMonth m1 = m0.minusMonths(1);
        int max0 = Math.max(1, today.getDayOfMonth());
        int max1 = m1.lengthOfMonth();

        // Previous month
        s.transactions.add(mkTx(m1, 1, max1, "income", "Monthly Salary", 115000, "salary", null, "Bank", "cleared", null, ""));
        s.transactions.add(mkTx(m1, 14, max1, "income", "UI Audit Retainer", 16500, "freelance", null, "Bank", "cleared", new String[]{"client"}, ""));
        s.transactions.add(mkTx(m1, 2, max1, "expense", "Apartment Rent", 28000, "housing", Pillar.NEED, "Bank", "cleared", new String[]{"fixed"}, ""));
        s.transactions.add(mkTx(m1, 4, max1, "expense", "Green Basket Groceries", 3420, "groceries", Pillar.NEED, "UPI", "cleared", null, ""));
        s.transactions.add(mkTx(m1, 7, max1, "expense", "Apex Fiber Broadband", 999, "utilities", Pillar.NEED, "UPI", "cleared", new String[]{"bills"}, ""));
        s.transactions.add(mkTx(m1, 8, max1, "expense", "Electricity Bill", 2140, "utilities", Pillar.NEED, "UPI", "cleared", new String[]{"bills"}, ""));
        s.transactions.add(mkTx(m1, 11, max1, "expense", "Dinner at Spice Courtyard", 2380, "dining", Pillar.WANT, "Credit Card", "cleared", null, ""));
        s.transactions.add(mkTx(m1, 13, max1, "expense", "Metro Smart Card", 1200, "transport", Pillar.NEED, "UPI", "cleared", null, ""));
        s.transactions.add(mkTx(m1, 15, max1, "expense", "Cloud & Media Suite", 1699, "subscriptions", Pillar.WANT, "Credit Card", "cleared", null, ""));
        s.transactions.add(mkTx(m1, 17, max1, "expense", "Design Anthology Book", 1150, "books", Pillar.CULTURE, "Debit Card", "cleared", null, ""));
        s.transactions.add(mkTx(m1, 20, max1, "expense", "Weekly Produce Run", 2980, "groceries", Pillar.NEED, "UPI", "cleared", null, ""));
        s.transactions.add(mkTx(m1, 22, max1, "expense", "Running Shoes", 4890, "shopping", Pillar.WANT, "Credit Card", "cleared", null, ""));
        s.transactions.add(mkTx(m1, 24, max1, "expense", "Physio Checkup", 1800, "health", Pillar.NEED, "Debit Card", "cleared", null, ""));
        s.transactions.add(mkTx(m1, 27, max1, "expense", "Sister Birthday Gift", 2400, "unexpected", Pillar.UNEXPECTED, "Credit Card", "cleared", null, ""));

        // Current month
        s.transactions.add(mkTx(m0, 1, max0, "income", "Monthly Salary", 115000, "salary", null, "Bank", "cleared", null, "December payroll"));
        s.transactions.add(mkTx(m0, 2, max0, "expense", "Apartment Rent", 28000, "housing", Pillar.NEED, "Bank", "cleared", new String[]{"fixed"}, "Lease auto-debit"));
        s.transactions.add(mkTx(m0, 2, max0, "expense", "Morning Filter Coffee", 220, "dining", Pillar.WANT, "UPI", "cleared", null, ""));
        s.transactions.add(mkTx(m0, 4, max0, "expense", "Green Basket Groceries", 3180, "groceries", Pillar.NEED, "UPI", "cleared", null, ""));
        s.transactions.add(mkTx(m0, 6, max0, "expense", "Electricity Bill", 2280, "utilities", Pillar.NEED, "UPI", "cleared", new String[]{"bills"}, ""));
        s.transactions.add(mkTx(m0, 7, max0, "expense", "Apex Fiber Broadband", 999, "utilities", Pillar.NEED, "UPI", "cleared", new String[]{"bills"}, ""));
        s.transactions.add(mkTx(m0, 7, max0, "expense", "Metro Smart Card", 1000, "transport", Pillar.NEED, "UPI", "cleared", null, ""));
        Tx splitTx = mkTx(m0, 9, max0, "expense", "Warehouse Club Haul", 4450, "groceries", Pillar.NEED, "Credit Card", "cleared", null, "Split groceries + home");
        splitTx.splits.add(new SplitLine("groceries", 2950));
        splitTx.splits.add(new SplitLine("shopping", 1500));
        s.transactions.add(splitTx);
        s.transactions.add(mkTx(m0, 10, max0, "income", "Quarterly Interest", 1450, "other_inc", null, "Bank", "cleared", new String[]{"savings"}, ""));
        s.transactions.add(mkTx(m0, 11, max0, "expense", "Bistro Lunch with Team", 1640, "dining", Pillar.WANT, "Credit Card", "cleared", new String[]{"work"}, ""));
        s.transactions.add(mkTx(m0, 12, max0, "income", "Design Workshop Fee", 22000, "freelance", null, "Bank", "cleared", new String[]{"client"}, ""));
        s.transactions.add(mkTx(m0, 14, max0, "expense", "Artisan Bakery", 680, "dining", Pillar.WANT, "UPI", "cleared", null, ""));
        s.transactions.add(mkTx(m0, 15, max0, "expense", "Music & Cloud Storage", 899, "subscriptions", Pillar.WANT, "Credit Card", "cleared", new String[]{"recurring"}, ""));
        s.transactions.add(mkTx(m0, 15, max0, "expense", "The Architecture of Money", 780, "books", Pillar.CULTURE, "Debit Card", "cleared", new String[]{"reading"}, ""));
        s.transactions.add(mkTx(m0, 17, max0, "expense", "Fresh Produce & Dairy", 2460, "groceries", Pillar.NEED, "UPI", "cleared", null, ""));
        s.transactions.add(mkTx(m0, 18, max0, "expense", "Winter Jacket", 5200, "shopping", Pillar.WANT, "Credit Card", "cleared", new String[]{"apparel"}, ""));
        s.transactions.add(mkTx(m0, 19, max0, "expense", "Intercity Train Tickets", 3640, "travel", Pillar.CULTURE, "Credit Card", "cleared", new String[]{"holiday"}, ""));
        s.transactions.add(mkTx(m0, 21, max0, "expense", "Bike Tire Repair", 480, "unexpected", Pillar.UNEXPECTED, "Cash", "cleared", new String[]{"repair"}, ""));
        s.transactions.add(mkTx(m0, 21, max0, "expense", "Fuel Refill", 1900, "transport", Pillar.NEED, "Credit Card", "cleared", null, ""));
        s.transactions.add(mkTx(m0, 23, max0, "expense", "Family Dinner", 2890, "dining", Pillar.WANT, "Credit Card", "cleared", new String[]{"social"}, ""));
        s.transactions.add(mkTx(m0, 24, max0, "expense", "Corner Grocer", 1320, "groceries", Pillar.NEED, "Cash", "cleared", null, ""));
        s.transactions.add(mkTx(m0, 26, max0, "expense", "Dental Cleaning", 1500, "health", Pillar.NEED, "Debit Card", "cleared", null, ""));
        s.transactions.add(mkTx(m0, 27, max0, "expense", "Notebook & Fountain Ink", 920, "books", Pillar.CULTURE, "UPI", "pending", new String[]{"stationery"}, ""));
        s.transactions.add(mkTx(m0, 28, max0, "expense", "Neighborhood Roasters", 290, "dining", Pillar.WANT, "UPI", "cleared", null, ""));

        s.recurring.add(mkRec("income", "Monthly Salary", 115000, "salary", null, "Bank", Cadence.MONTHLY, m0.plusMonths(1).atDay(1).toString()));
        s.recurring.add(mkRec("expense", "Apartment Rent", 28000, "housing", Pillar.NEED, "Bank", Cadence.MONTHLY, m0.plusMonths(1).atDay(2).toString()));
        s.recurring.add(mkRec("expense", "Apex Fiber Broadband", 999, "utilities", Pillar.NEED, "UPI", Cadence.MONTHLY, m0.plusMonths(1).atDay(7).toString()));
        s.recurring.add(mkRec("expense", "Gym Membership", 1800, "health", Pillar.NEED, "Credit Card", Cadence.MONTHLY, today.toString()));
        s.recurring.add(mkRec("expense", "Design Tool Suite", 799, "subscriptions", Pillar.WANT, "Credit Card", Cadence.MONTHLY, today.minusDays(2).toString()));
        s.recurring.add(mkRec("expense", "Domain Renewal", 4200, "subscriptions", Pillar.WANT, "Credit Card", Cadence.YEARLY, m0.plusMonths(2).atDay(15).toString()));

        s.reflections.put(m0.toString(), "Rent and groceries stayed steady. Dining ticked up during holiday week — brew coffee at home and keep the final days quiet.");
        return s;
    }
}
