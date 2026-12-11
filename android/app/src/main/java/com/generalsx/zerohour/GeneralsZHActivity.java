/*
**	Command & Conquer Generals Zero Hour(tm)
**	Copyright 2025 Electronic Arts Inc.
**
**	This program is free software: you can redistribute it and/or modify
**	it under the terms of the GNU General Public License as published by
**	the Free Software Foundation, either version 3 of the License, or
**	(at your option) any later version.
**
**	This program is distributed in the hope that it will be useful,
**	but WITHOUT ANY WARRANTY; without even the implied warranty of
**	MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
**	GNU General Public License for more details.
**
**	You should have received a copy of the GNU General Public License
**	along with this program.  If not, see <http://www.gnu.org/licenses/>.
*/

// GeneralsX @build Android port 06/07/2026, reworked 07/07/2026
// Thin shell over SDL3's SDLActivity. Responsibilities:
//  1. Name the native libraries to load (libmain.so = the game).
//  2. On launch, extract the small bundled runtime files (fonts/, dxvk.conf,
//     DefaultOptions.ini) from APK assets into the external files dir, which
//     SDL3Main.cpp makes the game's working directory. Game .big archives are
//     NOT bundled — the user picks their own via the GeneralsZH Setup app.
//  3. If no valid game folder is configured yet (checked via SetupActivity's
//     saved preference, mirroring the marker file SDL3Main.cpp reads),
//     redirect to Setup INSTEAD OF calling super.onCreate() — this means
//     libmain.so is never dlopen'd on a misconfigured install, so a missing
//     game data folder can never look like (or mask) a native crash.

package com.generalsx.zerohour;

import android.content.Intent;
import android.content.res.AssetManager;
import android.graphics.Rect;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.view.Display;
import android.view.KeyEvent;
import android.view.DisplayCutout;
import android.view.RoundedCorner;
import android.view.WindowInsets;
import android.view.WindowMetrics;
import android.os.Bundle;
import android.util.Log;

