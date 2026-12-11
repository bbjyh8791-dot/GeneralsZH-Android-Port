package org.generals.hotkeys;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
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
import android.text.TextUtils;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListPopupWindow;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.libsdl.app.SDLActivity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * On-screen hotkeys with an in-game editor. Use: HotkeyOverlay.attach(this);
 *
 * Every hotkey is its own small view added straight to the activity's content
 * view (there is no full-screen overlay view any more). Android's split-touch
 * routing then sends each finger to whichever view is under it, so one finger
 * can hold a hotkey while another finger plays on the game surface.
 *
 * Editor: floating toolbar, dropdown-based key dialog (key / modifiers /
 * command type / shape) and a gear button that can be moved with a long press.
 */
public class HotkeyOverlay {
    private enum Shape { CIRCLE, SQUARE, RECT, HEX }

    private static final int ACCENT = 0xFFE0B550;
    private static final int TEAL = 0xFF6FB3BD;
    private static final int PANEL = 0xEE12171C;
    private static final int LINE = 0xFF35525A;
    private static final int GREEN = 0xFF2E7D6B;
    private static final int RED = 0xFFE57373;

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

    private static class Key {
        String name;
        float x, y;            // centre, as a fraction of the screen
        Shape shape = Shape.SQUARE;
        float size = 1f;       // multiplier of 48dp
        float alpha = 0.78f;
        boolean toggle;        // false = Click (held while touched), true = Toggle (tap on / tap off)
        Key(String name, float x, float y) { this.name = name; this.x = x; this.y = y; }
    }

    /** One on-screen button, drawn in its own shape and hit-tested against that shape. */
    private static class KeyView extends View {
        final Key key;
        final float density;
        boolean selected, down;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Region region = new Region();

        KeyView(Context c, Key key, float density) {
            super(c);
            this.key = key;
            this.density = density;
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            dot.setStyle(Paint.Style.FILL);
            text.setColor(Color.WHITE);
            text.setTextAlign(Paint.Align.CENTER);
            text.setFakeBoldText(true);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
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

        /** True when the point is inside the drawn shape, not just its bounding box. */
        boolean hit(float x, float y) {
            return region.contains(Math.round(x), Math.round(y));
        }

        /** Sends the key press / release to the game. Safe to call repeatedly. */
        void setDown(boolean d) {
            if (d == down) return;
            down = d;
            String[] parts = key.name.split("\\+");
            if (d) {
                for (String p : parts) SDLActivity.onNativeKeyDown(code(p));
            } else {
                for (int i = parts.length - 1; i >= 0; i--) SDLActivity.onNativeKeyUp(code(parts[i]));
            }
            setAlpha(d ? 1f : key.alpha);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            fill.setColor(down ? 0xFF2C4A55 : 0xCC17222A);
            canvas.drawPath(path, fill);
            stroke.setStrokeWidth(Math.max(1f, density) * (selected ? 2.5f : 1f));
            int sc = selected ? ACCENT : (key.toggle && down ? 0xFF7CE08A : TEAL);
            stroke.setColor(sc);
            canvas.drawPath(path, stroke);

            float w = getWidth(), h = getHeight();
            if (key.toggle) { // small dot marks a Toggle key; lit while it is on
                dot.setColor(down ? 0xFF7CE08A : 0x886FB3BD);
                canvas.drawCircle(w * 0.5f, h - 7 * density, 2.5f * density, dot);
            }
            float ts = Math.min(w, h) * 0.38f;
            text.setTextSize(ts);
            float avail = w * (key.shape == Shape.CIRCLE || key.shape == Shape.HEX ? 0.68f : 0.82f);
            float tw = text.measureText(key.name);
            if (tw > avail) text.setTextSize(ts * avail / tw);
            Paint.FontMetrics fm = text.getFontMetrics();
            canvas.drawText(key.name, w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, text);
        }
    }

    private final Activity activity;
    private final SharedPreferences prefs;
    private final float density;
    private final ViewGroup content;
    private final List<Key> keys = new ArrayList<>();
    private final List<View> added = new ArrayList<>();
    private final List<KeyView> keyViews = new ArrayList<>();
    private boolean editing;
    private Key selected;
    private float gearX = -1f, gearY = -1f; // centre as a fraction; -1 = default (top right)
    private TextView status;
    private View toolEdit, toolDelete;

    /** On/off switch for the launcher's Interface page. */
    public static View createToggle(Context c) {
        SharedPreferences p = c.getSharedPreferences("hotkeys", Context.MODE_PRIVATE);
        android.widget.Switch toggle = new android.widget.Switch(c);
        toggle.setText("أزرار الاختصارات على الشاشة");
        toggle.setChecked(p.getBoolean("enabled", true));
        toggle.setOnCheckedChangeListener((b, on) -> p.edit().putBoolean("enabled", on).apply());
        return toggle;
    }

