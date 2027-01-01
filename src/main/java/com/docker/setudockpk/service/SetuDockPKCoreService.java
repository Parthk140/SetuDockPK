package com.docker.setudockpk.service;

import com.docker.setudockpk.platform.PlatformDetector;
import com.docker.setudockpk.platform.PlatformManager;
import com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager;
import com.docker.setudockpk.supervision.ProcessManager;
import com.docker.setudockpk.supervision.ProcessHealthMonitor;
import com.docker.setudockpk.supervision.LogManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Core SetuDockPK service that orchestrates the entire system
 * This is the main service that brings together platform detection, process management, and supervision
 */
@Service
@Slf4j
public class SetuDockPKCoreService {
    
    private final PlatformDetector platformDetector;
    private final Map<PlatformDetector.Platform, PlatformManager> platformManagers;
    private final ProcessManager processManager;
    private final ProcessHealthMonitor healthMonitor;
    private final LogManager logManager;
    private final WSLDistroSetupService wslDistroSetupService;
    
    private PlatformManager currentPlatformManager;
    private boolean isRunning = false;
    private boolean servicesRunning = true;
    
    public SetuDockPKCoreService(PlatformDetector platformDetector,
                                WindowsWSL2PlatformManager windowsManager,
                                ProcessManager processManager,
                                ProcessHealthMonitor healthMonitor,
                                LogManager logManager,
                                WSLDistroSetupService wslDistroSetupService) {
        this.platformDetector = platformDetector;
        this.processManager = processManager;
        this.healthMonitor = healthMonitor;
        this.logManager = logManager;
        this.wslDistroSetupService = wslDistroSetupService;
        
        // Initialize platform managers
        this.platformManagers = new ConcurrentHashMap<>();
        this.platformManagers.put(PlatformDetector.Platform.WINDOWS_WSL2, windowsManager);
    }
    
    @PostConstruct
    public void initialize() {
        log.info(" Initializing SetuDockPK Core Service...");
        
        try {
            // Detect platform
            PlatformDetector.Platform platform = platformDetector.detectPlatform();
            log.info("Detected platform: {}", platform.getDescription());
            
            if (platform == PlatformDetector.Platform.UNSUPPORTED) {
                throw new RuntimeException("Unsupported platform detected");
            }
            
            // Get platform manager
            currentPlatformManager = platformManagers.get(platform);
            if (currentPlatformManager == null) {
                throw new RuntimeException("No platform manager found for: " + platform);
            }
            
            // Check prerequisites with graceful fallback
            if (!currentPlatformManager.checkPrerequisites()) {
                log.warn(" Platform prerequisites not met - running in degraded mode");
                log.info(" To enable full functionality:");
                log.info("   - Install WSL2: wsl --install");
                log.info("   - Or install a Linux distribution: wsl --install -d Ubuntu");
                log.info("   - Or configure your preferred distro in application.properties");
                
                // Continue with degraded mode instead of failing
                servicesRunning = false;
                return;
            }
            
            // Setup platform environment
            currentPlatformManager.setupEnvironment();
            
            // Starting Docker and configuring the Windows CLI happen in startServices(), after the
            // UI is up. Doing it here (bean init) blocked the web server for 2+ minutes.

            log.info(" SetuDockPK Core Service initialized successfully");
            
        } catch (Exception e) {
            log.error(" Failed to initialize SetuDockPK Core Service", e);
            log.warn(" Running in degraded mode - Docker functionality will be limited");
            servicesRunning = false;
        }
    }
    
    @PreDestroy
    public void shutdown() {
        log.info("🛑 Shutting down SetuDockPK Core Service...");
        
        try {
            // Stop all processes
            if (isRunning) {
                stopServices();
            }
            
            // Stop Docker services inside WSL if distro exists
            try {
                if (wslDistroSetupService.isDistroExists()) {
                    log.info("🐧 Stopping all Docker containers and services inside WSL distro '{}'", wslDistroSetupService.getDistroName());
                    
                    // Stop all running containers first
                    log.info("🛑 Stopping all running containers...");
                    wslDistroSetupService.stopAllContainers();
                    
                    // Then stop Docker daemon and containerd
                    log.info("🛑 Stopping Docker daemon and containerd...");
                    wslDistroSetupService.stopDockerServices();
                    
                    log.info("✅ All Docker services and containers stopped");
                }
            } catch (Exception e) {
                log.warn(" Unable to stop Docker services inside WSL during shutdown: {}", e.getMessage());
            }
            
            // Cleanup platform resources
            if (currentPlatformManager != null) {
                currentPlatformManager.cleanup();
            }
            
            log.info(" SetuDockPK Core Service shutdown complete");
            
        } catch (Exception e) {
            log.error(" Error during SetuDockPK shutdown", e);
        }
    }
    
