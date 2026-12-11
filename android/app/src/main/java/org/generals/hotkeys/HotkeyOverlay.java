package org.generals.hotkeys;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.libsdl.app.SDLActivity;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * On-screen hotkeys with an in-game editor. Use: HotkeyOverlay.attach(this);
 *
 * Every hotkey is its own small view added straight to the activity's content
 * view, so Android's split-touch routing lets one finger hold a hotkey while
 * another finger plays on the game surface.
 *
 * Features: layout profiles, duplicate / undo, snap-to-grid, haptics, key types
 * (Click, Toggle, Control group, Macro, Panel switch), per-key colour / icon,
 * themes, live preview, auto-hide, export / import as file.
 *
 * For "import from file" add this to your SDLActivity subclass:
 *   protected void onActivityResult(int r, int c, Intent d) {
 *       super.onActivityResult(r, c, d);
 *       HotkeyOverlay.onActivityResult(r, c, d);
 *   }
 */
public class HotkeyOverlay {
    private enum Shape { CIRCLE, SQUARE, RECT, HEX }

    /** CLICK: held while touched. TOGGLE: tap on / tap off. GROUP: tap = recall, hold = assign
     *  (CTRL+key). MACRO: sends a sequence of keys. PANEL: shows / hides keys of a panel. */
    private enum Type { CLICK, TOGGLE, GROUP, MACRO, PANEL }

    private static final int ACCENT = 0xFFE0B550;
    private static final int TEAL = 0xFF6FB3BD;
    private static final int PANEL_BG = 0xEE12171C;
    private static final int LINE = 0xFF35525A;
    private static final int GREEN = 0xFF2E7D6B;
    private static final int RED = 0xFFE57373;
    private static final int LATCH_ON = 0xFF7CE08A;
    private static final int REQ_IMPORT = 7731;
    private static final String DEFAULT_PROFILE = "الافتراضي";

    private static HotkeyOverlay instance;

    // ------------------------------------------------------------ static data

    private static final String[] MODIFIERS = {"CTRL", "SHIFT", "ALT"};
    private static final String[] MAIN_KEYS = buildKeyList();

    private static String[] buildKeyList() {
        List<String> l = new ArrayList<>();
        for (char c = 'A'; c <= 'Z'; c++) l.add(String.valueOf(c));
        for (char c = '0'; c <= '9'; c++) l.add(String.valueOf(c));
        for (int i = 1; i <= 12; i++) l.add("F" + i);
        Collections.addAll(l, "SPACE", "ESC", "TAB", "ENTER", "BACKSPACE", "DELETE", "INSERT",
                "HOME", "END", "PAGEUP", "PAGEDOWN", "UP", "DOWN", "LEFT", "RIGHT",
                "CTRL", "SHIFT", "ALT", "COMMA", "PERIOD", "MINUS", "EQUALS", "GRAVE");
        return l.toArray(new String[0]);
    }

    private static final String[] TYPE_NAMES = {
            "زر عادي (Click)", "زر بيفضل متداس (Toggle)", "مجموعة تحكم (Group)",
            "ماكرو (سلسلة أزرار)", "زر لوحة (إظهار/إخفاء أزرار)"};
    private static final String[] TYPE_HINTS = {
            "يبقى مضغوطاً ما دام إصبعك عليه",
            "ضغطة تثبّته مضغوطاً، وضغطة ثانية تفلته",
            "ضغطة = اختيار المجموعة، وضغطة مطولة = حفظها (CTRL + المفتاح)",
            "يرسل المفاتيح بالترتيب. WAIT300 = انتظار 300 ms",
            "ضغطة تُظهر أو تُخفي الأزرار التابعة للوحة المختارة"};
    private static final String[] SHAPE_NAMES = {"دائرة", "مربع", "مستطيل", "سداسي"};
    private static final String[] COLOR_NAMES = {
            "افتراضي (حسب الثيم)", "أزرق", "أحمر", "أخضر", "ذهبي", "بنفسجي", "برتقالي", "وردي"};
    private static final int[] COLOR_VALUES = {
            0, 0xFF4FC3F7, 0xFFEF5350, 0xFF66BB6A, 0xFFFFCA28, 0xFFAB47BC, 0xFFFFA726, 0xFFF06292};
    private static final String[] ICON_SYMBOLS = {
            "", "⚔", "🛡", "🏠", "🔧", "💣", "✈", "🚩", "🎯", "✚", "⚡", "★", "▶", "⏹", "🔁", "👁", "⛏", "🚁"};
    private static final String[] ICON_NAMES = {
            "بدون أيقونة", "⚔  هجوم", "🛡  دفاع", "🏠  بناء", "🔧  إصلاح", "💣  قصف", "✈  طيران",
            "🚩  نقطة تجمع", "🎯  هدف", "✚  علاج", "⚡  طاقة", "★  مميز", "▶  تشغيل", "⏹  إيقاف",
            "🔁  تكرار", "👁  مراقبة", "⛏  تعدين", "🚁  مروحية"};
    private static final String[] PANEL_NAMES = {"دائماً ظاهر", "لوحة 1", "لوحة 2", "لوحة 3"};
    private static final String[] TARGET_NAMES = {"لوحة 1", "لوحة 2", "لوحة 3"};
    private static final String[] DELAY_NAMES = {"30 ms (سريع جداً)", "60 ms", "100 ms", "200 ms", "400 ms (بطيء)"};
    private static final int[] DELAYS = {30, 60, 100, 200, 400};

    private static class Theme {
        final int fill, fillDown, stroke, text;
        Theme(int fill, int fillDown, int stroke, int text) {
            this.fill = fill; this.fillDown = fillDown; this.stroke = stroke; this.text = text;
        }
    }

    private static final String[] THEME_NAMES = {"كلاسيكي", "داكن", "شفاف (Glass)", "عسكري", "نيون"};
    private static final Theme[] THEMES = {
            new Theme(0xCC17222A, 0xFF2C4A55, 0xFF6FB3BD, 0xFFFFFFFF),
            new Theme(0xDD0B0B0D, 0xFF2A2A30, 0xFF555B63, 0xFFEDEDED),
            new Theme(0x33FFFFFF, 0x88FFFFFF, 0x99FFFFFF, 0xFFFFFFFF),
            new Theme(0xDD2A3320, 0xFF4A5A36, 0xFF8A9A5B, 0xFFE6EBD2),
            new Theme(0xCC0A0A1A, 0xFF1D2A5C, 0xFF00E5FF, 0xFFE0FBFF)};

