package com.docker.setudockpk.desktop;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

/**
 * Makes sure only one SetuDock runs per user. Launching the exe again just brings up the
 * running instance's window instead of starting a second server and a second Docker engine.
 * The OS releases the lock automatically if the process dies, so no stale-lock cleanup is needed.
 */
public final class SingleInstance {

    private static FileChannel channel;
    private static FileLock lock;

    private SingleInstance() {}

    /** @return true if this process is now the only instance. */
    public static synchronized boolean tryAcquire() {
        try {
            channel = FileChannel.open(AppPaths.lockFile(),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            lock = channel.tryLock();
            if (lock == null) {
                channel.close();
                return false;
            }
            return true;
        } catch (IOException e) {
            // If locking itself is broken, don't block the user from starting the app
            return true;
        } catch (java.nio.channels.OverlappingFileLockException e) {
            return false;
        }
    }

    /** Records the UI port so a second launch can find this instance. */
    public static void publishPort(int port) {
        try {
            Files.writeString(AppPaths.portFile(), Integer.toString(port), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // A second launch will just report that SetuDock is already running
        }
    }

    /** Port of the running instance, if it has finished starting. */
    public static Optional<Integer> runningInstancePort() {
        try {
            String text = Files.readString(AppPaths.portFile(), StandardCharsets.UTF_8).trim();
            return Optional.of(Integer.parseInt(text));
        } catch (IOException | NumberFormatException e) {
            return Optional.empty();
        }
    }

    /** Asks the running instance to bring its window to the front. */
    public static void requestShow() {
        try {
            Files.writeString(AppPaths.home().resolve(SHOW_REQUEST), Long.toString(System.nanoTime()),
                StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }

    /** Runs {@code onShow} whenever another launch calls {@link #requestShow()}. */
    public static void watchShowRequests(Runnable onShow) {
        Thread t = new Thread(() -> {
            try (java.nio.file.WatchService ws = java.nio.file.FileSystems.getDefault().newWatchService()) {
                AppPaths.home().register(ws,
                    java.nio.file.StandardWatchEventKinds.ENTRY_CREATE,
                    java.nio.file.StandardWatchEventKinds.ENTRY_MODIFY);
                while (true) {
                    java.nio.file.WatchKey key = ws.take();
                    boolean show = key.pollEvents().stream()
                        .anyMatch(ev -> SHOW_REQUEST.equals(String.valueOf(ev.context())));
                    key.reset();
                    if (show) {
                        onShow.run();
                    }
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception ignored) {
                // Second launches just won't raise the window
            }
        }, "setudock-show-watch");
        t.setDaemon(true);
        t.start();
    }

    private static final String SHOW_REQUEST = "show.request";

    public static void clearPort() {
        try {
            Files.deleteIfExists(AppPaths.portFile());
        } catch (IOException ignored) {
        }
    }
}
