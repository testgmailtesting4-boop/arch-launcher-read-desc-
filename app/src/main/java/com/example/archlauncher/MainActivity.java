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
import android.text.TextUtils;
import android.view.Gravity;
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
    LinearLayout root, topBar, bottomBar, term;
    FrameLayout content;
    GridView grid;
    ScrollView scroll;
    TextView out;
    EditText in;
    BaseAdapter ad;
    List<ResolveInfo> apps = new ArrayList<>();
    List<TextView> clocks = new ArrayList<>();
    HashMap<String, String> labels = new HashMap<>();
    HashMap<String, Drawable> icons = new HashMap<>();
    String[] t = THEMES[0];
    Handler h = new Handler(Looper.getMainLooper());
    Runnable tickR = this::tick;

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

        // terminal view
        term = new LinearLayout(this);
        term.setOrientation(LinearLayout.VERTICAL);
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
        term.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        term.addView(in, new LinearLayout.LayoutParams(-1, -2));

        // app grid ("desktop")
        grid = new GridView(this);
        grid.setNumColumns(4);
        grid.setVerticalSpacing(dp(12));
        grid.setPadding(dp(8), dp(12), dp(8), dp(8));
        grid.setScrollingCacheEnabled(false);
        ad = new BaseAdapter() {
            public int getCount() { return apps.size(); }
            public Object getItem(int i) { return apps.get(i); }
            public long getItemId(int i) { return i; }
            public View getView(int i, View cv, ViewGroup parent) {
                String k = key(apps.get(i));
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
        };
        grid.setAdapter(ad);
        grid.setOnItemClickListener((p, v, i, id) -> launch(apps.get(i)));
        grid.setOnItemLongClickListener((p, v, i, id) -> {
            Intent x = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + apps.get(i).activityInfo.packageName));
            startActivity(x);
            return true;
        });

        content.addView(term, new FrameLayout.LayoutParams(-1, -1));
        content.addView(grid, new FrameLayout.LayoutParams(-1, -1));
        root.addView(topBar, new LinearLayout.LayoutParams(-1, -2));
        root.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        root.addView(bottomBar, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);

        loadApps();
        applyTheme(prefs.getString("theme", "arch"));
        applyOrientation(prefs.getString("orient", "auto"));
        show(false);
        print("Arch Linux launcher. Type 'help'.");
    }

    @Override protected void onResume() { super.onResume(); loadApps(); }
    @Override public void onBackPressed() { show(false); }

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
        if (ad != null) ad.notifyDataSetChanged();
    }

    void launch(ResolveInfo r) {
        Intent i = pm.getLaunchIntentForPackage(r.activityInfo.packageName);
        if (i != null) startActivity(i);
    }

    void show(boolean g) {
        grid.setVisibility(g ? View.VISIBLE : View.GONE);
        term.setVisibility(g ? View.GONE : View.VISIBLE);
        if (g) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(in.getWindowToken(), 0);
        }
    }

    void applyOrientation(String o) {
        int v = o.equals("portrait") ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
              : o.equals("landscape") ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
              : ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
        setRequestedOrientation(v);
        prefs.edit().putString("orient", o).apply();
    }

    void applyTheme(String name) {
        for (String[] x : THEMES) if (x[0].equals(name)) t = x;
        prefs.edit().putString("theme", t[0]).apply();
        int bg = Color.parseColor(t[1]), bar = Color.parseColor(t[2]), ac = Color.parseColor(t[3]);
        boolean top = t[4].equals("1");
        boolean floating = t[6].equals("1");
        root.setBackgroundColor(bg);
        topBar.setBackgroundColor(bar);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(bar);
        gd.setCornerRadius(floating ? dp(24) : 0);
        bottomBar.setBackground(gd);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) bottomBar.getLayoutParams();
        int m = floating ? dp(10) : 0;
        lp.setMargins(m, m, m, m);
        bottomBar.setLayoutParams(lp);
        topBar.setVisibility(top ? View.VISIBLE : View.GONE);
        out.setTextColor(Color.rgb(220, 220, 220));
        in.setTextColor(ac);
        in.setHintTextColor(Color.GRAY);
        clocks.clear();
        topBar.removeAllViews();
        bottomBar.removeAllViews();
        if (top) {
            topBar.addView(btn("Activities", ac, v -> show(true)));
            topBar.addView(spacer());
            topBar.addView(clock(Color.WHITE));
        }
        bottomBar.addView(btn(t[5], ac, v -> show(grid.getVisibility() != View.VISIBLE)));
        bottomBar.addView(btn("Terminal", Color.WHITE, v -> show(false)));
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
                print("help | ls | open <app> | desktop | clear | uname -a | neofetch\n"
                    + "whoami | date | echo <text>\n"
                    + "theme arch|gnome|cinnamon|kde\n"
                    + "rotate portrait|landscape|auto\n"
                    + "(long-press an app in the desktop for app info)");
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
            case "desktop": show(true); break;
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
