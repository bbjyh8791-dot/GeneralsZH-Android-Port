package com.generalsx.zerohour;

import android.content.Context;
import android.os.Environment;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Creates and restores portable ZIP backups of player data and allowlisted launcher settings. */
final class BackupRestoreManager {
    private static final String MAGIC = "GENERALSZH_BACKUP_V2";
    private static final String LEGACY_MAGIC = "GENERALSZH_BACKUP_V1";
    private static final String SETTINGS_ENTRY = "launcher/settings.json";
    private static final String[] BACKED_UP_SETTINGS = {
        "language_tag", "game_text_token", "launcher_theme_mode", "launcher_theme_color",
        "game", "game_path", "game_path_generals", "base_generals_path", "sim_hz",
        "skip_intro", "mods_order", "mods_order_generals", "mods_profiles", "mods_profiles_generals"
    };
    private static final int MAX_ENTRIES = 100000;
    private static final long MAX_UNCOMPRESSED = 2L * 1024 * 1024 * 1024;
    private BackupRestoreManager() { }

    static void create(Context context, OutputStream destination) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(new BufferedOutputStream(destination))) {
            putBytes(zip, "backup-info.txt", MAGIC + "\n");
            addGameData(zip, "generals", new File(Environment.getExternalStorageDirectory(),
                "Generals/Command and Conquer Generals Data"));
            addGameData(zip, "zero_hour", DataPackInstaller.userDataDir());
            File controls = new File(context.getFilesDir(), SetupActivity.CONTROL_SCHEME_FILE);
            if (controls.isFile()) addFile(zip, "launcher/control_scheme", controls);
            addBytes(zip, SETTINGS_ENTRY, exportSettings(context));
            zip.finish();
        }
    }

    private static void addGameData(ZipOutputStream zip, String prefix, File root) throws IOException {
        if (!root.isDirectory()) return;
        String[] names = {"Maps", "Replays", "Saves", "Save", "Options.ini"};
        for (String name : names) {
            File item = new File(root, name);
            if (item.isDirectory()) addTree(zip, prefix + "/" + name + "/", item);
            else if (item.isFile()) addFile(zip, prefix + "/" + name, item);
        }
    }

    private static void addTree(ZipOutputStream zip, String prefix, File dir) throws IOException {
        File[] children = dir.listFiles();
        if (children == null) return;
        for (File child : children) {
            String name = prefix + child.getName();
            if (child.isDirectory()) addTree(zip, name + "/", child);
            else if (child.isFile()) addFile(zip, name, child);
        }
    }

    private static void addFile(ZipOutputStream zip, String name, File file) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) != -1) zip.write(buffer, 0, n);
        }
        zip.closeEntry();
    }

    private static void addBytes(ZipOutputStream zip, String name, byte[] value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value);
        zip.closeEntry();
    }

    private static byte[] exportSettings(Context context) throws IOException {
        android.content.SharedPreferences prefs = context.getSharedPreferences(
            SetupActivity.PREFS_NAME, Context.MODE_PRIVATE);
        org.json.JSONObject settings = new org.json.JSONObject();
        try {
            java.util.Map<String, ?> all = prefs.getAll();
            for (String key : BACKED_UP_SETTINGS) {
                Object value = all.get(key);
                if (value instanceof String || value instanceof Boolean
                        || value instanceof Integer || value instanceof Long || value instanceof Float) {
                    settings.put(key, value);
                }
            }
            return settings.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        } catch (org.json.JSONException e) {
            throw new IOException("Cannot encode launcher settings", e);
        }
    }

    private static void restoreSettings(Context context, File staged) throws IOException {
        if (!staged.isFile()) return;
        if (staged.length() > 1024 * 1024) throw new IOException("Launcher settings backup is too large");
        try (InputStream in = new FileInputStream(staged);
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096]; int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
            org.json.JSONObject settings = new org.json.JSONObject(
                new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));
            android.content.SharedPreferences.Editor edit = context.getSharedPreferences(
                SetupActivity.PREFS_NAME, Context.MODE_PRIVATE).edit();
            for (String key : BACKED_UP_SETTINGS) {
                if (!settings.has(key)) continue;
                Object value = settings.get(key);
                if (value instanceof String) edit.putString(key, (String) value);
                else if (value instanceof Boolean) edit.putBoolean(key, (Boolean) value);
                else if (value instanceof Integer) edit.putInt(key, (Integer) value);
                else if (value instanceof Long) edit.putLong(key, (Long) value);
                else if (value instanceof Double) edit.putFloat(key, ((Double) value).floatValue());
            }
            edit.apply();
        } catch (org.json.JSONException e) {
            throw new IOException("Launcher settings in this backup are invalid", e);
        }
    }

    private static void putBytes(ZipOutputStream zip, String name, String value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    static void restore(Context context, InputStream source) throws IOException {
        File staging = new File(context.getCacheDir(), "backup-restore-" + System.currentTimeMillis());
        if (!staging.mkdirs()) throw new IOException("Cannot create restore staging folder");
        try {
            int entries = 0;
            long total = 0;
            boolean hasManifest = false;
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(source))) {
                ZipEntry entry;
                byte[] buffer = new byte[64 * 1024];
                while ((entry = zip.getNextEntry()) != null) {
                    if (++entries > MAX_ENTRIES) throw new IOException("Backup contains too many files");
                    String name = entry.getName().replace('\\', '/');
                    if (!isAllowed(name)) throw new IOException("Unsupported backup entry: " + name);
                    if (name.equals("backup-info.txt")) {
                        byte[] bytes = readLimited(zip, 256);
                        String magic = new String(bytes, java.nio.charset.StandardCharsets.UTF_8).trim();
                        hasManifest = MAGIC.equals(magic) || LEGACY_MAGIC.equals(magic);
                        if (!hasManifest) throw new IOException("This ZIP is not a compatible GeneralsZH backup");
                        continue;
                    }
                    File out = new File(staging, name);
                    String base = staging.getCanonicalPath() + File.separator;
                    if (!out.getCanonicalPath().startsWith(base)) throw new IOException("Invalid ZIP path");
                    if (entry.isDirectory()) { out.mkdirs(); continue; }
                    File parent = out.getParentFile();
                    if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot prepare restore folder");
                    try (OutputStream file = new BufferedOutputStream(new FileOutputStream(out))) {
                        int n;
                        while ((n = zip.read(buffer)) != -1) {
                            total += n;
                            if (total > MAX_UNCOMPRESSED) throw new IOException("Backup is too large");
                            file.write(buffer, 0, n);
                        }
                    }
                }
            }
            if (!hasManifest) throw new IOException("Backup file is missing its signature");
            applyGameData(staging, "generals", new File(Environment.getExternalStorageDirectory(),
                "Generals/Command and Conquer Generals Data"));
            applyGameData(staging, "zero_hour", DataPackInstaller.userDataDir());
            File control = new File(staging, "launcher/control_scheme");
            if (control.isFile()) copy(control, new File(context.getFilesDir(), SetupActivity.CONTROL_SCHEME_FILE));
            restoreSettings(context, new File(staging, SETTINGS_ENTRY));
        } finally {
            deleteTree(staging);
        }
    }

    private static byte[] readLimited(InputStream in, int max) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] b = new byte[128]; int n;
        while ((n = in.read(b)) != -1) {
            if (out.size() + n > max) throw new IOException("Invalid backup header");
            out.write(b, 0, n);
        }
        return out.toByteArray();
    }

    private static boolean isAllowed(String name) {
        if (name == null || name.isEmpty() || name.startsWith("/") || name.indexOf('\\') >= 0) return false;
        for (String part : name.split("/")) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) return false;
        }
        if (name.equals("backup-info.txt") || name.equals("launcher/control_scheme")
                || name.equals(SETTINGS_ENTRY)) return true;
        String[] roots = {"generals/", "zero_hour/"};
        for (String root : roots) {
            if (!name.startsWith(root)) continue;
            String rest = name.substring(root.length());
            if (rest.isEmpty()) return false;
            String first = rest.split("/", 2)[0];
            return first.equals("Maps") || first.equals("Replays") || first.equals("Saves")
                || first.equals("Save") || first.equals("Options.ini");
        }
        return false;
    }

    private static void applyGameData(File staging, String prefix, File destination) throws IOException {
        File source = new File(staging, prefix);
        if (!source.isDirectory()) return;
        copyTree(source, destination);
    }

    private static void copyTree(File source, File destination) throws IOException {
        if (source.isDirectory()) {
            if (!destination.isDirectory() && !destination.mkdirs()) throw new IOException("Cannot create " + destination);
            File[] children = source.listFiles();
            if (children != null) for (File child : children) copyTree(child, new File(destination, child.getName()));
        } else {
            File parent = destination.getParentFile();
            if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("Cannot create " + parent);
            copy(source, destination);
        }
    }

    private static void copy(File source, File destination) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(source));
             OutputStream out = new BufferedOutputStream(new FileOutputStream(destination))) {
            byte[] b = new byte[64 * 1024]; int n;
            while ((n = in.read(b)) != -1) out.write(b, 0, n);
        }
    }

    private static void deleteTree(File file) {
        if (file == null || !file.exists()) return;
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) for (File child : children) deleteTree(child);
        }
        file.delete();
    }
}