    public boolean startServices() {
        if (isRunning) {
            log.info("SetuDockPK services are already running");
            return true;
        }
        
        // Check if we're in degraded mode
        if (!servicesRunning) {
            log.warn(" Cannot start services - running in degraded mode");
            log.info(" Please install WSL2 or configure your environment to enable Docker functionality");
            return false;
        }
        
        // Check if platform manager is properly initialized
        if (currentPlatformManager == null) {
            log.error(" Platform manager not initialized");
            return false;
        }
        
        log.info(" Starting SetuDockPK services...");
        
        try {
            boolean dockerUp = true;
            // For WSL2, check if Docker is already running, if not then start it
            if (currentPlatformManager instanceof WindowsWSL2PlatformManager) {
                log.info("🐧 Detected WSL2 platform - checking Docker services inside '{}'", wslDistroSetupService.getDistroName());
                
                // startDockerServices() handles every case: waits for the fast start from main(),
                // returns once an already-running engine answers, otherwise (re)starts it.
                {
                    log.info("🚀 Ensuring Docker engine is running...");
                    boolean started = wslDistroSetupService.startDockerServices();
                    if (!started) {
                        // dockerd occasionally hangs on its first start after WSL boots;
                        // a clean restart of the stack normally succeeds.
                        log.warn(" First Docker start attempt failed - retrying once");
                        started = wslDistroSetupService.startDockerServices();
                    }
                    if (!started) {
                        log.warn(" Docker services did not start successfully; continuing to bring up UI (retry may be needed)");
                        dockerUp = false;
                    } else {
                        log.info("✅ Docker services started inside WSL");
                        
                        // Restore previously running containers after Docker starts
                        log.info("🔄 Checking for previously running containers...");
                        wslDistroSetupService.restoreLastRunningContainers();
                    }
                }
                if (dockerUp) {
                    try {
                        wslDistroSetupService.setupWindowsDockerCli();
                    } catch (Exception e) {
                        log.warn(" Failed to set up Docker CLI for Windows: {}", e.getMessage());
                    }
                }
            } else {
                // Non-WSL platforms use the generic process supervisor. On WSL2 the engine is
                // managed entirely by WSLDistroSetupService (binaries in /usr/local/bin);
                // running ProcessManager there too looked for binaries in another location and
                // failed.
                processManager.startAllProcesses();
            }

            // Only mark running when the engine is actually up, so a later start can retry
            isRunning = dockerUp;
            if (!dockerUp) {
                return false;
            }

            log.info(" SetuDockPK services started successfully");
            log.info("🐳 Docker API: {}", currentPlatformManager.getDockerSocket());
            log.info(" Containerd API: {}", currentPlatformManager.getContainerdSocket());

            return true;
            
        } catch (Exception e) {
            log.error(" Failed to start SetuDockPK services", e);
            isRunning = false;
            return false;
        }
    }
    
    public boolean stopServices() {
        if (!isRunning) {
            log.info("SetuDockPK services are not running");
            return true;
        }
        
        log.info("🛑 Stopping SetuDockPK services...");
        
        try {
            // Stop all processes
            processManager.stopAllProcesses();
            
            // For WSL2, Docker services are managed by the platform manager
            if (currentPlatformManager instanceof WindowsWSL2PlatformManager) {
                log.info("🐳 Stopping Docker Engine in WSL2...");
                // WSL2 platform manager handles Docker shutdown
                log.info(" Docker Engine stopped");
            }
            
        } catch (Exception e) {
            log.error(" Failed to stop SetuDockPK services", e);
            return false;
        } finally {
            // Mark as not running
            isRunning = false;
            log.info(" SetuDockPK services stopped successfully");
        }
        return true;
    }
    
    public boolean restartServices() {
        log.info(" Restarting SetuDockPK services...");
        
        try {
            // Stop services
            if (isRunning) {
                stopServices();
            }
            
            // Wait a moment
            Thread.sleep(2000);
            
            // Start services
            return startServices();
            
        } catch (Exception e) {
            log.error(" Failed to restart SetuDockPK services", e);
            return false;
        }
    }
    
    public boolean isRunning() {
        return isRunning;
    }
    
    public String getDockerSocket() {
        return currentPlatformManager != null ? currentPlatformManager.getDockerSocket() : null;
    }
    
    public String getContainerdSocket() {
        return currentPlatformManager != null ? currentPlatformManager.getContainerdSocket() : null;
    }
    
    public PlatformDetector.Platform getPlatform() {
        return platformDetector.detectPlatform();
    }
    
    public String getStatus() {
        return String.format("SetuDockPK Status:%n==================%nPlatform: %s%nRunning: %s", 
            platformDetector.detectPlatform().getDescription(), isRunning ? " Yes" : " No");
    }

    public String getDetailedStatus() {
        String platform = platformDetector.detectPlatform().getDescription();
        String docker = getDockerSocket();
        String containerd = getContainerdSocket();
        return String.format("Platform: %s, Running: %s, Docker: %s, Containerd: %s",
            platform, isRunning ? "Yes" : "No", docker != null ? docker : "n/a", containerd != null ? containerd : "n/a");
    }
}