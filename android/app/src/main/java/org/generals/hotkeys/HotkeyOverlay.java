package org.generals.hotkeys;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.libsdl.app.SDLActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * On-screen hotkeys with an in-game editor. Use: HotkeyOverlay.attach(this);
 *
 * Every hotkey is its own small view added straight to the activity's content
 * view (there is no full-screen overlay view any more). Android's split-touch
 * routing then sends each finger to whichever view is under it, so one finger
 * can hold a hotkey while another finger plays on the game surface.
 */
public class HotkeyOverlay {
    private enum Shape { CIRCLE, SQUARE, RECT, HEX }

    private static class Key {
        String name;
        float x, y;            // centre, as a fraction of the screen
        Shape shape = Shape.SQUARE;
        float size = 1f;       // multiplier of 48dp
        float alpha = 0.78f;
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
        private final Path path = new Path();
        private final Region region = new Region();

        KeyView(Context c, Key key, float density) {
            super(c);
            this.key = key;
            this.density = density;
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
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
            stroke.setColor(selected ? 0xFFE0B550 : 0xFF6FB3BD);
            canvas.drawPath(path, stroke);

            float w = getWidth(), h = getHeight();
            float ts = Math.min(w, h) * 0.38f;
            text.setTextSize(ts);
            float avail = w * (key.shape == Shape.CIRCLE || key.shape == Shape.HEX ? 0.68f : 0.82f);
            float tw = text.measureText(key.name);
            if (tw > avail) text.setTextSize(ts * avail / tw);
            Paint.FontMetrics fm = text.getFontMetrics();
            canvas.drawText(key.name, w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, text);
        }
    }

    /** Keys that a phone keyboard does not have, offered in the add / edit dialog. */
    private static final String[] SPECIAL = {
            "CTRL", "SHIFT", "ALT", "ESC", "TAB", "DELETE", "BACKSPACE", "ENTER",
            "SPACE", "HOME", "END", "PAGEUP", "PAGEDOWN", "INSERT", "UP", "DOWN",
            "LEFT", "RIGHT", "F1", "F2", "F3", "F4", "F5", "F6",
            "F7", "F8", "F9", "F10", "F11", "F12"
    };

    private final Activity activity;
    private final SharedPreferences prefs;
    private final float density;
    private final ViewGroup content;
    private final List<Key> keys = new ArrayList<>();
    private final List<View> added = new ArrayList<>();
    private final List<KeyView> keyViews = new ArrayList<>();
    private boolean editing;
    private Key selected;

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