    private static int mix(int a, int b, float t) {
        int r = Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t);
        int g = Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t);
        int bl = Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t);
        return Color.argb(Color.alpha(a), r, g, bl);
    }

    // ------------------------------------------------------------ key model

    private static class Key {
        String name;
        float x, y;              // centre, as a fraction of the screen
        Shape shape = Shape.SQUARE;
        float size = 1f;         // multiplier of 48dp
        float alpha = 0.78f;
        Type type = Type.CLICK;
        String label = "";       // optional text shown instead of the key name
        String icon = "";        // optional symbol shown on the button
        int color = 0;           // 0 = theme default
        int panel = 0;           // 0 = always visible, 1..3 = visible while that panel is open
        int target = 1;          // PANEL type: the panel this key opens / closes
        String macro = "";       // MACRO type: steps separated by commas or spaces
        int delay = 60;          // MACRO type: ms between steps

        Key(String name, float x, float y) { this.name = name; this.x = x; this.y = y; }

        boolean isKeyType() { return type == Type.CLICK || type == Type.TOGGLE || type == Type.GROUP; }

        void copyFrom(Key o) {
            name = o.name; x = o.x; y = o.y; shape = o.shape; size = o.size; alpha = o.alpha;
            type = o.type; label = o.label; icon = o.icon; color = o.color; panel = o.panel;
            target = o.target; macro = o.macro; delay = o.delay;
        }

        Key copy() { Key k = new Key(name, x, y); k.copyFrom(this); return k; }
    }

    // ------------------------------------------------------- key sending

    private static void sendDown(String combo) {
        for (String p : combo.split("\\+")) SDLActivity.onNativeKeyDown(code(p));
    }

    private static void sendUp(String combo) {
        String[] parts = combo.split("\\+");
        for (int i = parts.length - 1; i >= 0; i--) SDLActivity.onNativeKeyUp(code(parts[i]));
    }

    private static int code(String name) {
        switch (name) {
            case "ESC": name = "ESCAPE"; break;
            case "CTRL": name = "CTRL_LEFT"; break;
            case "SHIFT": name = "SHIFT_LEFT"; break;
            case "ALT": name = "ALT_LEFT"; break;
            case "DEL":
            case "DELETE": name = "FORWARD_DEL"; break;
            case "BACKSPACE": name = "DEL"; break;
            case "HOME": name = "MOVE_HOME"; break;
            case "END": name = "MOVE_END"; break;
            case "PAGEUP": name = "PAGE_UP"; break;
            case "PAGEDOWN": name = "PAGE_DOWN"; break;
            case "CAPSLOCK": name = "CAPS_LOCK"; break;
            case "UP":
            case "DOWN":
            case "LEFT":
            case "RIGHT": name = "DPAD_" + name; break;
        }
        return KeyEvent.keyCodeFromString("KEYCODE_" + name);
    }

    private static boolean valid(String name) {
        if (name.isEmpty()) return false;
        for (String p : name.split("\\+"))
            if (code(p) == KeyEvent.KEYCODE_UNKNOWN) return false;
        return true;
    }

    private static boolean macroValid(String s) {
        if (s.trim().isEmpty()) return false;
        boolean any = false;
        for (String st : s.trim().toUpperCase(Locale.ROOT).split("[,\\s]+")) {
            if (st.isEmpty()) continue;
            if (st.matches("WAIT\\d{1,5}")) continue;
            if (!valid(st)) return false;
            any = true;
        }
        return any;
    }

    // ------------------------------------------------------------- views

    /** One on-screen button, drawn in its own shape and hit-tested against that shape. */
    private static class KeyView extends View {
        final Key key;
        final float density;
        final Theme theme;
        boolean selected, down, lit, editMode, consumed;
        Runnable pending;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tag = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Region region = new Region();

        KeyView(Context c, Key key, float density, Theme theme) {
            super(c);
            this.key = key;
            this.density = density;
            this.theme = theme;
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            tag.setStyle(Paint.Style.FILL);
            tag.setTextAlign(Paint.Align.CENTER);
            tag.setFakeBoldText(true);
            text.setTextAlign(Paint.Align.CENTER);
            text.setFakeBoldText(true);
            iconPaint.setTextAlign(Paint.Align.CENTER);
        }

        private void buildPath(int w, int h) {
            float i = Math.max(1f, density) * 2;
            RectF r = new RectF(i, i, w - i, h - i);
            path.reset();
            switch (key.shape) {
                case CIRCLE:
                    path.addOval(r, Path.Direction.CW);
                    break;
                case HEX:
                    path.moveTo(r.left + r.width() * 0.25f, r.top);
                    path.lineTo(r.left + r.width() * 0.75f, r.top);
                    path.lineTo(r.right, r.centerY());
                    path.lineTo(r.left + r.width() * 0.75f, r.bottom);
                    path.lineTo(r.left + r.width() * 0.25f, r.bottom);
                    path.lineTo(r.left, r.centerY());
                    path.close();
                    break;
                case RECT:
                    path.addRoundRect(r, 6 * density, 6 * density, Path.Direction.CW);
                    break;
                default:
                    path.addRoundRect(r, 10 * density, 10 * density, Path.Direction.CW);
            }
            region.setPath(path, new Region(0, 0, Math.max(w, 1), Math.max(h, 1)));
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            buildPath(w, h);
        }

        /** Re-reads shape / colours after the key's fields changed (used by the live preview). */
        void refreshLook() {
            buildPath(getWidth(), getHeight());
            invalidate();
        }

        /** True when the point is inside the drawn shape, not just its bounding box. */
        boolean hit(float x, float y) {
            return region.contains(Math.round(x), Math.round(y));
        }

        /** Sends the key press / release to the game. Safe to call repeatedly. */
        void setDown(boolean d) {
            if (d == down) return;
            down = d;
            if (key.isKeyType()) {
                if (d) sendDown(key.name); else sendUp(key.name);
            }
            setAlpha(d ? 1f : key.alpha);
            invalidate();
        }

        private void drawLabel(Canvas canvas, String s, float ts, float avail, float cx, float cy) {
            text.setTextSize(ts);
            float tw = text.measureText(s);
            if (tw > avail) text.setTextSize(ts * avail / tw);
            Paint.FontMetrics fm = text.getFontMetrics();
            canvas.drawText(s, cx, cy - (fm.ascent + fm.descent) / 2f, text);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            boolean on = down || lit;
            int base = theme.fill, baseDown = theme.fillDown, sc = theme.stroke;
            if (key.color != 0) {
                base = mix(base, key.color, 0.28f);
                baseDown = mix(baseDown, key.color, 0.55f);
                sc = key.color;
            }
            fill.setColor(on ? baseDown : base);
            canvas.drawPath(path, fill);
            stroke.setStrokeWidth(Math.max(1f, density) * (selected ? 2.5f : 1f));
            boolean latch = key.type == Type.TOGGLE || key.type == Type.PANEL;
            stroke.setColor(selected ? ACCENT : (latch && on ? LATCH_ON : sc));
            canvas.drawPath(path, stroke);

            float w = getWidth(), h = getHeight();
            String shown = key.label.isEmpty() ? key.name : key.label;
            text.setColor(theme.text);
            float availW = w * (key.shape == Shape.CIRCLE || key.shape == Shape.HEX ? 0.68f : 0.82f);
            if (!key.icon.isEmpty()) {
                iconPaint.setTextSize(Math.min(w, h) * 0.44f);
                Paint.FontMetrics im = iconPaint.getFontMetrics();
                canvas.drawText(key.icon, w / 2f, h * 0.40f - (im.ascent + im.descent) / 2f, iconPaint);
                drawLabel(canvas, shown, Math.min(w, h) * 0.2f, availW, w / 2f, h * 0.76f);
            } else {
                drawLabel(canvas, shown, Math.min(w, h) * 0.38f, availW, w / 2f, h / 2f);
            }

            // type marker, top right
            tag.setColor(latch && on ? LATCH_ON : sc);
            float tx = w * 0.78f, ty = h * 0.24f;
            if (key.type == Type.TOGGLE) {
                canvas.drawCircle(tx, ty, 2.5f * density, tag);
            } else if (key.type != Type.CLICK) {
                tag.setTextSize(Math.min(w, h) * 0.2f);
                String m = key.type == Type.GROUP ? "#" : key.type == Type.MACRO ? "M" : "P";
                canvas.drawText(m, tx, ty + tag.getTextSize() * 0.35f, tag);
            }
            // panel membership badge, top left, only while editing
            if (editMode && key.panel != 0) {
                tag.setColor(ACCENT);
                float r = Math.min(w, h) * 0.12f;
                canvas.drawCircle(w * 0.22f, h * 0.24f, r, tag);
                tag.setColor(0xFF000000);
                tag.setTextSize(r * 1.4f);
                canvas.drawText(String.valueOf(key.panel), w * 0.22f, h * 0.24f + r * 0.48f, tag);
            }
        }
    }

    /** Light grid shown behind the keys while editing with snap-to-grid on. */
    private static class GridView extends View {
        private final Paint p = new Paint();
        private final float step;

        GridView(Context c, float step) {
            super(c);
            this.step = step;
            p.setColor(0x26FFFFFF);
            p.setStrokeWidth(1f);
        }

        @Override
        protected void onDraw(Canvas c) {
            for (float x = step; x < getWidth(); x += step) c.drawLine(x, 0, x, getHeight(), p);
            for (float y = step; y < getHeight(); y += step) c.drawLine(0, y, getWidth(), y, p);
        }
    }

    // --------------------------------------------------------------- state

    private final Activity activity;
    private final SharedPreferences prefs;
    private final float density;
    private final ViewGroup content;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<Key> keys = new ArrayList<>();
    private final List<View> added = new ArrayList<>();
    private final List<KeyView> keyViews = new ArrayList<>();
    private final Map<String, String> profiles = new LinkedHashMap<>();
    private final ArrayDeque<String> undo = new ArrayDeque<>();
    private final boolean[] panelOpen = new boolean[4];
    private String active = DEFAULT_PROFILE;
    private boolean editing;
    private Key selected;
    private float gearX = -1f, gearY = -1f; // centre as a fraction; -1 = default (top right)
    private TextView status;
    private View toolEdit, toolDelete, toolDup, toolUndo;
    private String dragSnapshot;
    private boolean dragMoved, dimmed;

    // settings
    private boolean snap, haptic = true, fGroups = true, fMacro = true, fPanels = true, autohide;
    private int autohideSec = 5, themeIdx;

    private final Runnable hideRun = () -> {
        if (!autohide || editing) return;
        dimmed = true;
        for (KeyView kv : keyViews)
            if (!kv.down && !kv.lit) kv.animate().alpha(Math.min(kv.key.alpha, 0.12f)).setDuration(300).start();
    };

    /** On/off switch for the launcher's Interface page. */
    public static View createToggle(Context c) {
        SharedPreferences p = c.getSharedPreferences("hotkeys", Context.MODE_PRIVATE);
        Switch toggle = new Switch(c);
        toggle.setText("أزرار الاختصارات على الشاشة");
        toggle.setChecked(p.getBoolean("enabled", true));
        toggle.setOnCheckedChangeListener((b, on) -> p.edit().putBoolean("enabled", on).apply());
        return toggle;
    }

    public static void attach(Activity activity) {
        if (!activity.getSharedPreferences("hotkeys", Context.MODE_PRIVATE)
                .getBoolean("enabled", true)) return;
        instance = new HotkeyOverlay(activity);
    }

    /** Call from the activity's onActivityResult so "import from file" works. */
    public static void onActivityResult(int req, int res, Intent data) {
        if (instance != null) instance.handleResult(req, res, data);
    }

    private HotkeyOverlay(Activity a) {
        activity = a;
        density = a.getResources().getDisplayMetrics().density;
        prefs = a.getSharedPreferences("hotkeys", Context.MODE_PRIVATE);
        gearX = prefs.getFloat("gear_x", -1f);
        gearY = prefs.getFloat("gear_y", -1f);
        loadSettings();
        loadProfiles();
        String json = profiles.get(active);
        if (json == null || !load(json)) {
            reset();
            profiles.put(active, save());
            saveProfiles();
        }

        content = a.getWindow().getDecorView().findViewById(android.R.id.content);
        // Each finger goes to the view under it: a hotkey and the game at the same time.
        content.setMotionEventSplittingEnabled(true);
        content.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL || b - t != oldB - oldT) content.post(this::rebuild);
        });
        if (content.getWidth() > 0) content.post(this::rebuild);
    }

    private void reset() {
        keys.clear();
        String[] names = {"E", "Q", "W", "R", "A", "S", "D", "F", "SPACE", "ESC"};
        for (int i = 0; i < names.length; i++)
            keys.add(new Key(names[i], 0.12f + i * 0.084f, 0.68f));
        selected = null;
    }

    // ------------------------------------------------------ settings / profiles

    private void loadSettings() {
        snap = prefs.getBoolean("snap", false);
        haptic = prefs.getBoolean("haptic", true);
        fGroups = prefs.getBoolean("f_groups", true);
        fMacro = prefs.getBoolean("f_macro", true);
        fPanels = prefs.getBoolean("f_panels", true);
        autohide = prefs.getBoolean("autohide", false);
        autohideSec = prefs.getInt("autohide_sec", 5);
        themeIdx = Math.max(0, Math.min(THEMES.length - 1, prefs.getInt("theme", 0)));
    }

    private void saveSettings() {
        prefs.edit().putBoolean("snap", snap).putBoolean("haptic", haptic)
                .putBoolean("f_groups", fGroups).putBoolean("f_macro", fMacro)
                .putBoolean("f_panels", fPanels).putBoolean("autohide", autohide)
                .putInt("autohide_sec", autohideSec).putInt("theme", themeIdx).apply();
    }

    private Theme theme() { return THEMES[themeIdx]; }

    private void loadProfiles() {
        profiles.clear();
        try {
            JSONObject o = new JSONObject(prefs.getString("profiles", ""));
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String n = it.next();
                profiles.put(n, o.getString(n));
            }
        } catch (JSONException ignored) { }
        active = prefs.getString("active", DEFAULT_PROFILE);
        if (profiles.isEmpty()) { // first run, or a layout saved by an older version
            String legacy = prefs.getString("layout", "");
            if (!legacy.isEmpty()) profiles.put(DEFAULT_PROFILE, legacy);
            active = DEFAULT_PROFILE;
        }
        if (!profiles.isEmpty() && !profiles.containsKey(active))
            active = profiles.keySet().iterator().next();
    }

    private void saveProfiles() {
        try {
            JSONObject o = new JSONObject();
            for (Map.Entry<String, String> e : profiles.entrySet()) o.put(e.getKey(), e.getValue());
            prefs.edit().putString("profiles", o.toString()).putString("active", active).apply();
        } catch (JSONException ignored) { }
    }

    private String unique(String name) {
        String n = name;
        int i = 2;
        while (profiles.containsKey(n)) n = name + " " + i++;
        return n;
    }

    private void reloadActive() {
        String j = profiles.get(active);
        if (j == null || !load(j)) reset();
    }

    private void activate(String name) {
        if (!profiles.containsKey(name)) return;
        active = name;
        saveProfiles();
        reloadActive();
        undo.clear();
        selected = null;
        Arrays.fill(panelOpen, false);
        rebuild();
    }

    // ------------------------------------------------------------ small helpers

    private int dp(float v) {
        return Math.round(v * density);
    }

    private GradientDrawable box(int color, float radius, int stroke) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        if (stroke != 0) g.setStroke(dp(1), stroke);
        return g;
    }

    private void add(View v, FrameLayout.LayoutParams lp) {
        content.addView(v, lp);
        added.add(v);
    }

    private int[] sizeOf(Key k) {
        int h = dp(48 * k.size);
        int w = k.shape == Shape.RECT ? Math.round(h * 1.6f) : h;
        return new int[]{w, h};
    }

    private void place(Key k, View v) {
        int[] wh = sizeOf(k);
        v.setX(k.x * content.getWidth() - wh[0] / 2f);
        v.setY(k.y * content.getHeight() - wh[1] / 2f);
    }

    private static float clamp(float f) { return Math.max(0.03f, Math.min(0.97f, f)); }

    private static float clamp(float f, float lo, float hi) { return Math.max(lo, Math.min(hi, f)); }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(s)) return i;
        return -1;
    }

    private void pushUndo(String snap) {
        if (!undo.isEmpty() && undo.peek().equals(snap)) return;
        undo.push(snap);
        while (undo.size() > 40) undo.removeLast();
    }

    private void buzz(View v) {
        if (haptic)
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY,
                    HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
    }

    private ClipboardManager clipboard() {
        return (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------ rebuild

    private void rebuild() {
        if (content.getWidth() == 0 || content.getHeight() == 0) return;
        handler.removeCallbacks(hideRun);
        dimmed = false;
        for (KeyView kv : keyViews) kv.setDown(false); // never leave a key stuck down
        for (View v : added) content.removeView(v);
        added.clear();
        keyViews.clear();
        status = null;
        toolEdit = toolDelete = toolDup = toolUndo = null;

        if (editing) {
            View dim = new View(activity);
            dim.setBackgroundColor(0x66000000);
            dim.setClickable(true); // while editing, the game gets no touches
            dim.setOnClickListener(v -> { // tap on empty space = deselect
                if (selected != null) { selected = null; rebuild(); }
            });
            add(dim, new FrameLayout.LayoutParams(-1, -1));
            if (snap) add(new GridView(activity, dp(24)), new FrameLayout.LayoutParams(-1, -1));
        }

        Theme th = theme();
        for (Key k : keys) {
            KeyView v = new KeyView(activity, k, density, th);
            v.selected = editing && k == selected;
            v.editMode = editing;
            v.lit = k.type == Type.PANEL && panelOpen[k.target];
            v.setAlpha(k.alpha);
            int[] wh = sizeOf(k);
            add(v, new FrameLayout.LayoutParams(wh[0], wh[1], Gravity.TOP | Gravity.LEFT));
            place(k, v);
            v.setOnTouchListener((view, e) -> editing ? drag(k, v, e) : press(v, e));
            keyViews.add(v);
        }
        applyVisibility();

        if (editing) {
            addToolbar();
            addStatus();
            addSliders();
        }
        addGear(); // last = on top of everything
        if (!editing) wake();
    }

    /** Keys that belong to a closed panel are hidden (never while editing). */
    private void applyVisibility() {
        for (KeyView kv : keyViews) {
            boolean vis = editing || !fPanels || kv.key.panel == 0 || panelOpen[kv.key.panel];
            if (!vis && kv.down) kv.setDown(false);
            kv.setVisibility(vis ? View.VISIBLE : View.GONE);
        }
    }

    private void togglePanel(Key k) {
        int t = k.target;
        panelOpen[t] = !panelOpen[t];
        for (KeyView o : keyViews)
            if (o.key.type == Type.PANEL && o.key.target == t) {
                o.lit = panelOpen[t];
                o.invalidate();
            }
        applyVisibility();
    }

    // ------------------------------------------------------------ auto-hide

    private void wake() {
        handler.removeCallbacks(hideRun);
        if (dimmed) {
            dimmed = false;
            for (KeyView kv : keyViews)
                kv.animate().alpha(kv.down ? 1f : kv.key.alpha).setDuration(120).start();
        }
        if (autohide && !editing) handler.postDelayed(hideRun, autohideSec * 1000L);
    }

    // ------------------------------------------------------------ pressing

    private void tap(String combo) {
        sendDown(combo);
        handler.postDelayed(() -> sendUp(combo), 40);
    }

    private void runMacro(Key k) {
        long t = 0;
        for (String st : k.macro.trim().toUpperCase(Locale.ROOT).split("[,\\s]+")) {
            if (st.isEmpty()) continue;
            if (st.startsWith("WAIT")) {
                try { t += Integer.parseInt(st.substring(4)); } catch (NumberFormatException ignored) { }
                continue;
            }
            final String s = st;
            handler.postDelayed(() -> sendDown(s), t);
            handler.postDelayed(() -> sendUp(s), t + 40);
            t += 40 + k.delay;
        }
    }

    private boolean press(KeyView v, MotionEvent e) {
        Key k = v.key;
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            // Outside the drawn shape (corner of the box): let the game have this finger.
            if (!v.hit(e.getX(), e.getY())) return false;
            wake();
            buzz(v);
            switch (k.type) {
                case TOGGLE:
                    v.setDown(!v.down);
                    break;
                case GROUP:
                    if (fGroups) {
                        v.consumed = false;
                        v.pending = () -> {
                            v.consumed = true; // long press = assign the group
                            buzz(v);
                            tap("CTRL+" + k.name);
                            v.lit = true;
                            v.invalidate();
                            v.postDelayed(() -> { v.lit = false; v.invalidate(); }, 250);
                        };
                        v.postDelayed(v.pending, 450);
                    } else {
                        v.setDown(true);
                    }
                    break;
                case MACRO:
                    if (fMacro) runMacro(k);
                    break;
                case PANEL:
                    if (fPanels) togglePanel(k);
                    break;
                default:
                    v.setDown(true);
            }
            return true;
        }
        if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
            if (k.type == Type.CLICK) {
                v.setDown(false);
            } else if (k.type == Type.GROUP) {
                if (fGroups) {
                    if (v.pending != null) v.removeCallbacks(v.pending);
                    if (!v.consumed && a == MotionEvent.ACTION_UP) tap(k.name); // short press = recall
                } else {
                    v.setDown(false);
                }
            }
        }
        return true;
    }

    private boolean drag(Key k, KeyView v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                selected = k;
                dragSnapshot = save();
                dragMoved = false;
                for (KeyView o : keyViews) {
                    o.selected = o.key == k;
                    o.invalidate();
                }
                refreshSelectionUi();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (!dragMoved) {
                    dragMoved = true;
                    if (dragSnapshot != null) pushUndo(dragSnapshot);
                    refreshSelectionUi();
                }
                int[] origin = new int[2];
                content.getLocationOnScreen(origin);
                float px = e.getRawX() - origin[0], py = e.getRawY() - origin[1];
                if (snap) {
                    float g = dp(24);
                    px = Math.round(px / g) * g;
                    py = Math.round(py / g) * g;
                }
                k.x = clamp(px / content.getWidth());
                k.y = clamp(py / content.getHeight());
                place(k, v);
                return true;
            }
            case MotionEvent.ACTION_UP:
                content.post(this::rebuild); // refresh the slider labels
                return true;
            default:
                return true;
        }
    }

    // ------------------------------------------------------------ gear

    private void toggleEditing() {
        if (editing) reloadActive(); // close without saving
        editing = !editing;
        selected = null;
        undo.clear();
        rebuild();
    }

    private void placeGear(View g) {
        int s = dp(40), w = content.getWidth(), h = content.getHeight();
        float cx = gearX < 0 ? 1f - (dp(8) + s / 2f) / w : gearX;
        float cy = gearY < 0 ? (dp(8) + s / 2f) / h : gearY;
        g.setX(clamp(cx * w - s / 2f, 0, w - s));
        g.setY(clamp(cy * h - s / 2f, 0, h - s));
    }

    /** Tap = open / close the editor. Long press, then drag = move the gear. */
    private void addGear() {
        TextView g = new TextView(activity);
        g.setText("⚙");
        g.setTextSize(20);
        g.setTextColor(ACCENT);
        g.setGravity(Gravity.CENTER);
        g.setBackground(box(0xCC17222A, dp(20), ACCENT));
        g.setAlpha(editing ? 1f : 0.6f);
        add(g, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.TOP | Gravity.LEFT));
        placeGear(g);

        final float slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        final float[] start = new float[2];
        final boolean[] dragging = {false};
        final Runnable longPress = () -> {
            dragging[0] = true;
            g.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            g.setAlpha(1f);
            g.animate().scaleX(1.25f).scaleY(1.25f).setDuration(120).start();
        };
        g.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragging[0] = false;
                    start[0] = e.getRawX();
                    start[1] = e.getRawY();
                    v.postDelayed(longPress, ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (dragging[0]) {
                        int[] o = new int[2];
                        content.getLocationOnScreen(o);
                        gearX = clamp((e.getRawX() - o[0]) / content.getWidth(), 0f, 1f);
                        gearY = clamp((e.getRawY() - o[1]) / content.getHeight(), 0f, 1f);
                        placeGear(v);
                    } else if (Math.hypot(e.getRawX() - start[0], e.getRawY() - start[1]) > slop) {
                        v.removeCallbacks(longPress);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    v.removeCallbacks(longPress);
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                    if (dragging[0]) {
                        prefs.edit().putFloat("gear_x", gearX).putFloat("gear_y", gearY).apply();
                        v.setAlpha(editing ? 1f : 0.6f);
                    } else {
                        toggleEditing();
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.removeCallbacks(longPress);
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                    return true;
                default:
                    return true;
            }
        });
    }

    // ------------------------------------------------------------ toolbar

    private void addToolbar() {
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(4), dp(6), dp(4));
        bar.setBackground(box(PANEL_BG, dp(26), LINE));

        // key actions
        tool(bar, "＋", "إضافة", ACCENT, 0, () -> ask(null));
        toolEdit = tool(bar, "✎", "تعديل", TEAL, 0, () -> {
            if (selected != null) ask(selected);
            else toast("اختر زراً أولاً");
        });
        toolDup = tool(bar, "⧉", "نسخ", TEAL, 0, () -> {
            if (selected == null) { toast("اختر زراً أولاً"); return; }
            pushUndo(save());
            Key c = selected.copy();
            c.x = clamp(c.x + 0.06f);
            c.y = clamp(c.y + 0.06f);
            keys.add(c);
            selected = c;
            rebuild();
        });
        toolDelete = tool(bar, "⌫", "حذف", RED, 0, () -> {
            if (selected == null) { toast("اختر زراً أولاً"); return; }
            pushUndo(save());
            keys.remove(selected);
            selected = null;
            rebuild();
        });
        divider(bar);
        toolUndo = tool(bar, "↶", "تراجع", TEAL, 0, () -> {
            if (undo.isEmpty()) { toast("لا يوجد شيء للتراجع عنه"); return; }
            load(undo.pop());
            selected = null;
            rebuild();
        });
        tool(bar, "☷", "الملفات", ACCENT, 0, this::profilesDialog);
        divider(bar);
        tool(bar, "⇧", "تصدير", TEAL, 0, this::exportDialog);
        tool(bar, "⇩", "استيراد", TEAL, 0, this::importDialog);
        tool(bar, "↺", "الافتراضي", TEAL, 0, () -> {
            pushUndo(save());
            reset();
            rebuild();
        });
        divider(bar);
        tool(bar, "☰", "خيارات", ACCENT, 0, this::settingsDialog);
        divider(bar);
        tool(bar, "✕", "إلغاء", RED, 0, this::toggleEditing);
        tool(bar, "✓", "حفظ", Color.WHITE, GREEN, () -> {
            profiles.put(active, save());
            saveProfiles();
            editing = false;
            selected = null;
            undo.clear();
            rebuild();
            toast("تم الحفظ في الملف: " + active);
        });

        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(bar);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(dp(56), dp(6), dp(56), 0); // leaves room for the gear at the corners
        add(scroll, lp);
    }

    private void divider(LinearLayout bar) {
        View d = new View(activity);
        d.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(1), dp(30));
        lp.setMargins(dp(6), 0, dp(6), 0);
        bar.addView(d, lp);
    }

    /** One toolbar button: icon above a small label. fill != 0 makes it a filled primary button. */
    private View tool(LinearLayout bar, String icon, String label, int color, int fill, Runnable action) {
        LinearLayout b = new LinearLayout(activity);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setMinimumWidth(dp(52));
        b.setPadding(dp(7), dp(4), dp(7), dp(4));

        TextView ic = new TextView(activity);
        ic.setText(icon);
        ic.setTextSize(18);
        ic.setTextColor(color);
        ic.setGravity(Gravity.CENTER);
        TextView lb = new TextView(activity);
        lb.setText(label);
        lb.setTextSize(10);
        lb.setSingleLine();
        lb.setTextColor(fill != 0 ? Color.WHITE : 0xFFC9D3D8);
        lb.setGravity(Gravity.CENTER);
        b.addView(ic);
        b.addView(lb);

        Drawable base = fill != 0 ? box(fill, dp(16), 0) : null;
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), base, box(Color.WHITE, dp(16), 0)));
        b.setOnClickListener(x -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(1), 0, dp(1), 0);
        bar.addView(b, lp);
        return b;
    }

    private void addStatus() {
        status = new TextView(activity);
        status.setTextColor(Color.WHITE);
        status.setTextSize(12);
        status.setPadding(dp(14), dp(5), dp(14), dp(5));
        status.setBackground(box(0xAA000000, dp(14), 0));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        lp.setMargins(0, dp(68), 0, 0);
        add(status, lp);
        refreshSelectionUi();
    }

    private void refreshSelectionUi() {
        if (status != null) {
            String who = selected != null
                    ? "المختار: " + (selected.label.isEmpty() ? selected.name : selected.label) + " — اسحبه لتحريكه"
                    : "المس زراً لتحديده · اضغط مطولاً على ⚙ لنقله";
            status.setText("الملف: " + active + "  |  " + who);
        }
        float a = selected != null ? 1f : 0.4f;
        if (toolEdit != null) toolEdit.setAlpha(a);
        if (toolDelete != null) toolDelete.setAlpha(a);
        if (toolDup != null) toolDup.setAlpha(a);
        if (toolUndo != null) toolUndo.setAlpha(undo.isEmpty() ? 0.4f : 1f);
    }

    // ------------------------------------------------------------ sliders

    /** The selected key, or every key when none is selected. */
    private List<Key> targets() {
        return selected != null ? Collections.singletonList(selected) : keys;
    }

    private void addSliders() {
        List<Key> t = targets();
        float size = t.isEmpty() ? 1f : t.get(0).size;
        float alpha = t.isEmpty() ? 0.78f : t.get(0).alpha;
        String who = selected == null ? " (كل الأزرار)" : " (الزر المحدد)";

        LinearLayout row = new LinearLayout(activity);
        row.setBackground(box(PANEL_BG, dp(18), LINE));
        row.setPadding(dp(12), dp(10), dp(12), dp(4));
        slider(row, "الحجم" + who, Math.round(size * 100) - 50, 150, 50, p -> {
            for (Key k : targets()) k.size = (p + 50) / 100f;
        });
        slider(row, "الوضوح" + who, Math.round(alpha * 100) - 20, 80, 20, p -> {
            for (Key k : targets()) k.alpha = (p + 20) / 100f;
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(dp(8), 0, dp(8), dp(6));
        add(row, lp);
    }

    private interface IntSetter { void set(int value); }

    private interface BoolSetter { void set(boolean value); }

    private interface StringSetter { void set(String value); }

    /** Pushes size / opacity changes to the buttons on screen while a slider moves. */
    private void applyLive() {
        for (KeyView kv : keyViews) {
            int[] wh = sizeOf(kv.key);
            ViewGroup.LayoutParams lp = kv.getLayoutParams();
            lp.width = wh[0];
            lp.height = wh[1];
            kv.setLayoutParams(lp);
            place(kv.key, kv);
            kv.setAlpha(kv.key.alpha);
        }
    }

    private void slider(LinearLayout row, String label, int value, int max, int offset, IntSetter setter) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(10), 0, dp(10), dp(6));
        TextView title = new TextView(activity);
        title.setText(label + ": " + (value + offset) + "%");
        title.setTextSize(12);
        title.setTextColor(0xFFC9D3D8);
        SeekBar bar = new SeekBar(activity);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setProgressTintList(ColorStateList.valueOf(TEAL));
        bar.setThumbTintList(ColorStateList.valueOf(TEAL));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) {
                    setter.set(p);
                    applyLive();
                    title.setText(label + ": " + (p + offset) + "%");
                }
            }
            public void onStartTrackingTouch(SeekBar s) {
                pushUndo(save());
                refreshSelectionUi();
            }
            public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(title);
        box.addView(bar);
        row.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
    }

    // ------------------------------------------------------------ dialog toolkit

    /** A boxed "field with an arrow" that opens a dark list popup when tapped. */
    private class Dropdown {
        final LinearLayout view = new LinearLayout(activity);
        final TextView value;
        final String[] items;
        int[] colors;
        int index;

        Dropdown(String label, String[] items, int start, Runnable onChange) {
            this.items = items;
            this.index = Math.max(0, Math.min(items.length - 1, start));
            view.setOrientation(LinearLayout.VERTICAL);

            TextView cap = new TextView(activity);
            cap.setText(label);
            cap.setTextSize(12);
            cap.setTextColor(0xFF9AA4AB);
            cap.setPadding(dp(4), 0, dp(4), dp(4));

            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(48));
            row.setPadding(dp(14), 0, dp(12), 0);
            row.setBackground(box(0xFF1B1F24, dp(12), 0xFF4A5560));

            value = new TextView(activity);
            value.setText(items[index]);
            value.setTextColor(Color.WHITE);
            value.setTextSize(16);
            value.setSingleLine();
            value.setEllipsize(TextUtils.TruncateAt.END);
            TextView arrow = new TextView(activity);
            arrow.setText("▾");
            arrow.setTextSize(18);
            arrow.setTextColor(0xFF9AA4AB);
            row.addView(value, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(arrow);

            view.addView(cap);
            view.addView(row);
            row.setOnClickListener(v -> open(row, onChange));
        }

        /** Colours the list entries (used by the colour picker). */
        Dropdown withColors(int[] c) {
            colors = c;
            value.setTextColor(c[index]);
            return this;
        }

        private void open(View anchor, Runnable onChange) {
            ListPopupWindow pw = new ListPopupWindow(activity);
            pw.setAnchorView(anchor);
            pw.setModal(true);
            pw.setWidth(anchor.getWidth());
            pw.setHeight(Math.min(dp(240), items.length * dp(44) + dp(8)));
            pw.setBackgroundDrawable(box(0xFF000000, dp(10), 0xFF4A5560));
            pw.setAdapter(new ArrayAdapter<String>(activity, android.R.layout.simple_list_item_1, items) {
                @Override
                public View getView(int pos, View convert, ViewGroup parent) {
                    TextView t = (TextView) super.getView(pos, convert, parent);
                    t.setTextColor(colors != null ? colors[pos] : (pos == index ? ACCENT : Color.WHITE));
                    t.setTextSize(15);
                    t.setMinHeight(dp(44));
                    t.setPadding(dp(14), 0, dp(14), 0);
                    t.setGravity(Gravity.CENTER_VERTICAL);
                    return t;
                }
            });
            pw.setOnItemClickListener((p, v, pos, id) -> {
                index = pos;
                value.setText(items[pos]);
                if (colors != null) value.setTextColor(colors[pos]);
                pw.dismiss();
                if (onChange != null) onChange.run();
            });
            pw.show();
            pw.setSelection(index);
        }
    }

    private Dialog baseDialog() {
        Dialog d = new Dialog(activity);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        return d;
    }

    private LinearLayout newCard() {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card.setBackground(box(0xFF2B2B33, dp(28), 0));
        card.setPadding(dp(22), dp(18), dp(22), dp(12));
        return card;
    }

    private ScrollView scrollWrap(View v) {
        ScrollView sv = new ScrollView(activity);
        sv.addView(v);
        return sv;
    }

    private void showCard(Dialog d, View contentView, int widthDp, int heightPx) {
        d.setContentView(contentView);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(widthDp), Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.92f));
            w.setLayout(width, heightPx <= 0 ? ViewGroup.LayoutParams.WRAP_CONTENT : heightPx);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        d.show();
    }

    private TextView titleView(String s) {
        TextView t = new TextView(activity);
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(20);
        return t;
    }

    private TextView caption(String s) {
        TextView t = new TextView(activity);
        t.setText(s);
        t.setTextSize(12);
        t.setTextColor(0xFF9AA4AB);
        t.setPadding(dp(4), 0, dp(4), dp(4));
        return t;
    }

    private TextView primaryBtn(String s) {
        TextView t = new TextView(activity);
        t.setText(s);
        t.setTextSize(15);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setBackground(box(GREEN, dp(20), 0));
        t.setPadding(dp(28), dp(10), dp(28), dp(10));
        return t;
    }

    private TextView textBtn(String s) {
        TextView t = new TextView(activity);
        t.setText(s);
        t.setTextSize(15);
        t.setTextColor(TEAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(20), dp(10), dp(20), dp(10));
        return t;
    }

    private TextView smallChip(String s, int color) {
        TextView t = new TextView(activity);
        t.setText(s);
        t.setTextSize(12);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        t.setBackground(box(0xFF1B1F24, dp(10), 0xFF4A5560));
        t.setPadding(dp(10), dp(6), dp(10), dp(6));
        return t;
    }

    private TextView rowButton(String s) {
        TextView t = new TextView(activity);
        t.setText(s);
        t.setTextSize(16);
        t.setTextColor(Color.WHITE);
        t.setBackground(box(0xFF1B1F24, dp(12), 0xFF4A5560));
        t.setPadding(dp(16), dp(14), dp(16), dp(14));
        return t;
    }

    private EditText editField(String text, String hint) {
        EditText e = new EditText(activity);
        e.setText(text);
        e.setHint(hint);
        e.setSingleLine();
        e.setTextColor(Color.WHITE);
        e.setHintTextColor(0xFF6B757C);
        e.setTextSize(16);
        e.setInputType(InputType.TYPE_CLASS_TEXT);
        e.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setBackground(box(0xFF1B1F24, dp(12), 0xFF4A5560));
        e.setPadding(dp(14), dp(10), dp(14), dp(10));
        return e;
    }

    private void watch(EditText e, Runnable r) {
        e.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { r.run(); }
        });
    }

    private LinearLayout buttonRow(View... btns) {
        LinearLayout r = new LinearLayout(activity);
        r.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        for (View b : btns) r.addView(b);
        return r;
    }

    private LinearLayout.LayoutParams topGap(int dpv) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(dpv);
        return lp;
    }

    private LinearLayout twoColumns(View a, View b) {
        LinearLayout r = new LinearLayout(activity);
        LinearLayout.LayoutParams la = new LinearLayout.LayoutParams(0, -2, 1);
        la.setMargins(0, 0, dp(6), 0);
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(0, -2, 1);
        lb.setMargins(dp(6), 0, 0, 0);
        r.addView(a, la);
        r.addView(b, lb);
        return r;
    }

    private void inputDialog(String title, String initial, StringSetter ok) {
        Dialog d = baseDialog();
        LinearLayout card = newCard();
        card.addView(titleView(title));
        EditText ed = editField(initial, "");
        card.addView(ed, topGap(12));
        TextView okB = primaryBtn("موافق");
        TextView cancel = textBtn("إلغاء");
        okB.setOnClickListener(v -> {
            String s = ed.getText().toString().trim();
            if (s.isEmpty()) return;
            d.dismiss();
            ok.set(s);
        });
        cancel.setOnClickListener(v -> d.dismiss());
        card.addView(buttonRow(okB, cancel), topGap(14));
        showCard(d, scrollWrap(card), 420, 0);
        if (d.getWindow() != null)
            d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private void confirmDialog(String msg, Runnable ok) {
        Dialog d = baseDialog();
        LinearLayout card = newCard();
        TextView t = new TextView(activity);
        t.setText(msg);
        t.setTextColor(Color.WHITE);
        t.setTextSize(16);
        card.addView(t);
        TextView okB = primaryBtn("نعم");
        TextView cancel = textBtn("إلغاء");
        okB.setOnClickListener(v -> { d.dismiss(); ok.run(); });
        cancel.setOnClickListener(v -> d.dismiss());
        card.addView(buttonRow(okB, cancel), topGap(16));
        showCard(d, scrollWrap(card), 420, 0);
    }

    private void choiceDialog(String title, String[] labels, Runnable[] actions) {
        Dialog d = baseDialog();
        LinearLayout card = newCard();
        card.addView(titleView(title));
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView b = rowButton(labels[i]);
            b.setOnClickListener(v -> { d.dismiss(); actions[idx].run(); });
            card.addView(b, topGap(10));
        }
        TextView cancel = textBtn("إلغاء");
        cancel.setOnClickListener(v -> d.dismiss());
        card.addView(buttonRow(cancel), topGap(10));
        showCard(d, scrollWrap(card), 420, 0);
    }

    // ------------------------------------------------------------ profiles dialog

    private void profilesDialog() {
        Dialog d = baseDialog();
        LinearLayout card = newCard();
        card.addView(titleView("ملفات التخطيط"));
        card.addView(caption("اضغط على اسم الملف لتحميله (التعديلات غير المحفوظة بتنتهي)"), topGap(4));

        for (String name : new ArrayList<>(profiles.keySet())) {
            boolean isActive = name.equals(active);
            LinearLayout row = new LinearLayout(activity);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(8), dp(10), dp(8));
            row.setBackground(box(isActive ? 0xFF23424A : 0xFF1B1F24, dp(12), isActive ? TEAL : 0xFF4A5560));

            TextView t = new TextView(activity);
            t.setText((isActive ? "✓  " : "") + name);
            t.setTextColor(Color.WHITE);
            t.setTextSize(16);
            t.setSingleLine();
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setPadding(0, dp(6), 0, dp(6));
            t.setOnClickListener(v -> { d.dismiss(); activate(name); });
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));

            TextView ren = smallChip("تسمية", TEAL);
            ren.setOnClickListener(v -> {
                d.dismiss();
                inputDialog("اسم الملف", name, s -> {
                    if (s.equals(name)) return;
                    String nn = unique(s);
                    Map<String, String> copy = new LinkedHashMap<>();
                    for (Map.Entry<String, String> e : profiles.entrySet())
                        copy.put(e.getKey().equals(name) ? nn : e.getKey(), e.getValue());
                    profiles.clear();
                    profiles.putAll(copy);
                    if (active.equals(name)) active = nn;
                    saveProfiles();
                    refreshSelectionUi();
                    profilesDialog();
                });
            });
            TextView dup = smallChip("نسخ", TEAL);
            dup.setOnClickListener(v -> {
                String src = isActive ? save() : profiles.get(name);
                profiles.put(unique(name + " (نسخة)"), src);
                saveProfiles();
                d.dismiss();
                profilesDialog();
            });
            TextView del = smallChip("حذف", RED);
            del.setOnClickListener(v -> {
                if (profiles.size() <= 1) { toast("لازم يضل ملف واحد على الأقل"); return; }
                d.dismiss();
                confirmDialog("حذف الملف \"" + name + "\"؟", () -> {
                    profiles.remove(name);
                    if (name.equals(active)) {
                        active = profiles.keySet().iterator().next();
                        saveProfiles();
                        activate(active);
                    } else {
                        saveProfiles();
                        profilesDialog();
                    }
                });
            });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.setMargins(dp(4), 0, 0, 0);
            row.addView(ren, cl);
            row.addView(dup, cl);
            row.addView(del, cl);
            card.addView(row, topGap(8));
        }

        TextView add = primaryBtn("＋ ملف جديد (نسخة من الحالي)");
        add.setOnClickListener(v -> {
            d.dismiss();
            inputDialog("اسم الملف الجديد", "", s -> {
                String nn = unique(s);
                profiles.put(nn, save());
                active = nn;
                saveProfiles();
                undo.clear();
                refreshSelectionUi();
                toast("تم إنشاء الملف: " + nn);
            });
        });
        TextView close = textBtn("إغلاق");
        close.setOnClickListener(v -> d.dismiss());
        card.addView(add, topGap(14));
        card.addView(buttonRow(close), topGap(6));
        showCard(d, scrollWrap(card), 520, 0);
    }

    // ------------------------------------------------------------ settings dialog

    private void addSwitch(LinearLayout parent, String text, boolean value, BoolSetter setter) {
        Switch s = new Switch(activity);
        s.setText(text);
        s.setTextColor(Color.WHITE);
        s.setTextSize(15);
        s.setChecked(value);
        s.setPadding(0, dp(8), 0, dp(8));
        s.setOnCheckedChangeListener((b, on) -> setter.set(on));
        parent.addView(s, new LinearLayout.LayoutParams(-1, -2));
    }

    private void settingsDialog() {
        Dialog d = baseDialog();
        LinearLayout card = newCard();
        card.addView(titleView("خيارات"));

        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        card.addView(body, topGap(8));

        body.addView(caption("التحرير"));
        addSwitch(body, "محاذاة مغناطيسية (Snap to grid) عند السحب", snap, on -> snap = on);
        addSwitch(body, "اهتزاز عند الضغط", haptic, on -> haptic = on);
        body.addView(caption("ميزات متقدمة (عطّل اللي ما بدك ياه)"), topGap(8));
        addSwitch(body, "أزرار مجموعات (Control Groups)", fGroups, on -> fGroups = on);
        addSwitch(body, "أزرار ماكرو", fMacro, on -> fMacro = on);
        addSwitch(body, "لوحات تظهر حسب الحالة", fPanels, on -> fPanels = on);
        addSwitch(body, "إخفاء تلقائي للأزرار بعد فترة بدون استخدام", autohide, on -> autohide = on);

        final int[] secs = {3, 5, 10};
        final String[] secNames = {"3 ثواني", "5 ثواني", "10 ثواني"};
        int si = 1;
        for (int i = 0; i < secs.length; i++) if (secs[i] == autohideSec) si = i;
        Dropdown secDd = new Dropdown("مدة الانتظار قبل الإخفاء", secNames, si, null);
        Dropdown themeDd = new Dropdown("الثيم", THEME_NAMES, themeIdx, null);
        // read the dropdown values on close
        d.setOnDismissListener(x -> {
            autohideSec = secs[secDd.index];
            themeIdx = themeDd.index;
            saveSettings();
            rebuild();
        });
        body.addView(twoColumns(secDd.view, themeDd.view), topGap(10));

        TextView close = primaryBtn("تم");
        close.setOnClickListener(v -> d.dismiss());
        card.addView(buttonRow(close), topGap(14));
        showCard(d, scrollWrap(card), 560, 0);
    }

    // ------------------------------------------------------------ key dialog

    private static String compose(boolean[] mods, String main) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < MODIFIERS.length; i++)
            if (mods[i] && !MODIFIERS[i].equals(main)) sb.append(MODIFIERS[i]).append('+');
        return sb.append(main).toString();
    }

    private TextView chip(String text, boolean on) {
        TextView c = new TextView(activity);
        c.setText(text);
        c.setTextSize(12);
        c.setGravity(Gravity.CENTER);
        c.setSingleLine();
        styleChip(c, on);
        return c;
    }

    private void styleChip(TextView c, boolean on) {
        c.setTextColor(on ? Color.WHITE : 0xFFB0BAC0);
        c.setBackground(box(on ? 0xFF2E6F78 : 0xFF1B1F24, dp(12), on ? TEAL : 0xFF4A5560));
    }

    /** Add / edit dialog with live preview: type, key, modifiers, shape, colour, icon, panel... */
    private void ask(Key existing) {
        final Key w = existing != null ? existing.copy() : new Key("A", 0.5f, 0.5f);

        final List<Type> avail = new ArrayList<>();
        avail.add(Type.CLICK);
        avail.add(Type.TOGGLE);
        if (fGroups || w.type == Type.GROUP) avail.add(Type.GROUP);
        if (fMacro || w.type == Type.MACRO) avail.add(Type.MACRO);
        if (fPanels || w.type == Type.PANEL) avail.add(Type.PANEL);
        String[] typeNames = new String[avail.size()];
        for (int i = 0; i < typeNames.length; i++) typeNames[i] = TYPE_NAMES[avail.get(i).ordinal()];

        // split an existing name such as CTRL+SHIFT+Q into modifiers + main key
        final boolean[] mods = new boolean[MODIFIERS.length];
        String mainName = "A";
        if (existing != null && w.isKeyType()) {
            String[] parts = w.name.split("\\+");
            List<String> others = new ArrayList<>();
            for (String p : parts) {
                int mi = indexOf(MODIFIERS, p);
                if (mi >= 0) mods[mi] = true; else others.add(p);
            }
            if (others.isEmpty()) { // a lone modifier such as SHIFT is the main key itself
                mainName = parts[parts.length - 1];
                int mi = indexOf(MODIFIERS, mainName);
                if (mi >= 0) mods[mi] = false;
            } else {
                mainName = others.get(others.size() - 1);
            }
        }
        final List<String> keyItems = new ArrayList<>(Arrays.asList(MAIN_KEYS));
        if (!keyItems.contains(mainName)) keyItems.add(0, mainName);

        int colorIdx = 0;
        for (int i = 0; i < COLOR_VALUES.length; i++) if (COLOR_VALUES[i] == w.color) colorIdx = i;
        int[] colorShown = new int[COLOR_VALUES.length];
        for (int i = 0; i < colorShown.length; i++) colorShown[i] = i == 0 ? Color.WHITE : COLOR_VALUES[i];
        int delayIdx = 1;
        for (int i = 0; i < DELAYS.length; i++) if (DELAYS[i] == w.delay) delayIdx = i;

        final Runnable[] refresh = new Runnable[1];
        final Runnable cb = () -> refresh[0].run();

        final Dropdown typeDd = new Dropdown("نوع الأمر", typeNames, Math.max(0, avail.indexOf(w.type)), cb);
        final Dropdown keyDd = new Dropdown("المفتاح", keyItems.toArray(new String[0]), keyItems.indexOf(mainName), cb);
        final Dropdown shapeDd = new Dropdown("الشكل", SHAPE_NAMES, w.shape.ordinal(), cb);
        final Dropdown colorDd = new Dropdown("اللون", COLOR_NAMES, colorIdx, cb).withColors(colorShown);
        final Dropdown iconDd = new Dropdown("الأيقونة", ICON_NAMES, Math.max(0, indexOf(ICON_SYMBOLS, w.icon)), cb);
        final Dropdown panelDd = new Dropdown("يظهر في", PANEL_NAMES, w.panel, cb);
        final Dropdown targetDd = new Dropdown("يتحكم بـ", TARGET_NAMES, w.target - 1, cb);
        final Dropdown delayDd = new Dropdown("الفاصل بين الخطوات", DELAY_NAMES, delayIdx, cb);
        panelDd.view.setVisibility(fPanels ? View.VISIBLE : View.GONE);

        final EditText macroEdit = editField(w.macro, "Q, W, CTRL+1, WAIT200, E");
        final EditText labelEdit = editField(w.label, "اختياري");
        watch(macroEdit, cb);
        watch(labelEdit, cb);

        // modifiers: three toggle chips
        final LinearLayout modBox = new LinearLayout(activity);
        modBox.setOrientation(LinearLayout.VERTICAL);
        modBox.addView(caption("مفاتيح مساعدة (اختياري)"));
        LinearLayout chips = new LinearLayout(activity);
        for (int i = 0; i < MODIFIERS.length; i++) {
            final int idx = i;
            final TextView c = chip(MODIFIERS[i], mods[i]);
            c.setOnClickListener(v -> {
                mods[idx] = !mods[idx];
                styleChip(c, mods[idx]);
                refresh[0].run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(48), 1);
            lp.setMargins(dp(2), dp(0), dp(2), 0);
            chips.addView(c, lp);
        }
        modBox.addView(chips);

        final LinearLayout macroBox = new LinearLayout(activity);
        macroBox.setOrientation(LinearLayout.VERTICAL);
        macroBox.addView(caption("التسلسل (مفاتيح مفصولة بفاصلة أو مسافة)"));
        macroBox.addView(macroEdit);

        final LinearLayout labelBox = new LinearLayout(activity);
        labelBox.setOrientation(LinearLayout.VERTICAL);
        labelBox.addView(caption("نص على الزر"));
        labelBox.addView(labelEdit);

        final LinearLayout cell2 = new LinearLayout(activity);
        cell2.setOrientation(LinearLayout.VERTICAL);
        cell2.addView(keyDd.view);
        cell2.addView(targetDd.view);
        cell2.addView(delayDd.view);

        final TextView hint = new TextView(activity);
        hint.setTextColor(0xFF9AA4AB);
        hint.setTextSize(12);
        hint.setPadding(dp(4), dp(6), dp(4), 0);

        // live preview
        final Key pk = w.copy();
        final Dialog dialog = baseDialog();
        final KeyView pv = new KeyView(activity, pk, density, theme());
        final FrameLayout pvBox = new FrameLayout(activity);
        pvBox.addView(pv, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
        final TextView previewName = new TextView(activity);
        previewName.setTextColor(ACCENT);
        previewName.setTextSize(14);

        refresh[0] = () -> {
            Type t = avail.get(typeDd.index);
            boolean keyType = t == Type.CLICK || t == Type.TOGGLE || t == Type.GROUP;
            keyDd.view.setVisibility(keyType ? View.VISIBLE : View.GONE);
            targetDd.view.setVisibility(t == Type.PANEL ? View.VISIBLE : View.GONE);
            delayDd.view.setVisibility(t == Type.MACRO ? View.VISIBLE : View.GONE);
            modBox.setVisibility(keyType ? View.VISIBLE : View.GONE);
            macroBox.setVisibility(t == Type.MACRO ? View.VISIBLE : View.GONE);
            hint.setText(TYPE_HINTS[t.ordinal()]);

            pk.type = t;
            pk.name = keyType ? compose(mods, keyItems.get(keyDd.index))
                    : (t == Type.MACRO ? "M" : "P" + (targetDd.index + 1));
            pk.label = labelEdit.getText().toString().trim();
            pk.shape = Shape.values()[shapeDd.index];
            pk.color = COLOR_VALUES[colorDd.index];
            pk.icon = ICON_SYMBOLS[iconDd.index];
            pk.size = 1.15f;
            previewName.setText(pk.label.isEmpty() ? pk.name : pk.label);
            int[] wh = sizeOf(pk);
            ViewGroup.LayoutParams lp = pv.getLayoutParams();
            lp.width = wh[0];
            lp.height = wh[1];
            pv.setLayoutParams(lp);
            pv.post(pv::refreshLook);
        };

        // header: title, name, preview
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(activity);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(titleView(existing == null ? "إضافة زر" : "تعديل الزر"));
        titles.addView(previewName);
        header.addView(titles, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(pvBox, new LinearLayout.LayoutParams(dp(92), dp(64)));

        // fields
        LinearLayout fields = new LinearLayout(activity);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.addView(twoColumns(typeDd.view, cell2), topGap(4));
        fields.addView(hint);
        fields.addView(twoColumns(modBox, shapeDd.view), topGap(10));
        fields.addView(macroBox, topGap(10));
        fields.addView(twoColumns(colorDd.view, iconDd.view), topGap(10));
        fields.addView(twoColumns(panelDd.view, labelBox), topGap(10));

        // buttons
        TextView apply = primaryBtn("طبّق");
        TextView cancel = textBtn("إلغاء");
        cancel.setOnClickListener(v -> dialog.dismiss());
        apply.setOnClickListener(v -> {
            Type t = avail.get(typeDd.index);
            boolean keyType = t == Type.CLICK || t == Type.TOGGLE || t == Type.GROUP;
            String name;
            if (keyType) {
                name = compose(mods, keyItems.get(keyDd.index));
                if (!valid(name)) { toast("مفتاح غير معروف"); return; }
            } else if (t == Type.MACRO) {
                String m = macroEdit.getText().toString();
                if (!macroValid(m)) { toast("التسلسل غير صالح — تأكد من أسماء المفاتيح"); return; }
                w.macro = m.trim().toUpperCase(Locale.ROOT);
                w.delay = DELAYS[delayDd.index];
                name = "M";
            } else {
                w.target = targetDd.index + 1;
                name = "P" + w.target;
            }
            w.type = t;
            w.name = name;
            w.label = labelEdit.getText().toString().trim();
            w.shape = Shape.values()[shapeDd.index];
            w.color = COLOR_VALUES[colorDd.index];
            w.icon = ICON_SYMBOLS[iconDd.index];
            if (fPanels) w.panel = panelDd.index;

            pushUndo(save());
            if (existing != null) {
                existing.copyFrom(w);
            } else {
                keys.add(w);
                selected = w;
            }
            dialog.dismiss();
            rebuild();
        });

        LinearLayout card = newCard();
        card.addView(header);
        card.addView(scrollWrap(fields), new LinearLayout.LayoutParams(-1, 0, 1));
        card.addView(buttonRow(apply, cancel), topGap(10));

        android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        showCard(dialog, card, 640, Math.min(dp(440), Math.round(dm.heightPixels * 0.92f)));
        refresh[0].run();
    }

    // ------------------------------------------------------------ export / import

    private String bundle() {
        try {
            return new JSONObject(save()).put("name", active).toString(2);
        } catch (JSONException e) {
            return save();
        }
    }

    private void exportDialog() {
        choiceDialog("تصدير الملف \"" + active + "\"",
                new String[]{"حفظ كملف (مجلد Download)", "مشاركة (واتساب، تيليغرام...)", "نسخ إلى الحافظة"},
                new Runnable[]{this::exportFile, this::exportShare, () -> {
                    clipboard().setPrimaryClip(ClipData.newPlainText("hotkeys", bundle()));
                    toast("تم نسخ التخطيط");
                }});
    }

    private void exportFile() {
        String fname = "hotkeys-" + active.replaceAll("[^\\p{L}\\p{N}_-]+", "_") + ".json";
        byte[] data = bundle().getBytes(StandardCharsets.UTF_8);
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fname);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/json");
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/GeneralsHotkeys");
                Uri uri = activity.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) throw new java.io.IOException("insert failed");
                try (OutputStream os = activity.getContentResolver().openOutputStream(uri)) {
                    if (os == null) throw new java.io.IOException("open failed");
                    os.write(data);
                }
                toast("تم الحفظ: Download/GeneralsHotkeys/" + fname);
            } else {
                File dir = activity.getExternalFilesDir(null);
                if (dir == null) throw new java.io.IOException("no storage");
                File f = new File(dir, fname);
                try (FileOutputStream os = new FileOutputStream(f)) {
                    os.write(data);
                }
                toast("تم الحفظ: " + f.getAbsolutePath());
            }
        } catch (Exception e) {
            toast("تعذّر حفظ الملف");
        }
    }

    private void exportShare() {
        Intent send = new Intent(Intent.ACTION_SEND);
        send.setType("text/plain");
        send.putExtra(Intent.EXTRA_SUBJECT, "hotkeys-" + active);
        send.putExtra(Intent.EXTRA_TEXT, bundle());
        activity.startActivity(Intent.createChooser(send, "مشاركة التخطيط"));
    }

    private void importDialog() {
        choiceDialog("استيراد تخطيط",
                new String[]{"من ملف", "من الحافظة"},
                new Runnable[]{() -> {
                    Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    i.addCategory(Intent.CATEGORY_OPENABLE);
                    i.setType("*/*");
                    try {
                        activity.startActivityForResult(i, REQ_IMPORT);
                    } catch (Exception e) {
                        toast("تعذّر فتح مدير الملفات");
                    }
                }, () -> {
                    ClipData clip = clipboard().getPrimaryClip();
                    String text = clip == null || clip.getItemCount() == 0
                            ? "" : String.valueOf(clip.getItemAt(0).getText());
                    importText(text);
                }});
    }

    private void handleResult(int req, int res, Intent data) {
        if (req != REQ_IMPORT || res != Activity.RESULT_OK || data == null || data.getData() == null) return;
        try (InputStream in = activity.getContentResolver().openInputStream(data.getData())) {
            if (in == null) throw new java.io.IOException("open failed");
            BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            char[] buf = new char[4096];
            int n;
            while ((n = r.read(buf)) > 0 && sb.length() < 1_000_000) sb.append(buf, 0, n);
            importText(sb.toString());
        } catch (Exception e) {
            toast("تعذّرت قراءة الملف");
        }
    }

    /** Imports a layout as a new profile and switches to it. */
    private void importText(String text) {
        if (!load(text)) { toast("الملف/الحافظة لا يحتوي على تخطيط صالح"); return; }
        String name = "";
        try { name = new JSONObject(text).optString("name", ""); } catch (JSONException ignored) { }
        if (name.isEmpty()) name = "مستورد";
        name = unique(name);
        profiles.put(name, save());
        active = name;
        saveProfiles();
        undo.clear();
        Arrays.fill(panelOpen, false);
        rebuild();
        toast("تم الاستيراد في الملف: " + name);
    }

    // ------------------------------------------------------------ storage

    private String save() {
        try {
            JSONArray list = new JSONArray();
            for (Key k : keys)
                list.put(new JSONObject().put("key", k.name).put("x", k.x).put("y", k.y)
                        .put("shape", k.shape.name()).put("size", k.size).put("alpha", k.alpha)
                        .put("type", k.type.name()).put("label", k.label).put("icon", k.icon)
                        .put("color", k.color).put("panel", k.panel).put("target", k.target)
                        .put("macro", k.macro).put("delay", k.delay));
            return new JSONObject().put("keys", list).toString();
        } catch (JSONException e) {
            return "";
        }
    }

    private boolean load(String text) {
        try {
            JSONObject root = new JSONObject(text);
            JSONArray list = root.getJSONArray("keys");
            // Layouts saved by the old version had one global size / opacity.
            float defSize = (float) root.optDouble("scale", 1.0);
            float defAlpha = (float) root.optDouble("opacity", 0.78);
            List<Key> read = new ArrayList<>();
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.getJSONObject(i);
                Key k = new Key(o.getString("key"),
                        clamp((float) o.getDouble("x")), clamp((float) o.getDouble("y")));
                k.size = clamp((float) o.optDouble("size", defSize), 0.5f, 2f);
                k.alpha = clamp((float) o.optDouble("alpha", defAlpha), 0.2f, 1f);
                try {
                    k.shape = Shape.valueOf(o.optString("shape", "SQUARE"));
                } catch (IllegalArgumentException ex) {
                    k.shape = Shape.SQUARE;
                }
                try {
                    k.type = Type.valueOf(o.optString("type", o.optBoolean("toggle", false) ? "TOGGLE" : "CLICK"));
                } catch (IllegalArgumentException ex) {
                    k.type = Type.CLICK;
                }
                k.label = o.optString("label", "");
                k.icon = o.optString("icon", "");
                k.color = o.optInt("color", 0);
                k.panel = Math.max(0, Math.min(3, o.optInt("panel", 0)));
                k.target = Math.max(1, Math.min(3, o.optInt("target", 1)));
                k.macro = o.optString("macro", "");
                k.delay = Math.max(10, Math.min(2000, o.optInt("delay", 60)));
                if (k.isKeyType() && !valid(k.name)) return false;
                if (k.type == Type.MACRO && !macroValid(k.macro)) return false;
                read.add(k);
            }
            keys.clear();
            keys.addAll(read);
            selected = null;
            return true;
        } catch (JSONException e) {
            return false;
        }
    }
}
