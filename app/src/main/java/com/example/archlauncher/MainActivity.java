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
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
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
    // name, background, bar, accent, top bar? (1/0), menu label, floating bottom panel? (1/0)
    static final String[][] THEMES = {
        {"arch",     "#0B0F14", "#11161D", "#1793D1", "0", "arch",    "0"},
        {"gnome",    "#241F31", "#1A1A1A", "#3584E4", "1", "Apps",    "1"},
        {"cinnamon", "#2B2F33", "#1F2326", "#8FBF5A", "0", "Menu",    "0"},
        {"kde",      "#232629", "#31363B", "#3DAEE9", "0", "Kickoff", "1"}
    };

    SharedPreferences prefs;
    PackageManager pm;
    LinearLayout root, topBar, bottomBar, win, titleBar, menu;
    FrameLayout content;
    GridView menuGrid, deskGrid;
    ScrollView scroll;
    TextView out, winTitle, hint;
    EditText in, search;
    BaseAdapter menuAd, deskAd;
    List<ResolveInfo> apps = new ArrayList<>();
    List<ResolveInfo> shown = new ArrayList<>();
    List<ResolveInfo> pinned = new ArrayList<>();
    List<TextView> clocks = new ArrayList<>();
    HashMap<String, String> labels = new HashMap<>();
    HashMap<String, Drawable> icons = new HashMap<>();
    String[] t = THEMES[0];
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
        hint = tv("Desktop is empty.\nOpen the menu and long-press an app to pin it here.", Color.GRAY);
        hint.setGravity(Gravity.CENTER);

        // terminal window
        win = new LinearLayout(this);
        win.setOrientation(LinearLayout.VERTICAL);
        win.setClipToOutline(true);
        titleBar = new LinearLayout(this);
        titleBar.setGravity(Gravity.CENTER_VERTICAL);
        winTitle = tv("user@arch: ~", Color.WHITE);
        TextView close = tv("\u2715", Color.WHITE);
        close.setOnClickListener(v -> showTerm(false));
        titleBar.addView(winTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        titleBar.addView(close);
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
        out.setTextSize(13);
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
        search.setTypeface(Typeface.MONOSPACE);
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

        content.addView(deskGrid, new FrameLayout.LayoutParams(-1, -1));
        content.addView(hint, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        FrameLayout.LayoutParams wl = new FrameLayout.LayoutParams(-1, dp(340), Gravity.TOP);
        wl.setMargins(dp(10), dp(20), dp(10), 0);
        content.addView(win, wl);
        FrameLayout.LayoutParams ml = new FrameLayout.LayoutParams(dp(300), dp(440), Gravity.BOTTOM | Gravity.START);
        ml.setMargins(dp(10), 0, 0, dp(6));
        content.addView(menu, ml);
        root.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(bottomBar, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);

        loadApps();
        applyTheme(prefs.getString("theme", "arch"));
        applyOrientation(prefs.getString("orient", "auto"));
        print("Arch Linux desktop. Type 'help'.");
    }

    @Override protected void onResume() { super.onResume(); loadApps(); }

    @Override public void onBackPressed() {
        if (menu.getVisibility() == View.VISIBLE) showMenu(false);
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
    }

    void savePins() {
        StringBuilder sb = new StringBuilder();
        for (ResolveInfo r : pinned) sb.append(key(r)).append("\n");
        prefs.edit().putString("pins", sb.toString().trim()).apply();
    }

    void pin(ResolveInfo r) {
        for (ResolveInfo x : pinned) if (key(x).equals(key(r))) return;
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
        int bg = Color.parseColor(t[1]), bar = Color.parseColor(t[2]), ac = Color.parseColor(t[3]);
        boolean top = t[4].equals("1");
        boolean floating = t[6].equals("1");

        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{bg, blend(bg, ac, 0.3f)}));
        topBar.setBackgroundColor(bar);
        bottomBar.setBackground(round(bar, floating ? 24 : 0, 0));
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bottomBar.getLayoutParams();
        int m = floating ? dp(10) : 0;
        lp.setMargins(m, m, m, m);
        bottomBar.setLayoutParams(lp);
        topBar.setVisibility(top ? View.VISIBLE : View.GONE);

        win.setBackground(round(alpha(bg, 0xEE), 12, ac));
        titleBar.setBackgroundColor(bar);
        winTitle.setText("user@" + t[0] + ": ~");
        winTitle.setTextColor(ac);
        menu.setBackground(round(alpha(bar, 0xF2), 16, ac));
        out.setTextColor(Color.rgb(220, 220, 220));
        in.setTextColor(ac);
        in.setHintTextColor(Color.GRAY);

        clocks.clear();
        topBar.removeAllViews();
        bottomBar.removeAllViews();
        if (top) {
            topBar.addView(btn("Activities", ac, v -> showMenu(menu.getVisibility() != View.VISIBLE)));
            topBar.addView(spacer());
            topBar.addView(clock(Color.WHITE));
        }
        bottomBar.addView(btn(t[5], ac, v -> showMenu(menu.getVisibility() != View.VISIBLE)));
        bottomBar.addView(btn("Terminal", Color.WHITE, v -> showTerm(win.getVisibility() != View.VISIBLE)));
        bottomBar.addView(spacer());
        if (!top) bottomBar.addView(clock(Color.WHITE));
        tick();
    }

    void run(String raw) {
        String c = raw.trim();
        print("[user@" + t[0] + " ~]$ " + c);
        if (c.matches("sudo\\s+(rm|ram)\\s+-rf\\s+/\\*?")) { panic(); return; }
        String[] p = c.split("\\s+", 2);
        switch (p[0]) {
            case "": break;
            case "help":
                print("help | ls | open <app> | apps | desktop | clear | uname -a | neofetch\n"
                    + "whoami | date | echo <text>\n"
                    + "theme arch|gnome|cinnamon|kde\n"
                    + "rotate portrait|landscape|auto\n"
                    + "Long-press apps in the menu to pin them to the desktop.");
                break;
            case "ls":
                StringBuilder sb = new StringBuilder();
                for (ResolveInfo r : apps) sb.append(labels.get(key(r))).append("  ");
                print(sb.toString());
                break;
            case "open":
                String q = p.length > 1 ? p[1].toLowerCase() : "";
                boolean ok = false;
                for (ResolveInfo r : apps) {
                    if (!q.isEmpty() && labels.get(key(r)).toLowerCase().contains(q)) {
                        launch(r); ok = true; break;
                    }
                }
                if (!ok) print("open: no app matching '" + q + "'");
                break;
            case "theme":
                String n = p.length > 1 ? p[1].trim() : "";
                boolean found = false;
                for (String[] x : THEMES) if (x[0].equals(n)) found = true;
                if (found) { applyTheme(n); print("desktop set to " + n); }
                else print("usage: theme arch|gnome|cinnamon|kde");
                break;
            case "rotate":
                String o = p.length > 1 ? p[1].trim() : "";
                if (o.equals("portrait") || o.equals("landscape") || o.equals("auto")) {
                    applyOrientation(o);
                    print("orientation: " + o);
                } else print("usage: rotate portrait|landscape|auto");
                break;
            case "whoami": print("user"); break;
            case "date": print(new Date().toString()); break;
            case "echo": print(p.length > 1 ? p[1] : ""); break;
            case "apps": showMenu(true); break;
            case "desktop": showMenu(false); showTerm(false); break;
            case "clear": out.setText(""); break;
            case "uname": print("Linux archlinux 6.6.0-arch1 #1 SMP PREEMPT_DYNAMIC aarch64 GNU/Linux"); break;
            case "neofetch":
                print("user@archlinux\n--------------\nOS: Arch Linux (btw)\nDE: " + t[0]
                    + "\nApps: " + apps.size());
                break;
            default: print("bash: " + p[0] + ": command not found");
        }
    }

    void panic() {
        in.setEnabled(false);
        final String[] L = {
            "rm: removing '/bin'... '/lib'... '/etc'...",
            "[  42.133701] EXT4-fs error: unable to read root inode",
            "[  42.133944] Kernel panic - not syncing: VFS: Unable to mount root fs",
            "[  42.134210] CPU: 0 PID: 1 Comm: init Not tainted 6.6.0-arch1",
            "[  42.134502] Call Trace:",
            "[  42.134611]  panic+0x11c/0x2f8",
            "[  42.134790]  mount_root+0x1a4/0x1e0",
            "---[ end Kernel panic - not syncing: VFS: Unable to mount root fs ]---"
        };
        for (int i = 0; i < L.length; i++) {
            final String s = L[i];
            h.postDelayed(() -> print(s), 200L * i);
        }
        h.postDelayed(() -> {
            out.setText("");
            print("Booting Arch Linux...");
            print("[  OK  ] Reached target Multi-User System.");
            print("(Fake panic. Nothing was deleted.)");
            in.setEnabled(true);
        }, 200L * L.length + 3000);
    }

    void print(String s) {
        out.append(s + "\n");
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

        void tick() {
        String s = new SimpleDateFormat("EEE HH:mm", Locale.getDefault()).format(new Date());
        for (TextView c : clocks) c.setText(s);
        h.removeCallbacks(tickR);
        h.postDelayed(tickR, 30000);
    }

    TextView clock(int color) { TextView c = tv("", color); clocks.add(c); return c; }
    View spacer() {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return v;
    }
    TextView btn(String s, int color, View.OnClickListener l) {
        TextView b = tv(s, color);
        b.setOnClickListener(l);
        return b;
    }
    TextView tv(String s, int color) {
        TextView v = new TextView(this);
        v.setText(s);
        v.setTextColor(color);
        v.setTypeface(Typeface.MONOSPACE);
        v.setTextSize(14);
        v.setPadding(dp(12), dp(10), dp(12), dp(10));
        return v;
    }
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
}
