package com.generalsx.zerohour;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** First-run introduction for EZ General. */
public final class WelcomeActivity extends Activity {
    private static final String PREFS = "generalszh_setup";
    private static final String PREF_COMPLETED = "welcome_completed";
    private static final String PREF_PAGE = "welcome_page";
    private static final String STATE_PAGE = "welcome_page_state";
    static final String EXTRA_REPLAY = "replay_welcome";
    private static final int PAGE_COUNT = 6;

    private int page;
    private int background;
    private int surface;
    private int accent;
    private int onPrimary;
    private int primaryText;
    private int secondaryText;

    private FrameLayout root;
    private IllustrationView illustration;
    private TextView title;
    private TextView description;
    private LinearLayout dots;
    private Button nextButton;
    private Button skipButton;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.wrap(base));
    }

    @Override
    protected void onCreate(Bundle state) {
        ThemeHelper.apply(this);
        super.onCreate(state);
        ThemeHelper.applyBars(this);

        // GeneralsX @tweak launcher-welcome 19/12/2026 Resolve every welcome accent through the active launcher palette.
        background = UiKit.color(this, R.color.gzh_background);
        surface = UiKit.color(this, R.color.gzh_surface);
        accent = UiKit.color(this, R.color.gzh_primary);
        onPrimary = UiKit.color(this, R.color.gzh_on_primary);
        primaryText = UiKit.color(this, R.color.gzh_on_surface);
        secondaryText = UiKit.color(this, R.color.gzh_on_surface_variant);

        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(background);
        getWindow().getDecorView().setSystemUiVisibility(0);

        if (getIntent().getBooleanExtra(EXTRA_REPLAY, false)) {
            page = 0;
        } else if (state != null) {
            page = Math.max(0, Math.min(PAGE_COUNT - 1, state.getInt(STATE_PAGE, 0)));
        } else {
            page = Math.max(0, Math.min(PAGE_COUNT - 1,
                getSharedPreferences(PREFS, MODE_PRIVATE).getInt(PREF_PAGE, 0)));
        }
        buildLayout();
        renderPage(false);
        InsetUtil.applySafeInsets(root);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt(STATE_PAGE, page);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(PREF_PAGE, page).apply();
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Keep the welcome flow on the launcher's normal device orientation.
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
    }

    private void buildLayout() {
        root = new FrameLayout(this);
        root.setBackgroundColor(background);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        int horizontal = dp(28);
        content.setPadding(horizontal, dp(24), horizontal, dp(18));

        TextView brand = new TextView(this);
        brand.setText(R.string.welcome_brand);
        brand.setTextColor(accent);
        brand.setTextSize(15);
        brand.setLetterSpacing(0.12f);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        brand.setGravity(Gravity.CENTER);
        content.addView(brand, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(34)));

        illustration = new IllustrationView(this);
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(dp(244), dp(244));
        artLp.topMargin = dp(34);
        content.addView(illustration, artLp);

        title = new TextView(this);
        title.setTextColor(accent);
        title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        title.setGravity(Gravity.CENTER);
        title.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        title.setLineSpacing(dp(2), 1.0f);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(28);
        content.addView(title, titleLp);

        description = new TextView(this);
        description.setTextColor(secondaryText);
        description.setTextSize(16);
        description.setGravity(Gravity.CENTER);
        description.setTextAlignment(View.TEXT_ALIGNMENT_CENTER);
        description.setLineSpacing(dp(5), 1.0f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = dp(14);
        content.addView(description, descLp);

        // GeneralsX @tweak launcher-welcome 19/12/2026 Keep pagination and actions in a dedicated bottom-anchored control area.
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        controls.setPadding(horizontal, 0, horizontal, dp(18));

        dots = new LinearLayout(this);
        dots.setGravity(Gravity.CENTER);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(32));
        dotsLp.topMargin = 0;
        dotsLp.bottomMargin = dp(12);
        controls.addView(dots, dotsLp);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setLayoutDirection(View.LAYOUT_DIRECTION_LOCALE);

        nextButton = new Button(this);
        nextButton.setAllCaps(false);
        nextButton.setTextSize(16);
        nextButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        nextButton.setTextColor(onPrimary);
        nextButton.setBackground(roundBackground(accent));
        nextButton.setElevation(dp(2));
        nextButton.setOnClickListener(v -> advance());
        actions.addView(nextButton, new LinearLayout.LayoutParams(0, dp(54), 1f));

        skipButton = new Button(this);
        skipButton.setAllCaps(false);
        skipButton.setTextSize(15);
        skipButton.setTextColor(secondaryText);
        skipButton.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        skipButton.setOnClickListener(v -> finishWelcome());
        LinearLayout.LayoutParams skipLp = new LinearLayout.LayoutParams(0, dp(54), 1f);
        skipLp.setMarginStart(dp(12));
        actions.addView(skipButton, skipLp);

        controls.addView(actions, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(58)));

        FrameLayout.LayoutParams contentLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        contentLp.bottomMargin = dp(120);
        root.addView(content, contentLp);
        root.addView(controls, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        setContentView(root);
    }

    private GradientDrawable roundBackground(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(32));
        return drawable;
    }

    private void advance() {
        if (page >= PAGE_COUNT - 1) {
            finishWelcome();
            return;
        }
        page++;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putInt(PREF_PAGE, page).apply();
        renderPage(true);
    }

    private void renderPage(boolean animate) {
        int[] titles = {
            R.string.welcome_title_1, R.string.welcome_title_2,
            R.string.welcome_title_3, R.string.welcome_title_4,
            R.string.welcome_title_5, R.string.welcome_title_6
        };
        int[] descriptions = {
            R.string.welcome_desc_1, R.string.welcome_desc_2,
            R.string.welcome_desc_3, R.string.welcome_desc_4,
            R.string.welcome_desc_5, R.string.welcome_desc_6
        };

        title.setText(titles[page]);
        description.setText(descriptions[page]);
        nextButton.setText(page == PAGE_COUNT - 1
            ? R.string.welcome_start : R.string.welcome_next);
        skipButton.setText(R.string.welcome_skip);
        illustration.setPage(page);
        updateDots();

        if (animate) {
            illustration.setAlpha(0f);
            illustration.setTranslationY(dp(14));
            title.setAlpha(0f);
            title.setTranslationY(dp(10));
            description.setAlpha(0f);
            description.setTranslationY(dp(10));
            illustration.animate().alpha(1f).translationY(0f)
                .setDuration(320).setInterpolator(new DecelerateInterpolator()).start();
            title.animate().alpha(1f).translationY(0f)
                .setStartDelay(70).setDuration(280).start();
            description.animate().alpha(1f).translationY(0f)
                .setStartDelay(120).setDuration(280).start();
        }
    }

    private void updateDots() {
        dots.removeAllViews();
        for (int i = 0; i < PAGE_COUNT; i++) {
            TextView dot = new TextView(this);
            dot.setText("●");
            dot.setTextSize(11);
            dot.setTextColor(i == page ? accent : secondaryText);
            dot.setAlpha(i == page ? 1f : 0.42f);
            dot.setGravity(Gravity.CENTER);
            dots.addView(dot, new LinearLayout.LayoutParams(dp(24), dp(28)));
        }
    }

    private void finishWelcome() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(PREF_COMPLETED, true).remove(PREF_PAGE).apply();
        if (!getIntent().getBooleanExtra(EXTRA_REPLAY, false)) {
            startActivity(new Intent(this, SetupActivity.class));
        }
        finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** Lightweight vector-style illustrations; no bitmap assets or network needed. */
    private final class IllustrationView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int currentPage;

        IllustrationView(Context context) {
            super(context);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            setContentDescription(getString(R.string.welcome_illustration_description));
        }

        void setPage(int value) {
            currentPage = value;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float scale = getWidth() / 244f;
            canvas.save();
            canvas.scale(scale, scale);
            float cx = 122f, cy = 122f;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(surface);
            canvas.drawCircle(cx, cy, 101f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(3.2f);
            paint.setColor(accent);
            canvas.drawCircle(cx, cy, 101f, paint);
            paint.setStrokeWidth(1.2f);
            paint.setAlpha(90);
            canvas.drawCircle(cx, cy, 88f, paint);
            paint.setAlpha(255);
            paint.setStyle(Paint.Style.FILL);
            switch (currentPage) {
                case 0: drawBrand(canvas, cx, cy); break;
                case 1: drawTank(canvas, cx, cy); break;
                case 2: drawControls(canvas, cx, cy); break;
                case 3: drawPalette(canvas, cx, cy); break;
                case 4: drawSettings(canvas, cx, cy); break;
                default: drawFolder(canvas, cx, cy); break;
            }
            canvas.restore();
        }

        private void stroke(int color, float width) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(width);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        private void fill(int color) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawBrand(Canvas c, float x, float y) {
            fill(accent);
            c.drawCircle(x, y, 48, paint);
            paint.setColor(onPrimary);
            paint.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
            paint.setTextSize(37);
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawText("EZ", x, y + 13, paint);
            paint.setTextSize(9);
            c.drawText("GENERAL", x, y + 29, paint);
        }

        private void drawTank(Canvas c, float x, float y) {
            fill(accent);
            rect.set(x - 49, y + 5, x + 49, y + 31);
            c.drawRoundRect(rect, 12, 12, paint);
            fill(primaryText);
            c.drawCircle(x - 29, y + 31, 10, paint);
            c.drawCircle(x, y + 31, 10, paint);
            c.drawCircle(x + 29, y + 31, 10, paint);
            rect.set(x - 25, y - 18, x + 24, y + 9);
            c.drawRoundRect(rect, 8, 8, paint);
            rect.set(x - 7, y - 34, x + 18, y - 15);
            c.drawRoundRect(rect, 7, 7, paint);
            stroke(accent, 8);
            c.drawLine(x + 13, y - 28, x + 48, y - 28, paint);
            stroke(secondaryText, 2);
            c.drawArc(x - 65, y - 56, x + 65, y + 69, 205, 130, false, paint);
        }

        private void drawControls(Canvas c, float x, float y) {
            fill(accent);
            rect.set(x - 55, y - 47, x + 55, y + 47);
            c.drawRoundRect(rect, 18, 18, paint);
            fill(onPrimary);
            c.drawCircle(x - 22, y - 14, 8, paint);
            c.drawCircle(x + 22, y - 14, 8, paint);
            c.drawCircle(x - 22, y + 18, 8, paint);
            c.drawCircle(x + 22, y + 18, 8, paint);
            stroke(onPrimary, 5);
            c.drawLine(x - 22, y - 14, x - 22, y + 18, paint);
            c.drawLine(x - 38, y + 2, x - 6, y + 2, paint);
        }

        private void drawPalette(Canvas c, float x, float y) {
            int[] colors = { accent, 0xff4caf50, 0xff4a90e2, 0xffffb74d, 0xffb16be3, 0xffe66b78 };
            for (int i = 0; i < colors.length; i++) {
                double angle = Math.PI * 2 * i / colors.length - Math.PI / 2;
                float px = x + (float)Math.cos(angle) * 43;
                float py = y + (float)Math.sin(angle) * 43;
                fill(colors[i]);
                c.drawCircle(px, py, 22, paint);
            }
            fill(surface);
            c.drawCircle(x, y, 27, paint);
            stroke(accent, 4);
            c.drawCircle(x, y, 27, paint);
        }

        private void drawSettings(Canvas c, float x, float y) {
            stroke(accent, 8);
            float[] ys = { y - 38, y, y + 38 };
            float[] knobs = { x + 20, x - 24, x + 2 };
            for (int i = 0; i < ys.length; i++) {
                c.drawLine(x - 53, ys[i], x + 53, ys[i], paint);
                fill(primaryText);
                c.drawCircle(knobs[i], ys[i], 10, paint);
                stroke(accent, 3);
                c.drawCircle(knobs[i], ys[i], 10, paint);
            }
        }

        private void drawFolder(Canvas c, float x, float y) {
            fill(accent);
            Path folder = new Path();
            folder.moveTo(x - 57, y - 30);
            folder.lineTo(x - 12, y - 30);
            folder.lineTo(x + 1, y - 13);
            folder.lineTo(x + 57, y - 13);
            folder.quadTo(x + 65, y - 13, x + 62, y - 3);
            folder.lineTo(x + 51, y + 43);
            folder.quadTo(x + 49, y + 51, x + 40, y + 51);
            folder.lineTo(x - 48, y + 51);
            folder.quadTo(x - 59, y + 51, x - 59, y + 40);
            folder.lineTo(x - 59, y - 22);
            folder.quadTo(x - 59, y - 30, x - 57, y - 30);
            c.drawPath(folder, paint);
            stroke(onPrimary, 6);
            Path check = new Path();
            check.moveTo(x - 20, y + 8);
            check.lineTo(x - 4, y + 24);
            check.lineTo(x + 27, y - 9);
            c.drawPath(check, paint);
        }
    }
}
