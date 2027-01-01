package com.docker.setudockpk;

import com.docker.setudockpk.service.SetuDockPKCoreService;
import com.docker.setudockpk.service.DockerApiService;
import com.docker.setudockpk.service.EngineBootstrap;
import com.docker.setudockpk.service.WSLDistroSetupService;
import com.docker.setudockpk.util.WebUrlUtil;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.annotation.Autowired;

import com.docker.setudockpk.desktop.AppPaths;
import com.docker.setudockpk.desktop.NativeWindow;
import com.docker.setudockpk.desktop.DesktopShell;
import com.docker.setudockpk.desktop.SingleInstance;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;

@SpringBootApplication(exclude = {
    org.springframework.boot.autoconfigure.http.client.HttpClientAutoConfiguration.class
})
@Slf4j
public class SetuDockWebApplication {

    @Autowired
    private SetuDockPKCoreService setuDockPKCoreService;
    
    @Autowired
    private DockerApiService dockerApiService;
    
    @Autowired
    private WSLDistroSetupService wslDistroSetupService;

    @Autowired
    private DesktopShell desktopShell;

    /** Start without opening the window (e.g. "start with Windows"); the tray icon still appears. */
    private static boolean openWindowOnStart = true;

    public static void main(String[] args) {
        openWindowOnStart = !Arrays.asList(args).contains("--background");

        // One instance per user: a second launch just shows the running instance's window.
        if (!SingleInstance.tryAcquire()) {
            SingleInstance.requestShow();
            return;
        }
        SingleInstance.clearPort(); // drop a stale port left by a crashed run

        // Installed apps live in a read-only folder; keep logs in the per-user app folder.
        // A system property wins over application.properties.
        System.setProperty("logging.file.name", AppPaths.logFile().toString());

        // Show the app window right away (with a "Starting..." screen) instead of making the
        // user wait for the server to boot.
        NativeWindow.start(openWindowOnStart);

        // Start the Docker engine now, in parallel with the server booting (it doesn't need
        // Spring). Boots WSL too. The full start later waits for this and only steps in if it
        // failed. Does nothing harmful if the distro isn't installed yet.
        EngineBootstrap.startAsync();

        log.info(" Starting SetuDock Web Application...");

        SpringApplication app = new SpringApplication(SetuDockWebApplication.class);
        app.setHeadless(false); // needed for the tray icon
        Map<String, Object> defaults = new HashMap<>();
        defaults.put("server.address", "127.0.0.1");
        defaults.put("server.port", "0"); // Use dynamic port to avoid conflicts
        app.setDefaultProperties(defaults);

        app.run(args);
    }
    
    private void initializeSetuDockPK(org.springframework.context.ConfigurableApplicationContext context, String baseUrl) {
        try {
            log.info("🐳 Initializing SetuDockPK...");
            
            // Check WSL distro status first
            log.info(" Checking WSL distro status...");
            if (wslDistroSetupService.isDistroExists()) {
                log.info(" SetuDockPK WSL distro found - proceeding with service startup");
                
                // Start SetuDockPK services
                log.info(" Starting SetuDockPK services...");
                if (!setuDockPKCoreService.startServices()) {
                    log.warn(" SetuDockPK services failed to start - running in UI-only mode");
                    log.info(" Docker functionality will be limited until WSL2 is properly configured");
                    log.info(" You can still access the UI and configure settings");
                    desktopShell.setStatus("Docker engine failed to start (see logs)");
                } else {
                    log.info(" SetuDockPK services started successfully");
                    desktopShell.setStatus("Docker engine running");
                }
            } else {
                log.info(" SetuDockPK WSL distro not found - setup required");
                log.info(" Click 'Start Setup' in the UI to initialize WSL distro");
                log.info(" Running in UI-only mode until setup is completed");
                log.info(" Docker API service will remain uninitialized until setup is completed");
                desktopShell.setStatus("setup required - open SetuDock to finish");
                return; // Skip Docker API initialization when distro doesn't exist
            }
            
            // Docker API service will be initialized lazily when first needed (Rancher Desktop approach)
            log.info(" Docker API service configured for lazy initialization");
            log.info(" Docker client will be created when Docker services are ready");
            
            // Check Docker API availability (non-blocking, Rancher Desktop approach)
            log.info(" Checking Docker API availability...");
            try {
                if (dockerApiService.isDockerReady()) {
                    log.info(" Docker API is ready and available");
                } else {
                    log.info(" Docker API will be available when Docker services start");
                }
            } catch (Exception e) {
                log.info(" Docker API will be initialized when services are ready");
            }
            
            log.info(" Docker API initialized successfully");
            log.info("🎉 SetuDockPK is ready for use!");
            log.info("📊 Status: {}", setuDockPKCoreService.getStatus());
            
        } catch (Exception e) {
            log.error(" Failed to initialize SetuDockPK: {}", e.getMessage());
            log.warn(" Running in UI-only mode - Docker functionality limited");
            desktopShell.setStatus("Docker engine failed to start (see logs)");
            log.info(" SetuDockPK UI is still available at: {}", baseUrl);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady(ApplicationReadyEvent event) {
        var context = event.getApplicationContext();
        Environment env = context.getEnvironment();
        
        String host = WebUrlUtil.resolveHost(env, "127.0.0.1");
        String baseUrl;
        
        // Check if this is a web application context (not test context)
        if (context instanceof ServletWebServerApplicationContext webContext) {
            int port = webContext.getWebServer().getPort();
            baseUrl = WebUrlUtil.buildBaseUrl(host, port);
        } else {
            // In test environment, use configured port if available
            int port = WebUrlUtil.resolvePort(env, 8080);
            baseUrl = WebUrlUtil.buildBaseUrl(host, port);
        }
        
        log.info(" SetuDock Web Application is running!");
        log.info("📍 Server URL: {}", baseUrl);

        // Tray icon + app window (only in a real web context, not tests)
        if (context instanceof ServletWebServerApplicationContext webContext) {
            desktopShell.start(baseUrl, webContext.getWebServer().getPort(), openWindowOnStart);
            desktopShell.setStatus("starting Docker engine...");
        }

        // Initialize SetuDockPK after application is ready
        initializeSetuDockPK(context, baseUrl);
    }
}
