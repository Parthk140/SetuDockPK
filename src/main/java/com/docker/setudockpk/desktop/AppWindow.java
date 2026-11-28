package com.docker.setudockpk.desktop;

import lombok.extern.slf4j.Slf4j;

import java.awt.Desktop;
import java.io.File;
import java.net.URI;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

/**
 * Opens the UI as a standalone app window (no tabs or address bar) using the Chromium
 * "--app" mode of Edge, which ships with every Windows 10/11 install, or Chrome. Falls back
 * to the default browser if neither is found.
 */
@Slf4j
public final class AppWindow {

    private AppWindow() {}

    public static void open(String url) {
        for (Path browser : chromiumCandidates()) {
            if (browser.toFile().isFile()) {
                try {
                    List<String> cmd = new ArrayList<>();
                    cmd.add(browser.toString());
                    cmd.add("--app=" + url);
                    cmd.add("--user-data-dir=" + AppPaths.uiProfileDir());
                    cmd.add("--window-size=1400,900");
                    cmd.add("--no-first-run");
                    cmd.add("--no-default-browser-check");
                    new ProcessBuilder(cmd)
                        .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                        .redirectError(ProcessBuilder.Redirect.DISCARD)
                        .start();
                    log.info("Opened SetuDock window with {}", browser.getFileName());
                    return;
                } catch (Exception e) {
                    log.warn("Could not open app window with {}: {}", browser, e.getMessage());
                }
            }
        }
        openInDefaultBrowser(url);
    }

    private static List<Path> chromiumCandidates() {
        List<Path> candidates = new ArrayList<>();
        for (String env : new String[]{"ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA"}) {
            String base = System.getenv(env);
            if (base == null || base.isBlank()) {
                continue;
            }
            candidates.add(Paths.get(base, "Microsoft", "Edge", "Application", "msedge.exe"));
            candidates.add(Paths.get(base, "Google", "Chrome", "Application", "chrome.exe"));
        }
        return candidates;
    }

    private static void openInDefaultBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
                return;
            }
            if (File.separatorChar == '\\') {
                new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
                return;
            }
            new ProcessBuilder("xdg-open", url).start();
        } catch (Exception e) {
            log.error("Could not open SetuDock UI automatically. Open {} in a browser.", url, e);
        }
    }
}
