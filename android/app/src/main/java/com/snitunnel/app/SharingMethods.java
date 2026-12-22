package com.snitunnel.app;

import android.content.Context;
import android.content.pm.PackageManager;

/** Real availability checks for sharing methods; nothing is shown as enabled unless usable. */
final class SharingMethods {
    private static Boolean root;
    private SharingMethods() { }

    static synchronized boolean rootAvailable() {
        if (root != null) return root;
        root = false;
        try {
            Process process = Runtime.getRuntime().exec(new String[]{"su", "-c", "id"});
            StringBuilder out = new StringBuilder();
            java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) out.append(line);
            if (process.waitFor() == 0 && out.toString().contains("uid=0")) root = true;
        } catch (Exception ignored) { }
        return root;
    }

    static boolean shizukuInstalled(Context context) {
        try {
            context.getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }
}