    private TextView button(String text, int stroke) {
        TextView v = new TextView(activity);
        v.setText(text);
        v.setTextColor(Color.WHITE);
        v.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xCC17222A);
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(1), stroke);
        v.setBackground(bg);
        return v;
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

        if (editing) {
            View dim = new View(activity);
            dim.setBackgroundColor(0x66000000);
            dim.setClickable(true); // while editing, the game gets no touches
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

        TextView gear = button("⚙", 0xFFE0B550);
        gear.setAlpha(editing ? 1f : 0.6f);
        gear.setOnClickListener(v -> {
            if (editing) load(prefs.getString("layout", ""), true); // close without saving
            editing = !editing;
            selected = null;
            rebuild();
        });
        FrameLayout.LayoutParams gp = new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.TOP | Gravity.RIGHT);
        gp.setMargins(0, dp(editing ? 60 : 8), dp(8), 0);
        add(gear, gp);

        if (editing) {
            addToolbar();
            addSliders();
        }
    }

    private boolean press(KeyView v, MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                // Outside the drawn shape (corner of the box): let the game have this finger.
                if (!v.hit(e.getX(), e.getY())) return false;
                v.setDown(true);
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                v.setDown(false);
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

    private void addToolbar() {
        LinearLayout bar = new LinearLayout(activity);
        bar.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        tool(bar, "إضافة", () -> ask(null));
        tool(bar, "تعديل", () -> {
            if (selected != null) ask(selected);
            else toast("اختر زراً أولاً");
        });
        tool(bar, "حذف", () -> {
            if (selected == null) { toast("اختر زراً أولاً"); return; }
            keys.remove(selected);
            selected = null;
            rebuild();
        });
        tool(bar, "الافتراضي", () -> { reset(); rebuild(); });
        tool(bar, "حفظ", () -> {
            prefs.edit().putString("layout", save()).apply();
            editing = false;
            selected = null;
            rebuild();
        });
        tool(bar, "تصدير", () -> {
            clipboard().setPrimaryClip(ClipData.newPlainText("hotkeys", save()));
            toast("تم نسخ التخطيط");
        });
        tool(bar, "استيراد", () -> {
            ClipData clip = clipboard().getPrimaryClip();
            String text = clip == null ? "" : String.valueOf(clip.getItemAt(0).getText());
            if (load(text)) rebuild();
            else toast("الحافظة لا تحتوي على تخطيط صالح");
        });
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.addView(bar);
        add(scroll, new FrameLayout.LayoutParams(-2, dp(48), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
    }

    private void tool(LinearLayout bar, String label, Runnable action) {
        TextView v = button(label, 0xFF35525A);
        v.setPadding(dp(14), 0, dp(14), 0);
        v.setOnClickListener(x -> action.run());
        bar.addView(v, new LinearLayout.LayoutParams(-2, -1));
    }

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
        row.setBackgroundColor(0x88000000);
        slider(row, "الحجم" + who, Math.round(size * 100) - 50, 150, p -> {
            for (Key k : targets()) k.size = (p + 50) / 100f;
        });
        slider(row, "الوضوح" + who, Math.round(alpha * 100) - 20, 80, p -> {
            for (Key k : targets()) k.alpha = (p + 20) / 100f;
        });
        add(row, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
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

    private void slider(LinearLayout row, String label, int value, int max, IntSetter setter) {
        LinearLayout box = new LinearLayout(activity);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), 0, dp(16), dp(12));
        TextView title = new TextView(activity);
        title.setText(label);
        title.setTextColor(Color.WHITE);
        SeekBar bar = new SeekBar(activity);
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (user) { setter.set(p); applyLive(); }
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(title);
        box.addView(bar);
        row.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private Button smallButton(String text) {
        Button b = new Button(activity);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setMinHeight(0);
        b.setMinimumHeight(dp(36));
        b.setPadding(dp(4), 0, dp(4), 0);
        return b;
    }

    private TextView label(String text) {
        TextView t = new TextView(activity);
        t.setText(text);
        t.setPadding(0, dp(12), 0, dp(4));
        return t;
    }

    /** Add / edit dialog: key name, shape, and a picker for keys a phone keyboard lacks. */
    private void ask(Key existing) {
        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(8), dp(20), 0);

        EditText input = new EditText(activity);
        input.setSingleLine();
        input.setHint("Q  /  F1  /  CTRL+1");
        if (existing != null) input.setText(existing.name);
        root.addView(input);

        // Keys that are not on the phone keyboard
        root.addView(label("مفاتيح غير موجودة في كيبورد الهاتف (اضغط للإضافة، ويمكن الدمج مثل CTRL+Q)"));
        GridLayout grid = new GridLayout(activity);
        grid.setColumnCount(4);
        for (String name : SPECIAL) addChip(grid, name, () -> {
            String t = input.getText().toString().trim();
            input.setText(t.isEmpty() || t.endsWith("+") ? t + name : t + "+" + name);
            input.setSelection(input.length());
        });
        addChip(grid, "مسح", () -> input.setText(""));
        root.addView(grid);

        // Shape
        root.addView(label("الشكل"));
        final Shape[] shapes = {Shape.CIRCLE, Shape.SQUARE, Shape.RECT, Shape.HEX};
        final String[] shapeNames = {"دائرة", "مربع", "مستطيل", "سداسي"};
        final Shape[] chosen = {existing != null ? existing.shape : Shape.SQUARE};
        final Button[] shapeButtons = new Button[shapes.length];
        LinearLayout shapeRow = new LinearLayout(activity);
        for (int i = 0; i < shapes.length; i++) {
            final int idx = i;
            Button b = smallButton(shapeNames[i]);
            shapeButtons[i] = b;
            b.setOnClickListener(x -> {
                chosen[0] = shapes[idx];
                for (int j = 0; j < shapeButtons.length; j++)
                    shapeButtons[j].setAlpha(shapes[j] == chosen[0] ? 1f : 0.45f);
            });
            b.setAlpha(shapes[i] == chosen[0] ? 1f : 0.45f);
            shapeRow.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(shapeRow);

        ScrollView scroll = new ScrollView(activity);
        scroll.addView(root);

        new AlertDialog.Builder(activity)
                .setTitle("اسم المفتاح")
                .setView(scroll)
                .setPositiveButton("موافق", (d, w) -> {
                    String name = input.getText().toString().replace(" ", "")
                            .toUpperCase(java.util.Locale.ROOT);
                    if (!valid(name)) { toast("مفتاح غير معروف"); return; }
                    if (existing != null) {
                        existing.name = name;
                        existing.shape = chosen[0];
                    } else {
                        Key k = new Key(name, 0.5f, 0.5f);
                        k.shape = chosen[0];
                        keys.add(k);
                        selected = k;
                    }
                    rebuild();
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private void addChip(GridLayout grid, String text, Runnable action) {
        Button b = smallButton(text);
        b.setOnClickListener(x -> action.run());
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.setMargins(dp(2), dp(2), dp(2), dp(2));
        grid.addView(b, lp);
    }

    private static boolean valid(String name) {
        if (name.isEmpty()) return false;
        for (String p : name.split("\\+"))
            if (code(p) == KeyEvent.KEYCODE_UNKNOWN) return false;
        return true;
    }

    private String save() {
        try {
            JSONArray list = new JSONArray();
            for (Key k : keys)
                list.put(new JSONObject().put("key", k.name).put("x", k.x).put("y", k.y)
                        .put("shape", k.shape.name()).put("size", k.size).put("alpha", k.alpha));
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
