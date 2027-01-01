package com.docker.setudockpk.desktop;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import java.awt.AWTException;
import java.awt.Desktop;
import java.awt.EventQueue;
import java.awt.GraphicsEnvironment;
import java.awt.Image;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Desktop-app behaviour on top of the embedded server: a system-tray icon (open, logs, quit),
 * the UI in its own window, and a clean shutdown that stops the Docker engine. Closing the
 * window keeps SetuDock running in the tray, like Docker Desktop.
 */
@Slf4j
@Component
public class DesktopShell {

    private final ConfigurableApplicationContext context;
    private final AtomicBoolean quitting = new AtomicBoolean(false);
    private volatile TrayIcon trayIcon;
    private volatile String url;

    public DesktopShell(ConfigurableApplicationContext context) {
        this.context = context;
    }

    /** Called once the server is listening. */
    public void start(String url, int port, boolean openWindow) {
        this.url = url;
        SingleInstance.publishPort(port);
        installTrayIcon();
        NativeWindow.setOnFirstHide(() ->
            notify("SetuDock is still running. Use the tray icon to open it again or quit."));
        if (NativeWindow.isAvailable()) {
            NativeWindow.navigate(url); // window is already showing the "Starting..." screen
        } else if (openWindow) {
            AppWindow.open(url);
        }
        SingleInstance.watchShowRequests(this::showWindow);
    }

    /** Brings the SetuDock window to the front (tray click, second launch). */
    public void showWindow() {
        if (NativeWindow.isAvailable()) {
            NativeWindow.show();
        } else if (url != null) {
            AppWindow.open(url);
        }
    }

    public void setStatus(String status) {
        TrayIcon icon = trayIcon;
        if (icon != null) {
            EventQueue.invokeLater(() -> icon.setToolTip("SetuDock - " + status));
        }
    }

    public void notify(String message) {
        TrayIcon icon = trayIcon;
        if (icon != null) {
            EventQueue.invokeLater(() -> icon.displayMessage("SetuDock", message, TrayIcon.MessageType.INFO));
        }
    }

    private void installTrayIcon() {
        if (GraphicsEnvironment.isHeadless() || !SystemTray.isSupported()) {
            log.info("System tray not available; running without a tray icon");
            return;
        }
        EventQueue.invokeLater(() -> {
            try {
                PopupMenu menu = new PopupMenu();

                MenuItem open = new MenuItem("Open SetuDock");
                open.addActionListener(e -> showWindow());
                menu.add(open);

                MenuItem logs = new MenuItem("Open logs folder");
                logs.addActionListener(e -> openLogsFolder());
                menu.add(logs);

                menu.addSeparator();

                MenuItem quit = new MenuItem("Quit SetuDock");
                quit.addActionListener(e -> quit());
                menu.add(quit);

                TrayIcon icon = new TrayIcon(loadIcon(), "SetuDock - starting...", menu);
                icon.setImageAutoSize(true);
                icon.addActionListener(e -> showWindow()); // double-click
                SystemTray.getSystemTray().add(icon);
                trayIcon = icon;
            } catch (AWTException | RuntimeException e) {
                log.warn("Could not add tray icon: {}", e.getMessage());
            }
        });
    }

    private void openLogsFolder() {
        try {
            Desktop.getDesktop().open(AppPaths.logsDir().toFile());
        } catch (Exception e) {
            log.warn("Could not open logs folder: {}", e.getMessage());
        }
    }

    /** Stops containers and the Docker engine (via @PreDestroy hooks), then exits. */
    public void quit() {
        if (!quitting.compareAndSet(false, true)) {
            return;
        }
        setStatus("stopping...");
        notify("Stopping containers and the Docker engine...");
        Thread t = new Thread(() -> {
            int code = 0;
            try {
                NativeWindow.dispose();
                code = SpringApplication.exit(context);
            } catch (Exception e) {
                log.error("Error during shutdown", e);
                code = 1;
            } finally {
                SingleInstance.clearPort();
                TrayIcon icon = trayIcon;
                if (icon != null) {
                    SystemTray.getSystemTray().remove(icon);
                }
                System.exit(code);
            }
        }, "setudock-quit");
        t.start();
    }

    private static Image loadIcon() {
        try (InputStream in = DesktopShell.class.getResourceAsStream("/desktop/tray-icon.png")) {
            if (in != null) {
                return ImageIO.read(in);
            }
        } catch (Exception ignored) {
        }
        return new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    }
}
