package com.ledger.kakeibo;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private Models.AppState state;
    private Theme th;
    private int activeTab = 0; // 0 cashbook, 1 calendar, 2 pillars, 3 recurring, 4 data
    private YearMonth ym = YearMonth.now();
    private LocalDate selectedDay = LocalDate.now();
    private String searchQuery = "";
    private Models.Pillar pillarFilter = null;
    private boolean incomeOnly = false;
    private String groupMode = "week"; // week | date | pillar
    private boolean confirmReset = false;
    private boolean confirmClear = false;

    private FrameLayout contentHost;
    private LinearLayout rootLayout;
    private LinearLayout topBar;
    private LinearLayout bottomNav;
    private FrameLayout fabWrap;
    private LinearLayout undoBar;
    private TextView undoMsg;
    private TextView undoBtn;
    private Runnable pendingUndo;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable hideUndoTask;

    private final Typeface SERIF = Typeface.SERIF;
    private final Typeface SERIF_ITALIC = Typeface.create(Typeface.SERIF, Typeface.ITALIC);
    private final Typeface MONO = Typeface.MONOSPACE;
    private final Typeface SANS = Typeface.SANS_SERIF;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            state = LedgerStore.load(this);
            buildAndRender();
        } catch (Throwable t) {
            showCrashFallback(t);
        }
    }

    private void showCrashFallback(Throwable t) {
        try {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            ScrollView sv = new ScrollView(this);
            sv.setBackgroundColor(0xFFFAF8F4);
            TextView tv = new TextView(this);
            tv.setPadding(36, 96, 36, 48);
            tv.setTextColor(0xFFB83227);
            tv.setTextSize(12);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextIsSelectable(true);
            tv.setText("ledger failed to start:\n\n" + sw);
            sv.addView(tv);
            setContentView(sv);
        } catch (Throwable ignored) {}
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        try {
            buildAndRender();
        } catch (Throwable t) {
            showCrashFallback(t);
        }
    }

    private void commit() {
        LedgerStore.save(this, state);
    }

    private void showToast(String msg, Runnable undo) {
        pendingUndo = undo;
        undoMsg.setText(msg);
        undoBtn.setVisibility(undo != null ? View.VISIBLE : View.GONE);
        undoBar.setVisibility(View.VISIBLE);
        if (hideUndoTask != null) handler.removeCallbacks(hideUndoTask);
        hideUndoTask = () -> { undoBar.setVisibility(View.GONE); pendingUndo = null; };
        handler.postDelayed(hideUndoTask, undo != null ? 5200 : 2800);
    }

    private void applySystemBars() {
        try {
            Window w = getWindow();
            if (w == null) return;
            View decor = w.getDecorView();
            if (Build.VERSION.SDK_INT >= 30 && decor != null) {
                WindowInsetsController c = w.getInsetsController();
                if (c != null) {
                    int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                    c.setSystemBarsAppearance(th.dark ? 0 : mask, mask);
                }
            } else if (decor != null) {
                @SuppressWarnings("deprecation")
                int flags = decor.getSystemUiVisibility();
                if (th.dark) {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                } else {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
                @SuppressWarnings("deprecation")
                int f = flags;
                decor.setSystemUiVisibility(f);
            }
            if (Build.VERSION.SDK_INT < 35) {
                w.setStatusBarColor(th.bg);
                w.setNavigationBarColor(th.surface);
            }
            w.setBackgroundDrawable(new ColorDrawable(th.bg));
        } catch (Throwable ignored) {}
    }

    private int dp(float v) { return Theme.dp(this, v); }

    private void buildAndRender() {
        th = Theme.resolve(this, state.themeMode);

        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(th.bg);

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setLayoutParams(new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        topBar = buildTopBar();
        rootLayout.addView(topBar);
        rootLayout.addView(hairline(th.border));

        contentHost = new FrameLayout(this);
        contentHost.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        rootLayout.addView(contentHost);

        rootLayout.addView(hairline(th.border));
        bottomNav = buildBottomNav();
        rootLayout.addView(bottomNav);

        outer.addView(rootLayout);

        // FAB for quick entry on Cashbook & Calendar
        fabWrap = new FrameLayout(this);
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(dp(52), dp(52));
        fabLp.gravity = Gravity.BOTTOM | Gravity.END;
        fabLp.rightMargin = dp(18);
        fabLp.bottomMargin = dp(78);
        fabWrap.setLayoutParams(fabLp);
        fabWrap.setBackground(Theme.ripple(this, th.ink, 0, 0, 14, th.withAlpha(th.surface, 0.25f)));
        fabWrap.setElevation(dp(4));
        LedgerViews.IconView plus = new LedgerViews.IconView(this, "plus", th.surface, 2.2f);
        FrameLayout.LayoutParams pLp = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER);
        fabWrap.addView(plus, pLp);
        fabWrap.setOnClickListener(v -> openEntrySheet(null, activeTab == 1 ? selectedDay : LocalDate.now()));
        outer.addView(fabWrap);

        // Floating Undo Snackbar
        undoBar = new LinearLayout(this);
        undoBar.setOrientation(LinearLayout.HORIZONTAL);
        undoBar.setGravity(Gravity.CENTER_VERTICAL);
        undoBar.setPadding(dp(16), dp(12), dp(16), dp(12));
        undoBar.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 10));
        undoBar.setElevation(dp(6));
        undoBar.setVisibility(View.GONE);
        FrameLayout.LayoutParams uLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uLp.gravity = Gravity.BOTTOM;
        uLp.leftMargin = dp(16); uLp.rightMargin = dp(16); uLp.bottomMargin = dp(76);
        undoBar.setLayoutParams(uLp);

        undoMsg = tv("", 13, th.ink, SANS, false);
        undoMsg.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        undoBar.addView(undoMsg);
        undoBtn = tv("UNDO", 12, th.success, SANS, true);
        undoBtn.setPadding(dp(12), dp(4), dp(4), dp(4));
        undoBtn.setOnClickListener(v -> {
            if (pendingUndo != null) {
                Runnable r = pendingUndo; pendingUndo = null;
                undoBar.setVisibility(View.GONE);
                r.run();
            }
        });
        undoBar.addView(undoBtn);
        outer.addView(undoBar);

        // Safe edge-to-edge WindowInsets for Android 15 (API 35) & gesture navigation
        outer.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom, left, right;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets sb = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                top = sb.top; bottom = sb.bottom; left = sb.left; right = sb.right;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
                left = insets.getSystemWindowInsetLeft();
                right = insets.getSystemWindowInsetRight();
            }
            rootLayout.setPadding(left, top, right, bottom);
            FrameLayout.LayoutParams fl = (FrameLayout.LayoutParams) fabWrap.getLayoutParams();
            fl.bottomMargin = dp(78) + bottom;
            fl.rightMargin = dp(18) + right;
            fabWrap.setLayoutParams(fl);
            FrameLayout.LayoutParams ul = (FrameLayout.LayoutParams) undoBar.getLayoutParams();
            ul.bottomMargin = dp(76) + bottom;
            ul.leftMargin = dp(16) + left;
            ul.rightMargin = dp(16) + right;
            undoBar.setLayoutParams(ul);
            return insets;
        });

        setContentView(outer);
        applySystemBars();
        outer.requestApplyInsets();
        renderActiveTab();
    }

    private void renderActiveTab() {
        contentHost.removeAllViews();
        fabWrap.setVisibility(activeTab <= 1 ? View.VISIBLE : View.GONE);
        // Refresh header & nav bar states cleanly
        ViewGroup parent = (ViewGroup) topBar.getParent();
        int idx = parent.indexOfChild(topBar);
        parent.removeViewAt(idx);
        topBar = buildTopBar();
        parent.addView(topBar, idx);

        int bIdx = parent.indexOfChild(bottomNav);
        parent.removeViewAt(bIdx);
        bottomNav = buildBottomNav();
        parent.addView(bottomNav, bIdx);

        View screen;
        switch (activeTab) {
            case 1: screen = buildCalendarScreen(); break;
            case 2: screen = buildPillarsScreen(); break;
            case 3: screen = buildRecurringScreen(); break;
            case 4: screen = buildDataScreen(); break;
            default: screen = buildCashbookScreen(); break;
        }
        contentHost.addView(screen, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private LinearLayout buildTopBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(th.bg);
        bar.setPadding(dp(16), dp(10), dp(14), dp(10));
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.HORIZONTAL);
        brand.setGravity(Gravity.BOTTOM);
        TextView word = tv("ledger", 21, th.ink, SERIF, false);
        brand.addView(word);
        TextView sub = tv(" kakeibo", 12, th.muted, SERIF_ITALIC, false);
        sub.setPadding(dp(3), 0, 0, dp(2));
        brand.addView(sub);
        brand.setOnClickListener(v -> { activeTab = 0; ym = YearMonth.now(); renderActiveTab(); });
        bar.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Search / Command trigger
        FrameLayout searchBtn = new FrameLayout(this);
        searchBtn.setBackground(Theme.ripple(this, th.surface, th.border, 1f, 8, th.withAlpha(th.ink, 0.12f)));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(dp(36), dp(34));
        sLp.rightMargin = dp(8);
        searchBtn.addView(new LedgerViews.IconView(this, "search", th.ink, 1.8f), new FrameLayout.LayoutParams(dp(17), dp(17), Gravity.CENTER));
        searchBtn.setOnClickListener(v -> openCommandSheet());
        bar.addView(searchBtn, sLp);

        // Month stepper
        LinearLayout stepper = new LinearLayout(this);
        stepper.setOrientation(LinearLayout.HORIZONTAL);
        stepper.setGravity(Gravity.CENTER_VERTICAL);
        stepper.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 8));
        stepper.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)));

        FrameLayout prev = new FrameLayout(this);
        prev.addView(new LedgerViews.IconView(this, "left", th.muted, 1.8f), new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER));
        prev.setOnClickListener(v -> { ym = ym.minusMonths(1); renderActiveTab(); });
        stepper.addView(prev, new LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.MATCH_PARENT));

        TextView mLbl = tv(Models.labelShort(ym), 11, th.ink, MONO, true);
        mLbl.setPadding(dp(2), 0, dp(2), 0);
        mLbl.setOnClickListener(v -> { ym = YearMonth.now(); renderActiveTab(); showToast("Jumped to " + Models.labelLong(ym), null); });
        stepper.addView(mLbl);

        FrameLayout next = new FrameLayout(this);
        next.addView(new LedgerViews.IconView(this, "right", th.muted, 1.8f), new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER));
        next.setOnClickListener(v -> { ym = ym.plusMonths(1); renderActiveTab(); });
        stepper.addView(next, new LinearLayout.LayoutParams(dp(28), ViewGroup.LayoutParams.MATCH_PARENT));

        bar.addView(stepper);
        return bar;
    }

    private LinearLayout buildBottomNav() {
        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setBackgroundColor(th.surface);
        nav.setPadding(dp(4), dp(6), dp(4), dp(6));
        nav.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(62)));

        String[] labels = {"Cashbook", "Calendar", "Pillars", "Recurring", "Data"};
        String[] icons = {"cashbook", "calendar", "pillars", "recurring", "data"};
        int due = state.dueCount(LocalDate.now());

        for (int i = 0; i < labels.length; i++) {
            final int tabIdx = i;
            boolean sel = activeTab == i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            if (sel) item.setBackground(Theme.roundRect(this, th.subtle, 0, 0, 10));

            FrameLayout iconBox = new FrameLayout(this);
            LedgerViews.IconView iv = new LedgerViews.IconView(this, icons[i], sel ? th.ink : th.muted, sel ? 1.9f : 1.5f);
            iconBox.addView(iv, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
            if (i == 3 && due > 0) {
                TextView badge = tv(String.valueOf(due), 9, th.bg, MONO, true);
                badge.setGravity(Gravity.CENTER);
                badge.setBackground(Theme.roundRect(this, th.warning, 0, 0, 8));
                FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.TOP | Gravity.END);
                bLp.rightMargin = dp(0); bLp.topMargin = dp(0);
                iconBox.addView(badge, bLp);
            }
            item.addView(iconBox, new LinearLayout.LayoutParams(dp(28), dp(22)));

            TextView lbl = tv(labels[i], 10, sel ? th.ink : th.muted, SANS, sel);
            lbl.setPadding(0, dp(2), 0, 0);
            item.addView(lbl);

            item.setOnClickListener(v -> { activeTab = tabIdx; renderActiveTab(); });
            nav.addView(item);
        }
        return nav;
    }

    // ================================================================
    // Screen 1: Cashbook (Safe-to-Spend Hero + Kakeibo Dotted Ledger)
    // ================================================================
    private View buildCashbookScreen() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(th.bg);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(18), dp(20), dp(96));

        Models.Currency cur = state.cur();
        Models.SafeStats st = state.safeStats(ym, LocalDate.now());
        EnumMap<Models.Pillar, Double> pt = state.pillarTotals(ym);

        // #1 Hero
        String subText = st.isPast ? (st.pool >= 0 ? "finished under target" : "finished over target")
            : (st.isCurrent ? (st.perDay >= 0 ? "safe to spend today" : "over daily target by") : "planned daily allowance");
        col.addView(tv(Models.labelLong(ym) + " · " + subText, 13, th.muted, SERIF_ITALIC, false));

        LinearLayout heroRow = new LinearLayout(this);
        heroRow.setOrientation(LinearLayout.HORIZONTAL);
        heroRow.setGravity(Gravity.BOTTOM);
        heroRow.setPadding(0, dp(4), 0, dp(4));
        double heroVal = st.isPast ? Math.abs(st.pool) : Math.abs(st.perDay);
        TextView bigNum = tv(cur.fmt(heroVal, false, false, false), 38, st.pool < 0 ? th.error : th.ink, SERIF, false);
        heroRow.addView(bigNum);
        if (st.isCurrent && st.perDay >= 0) {
            TextView daysLbl = tv("  for " + st.daysLeft + "d left", 12, th.muted, MONO, false);
            daysLbl.setPadding(0, 0, 0, dp(7));
            heroRow.addView(daysLbl);
        }
        col.addView(heroRow);

        // Formula row
        HorizontalScrollView fScroll = new HorizontalScrollView(this);
        fScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout fRow = new LinearLayout(this);
        fRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView bLink = tv(cur.fmt(st.budget, true, false, true) + " budget", 11, th.muted, MONO, false);
        bLink.getPaint().setUnderlineText(true);
        bLink.setOnClickListener(v -> { activeTab = 2; renderActiveTab(); });
        fRow.addView(bLink);
        fRow.addView(tv(" − " + cur.fmt(st.spent, true, false, true) + " spent", 11, th.muted, MONO, false));
        if (st.upcomingSum > 0) {
            TextView rLink = tv(" − " + cur.fmt(st.upcomingSum, true, false, true) + " bills (" + st.upcomingCount + ")", 11, th.warning, MONO, false);
            rLink.getPaint().setUnderlineText(true);
            rLink.setOnClickListener(v -> { activeTab = 3; renderActiveTab(); });
            fRow.addView(rLink);
        }
        if (st.isCurrent) fRow.addView(tv(" ÷ " + st.daysLeft + "d", 11, th.muted, MONO, false));
        fScroll.addView(fRow);
        col.addView(fScroll);

        // 3 Quiet Metrics
        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        metrics.setPadding(0, dp(14), 0, dp(12));
        metrics.addView(metricCol("Income", cur.fmt(st.income, true, false, true), th.success, Gravity.START));
        metrics.addView(metricCol("Net", cur.fmt(st.net, true, true, true), st.net < 0 ? th.error : th.ink, Gravity.CENTER_HORIZONTAL));
        String ns = st.noSpend + "d" + (st.streak >= 2 ? " · " + st.streak + "★" : "");
        metrics.addView(metricCol("No-spend", ns, th.ink, Gravity.END));
        col.addView(metrics);

        // Pace Bar with Today Tick
        int fillCol = st.actualPct >= 100 ? th.error : (st.actualPct >= 82 ? th.warning : th.ink);
        LedgerViews.PaceBarView pace = new LedgerViews.PaceBarView(this, th.subtle, fillCol, th.muted, st.actualPct / 100f, st.isCurrent && st.budget > 0, st.idealPct / 100f);
        col.addView(pace, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(14)));

        LinearLayout paceMeta = new LinearLayout(this);
        paceMeta.setOrientation(LinearLayout.HORIZONTAL);
        paceMeta.setPadding(0, dp(4), 0, dp(14));
        TextView pmL = tv(st.actualPct + "% of budget used", 11, th.muted, MONO, false);
        pmL.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        paceMeta.addView(pmL);
        paceMeta.addView(tv(st.isCurrent ? ("Day " + st.daysElapsed + "/" + st.daysTotal) : (state.monthTxs(ym).size() + " entries"), 11, th.muted, MONO, false));
        col.addView(paceMeta);

        // 4-Pillar Stacked Ribbon
        float[] wts = new float[4]; int[] cols = new int[4];
        Models.Pillar[] ps = Models.Pillar.values();
        for (int i = 0; i < 4; i++) { wts[i] = pt.get(ps[i]).floatValue(); cols[i] = th.pillarColor(ps[i]); }
        col.addView(new LedgerViews.PillarRibbonView(this, wts, cols, th.subtle), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(7)));

        // Pillar Filter Chips
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setPadding(0, dp(10), 0, dp(14));
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.addView(pillChip("All", pillarFilter == null && !incomeOnly, 0, () -> { pillarFilter = null; incomeOnly = false; renderActiveTab(); }));
        for (Models.Pillar p : ps) {
            boolean sel = pillarFilter == p && !incomeOnly;
            String lbl = p.label + " " + cur.fmt(pt.get(p), true, false, true);
            chips.addView(pillChip(lbl, sel, th.pillarColor(p), () -> { pillarFilter = sel ? null : p; incomeOnly = false; renderActiveTab(); }));
        }
        chips.addView(pillChip("Income", incomeOnly, th.success, () -> { pillarFilter = null; incomeOnly = !incomeOnly; renderActiveTab(); }));
        chipScroll.addView(chips);
        col.addView(chipScroll);

        col.addView(hairline(th.border));

        // Group mode switcher + active filter clear
        LinearLayout gBar = new LinearLayout(this);
        gBar.setOrientation(LinearLayout.HORIZONTAL);
        gBar.setGravity(Gravity.CENTER_VERTICAL);
        gBar.setPadding(0, dp(12), 0, dp(10));

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackground(Theme.roundRect(this, th.subtle, 0, 0, 8));
        seg.setPadding(dp(2), dp(2), dp(2), dp(2));
        for (String gm : new String[]{"week", "date", "pillar"}) {
            boolean sel = gm.equals(groupMode);
            TextView b = tv(cap(gm), 12, sel ? th.ink : th.muted, SANS, sel);
            b.setPadding(dp(11), dp(5), dp(11), dp(5));
            if (sel) b.setBackground(Theme.roundRect(this, th.surface, 0, 0, 6));
            b.setOnClickListener(v -> { groupMode = gm; renderActiveTab(); });
            seg.addView(b);
        }
        gBar.addView(seg);
        Space sp = new Space(this);
        gBar.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        if (!searchQuery.isEmpty() || pillarFilter != null || incomeOnly) {
            TextView clr = tv("Clear filter", 12, th.ink, SANS, true);
            clr.getPaint().setUnderlineText(true);
            clr.setOnClickListener(v -> { searchQuery = ""; pillarFilter = null; incomeOnly = false; renderActiveTab(); });
            gBar.addView(clr);
        }
        col.addView(gBar);

        // Filtered entries
        List<Models.Tx> filtered = new ArrayList<>();
        String q = searchQuery.trim().toLowerCase(Locale.US);
        for (Models.Tx t : state.monthTxs(ym)) {
            if (incomeOnly && !"income".equals(t.type)) continue;
            if (pillarFilter != null && state.pillarOf(t) != pillarFilter) continue;
            if (!q.isEmpty()) {
                Models.Pillar p = state.pillarOf(t);
                String hay = (t.title + " " + state.catById(t.categoryId).name + " " + (p == null ? "income" : p.id) + " " + t.account + " " + String.join(" ", t.tags) + " " + t.notes + " " + t.amount).toLowerCase(Locale.US);
                if (!hay.contains(q)) continue;
            }
            filtered.add(t);
        }
        filtered.sort((a, b) -> {
            int c = b.date.compareTo(a.date);
            return c != 0 ? c : b.id.compareTo(a.id);
        });

        // Grouping
        List<Group> groups = new ArrayList<>();
        if ("date".equals(groupMode)) {
            Map<String, List<Models.Tx>> m = new LinkedHashMap<>();
            for (Models.Tx t : filtered) m.computeIfAbsent(t.date, k -> new ArrayList<>()).add(t);
            for (Map.Entry<String, List<Models.Tx>> e : m.entrySet()) {
                groups.add(new Group(Models.shortDate(LocalDate.parse(e.getKey()), LocalDate.now()), e.getKey(), e.getValue()));
            }
        } else if ("pillar".equals(groupMode)) {
            for (Models.Pillar p : Models.Pillar.values()) {
                List<Models.Tx> sub = new ArrayList<>();
                for (Models.Tx t : filtered) if (state.pillarOf(t) == p) sub.add(t);
                if (!sub.isEmpty()) groups.add(new Group(p.label, p.jp, sub));
            }
            List<Models.Tx> incs = new ArrayList<>();
            for (Models.Tx t : filtered) if ("income".equals(t.type)) incs.add(t);
            if (!incs.isEmpty()) groups.add(new Group("Income", "収入", incs));
        } else {
            TreeMap<Integer, List<Models.Tx>> m = new TreeMap<>(Collections.reverseOrder());
            for (Models.Tx t : filtered) {
                int w = Models.weekOfMonth(LocalDate.parse(t.date));
                m.computeIfAbsent(w, k -> new ArrayList<>()).add(t);
            }
            for (Map.Entry<Integer, List<Models.Tx>> e : m.entrySet()) {
                groups.add(new Group("Week " + e.getKey(), Models.weekRange(ym, e.getKey()), e.getValue()));
            }
        }

        if (groups.isEmpty()) {
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(36), 0, dp(36));
            empty.addView(tv("A quiet page.", 17, th.ink, SERIF_ITALIC, false));
            TextView hint = tv("Tap + or search to record an entry.", 12, th.muted, SANS, false);
            hint.setPadding(0, dp(4), 0, 0);
            empty.addView(hint);
            col.addView(empty);
        } else {
            for (Group g : groups) {
                double gInc = 0, gExp = 0;
                for (Models.Tx t : g.items) { if ("income".equals(t.type)) gInc += t.amount; else gExp += t.amount; }
                LinearLayout gh = new LinearLayout(this);
                gh.setOrientation(LinearLayout.HORIZONTAL);
                gh.setGravity(Gravity.BOTTOM);
                gh.setPadding(0, dp(14), 0, dp(6));
                gh.addView(tv(g.title, 17, th.ink, SERIF, false));
                TextView gm = tv("  " + g.meta, 11, th.muted, MONO, false);
                gm.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                gh.addView(gm);
                if (gInc > 0) gh.addView(tv("+" + cur.fmt(gInc, true, false, true) + "  ", 12, th.success, MONO, false));
                if (gExp > 0) gh.addView(tv("−" + cur.fmt(gExp, true, false, true), 12, th.muted, MONO, false));
                col.addView(gh);
                col.addView(hairline(th.ink));

                for (Models.Tx t : g.items) {
                    col.addView(buildTxLeaderRow(t, () -> openEntrySheet(t, LocalDate.parse(t.date))));
                    col.addView(hairline(th.withAlpha(th.border, 0.7f)));
                }
            }
        }

        // #5 Kakeibo Monthly Reflection Note
        View div = hairline(th.border);
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1);
        dLp.topMargin = dp(24);
        col.addView(div, dLp);

        TextView rTitle = tv("Reflection · What felt worth it this month?", 14, th.ink, SERIF_ITALIC, false);
        rTitle.setPadding(0, dp(14), 0, dp(8));
        col.addView(rTitle);

        EditText refl = new EditText(this);
        refl.setText(state.reflections.getOrDefault(ym.toString(), ""));
        refl.setHint("Write a quiet note to your future self...");
        refl.setHintTextColor(th.placeholder);
        refl.setTextColor(th.ink);
        refl.setTypeface(SERIF_ITALIC);
        refl.setTextSize(14);
        refl.setMinLines(2);
        refl.setGravity(Gravity.TOP | Gravity.START);
        refl.setPadding(dp(12), dp(10), dp(12), dp(10));
        refl.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 10));
        final String key = ym.toString();
        refl.addTextChangedListener(new SimpleWatcher(s -> { state.reflections.put(key, s); commit(); }));
        col.addView(refl);

        sv.addView(col);
        return sv;
    }

    // ================================================================
    // Screen 2: Calendar Heat-Map + Day Drawer Trigger
    // ================================================================
    private View buildCalendarScreen() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(th.bg);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(18), dp(18), dp(18), dp(96));

        Models.Currency cur = state.cur();
        LocalDate today = LocalDate.now();
        Models.SafeStats st = state.safeStats(ym, today);

        col.addView(tv(Models.labelLong(ym), 26, th.ink, SERIF, false));
        TextView hint = tv("Tap any day to open its cashbook drawer or quick-log.", 12, th.muted, SANS, false);
        hint.setPadding(0, dp(3), 0, dp(12));
        col.addView(hint);

        Map<LocalDate, Double> expMap = new HashMap<>();
        Map<LocalDate, Double> incMap = new HashMap<>();
        for (Models.Tx t : state.monthTxs(ym)) {
            LocalDate d = LocalDate.parse(t.date);
            if ("expense".equals(t.type)) expMap.put(d, Models.round2(expMap.getOrDefault(d, 0.0) + t.amount));
            else incMap.put(d, Models.round2(incMap.getOrDefault(d, 0.0) + t.amount));
        }
        Set<LocalDate> dueDays = new HashSet<>();
        for (Models.Recurring r : state.recurring) {
            if (!r.paused && r.nextDue.startsWith(ym.toString())) dueDays.add(LocalDate.parse(r.nextDue));
        }
        List<Double> nz = new ArrayList<>();
        for (double v : expMap.values()) if (v > 0) nz.add(v);
        Collections.sort(nz);
        double refMax = nz.isEmpty() ? 2500 : Math.max(1000, nz.get(Math.min(nz.size() - 1, (int) (nz.size() * 0.82))));
        LocalDate peakDay = null; double peakVal = 0;
        for (Map.Entry<LocalDate, Double> e : expMap.entrySet()) {
            if (e.getValue() > peakVal) { peakVal = e.getValue(); peakDay = e.getKey(); }
        }

        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        statsRow.setPadding(0, 0, 0, dp(14));
        statsRow.addView(metricCol("No-spend", st.noSpend + "d", th.ink, Gravity.START));
        statsRow.addView(metricCol("Best streak", st.bestStreak + "d", th.ink, Gravity.CENTER_HORIZONTAL));
        statsRow.addView(metricCol("Peak day", peakDay == null ? "—" : (peakDay.getDayOfMonth() + " · " + cur.fmt(peakVal, true, false, true)), th.ink, Gravity.END));
        col.addView(statsRow);
        col.addView(hairline(th.border));

        // Day headers
        LinearLayout dh = new LinearLayout(this);
        dh.setOrientation(LinearLayout.HORIZONTAL);
        dh.setPadding(0, dp(12), 0, dp(6));
        for (String dn : new String[]{"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"}) {
            TextView tv = tv(dn, 11, th.muted, SANS, false);
            tv.setGravity(Gravity.CENTER);
            dh.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        col.addView(dh);

        int offset = ym.atDay(1).getDayOfWeek().getValue() - 1;
        List<LocalDate> cells = new ArrayList<>();
        for (int i = 0; i < offset; i++) cells.add(null);
        for (int d = 1; d <= ym.lengthOfMonth(); d++) cells.add(ym.atDay(d));
        while (cells.size() % 7 != 0) cells.add(null);

        for (int r = 0; r < cells.size(); r += 7) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            double wSum = 0;
            for (int c = 0; c < 7; c++) {
                LocalDate d = cells.get(r + c);
                FrameLayout cell = new FrameLayout(this);
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, dp(62), 1f);
                cLp.setMargins(dp(2), dp(2), dp(2), dp(2));
                cell.setLayoutParams(cLp);
                if (d != null) {
                    double exp = expMap.getOrDefault(d, 0.0);
                    double inc = incMap.getOrDefault(d, 0.0);
                    wSum += exp;
                    float alpha = exp <= 0 ? 0f : (exp / refMax < 0.35 ? 0.07f : (exp / refMax < 0.7 ? 0.14f : (exp / refMax < 1.1 ? 0.22f : 0.32f)));
                    boolean isSel = d.equals(selectedDay);
                    boolean isToday = d.equals(today);
                    boolean isFuture = d.isAfter(today);
                    cell.setBackground(Theme.roundRect(this, th.surface, isSel ? th.ink : th.border, isSel ? 1.5f : 1f, 8));
                    if (alpha > 0) {
                        View heat = new View(this);
                        heat.setBackground(Theme.roundRect(this, th.withAlpha(th.ink, alpha), 0, 0, 8));
                        cell.addView(heat, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                    }
                    if (isFuture) cell.setAlpha(0.55f);

                    LinearLayout topLine = new LinearLayout(this);
                    topLine.setOrientation(LinearLayout.HORIZONTAL);
                    topLine.setGravity(Gravity.CENTER_VERTICAL);
                    topLine.setPadding(dp(5), dp(4), dp(5), 0);
                    TextView dNum = tv(String.valueOf(d.getDayOfMonth()), 11, isToday ? th.ink : th.muted, MONO, isToday);
                    if (isToday) dNum.getPaint().setUnderlineText(true);
                    dNum.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    topLine.addView(dNum);
                    if (inc > 0) topLine.addView(dot(5, th.success));
                    if (dueDays.contains(d)) { View dd = dot(5, th.warning); LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(5), dp(5)); dl.leftMargin = dp(2); topLine.addView(dd, dl); }
                    cell.addView(topLine);

                    TextView amtTv = tv(exp > 0 ? cur.fmt(exp, true, false, true) : (!isFuture ? "·" : ""), 10, exp > 0 ? th.ink : th.muted, MONO, exp > 0);
                    amtTv.setSingleLine(true);
                    FrameLayout.LayoutParams aLp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
                    aLp.leftMargin = dp(5); aLp.bottomMargin = dp(5);
                    cell.addView(amtTv, aLp);

                    final LocalDate clicked = d;
                    cell.setOnClickListener(v -> { selectedDay = clicked; renderActiveTab(); openDaySheet(clicked); });
                }
                row.addView(cell);
            }
            col.addView(row);
            if (wSum > 0) {
                TextView wt = tv("Week " + cur.fmt(wSum, true, false, true), 10, th.muted, MONO, false);
                wt.setGravity(Gravity.END);
                wt.setPadding(0, dp(2), dp(4), dp(6));
                col.addView(wt);
            }
        }

        // Legend
        LinearLayout leg = new LinearLayout(this);
        leg.setOrientation(LinearLayout.HORIZONTAL);
        leg.setGravity(Gravity.CENTER_VERTICAL);
        leg.setPadding(dp(2), dp(14), dp(2), 0);
        leg.addView(tv("Quiet ", 11, th.muted, SANS, false));
        for (float a : new float[]{0f, 0.07f, 0.14f, 0.22f, 0.32f}) {
            FrameLayout box = new FrameLayout(this);
            box.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 3));
            if (a > 0) { View fill = new View(this); fill.setBackground(Theme.roundRect(this, th.withAlpha(th.ink, a), 0, 0, 3)); box.addView(fill); }
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(12), dp(12));
            bl.setMargins(dp(2), 0, dp(2), 0);
            leg.addView(box, bl);
        }
        TextView hi = tv(" High", 11, th.muted, SANS, false);
        hi.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        leg.addView(hi);
        leg.addView(dot(6, th.success)); leg.addView(tv(" Inc  ", 11, th.muted, SANS, false));
        leg.addView(dot(6, th.warning)); leg.addView(tv(" Due", 11, th.muted, SANS, false));
        col.addView(leg);

        sv.addView(col);
        return sv;
    }

    // ================================================================
    // Screen 3: Pillars & Budgets
    // ================================================================
    private View buildPillarsScreen() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(th.bg);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(18), dp(20), dp(40));

        Models.Currency cur = state.cur();
        EnumMap<Models.Pillar, Double> pt = state.pillarTotals(ym);
        Map<String, Double> cm = state.catExpenseTotals(ym);

        col.addView(tv("Pillars & budgets", 26, th.ink, SERIF, false));
        TextView sub = tv("Four Kakeibo pillars organize every expense into mindful intent.", 12, th.muted, SANS, false);
        sub.setPadding(0, dp(3), 0, dp(14));
        col.addView(sub);

        // Monthly cap + rollover
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, 0, 0, dp(14));
        LinearLayout limCol = new LinearLayout(this);
        limCol.setOrientation(LinearLayout.VERTICAL);
        limCol.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        limCol.addView(tv("Monthly limit (tap to edit)", 11, th.muted, SANS, false));
        limCol.addView(tv(cur.fmt(state.monthlyBudget, false, false, false), 20, th.ink, MONO, true));
        limCol.setOnClickListener(v -> showAmountDialog("Monthly budget limit", state.monthlyBudget, val -> {
            state.monthlyBudget = val; commit(); renderActiveTab(); showToast("Monthly limit updated", null);
        }));
        top.addView(limCol);
        top.addView(tv("Rollover  ", 12, th.ink, SANS, false));
        Switch sw = new Switch(this);
        sw.setChecked(state.rolloverEnabled);
        sw.setOnCheckedChangeListener((b, ch) -> { state.rolloverEnabled = ch; commit(); renderActiveTab(); });
        top.addView(sw);
        col.addView(top);

        // 2x2 Pillar Cards
        Models.Pillar[] ps = Models.Pillar.values();
        for (int r = 0; r < 4; r += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 2; c++) {
                Models.Pillar p = ps[r + c];
                double cap = 0;
                for (Models.Category cat : state.categories) if ("expense".equals(cat.type) && cat.pillar == p) cap += state.effectiveCap(cat, ym);
                double spent = pt.get(p);
                int pct = cap > 0 ? (int) Math.round((spent * 100.0) / cap) : 0;

                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(dp(14), dp(14), dp(14), dp(14));
                card.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 12));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(c == 0 ? 0 : dp(5), 0, c == 0 ? dp(5) : 0, dp(10));
                card.setLayoutParams(lp);

                LinearLayout hdr = new LinearLayout(this);
                TextView name = tv(p.label, 16, th.ink, SERIF, false);
                name.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                hdr.addView(name);
                hdr.addView(tv(p.jp, 11, th.muted, SANS, false));
                card.addView(hdr);

                TextView amt = tv(cur.fmt(spent, false, false, false), 16, (cap > 0 && spent > cap) ? th.error : th.ink, MONO, true);
                amt.setPadding(0, dp(6), 0, dp(8));
                card.addView(amt);

                card.addView(new LedgerViews.PaceBarView(this, th.subtle, pct >= 100 ? th.error : th.pillarColor(p), 0, pct / 100f, false, 0),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));

                TextView subP = tv(cap > 0 ? (pct + "% of " + cur.fmt(cap, true, false, true)) : "No cap", 11, th.muted, MONO, false);
                subP.setPadding(0, dp(4), 0, 0);
                card.addView(subP);
                row.addView(card);
            }
            col.addView(row);
        }

        // Category caps grouped by pillar
        for (Models.Pillar p : ps) {
            List<Models.Category> cats = new ArrayList<>();
            for (Models.Category c : state.categories) if ("expense".equals(c.type) && c.pillar == p) cats.add(c);
            if (cats.isEmpty()) continue;

            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(dp(14), dp(14), dp(14), dp(14));
            box.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 12));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bl.bottomMargin = dp(12);
            box.setLayoutParams(bl);
            box.addView(tv(p.label, 15, th.ink, SERIF, true));
            TextView pd = tv(p.desc, 11, th.muted, SANS, false);
            pd.setPadding(0, dp(2), 0, dp(10));
            box.addView(pd);

            for (Models.Category cat : cats) {
                double spent = cm.getOrDefault(cat.id, 0.0);
                double eff = state.effectiveCap(cat, ym);
                int pct = eff > 0 ? (int) Math.round((spent * 100.0) / eff) : 0;
                double carry = Math.max(0, Models.round2(eff - cat.budget));

                LinearLayout cr = new LinearLayout(this);
                cr.setOrientation(LinearLayout.VERTICAL);
                cr.setPadding(0, dp(6), 0, dp(6));
                LinearLayout topR = new LinearLayout(this);
                topR.setGravity(Gravity.CENTER_VERTICAL);
                topR.addView(dot(7, th.pillarColor(p)));
                TextView cn = tv("  " + cat.name + (carry > 0 ? " +" + cur.fmt(carry, true, false, true) : ""), 13, th.ink, SANS, false);
                cn.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                topR.addView(cn);
                topR.addView(tv(cur.fmt(spent, false, false, false) + " / " + cur.fmt(cat.budget, false, false, true), 12, th.muted, MONO, false));
                cr.addView(topR);
                int bc = pct >= 100 ? th.error : (pct >= 82 ? th.warning : th.pillarColor(p));
                cr.addView(new LedgerViews.PaceBarView(this, th.subtle, bc, 0, pct / 100f, false, 0),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(10)));
                cr.setOnClickListener(v -> showAmountDialog(cat.name + " monthly cap", cat.budget, val -> {
                    cat.budget = val; commit(); renderActiveTab(); showToast(cat.name + " cap updated", null);
                }));
                box.addView(cr);
            }
            col.addView(box);
        }

        // Add Category button
        Button addCatBtn = outlineBtn("+ Add custom category", v -> showAddCategoryDialog());
        col.addView(addCatBtn);

        sv.addView(col);
        return sv;
    }

    // ================================================================
    // Screen 4: Recurring Bills & Income
    // ================================================================
    private View buildRecurringScreen() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(th.bg);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(18), dp(20), dp(40));

        Models.Currency cur = state.cur();
        LocalDate today = LocalDate.now();
        String ts = today.toString();
        double mExp = 0, mInc = 0; int dueCount = 0;
        for (Models.Recurring r : state.recurring) {
            if (r.paused) continue;
            if ("expense".equals(r.type)) mExp += r.amount * r.cadence.monthlyMult;
            else mInc += r.amount * r.cadence.monthlyMult;
            if (r.nextDue.compareTo(ts) <= 0) dueCount++;
        }

        col.addView(tv("Recurring", 26, th.ink, SERIF, false));
        TextView hint = tv("Upcoming bills in the active month are deducted automatically from Safe-to-Spend.", 12, th.muted, SANS, false);
        hint.setPadding(0, dp(3), 0, dp(14));
        col.addView(hint);

        LinearLayout mRow = new LinearLayout(this);
        mRow.setPadding(0, 0, 0, dp(14));
        mRow.addView(metricCol("Committed / mo", cur.fmt(mExp, false, false, false), th.ink, Gravity.START));
        mRow.addView(metricCol("Income", cur.fmt(mInc, false, false, false), th.success, Gravity.CENTER_HORIZONTAL));
        mRow.addView(metricCol("Net fixed", cur.fmt(mInc - mExp, false, true, false), th.ink, Gravity.END));
        col.addView(mRow);

        LinearLayout actions = new LinearLayout(this);
        actions.setPadding(0, 0, 0, dp(14));
        if (dueCount > 0) {
            Button postAll = primaryBtn("Post all due (" + dueCount + ")", v -> {
                String snap = snapshot();
                int posted = 0;
                for (Models.Recurring r : state.recurring) {
                    if (!r.paused && r.nextDue.compareTo(ts) <= 0) {
                        Models.Tx t = new Models.Tx();
                        t.id = Models.newId("tx"); t.date = r.nextDue; t.type = r.type; t.title = r.title;
                        t.amount = r.amount; t.categoryId = r.categoryId; t.pillar = r.pillar; t.account = r.account;
                        t.status = "cleared"; t.tags.add("recurring"); t.notes = "Posted from " + r.cadence.label.toLowerCase() + " rule";
                        t.recurringId = r.id;
                        state.transactions.add(t);
                        r.nextDue = r.cadence.advance(LocalDate.parse(r.nextDue)).toString();
                        posted++;
                    }
                }
                commit(); renderActiveTab();
                showToast("Posted " + posted + " recurring bill(s)", () -> restoreSnapshot(snap));
            });
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pl.rightMargin = dp(8);
            actions.addView(postAll, pl);
        }
        actions.addView(outlineBtn("+ New rule", v -> openRecurringSheet(null)));
        col.addView(actions);
        col.addView(hairline(th.border));

        List<Models.Recurring> sorted = new ArrayList<>(state.recurring);
        sorted.sort((a, b) -> a.paused != b.paused ? (a.paused ? 1 : -1) : a.nextDue.compareTo(b.nextDue));

        for (Models.Recurring r : sorted) {
            boolean isOver = !r.paused && r.nextDue.compareTo(ts) < 0;
            boolean isToday = !r.paused && r.nextDue.equals(ts);
            String badge = r.paused ? "paused" : (isOver ? "overdue" : (isToday ? "due today" : null));

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            if (r.paused) item.setAlpha(0.55f);
            String right = ("income".equals(r.type) ? "+" : "−") + cur.fmt(r.amount, false, false, false);
            String sub = "Next " + r.nextDue + " (" + r.cadence.label + ") · " + state.catById(r.categoryId).name + " · " + r.account;
            item.addView(buildGenericLeaderRow(r.title, right, th.pillarColor(r.pillar), badge, isOver ? th.error : (isToday ? th.warning : th.muted),
                "income".equals(r.type) ? th.success : th.ink, sub, () -> openRecurringSheet(r)));

            LinearLayout btnRow = new LinearLayout(this);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setPadding(dp(12), 0, 0, dp(8));
            if (!r.paused) btnRow.addView(miniLink((isOver || isToday) ? "Post" : "Log now", th.ink, () -> {
                String snap = snapshot();
                Models.Tx t = new Models.Tx();
                t.id = Models.newId("tx"); t.date = r.nextDue.compareTo(ts) <= 0 ? r.nextDue : ts;
                t.type = r.type; t.title = r.title; t.amount = r.amount; t.categoryId = r.categoryId;
                t.pillar = r.pillar; t.account = r.account; t.status = "cleared"; t.tags.add("recurring"); t.notes = ""; t.recurringId = r.id;
                state.transactions.add(t);
                r.nextDue = r.cadence.advance(LocalDate.parse(r.nextDue)).toString();
                commit(); renderActiveTab();
                showToast("Posted \"" + r.title + "\"", () -> restoreSnapshot(snap));
            }));
            btnRow.addView(miniLink("Skip", th.muted, () -> {
                r.nextDue = r.cadence.advance(LocalDate.parse(r.nextDue)).toString();
                commit(); renderActiveTab(); showToast("Skipped cycle", null);
            }));
            btnRow.addView(miniLink(r.paused ? "Resume" : "Pause", th.muted, () -> { r.paused = !r.paused; commit(); renderActiveTab(); }));
            btnRow.addView(miniLink("Delete", th.error, () -> {
                String snap = snapshot();
                state.recurring.remove(r); commit(); renderActiveTab();
                showToast("Deleted \"" + r.title + "\"", () -> restoreSnapshot(snap));
            }));
            item.addView(btnRow);
            col.addView(item);
            col.addView(hairline(th.border));
        }

        sv.addView(col);
        return sv;
    }

    // ================================================================
    // Screen 5: Data & Preferences
    // ================================================================
    private View buildDataScreen() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(th.bg);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(18), dp(20), dp(40));

        col.addView(tv("Data & preferences", 26, th.ink, SERIF, false));
        TextView sub = tv("Stored offline on your device inside app-private JSON storage.", 12, th.muted, SANS, false);
        sub.setPadding(0, dp(3), 0, dp(16));
        col.addView(sub);

        // Theme selector
        LinearLayout tCard = card();
        tCard.addView(tv("Appearance", 13, th.ink, SANS, true));
        LinearLayout tSeg = new LinearLayout(this);
        tSeg.setBackground(Theme.roundRect(this, th.subtle, 0, 0, 8));
        tSeg.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams tsl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tsl.topMargin = dp(10);
        tSeg.setLayoutParams(tsl);
        String[][] modes = {{"system", "System"}, {"light", "Paper"}, {"dark", "Ink"}};
        for (String[] m : modes) {
            boolean sel = m[0].equals(state.themeMode);
            TextView b = tv(m[1], 12, sel ? th.ink : th.muted, SANS, sel);
            b.setGravity(Gravity.CENTER);
            b.setPadding(0, dp(8), 0, dp(8));
            if (sel) b.setBackground(Theme.roundRect(this, th.surface, 0, 0, 6));
            b.setOnClickListener(v -> { state.themeMode = m[0]; commit(); buildAndRender(); });
            tSeg.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        tCard.addView(tSeg);
        col.addView(tCard);

        // Currency selector
        LinearLayout cCard = card();
        cCard.addView(tv("Display currency", 13, th.ink, SANS, true));
        TextView cd = tv("Changes symbol and number grouping without converting figures.", 12, th.muted, SANS, false);
        cd.setPadding(0, dp(2), 0, dp(8));
        cCard.addView(cd);
        HorizontalScrollView cScroll = new HorizontalScrollView(this);
        cScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout cRow = new LinearLayout(this);
        for (Models.Currency c : Models.Currency.values()) {
            boolean sel = c.code.equalsIgnoreCase(state.currency);
            cRow.addView(pillChip(c.label, sel, 0, () -> { state.currency = c.code; commit(); renderActiveTab(); showToast("Currency: " + c.label, null); }));
        }
        cScroll.addView(cRow);
        cCard.addView(cScroll);
        col.addView(cCard);

        // Export card
        LinearLayout eCard = card();
        eCard.addView(tv("Export & backup", 13, th.ink, SANS, true));
        TextView ed = tv("Share spreadsheets, full backups, or your Kakeibo reflection summary.", 12, th.muted, SANS, false);
        ed.setPadding(0, dp(2), 0, dp(10));
        eCard.addView(ed);
        LinearLayout e1 = new LinearLayout(this);
        e1.addView(weightBtn(outlineBtn("Month CSV", v -> shareExportFile("ledger-" + ym + ".csv", LedgerStore.exportCsv(state, state.monthTxs(ym)), "text/csv")), true));
        e1.addView(weightBtn(outlineBtn("All CSV", v -> shareExportFile("ledger-all.csv", LedgerStore.exportCsv(state, state.transactions), "text/csv")), false));
        eCard.addView(e1);
        LinearLayout e2 = new LinearLayout(this);
        LinearLayout.LayoutParams e2l = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        e2l.topMargin = dp(8);
        e2.setLayoutParams(e2l);
        e2.addView(weightBtn(outlineBtn("Backup JSON", v -> {
            try { shareExportFile("ledger-backup-" + LocalDate.now() + ".json", LedgerStore.toJson(state), "application/json"); } catch (Exception ignored) {}
        }), true));
        e2.addView(weightBtn(outlineBtn("Share summary", v -> shareText("Kakeibo Summary — " + Models.labelLong(ym), LedgerStore.kakeiboSummary(state, ym))), false));
        eCard.addView(e2);
        col.addView(eCard);

        // Data management
        LinearLayout dCard = card();
        dCard.addView(tv(state.transactions.size() + " entries · " + state.recurring.size() + " rules · " + state.categories.size() + " categories", 12, th.muted, MONO, false));
        LinearLayout dRow = new LinearLayout(this);
        LinearLayout.LayoutParams drl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        drl.topMargin = dp(10);
        dRow.setLayoutParams(drl);
        dRow.addView(weightBtn(outlineBtn(confirmReset ? "Tap to restore" : "Reset demo", v -> {
            if (!confirmReset) { confirmReset = true; renderActiveTab(); handler.postDelayed(() -> { confirmReset = false; }, 3500); return; }
            confirmReset = false; state = Models.seed(LocalDate.now()); ym = YearMonth.now(); commit(); buildAndRender(); showToast("Demo data restored", null);
        }), true));
        Button clrBtn = outlineBtn(confirmClear ? "Tap to wipe" : "Clear all", v -> {
            if (!confirmClear) { confirmClear = true; renderActiveTab(); handler.postDelayed(() -> { confirmClear = false; }, 3500); return; }
            confirmClear = false; state.transactions.clear(); state.recurring.clear(); state.reflections.clear(); commit(); renderActiveTab(); showToast("All data cleared", null);
        });
        clrBtn.setTextColor(th.error);
        dRow.addView(weightBtn(clrBtn, false));
        dCard.addView(dRow);
        col.addView(dCard);

        sv.addView(col);
        return sv;
    }

    // ================================================================
    // Bottom Sheet 1: Command Bar (#2)
    // ================================================================
    private void openCommandSheet() {
        Dialog dlg = bottomSheetDialog();
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 16));
        wrap.setPadding(dp(20), dp(16), dp(20), dp(24));

        LinearLayout hdr = new LinearLayout(this);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = tv("Command bar", 19, th.ink, SERIF, false);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(title);
        FrameLayout cls = new FrameLayout(this);
        cls.addView(new LedgerViews.IconView(this, "close", th.muted, 1.8f), new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        cls.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(cls, new LinearLayout.LayoutParams(dp(34), dp(34)));
        wrap.addView(hdr);

        EditText inp = styledInput("coffee 280 #want · /dining · >limit 75000", false);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        il.topMargin = dp(10);
        wrap.addView(inp, il);

        TextView sh = tv("Shorthands: !need !want !culture !unexpected · +amount for income · cc/upi/cash", 11, th.muted, SANS, false);
        sh.setPadding(0, dp(6), 0, dp(10));
        wrap.addView(sh);
        wrap.addView(hairline(th.border));

        LinearLayout results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        ScrollView rScroll = new ScrollView(this);
        rScroll.addView(results);
        wrap.addView(rScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(290)));

        Runnable refresh = () -> {
            results.removeAllViews();
            String q = inp.getText().toString().trim();
            List<CmdItem> items = buildCmdItems(q, dlg);
            for (CmdItem it : items) {
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(4), dp(12), dp(4), dp(12));
                row.setBackground(Theme.ripple(this, Color.TRANSPARENT, 0, 0, 6, th.withAlpha(th.ink, 0.08f)));
                TextView l = tv(it.label, 13, th.ink, SANS, it.highlight);
                l.setSingleLine(true); l.setEllipsize(TextUtils.TruncateAt.END);
                l.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(l);
                row.addView(tv("  " + it.meta, 11, it.highlight ? th.success : th.muted, MONO, false));
                row.setOnClickListener(v -> it.run.run());
                results.addView(row);
                results.addView(hairline(th.withAlpha(th.border, 0.6f)));
            }
        };
        inp.addTextChangedListener(new SimpleWatcher(s -> refresh.run()));
        refresh.run();
        dlg.setContentView(wrap);
        dlg.show();
    }

    private List<CmdItem> buildCmdItems(String q, Dialog dlg) {
        List<CmdItem> list = new ArrayList<>();
        Models.Currency cur = state.cur();
        if (q.startsWith(">")) {
            String body = q.substring(1).trim();
            Matcher lm = Pattern.compile("^limit\\s+(\\d+(?:\\.\\d+)?)$", Pattern.CASE_INSENSITIVE).matcher(body);
            if (lm.matches()) {
                double v = Models.round2(Double.parseDouble(lm.group(1)));
                list.add(new CmdItem("Set monthly budget limit to " + cur.fmt(v, false, false, false), "limit", true, () -> {
                    state.monthlyBudget = v; commit(); dlg.dismiss(); renderActiveTab(); showToast("Budget limit updated", null);
                }));
            }
            Matcher bm = Pattern.compile("^budget\\s+([a-zA-Z&\\s]+?)\\s+(\\d+(?:\\.\\d+)?)$", Pattern.CASE_INSENSITIVE).matcher(body);
            if (bm.matches()) {
                String cn = bm.group(1).trim().toLowerCase(Locale.US);
                double v = Models.round2(Double.parseDouble(bm.group(2)));
                for (Models.Category c : state.categories) {
                    if ("expense".equals(c.type) && (c.name.toLowerCase(Locale.US).contains(cn) || c.id.toLowerCase(Locale.US).contains(cn))) {
                        list.add(new CmdItem("Set " + c.name + " cap to " + cur.fmt(v, false, false, false), "budget", true, () -> {
                            c.budget = v; commit(); dlg.dismiss(); renderActiveTab(); showToast(c.name + " cap updated", null);
                        }));
                        break;
                    }
                }
            }
            Matcher cm = Pattern.compile("^currency\\s+(inr|usd|eur|gbp|jpy)$", Pattern.CASE_INSENSITIVE).matcher(body);
            if (cm.matches()) {
                String code = cm.group(1).toUpperCase(Locale.US);
                list.add(new CmdItem("Switch currency to " + code, "pref", true, () -> {
                    state.currency = code; commit(); dlg.dismiss(); renderActiveTab(); showToast("Currency: " + code, null);
                }));
            }
            return list;
        }
        if (q.startsWith("/")) {
            String term = q.substring(1).trim();
            list.add(new CmdItem(term.isEmpty() ? "Clear cashbook filter" : "Filter cashbook for \"" + term + "\"", "filter", true, () -> {
                searchQuery = term; pillarFilter = null; incomeOnly = false; activeTab = 0; dlg.dismiss(); renderActiveTab();
            }));
            for (Models.Pillar p : Models.Pillar.values()) {
                list.add(new CmdItem("Show only " + p.label + " (" + p.jp + ")", "pillar", false, () -> {
                    searchQuery = ""; pillarFilter = p; incomeOnly = false; activeTab = 0; dlg.dismiss(); renderActiveTab();
                }));
            }
            return list;
        }
        if (!q.isEmpty()) {
            SmartParser.Result p = SmartParser.parse(q, state.categories, LocalDate.now());
            if (p != null && p.amount != null && !p.title.isEmpty()) {
                list.add(new CmdItem("Log " + p.type + ": " + p.title + " · " + cur.fmt(p.amount, false, false, false),
                    state.catById(p.categoryId).name + " · " + p.account, true, () -> {
                        String snap = snapshot();
                        Models.Tx t = new Models.Tx();
                        t.id = Models.newId("tx"); t.date = p.date.toString(); t.type = p.type; t.title = p.title;
                        t.amount = p.amount; t.categoryId = p.categoryId; t.pillar = p.pillar; t.account = p.account;
                        t.status = "cleared"; t.tags = p.tags; t.notes = "";
                        state.transactions.add(t); ym = YearMonth.from(p.date); activeTab = 0;
                        commit(); dlg.dismiss(); renderActiveTab();
                        showToast("Logged \"" + t.title + "\"", () -> restoreSnapshot(snap));
                    }));
            }
            list.add(new CmdItem("Filter cashbook for \"" + q + "\"", "search", false, () -> {
                searchQuery = q; activeTab = 0; dlg.dismiss(); renderActiveTab();
            }));
        }
        list.add(new CmdItem("Cashbook", "Hero & ledger", false, () -> { activeTab = 0; dlg.dismiss(); renderActiveTab(); }));
        list.add(new CmdItem("Calendar", "Heat-map & streaks", false, () -> { activeTab = 1; dlg.dismiss(); renderActiveTab(); }));
        list.add(new CmdItem("Pillars & Budgets", "Needs · Wants · Culture · Unexpected", false, () -> { activeTab = 2; dlg.dismiss(); renderActiveTab(); }));
        list.add(new CmdItem("Recurring Bills", state.dueCount(LocalDate.now()) + " due", false, () -> { activeTab = 3; dlg.dismiss(); renderActiveTab(); }));
        list.add(new CmdItem("Open full entry sheet", "Split / notes / tags", false, () -> { dlg.dismiss(); openEntrySheet(null, LocalDate.now()); }));
        list.add(new CmdItem("Open Today's Day Drawer", LocalDate.now().toString(), false, () -> { dlg.dismiss(); openDaySheet(LocalDate.now()); }));
        list.add(new CmdItem("Data & Preferences", "Theme / currency / export", false, () -> { activeTab = 4; dlg.dismiss(); renderActiveTab(); }));
        return list;
    }

    // ================================================================
    // Bottom Sheet 2: Day Drawer (#4)
    // ================================================================
    private void openDaySheet(LocalDate date) {
        Dialog dlg = bottomSheetDialog();
        ScrollView sv = new ScrollView(this);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 16));
        wrap.setPadding(dp(20), dp(16), dp(20), dp(24));

        String ymd = date.toString();
        Models.Currency cur = state.cur();
        List<Models.Tx> items = new ArrayList<>();
        double dExp = 0, dInc = 0;
        for (Models.Tx t : state.transactions) {
            if (ymd.equals(t.date)) { items.add(t); if ("expense".equals(t.type)) dExp += t.amount; else dInc += t.amount; }
        }
        List<Models.Recurring> dueHere = new ArrayList<>();
        for (Models.Recurring r : state.recurring) if (!r.paused && ymd.equals(r.nextDue)) dueHere.add(r);

        LinearLayout hdr = new LinearLayout(this);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout tc = new LinearLayout(this);
        tc.setOrientation(LinearLayout.VERTICAL);
        tc.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tc.addView(tv(Models.editorialDate(date), 19, th.ink, SERIF, false));
        tc.addView(tv(ymd + " · Spent " + cur.fmt(dExp, false, false, false) + (dInc > 0 ? " · In " + cur.fmt(dInc, false, false, false) : ""), 11, th.muted, MONO, false));
        hdr.addView(tc);
        FrameLayout cls = new FrameLayout(this);
        cls.addView(new LedgerViews.IconView(this, "close", th.muted, 1.8f), new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        cls.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(cls, new LinearLayout.LayoutParams(dp(34), dp(34)));
        wrap.addView(hdr);

        // Quick log row
        LinearLayout qRow = new LinearLayout(this);
        qRow.setOrientation(LinearLayout.HORIZONTAL);
        qRow.setGravity(Gravity.CENTER_VERTICAL);
        qRow.setPadding(0, dp(14), 0, dp(12));
        EditText qInp = styledInput("Tea 140 #want", false);
        qInp.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        qRow.addView(qInp);
        Button qBtn = primaryBtn("Log", v -> {
            SmartParser.Result p = SmartParser.parse(qInp.getText().toString(), state.categories, date);
            if (p == null || p.amount == null || p.title.isEmpty()) { showToast("Include title and amount", null); return; }
            Models.Tx t = new Models.Tx();
            t.id = Models.newId("tx"); t.date = ymd; t.type = p.type; t.title = p.title; t.amount = p.amount;
            t.categoryId = p.categoryId; t.pillar = p.pillar; t.account = p.account; t.status = "cleared"; t.tags = p.tags; t.notes = "";
            state.transactions.add(t); commit(); dlg.dismiss(); renderActiveTab(); openDaySheet(date);
        });
        LinearLayout.LayoutParams qbl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qbl.leftMargin = dp(8);
        qRow.addView(qBtn, qbl);
        wrap.addView(qRow);

        for (Models.Recurring r : dueHere) {
            LinearLayout dr = new LinearLayout(this);
            dr.setGravity(Gravity.CENTER_VERTICAL);
            dr.setPadding(dp(12), dp(8), dp(12), dp(8));
            dr.setBackground(Theme.roundRect(this, th.subtle, th.border, 1f, 8));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dl.bottomMargin = dp(8);
            dr.setLayoutParams(dl);
            TextView rt = tv(r.title + " · " + cur.fmt(r.amount, false, false, false), 12, th.ink, SANS, false);
            rt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            dr.addView(rt);
            dr.addView(miniLink("Post", th.warning, () -> {
                Models.Tx t = new Models.Tx();
                t.id = Models.newId("tx"); t.date = r.nextDue; t.type = r.type; t.title = r.title;
                t.amount = r.amount; t.categoryId = r.categoryId; t.pillar = r.pillar; t.account = r.account;
                t.status = "cleared"; t.tags.add("recurring"); t.notes = ""; t.recurringId = r.id;
                state.transactions.add(t); r.nextDue = r.cadence.advance(LocalDate.parse(r.nextDue)).toString();
                commit(); dlg.dismiss(); renderActiveTab(); openDaySheet(date);
            }));
            wrap.addView(dr);
        }

        wrap.addView(hairline(th.border));
        LinearLayout meta = new LinearLayout(this);
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.setPadding(0, dp(10), 0, dp(4));
        TextView cnt = tv(items.size() + " entr" + (items.size() == 1 ? "y" : "ies"), 12, th.muted, SANS, false);
        cnt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        meta.addView(cnt);
        meta.addView(miniLink("+ Full form", th.ink, () -> { dlg.dismiss(); openEntrySheet(null, date); }));
        wrap.addView(meta);

        if (items.isEmpty()) {
            TextView ns = tv("No-spend day.", 15, th.muted, SERIF_ITALIC, false);
            ns.setGravity(Gravity.CENTER);
            ns.setPadding(0, dp(24), 0, dp(24));
            wrap.addView(ns);
        } else {
            for (Models.Tx t : items) {
                wrap.addView(buildTxLeaderRow(t, () -> { dlg.dismiss(); openEntrySheet(t, date); }));
                wrap.addView(hairline(th.withAlpha(th.border, 0.6f)));
            }
        }
        sv.addView(wrap);
        dlg.setContentView(sv);
        dlg.show();
    }

    // ================================================================
    // Bottom Sheet 3: Transaction Inspector / Editor
    // ================================================================
    private void openEntrySheet(Models.Tx existing, LocalDate defaultDate) {
        Dialog dlg = bottomSheetDialog();
        ScrollView sv = new ScrollView(this);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 16));
        wrap.setPadding(dp(20), dp(16), dp(20), dp(24));

        final String[] type = {existing != null ? existing.type : "expense"};
        final Models.Pillar[] pillar = {existing != null ? (state.pillarOf(existing) != null ? state.pillarOf(existing) : Models.Pillar.WANT) : Models.Pillar.WANT};
        final LocalDate[] date = {existing != null ? LocalDate.parse(existing.date) : defaultDate};
        final String[] catId = {existing != null ? existing.categoryId : "dining"};
        final String[] acc = {existing != null ? existing.account : "UPI"};
        final String[] status = {existing != null ? existing.status : "cleared"};

        LinearLayout hdr = new LinearLayout(this);
        hdr.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = tv(existing == null ? "New entry" : "Inspect entry", 20, th.ink, SERIF, false);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hdr.addView(title);
        FrameLayout cls = new FrameLayout(this);
        cls.addView(new LedgerViews.IconView(this, "close", th.muted, 1.8f), new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        cls.setOnClickListener(v -> dlg.dismiss());
        hdr.addView(cls, new LinearLayout.LayoutParams(dp(34), dp(34)));
        wrap.addView(hdr);

        EditText amtInp = styledInput("Amount (" + state.cur().symbol + ")", true);
        amtInp.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (existing != null) amtInp.setText(existing.amount % 1 == 0 ? String.valueOf((long) existing.amount) : String.valueOf(existing.amount));

        EditText titleInp = styledInput("Merchant / description", false);
        if (existing != null) titleInp.setText(existing.title);

        EditText tagsInp = styledInput("Tags (comma separated)", false);
        if (existing != null && !existing.tags.isEmpty()) tagsInp.setText(String.join(", ", existing.tags));

        EditText notesInp = styledInput("Notes (optional)", false);
        if (existing != null) notesInp.setText(existing.notes);

        TextView dateBtn = tv(date[0].toString(), 12, th.ink, MONO, true);
        dateBtn.setGravity(Gravity.CENTER);
        dateBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        dateBtn.setBackground(Theme.roundRect(this, th.bg, th.border, 1f, 8));
        dateBtn.setOnClickListener(v -> {
            new DatePickerDialog(this, (dpv, y, m, d) -> { date[0] = LocalDate.of(y, m + 1, d); dateBtn.setText(date[0].toString()); },
                date[0].getYear(), date[0].getMonthValue() - 1, date[0].getDayOfMonth()).show();
        });

        LinearLayout typeRow = new LinearLayout(this);
        typeRow.setBackground(Theme.roundRect(this, th.subtle, 0, 0, 8));
        typeRow.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout pillarWrap = new LinearLayout(this);
        pillarWrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout catChips = new LinearLayout(this);
        LinearLayout accChips = new LinearLayout(this);
        TextView statusBtn = tv("", 12, th.ink, SANS, true);

        final Runnable[] refreshUI = new Runnable[1];
        refreshUI[0] = () -> {
            typeRow.removeAllViews();
            for (String tp : new String[]{"expense", "income"}) {
                boolean sel = tp.equals(type[0]);
                TextView b = tv(cap(tp), 13, sel ? th.ink : th.muted, SANS, sel);
                b.setGravity(Gravity.CENTER); b.setPadding(0, dp(8), 0, dp(8));
                if (sel) b.setBackground(Theme.roundRect(this, th.surface, 0, 0, 6));
                b.setOnClickListener(v -> {
                    type[0] = tp;
                    for (Models.Category c : state.categories) if (c.type.equals(tp)) { catId[0] = c.id; if (c.pillar != null) pillar[0] = c.pillar; break; }
                    refreshUI[0].run();
                });
                typeRow.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }

            pillarWrap.removeAllViews();
            pillarWrap.setVisibility("expense".equals(type[0]) ? View.VISIBLE : View.GONE);
            if ("expense".equals(type[0])) {
                pillarWrap.addView(label("Kakeibo pillar"));
                LinearLayout pr = new LinearLayout(this);
                for (Models.Pillar p : Models.Pillar.values()) {
                    boolean sel = p == pillar[0];
                    TextView b = tv(p.label, 11, sel ? th.ink : th.muted, SANS, sel);
                    b.setGravity(Gravity.CENTER); b.setPadding(dp(4), dp(8), dp(4), dp(8));
                    b.setBackground(Theme.roundRect(this, sel ? th.subtle : th.surface, sel ? th.ink : th.border, 1f, 8));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    lp.setMargins(dp(2), 0, dp(2), 0);
                    b.setOnClickListener(v -> { pillar[0] = p; refreshUI[0].run(); });
                    pr.addView(b, lp);
                }
                pillarWrap.addView(pr);
            }

            catChips.removeAllViews();
            for (Models.Category c : state.categories) {
                if (!c.type.equals(type[0])) continue;
                boolean sel = c.id.equals(catId[0]);
                catChips.addView(pillChip(c.name, sel, th.pillarColor(c.pillar), () -> { catId[0] = c.id; if (c.pillar != null) pillar[0] = c.pillar; refreshUI[0].run(); }));
            }

            accChips.removeAllViews();
            for (String a : Models.ACCOUNTS) {
                accChips.addView(pillChip(a, a.equals(acc[0]), 0, () -> { acc[0] = a; refreshUI[0].run(); }));
            }

            boolean pend = "pending".equals(status[0]);
            statusBtn.setText(pend ? "Pending" : "Cleared");
            statusBtn.setTextColor(pend ? th.warning : th.success);
            statusBtn.setBackground(Theme.roundRect(this, th.subtle, th.border, 1f, 8));
        };

        if (existing == null) {
            wrap.addView(label("Quick parse (optional)"));
            EditText smart = styledInput("Coffee 280 #want yesterday", false);
            smart.addTextChangedListener(new SimpleWatcher(s -> {
                SmartParser.Result p = SmartParser.parse(s, state.categories, defaultDate);
                if (p != null && (p.amount != null || !p.title.isEmpty())) {
                    type[0] = p.type;
                    if (p.amount != null) amtInp.setText(p.amount % 1 == 0 ? String.valueOf(p.amount.longValue()) : String.valueOf(p.amount));
                    if (!p.title.isEmpty()) titleInp.setText(p.title);
                    date[0] = p.date; dateBtn.setText(date[0].toString());
                    catId[0] = p.categoryId; if (p.pillar != null) pillar[0] = p.pillar;
                    acc[0] = p.account; if (!p.tags.isEmpty()) tagsInp.setText(String.join(", ", p.tags));
                    refreshUI[0].run();
                }
            }));
            wrap.addView(smart);
        }

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = dp(12);
        wrap.addView(typeRow, tlp);

        wrap.addView(label("Amount & date"));
        LinearLayout ad = new LinearLayout(this);
        ad.setGravity(Gravity.CENTER_VERTICAL);
        amtInp.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ad.addView(amtInp);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.leftMargin = dp(8);
        ad.addView(dateBtn, dlp);
        wrap.addView(ad);

        wrap.addView(label("Merchant / description"));
        wrap.addView(titleInp);
        wrap.addView(pillarWrap);

        wrap.addView(label("Category"));
        HorizontalScrollView cSc = new HorizontalScrollView(this); cSc.setHorizontalScrollBarEnabled(false); cSc.addView(catChips); wrap.addView(cSc);

        wrap.addView(label("Account"));
        HorizontalScrollView aSc = new HorizontalScrollView(this); aSc.setHorizontalScrollBarEnabled(false); aSc.addView(accChips); wrap.addView(aSc);

        wrap.addView(label("Tags & status"));
        LinearLayout tsRow = new LinearLayout(this);
        tsRow.setGravity(Gravity.CENTER_VERTICAL);
        tagsInp.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tsRow.addView(tagsInp);
        statusBtn.setPadding(dp(12), dp(10), dp(12), dp(10));
        statusBtn.setOnClickListener(v -> { status[0] = "pending".equals(status[0]) ? "cleared" : "pending"; refreshUI[0].run(); });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = dp(8);
        tsRow.addView(statusBtn, slp);
        wrap.addView(tsRow);

        wrap.addView(label("Notes"));
        wrap.addView(notesInp);

        refreshUI[0].run();

        // Bottom actions
        LinearLayout footer = new LinearLayout(this);
        footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(0, dp(16), 0, 0);
        if (existing != null) {
            footer.addView(miniLink("Delete", th.error, () -> {
                String snap = snapshot();
                state.transactions.remove(existing); commit(); dlg.dismiss(); renderActiveTab();
                showToast("Deleted \"" + existing.title + "\"", () -> restoreSnapshot(snap));
            }));
            footer.addView(miniLink("Copy", th.muted, () -> {
                state.transactions.add(existing.copy(Models.newId("tx"), LocalDate.now().toString()));
                commit(); dlg.dismiss(); renderActiveTab(); showToast("Duplicated for today", null);
            }));
        }
        footer.addView(new Space(this), new LinearLayout.LayoutParams(0, 1, 1f));
        footer.addView(primaryBtn(existing == null ? "Log entry" : "Save", v -> {
            double amt = 0;
            try { amt = Models.round2(Double.parseDouble(amtInp.getText().toString().trim())); } catch (Exception ignored) {}
            String ttl = titleInp.getText().toString().trim();
            if (ttl.isEmpty() || amt <= 0) { showToast("Enter a valid merchant and amount", null); return; }
            String snap = snapshot();
            Models.Tx target = existing != null ? existing : new Models.Tx();
            if (existing == null) target.id = Models.newId("tx");
            target.type = type[0]; target.amount = amt; target.date = date[0].toString(); target.title = ttl;
            target.categoryId = catId[0]; target.pillar = "income".equals(type[0]) ? null : pillar[0];
            target.account = acc[0]; target.status = status[0]; target.notes = notesInp.getText().toString().trim();
            target.tags.clear();
            for (String tg : tagsInp.getText().toString().split(",")) {
                String clean = tg.trim().toLowerCase(Locale.US).replaceAll("^#", "");
                if (!clean.isEmpty()) target.tags.add(clean);
            }
            if (existing == null) state.transactions.add(target);
            ym = YearMonth.from(date[0]);
            commit(); dlg.dismiss(); renderActiveTab();
            showToast(existing == null ? "Logged \"" + ttl + "\"" : "Entry updated", () -> restoreSnapshot(snap));
        }));
        wrap.addView(footer);

        sv.addView(wrap);
        dlg.setContentView(sv);
        dlg.show();
    }

    // ================================================================
    // Bottom Sheet 4: Recurring Rule Editor
    // ================================================================
    private void openRecurringSheet(Models.Recurring existing) {
        Dialog dlg = bottomSheetDialog();
        ScrollView sv = new ScrollView(this);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 16));
        wrap.setPadding(dp(20), dp(16), dp(20), dp(24));

        final String[] type = {existing != null ? existing.type : "expense"};
        final Models.Cadence[] cad = {existing != null ? existing.cadence : Models.Cadence.MONTHLY};
        final String[] catId = {existing != null ? existing.categoryId : "housing"};
        final String[] acc = {existing != null ? existing.account : "Bank"};
        final LocalDate[] nextDue = {existing != null ? LocalDate.parse(existing.nextDue) : LocalDate.now()};

        wrap.addView(tv(existing == null ? "New recurring rule" : "Edit rule", 20, th.ink, SERIF, false));
        EditText nameInp = styledInput("Name (e.g. Apartment Rent)", false);
        if (existing != null) nameInp.setText(existing.title);
        EditText amtInp = styledInput("Amount", true);
        amtInp.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (existing != null) amtInp.setText(String.valueOf(existing.amount % 1 == 0 ? (long) existing.amount : existing.amount));
        TextView dueBtn = tv(nextDue[0].toString(), 12, th.ink, MONO, true);
        dueBtn.setPadding(dp(12), dp(12), dp(12), dp(12));
        dueBtn.setBackground(Theme.roundRect(this, th.bg, th.border, 1f, 8));
        dueBtn.setOnClickListener(v -> new DatePickerDialog(this, (dpv, y, m, d) -> { nextDue[0] = LocalDate.of(y, m + 1, d); dueBtn.setText(nextDue[0].toString()); },
            nextDue[0].getYear(), nextDue[0].getMonthValue() - 1, nextDue[0].getDayOfMonth()).show());

        LinearLayout cadRow = new LinearLayout(this);
        LinearLayout catRow = new LinearLayout(this);
        Runnable[] ref = new Runnable[1];
        ref[0] = () -> {
            cadRow.removeAllViews();
            for (Models.Cadence c : Models.Cadence.values()) cadRow.addView(pillChip(c.label, c == cad[0], 0, () -> { cad[0] = c; ref[0].run(); }));
            catRow.removeAllViews();
            for (Models.Category c : state.categories) if (c.type.equals(type[0])) catRow.addView(pillChip(c.name, c.id.equals(catId[0]), th.pillarColor(c.pillar), () -> { catId[0] = c.id; ref[0].run(); }));
        };
        ref[0].run();

        wrap.addView(label("Name")); wrap.addView(nameInp);
        wrap.addView(label("Amount & next due"));
        LinearLayout ad = new LinearLayout(this); ad.setGravity(Gravity.CENTER_VERTICAL);
        amtInp.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        ad.addView(amtInp);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT); dlp.leftMargin = dp(8);
        ad.addView(dueBtn, dlp);
        wrap.addView(ad);
        wrap.addView(label("Cadence")); HorizontalScrollView cs = new HorizontalScrollView(this); cs.setHorizontalScrollBarEnabled(false); cs.addView(cadRow); wrap.addView(cs);
        wrap.addView(label("Category")); HorizontalScrollView ks = new HorizontalScrollView(this); ks.setHorizontalScrollBarEnabled(false); ks.addView(catRow); wrap.addView(ks);

        LinearLayout ft = new LinearLayout(this); ft.setGravity(Gravity.END); ft.setPadding(0, dp(16), 0, 0);
        ft.addView(primaryBtn("Save rule", v -> {
            double amt = 0; try { amt = Models.round2(Double.parseDouble(amtInp.getText().toString().trim())); } catch (Exception ignored) {}
            String nm = nameInp.getText().toString().trim();
            if (nm.isEmpty() || amt <= 0) { showToast("Enter valid name and amount", null); return; }
            Models.Recurring r = existing != null ? existing : new Models.Recurring();
            if (existing == null) r.id = Models.newId("rec");
            r.type = type[0]; r.title = nm; r.amount = amt; r.cadence = cad[0]; r.categoryId = catId[0];
            r.pillar = "income".equals(type[0]) ? null : state.catById(catId[0]).pillar;
            r.account = acc[0]; r.nextDue = nextDue[0].toString();
            if (existing == null) state.recurring.add(r);
            commit(); dlg.dismiss(); renderActiveTab(); showToast(existing == null ? "Added rule" : "Rule updated", null);
        }));
        wrap.addView(ft);
        sv.addView(wrap);
        dlg.setContentView(sv);
        dlg.show();
    }

    // ================================================================
    // Helper Dialogs & Sharing
    // ================================================================
    private void showAmountDialog(String title, double initial, DoubleCallback cb) {
        EditText inp = styledInput("Amount", true);
        inp.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (initial > 0) inp.setText(String.valueOf(initial % 1 == 0 ? (long) initial : initial));
        FrameLayout box = new FrameLayout(this); box.setPadding(dp(20), dp(10), dp(20), 0); box.addView(inp);
        new AlertDialog.Builder(this).setTitle(title).setView(box)
            .setPositiveButton("Save", (d, w) -> {
                double v = 0; try { v = Math.max(0, Models.round2(Double.parseDouble(inp.getText().toString().trim()))); } catch (Exception ignored) {}
                cb.call(v);
            })
            .setNegativeButton("Cancel", null).show();
    }

    private void showAddCategoryDialog() {
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL); box.setPadding(dp(20), dp(10), dp(20), 0);
        EditText nm = styledInput("Name (e.g. Pets, Ceramics)", false);
        EditText cap = styledInput("Monthly cap", true); cap.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL); cap.setText("3000");
        box.addView(nm);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); cl.topMargin = dp(8);
        box.addView(cap, cl);
        final Models.Pillar[] pil = {Models.Pillar.WANT};
        LinearLayout pr = new LinearLayout(this); pr.setPadding(0, dp(10), 0, 0);
        Runnable[] rf = new Runnable[1];
        rf[0] = () -> {
            pr.removeAllViews();
            for (Models.Pillar p : Models.Pillar.values()) pr.addView(pillChip(p.label, p == pil[0], th.pillarColor(p), () -> { pil[0] = p; rf[0].run(); }));
        };
        rf[0].run();
        HorizontalScrollView hs = new HorizontalScrollView(this); hs.setHorizontalScrollBarEnabled(false); hs.addView(pr); box.addView(hs);
        new AlertDialog.Builder(this).setTitle("New category").setView(box)
            .setPositiveButton("Add", (d, w) -> {
                String s = nm.getText().toString().trim();
                double v = 0; try { v = Math.max(0, Models.round2(Double.parseDouble(cap.getText().toString().trim()))); } catch (Exception ignored) {}
                if (!s.isEmpty()) {
                    state.categories.add(new Models.Category(Models.newId("cat"), s, "expense", pil[0], v));
                    commit(); renderActiveTab(); showToast("Added \"" + s + "\"", null);
                }
            }).setNegativeButton("Cancel", null).show();
    }

    private void shareExportFile(String filename, String content, String mime) {
        try {
            File dir = new File(getCacheDir(), "exports");
            dir.mkdirs();
            File out = new File(dir, filename);
            try (FileOutputStream fos = new FileOutputStream(out)) { fos.write(content.getBytes(StandardCharsets.UTF_8)); }
            Uri uri = Uri.parse("content://" + LedgerExportProvider.AUTHORITY + "/" + filename);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType(mime);
            i.putExtra(Intent.EXTRA_STREAM, uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Export " + filename));
        } catch (Exception e) { showToast("Could not export file", null); }
    }

    private void shareText(String title, String body) {
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, title);
        i.putExtra(Intent.EXTRA_TEXT, body);
        startActivity(Intent.createChooser(i, title));
    }

    private String snapshot() {
        try { return LedgerStore.toJson(state); } catch (Exception e) { return null; }
    }
    private void restoreSnapshot(String snap) {
        if (snap == null) return;
        try {
            File tmp = new File(getFilesDir(), "ledger_kakeibo_state.json");
            try (FileOutputStream fos = new FileOutputStream(tmp)) { fos.write(snap.getBytes(StandardCharsets.UTF_8)); }
            state = LedgerStore.load(this);
            renderActiveTab();
        } catch (Exception ignored) {}
    }

    // ================================================================
    // UI Micro-Builders
    // ================================================================
    private View buildTxLeaderRow(Models.Tx t, Runnable onClick) {
        Models.Pillar p = state.pillarOf(t);
        String badge = "pending".equals(t.status) ? "pending" : (!t.splits.isEmpty() ? "split" : null);
        String tags = t.tags.isEmpty() ? "" : (" · #" + String.join(" #", t.tags));
        String sub = t.date.substring(5) + " · " + state.catById(t.categoryId).name + " · " + t.account + tags;
        String right = ("income".equals(t.type) ? "+" : "−") + state.cur().fmt(t.amount, false, false, false);
        return buildGenericLeaderRow(t.title, right, th.pillarColor(p), badge, "pending".equals(t.status) ? th.warning : th.muted,
            "income".equals(t.type) ? th.success : th.ink, sub, onClick);
    }

    private View buildGenericLeaderRow(String left, String right, int dotColor, String badge, int badgeColor, int rightColor, String subtitle, Runnable onClick) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(2), dp(11), dp(2), dp(11));
        box.setBackground(Theme.ripple(this, Color.TRANSPARENT, 0, 0, 6, th.withAlpha(th.ink, 0.08f)));

        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(dot(7, dotColor));
        TextView lt = tv("  " + left, 14, th.ink, SANS, true);
        lt.setSingleLine(true); lt.setEllipsize(TextUtils.TruncateAt.END);
        lt.setMaxWidth(Math.max(dp(120), (int) (getResources().getDisplayMetrics().widthPixels * 0.56f)));
        line.addView(lt, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (badge != null) {
            TextView bt = tv("  " + badge, 11, badgeColor, SANS, false);
            line.addView(bt);
        }
        LedgerViews.DottedLineView dots = new LedgerViews.DottedLineView(this, th.border);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(0, dp(16), 1f);
        dl.leftMargin = dp(8); dl.rightMargin = dp(8);
        line.addView(dots, dl);
        line.addView(tv(right, 13, rightColor, MONO, true));
        box.addView(line);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView st = tv(subtitle, 11, th.muted, SANS, false);
            st.setSingleLine(true); st.setEllipsize(TextUtils.TruncateAt.END);
            st.setPadding(dp(15), dp(2), 0, 0);
            box.addView(st);
        }
        if (onClick != null) box.setOnClickListener(v -> onClick.run());
        return box;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(Theme.roundRect(this, th.surface, th.border, 1f, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private LinearLayout metricCol(String label, String val, int valColor, int gravity) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(gravity);
        c.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        c.addView(tv(label, 11, th.muted, SANS, false));
        TextView v = tv(val, 14, valColor, MONO, true);
        v.setPadding(0, dp(2), 0, 0);
        c.addView(v);
        return c;
    }

    private View pillChip(String text, boolean sel, int dotColor, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(6), dp(10), dp(6));
        row.setBackground(Theme.roundRect(this, sel ? th.subtle : th.bg, sel ? th.ink : th.border, 1f, 7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(6);
        row.setLayoutParams(lp);
        if (dotColor != 0) {
            View d = dot(6, dotColor);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(6), dp(6));
            dl.rightMargin = dp(5);
            row.addView(d, dl);
        }
        row.addView(tv(text, 11, sel ? th.ink : th.muted, SANS, sel));
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private Dialog bottomSheetDialog() {
        Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setGravity(Gravity.BOTTOM);
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        return dlg;
    }

    private EditText styledInput(String hint, boolean mono) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(th.placeholder);
        et.setTextColor(th.ink);
        et.setTypeface(mono ? MONO : SANS);
        et.setTextSize(13);
        et.setSingleLine(true);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        et.setBackground(Theme.roundRect(this, th.bg, th.border, 1f, 8));
        return et;
    }

    private Button primaryBtn(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextSize(12);
        b.setTextColor(th.surface);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setMinimumHeight(dp(36)); b.setMinHeight(dp(36));
        b.setBackground(Theme.ripple(this, th.ink, 0, 0, 8, th.withAlpha(th.surface, 0.25f)));
        b.setOnClickListener(l);
        return b;
    }

    private Button outlineBtn(String text, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text); b.setAllCaps(false); b.setTextSize(12);
        b.setTextColor(th.ink);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setMinimumHeight(dp(36)); b.setMinHeight(dp(36));
        b.setBackground(Theme.ripple(this, th.surface, th.border, 1f, 8, th.withAlpha(th.ink, 0.12f)));
        b.setOnClickListener(l);
        return b;
    }

    private View weightBtn(Button b, boolean isLeft) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isLeft) lp.rightMargin = dp(4); else lp.leftMargin = dp(4);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView miniLink(String text, int color, Runnable r) {
        TextView t = tv(text, 12, color, SANS, true);
        t.setPadding(dp(8), dp(6), dp(8), dp(6));
        t.setOnClickListener(v -> r.run());
        return t;
    }

    private TextView label(String text) {
        TextView t = tv(text, 11, th.muted, SANS, false);
        t.setPadding(0, dp(12), 0, dp(4));
        return t;
    }

    private TextView tv(String text, float sp, int color, Typeface tf, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(bold ? Typeface.create(tf, Typeface.BOLD) : tf);
        return t;
    }

    private View hairline(int color) {
        View v = new View(this);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));
        return v;
    }

    private View dot(float sizeDp, int color) {
        View d = new View(this);
        d.setBackground(Theme.roundRect(this, color, 0, 0, sizeDp));
        d.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return d;
    }

    private static String cap(String s) {
        return s == null || s.isEmpty() ? "" : (Character.toUpperCase(s.charAt(0)) + s.substring(1));
    }

    private interface DoubleCallback { void call(double v); }
    private interface StrCallback { void call(String s); }
    private static class SimpleWatcher implements TextWatcher {
        private final StrCallback cb;
        SimpleWatcher(StrCallback cb) { this.cb = cb; }
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        @Override public void afterTextChanged(Editable s) { cb.call(s.toString()); }
    }
    private static class Group {
        final String title, meta; final List<Models.Tx> items;
        Group(String title, String meta, List<Models.Tx> items) { this.title = title; this.meta = meta; this.items = items; }
    }
    private static class CmdItem {
        final String label, meta; final boolean highlight; final Runnable run;
        CmdItem(String label, String meta, boolean highlight, Runnable run) { this.label = label; this.meta = meta; this.highlight = highlight; this.run = run; }
    }
}