    public static void attach(Activity activity) {
        if (!activity.getSharedPreferences("hotkeys", Context.MODE_PRIVATE)
                .getBoolean("enabled", true)) return;
        new HotkeyOverlay(activity);
    }

    private HotkeyOverlay(Activity a) {
        activity = a;
        density = a.getResources().getDisplayMetrics().density;
        prefs = a.getSharedPreferences("hotkeys", Context.MODE_PRIVATE);
        gearX = prefs.getFloat("gear_x", -1f);
        gearY = prefs.getFloat("gear_y", -1f);
        if (!load(prefs.getString("layout", ""))) reset();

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

    private void rebuild() {
        if (content.getWidth() == 0 || content.getHeight() == 0) return;
        for (KeyView kv : keyViews) kv.setDown(false); // never leave a key stuck down
        for (View v : added) content.removeView(v);
        added.clear();
        keyViews.clear();
        status = null;
        toolEdit = toolDelete = null;

        if (editing) {
            View dim = new View(activity);
            dim.setBackgroundColor(0x66000000);
            dim.setClickable(true); // while editing, the game gets no touches
            dim.setOnClickListener(v -> { // tap on empty space = deselect
                if (selected != null) { selected = null; rebuild(); }
            });
            add(dim, new FrameLayout.LayoutParams(-1, -1));
        }

        for (Key k : keys) {
            KeyView v = new KeyView(activity, k, density);
            v.selected = editing && k == selected;
            v.setAlpha(k.alpha);
            int[] wh = sizeOf(k);
            add(v, new FrameLayout.LayoutParams(wh[0], wh[1], Gravity.TOP | Gravity.LEFT));
            place(k, v);
            v.setOnTouchListener((view, e) -> editing ? drag(k, v, e) : press(v, e));
            keyViews.add(v);
        }

        if (editing) {
            addToolbar();
            addStatus();
            addSliders();
        }
        addGear(); // last = on top of everything
    }

    private boolean press(KeyView v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                // Outside the drawn shape (corner of the box): let the game have this finger.
                if (!v.hit(e.getX(), e.getY())) return false;
                v.setDown(v.key.toggle ? !v.down : true);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (!v.key.toggle) v.setDown(false);
                return true;
            default:
                return true;
        }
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

    private boolean drag(Key k, KeyView v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                selected = k;
                for (KeyView o : keyViews) {
                    o.selected = o.key == k;
                    o.invalidate();
                }
                refreshSelectionUi();
                return true;
            case MotionEvent.ACTION_MOVE:
                int[] origin = new int[2];
                content.getLocationOnScreen(origin);
                k.x = clamp((e.getRawX() - origin[0]) / content.getWidth());
                k.y = clamp((e.getRawY() - origin[1]) / content.getHeight());
                place(k, v);
                return true;
            case MotionEvent.ACTION_UP:
                content.post(this::rebuild); // refresh the slider labels
                return true;
            default:
                return true;
        }
    }

    private static float clamp(float f) { return Math.max(0.03f, Math.min(0.97f, f)); }

    private static float clamp(float f, float lo, float hi) { return Math.max(lo, Math.min(hi, f)); }

    // ------------------------------------------------------------------ gear

    private void toggleEditing() {
        if (editing) load(prefs.getString("layout", ""), true); // close without saving
        editing = !editing;
        selected = null;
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

    // --------------------------------------------------------------- toolbar

    private void addToolbar() {
        LinearLayout bar = new LinearLayout(activity);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(6), dp(4), dp(6), dp(4));
        bar.setBackground(box(PANEL, dp(26), LINE));

        // right side: key actions
        tool(bar, "＋", "إضافة", ACCENT, 0, () -> ask(null));
        toolEdit = tool(bar, "✎", "تعديل", TEAL, 0, () -> {
            if (selected != null) ask(selected);
            else toast("اختر زراً أولاً");
        });
        toolDelete = tool(bar, "⌫", "حذف", RED, 0, () -> {
            if (selected == null) { toast("اختر زراً أولاً"); return; }
            keys.remove(selected);
            selected = null;
            rebuild();
        });
        divider(bar);
        // middle: layout actions
        tool(bar, "⇧", "تصدير", TEAL, 0, () -> {
            clipboard().setPrimaryClip(ClipData.newPlainText("hotkeys", save()));
            toast("تم نسخ التخطيط");
        });
        tool(bar, "⇩", "استيراد", TEAL, 0, () -> {
            ClipData clip = clipboard().getPrimaryClip();
            String text = clip == null || clip.getItemCount() == 0
                    ? "" : String.valueOf(clip.getItemAt(0).getText());
            if (load(text)) rebuild();
            else toast("الحافظة لا تحتوي على تخطيط صالح");
        });
        tool(bar, "↺", "الافتراضي", TEAL, 0, () -> { reset(); rebuild(); });
        divider(bar);
        // left side: leave the editor
        tool(bar, "✕", "إلغاء", RED, 0, this::toggleEditing);
        tool(bar, "✓", "حفظ", Color.WHITE, GREEN, () -> {
            prefs.edit().putString("layout", save()).apply();
            editing = false;
            selected = null;
            rebuild();
            toast("تم الحفظ");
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
        b.setMinimumWidth(dp(54));
        b.setPadding(dp(8), dp(4), dp(8), dp(4));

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
        lp.setMargins(dp(2), 0, dp(2), 0);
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
            status.setText(selected != null
                    ? "المختار: " + selected.name + (selected.toggle ? " (Toggle)" : "") + " — اسحبه لتحريكه"
                    : "المس زراً لتحديده · اضغط مطولاً على ⚙ لنقله");
        }
        if (toolEdit != null) toolEdit.setAlpha(selected != null ? 1f : 0.4f);
        if (toolDelete != null) toolDelete.setAlpha(selected != null ? 1f : 0.4f);
    }

    // --------------------------------------------------------------- sliders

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
        row.setBackground(box(PANEL, dp(18), LINE));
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
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(title);
        box.addView(bar);
        row.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
    }

