package com.shoujie.app;

import android.content.Context;
import android.os.RemoteException;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Runs in a Shizuku user-service process with shell identity. Only the app's own
 * accessibility service may be added; the current enabled services are preserved.
 */
public class ShizukuRepairService extends IAccessibilityRepair.Stub {
    private static final String SETTINGS = "/system/bin/settings";
    private static final String ENABLED_SERVICES = "enabled_accessibility_services";
    private static final String ACCESSIBILITY_ENABLED = "accessibility_enabled";

    public ShizukuRepairService() {
    }

    public ShizukuRepairService(Context context) {
    }

    @Override
    public String repairAccessibility(String component) throws RemoteException {
        if (component == null || !component.startsWith("com.shoujie.app/")) {
            return "ERR: invalid component";
        }
        try {
            ShellResult current = run(SETTINGS, "get", "secure", ENABLED_SERVICES);
            if (current.code != 0) return "ERR: get services " + current.code;
            String list = current.output.trim();
            if ("null".equals(list)) list = "";
            boolean present = false;
            for (String part : list.split(":")) {
                if (component.equals(part)) {
                    present = true;
                    break;
                }
            }
            if (!present) {
                String next = list.isEmpty() ? component : list + ":" + component;
                ShellResult put = run(SETTINGS, "put", "secure", ENABLED_SERVICES, next);
                if (put.code != 0) return "ERR: put services " + put.code;
            }
            ShellResult enabled = run(SETTINGS, "put", "secure", ACCESSIBILITY_ENABLED, "1");
            if (enabled.code != 0) return "ERR: enable " + enabled.code;
            return "OK";
        } catch (Throwable t) {
            return "ERR: " + t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    @Override
    public void destroy() {
        System.exit(0);
    }

    private static ShellResult run(String... command) throws Exception {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (output.length() > 0) output.append('\n');
                output.append(line);
            }
        }
        int code = process.waitFor();
        return new ShellResult(code, output.toString());
    }

    private static final class ShellResult {
        final int code;
        final String output;

        ShellResult(int code, String output) {
            this.code = code;
            this.output = output;
        }
    }
}
