package com.generalsx.zerohour;

import android.app.Activity;
import android.content.Intent;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Lightweight branded hand-off screen before the launcher UI is created. */
public final class LauncherSplashActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean handedOff;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(LocaleHelper.wrap(base));
    }

    private final Runnable openLauncher = () -> {
        if (isFinishing() || isDestroyed() || handedOff) return;
        handedOff = true;
        boolean welcomeCompleted = getSharedPreferences("generalszh_setup", MODE_PRIVATE)
            .getBoolean("welcome_completed", false);
        startActivity(new Intent(this, welcomeCompleted ? SetupActivity.class : WelcomeActivity.class));
        finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    };

    @Override
    protected void onCreate(Bundle state) {
        ThemeHelper.apply(this);
        super.onCreate(state);
        ThemeHelper.applyBars(this);

        int background = UiKit.color(this, R.color.gzh_background);
        int accent = UiKit.color(this, R.color.gzh_primary);
        int text = UiKit.color(this, R.color.gzh_on_surface);
        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(background);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(background);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        int side = UiKit.dp(this, 32);
        content.setPadding(side, side, side, side);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        content.addView(logo, new LinearLayout.LayoutParams(
            UiKit.dp(this, 116), UiKit.dp(this, 116)));

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(text);
        title.setTextSize(20);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = UiKit.dp(this, 22);
        content.addView(title, titleLp);

        ProgressBar loading = new ProgressBar(this, null, android.R.attr.progressBarStyleLarge);
        loading.setIndeterminate(true);
        loading.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(accent));
        LinearLayout.LayoutParams loadingLp = new LinearLayout.LayoutParams(
            UiKit.dp(this, 42), UiKit.dp(this, 42));
        loadingLp.topMargin = UiKit.dp(this, 30);
        content.addView(loading, loadingLp);

        FrameLayout.LayoutParams contentLp = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        root.addView(content, contentLp);
        setContentView(root);
        InsetUtil.applySafeInsets(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // A task restored from Recents may return after the game Activity was in
        // landscape. Explicitly restore the launcher's device-default orientation
        // before showing the splash or handing off to another launcher screen.
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        handler.postDelayed(openLauncher, 420);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(openLauncher);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(openLauncher);
        super.onDestroy();
    }
}
