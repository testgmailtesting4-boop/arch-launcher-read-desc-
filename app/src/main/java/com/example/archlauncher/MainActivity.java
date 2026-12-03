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
    GridView menuGrid, de
