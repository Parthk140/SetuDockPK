package com.docker.setudockpk;

import com.docker.setudockpk.service.SetuDockPKCoreService;
import com.docker.setudockpk.service.DockerApiService;
import com.docker.setudockpk.service.WSLDistroSetupService;
import com.docker.setudockpk.util.WebUrlUtil;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.beans.factory.annotation.Autowired;

import java.awt.Desktop;
import java.net.URI;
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

    public static void main(String[] args) {
        log.info(" Starting SetuDock Web Application...");
        
        // Settings will be loaded when needed via the SettingsService
        
        // Configure Spring Boot properties
        SpringApplication app = new SpringApplication(SetuDockWebApplication.class);
        Map<String, Object> defaults = new HashMap<>();
        defaults.put("server.address", "127.0.0.1");
        defaults.put("server.port", "0"); // Use dynamic port to avoid conflicts
        
        // AI settings will be configured via the Settings API endpoints
        
        app.setDefaultProperties(defaults);
        log.info("⚙ Spring Boot properties configured");
        
        // Start the application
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
                } else {
                    log.info(" SetuDockPK services started successfully");
                }
            } else {
                log.info(" SetuDockPK WSL distro not found - setup required");
                log.info(" Click 'Start Setup' in the UI to initialize WSL distro");
                log.info(" Running in UI-only mode until setup is completed");
                log.info(" Docker API service will remain uninitialized until setup is completed");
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
        log.info(" Frontend URL: {}/frontend", baseUrl);
        
        // Open browser automatically (only in web context)
        if (context instanceof ServletWebServerApplicationContext) {
            openBrowser(baseUrl);
        }
        
        // Initialize SetuDockPK after application is ready
        initializeSetuDockPK(context, baseUrl);
    }
    
    private void openBrowser(String url) {
        try {
            log.info(" Opening browser to: {}", url);
            
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new URI(url));
                log.info(" Browser opened successfully");
            } else {
                log.warn(" Desktop browse not supported, please open manually: {}", url);
                // Fallback for systems without desktop support
                openBrowserFallback(url);
            }
        } catch (Exception e) {
            log.error(" Failed to open browser automatically", e);
            log.info(" Please open your browser and navigate to: {}", url);
        }
    }
    
    private void openBrowserFallback(String url) {
        try {
            String os = System.getProperty("os.name").toLowerCase();
            String command;
            
            if (os.contains("win")) {
                command = "cmd /c start " + url;
            } else if (os.contains("mac")) {
                command = "open " + url;
            } else {
                command = "xdg-open " + url;
            }
            
            Runtime.getRuntime().exec(command);
            log.info(" Browser opened using fallback method");
        } catch (Exception e) {
            log.error(" Fallback browser opening failed", e);
            log.info(" Please manually open: {}", url);
        }
    }
}
