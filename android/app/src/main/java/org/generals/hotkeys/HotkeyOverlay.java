package org.generals.hotkeys;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.libsdl.app.SDLActivity;

import java.util.ArrayList;
import java.util.List;

/** On-screen hotkeys with an in-game editor. Use: HotkeyOverlay.attach(this); */
public class HotkeyOverlay extends FrameLayout {
    private static class Key {
        String name;
        float x, y; // centre, as a fraction of the screen
        Key(String name, float x, float y) { this.name = name; this.x = x; this.y = y; }
    }

    private final List<Key> keys = new ArrayList<>();
    private final SharedPreferences prefs;
    private float scale = 1f, opacity = 0.78f;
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
        activity.addContentView(new HotkeyOverlay(activity),
                new ViewGroup.LayoutParams(-1, -1));
    }

    private HotkeyOverlay(Context c) {
        super(c);
        setLayoutDirection(LAYOUT_DIRECTION_LTR);
        prefs = c.getSharedPreferences("hotkeys", Context.MODE_PRIVATE);
        if (!load(prefs.getString("layout", ""))) reset();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldW, int oldH) {
        super.onSizeChanged(w, h, oldW, oldH);
        post(this::rebuild);
    }

    private void reset() {
        keys.clear();
        String[] names = {"E", "Q", "W", "R", "A", "S", "D", "F", "SPACE", "ESC"};
        for (int i = 0; i < names.length; i++)
            keys.add(new Key(names[i], 0.12f + i * 0.084f, 0.68f));
        scale = 1f;
        opacity = 0.78f;
        selected = null;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView button(String text, int stroke) {
        TextView v = new TextView(getContext());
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

    private void rebuild() {
        removeAllViews();
        setBackgroundColor(editing ? 0x66000000 : Color.TRANSPARENT);
        setClickable(editing); // while editing, the game gets no touches

        int size = dp(48 * scale);
        for (Key k : keys) {
            TextView v = button(k.name, k == selected ? 0xFFE0B550 : 0xFF6FB3BD);
            v.setTextSize(k.name.length() > 3 ? 11 : 15);
            v.setAlpha(opacity);
            addView(v, new LayoutParams(size, size, Gravity.TOP | Gravity.LEFT));
            v.setX(k.x * getWidth() - size / 2f);
            v.setY(k.y * getHeight() - size / 2f);
            v.setOnTouchListener((view, e) -> {
                if (editing) drag(k, view, e);
                else press(k, view, e);
                return true;
            });
        }

        TextView gear = button("⚙", 0xFFE0B550);
        gear.setAlpha(editing ? 1f : 0.6f);
        gear.setOnClickListener(v -> {
            if (editing) load(prefs.getString("layout", ""), true); // close without saving
            editing = !editing;
            selected = null;
            rebuild();
        });
        LayoutParams gp = new LayoutParams(dp(36), dp(36), Gravity.TOP | Gravity.RIGHT);
        gp.setMargins(0, dp(editing ? 60 : 8), dp(8), 0);
        addView(gear, gp);

        if (editing) {
            addToolbar();
            addSliders();
        }
    }

    private void press(Key k, View v, MotionEvent e) {
        int action = e.getActionMasked();
        String[] parts = k.name.split("\\+");
        if (action == MotionEvent.ACTION_DOWN) {
            v.setPressed(true);
            v.setAlpha(1f);
            for (String p : parts) SDLActivity.onNativeKeyDown(code(p));
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            v.setPressed(false);
            v.setAlpha(opacity);
            for (int i = parts.length - 1; i >= 0; i--) SDLActivity.onNativeKeyUp(code(parts[i]));
        }
    }

    private static int code(String name) {
        switch (name) {
            case "ESC": name = "ESCAPE"; break;
            case "CTRL": name = "CTRL_LEFT"; break;
            case "SHIFT": name = "SHIFT_LEFT"; break;
            case "ALT": name = "ALT_LEFT"; break;
        }
        return KeyEvent.keyCodeFromString("KEYCODE_" + name);
    }

    private void drag(Key k, View v, MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            int[] origin = new int[2];
            getLocationOnScreen(origin);
            k.x = clamp((e.getRawX() - origin[0]) / getWidth());
            k.y = clamp((e.getRawY() - origin[1]) / getHeight());
            v.setX(k.x * getWidth() - v.getWidth() / 2f);
            v.setY(k.y * getHeight() - v.getHeight() / 2f);
        } else if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            selected = k;
        } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
            rebuild();
        }
    }

    private static float clamp(float f) { return Math.max(0.03f, Math.min(0.97f, f)); }

    private void addToolbar() {
        LinearLayout bar = new LinearLayout(getContext());
        bar.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        tool(bar, "إضافة", () -> ask(null));
        tool(bar, "تعديل", () -> { if (selected != null) ask(selected); });
        tool(bar, "حذف", () -> { keys.remove(selected); selected = null; rebuild(); });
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
        HorizontalScrollView scroll = new HorizontalScrollView(getContext());
        scroll.addView(bar);
        addView(scroll, new LayoutParams(-2, dp(48), Gravity.TOP | Gravity.CENTER_HORIZONTAL));
    }

    private void tool(LinearLayout bar, String label, Runnable action) {
        TextView v = button(label, 0xFF35525A);
        v.setPadding(dp(14), 0, dp(14), 0);
        v.setOnClickListener(x -> action.run());
        bar.addView(v, new LinearLayout.LayoutParams(-2, -1));
    }

    private void addSliders() {
        LinearLayout row = new LinearLayout(getContext());
        slider(row, "الحجم", Math.round(scale * 100) - 50, 100, p -> scale = (p + 50) / 100f);
        slider(row, "الوضوح", Math.round(opacity * 100) - 20, 80, p -> opacity = (p + 20) / 100f);
        addView(row, new LayoutParams(-1, -2, Gravity.BOTTOM));
    }

    private interface IntSetter { void set(int value); }

    private void slider(LinearLayout row, String label, int value, int max, IntSetter setter) {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), 0, dp(16), dp(12));
        TextView title = new TextView(getContext());
        title.setText(label);
        title.setTextColor(Color.WHITE);
        SeekBar bar = new SeekBar(getContext());
        bar.setMax(max);
        bar.setProgress(value);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) { if (user) setter.set(p); }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { rebuild(); }
        });
        box.addView(title);
        box.addView(bar);
        row.addView(box, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private void ask(Key existing) {
        EditText input = new EditText(getContext());
        input.setSingleLine();
        input.setHint("Q  /  F1  /  CTRL+1");
        if (existing != null) input.setText(existing.name);
        new AlertDialog.Builder(getContext())
                .setTitle("اسم المفتاح")
                .setView(input)
                .setPositiveButton("موافق", (d, w) -> {
                    String name = input.getText().toString().replace(" ", "").toUpperCase(java.util.Locale.ROOT);
                    if (!valid(name)) { toast("مفتاح غير معروف"); return; }
                    if (existing != null) existing.name = name;
                    else keys.add(selected = new Key(name, 0.5f, 0.5f));
                    rebuild();
                })
                .setNegativeButton("إلغاء", null)
                .show();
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
                list.put(new JSONObject().put("key", k.name).put("x", k.x).put("y", k.y));
            return new JSONObject().put("scale", scale).put("opacity", opacity)
                    .put("keys", list).toString();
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
            List<Key> read = new ArrayList<>();
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.getJSONObject(i);
                if (!valid(o.getString("key"))) return false;
                read.add(new Key(o.getString("key"),
                        clamp((float) o.getDouble("x")), clamp((float) o.getDouble("y"))));
            }
            scale = (float) root.getDouble("scale");
            opacity = (float) root.getDouble("opacity");
            keys.clear();
            keys.addAll(read);
            selected = null;
            return true;
        } catch (JSONException e) {
            return false;
        }
    }

    private ClipboardManager clipboard() {
        return (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
    }

    private void toast(String text) {
        Toast.makeText(getContext(), text, Toast.LENGTH_SHORT).show();
    }
}
