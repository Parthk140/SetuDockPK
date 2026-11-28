package com.docker.setudockpk.desktop;

import lombok.extern.slf4j.Slf4j;
import org.eclipse.swt.SWT;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.browser.ProgressListener;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;

import java.io.InputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * The SetuDock application window: a native Win32 window (SWT) that renders the UI with the
 * WebView2 engine built into Windows 10/11. No tabs, address bar or browser menus, its own
 * taskbar entry and icon. It opens immediately with a "starting" screen while the server
 * boots, and closing it only hides it - SetuDock keeps running in the tray.
 *
 * If WebView2 is unavailable, {@link #isAvailable()} is false and callers fall back to
 * {@link AppWindow} (browser app mode).
 */
@Slf4j
public final class NativeWindow {

    private static volatile Display display;
    private static volatile Shell shell;
    private static volatile Browser browser;
    private static volatile boolean available;
    private static volatile boolean disposing;
    private static volatile Runnable onFirstHide;

    private NativeWindow() {}

    /**
     * Creates the window on its own UI thread and waits until it exists.
     * @param visible false to start hidden (e.g. "--background" autostart)
     */
    public static void start(boolean visible) {
        // WebView2 keeps its per-user data in %LOCALAPPDATA%\SWT\EBWebView (writable, so this
        // works from a read-only install folder).
        // Don't wait here: creating WebView2 takes several seconds on a cold start, and the
        // server can boot in parallel. Callers that need the window wait in isAvailable().
        Thread ui = new Thread(() -> runUi(visible, READY), "setudock-window");
        ui.setDaemon(true);
        ui.start();
    }

    private static final CountDownLatch READY = new CountDownLatch(1);

    /** Waits (once, up to 30s) for the window to be created, then reports whether it worked. */
    public static boolean isAvailable() {
        try {
            READY.await(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return available;
    }

    /** Called once, the first time the user closes the window (to explain the tray). */
    public static void setOnFirstHide(Runnable callback) {
        onFirstHide = callback;
    }

    /** Loads the real UI once the server is listening. */
    public static void navigate(String url) {
        asyncExec(() -> browser.setUrl(url));
    }

    public static void show() {
        asyncExec(() -> {
            shell.setVisible(true);
            shell.setMinimized(false);
            shell.forceActive();
        });
    }

    public static void dispose() {
        disposing = true;
        asyncExec(() -> display.dispose());
    }

    private static void asyncExec(Runnable r) {
        Display d = display;
        if (available && d != null && !d.isDisposed()) {
            d.asyncExec(() -> {
                if (!d.isDisposed()) {
                    r.run();
                }
            });
        }
    }

    private static void runUi(boolean visible, CountDownLatch ready) {
        try {
            display = new Display();
            Display.setAppName("SetuDock");
            shell = new Shell(display, SWT.SHELL_TRIM);
            shell.setText("SetuDock");
            shell.setLayout(new FillLayout());
            Image icon = loadIcon(display);
            if (icon != null) {
                shell.setImage(icon);
            }

            browser = new Browser(shell, SWT.EDGE); // throws SWTError if WebView2 is missing
            browser.setText(SPLASH_HTML);
            browser.addProgressListener(ProgressListener.completedAdapter(e ->
                browser.execute(APP_FEEL_SCRIPT)));

            shell.addListener(SWT.Close, e -> {
                if (!disposing) {
                    e.doit = false; // keep running in the tray
                    shell.setVisible(false);
                    Runnable cb = onFirstHide;
                    onFirstHide = null;
                    if (cb != null) {
                        cb.run();
                    }
                }
            });

            Rectangle area = display.getPrimaryMonitor().getClientArea();
            int w = Math.min(1400, area.width - 80);
            int h = Math.min(900, area.height - 80);
            shell.setBounds(area.x + (area.width - w) / 2, area.y + (area.height - h) / 2, w, h);
            if (visible) {
                shell.open();
            }

            available = true;
            ready.countDown();

            while (!display.isDisposed()) {
                if (!display.readAndDispatch()) {
                    display.sleep();
                }
            }
        } catch (Throwable t) {
            log.warn("Native window unavailable ({}); falling back to browser app mode", t.toString());
            available = false;
            try {
                if (display != null && !display.isDisposed()) {
                    display.dispose();
                }
            } catch (Throwable ignored) {
            }
        } finally {
            ready.countDown();
        }
    }

    private static Image loadIcon(Display d) {
        try (InputStream in = NativeWindow.class.getResourceAsStream("/desktop/app-icon.png")) {
            return in != null ? new Image(d, in) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Makes the page behave like an app: no browser right-click menu (except in text fields),
     * no reload/zoom/print/find shortcuts.
     */
    private static final String APP_FEEL_SCRIPT = """
        (function () {
          if (window.__setudockAppFeel) return; window.__setudockAppFeel = true;
          document.addEventListener('contextmenu', function (e) {
            if (!e.target.closest('input, textarea, [contenteditable="true"]')) e.preventDefault();
          });
          document.addEventListener('keydown', function (e) {
            var k = (e.key || '').toLowerCase();
            if (e.key === 'F5' || ((e.ctrlKey || e.metaKey) && ['r','p','f','u','=','+','-','0'].indexOf(k) >= 0)) {
              e.preventDefault();
            }
          }, true);
          document.addEventListener('wheel', function (e) { if (e.ctrlKey) e.preventDefault(); }, { passive: false });
        })();
        """;

    private static final String SPLASH_HTML = """
        <!doctype html><html><head><meta charset="utf-8"><style>
          html,body{height:100%;margin:0}
          body{display:flex;align-items:center;justify-content:center;
               font-family:'Segoe UI',system-ui,sans-serif;background:#f8fafc;color:#0f172a;user-select:none}
          @media (prefers-color-scheme: dark){body{background:#0f172a;color:#e2e8f0}}
          .box{text-align:center}
          .logo{width:72px;height:72px;margin:0 auto 20px;border-radius:16px;
                background:linear-gradient(135deg,#2563eb,#0ea5e9);display:flex;flex-direction:column;
                justify-content:center;gap:5px;padding:0 16px;box-sizing:border-box}
          .logo i{display:block;height:9px;background:#fff;border-radius:2px}
          h1{font-size:22px;font-weight:600;margin:0 0 6px}
          p{margin:0;opacity:.7;font-size:14px}
          .bar{width:180px;height:3px;margin:22px auto 0;border-radius:2px;background:rgba(37,99,235,.2);overflow:hidden}
          .bar::after{content:'';display:block;width:40%;height:100%;background:#2563eb;border-radius:2px;
                      animation:s 1.1s ease-in-out infinite}
          @keyframes s{0%{transform:translateX(-100%)}100%{transform:translateX(250%)}}
        </style></head><body oncontextmenu="return false"><div class="box">
          <div class="logo"><i></i><i></i><i></i></div>
          <h1>SetuDock</h1><p>Starting&hellip;</p><div class="bar"></div>
        </div></body></html>
        """;
}