import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import org.generals.hotkeys.HotkeyOverlay;
import org.libsdl.app.SDLActivity;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public class GeneralsZHActivity extends SDLActivity {

    private static final String TAG = "GeneralsZH";

    // GeneralsX @feature Android port 23/09/2026 Launch options from the Replay check
    // screen (ReplayCheckActivity): play one replay, optionally fast-forwarded to a frame
    // or through to the end, and quit with a result file. A normal launch carries none
    // of these extras and gets the usual empty argument list.
    static final String EXTRA_REPLAY = "gx_replay";
    static final String EXTRA_FAST_TO = "gx_fast_to";
    static final String EXTRA_AUTO_QUIT = "gx_auto_quit";
    static final String EXTRA_CRC_EVERY_FRAME = "gx_crc_every_frame";

    // GeneralsX @bugfix Android LAN: many Wi-Fi drivers drop broadcast frames unless an
    // app holds a MulticastLock, which hides LAN games. Called from native code
    // (udp.cpp) with true when a LAN broadcast socket opens and false when it closes,
    // so the lock is only held while the LAN lobby or a LAN match is active.
    private WifiManager.MulticastLock lanMulticastLock;

    @SuppressWarnings("unused") // called via JNI
    public synchronized void setLanMulticastLock(boolean held) {
        try {
            if (lanMulticastLock == null) {
                WifiManager wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                if (wifi == null) return;
                lanMulticastLock = wifi.createMulticastLock("GeneralsZH-LAN");
                lanMulticastLock.setReferenceCounted(true);
            }
            if (held) {
                lanMulticastLock.acquire();
            } else if (lanMulticastLock.isHeld()) {
                lanMulticastLock.release();
            }
            Log.i(TAG, "LAN multicast lock " + (lanMulticastLock.isHeld() ? "held" : "released"));
        } catch (RuntimeException e) {
            Log.w(TAG, "LAN multicast lock unavailable", e);
        }
    }

    // GeneralsX @feature Android port 02/10/2026 The game's text fields are edited in an
    // EditText bar (cursor, selection, copy, paste) -- see TextEditorBar and the engine's
    // AndroidTextEditor.cpp. The engine calls show/hide from its own thread; the bar reports
    // back through the two native methods, which only queue for the engine's next frame.
    private TextEditorBar textEditorBar;

    private static native void nativeTextEditorChanged(String text, int serial);
    private static native void nativeTextEditorDone(String text, boolean submit, int serial);

    @SuppressWarnings("unused") // called via JNI
    public void showTextEditor(final String text, final int maxLength, final int flags, final int serial) {
        runOnUiThread(() -> {
            if (mLayout == null) {
                return;
            }
            if (textEditorBar == null) {
                textEditorBar = new TextEditorBar(this, mLayout, new TextEditorBar.Listener() {
                    @Override public void onChanged(String changed, int changedSerial) {
                        nativeTextEditorChanged(changed, changedSerial);
                    }
                    @Override public void onDone(String finished, boolean submit, int doneSerial) {
                        nativeTextEditorDone(finished, submit, doneSerial);
                    }
                }, () -> {
                    if (mSurface != null) {
                        mSurface.requestFocus();
                    }
                });
            }
            textEditorBar.show(text, maxLength, flags, serial);
        });
    }

    @SuppressWarnings("unused") // called via JNI
    public void hideTextEditor() {
        runOnUiThread(() -> {
            if (textEditorBar != null) {
                textEditorBar.hide();
            }
        });
    }

    // Back closes the bar (keeping the text) instead of reaching the game. While the keyboard
    // is up, the keyboard takes the first Back itself.
    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && textEditorBar != null && textEditorBar.isShown()) {
            if (event.getAction() == KeyEvent.ACTION_UP) {
                textEditorBar.finish(false);
            }
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    // singleInstance: a relaunch from the Replay check screen can arrive here instead of
    // creating a new activity; keep the newest launch's extras for getArguments().
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    protected String[] getArguments() {
        java.util.ArrayList<String> args = new java.util.ArrayList<>();
        String safeInsets = computeSafeInsetsArgument();
        if (safeInsets != null) {
            args.add("-gxSafeInsets");
            args.add(safeInsets);
        }
        // GeneralsX @feature Android port 05/10/2026 The launcher's "skip intro" switch.
        if (SetupActivity.isSkipIntroEnabled(this)) {
            args.add("-nologo");
        }
        // GeneralsX @feature Android port 18/10/2026 The mods switched on in the launcher's Mods
        // screen, in their order, for the game being started (ModManager, GXManagedMods.h). Written
        // here so both engines, a replay and every way of starting the game read the same list.
        ModManager.writeActiveList(this);
        SetupActivity.writeSubtitlesMarker(this);
        writeZeroHourArtPath();
        Intent intent = getIntent();
        String replay = intent != null ? intent.getStringExtra(EXTRA_REPLAY) : null;
        if (replay == null || replay.isEmpty()) {
            return args.toArray(new String[0]);
        }
        args.add("-replay");
        args.add(replay);
        // GeneralsX @performance Android port 25/10/2026 The network trace marker is the check's
        // own: the engine keeps it to this replay and off any game played after it in the same run.
        if (ReplayCheckActivity.traceTurnedOnByCheck(this)) {
            args.add("-gxCheckTrace");
        }
        int fastTo = intent.getIntExtra(EXTRA_FAST_TO, 0);
        if (fastTo != 0) {
            args.add("-gxFastTo");
            args.add(Integer.toString(fastTo));
        }
        if (intent.getBooleanExtra(EXTRA_AUTO_QUIT, false)) {
            args.add("-gxAutoQuit");
        }
        if (intent.getBooleanExtra(EXTRA_CRC_EVERY_FRAME, false)) {
            args.add("-gxCrcEveryFrame");
        }
        Log.i(TAG, "Replay check launch: " + args);
        return args.toArray(new String[0]);
    }

    // GeneralsX @feature Android port 24/09/2026 Issue #20: the engine's corner HUD (FPS,
    // clock, match timer, credit line) was clipped by display cutouts and rounded corners.
    // Measure the safe insets of this window -- the cutout's safe insets, and on Android 12+
    // the part of each rounded corner a line of text at the edge would run into -- and pass
    // them as fractions of the window, "left,top,right,bottom", for Common/GXSafeArea.h.
    // Returns null when nothing is known (Android 9).
    private String computeSafeInsetsArgument() {
        try {
            int width;
            int height;
            int left = 0, top = 0, right = 0, bottom = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowMetrics metrics = getWindowManager().getCurrentWindowMetrics();
                Rect bounds = metrics.getBounds();
                width = bounds.width();
                height = bounds.height();
                android.graphics.Insets cut = metrics.getWindowInsets()
                    .getInsetsIgnoringVisibility(WindowInsets.Type.displayCutout());
                left = cut.left; top = cut.top; right = cut.right; bottom = cut.bottom;
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
                getWindowManager().getDefaultDisplay().getRealMetrics(dm);
                width = dm.widthPixels;
                height = dm.heightPixels;
                DisplayCutout cutout = getWindowManager().getDefaultDisplay().getCutout();
                if (cutout != null) {
                    left = cutout.getSafeInsetLeft(); top = cutout.getSafeInsetTop();
                    right = cutout.getSafeInsetRight(); bottom = cutout.getSafeInsetBottom();
                }
            } else {
                return null;
            }
            boolean cornersKnown = false;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // A text line hugging an edge meets the corner arc about 0.3 of the radius in
                // (1 - cos 45 degrees); apply that to both sides of every corner.
                Display display = getDisplay();
                int[][] corners = {
                    { RoundedCorner.POSITION_TOP_LEFT, 1, 1, 0, 0 },
                    { RoundedCorner.POSITION_TOP_RIGHT, 0, 1, 1, 0 },
                    { RoundedCorner.POSITION_BOTTOM_RIGHT, 0, 0, 1, 1 },
                    { RoundedCorner.POSITION_BOTTOM_LEFT, 1, 0, 0, 1 },
                };
                for (int[] c : corners) {
                    RoundedCorner corner = display != null ? display.getRoundedCorner(c[0]) : null;
                    if (corner == null) continue;
                    cornersKnown = true;
                    int inset = (int) Math.ceil(corner.getRadius() * 0.3);
                    if (c[1] == 1) left = Math.max(left, inset);
                    if (c[2] == 1) top = Math.max(top, inset);
                    if (c[3] == 1) right = Math.max(right, inset);
                    if (c[4] == 1) bottom = Math.max(bottom, inset);
                }
            }
            // GeneralsX @bugfix Android port 28/09/2026 Before Android 12 the system cannot tell
            // the corner radius, and some Android 12+ firmwares report none: on such a phone the
            // FPS/clock line sat at the very top edge and was cut off (the old test phone, a
            // teardrop notch that gave a left inset only). Assume a typical phone corner, a radius
            // of 8% of the short side, and keep the same 0.3 of it clear on every side.
            if (!cornersKnown && width > 0 && height > 0) {
                int inset = (int) Math.ceil(Math.min(width, height) * 0.08 * 0.3);
                left = Math.max(left, inset);
                top = Math.max(top, inset);
                right = Math.max(right, inset);
                bottom = Math.max(bottom, inset);
            }
            if (width <= 0 || height <= 0 || (left | top | right | bottom) == 0) {
                return null;
            }
            String arg = String.format(java.util.Locale.ROOT, "%.4f,%.4f,%.4f,%.4f",
                (double) left / width, (double) top / height, (double) right / width, (double) bottom / height);
            Log.i(TAG, "HUD safe insets px l=" + left + " t=" + top + " r=" + right + " b=" + bottom
                + " of " + width + "x" + height + " -> " + arg);
            return arg;
        } catch (RuntimeException e) {
            Log.w(TAG, "could not measure the safe insets; the HUD keeps its default corners", e);
            return null;
        }
    }

    @Override
    protected String[] getLibraries() {
        // GeneralsX @feature Android port 15/09/2026 The APK carries two builds of the
        // engine and this is where one of them is chosen.
        //
        // The simulation tick rate cannot be a runtime option: WWSyncPerSecond is an
        // enum constant, so it is baked into every static_assert, array bound and
        // derived timing constant at compile time, and GameLogic declares
        // m_frameLegacy/m_frameLegacyLast behind the same macro - a build that
        // disagreed about it would disagree about the class layout. So the choice is
        // made by loading a different .so, not by reading a flag at startup.
        //
        // libmain.so is the 30 Hz engine, libmain60.so the 60 Hz one that can hold
        // lockstep with the Windows client. If the 60 Hz library is somehow missing
        // from the APK, fall back rather than fail to start.
        // GeneralsX @feature Android port 04/10/2026 And of which game: libmain*.so is Zero Hour,
        // libgenerals*.so the base game (SetupActivity.engineLibraries()).
        final String[] engines = SetupActivity.engineLibraries(this);
        String engine = engines[0];
        if (SetupActivity.getSimHz(this) == SetupActivity.SIM_HZ_CROSSPLAY
                && new java.io.File(getApplicationInfo().nativeLibraryDir, "lib" + engines[1] + ".so").isFile()) {
            engine = engines[1];
        }
        Log.i(TAG, "Loading engine library: lib" + engine + ".so");
        return new String[] {
            "SDL3",
            // The game itself (z_generals target, android-vulkan preset). Its
            // DT_NEEDED entries (SDL3_image, openal, c++_shared, gamespy) resolve
            // from the same APK; the DXVK d3d8/d3d9 libraries are dlopen()ed by the
            // engine at D3D init.
            engine
        };
    }

    // GeneralsX @feature Android port 27/09/2026 An engine delivered by UpdateManager (signed
    // manifest, SHA-256 checked, built against this APK's own libraries) runs instead of the
    // APK's. Only the engine library is replaced; SDL3 and everything the engine links against
    // or dlopen()s by name still come from the APK, which is why the manifest has to name the
    // exact libraries it was built with. Null means the APK's own engine.
    private String mEngineOverridePath;

    @Override
    public void loadLibraries() {
        for (String lib : getLibraries()) {
            // Signed engine updates are Zero Hour's (UpdateManager.ENGINE_LIBS).
            if ("main".equals(lib) || "main60".equals(lib)) {
                int seq = UpdateManager.activeEngineSeq(this);
                if (seq > 0 && UpdateManager.noteEngineBoot(this, seq)) {
                    String path = UpdateManager.activeEngineLibrary(this, "lib" + lib + ".so");
                    if (path != null) {
                        try {
                            System.load(path);
                            mEngineOverridePath = path;
                            Log.i(TAG, "Loaded updated engine " + seq + ": " + path);
                            continue;
                        } catch (UnsatisfiedLinkError e) {
                            Log.e(TAG, "updated engine " + seq + " failed to load; using the APK's", e);
                        }
                    }
                }
            }
            System.loadLibrary(lib);
        }
    }

    @Override
    protected String getMainSharedObject() {
        return mEngineOverridePath != null ? mEngineOverridePath : super.getMainSharedObject();
    }

    // TheSuperHackers @bugfix Android port 08/07/2026 THE reason the game kept
    // rotating despite the manifest's screenOrientation="landscape" AND the
    // setRequestedOrientation() call in onCreate(): SDL3's native window
    // creation calls SDLActivity.setOrientation() over JNI, which lands here
    // (setOrientationBis) and — for a non-resizable landscape window with no
    // SDL_HINT_ORIENTATIONS hint — applies SCREEN_ORIENTATION_SENSOR_LANDSCAPE,
    // silently overriding both earlier locks and re-enabling accelerometer
    // rotation (including the 180° landscape flip the user kept seeing).
    // SDL documents this method as "This can be overridden": pin it to the
    // absolute landscape orientation unconditionally.
    // GeneralsX @tweak Android port 08/11/2026 USER_LANDSCAPE: both landscape sides, but only when the
    // phone's auto-rotate is on (4PDA: "auto-rotate does not work", S23 Ultra). With it off the game stays
    // on one side, which is what the lock above was for; SENSOR_LANDSCAPE ignored that setting.
    @Override
    public void setOrientationBis(int w, int h, boolean resizable, String hint) {
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // TheSuperHackers @bugfix Android port 07/07/2026 Belt-and-suspenders
        // on top of the manifest's screenOrientation="landscape": a real
        // device log still showed Resolve_Present_BackBuffer_Size catching a
        // portrait-sized window during the Setup -> Launch transition, so the
        // manifest lock alone isn't settling fast enough on every device/OEM
        // skin. Setting it again here in code takes effect before this
        // Activity's window is even measured, closing the gap further.
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);

        extractBundledRuntime();

        String gamePath = getSavedGamePath();
        final String game = SetupActivity.getSelectedGame(this);
        boolean haveCustomPath = gamePath != null && SetupActivity.isValidGameFolder(new File(gamePath), game);
        boolean haveLegacyPath = !haveCustomPath && isValidGameFolder(legacyGameDataDir());

        if (!haveCustomPath && !haveLegacyPath) {
            // Never touch libmain.so on a misconfigured install: redirect to
            // Setup instead of letting SDLActivity load the native library
            // into an app state that can only end in a black screen or a
            // confusing crash the user has no way to diagnose.
        
