package com.example.archlauncher;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    // name, background, bar, accent, (unused), menu label, (unused)
    static final String[][] THEMES = {
        {"arch",     "#0B0F14", "#11161D", "#1793D1", "0", "arch",    "0"},
        {"gnome",    "#241F31", "#1A1A1A", "#3584E4", "1", "Apps",    "1"},
        {"cinnamon", "#2B2F33", "#1F2326", "#8FBF5A", "0", "Menu",    "0"},
        {"kde",      "#232629", "#31363B", "#3DAEE9", "0", "Kickoff", "1"}
    };

    SharedPreferences prefs;
    PackageManager pm;
    FrameLayout top;
    LinearLayout root, topBar, bottomBar, win, titleBar, menu, web;
    FrameLayout content;
    GridView menuGrid, deskGrid;
    ScrollView scroll;
    TextView out, winTitle, hint, panicView;
    EditText in, search;
    android.webkit.WebView wv;
    BaseAdapter menuAd, deskAd;
    List<ResolveInfo> apps = new ArrayList<>();
    List<ResolveInfo> shown = new ArrayList<>();
    List<ResolveInfo> pinned = new ArrayList<>();
    List<TextView> clocks = new ArrayList<>();
    HashMap<String, String> labels = new HashMap<>();
    HashMap<String, Drawable> icons = new HashMap<>();
    String[] t = THEMES[0];
    boolean maxed = false;
    boolean panicking = false;
    String clockFmt = "EEE HH:mm";
    Handler h = new Handler(Looper.getMainLooper());
    Runnable tickR = this::tick;

    class AppAdapter extends BaseAdapter {
        final java.util.function.Supplier<List<ResolveInfo>> src;
        AppAdapter(java.util.function.Supplier<List<ResolveInfo>> s) { src = s; }
        public int getCount() { return src.get().size(); }
        public Object getItem(int i) { return src.get().get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View cv, ViewGroup parent) {
            String k = key(src.get().get(i));
            LinearLayout l;
            ImageView iv;
            TextView tx;
            if (cv == null) {
                l = new LinearLayout(MainActivity.this);
                l.setOrientation(LinearLayout.VERTICAL);
                l.setGravity(Gravity.CENTER);
                iv = new ImageView(MainActivity.this);
                l.addView(iv, new LinearLayout.LayoutParams(dp(48), dp(48)));
                tx = tv("", Color.WHITE);
                tx.setTextSize(11);
                tx.setShadowLayer(4f, 0f, 1f, Color.BLACK);
                tx.setSingleLine(true);
                tx.setEllipsize(TextUtils.TruncateAt.END);
                tx.setGravity(Gravity.CENTER);
                l.addView(tx);
            } else {
                l = (LinearLayout) cv;
                iv = (ImageView) l.getChildAt(0);
                tx = (TextView) l.getChildAt(1);
            }
            iv.setImageDrawable(icons.get(k));
            tx.setText(labels.get(k));
            return l;
        }
    }

    @Override protected void attachBaseContext(Context base) {
        int d = base.getSharedPreferences("l", 0).getInt("dpi", 0);
        if (d > 0) {
            android.content.res.Configuration c =
                new android.content.res.Configuration(base.getResources().getConfiguration());
            c.densityDpi = d;
            base = base.createConfigurationContext(c);
        }
        super.attachBaseContext(base);
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        pm = getPackageManager();
        prefs = getSharedPreferences("l", 0);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setFitsSystemWindows(true);
        topBar = new LinearLayout(this);
        bottomBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        content = new FrameLayout(this);

        // desktop icons
        deskGrid = new GridView(this);
        deskGrid.setNumColumns(4);
        deskGrid.setVerticalSpacing(dp(12));
        deskGrid.setPadding(dp(8), dp(12), dp(8), dp(8));
        deskAd = new AppAdapter(() -> pinned);
        deskGrid.setAdapter(deskAd);
        deskGrid.setOnItemClickListener((p, v, i, id) -> launch(pinned.get(i)));
        deskGrid.setOnItemLongClickListener((p, v, i, id) -> { choose(pinned.get(i), true); return true; });
        hint = tv("Desktop is empty.\nTap + to add apps.", Color.LTGRAY);
        hint.setGravity(Gravity.CENTER);

        // terminal window
        win = new LinearLayout(this);
        win.setOrientation(LinearLayout.VERTICAL);
        win.setClipToOutline(true);
        titleBar = new LinearLayout(this);
        titleBar.setGravity(Gravity.CENTER_VERTICAL);
        winTitle = tv("Terminal", Color.WHITE);
        titleBar.setOnTouchListener(new View.OnTouchListener() {
            float dx, dy;
            public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    dx = win.getX() - e.getRawX();
                    dy = win.getY() - e.getRawY();
                } else if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    win.setX(e.getRawX() + dx);
                    win.setY(e.getRawY() + dy);
                }
                return true;
            }
        });
        scroll = new ScrollView(this);
        out = new TextView(this);
        out.setTypeface(Typeface.MONOSPACE);
        out.setTextSize(12);
        out.setPadding(dp(12), dp(8), dp(12), dp(8));
        scroll.addView(out);
        in = new EditText(this);
        in.setTypeface(Typeface.MONOSPACE);
        in.setSingleLine(true);
        in.setHint("$ type a command");
        in.setImeOptions(EditorInfo.IME_ACTION_DONE);
        in.setBackgroundColor(Color.TRANSPARENT);
        in.setPadding(dp(12), dp(10), dp(12), dp(10));
        in.setOnEditorActionListener((v, a, e) -> {
            String s = in.getText().toString();
            in.setText("");
            run(s);
            return true;
        });
        win.addView(titleBar, new LinearLayout.LayoutParams(-1, -2));
        win.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        win.addView(in, new LinearLayout.LayoutParams(-1, -2));

        // start menu
        menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setClipToOutline(true);
        menu.setPadding(dp(8), dp(8), dp(8), dp(8));
        search = new EditText(this);
        search.setSingleLine(true);
        search.setHint("Search apps");
        search.setTextColor(Color.WHITE);
        search.setHintTextColor(Color.GRAY);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b2, int c) {}
            public void onTextChanged(CharSequence s, int a, int b2, int c) { filter(s.toString()); }
            public void afterTextChanged(Editable s) {}
        });
        menuGrid = new GridView(this);
        menuGrid.setNumColumns(3);
        menuGrid.setVerticalSpacing(dp(10));
        menuAd = new AppAdapter(() -> shown);
        menuGrid.setAdapter(menuAd);
        menuGrid.setOnItemClickListener((p, v, i, id) -> { launch(shown.get(i)); showMenu(false); });
        menuGrid.setOnItemLongClickListener((p, v, i, id) -> { choose(shown.get(i), false); return true; });
        menu.addView(search, new LinearLayout.LayoutParams(-1, -2));
        menu.addView(menuGrid, new LinearLayout.LayoutParams(-1, 0, 1f));
        menu.setVisibility(View.GONE);

        // google window
        web = new LinearLayout(this);
        web.setOrientation(LinearLayout.VERTICAL);
        web.setBackgroundColor(Color.BLACK);
        LinearLayout wbar = new LinearLayout(this);
        wbar.setBackgroundColor(Color.parseColor("#1A1A1A"));
        wbar.setGravity(Gravity.CENTER_VERTICAL);
        TextView wback = tv("\u2190", Color.WHITE);
        wback.setOnClickListener(v -> { if (wv.canGoBack()) wv.goBack(); });
        TextView wclose = tv("\u2715", Color.WHITE);
        wclose.setOnClickListener(v -> showWeb(false));
        wbar.addView(wback);
        wbar.addView(tv("Google", Color.WHITE), new LinearLayout.LayoutParams(0, -2, 1f));
        wbar.addView(wclose);
        wv = new android.webkit.WebView(this);
        wv.getSettings().setJavaScriptEnabled(true);
        wv.setWebViewClient(new android.webkit.WebViewClient());
        web.addView(wbar, new LinearLayout.LayoutParams(-1, -2));
        web.addView(wv, new LinearLayout.LayoutParams(-1, 0, 1f));
        web.setVisibility(View.GONE);

        content.addView(deskGrid, new FrameLayout.LayoutParams(-1, -1));
        content.addView(hint, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(-1, dp(340), Gravity.TOP);
        wl.setMargins(dp(10), dp(20), dp(10), 0);
        content.addView(win, wl);
        FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(dp(300), dp(440), Gravity.BOTTOM | Gravity.START);
        ml.setMargins(dp(10), 0, 0, dp(6));
        content.addView(menu, ml);
        content.addView(web, new FrameLayout.LayoutParams(-1, -1));
        root.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(bottomBar, new LinearLayout.LayoutParams(-1, -2));

        // full-screen kernel panic overlay
        panicView = new TextView(this);
        panicView.setBackgroundColor(Color.BLACK);
        panicView.setTextColor(Color.WHITE);
        panicView.setTypeface(Typeface.MONOSPACE);
        panicView.setTextSize(9.5f);
        panicView.setPadding(dp(8), dp(30), dp(8), dp(8));
        panicView.setClickable(true);
        panicView.setVisibility(View.GONE);

        top = new FrameLayout(this);
        top.addView(root, new FrameLayout.LayoutParams(-1, -1));
        top.addView(panicView, new FrameLayout.LayoutParams(-1, -1));
        setContentView(top);

        loadApps();
        applyTheme(prefs.getString("theme", "kde"));
        applyOrientation(prefs.getString("orient", "auto"));
        print("Arch Linux " + System.getProperty("os.version", "6.6") + " (tty1)");
        print("Type 'help' for commands, 'neofetch' for system info.\n");
    }

    @Override protected void onResume() { super.onResume(); loadApps(); }

    @Override public void onBackPressed() {
        if (panicking) return;
        if (web.getVisibility() == View.VISIBLE) {
            if (wv.canGoBack()) wv.goBack(); else showWeb(false);
        } else if (menu.getVisibility() == View.VISIBLE) showMenu(false);
        else if (win.getVisibility() == View.VISIBLE) showTerm(false);
    }

    String key(ResolveInfo r) {
        return r.activityInfo.packageName + "/" + r.activityInfo.name;
    }

    void loadApps() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        apps = new ArrayList<>(pm.queryIntentActivities(i, 0));
        apps.removeIf(r -> r.activityInfo.packageName.equals(getPackageName()));
        for (ResolveInfo r : apps) {
            String k = key(r);
            if (!labels.containsKey(k)) {
                labels.put(k, String.valueOf(r.loadLabel(pm)));
                icons.put(k, r.loadIcon(pm));
            }
        }
        Collections.sort(apps, (a, b) ->
            labels.get(key(a)).compareToIgnoreCase(labels.get(key(b))));
        filter(search == null ? "" : search.getText().toString());
        loadPins();
    }

    void filter(String q) {
        q = q.toLowerCase().trim();
        shown = new ArrayList<>();
        for (ResolveInfo r : apps)
            if (q.isEmpty() || labels.get(key(r)).toLowerCase().contains(q)) shown.add(r);
        if (menuAd != null) menuAd.notifyDataSetChanged();
    }

    void loadPins() {
        String s = prefs.getString("pins", "");
        pinned = new ArrayList<>();
        if (!s.isEmpty()) {
            for (String k : s.split("\n")) {
                for (ResolveInfo r : apps) {
                    if (key(r).equals(k)) { pinned.add(r); break; }
                }
            }
        }
        refreshDesk();
    }

    void refreshDesk() {
        if (deskAd != null) deskAd.notifyDataSetChanged();
        if (hint != null) hint.setVisibility(pinned.isEmpty() ? View.VISIBLE : View.GONE);
        if (bottomBar != null && bottomBar.getChildCount() > 0) buildBars();
    }

    void savePins() {
        StringBuilder sb = new StringBuilder();
        for (ResolveInfo r : pinned) sb.append(key(r)).append("\n");
        prefs.edit().putString("pins", sb.toString().trim()).apply();
    }

    boolean isPinned(ResolveInfo r) {
        for (ResolveInfo x : pinned) if (key(x).equals(key(r))) return true;
        return false;
    }

    void pin(ResolveInfo r) {
        if (isPinned(r)) return;
        pinned.add(r);
        savePins();
        refreshDesk();
    }

    void unpin(ResolveInfo r) {
        for (int i = 0; i < pinned.size(); i++) {
            if (key(pinned.get(i)).equals(key(r))) { pinned.remove(i); break; }
        }
        savePins();
        refreshDesk();
    }

    void choose(ResolveInfo r, boolean onDesk) {
        String[] items = {onDesk ? "Remove from desktop" : "Pin to desktop", "App info"};
        new android.app.AlertDialog.Builder(this)
            .setTitle(labels.get(key(r)))
            .setItems(items, (d, w) -> {
                if (w == 0) { if (onDesk) unpin(r); else pin(r); }
                else startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + r.activityInfo.packageName)));
            }).show();
    }

    void addApps() {
        final String[] names = new String[apps.size()];
        final boolean[] on = new boolean[apps.size()];
        for (int i = 0; i < apps.size(); i++) {
            names[i] = labels.get(key(apps.get(i)));
            on[i] = isPinned(apps.get(i));
        }
        new android.app.AlertDialog.Builder(this)
            .setTitle("Add apps to desktop")
            .setMultiChoiceItems(names, on, (d, w, c) -> on[w] = c)
            .setPositiveButton("Done", (d, w) -> {
                pinned = new ArrayList<>();
                for (int i = 0; i < on.length; i++) if (on[i]) pinned.add(apps.get(i));
                savePins();
                refreshDesk();
            }).show();
    }

    void showSettings() {
        final int cur = getResources().getDisplayMetrics().densityDpi;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(12), dp(20), dp(4));
        TextView themeLbl = new TextView(this);
        themeLbl.setText("Desktop theme (tap one):");
        LinearLayout row = new LinearLayout(this);
        for (final String[] th : THEMES) {
            TextView tb = tv(th[0], Color.parseColor(th[3]));
            tb.setOnClickListener(v -> applyTheme(th[0]));
            row.addView(tb);
        }
        final TextView lbl = new TextView(this);
        lbl.setPadding(0, dp(12), 0, 0);
        lbl.setText("Display DPI: " + cur);
        final android.widget.SeekBar sk = new android.widget.SeekBar(this);
        sk.setMax(400);
        sk.setProgress(Math.max(0, Math.min(400, cur - 200)));
        sk.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(android.widget.SeekBar s, int p, boolean u) {
                lbl.setText("Display DPI: " + (p + 200));
            }
            public void onStartTrackingTouch(android.widget.SeekBar s) {}
            public void onStopTrackingTouch(android.widget.SeekBar s) {}
        });
        box.addView(themeLbl);
        box.addView(row);
        box.addView(lbl);
        box.addView(sk);
        new android.app.AlertDialog.Builder(this)
            .setTitle("Settings")
            .setView(box)
            .setPositiveButton("Apply DPI", (d, w) -> setDpi(sk.getProgress() + 200))
            .setNeutralButton("Reset DPI", (d, w) -> setDpi(0))
            .setNegativeButton("Close", null)
            .show();
    }

    void setDpi(int d) {
        prefs.edit().putInt("dpi", d).apply();
        recreate();
    }

    void showWeb(boolean g) {
        web.setVisibility(g ? View.VISIBLE : View.GONE);
        if (g && wv.getUrl() == null) wv.loadUrl("https://www.google.com");
        if (!g) hideKb();
    }

    void openWeb(String u) {
        wv.loadUrl(u);
        showWeb(true);
    }

    void launch(ResolveInfo r) {
        Intent i = pm.getLaunchIntentForPackage(r.activityInfo.packageName);
        if (i != null) startActivity(i);
    }

    void hideKb() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    void showMenu(boolean g) {
        menu.setVisibility(g ? View.VISIBLE : View.GONE);
        if (g) { search.setText(""); filter(""); } else hideKb();
    }

    void showTerm(boolean g) {
        win.setVisibility(g ? View.VISIBLE : View.GONE);
        if (!g) hideKb();
    }

    void applyOrientation(String o) {
        int v = o.equals("portrait") ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
              : o.equals("landscape") ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
              : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        setRequestedOrientation(v);
        prefs.edit().putString("orient", o).apply();
    }

    int blend(int a, int b, float f) {
        int r = (int) (Color.red(a) * (1 - f) + Color.red(b) * f);
        int g = (int) (Color.green(a) * (1 - f) + Color.green(b) * f);
        int bl = (int) (Color.blue(a) * (1 - f) + Color.blue(b) * f);
        return Color.rgb(r, g, bl);
    }

    int alpha(int c, int a) { return (a << 24) | (c & 0xFFFFFF); }

    GradientDrawable round(int color, int rDp, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(rDp));
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    void applyTheme(String name) {
        for (String[] x : THEMES) if (x[0].equals(name)) t = x;
        prefs.edit().putString("theme", t[0]).apply();
        boolean gnome = t[0].equals("gnome"), kde = t[0].equals("kde"), cin = t[0].equals("cinnamon");
        int bg = Color.parseColor(t[1]), bar = Co