    // ---------------------------------------------------------- key dialog

    /** A boxed "field with an arrow" that opens a dark list popup when tapped. */
    private class Dropdown {
        final LinearLayout view = new LinearLayout(activity);
        final TextView value;
        final String[] items;
        int index;

        Dropdown(String label, String[] items, int start, Runnable onChange) {
            this.items = items;
            this.index = start;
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
            value.setText(items[start]);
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
                    t.setTextColor(pos == index ? ACCENT : Color.WHITE);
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
                pw.dismiss();
                if (onChange != null) onChange.run();
            });
            pw.show();
            pw.setSelection(index);
        }
    }

    private static int indexOf(String[] a, String s) {
        for (int i = 0; i < a.length; i++) if (a[i].equals(s)) return i;
        return -1;
    }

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

    /** Add / edit dialog: key, modifiers, command type and shape, all as dropdowns / chips. */
    private void ask(Key existing) {
        // Split an existing name such as CTRL+SHIFT+Q into modifiers + main key.
        final boolean[] mods = new boolean[MODIFIERS.length];
        String mainName = "A";
        if (existing != null) {
            String[] parts = existing.name.split("\\+");
            List<String> others = new ArrayList<>();
            for (String p : parts) {
                int mi = indexOf(MODIFIERS, p);
                if (mi >= 0) mods[mi] = true; else others.add(p);
            }
            if (others.isEmpty()) { // a lone modifier such as SHIFT is the main key itself
                mainName = parts[parts.length - 1];
                mods[indexOf(MODIFIERS, mainName)] = false;
            } else {
                mainName = others.get(others.size() - 1);
            }
        }
        final List<String> keyItems = new ArrayList<>(Arrays.asList(MAIN_KEYS));
        if (!keyItems.contains(mainName)) keyItems.add(0, mainName);

        final Shape[] shapes = Shape.values();
        final String[] shapeNames = {"دائرة", "مربع", "مستطيل", "سداسي"};
        final String[] typeNames = {"زر عادي (Click)", "زر بيفضل متداس (Toggle)"};
        final String[] typeHints = {
                "يبقى مضغوطاً ما دام إصبعك عليه",
                "ضغطة تثبّته مضغوطاً، وضغطة ثانية تفلته"};
        final int typeStart = existing != null && existing.toggle ? 1 : 0;
        final int shapeStart = existing != null ? existing.shape.ordinal() : Shape.SQUARE.ordinal();

        final TextView preview = new TextView(activity);
        preview.setTextColor(ACCENT);
        preview.setTextSize(14);
        final TextView hint = new TextView(activity);
        hint.setTextColor(0xFF9AA4AB);
        hint.setTextSize(12);
        hint.setText(typeHints[typeStart]);
        hint.setPadding(dp(4), dp(6), dp(4), 0);

        final Dropdown[] keyDd = new Dropdown[1];
        final Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> preview.setText(compose(mods, keyItems.get(keyDd[0].index)));

        keyDd[0] = new Dropdown("المفتاح", keyItems.toArray(new String[0]),
                keyItems.indexOf(mainName), () -> refresh[0].run());
        final Dropdown shapeDd = new Dropdown("الشكل", shapeNames, shapeStart, null);
        // type dropdown: also updates the hint line under it
        final Dropdown[] typeHolder = new Dropdown[1];
        typeHolder[0] = new Dropdown("نوع الأمر", typeNames, typeStart,
                () -> hint.setText(typeHints[typeHolder[0].index]));

        // modifiers: three toggle chips
        LinearLayout modBox = new LinearLayout(activity);
        modBox.setOrientation(LinearLayout.VERTICAL);
        TextView modCap = new TextView(activity);
        modCap.setText("مفاتيح مساعدة (اختياري)");
        modCap.setTextSize(12);
        modCap.setTextColor(0xFF9AA4AB);
        modCap.setPadding(dp(4), 0, dp(4), dp(4));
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
            lp.setMargins(dp(2), 0, dp(2), 0);
            chips.addView(c, lp);
        }
        modBox.addView(modCap);
        modBox.addView(chips);

        // header
        LinearLayout header = new LinearLayout(activity);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(activity);
        title.setText(existing == null ? "إضافة زر" : "تعديل الزر");
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(preview);

        // rows of two fields
        LinearLayout row1 = twoColumns(keyDd[0].view, modBox);
        LinearLayout row2 = twoColumns(typeHolder[0].view, shapeDd.view);

        // buttons
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        TextView apply = chip("طبّق", true);
        apply.setTextSize(15);
        apply.setBackground(box(GREEN, dp(20), 0));
        apply.setPadding(dp(28), dp(10), dp(28), dp(10));
        TextView cancel = chip("إلغاء", false);
        cancel.setTextSize(15);
        cancel.setBackground(null);
        cancel.setTextColor(TEAL);
        cancel.setPadding(dp(20), dp(10), dp(20), dp(10));
        cancel.setOnClickListener(v -> dialog.dismiss());
        apply.setOnClickListener(v -> {
            String name = compose(mods, keyItems.get(keyDd[0].index));
            if (!valid(name)) { toast("مفتاح غير معروف"); return; }
            Shape shape = shapes[shapeDd.index];
            boolean toggle = typeHolder[0].index == 1;
            if (existing != null) {
                existing.name = name;
                existing.shape = shape;
                existing.toggle = toggle;
            } else {
                Key k = new Key(name, 0.5f, 0.5f);
                k.shape = shape;
                k.toggle = toggle;
                keys.add(k);
                selected = k;
            }
            dialog.dismiss();
            rebuild();
        });
        LinearLayout buttons = new LinearLayout(activity);
        buttons.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        buttons.addView(apply);
        buttons.addView(cancel);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        card.setBackground(box(0xFF2B2B33, dp(28), 0));
        card.setPadding(dp(22), dp(18), dp(22), dp(12));
        card.addView(header);
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1, -2);
        gap.topMargin = dp(14);
        card.addView(row1, gap);
        LinearLayout.LayoutParams gap2 = new LinearLayout.LayoutParams(-1, -2);
        gap2.topMargin = dp(10);
        card.addView(row2, gap2);
        card.addView(hint);
        LinearLayout.LayoutParams gap3 = new LinearLayout.LayoutParams(-1, -2);
        gap3.topMargin = dp(12);
        card.addView(buttons, gap3);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(card);
        dialog.setContentView(scroll);
        Window w = dialog.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(600), Math.round(activity.getResources().getDisplayMetrics().widthPixels * 0.92f));
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        refresh[0].run();
        dialog.show();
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

    private static boolean valid(String name) {
        if (name.isEmpty()) return false;
        for (String p : name.split("\\+"))
            if (code(p) == KeyEvent.KEYCODE_UNKNOWN) return false;
        return true;
    }

    // ------------------------------------------------------------- storage

    private String save() {
        try {
            JSONArray list = new JSONArray();
            for (Key k : keys)
                list.put(new JSONObject().put("key", k.name).put("x", k.x).put("y", k.y)
                        .put("shape", k.shape.name()).put("size", k.size).put("alpha", k.alpha)
                        .put("toggle", k.toggle));
            return new JSONObject().put("keys", list).toString();
        } catch (JSONException e) {
            return "";
        }
    }

    private void load(String text, boolean resetIfEmpty) {
        if (!load(text) && resetIfEmpty) reset();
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
                if (!valid(o.getString("key"))) return false;
                Key k = new Key(o.getString("key"),
                        clamp((float) o.getDouble("x")), clamp((float) o.getDouble("y")));
                k.size = clamp((float) o.optDouble("size", defSize), 0.5f, 2f);
                k.alpha = clamp((float) o.optDouble("alpha", defAlpha), 0.2f, 1f);
                k.toggle = o.optBoolean("toggle", false);
                try {
                    k.shape = Shape.valueOf(o.optString("shape", "SQUARE"));
                } catch (IllegalArgumentException ex) {
                    k.shape = Shape.SQUARE;
                }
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

    private ClipboardManager clipboard() {
        return (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
    }

    private void toast(String text) {
        Toast.makeText(activity, text, Toast.LENGTH_SHORT).show();
    }
}
