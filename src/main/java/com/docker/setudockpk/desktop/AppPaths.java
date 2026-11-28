package com.docker.setudockpk.desktop;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Per-user, writable locations for the desktop app. An installed app lives in a read-only
 * folder (e.g. Program Files), so nothing may be written relative to the working directory.
 */
public final class AppPaths {

    private AppPaths() {}

    /** %LOCALAPPDATA%\SetuDock on Windows, ~/.setudock elsewhere. */
    public static Path home() {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path home = (localAppData != null && !localAppData.isBlank())
            ? Paths.get(localAppData, "SetuDock")
            : Paths.get(System.getProperty("user.home"), ".setudock");
        try {
            Files.createDirectories(home);
        } catch (IOException ignored) {
            // Surfaced later by whichever caller actually needs to write here
        }
        return home;
    }

    public static Path logsDir() {
        return home().resolve("logs");
    }

    public static Path logFile() {
        return logsDir().resolve("setudock.log");
    }

    static Path lockFile() {
        return home().resolve("instance.lock");
    }

    static Path portFile() {
        return home().resolve("instance.port");
    }

    /** Separate browser profile so the UI opens as its own app window, not a tab. */
    static Path uiProfileDir() {
        return home().resolve("ui-profile");
    }
}
