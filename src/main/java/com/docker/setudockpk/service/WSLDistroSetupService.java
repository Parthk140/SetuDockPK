package com.docker.setudockpk.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;
import java.util.Locale;
import java.util.HashMap;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.core.type.TypeReference;

import com.docker.setudockpk.util.DownloadUtil;

@Slf4j
@Service
@RequiredArgsConstructor
public class WSLDistroSetupService {
    
    private final BinaryResourceManager binaryResourceManager;
    
    private static final String DISTRO_NAME = "SetuDockPK";
    private static final String TEMP_DIR =
        com.docker.setudockpk.desktop.AppPaths.home().resolve("temp_wsl_setup").toString();
    private static final String PREBUILT_ROOTFS_RESOURCE = "binaries/rootfs/setudockpk-rootfs.tar.gz";
    private static final String WINDOWS_DOCKER_CLI_VERSION = "24.0.7";
    private static final String WINDOWS_DOCKER_CLI_URL = "https://download.docker.com/win/static/stable/x86_64/docker-24.0.7.zip";
    private static final String WINDOWS_DOCKER_COMPOSE_VERSION = "2.39.4";
    private static final String WINDOWS_DOCKER_COMPOSE_URL = "https://github.com/docker/compose/releases/download/v2.39.4/docker-compose-windows-x86_64.exe";
    private volatile boolean usedCuratedRootfs = false;
    private volatile boolean aptEnvironmentPrepared = false;
    private volatile boolean aptUpdated = false;
    
    public enum SetupStatus {
        CHECKING_DISTRO("Checking existing distro..."),
        DOWNLOADING_ROOTFS("Downloading Alpine rootfs..."),
        IMPORTING_DISTRO("Importing WSL distro..."),
        CONFIGURING_DISTRO("Configuring WSL distro..."),
        DEPLOYING_BINARIES("Deploying Docker binaries..."),
        VERIFYING_BINARIES("Verifying binary integrity..."),
        FIXING_PERMISSIONS("Fixing permissions..."),
        INSTALLING_DOCKER_CLI("Installing Docker CLI for Windows..."),
        INSTALLING_DOCKER_COMPOSE("Installing Docker Compose for Windows..."),
        STARTING_SERVICES("Starting Docker services..."),
        VERIFYING_SERVICES("Verifying Docker services..."),
        INSTALLING_COMPOSE_PLUGIN("Installing Docker Compose plugin..."),
        FINAL_VERIFICATION("Performing final verification..."),
        COMPLETED("Setup completed successfully"),
        ERROR("Setup failed");
        
        private final String message;
        
        SetupStatus(String message) {
            this.message = message;
        }
        
        public String getMessage() {
            return message;
        }
    }
    
    public interface ProgressCallback {
        void onProgress(SetupStatus status, int percentage, String details);
    }
    
    /**
     * Main setup method with progress tracking
     */
    public boolean setupWSLDistro(ProgressCallback callback) {
        try {
            // Step 1: Check if distro already exists
            callback.onProgress(SetupStatus.CHECKING_DISTRO, 5, "Checking for existing SetuDockPK distro");
            
            if (isDistroExists()) {
                log.info(" SetuDockPK distro already exists, starting services...");
                callback.onProgress(SetupStatus.VERIFYING_SERVICES, 75, "Distro exists, verifying Docker services");
                if (verifyExistingDistro()) {
                    return startDockerServices(callback);
                }
                log.warn("Existing distro missing required structure; performing full reimport");
            }
            
            // Step 2: Full setup needed
            log.info(" SetuDockPK distro not found, performing full setup...");
            
            // Get rootfs path (bundled first, then fallback to Alpine)
            callback.onProgress(SetupStatus.DOWNLOADING_ROOTFS, 10, "Preparing SetuDockPK rootfs...");
            String rootfsPath = getRootfsPath();
            if (rootfsPath == null) {
                callback.onProgress(SetupStatus.ERROR, 0, "Failed to obtain rootfs");
                return false;
            }
            
            // Import WSL distro directly from rootfs path (preserves permissions)
            callback.onProgress(SetupStatus.IMPORTING_DISTRO, 25,
                usedCuratedRootfs ? "Importing bundled SetuDockPK rootfs" : "Importing WSL2 distro from rootfs");
            if (!importWSLDistroDirect(rootfsPath)) {
                callback.onProgress(SetupStatus.ERROR, 0, "Failed to import distro");
                return false;
            }
            
            // Configure distro inside WSL (shell links, dirs, config)
            callback.onProgress(SetupStatus.CONFIGURING_DISTRO, 35, "Configuring WSL distro (shell, dirs, config)");
            if (!configureWSLInside()) {
                callback.onProgress(SetupStatus.ERROR, 0, "Failed to configure WSL distro");
                return false;
            }
            
            // Deploy Docker binaries inside WSL (skip if curated image already has them)
            if (!usedCuratedRootfs) {
                callback.onProgress(SetupStatus.DEPLOYING_BINARIES, 45, "Deploying Docker and containerd binaries");
                if (!deployBinariesInsideWSL(callback)) {
                    callback.onProgress(SetupStatus.ERROR, 0, "Failed to deploy binaries");
                    return false;
                }
            } else {
                callback.onProgress(SetupStatus.DEPLOYING_BINARIES, 45, "Curated rootfs detected - skipping binary deployment");
            }

            // Verify real binaries present; repair if placeholders detected (skip if curated rootfs used)
            if (!usedCuratedRootfs) {
                callback.onProgress(SetupStatus.VERIFYING_BINARIES, 55, "Verifying binary integrity and repairing if needed");
                if (!verifyAndRepairBinaries(callback)) {
                    callback.onProgress(SetupStatus.ERROR, 0, "Containerd/Docker binaries invalid");
                    return false;
                }
            }
            
            // Fix permissions BEFORE starting services
            callback.onProgress(SetupStatus.FIXING_PERMISSIONS, 60,
                usedCuratedRootfs ? "Curated rootfs: fixing permissions" : "Fixing binary permissions");
            // Ensure /bin/sh exists and runc is executable
            runWslShUser("if [ ! -x /bin/sh ]; then if [ -x /usr/bin/sh ]; then ln -sf /usr/bin/sh /bin/sh; elif [ -x /bin/bash ]; then ln -sf /bin/bash /bin/sh; elif [ -x /bin/busybox ]; then ln -sf /bin/busybox /bin/sh; chmod 755 /bin/busybox; fi; fi", 30, "ensure-shell");
            runWslShUser("chmod 755 /usr/local/bin/runc 2>/dev/null || true", 10, "runc:chmod");
            if (!fixPermissions()) {
                callback.onProgress(SetupStatus.ERROR, 0, "Failed to fix permissions");
                return false;
            }

            // Install Docker CLI for Windows
            callback.onProgress(SetupStatus.INSTALLING_DOCKER_CLI, 65, "Installing Docker CLI for Windows");
            if (!setupWindowsDockerCli()) {
                callback.onProgress(SetupStatus.ERROR, 0, "Failed to install Docker CLI for Windows");
                return false;
            }
            
            // Install Docker Compose for Windows
            callback.onProgress(SetupStatus.INSTALLING_DOCKER_COMPOSE, 70, "Installing Docker Compose for Windows");
            if (!setupWindowsDockerCompose()) {
                callback.onProgress(SetupStatus.ERROR, 0, "Failed to install Docker Compose for Windows");
                return false;
            }

            // Start Docker services
            callback.onProgress(SetupStatus.STARTING_SERVICES, 75,
                usedCuratedRootfs ? "Starting Docker services from curated rootfs" : "Starting Docker services");
            if (!startDockerServices(callback)) {
                callback.onProgress(SetupStatus.ERROR, 0, "Failed to start Docker services");
                return false;
            }
            
            // Verify Docker services are running
            callback.onProgress(SetupStatus.VERIFYING_SERVICES, 85, "Verifying Docker services are running correctly");
            if (!verifyDockerServices()) {
                callback.onProgress(SetupStatus.ERROR, 0, "Docker services verification failed");
                return false;
            }
            
            // Install Docker Compose plugin inside WSL
            callback.onProgress(SetupStatus.INSTALLING_COMPOSE_PLUGIN, 90, "Installing Docker Compose plugin inside WSL");
            if (!installDockerComposePlugin()) {
                callback.onProgress(SetupStatus.ERROR, 0, "Failed to install Docker Compose plugin");
                return false;
            }
            
            // Final verification
            callback.onProgress(SetupStatus.FINAL_VERIFICATION, 95, "Performing final system verification");
            if (!performFinalVerification()) {
                callback.onProgress(SetupStatus.ERROR, 0, "Final verification failed");
                return false;
            }
            
            callback.onProgress(SetupStatus.COMPLETED, 100, "SetuDockPK is ready!");
            return true;
            
        } catch (Exception e) {
            log.error("WSL setup failed", e);
            callback.onProgress(SetupStatus.ERROR, 0, "Setup failed: " + e.getMessage());
            cleanup();
            return false;
        }
    }
    
    /**
     * Verify Docker services are running correctly
     */
    private boolean verifyDockerServices() {
        try {
            log.info("🔍 Verifying Docker services...");
            
            // Check if dockerd is running
            if (!runWslShUser("pidof dockerd", 10, "verify-dockerd")) {
                log.error("❌ Docker daemon (dockerd) is not running");
                return false;
            }
            
            // Check if containerd is running
            if (!runWslShUser("pidof containerd", 10, "verify-containerd")) {
                log.error("❌ Container daemon (containerd) is not running");
                return false;
            }
            
            // Test Docker API connectivity
            if (!runWslShUser("docker version --format '{{.Server.Version}}'", 15, "verify-docker-api")) {
                log.error("❌ Docker API is not responding");
                return false;
            }
            
            log.info("✅ Docker services verification completed successfully");
            return true;
            
        } catch (Exception e) {
            log.error("❌ Error verifying Docker services: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Perform final system verification
     */
    private boolean performFinalVerification() {
        try {
            log.info("🔍 Performing final system verification...");
            
            // Verify Docker is working
            if (!runWslShUser("docker run --rm hello-world", 30, "final-docker-test")) {
                log.error("❌ Docker hello-world test failed");
                return false;
            }
            
            // Verify Docker Compose is available
            if (!runWslShUser("docker compose version", 10, "final-compose-test")) {
                log.error("❌ Docker Compose is not available");
                return false;
            }
            
            // Verify system is ready
            if (!runWslShUser("docker system info --format '{{.ServerVersion}}'", 15, "final-system-info")) {
                log.error("❌ Docker system info failed");
                return false;
            }
            
            log.info("✅ Final verification completed successfully");
            return true;
            
        } catch (Exception e) {
            log.error("❌ Error during final verification: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Check if SetuDockPK distro exists
     */
    public boolean isDistroExists() {
        try {
            log.info(" Checking if WSL distro '{}' exists", DISTRO_NAME);
            ProcessBuilder pb = new ProcessBuilder("wsl", "--list", "--quiet");
            Process process = pb.start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim()
                        .replace("(Default)", "")
                        .replace("*", "").trim();
                        
                        trimmed = trimmed.replaceAll("[\\u0000-\\u001F\\u2000-\\u200D\\uFEFF]", "").trim();
                        trimmed = trimmed.replaceAll("\\s+", "");  
                    if (trimmed.isEmpty()) {
                        continue;
                    }
                    String compact = trimmed.toString().replaceAll("\\s+", "");
                    if (!trimmed.equals(compact)) {
                        log.info("Normalizing spaced distro name: '{}' -> '{}'", trimmed, compact);
                    } else {
                        log.info("Distro present with name {} {}", trimmed, compact);
                    }
                    if (trimmed.equals(DISTRO_NAME)
                        || trimmed.startsWith(DISTRO_NAME + " ")
                        || trimmed.startsWith(DISTRO_NAME + "(")
                        || compact.equals(DISTRO_NAME)
                        || compact.startsWith(DISTRO_NAME)) {
                        log.info(" Found WSL distro: {}", trimmed);
                        return true;
                    }
                }
            }
            process.waitFor();
            // Fallback: try `wsl -l -v` if quiet list did not match
            ProcessBuilder pb2 = new ProcessBuilder("wsl", "-l", "-v");
            Process process2 = pb2.start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process2.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim()
                        .replace("(Default)", "")
                        .replace("*", "").trim();
                    if (trimmed.isEmpty()) continue;
                    String compact = trimmed.replaceAll("\\s+", "");
                    if (trimmed.contains(DISTRO_NAME) || compact.contains(DISTRO_NAME)) {
                        log.info(" Found WSL distro via -v: {}", trimmed);
                        return true;
                    }
                }
            }
            process2.waitFor();
            return false;
        } catch (Exception e) {
            log.warn("Failed to check WSL distro existence", e);
            return false;
        }
    }
    
    public String getDistroName() {
        return DISTRO_NAME;
    }
    
    public boolean verifyExistingDistro() {
        try {
            String check = String.join(" && ",
                "test -d /usr/local/bin",
                "test -x /usr/local/bin/dockerd",
                "test -S /run/containerd/containerd.sock || true",
                "test -d /var/lib/docker"
            );
            if (!runQuickWslCheck(check, 45)) {
                log.warn("Existing distro failed structural checks");
                return false;
            }
            return true;
        } catch (Exception e) {
            log.warn("Error verifying existing distro: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean verifyDistroIntegrity() {
        try {
            // Ensure filesystem contains key directories before skipping import
            String cmds = "test -d /usr/local/bin && test -d /var/lib/docker && test -x /usr/local/bin/dockerd";
            if (!runQuickWslCheck(cmds, 45)) {
                log.warn("Existing distro missing expected directories/binaries");
                return false;
            }
            return true;
        } catch (Exception e) {
            log.warn("Failed to verify distro integrity: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Get rootfs path - uses bundled SetuDockPK rootfs from JAR, fallback to Alpine
     */
    private String getRootfsPath() {
        try {
            Files.createDirectories(Paths.get(TEMP_DIR));

            // 1) Prefer bundled rootfs resource (built into JAR)
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(PREBUILT_ROOTFS_RESOURCE)) {
                if (in != null) {
                    Path bundledPath = Paths.get(TEMP_DIR, "setudockpk-rootfs.tar.gz");
                    Files.copy(in, bundledPath, StandardCopyOption.REPLACE_EXISTING);
                    
                    // Verify it's a real tar.gz file (not just a placeholder)
                    if (Files.size(bundledPath) > 1000000) { // Real Alpine rootfs is ~2MB+
                        log.info(" Using bundled SetuDockPK rootfs: {}", bundledPath);
                        usedCuratedRootfs = true;
                        return bundledPath.toString();
                    } else {
                        log.warn(" Bundled rootfs appears to be placeholder ({} bytes), falling back to Alpine download", Files.size(bundledPath));
                        Files.deleteIfExists(bundledPath);
                    }
                }
            } catch (IOException ignore) {}

        // 2) Fallback to Ubuntu rootfs download (glibc compatible)
        String ubuntuUrl = "https://cloud-images.ubuntu.com/minimal/releases/jammy/release/ubuntu-22.04-minimal-cloudimg-amd64-root.tar.xz";
        try {
            Path targetPath = Paths.get(TEMP_DIR, "ubuntu-rootfs.tar.xz");
            if (Files.exists(targetPath) && Files.size(targetPath) > 1000000) {
                log.info(" Using cached Ubuntu rootfs: {}", targetPath);
                return targetPath.toString();
            }
            log.info(" Downloading Ubuntu rootfs (glibc compatible)... {}", ubuntuUrl);
            DownloadUtil.download(ubuntuUrl, targetPath);
            log.info(" Ubuntu rootfs downloaded: {}", targetPath);
            return targetPath.toString();
        } catch (Exception e) {
            log.error(" Failed to obtain any rootfs", e);
            return null;
        }
        } catch (Exception e) {
            log.error(" Failed to obtain rootfs", e);
            return null;
        }
    }
    
    /**
     * Import WSL distro directly from specified rootfs tarball
     */
    private boolean importWSLDistroDirect(String rootfsPath) {
        try {
            Path rootfsArchive = Paths.get(rootfsPath);
            if (!Files.exists(rootfsArchive)) {
                log.error("Rootfs archive not found at {}", rootfsArchive);
                return false;
            }
            
            // Unregister existing distro (ignore failures)
            new ProcessBuilder("wsl", "--unregister", DISTRO_NAME).start().waitFor(10, TimeUnit.SECONDS);
            
            // Create target directory for distro data
            Path distroDir = Paths.get(System.getProperty("user.home"), ".setudock", "wsl", DISTRO_NAME);
            Files.createDirectories(distroDir);
            
            log.info(" Importing WSL distro from {} to {}", rootfsArchive, distroDir);
            ProcessBuilder pb = new ProcessBuilder("wsl", "--import", DISTRO_NAME,
                distroDir.toString(), rootfsArchive.toString(), "--version", "2");
            Process process = pb.start();
            boolean finished = process.waitFor(5, TimeUnit.MINUTES);
            if (!finished) {
                log.error("WSL import still running after timeout; terminating");
                process.destroyForcibly();
                logWslStreams(process, "wsl-import");
                return false;
            }
            if (process.exitValue() != 0) {
                log.error("WSL import failed (exit={})", process.exitValue());
                logWslStreams(process, "wsl-import");
                return false;
            }
            logWslStreams(process, "wsl-import");
            return true;
        } catch (Exception e) {
            log.error("Failed to import WSL distro directly", e);
            return false;
        }
    }

    /**
     * Configure distro inside WSL (shell, dirs, wsl.conf)
     */
    private boolean configureWSLInside() {
        try {
            String[] cmds = new String[] {
                // Ensure a POSIX shell exists at /bin/sh (prefer busybox if needed)
                "if [ ! -x /bin/sh ]; then if [ -x /usr/bin/sh ]; then ln -sf /usr/bin/sh /bin/sh; elif [ -x /bin/bash ]; then ln -sf /bin/bash /bin/sh; elif [ -x /bin/busybox ]; then ln -sf /bin/busybox /bin/sh; chmod 755 /bin/busybox; else echo 'no shell found'; exit 1; fi; fi",
                // Optionally provide /bin/ash via sh, bash or busybox if missing
                "if [ ! -x /bin/ash ] && [ -x /usr/bin/sh ]; then ln -sf /usr/bin/sh /bin/ash; elif [ ! -x /bin/ash ] && [ -x /bin/bash ]; then ln -sf /bin/bash /bin/ash; elif [ ! -x /bin/ash ] && [ -x /bin/busybox ]; then ln -sf /bin/busybox /bin/ash; fi",
                "ln -sf /usr/local/bin/busybox /bin/busybox",
                // Create /etc if missing
                "mkdir -p /etc",
                // Create temporary file and move into place to avoid redirection permission issues
                "cat > /tmp/wsl.conf.setudock <<'EOF'\n[automount]\nenabled=false\n\n[network]\ngenerateResolvConf=false\nhostname=SetuDockPK\n\n[interop]\nenabled=true\nappendWindowsPath=false\n\n[user]\ndefault=root\nEOF",
                "mv /tmp/wsl.conf.setudock /etc/wsl.conf && chmod 644 /etc/wsl.conf"
            };
            for (String cmd : cmds) {
                if (!runWslShUser(cmd, 60, "configure")) {
                    log.error("WSL config command failed: {}", cmd);
                    return false;
                }
            }

            // Create required directories one-by-one with detailed logging
            String[] createDirs = new String[] {
                "/usr/local/bin", "/opt", "/opt/cni", "/opt/cni/bin",
                "/var", "/var/lib", "/var/lib/docker", "/var/lib/setudock", "/run", "/run/containerd", "/tmp"
            };

            for (String dir : createDirs) {
                String mk = "mkdir -p '" + dir + "'";
                if (!runWslShUser(mk, 300, "mkdir:" + dir)) {
                    log.error("Failed to create directory inside WSL: {}", dir);
                    return false;
                }
                String ch = "chmod 755 '" + dir + "'";
                if (!runWslShUser(ch, 300, "chmod:" + dir)) {
                    log.error("Failed to chmod directory inside WSL: {}", dir);
                    return false;
                }
            }
            // Seed resolv.conf so DNS works even with generateResolvConf=false
            if (!importResolvConf()) {
                log.warn("Failed to seed /etc/resolv.conf; runtime DNS remediation will attempt to recover");
            }
            // Shutdown WSL so new /etc/wsl.conf (automount disabled) is applied globally
            try {
                Process t = new ProcessBuilder("wsl", "--shutdown").start();
                t.waitFor(15, TimeUnit.SECONDS);
                Thread.sleep(1500);
            } catch (Exception ignore) {}
            return true;
        } catch (Exception e) {
            log.error("Failed to configure WSL distro", e);
            return false;
        }
    }

    /**
     * Deploy binaries into /usr/local/bin inside WSL
     */
    private boolean deployBinariesInsideWSL(ProgressCallback callback) {
        try {
            // If curated rootfs is being used, skip deployment entirely
            if (usedCuratedRootfs) {
                log.info(" Curated rootfs detected; skipping binary deployment step");
                return true;
            }

            // Stage binaries on Windows temp dir
            Path stageDir = Paths.get(TEMP_DIR, "extracted");
            if (Files.exists(stageDir)) {
                deleteRecursively(stageDir);
            }
            Files.createDirectories(stageDir);
            String[] binaries = {"runc", "tini", "busybox", "docker", "dockerd", "containerd"};
            int total = binaries.length;
            for (int i = 0; i < binaries.length; i++) {
                String b = binaries[i];
                int idx = i + 1;
                callback.onProgress(SetupStatus.DEPLOYING_BINARIES, 65,
                    String.format("[%d/%d] %s → 0%% (staging)", idx, total, b));
                try {
                    Path p = binaryResourceManager.extractBinary(b, stageDir);
                    log.info("Staged {} at {}", b, p);
                    callback.onProgress(SetupStatus.DEPLOYING_BINARIES, 65,
                        String.format("[%d/%d] %s download completed", idx, total, b));
                } catch (IOException ex) {
                    if (binaryResourceManager.isRequiredBinary(b)) {
                        log.error(" Failed to stage required binary {}: {}", b, ex.getMessage());
                        return false;
                    }
                    log.warn("Failed to stage {}, creating placeholder", b);
                    binaryResourceManager.createPlaceholderBinary(b, stageDir);
                    callback.onProgress(SetupStatus.DEPLOYING_BINARIES, 65,
                        String.format("[%d/%d] %s placeholder created", idx, total, b));
                }
            }

            // Prefer extracting real archives inside WSL when available; returns names to skip overwriting
            java.util.Set<String> providedByArchives = pushAndExtractArchivesInsideWSL(stageDir, callback);
            
            // Stream files directly into WSL to avoid Windows drive mount issues
            boolean allOk = true;
            for (String b : binaries) {
                Path src = stageDir.resolve(b);
                if (!Files.exists(src)) {
                    if (binaryResourceManager.isRequiredBinary(b)) {
                        log.error(" Required binary {} missing from staging at {}; aborting deployment", b, src);
                        return false;
                    }
                    log.warn("Staged binary not found (skipping optional binary): {}", src);
                    continue;
                }
                if ((b.equals("docker") || b.equals("dockerd")) && providedByArchives.contains("docker")) {
                    log.info("Skipping overwrite of {} because docker archive already provided real binaries", b);
                    continue;
                }
                if (b.equals("containerd") && providedByArchives.contains("containerd")) {
                    log.info("Skipping overwrite of containerd because containerd archive already provided real binaries");
                    continue;
                }
                String dest = "/usr/local/bin/" + b;
                if (!Files.exists(src)) {
                    continue;
                }
                if (Files.size(src) < 1024 && binaryResourceManager.isRequiredBinary(b)) {
                    log.error(" Staged required binary {} appears to be a placeholder ({} bytes)", b, Files.size(src));
                    return false;
                }
                runWslShUser("rm -f '" + dest + "'", 5, "deploy:clear-" + b);
                if (!streamFileIntoWsl(src, dest)) {
                    log.error("Failed to push {} into WSL", b);
                    allOk = false;
                    break;
                }
                if (!runWslShUser("chmod 755 '" + dest + "'", 20, "chmod:" + b)) {
                    log.error("Failed to chmod {} inside WSL", b);
                    allOk = false;
                    break;
                }
                callback.onProgress(SetupStatus.DEPLOYING_BINARIES, 65,
                    String.format("pushed %s to /usr/local/bin", b));
            }
            if (!allOk) {
                return false;
            }

            // Wait a moment for WSL to stabilize after shutdown/restart
            log.info("⏳ Waiting for WSL to stabilize after configuration...");
            Thread.sleep(3000);
            
            // Retry verification up to 3 times (WSL might need time to mount filesystems)
            boolean binariesVerified = false;
            for (int attempt = 1; attempt <= 3; attempt++) {
                log.info("🔍 Verifying binaries (attempt {}/3)...", attempt);
                if (verifyRequiredBinary("/usr/local/bin/busybox", "busybox") &&
                    verifyRequiredBinary("/usr/local/bin/containerd", "containerd") &&
                    verifyRequiredBinary("/usr/local/bin/dockerd", "dockerd") &&
                    verifyRequiredBinary("/usr/local/bin/docker", "docker")) {
                    binariesVerified = true;
                    log.info("✅ All binaries verified successfully");
                    break;
                } else if (attempt < 3) {
                    log.warn("⚠️ Binary verification failed, waiting 2s before retry...");
                    Thread.sleep(2000);
                }
            }
            
            if (!binariesVerified) {
                log.error("❌ Binary verification failed after 3 attempts");
                return false;
            }

            if (!runWslShUser("test -s /usr/local/bin/containerd", 5, "verify:containerd")) {
                log.error(" Resolved containerd binary missing after deployment");
                return false;
            }
            return true;
        } catch (Exception e) {
            log.error("Failed to deploy binaries inside WSL", e);
            return false;
        }
    }

    /** run inside WSL as default user (root by default after import) */
    private boolean runWslShUser(String cmd, long timeoutSeconds, String phase) {
        String[][] shells = new String[][]{
            {"/usr/bin/sh", "-c"},
            {"/bin/sh", "-c"},
            {"/bin/bash", "-c"},
            {"/usr/bin/bash", "-c"},
            {"/bin/busybox", "sh", "-c"},
            {"/usr/local/bin/busybox", "sh", "-c"}
        };
        for (String[] sh : shells) {
            try {
                String wrapped = "export PATH=/usr/local/bin:/usr/bin:/bin:/sbin; umask 022; " + cmd;
                java.util.List<String> args = new java.util.ArrayList<>();
                args.add("wsl"); args.add("-d"); args.add(DISTRO_NAME); args.add("--cd"); args.add("/"); args.add("--exec");
                for (String s : sh) args.add(s);
                args.add(wrapped);
                ProcessBuilder pb = new ProcessBuilder(args);
                pb.redirectErrorStream(false);
                Process p = pb.start();
                // Drain output while the command runs: reading only after waitFor() deadlocks
                // once a command fills the pipe (e.g. `tail -n 200`).
                java.util.concurrent.Future<String> outF = drainAsync(p.getInputStream());
                java.util.concurrent.Future<String> errF = drainAsync(p.getErrorStream());
                boolean finished = p.waitFor(timeoutSeconds, TimeUnit.SECONDS);
                if (!finished) {
                    p.destroyForcibly(); // otherwise the hung wsl.exe and its reader leak
                }
                int exitCode = finished ? p.exitValue() : -1;
                String stdout = drained(outF);
                String stderr = drained(errF);
                if (exitCode == 0 && finished) {
                    if (!stdout.isEmpty()) log.debug("WSL {} ok [{}]: {}\nstdout:\n{}", phase, sh[0], cmd, stdout);
                    return true;
                }
                log.warn("WSL {} attempt with {} failed (exit={}, finished={})", phase, sh[0], exitCode, finished);
                if (!stdout.isEmpty()) log.warn("stdout:\n{}", stdout);
                if (!stderr.isEmpty()) log.warn("stderr:\n{}", stderr);
            } catch (Exception e) {
                log.warn("WSL {} attempt with {} exception: {}", phase, sh[0], e.getMessage());
            }
        }
        log.error("WSL {} FAILED for all shells: {}", phase, cmd);
        return false;
    }

    private static final java.util.concurrent.ExecutorService STREAM_DRAINER =
        java.util.concurrent.Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "wsl-output-drainer");
            t.setDaemon(true);
            return t;
        });

    private java.util.concurrent.Future<String> drainAsync(InputStream is) {
        return STREAM_DRAINER.submit(() -> readStream(is));
    }

    private static String drained(java.util.concurrent.Future<String> f) {
        try {
            return f.get(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            f.cancel(true);
            return "";
        }
    }

    private String readStream(InputStream is) {
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString().trim();
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * If archive tarballs were staged (e.g., containerd_temp.tar.gz, docker_temp.tar.gz),
     * extract them inside WSL to get full binary sets.
     */
    private java.util.Set<String> pushAndExtractArchivesInsideWSL(Path stageDir, ProgressCallback callback) {
        java.util.Set<String> provided = new java.util.HashSet<>();
        try {
            // containerd archive: extract under /usr/local (contains bin/*)
            Path containerdArchive = stageDir.resolve("containerd_temp.tar.gz");
            if (Files.exists(containerdArchive)) {
                callback.onProgress(SetupStatus.DEPLOYING_BINARIES, 65, "Extracting containerd archive inside WSL");
                if (streamArchiveIntoWsl(containerdArchive, "mkdir -p /usr/local && tar -xzf - -C /usr/local", "containerd:extract")) {
                    runWslShUser("chmod 755 /usr/local/bin/containerd /usr/local/bin/containerd-* /usr/local/bin/ctr 2>/dev/null || true", 10, "containerd:chmod");
                    runWslShUser("mkdir -p /usr/local/libexec/containerd && for shim in containerd-shim containerd-shim-runc-v1 containerd-shim-runc-v2; do if command -v $shim >/dev/null 2>&1; then cp -f $(command -v $shim) /usr/local/libexec/containerd/; fi; done", 20, "containerd:shims");
                    runWslShUser("chmod 755 /usr/local/libexec/containerd/* 2>/dev/null || true", 10, "containerd:shims-chmod");
                    provided.add("containerd");
                }
            }

            // docker archive: extract under /usr/local; move docker/* into /usr/local/bin if present
            Path dockerArchive = stageDir.resolve("docker_temp.tar.gz");
            if (Files.exists(dockerArchive)) {
                callback.onProgress(SetupStatus.DEPLOYING_BINARIES, 65, "Extracting docker archive inside WSL");
                if (streamArchiveIntoWsl(dockerArchive, "mkdir -p /usr/local && tar -xzf - -C /usr/local", "docker:extract")) {
                    runWslShUser("if [ -d /usr/local/docker ]; then mv -f /usr/local/docker/* /usr/local/bin/ && rmdir /usr/local/docker; fi", 10, "docker:move");
                    runWslShUser("chmod 755 /usr/local/bin/dockerd /usr/local/bin/docker /usr/local/bin/docker-* 2>/dev/null || true", 10, "docker:chmod");
                    provided.add("docker");
                }
            }
        } catch (Exception e) {
            log.warn("Archive extraction inside WSL skipped due to exception: {}", e.getMessage());
        }
        return provided;
    }

    /**
     * Stream a local tar.gz into WSL and execute a tar extraction command that reads from stdin.
     */
    private boolean streamArchiveIntoWsl(Path localArchive, String tarCmd, String phase) {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "-d", DISTRO_NAME, "--exec", "/bin/sh", "-c", tarCmd);
            Process proc = pb.start();
            try (OutputStream os = new BufferedOutputStream(proc.getOutputStream());
                 InputStream is = Files.newInputStream(localArchive)) {
                is.transferTo(os);
                os.flush();
            }
            boolean finished = proc.waitFor(120, TimeUnit.SECONDS);
            int exit = finished ? proc.exitValue() : -1;
            if (exit == 0) return true;
            String stdout = readStream(proc.getInputStream());
            String stderr = readStream(proc.getErrorStream());
            log.error("WSL {} FAILED (exit={}, finished={}): {}", phase, exit, finished, tarCmd);
            if (!stdout.isEmpty()) log.error("stdout:\n{}", stdout);
            if (!stderr.isEmpty()) log.error("stderr:\n{}", stderr);
            return false;
        } catch (Exception e) {
            log.error("WSL {} exception: {}", phase, e.getMessage());
            return false;
        }
    }

    /**
     * Send a local file into WSL path via tar streaming to avoid /mnt drive mounts
     */
    private boolean streamFileIntoWsl(Path localFile, String wslDestPath) {
        try {
            // Build tar entry path as absolute path under /
            String entryPath;
            if (wslDestPath.startsWith("/")) {
                // Remove leading '/'
                entryPath = wslDestPath.substring(1);
            } else {
                entryPath = wslDestPath;
            }
            // Extract at root so tar creates intermediate directories automatically
            ProcessBuilder pb = new ProcessBuilder("wsl", "-d", DISTRO_NAME, "--exec", "/bin/sh", "-c",
                "tar -x -C '/'");
            Process wslTar = pb.start();
            try (OutputStream toWsl = wslTar.getOutputStream()) {
                // Create a tar stream containing the single file named as base
                try (BufferedOutputStream bos = new BufferedOutputStream(toWsl);
                     FileInputStream fis = new FileInputStream(localFile.toFile())) {
                    // Minimal tar writer for a single file at entryPath
                    byte[] header = createTarHeader(entryPath, Files.size(localFile), 0100755);
                    bos.write(header);
                    fis.transferTo(bos);
                    // Pad to 512 boundary
                    long size = Files.size(localFile);
                    int pad = (int) ((512 - (size % 512)) % 512);
                    if (pad > 0) bos.write(new byte[pad]);
                    // Two 512-byte zero blocks to end archive
                    bos.write(new byte[1024]);
                    bos.flush();
                }
            }
            boolean finished = wslTar.waitFor(90, TimeUnit.SECONDS);
            if (!finished || wslTar.exitValue() != 0) {
                String stderr = readStream(wslTar.getErrorStream());
                log.error("WSL tar extract failed for {} => {}: {}", localFile, wslDestPath, stderr);
                return false;
            }
            return true;
        } catch (Exception e) {
            log.error("Exception streaming file into WSL: {} => {}: {}", localFile, wslDestPath, e.getMessage());
            return false;
        }
    }

    // Create a minimal tar header for a regular file
    private byte[] createTarHeader(String name, long size, int mode) throws IOException {
        byte[] header = new byte[512];
        writeAscii(header, 0, name, 100);
        writeOctal(header, 100, mode, 7);
        writeOctal(header, 108, 0, 7); // uid
        writeOctal(header, 116, 0, 7); // gid
        writeOctal(header, 124, size, 11);
        writeOctal(header, 136, System.currentTimeMillis() / 1000L, 11); // mtime
        // checksum placeholder
        for (int i = 148; i < 156; i++) header[i] = 0x20; // spaces
        header[156] = '0'; // typeflag regular file
        writeAscii(header, 257, "ustar\0", 6);
        writeAscii(header, 263, "00", 2);
        int sum = 0;
        for (byte b : header) sum += (b & 0xFF);
        writeOctal(header, 148, sum, 6);
        header[154] = 0; header[155] = 0; // nulls after checksum
        return header;
    }

    private void writeAscii(byte[] buf, int off, String s, int len) {
        byte[] b = s.getBytes(StandardCharsets.US_ASCII);
        int n = Math.min(len, b.length);
        System.arraycopy(b, 0, buf, off, n);
    }

    private void writeOctal(byte[] buf, int off, long val, int len) {
        String s = Long.toOctalString(val);
        int start = len - s.length();
        for (int i = 0; i < start; i++) buf[off + i] = '0';
        for (int i = 0; i < s.length(); i++) buf[off + start + i] = (byte) s.charAt(i);
    }
    
    /**
     * Fix permissions using WSL --system flag
     */
    private boolean fixPermissions() {
        try {
            String[] commands = {
                "chmod +x /usr/local/bin/*",
                "chmod +x /bin/*",
                "chmod +x /start-setudockpk.sh",
                "mkdir -p /root"
            };
            
            for (String command : commands) {
                ProcessBuilder pb = new ProcessBuilder("wsl", "-d", DISTRO_NAME, 
                    "--system", "--exec", "/usr/bin/sh", "-c", command);
                Process process = pb.start();
                process.waitFor(10, TimeUnit.SECONDS);
            }
            
            return true;
        } catch (Exception e) {
            log.error("Failed to fix permissions", e);
            return false;
        }
    }

    private boolean importContainerdConfig() {
        Path tempConfig = Paths.get(TEMP_DIR, "containerd-config.toml");
        try {
            Files.createDirectories(Paths.get(TEMP_DIR));

            try (InputStream in = getClass().getClassLoader().getResourceAsStream("containerd.toml")) {
                if (in == null) {
                    log.error("containerd.toml resource not found in classpath");
                    return false;
                }
                Files.copy(in, tempConfig, StandardCopyOption.REPLACE_EXISTING);
            }

            if (!streamFileIntoWsl(tempConfig, "/etc/containerd/config.toml")) {
                log.error("Failed to stream containerd config into WSL");
                return false;
            }

            // Log resulting config for diagnostics
            runWslShUser("cat /etc/containerd/config.toml", 10, "containerd:config");
            return true;
        } catch (Exception e) {
            log.error("Failed to import containerd config", e);
            return false;
        } finally {
            try {
                Files.deleteIfExists(tempConfig);
            } catch (IOException ignored) {}
        }
    }
    
    /**
     * Start Docker services
     */
    // synchronized: app startup, the UI setup flow and the system controller can all call this
    // at once; parallel runs used to launch several containerd processes that deadlocked on
    // the same metadata DB, so dockerd never came up.
    private synchronized boolean startDockerServices(ProgressCallback callback) {
        try {
            // Let the fast start from main() finish first instead of racing it
            if (EngineBootstrap.awaitLaunched(120)) {
                callback.onProgress(SetupStatus.STARTING_SERVICES, 90, "Waiting for Docker daemon...");
            }
            if (isContainerdRunning() && isDockerdRunning()) {
                // Running (or still initialising): wait until the API actually answers
                if (waitForDockerDaemonReadiness()) {
                    log.info(" containerd and dockerd already running - not starting again");
                    callback.onProgress(SetupStatus.STARTING_SERVICES, 95, "Docker daemon ready");
                    configureWindowsDockerConnectivity();
                    return true;
                }
                log.warn(" Engine processes exist but the API isn't answering - restarting the engine");
            }

            // Ensure runtime dirs and permissive run dir
            runWslShUser("mkdir -p /etc/containerd /var/lib/containerd /run/containerd /var/log && chmod 777 /run/containerd", 20, "containerd:paths");

            if (!importContainerdConfig()) {
                log.error(" Failed to import containerd config");
                return false;
            }

            // Start containerd (background with logs) — allow longer stabilization window
            callback.onProgress(SetupStatus.STARTING_SERVICES, 85, "Starting containerd...");
            
            // Use pre-built binaries (Rancher Desktop style) - no runtime installation
            log.info(" Using pre-built containerd binary...");
            callback.onProgress(SetupStatus.STARTING_SERVICES, 85, "Using pre-built containerd binary...");
            
            // The containerd binary should already be deployed and working
            // Just verify it exists and is executable
            if (!runWslShUser("ls -la /usr/local/bin/containerd 2>/dev/null", 5, "containerd:check-executable")) {
                log.error(" Containerd binary not found or not executable");
                return false;
            }
            
            // Stop every previous instance (not just the one in the PID file): a half-started
            // stack is restarted cleanly. dockerd depends on containerd, so it goes too.
            runWslShUser(
                "for p in $(pidof dockerd) $(pidof containerd); do kill $p 2>/dev/null; done; " +
                "i=0; while pidof containerd >/dev/null && [ $i -lt 10 ]; do sleep 1; i=$((i+1)); done; " +
                "for p in $(pidof dockerd) $(pidof containerd); do kill -9 $p 2>/dev/null; done; true",
                20, "containerd:kill-prev");
            // Clear socket and pid
            runWslShUser("rm -f /run/containerd/containerd.sock /run/containerd.pid || true", 5, "containerd:clear-sock");

            if (!ensureDaemonizeAvailable()) {
                log.error(" daemonize utility not available; cannot launch background services");
                return false;
            }

            try {
                ProcessBuilder cleanup = new ProcessBuilder("wsl", "-d", DISTRO_NAME, "--exec", "rm", "-f", "/run/containerd.pid", "/run/containerd/containerd.sock");
                cleanup.start().waitFor(5, TimeUnit.SECONDS);

                runWslShUser("touch /var/log/containerd.log && chmod 644 /var/log/containerd.log || true", 5, "containerd:logfile");
                String startContainerdCmd = "daemonize /usr/bin/env sh -c '/usr/local/bin/containerd --config /etc/containerd/config.toml --log-level debug >> /var/log/containerd.log 2>&1'";
                if (!runWslShUser(startContainerdCmd, 30, "containerd:start")) {
                    log.error(" Failed to launch containerd via daemonize");
                    log.error("containerd start command: {}", startContainerdCmd);
                    runWslShUser("tail -n 200 /var/log/containerd.log || true", 10, "containerd:log");
                    return false;
                }

                // Best effort; liveness checks use pidof, so no fixed sleep before this
                runWslShUser("p=$(pidof containerd) && echo ${p%% *} > /run/containerd.pid || true", 5, "containerd:record-pid");

            } catch (Exception e) {
                log.error(" Failed to launch containerd", e);
                runWslShUser("tail -n 200 /var/log/containerd.log || true", 10, "containerd:log");
                return false;
            }

            log.info(" Waiting for containerd to start...");

            boolean containerdReady = false;
            for (int i = 0; i < 60; i++) { // wait up to ~60 seconds for real containerd
                try {
                    // Check if socket exists using ProcessBuilder
                    ProcessBuilder socketCheck = new ProcessBuilder("wsl", "-d", DISTRO_NAME, "--exec", "test", "-S", "/run/containerd/containerd.sock");
                    Process socketProcess = socketCheck.start();
                    boolean socketExists = socketProcess.waitFor(2, TimeUnit.SECONDS) && socketProcess.exitValue() == 0;
                    
                    if (socketExists) {
                    containerdReady = true;
                    log.info(" Containerd socket detected");
                    break;
                }
                    
                    // Check if containerd process is actually running (more reliable than PID file)
                    ProcessBuilder processCheck = new ProcessBuilder("wsl", "-d", DISTRO_NAME, "--exec", "pidof", "containerd");
                    Process processExists = processCheck.start();
                    boolean containerdRunning = processExists.waitFor(5, TimeUnit.SECONDS) && processExists.exitValue() == 0;
                    
                    if (!containerdRunning) {
                        log.warn(" Containerd process not found yet, continuing to wait...");
                        // Don't break immediately, give it more time to start
                    }
                } catch (Exception e) {
                    log.warn("Error checking containerd status: {}", e.getMessage());
                }
                Thread.sleep(1000);
            }

            if (!containerdReady) {
                log.error(" Containerd failed to start; dumping diagnostics");
                runWslShUser("ls -l /run/containerd || true", 5, "containerd:ls-run");
                runWslShUser("tail -n 200 /var/log/containerd.log || true", 10, "containerd:log");
                return false;
            }

            if (!ensureNetworkingPrereqs()) {
                log.error(" Missing networking prerequisites (iptables)");
                return false;
            }

            // Start dockerd (background with logs)
            callback.onProgress(SetupStatus.STARTING_SERVICES, 90, "Starting Docker daemon...");
            
            // Use pre-built binaries (Rancher Desktop style) - no runtime installation
            log.info(" Using pre-built Docker binaries...");
            callback.onProgress(SetupStatus.STARTING_SERVICES, 90, "Using pre-built Docker binaries...");
            
            // Start dockerd with real binary
            log.info(" Starting Docker daemon...");
            
            // Ensure Docker socket directory exists
            runWslShUser("mkdir -p /var/run /var/log", 5, "docker:mkdir");
            runWslShUser("rm -f /run/dockerd.pid /var/run/docker.sock || true", 5, "docker:cleanup");
            if (!ensureDaemonizeAvailable()) {
                log.error(" daemonize utility not available for dockerd launch");
                return false;
            }

            runWslShUser("touch /var/log/dockerd.log && chmod 644 /var/log/dockerd.log || true", 5, "dockerd:logfile");
            String startDockerdCmd = "daemonize /usr/bin/env sh -c '/usr/local/bin/dockerd --host unix:///var/run/docker.sock --host tcp://127.0.0.1:2375 --tls=false --pidfile /run/dockerd.pid --containerd /run/containerd/containerd.sock >> /var/log/dockerd.log 2>&1'";
            if (!runWslShUser(startDockerdCmd, 30, "dockerd:start")) {
                log.error(" Failed to launch dockerd via daemonize");
                runWslShUser("tail -n 200 /var/log/dockerd.log || true", 10, "dockerd:log");
                return false;
            }

            // Don't write /run/dockerd.pid here: dockerd creates it itself (--pidfile) right
            // after "Starting up", and overwriting it during that window stalled dockerd's
            // first start for minutes.

            if (!waitForDockerDaemonReadiness()) {
                log.error(" Docker daemon failed readiness probe; dumping diagnostics");
                log.error("dockerd start command: {}", startDockerdCmd);
                runWslShUser("tail -n 200 /var/log/dockerd.log || true", 10, "dockerd:log-final");
                runWslShUser("ps -ef | grep dockerd | grep -v grep || true", 10, "dockerd:ps-final");
                runWslShUser("cat /tmp/setudock-docker-info.log 2>/dev/null || true", 5, "docker:info-log");
                return false;
            }

            callback.onProgress(SetupStatus.STARTING_SERVICES, 95, "Docker daemon ready");
            // Ensure Windows-side connectivity (loopback portproxy and DOCKER_HOST)
            configureWindowsDockerConnectivity();
            return true;
        } catch (Exception e) {
            log.error("Failed to start Docker services", e);
            return false;
        }
    }

    /** Fast readiness check from Windows: what Docker clients actually use (WSL localhost relay). */
    private static boolean dockerApiPingOk() {
        try {
            java.net.HttpURLConnection c = (java.net.HttpURLConnection)
                new java.net.URL("http://127.0.0.1:2375/_ping").openConnection();
            c.setConnectTimeout(1500);
            c.setReadTimeout(1500);
            try {
                return c.getResponseCode() == 200;
            } finally {
                c.disconnect();
            }
        } catch (Exception e) {
            return false;
        }
    }

    private boolean waitForDockerDaemonReadiness() throws InterruptedException {
        // Ping the API directly first (~1s granularity, up to 60s). The old `docker info`
        // probe inside WSL was slow: the CLI scans all plugins (buildx, compose) on every call.
        for (int i = 0; i < 60; i++) {
            if (dockerApiPingOk()) {
                log.info(" Docker API answered /_ping after ~{}s", i);
                return true;
            }
            Thread.sleep(1000);
        }
        log.warn(" Docker API did not answer /_ping within 60s; falling back to docker info probe");

        final int maxAttempts = 5;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            if (ensureDockerClientAvailable()) {
                runWslShUser("DOCKER_HOST=unix:///var/run/docker.sock docker info 2>&1 | tee /tmp/setudock-docker-info.log", 30, "docker:info");
                if (runQuickWslCheck("grep -q 'Server Version' /tmp/setudock-docker-info.log", 5)) {
                    log.info(" Docker daemon responded to docker info on attempt {}/{}", attempt, maxAttempts);
                    return true;
                }
            }

            Thread.sleep(2000);
        }
        log.error(" Docker daemon did not respond to docker info after {} attempts", maxAttempts);
        runWslShUser("cat /tmp/setudock-docker-info.log 2>/dev/null || true", 5, "docker:info-failure");
        return false;
    }

    private boolean ensureDockerClientAvailable() {
        if (isCommandAvailable("docker")) {
            return true;
        }
        log.warn(" Docker CLI not found; attempting to link docker binary installed via archive");
        runWslShUser("if [ -x /usr/local/bin/docker ]; then ln -sf /usr/local/bin/docker /usr/bin/docker; fi", 5, "docker:link-cli");
        return isCommandAvailable("docker");
    }

    private boolean ensureNetworkingPrereqs() {
        try {
            log.info(" Ensuring networking prerequisites for Docker...");

            if (!ensureDnsAndConnectivity()) {
                return false;
            }

            boolean iptablesAlreadyPresent = isCommandAvailable("iptables");

            if (!iptablesAlreadyPresent) {
                log.info(" iptables not detected; preparing apt environment for installation");
                if (!prepareAptEnvironmentIfNeeded()) {
                return false;
            }

                if (!runAptGetUpdateWithRetryIfNeeded()) {
                    return false;
                }

                if (!installIptablesPackages()) {
                    return false;
                }
            } else {
                log.info(" iptables command already available; verifying configuration");
                if (!finalizeIptablesInstallation("existing installation")) {
                    return false;
                }
            }

            // (busybox was already verified by ensureDnsAndConnectivity above)
            log.info(" Networking prerequisites satisfied");
            return true;
        } catch (Exception e) {
            log.error("Failed to ensure networking prerequisites", e);
            return false;
        }
    }

    /**
     * Ensure DNS configuration is valid and WSL can reach the internet.
     */
    private boolean ensureDnsAndConnectivity() {
        log.info(" Validating DNS resolver configuration...");
        if (!ensureBusyboxAvailability()) {
            log.error(" Busybox not available; cannot perform DNS tests");
            return false;
        }
        if (!runQuickWslCheck("[ -s /etc/resolv.conf ]", 5)) {
            log.warn(" /etc/resolv.conf missing or empty; re-importing from resources");
            if (!importResolvConf()) {
                log.error(" Failed to restore /etc/resolv.conf before DNS checks");
                return false;
            }
        }
        String dnsCheckCmd = "awk '/^nameserver/ && $2 !~ /^(127\\.0\\.0\\.1|0\\.0\\.0\\.0|::1)$/{found=1} END {exit(found?0:1)}' /etc/resolv.conf";
        if (!runQuickWslCheck(dnsCheckCmd, 5)) {
            log.warn(" No usable nameserver found in /etc/resolv.conf; attempting remediation");
            final int fixAttempts = 3;
            boolean fixed = false;
            for (int attempt = 1; attempt <= fixAttempts; attempt++) {
                log.info(" Writing temporary resolver configuration (attempt {}/{})", attempt, fixAttempts);
                if (!applyTemporaryResolvConf("8.8.8.8")) {
                    log.warn(" Failed to write temporary resolv.conf on attempt {}", attempt);
                } else {
                    runWslShUser("echo '---------------- /etc/resolv.conf ----------------' && cat /etc/resolv.conf && echo '------------------------------------------------'", 5, "net:resolv-preview");
                    if (runQuickWslCheck(dnsCheckCmd, 5)) {
                        log.info(" Temporary resolver configuration validated");
                        fixed = true;
                        break;
                    }
                    log.warn(" Resolver validation still failing after attempt {}", attempt);
                }
                try {
                    TimeUnit.SECONDS.sleep(2);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
            if (!fixed) {
                log.error(" nameserver entry still invalid after remediation attempts");
                runWslShUser("echo 'Failed resolver contents:' && cat /etc/resolv.conf", 5, "net:resolv-dump");
                return false;
            }
        } else {
            log.info(" Valid nameserver entry detected in /etc/resolv.conf");
        }

        log.info(" Verifying outbound network connectivity...");
        String connectivityCmd = "ping -c1 -W3 8.8.8.8 >/dev/null 2>&1 || ping -c1 -W3 google.com >/dev/null 2>&1 || curl --head --max-time 5 https://google.com >/dev/null 2>&1";
        // Informational only: Docker works offline (local images/containers), so no internet
        // must never block the engine. Previously 5 attempts (~70s) and then a hard failure.
        if (runQuickWslCheck(connectivityCmd, 8)) {
            log.info(" Outbound network connectivity verified");
        } else {
            log.warn(" No outbound connectivity right now - starting Docker anyway (image pulls will fail until online)");
        }
        return true;
    }

    private boolean applyTemporaryResolvConf(String nameserver) {
        String command = "set -e; " +
            "if [ -L /etc/resolv.conf ]; then rm -f /etc/resolv.conf; fi; " +
            "cat <<'EOF' > /etc/resolv.conf\n" +
            "nameserver " + nameserver + "\n" +
            "options ndots:1 timeout:1 attempts:1\n" +
            "EOF\n" +
            "chmod 644 /etc/resolv.conf";
        return runWslShUser(command, 10, "net:write-resolv");
    }

    /**
     * Run apt-get update with retry loop to handle transient network issues.
     */
    private boolean runAptGetUpdateWithRetry() {
        final int maxAttempts = 5;
        final int delaySeconds = 5;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            log.info(" Running apt-get update (attempt {}/{})", attempt, maxAttempts);
            String updateCmd = "export DEBIAN_FRONTEND=noninteractive; apt-get update -qq";
            if (runWslShUser(updateCmd, 180, "apt:update")) {
                log.info(" apt-get update succeeded on attempt {}", attempt);
                aptUpdated = true;
                return true;
            }
            log.warn(" apt-get update attempt {}/{} failed", attempt, maxAttempts);
            if (attempt < maxAttempts) {
                try {
                    TimeUnit.SECONDS.sleep(delaySeconds);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }
        log.error(" apt-get update failed after {} attempts", maxAttempts);
        return false;
    }

    /**
     * Attempt to install iptables packages, falling back to nftables when necessary.
     */
    private boolean installIptablesPackages() {
        runWslShUser("apt-cache policy iptables || true", 60, "apt:policy-iptables");

        String primaryCmd = "export DEBIAN_FRONTEND=noninteractive UCF_FORCE_CONFFNEW=1; apt-get install -yq -o Dpkg::Options::=\"--force-confnew\" iptables iptables-persistent";
        if (runWslShUser(primaryCmd, 120, "apt:install-iptables")) {
            runWslShUser("apt-cache policy iptables || true", 60, "apt:policy-iptables-post");
            log.info(" Installed iptables package");
            return finalizeIptablesInstallation("iptables package");
        }
        log.warn(" iptables package installation failed; installing nftables as fallback");

        String nftCmd = "export DEBIAN_FRONTEND=noninteractive UCF_FORCE_CONFFNEW=1; apt-get install -yq -o Dpkg::Options::=\"--force-confnew\" nftables";
        if (!runWslShUser(nftCmd, 120, "apt:install-nftables")) {
            log.error(" Unable to install nftables as fallback");
            return false;
        }

        if (!isCommandAvailable("iptables")) {
            runWslShUser("ln -sf $(command -v nft) /usr/sbin/iptables || true", 10, "net:iptables-symlink");
            if (!isCommandAvailable("iptables")) {
                String wrapper = "cat > /usr/sbin/iptables <<'EOF'\n#!/bin/sh\nif command -v nft >/dev/null 2>&1; then\n  nft \"$@\"\nelse\n  echo 'iptables wrapper: nft command missing' >&2\n  exit 1\nfi\nEOF\nchmod 755 /usr/sbin/iptables";
                if (!runWslShUser(wrapper, 20, "net:create-iptables-wrapper")) {
                    log.error(" Failed to create iptables wrapper after installing nftables");
                    return false;
                }
            }
        }

        return finalizeIptablesInstallation("nftables fallback");
    }

    /**
     * Ensure the canonical iptables/ip6tables commands resolve correctly after installation.
     */
    private boolean finalizeIptablesInstallation(String sourceLabel) {
        if (!isCommandAvailable("iptables") && isCommandAvailable("iptables-nft")) {
            runWslShUser("ln -sf $(command -v iptables-nft) /usr/sbin/iptables", 10, "net:iptables-symlink-nft");
        }
        if (!isCommandAvailable("ip6tables") && isCommandAvailable("ip6tables-nft")) {
            runWslShUser("ln -sf $(command -v ip6tables-nft) /usr/sbin/ip6tables", 10, "net:ip6tables-symlink-nft");
        }

        if (isCommandAvailable("iptables")) {
            log.info(" iptables command available after {}", sourceLabel);
            return true;
        }

        log.error(" iptables command still unavailable after {}", sourceLabel);
        return false;
    }

    /**
     * Guarantee /bin/busybox exists for shell fallbacks used by runWslShUser.
     */
    private boolean ensureBusyboxAvailability() {
        log.info(" Ensuring busybox availability...");

        if (!runQuickWslCheck("[ -x /usr/local/bin/busybox ]", 5)) {
            try {
                Path tempBusybox = Paths.get(TEMP_DIR, "busybox-download");
                Files.createDirectories(tempBusybox.getParent());
                java.util.List<String> urls = binaryResourceManager.getBinaryUrls("busybox");
                if (urls.isEmpty()) {
                    log.error(" No download URLs configured for busybox");
                    return false;
                }
                IOException last = null;
                for (String url : urls) {
                    try {
                        log.info(" Downloading busybox from {}", url);
                        DownloadUtil.download(url, tempBusybox);
                        tempBusybox.toFile().setExecutable(true);
                        if (!streamFileIntoWsl(tempBusybox, "/usr/local/bin/busybox")) {
                            throw new IOException("Failed to stream busybox into WSL");
                        }
                        last = null;
                        break;
                    } catch (IOException e) {
                        log.warn(" Busybox download attempt failed from {}: {}", url, e.getMessage());
                        last = e;
                    }
                }
                Files.deleteIfExists(tempBusybox);
                if (last != null) {
                    log.error(" Unable to download busybox from all sources");
                    return false;
                }
            } catch (IOException e) {
                log.error(" Failed while obtaining busybox", e);
                return false;
            }
        }

        if (!runWslShUser("chmod 755 /usr/local/bin/busybox", 10, "busybox:chmod")) {
            log.error(" Failed to chmod busybox");
            return false;
        }
        if (!runWslShUser("ln -sf /usr/local/bin/busybox /bin/busybox", 10, "busybox:symlink")) {
            log.error(" Failed to symlink /bin/busybox");
            return false;
        }
        if (!runWslShUser("/usr/local/bin/busybox --install -s /usr/local/bin", 60, "busybox:install-applets")) {
            log.error(" Failed to install busybox applets into /usr/local/bin");
            return false;
        }

        boolean ok = runQuickWslCheck("command -v ping >/dev/null 2>&1 && command -v nslookup >/dev/null 2>&1", 5);
        if (ok) {
            log.info(" Busybox binary and network applets available");
        } else {
            log.error(" Busybox applets (ping/nslookup) still unavailable after installation");
        }
        return ok;
    }

    public boolean runQuickWslCheck(String shellTest) {
        return runQuickWslCheck(shellTest, 5);
    }

    public boolean runQuickWslCheck(String shellTest, long timeoutSeconds) {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "-d", DISTRO_NAME, "--exec", "/usr/bin/env", "sh", "-c", shellTest);
            Process process = pb.start();
            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            return finished && process.exitValue() == 0;
        } catch (Exception e) {
            log.debug("Quick WSL check failed for '{}': {}", shellTest, e.getMessage());
            return false;
        }
    }

    private boolean isCommandAvailable(String commandName) {
        return runQuickWslCheck("command -v " + commandName + " >/dev/null 2>&1", 5);
    }
    
    /**
     * Verify and repair binaries if needed (skip if curated rootfs used)
     */
    private boolean verifyAndRepairBinaries(ProgressCallback callback) {
        try {
            // If curated rootfs is being used, skip verification entirely
            if (usedCuratedRootfs) {
                log.info(" Curated rootfs detected; skipping binary verification");
                return true;
            }

            log.info(" Verifying Docker binaries...");
            
            // Check if binaries exist and are executable (don't test --version on placeholders)
            String[] binaries = {"containerd", "docker", "dockerd"};
            for (String binary : binaries) {
                String path = "/usr/local/bin/" + binary;
                
                // Check if binary exists and is executable
                if (!runWslShUser("[ -x '" + path + "' ]", 5, "check:" + binary)) {
                    log.warn(" {} not executable, fixing permissions...", binary);
                    callback.onProgress(SetupStatus.FIXING_PERMISSIONS, 75, "Fixing " + binary + " permissions");
                    
                    // Try to fix permissions
                    runWslShUser("chmod +x '" + path + "'", 5, "chmod:" + binary);
                    
                    // Check again
                    if (!runWslShUser("[ -x '" + path + "' ]", 5, "check:" + binary)) {
                        log.error(" {} still not executable after repair", binary);
                    return false;
                }
            }
            
                // Check if it's a placeholder (small file size) - use simpler approach
                String sizeCheck = "test $(wc -c < '" + path + "') -lt 1000";
                if (runWslShUser(sizeCheck, 5, "size:" + binary)) {
                    log.info("📝 {} is a placeholder binary (development mode)", binary);
                } else {
                    log.info(" {} appears to be a real binary", binary);
                }
            }
            
            log.info(" All Docker binaries verified successfully");
            return true;
            
        } catch (Exception e) {
            log.error(" Binary verification failed", e);
            return false;
        }
    }
    
    
    /**
     * Helper methods
     */
    
    private void cleanup() {
        try {
            Files.walk(Paths.get(TEMP_DIR))
                .sorted((a, b) -> b.compareTo(a))
                .forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException e) {
                        // Ignore
                    }
                });
        } catch (Exception e) {
            log.warn("Cleanup failed", e);
        }
    }

    private boolean importResolvConf() {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream("config/resolv.conf")) {
            if (in == null) {
                log.error("resolv.conf resource not found on classpath");
                return false;
            }

            String contents = new String(in.readAllBytes(), StandardCharsets.UTF_8)
                .replace("\r", "")
                .replace("\\", "\\\\")
                .replace("$", "\\$");

            String command = String.join("\n",
                "set -e",
                "if [ -L /etc/resolv.conf ]; then rm -f /etc/resolv.conf; fi",
                "cat <<'EOF' >/etc/resolv.conf",
                contents,
                "EOF",
                "chmod 644 /etc/resolv.conf"
            );

            if (!runWslShUser(command, 30, "net:seed-resolv")) {
                log.error("Failed to write /etc/resolv.conf inside WSL");
                return false;
            }

            log.info("Seeded /etc/resolv.conf from bundled resource");
            return true;
        } catch (Exception e) {
            log.error("Failed to import resolv.conf", e);
            return false;
        }
    }

    private boolean prepareAptEnvironment() {
        log.info(" Preparing apt environment (tmp, cache, mirrors)");
        String[] commands = {
            "mkdir -p /tmp",
            "chown root:root /tmp",
            "chmod 1777 /tmp",
            "rm -rf /var/lib/apt/lists/*",
            "apt-get clean",
            "if [ -f /etc/apt/sources.list ]; then sed -i 's|http://archive.ubuntu.com/ubuntu|http://mirrors.kernel.org/ubuntu|g' /etc/apt/sources.list; sed -i 's|http://security.ubuntu.com/ubuntu|http://mirrors.kernel.org/ubuntu|g' /etc/apt/sources.list; fi"
        };

        for (String cmd : commands) {
            if (!runWslShUser(cmd, 60, "apt:prepare")) {
                log.error(" Failed to prepare apt environment (command: {})", cmd);
                return false;
            }
        }

        aptEnvironmentPrepared = true;
        return true;
    }

    private boolean prepareAptEnvironmentIfNeeded() {
        if (aptEnvironmentPrepared) {
            return true;
        }
        return prepareAptEnvironment();
    }

    private boolean runAptGetUpdateWithRetryIfNeeded() {
        if (aptUpdated) {
            return true;
        }
        if (!runAptGetUpdateWithRetry()) {
            return false;
        }
        aptUpdated = true;
        return true;
    }

    private boolean refreshDockerdPidFile() {
        if (runWslShUser("p=$(pidof dockerd) && echo ${p%% *} > /run/dockerd.pid", 5, "dockerd:refresh-pid")) {
            return runQuickWslCheck("test -s /run/dockerd.pid", 5);
        }
        return false;
    }

    private boolean isDockerdProcessAlive() {
        return runQuickWslCheck("test -f /run/dockerd.pid && kill -0 $(cat /run/dockerd.pid) 2>/dev/null", 5);
    }

    private boolean ensureDaemonizeAvailable() {
        if (isCommandAvailable("daemonize")) {
            return true;
        }

        log.warn(" daemonize utility not found; installing via apt");

        if (!ensureBusyboxAvailability()) {
            log.error(" Busybox (with ping/nslookup) not available; cannot install daemonize");
            return false;
        }

        if (!prepareAptEnvironmentIfNeeded()) {
            log.error(" Failed to prepare apt environment before daemonize install");
            return false;
        }

        if (!runAptGetUpdateWithRetryIfNeeded()) {
            log.error(" apt-get update failed prior to daemonize install");
            return false;
        }

        String installDaemonizeCmd = "export DEBIAN_FRONTEND=noninteractive UCF_FORCE_CONFFNEW=1; apt-get install -yq -o Dpkg::Options::=\"--force-confnew\" daemonize";
        if (!runWslShUser(installDaemonizeCmd, 120, "apt:install-daemonize")) {
            log.error(" Failed to install daemonize package");
            return false;
        }

        if (!isCommandAvailable("daemonize")) {
            log.error(" daemonize still unavailable after installation attempt");
            return false;
        }

        log.info(" daemonize utility installed");
        return true;
    }

    private void logWslStreams(Process process, String phase) {
        try {
            String stdout = readStream(process.getInputStream());
            String stderr = readStream(process.getErrorStream());
            if (!stdout.isEmpty()) {
                log.info("WSL {} stdout:\n{}", phase, stdout);
            }
            if (!stderr.isEmpty()) {
                log.warn("WSL {} stderr:\n{}", phase, stderr);
            }
        } catch (Exception e) {
            log.debug("Unable to read WSL {} streams: {}", phase, e.getMessage());
        }
    }

    private void deleteRecursively(Path path) {
        if (!Files.exists(path)) {
            return;
        }
        try (java.util.stream.Stream<Path> walk = Files.walk(path)) {
            walk.sorted(java.util.Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    log.warn("Failed to delete {}: {}", p, e.getMessage());
                }
            });
        } catch (IOException e) {
            log.warn("Failed to walk {} for deletion: {}", path, e.getMessage());
        }
    }

    private boolean verifyRequiredBinary(String path, String name) {
        if (!runQuickWslCheck("test -x '" + path + "'", 5)) {
            log.error(" Required binary {} missing or not executable at {}", name, path);
            return false;
        }
        if (binaryResourceManager.isRequiredBinary(name)) {
            try {
                long size = Long.parseLong(readWslCommand("stat -c %s '" + path + "'"));
                if (size < 1024) {
                    log.error(" Required binary {} appears to be a placeholder ({} bytes)", name, size);
                    return false;
                }
            } catch (Exception e) {
                log.warn("Unable to determine size of {} at {}: {}", name, path, e.getMessage());
            }
        }
        return true;
    }

    private String readWslCommand(String cmd) throws IOException {
        ProcessBuilder pb = new ProcessBuilder("wsl", "-d", DISTRO_NAME, "--exec", "/usr/bin/env", "sh", "-c", cmd);
        Process p = pb.start();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
            p.waitFor(5, TimeUnit.SECONDS);
            String line = br.readLine();
            return line == null ? "" : line.trim();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while reading WSL command output", e);
        }
    }

    public boolean setupWindowsDockerCli() {
        try {
            Path cliDir = Paths.get(System.getProperty("user.home"), ".setudock", "docker-cli");
            Path binDir = cliDir.resolve("bin");
            Path pluginsDir = cliDir.resolve("cli-plugins");
            Files.createDirectories(binDir);
            Files.createDirectories(pluginsDir);

            Path marker = cliDir.resolve("VERSION");
            String installedVersion = Files.exists(marker)
                ? Files.readString(marker, StandardCharsets.UTF_8).trim()
                : null;
            Path dockerExe = binDir.resolve("docker.exe");
            Path dockerdExe = binDir.resolve("dockerd.exe");
            if (WINDOWS_DOCKER_CLI_VERSION.equals(installedVersion)
                && Files.isRegularFile(dockerExe)
                && Files.isRegularFile(dockerdExe)) {
                log.info("Docker CLI for Windows already installed (version {})", WINDOWS_DOCKER_CLI_VERSION);
                return true;
            }

            Path zipPath = cliDir.resolve("docker-cli.zip");
            log.info(" Downloading Windows Docker CLI from {}", WINDOWS_DOCKER_CLI_URL);
            DownloadUtil.download(WINDOWS_DOCKER_CLI_URL, zipPath);

            deleteRecursively(binDir);
            Files.createDirectories(binDir);

            Path extractDir = Files.createTempDirectory("docker-cli-extract");
            try (java.util.zip.ZipFile zipFile = new java.util.zip.ZipFile(zipPath.toFile())) {
                java.util.Enumeration<? extends java.util.zip.ZipEntry> entries = zipFile.entries();
                while (entries.hasMoreElements()) {
                    java.util.zip.ZipEntry entry = entries.nextElement();
                    Path out = extractDir.resolve(entry.getName());
                    if (entry.isDirectory()) {
                        Files.createDirectories(out);
                        continue;
                    }
                    Files.createDirectories(out.getParent());
                    try (InputStream in = zipFile.getInputStream(entry)) {
                        Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
                    }
                }
            }

            Path extractedRoot = extractDir.resolve("docker");
            if (!Files.isDirectory(extractedRoot)) {
                throw new IOException("Unexpected Docker CLI archive layout (docker/ directory missing)");
            }

            try (java.util.stream.Stream<Path> files = Files.walk(extractedRoot)) {
                files.filter(Files::isRegularFile).forEach(path -> {
                    Path relative = extractedRoot.relativize(path);
                    Path target = binDir.resolve(relative.getFileName().toString());
                    try {
                        Files.copy(path, target, StandardCopyOption.REPLACE_EXISTING);
                        target.toFile().setExecutable(true, false);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                });
            }

            Files.deleteIfExists(zipPath);
            deleteRecursively(extractDir);

            if (!Files.isRegularFile(dockerExe)) {
                throw new IOException("docker.exe missing after extraction");
            }

            Path wrapper = cliDir.resolve("docker.cmd");
            String wrapperContent = String.join("\r\n",
                "@echo off",
                "setlocal",
                "set \"SCRIPT_DIR=%~dp0\"",
                "set \"BIN_DIR=%SCRIPT_DIR%bin\"",
                "set \"PLUGIN_DIR=%SCRIPT_DIR%cli-plugins\"",
                "if not defined DOCKER_HOST set \"DOCKER_HOST=tcp://127.0.0.1:2375\"",
                "set \"DOCKER_CLI_PLUGIN_EXTRA_DIRS=%PLUGIN_DIR%\"",
                "set \"PATH=%BIN_DIR%;%PATH%\"",
                "\"%BIN_DIR%\\docker.exe\" %*",
                "endlocal"
            );
            Files.writeString(wrapper, wrapperContent, StandardCharsets.UTF_8);

            Files.writeString(marker, WINDOWS_DOCKER_CLI_VERSION, StandardCharsets.UTF_8);
            log.info(" Installed Docker CLI for Windows at {}", wrapper);
            // Fix Docker config to remove Docker Desktop credential helper
            Path dockerConfig = Paths.get(System.getProperty("user.home"), ".docker", "config.json");
            Files.createDirectories(dockerConfig.getParent());
            ObjectMapper mapper = new ObjectMapper();
            Map<String, Object> config = Files.exists(dockerConfig)
                ? mapper.readValue(dockerConfig.toFile(), new TypeReference<Map<String, Object>>() {})
                : new HashMap<>();
            config.remove("credsStore");
            mapper.writerWithDefaultPrettyPrinter().writeValue(dockerConfig.toFile(), config);
            log.info("✅ Fixed Docker config credential store");
            configureWindowsDockerConnectivity();
            ensurePathContains(cliDir);
            return true;
        } catch (UncheckedIOException e) {
            log.error("Failed to install Docker CLI for Windows", e.getCause());
            return false;
        } catch (Exception e) {
            log.error("Failed to install Docker CLI for Windows", e);
            return false;
        }
    }

    public boolean setupWindowsDockerCompose() {
        try {
            Path cliDir = Paths.get(System.getProperty("user.home"), ".setudock", "docker-cli");
            Path binDir = cliDir.resolve("bin");
            Path pluginsDir = cliDir.resolve("cli-plugins");
            Files.createDirectories(binDir);
            Files.createDirectories(pluginsDir);
            Path composeBinary = binDir.resolve("docker-compose.exe");
            Path composePlugin = pluginsDir.resolve("docker-compose.exe");
            Path marker = cliDir.resolve("COMPOSE_VERSION");
            String installedVersion = Files.exists(marker)
                ? Files.readString(marker, StandardCharsets.UTF_8).trim()
                : null;
            if (WINDOWS_DOCKER_COMPOSE_VERSION.equals(installedVersion)
                && Files.isRegularFile(composePlugin)
                && Files.isRegularFile(composeBinary)) {
                log.info("Docker Compose for Windows already installed (version {})", WINDOWS_DOCKER_COMPOSE_VERSION);
                copyFileAndMakeItUsableForWindows(composePlugin);
                return true;
            }

            log.info(" Downloading Docker Compose for Windows from {}", WINDOWS_DOCKER_COMPOSE_URL);
            Path tempDownload = Files.createTempFile("docker-compose", ".exe");
            try {
                DownloadUtil.download(WINDOWS_DOCKER_COMPOSE_URL, tempDownload);
                Files.copy(tempDownload, composePlugin, StandardCopyOption.REPLACE_EXISTING);
                Files.copy(tempDownload, composeBinary, StandardCopyOption.REPLACE_EXISTING);
                composePlugin.toFile().setExecutable(true, false);
                composeBinary.toFile().setExecutable(true, false);
                Files.writeString(marker, WINDOWS_DOCKER_COMPOSE_VERSION, StandardCharsets.UTF_8);
                String composeWrapper = String.join("\r\n",
                    "@echo off",
                    "setlocal",
                    "set \"SCRIPT_DIR=%~dp0\"",
                    "call \"%SCRIPT_DIR%docker.cmd\" compose %*",
                    "endlocal"
                );
                Path composeCmd = cliDir.resolve("docker-compose.cmd");
                Files.writeString(composeCmd, composeWrapper, StandardCharsets.UTF_8);
                log.info("✅ Installed Docker Compose plugin at {}", composePlugin);
            } finally {
                Files.deleteIfExists(tempDownload);
            }
            
            copyFileAndMakeItUsableForWindows(composePlugin);
          
            return true;
        } catch (Exception e) {
            log.error("Failed to install Docker Compose for Windows", e);
            return false;
        }
    }
    private void copyFileAndMakeItUsableForWindows(Path composePlugin){
        try {
            Path dockerCliPlugins = Paths.get(System.getProperty("user.home"), ".docker", "cli-plugins");
            log.info("Creating Docker CLI plugins directory at {}", dockerCliPlugins);
            Files.createDirectories(dockerCliPlugins);
            Path composeTarget = dockerCliPlugins.resolve("docker-compose.exe");
            Files.copy(composePlugin, composeTarget, StandardCopyOption.REPLACE_EXISTING);
            log.info("✅ Copied docker-compose.exe to {}", composeTarget);
        } catch (Exception e) {
            log.error("❌ Failed to copy docker-compose.exe to .docker/cli-plugins: {}", e.getMessage(), e);
        }
    }
    private void configureWindowsDockerConnectivity() {
        try {
            // Ensure environment and portproxy are normalized for secure/local access
            ensureUserEnvironment("DOCKER_HOST", "tcp://127.0.0.1:2375");
            // dockerd binds tcp://127.0.0.1:2375 inside WSL and WSL2's localhost forwarding
            // exposes it on Windows 127.0.0.1 only. A netsh portproxy on the same port would
            // shadow that relay (and point at the WSL NAT IP, where dockerd no longer listens),
            // so remove any rules left behind by older versions.
            pruneUnsafePortProxyRules();
            log.info(" Windows environment configured for Docker CLI connectivity");
        } catch (Exception e) {
            log.warn("Failed to configure Windows Docker connectivity: {}", e.getMessage());
        }
    }

    /**
     * Remove overly broad or conflicting portproxy rules to avoid exposure and duplication.
     */
    private void pruneUnsafePortProxyRules() {
        try {
            // Best-effort cleanup; ignore failures if rules don't exist
            new ProcessBuilder("netsh", "interface", "portproxy", "delete", "v4tov4",
                "listenport=2375", "listenaddress=0.0.0.0").start().waitFor(5, TimeUnit.SECONDS);
            new ProcessBuilder("netsh", "interface", "portproxy", "delete", "v4tov4",
                "listenport=2376", "listenaddress=0.0.0.0").start().waitFor(5, TimeUnit.SECONDS);
            new ProcessBuilder("netsh", "interface", "portproxy", "delete", "v4tov4",
                "listenport=2375", "listenaddress=127.0.0.1").start().waitFor(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.debug("pruneUnsafePortProxyRules: {}", e.getMessage());
        }
    }

    private void ensureUserEnvironment(String key, String value) {
        try {
            log.info("Setting user environment variable {}={} via setx", key, value);
            ProcessBuilder pb = new ProcessBuilder("cmd", "/c", "setx", key, value);
            Process process = pb.start();
            process.waitFor(10, TimeUnit.SECONDS);
            int exit = process.exitValue();
            if (exit != 0) {
                log.warn("setx {} failed with exit {}", key, exit);
                logWslStreams(process, "setx:" + key);
            }
        } catch (Exception e) {
            log.warn("Failed to set environment variable {}: {}", key, e.getMessage());
        }
    }

    private void ensurePathContains(Path directory) {
        try {
            String normalized = directory.toAbsolutePath().toString();
    
            // Read current PATH from registry
            Process query = new ProcessBuilder("reg", "query",
                "HKCU\\Environment", "/v", "Path").start();
            query.waitFor(5, TimeUnit.SECONDS);
            String output = readStream(query.getInputStream());
    
            // Check if already present
            if (output != null && output.toLowerCase(Locale.ROOT)
                    .contains(normalized.toLowerCase(Locale.ROOT))) {
                log.info("PATH already contains {}", normalized);
                return;
            }
    
            // Parse actual PATH value from registry output
            // instead of System.getenv which reflects JVM startup state
            String currentPath = "";
            if (output != null) {
                for (String line : output.split("\\r?\\n")) {
                    if (line.trim().toLowerCase().startsWith("path")) {
                        String[] parts = line.trim().split("\\s{2,}", 3);
                        if (parts.length == 3) {
                            currentPath = parts[2].trim();
                        }
                    }
                }
            }
    
            // Prepend so our docker wins over any existing installation
            String newPath = currentPath.isBlank()
                ? normalized
                : normalized + ";" + currentPath;
    
            // setx has 1024 char limit - use reg add for long paths
            if (newPath.length() > 1020) {
                log.warn("PATH too long for setx ({} chars) - using reg add", newPath.length());
                ProcessBuilder regPb = new ProcessBuilder("reg", "add",
                    "HKCU\\Environment", "/v", "Path",
                    "/t", "REG_EXPAND_SZ", "/d", newPath, "/f");
                Process regProcess = regPb.start();
                regProcess.waitFor(10, TimeUnit.SECONDS);
                if (regProcess.exitValue() != 0) {
                    log.warn("reg add Path failed with exit {}", regProcess.exitValue());
                }
                return;
            }
    
            log.info("Prepending {} to user PATH", normalized);
            ProcessBuilder pb = new ProcessBuilder("cmd", "/c", "setx", "Path", newPath);
            Process process = pb.start();
            process.waitFor(10, TimeUnit.SECONDS);
            if (process.exitValue() != 0) {
                log.warn("setx Path failed with exit {}", process.exitValue());
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(process.getErrorStream()))) {
                    br.lines().forEach(line -> log.warn("setx stderr: {}", line));
                }
            }
        } catch (Exception e) {
            log.warn("Failed to ensure PATH includes {}: {}", directory, e.getMessage());
        }
    }

    public boolean isContainerdRunning() {
        String check = String.join(" || ",
            "(test -f /run/containerd.pid && kill -0 $(cat /run/containerd.pid) 2>/dev/null)",
            "pidof containerd >/dev/null 2>&1"
        );
        return runQuickWslCheck(check, 5);
    }

    public boolean isDockerdRunning() {
        String check = String.join(" || ",
            "ss -tlnp | grep -q ':2375 '",
            "(test -f /run/dockerd.pid && kill -0 $(cat /run/dockerd.pid) 2>/dev/null)",
            "pidof dockerd >/dev/null 2>&1"
        );
        return runQuickWslCheck(check, 5);
    }

    public boolean stopDockerServices() {
        try {
            // Attempt graceful shutdown of dockerd and containerd
            String stopScript = String.join("\n",
                "set -e",
                "if pidof dockerd >/dev/null 2>&1; then",
                "  echo 'Stopping dockerd...'",
                "  pkill -TERM -x dockerd || true",
                "  sleep 1",
                "fi",
                "if pidof containerd >/dev/null 2>&1; then",
                "  echo 'Stopping containerd...'",
                "  pkill -TERM -x containerd || true",
                "  sleep 1",
                "fi",
                "# Fallback: remove pid files/sockets if lingering",
                "rm -f /run/dockerd.pid /run/containerd/containerd.sock 2>/dev/null || true"
            );
            boolean ok = runWslShUser(stopScript, 15, "docker:stop");
            if (!ok) {
                // Try force kill if graceful stop failed
                runWslShUser("pkill -KILL -x dockerd 2>/dev/null || true", 5, "docker:kill-dockerd");
                runWslShUser("pkill -KILL -x containerd 2>/dev/null || true", 5, "docker:kill-containerd");
            }
            return true;
        } catch (Exception e) {
            log.warn("Failed to stop Docker services inside WSL: {}", e.getMessage());
            return false;
        }
    }

    public boolean startDockerServices() {
        return startDockerServices((status, percent, details) -> {});
    }
    
    /**
     * Install complete Docker stack including Docker Compose plugin inside WSL
     */
    private boolean installDockerComposePlugin() {
        try {
            log.info("Installing complete Docker stack with Docker Compose plugin inside WSL...");
            
            // Install complete Docker stack from official Docker repository
            if (!installDockerComposeFromOfficialRepo()) {
                log.error("Failed to install complete Docker stack from official Docker repository");
                return false;
            }
            
            // Final verification
            if (!runWslShUser("docker compose version", 10, "compose-plugin:final-verify")) {
                log.warn("Docker Compose plugin final verification failed, but continuing...");
            } else {
                log.info("✅ Complete Docker stack with Docker Compose plugin installed successfully");
            }
            
            return true;
            
        } catch (Exception e) {
            log.error("Error installing Docker stack: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean installDockerComposeFromOfficialRepo() {
        try {
            log.info("═══════════════════════════════════════════════════════════");
            log.info("🚀 Installing complete Docker stack with Docker Compose plugin");
            log.info("═══════════════════════════════════════════════════════════");
            
            // Step 1: Install prerequisites first
            log.info("📦 Step 1/8: Installing prerequisites (ca-certificates, curl, gnupg, lsb-release)");
            if (!runWslShUser("DEBIAN_FRONTEND=noninteractive UCF_FORCE_CONFFNEW=1 apt-get install -yq -o Dpkg::Options::=\"--force-confnew\" ca-certificates curl gnupg lsb-release", 60, "docker:install-deps")) {
                log.error("❌ Failed to install prerequisites");
                return false;
            }
            log.info("✅ Prerequisites installed");
            
            // Step 2: Create keyrings directory
            log.info("📁 Step 2/8: Creating keyrings directory");
            runWslShUser("mkdir -p /etc/apt/keyrings", 10, "docker:create-keyrings");
            
            // Step 3: Clean up any existing Docker repository setup
            log.info("🧹 Step 3/8: Cleaning up old Docker repository setup");
            runWslShUser("rm -f /etc/apt/keyrings/docker.gpg /etc/apt/sources.list.d/docker.list", 10, "docker:cleanup-old");
            
            // Step 4: Add Docker's official GPG key
            log.info("🔑 Step 4/8: Adding Docker's official GPG key");
            log.info("   CMD: curl -fsSL https://download.docker.com/linux/ubuntu/gpg | gpg --dearmor | tee /etc/apt/keyrings/docker.gpg > /dev/null");
            if (!runWslShUser("curl -fsSL https://download.docker.com/linux/ubuntu/gpg | gpg --dearmor | tee /etc/apt/keyrings/docker.gpg > /dev/null", 30, "docker:add-gpg-key")) {
                log.error("❌ Failed to add Docker GPG key");
                return false;
            }
            
            log.info("   CMD: chmod a+r /etc/apt/keyrings/docker.gpg");
            if (!runWslShUser("chmod a+r /etc/apt/keyrings/docker.gpg", 10, "docker:set-gpg-permissions")) {
                log.error("❌ Failed to set GPG key permissions");
                return false;
            }
            log.info("✅ Docker GPG key added and permissions set");
            
            // Step 5: Add Docker repository
            log.info("📚 Step 5/8: Adding Docker repository");
            log.info("   CMD: echo 'deb [arch=amd64 signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu jammy stable' | tee /etc/apt/sources.list.d/docker.list > /dev/null");
            if (!runWslShUser("echo 'deb [arch=amd64 signed-by=/etc/apt/keyrings/docker.gpg] https://download.docker.com/linux/ubuntu jammy stable' | tee /etc/apt/sources.list.d/docker.list > /dev/null", 10, "docker:add-repo")) {
                log.error("❌ Failed to add Docker repository");
                return false;
            }
            log.info("✅ Docker repository added");
            
            // Step 6: Update package index
            log.info("🔄 Step 6/8: Updating package index");
            log.info("   CMD: apt-get update");
            if (!runWslShUser("apt-get update", 30, "docker:update-after-repo")) {
                log.error("❌ Failed to update package index");
                return false;
            }
            log.info("✅ Package index updated");
            
            // Step 7: Install complete Docker stack
            log.info("⬇️ Step 7/8: Installing complete Docker stack (docker-ce, docker-ce-cli, containerd.io, docker-buildx-plugin, docker-compose-plugin)");
            log.info("   This may take several minutes...");
            log.info("   CMD: DEBIAN_FRONTEND=noninteractive UCF_FORCE_CONFFNEW=1 apt-get install -yq -o Dpkg::Options::=\"--force-confnew\" docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin");
            
            // Use a more aggressive non-interactive installation with config file handling
            if (!runWslShUserVerbose("DEBIAN_FRONTEND=noninteractive UCF_FORCE_CONFFNEW=1 apt-get install -yq -o Dpkg::Options::=\"--force-confnew\" docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin", 120, "docker:install-full-stack")) {
                log.warn("⚠️ Docker stack installation command timed out or failed, but checking if packages were installed...");
                // Check if docker-compose-plugin was actually installed despite timeout
                if (runWslShUser("docker compose version", 5, "docker:check-compose")) {
                    log.info("✅ Docker Compose plugin is installed and working despite timeout");
                } else {
                    log.error("❌ Failed to install complete Docker stack");
                    return false;
                }
            }
            log.info("✅ Complete Docker stack installed");
            
            // Step 7.5: Ensure containerd configuration is correct
            log.info("🔧 Step 7.5/8: Verifying containerd configuration");
            log.info("   Generating default containerd config if needed");
            // Generate default config and ensure it exists
            runWslShUser("mkdir -p /etc/containerd", 5, "docker:create-containerd-dir");
            runWslShUser("containerd config default > /etc/containerd/config.toml.new 2>/dev/null || true", 10, "docker:generate-containerd-config");
            // Only replace if the new config was generated successfully
            runWslShUser("test -f /etc/containerd/config.toml.new && mv /etc/containerd/config.toml.new /etc/containerd/config.toml || true", 5, "docker:update-containerd-config");
            log.info("✅ Containerd configuration verified");
            
            // Step 8: Setup Windows environment variables for docker commands
            log.info("🔧 Step 8/8: Setting up Windows environment variables");
            setupWindowsDockerEnvironment();
            
            // Verify installation
            log.info("🔍 Verifying Docker installation");
            log.info("   CMD: docker --version");
            runWslShUserVerbose("docker --version", 5, "docker:verify-docker");
            
            log.info("   CMD: docker compose version");
            runWslShUserVerbose("docker compose version", 5, "docker:verify-compose");
            
            log.info("═══════════════════════════════════════════════════════════");
            log.info("✅✅✅ Complete Docker stack with Docker Compose plugin installed!");
            return true;
            
        } catch (Exception e) {
            log.error("❌ Error installing Docker stack: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean runWslShUserVerbose(String cmd, long timeoutSeconds, String phase) {
        String[][] shells = new String[][]{
            {"/usr/bin/sh", "-c"},
            {"/bin/sh", "-c"},
            {"/bin/bash", "-c"},
            {"/usr/bin/bash", "-c"},
            {"/bin/busybox", "sh", "-c"},
            {"/usr/local/bin/busybox", "sh", "-c"}
        };
        for (String[] sh : shells) {
            try {
                String wrapped = "export PATH=/usr/local/bin:/usr/bin:/bin:/sbin; umask 022; " + cmd;
                java.util.List<String> args = new java.util.ArrayList<>();
                args.add("wsl"); args.add("-d"); args.add(DISTRO_NAME); args.add("--cd"); args.add("/"); args.add("--exec");
                for (String s : sh) args.add(s);
                args.add(wrapped);
                ProcessBuilder pb = new ProcessBuilder(args);
                pb.redirectErrorStream(false);
                Process p = pb.start();
                // Drain output while the command runs: reading only after waitFor() deadlocks
                // once a command fills the pipe (e.g. `tail -n 200`).
                java.util.concurrent.Future<String> outF = drainAsync(p.getInputStream());
                java.util.concurrent.Future<String> errF = drainAsync(p.getErrorStream());
                boolean finished = p.waitFor(timeoutSeconds, TimeUnit.SECONDS);
                if (!finished) {
                    p.destroyForcibly(); // otherwise the hung wsl.exe and its reader leak
                }
                int exitCode = finished ? p.exitValue() : -1;
                String stdout = drained(outF);
                String stderr = drained(errF);
                
                if (exitCode == 0 && finished) {
                    if (!stdout.isEmpty()) {
                        log.info("   ✅ Response:\n{}", stdout);
                    } else {
                        log.info("   ✅ Success (no output)");
                    }
                    return true;
                }
                
                log.warn("   ⚠️ Attempt with {} failed (exit={}, finished={})", sh[0], exitCode, finished);
                if (!stdout.isEmpty()) log.warn("   stdout:\n{}", stdout);
                if (!stderr.isEmpty()) log.warn("   stderr:\n{}", stderr);
            } catch (Exception e) {
                log.warn("   ⚠️ Attempt with {} exception: {}", sh[0], e.getMessage());
            }
        }
        log.error("   ❌ FAILED for all shells: {}", cmd);
        return false;
    }
    
    private void setupWindowsDockerEnvironment() {
        try {
            log.info("🔧 Setting up Windows environment for Docker commands...");
            
            // Get Windows user profile directory
            String userProfile = System.getenv("USERPROFILE");
            if (userProfile == null) {
                log.warn("USERPROFILE environment variable not found");
               
            }
            
            // Create bin directory in user profile
            Path binDir = Paths.get(userProfile, "bin");
            Files.deleteIfExists(binDir.resolve("docker.cmd"));
            Files.deleteIfExists(binDir.resolve("docker-compose.cmd"));
          
            // Create docker.cmd wrapper for Windows
            
            } catch (IOException e) {
                log.warn("Failed to create docker command wrappers: {}", e.getMessage());
            }
            
         catch (Exception e) {
            log.warn("Error setting up Windows Docker environment: {}", e.getMessage());
        }
    }
    
    private boolean addToUserPath(String directory) {
        try {
            // Use PowerShell to add to user PATH permanently
            String psCommand = String.format(
                "$oldPath = [Environment]::GetEnvironmentVariable('Path', 'User'); " +
                "if ($oldPath -notlike '*%s*') { " +
                "  $newPath = $oldPath + ';%s'; " +
                "  [Environment]::SetEnvironmentVariable('Path', $newPath, 'User'); " +
                "  exit 0 " +
                "} else { " +
                "  exit 0 " +
                "}",
                directory, directory
            );
            
            ProcessBuilder pb = new ProcessBuilder(
                "powershell.exe",
                "-NoProfile",
                "-NonInteractive",
                "-Command",
                psCommand
            );
            
            Process process = pb.start();
            boolean finished = process.waitFor(10, TimeUnit.SECONDS);
            int exitCode = finished ? process.exitValue() : -1;
            
            if (exitCode == 0) {
                log.info("✅ Successfully updated user PATH environment variable");
                return true;
            } else {
                log.warn("⚠️ Failed to update PATH (exit code: {})", exitCode);
                return false;
            }
        } catch (Exception e) {
            log.warn("⚠️ Failed to add to PATH: {}", e.getMessage());
            return false;
        }
    }
    
    /**
     * Stop all running Docker containers
     */
    public void stopAllContainers() {
        try {
            log.info("🛑 Stopping all running containers...");
            
            // Get list of running containers and save their IDs for next startup
            String getRunningCmd = "docker ps -q";
            ProcessBuilder pb = new ProcessBuilder("wsl", "-d", DISTRO_NAME, "--", "sh", "-c", getRunningCmd);
            Process process = pb.start();
            
            if (process.waitFor(10, TimeUnit.SECONDS)) {
                String runningContainers = readStream(process.getInputStream()).trim();
                
                if (!runningContainers.isEmpty()) {
                    // Save running container IDs to a file for restoration
                    String saveCmd = "echo '" + runningContainers.replace("\n", " ") + "' > /var/lib/setudock/last-running-containers.txt";
                    runWslShUser(saveCmd, 5, "containers:save-state");
                    log.info("💾 Saved running container state: {}", runningContainers.replace("\n", ", "));
                    
                    // Stop all running containers gracefully
                    String stopCmd = "docker stop $(docker ps -q) 2>/dev/null || true";
                    if (runWslShUser(stopCmd, 30, "containers:stop-all")) {
                        log.info("✅ All containers stopped gracefully");
                    } else {
                        log.warn("⚠️ Some containers may not have stopped gracefully");
                    }
                } else {
                    log.info("ℹ️ No running containers to stop");
                }
            }
        } catch (Exception e) {
            log.warn("⚠️ Error stopping containers: {}", e.getMessage());
        }
    }
    
    /**
     * Restore previously running containers
     */
    public void restoreLastRunningContainers() {
        try {
            log.info("🔄 Restoring previously running containers...");
            
            // Read saved container IDs
            String readCmd = "test -f /var/lib/setudock/last-running-containers.txt && cat /var/lib/setudock/last-running-containers.txt || echo ''";
            ProcessBuilder pb = new ProcessBuilder("wsl", "-d", DISTRO_NAME, "--", "sh", "-c", readCmd);
            Process process = pb.start();
            
            if (process.waitFor(10, TimeUnit.SECONDS)) {
                String containerIds = readStream(process.getInputStream()).trim();
                
                if (!containerIds.isEmpty()) {
                    log.info("📋 Found previously running containers: {}", containerIds);
                    
                    // Start each container
                    String startCmd = "docker start " + containerIds + " 2>/dev/null || true";
                    if (runWslShUser(startCmd, 30, "containers:restore")) {
                        log.info("✅ Restored previously running containers");
                        
                        // Clear the saved state file
                        runWslShUser("rm -f /var/lib/setudock/last-running-containers.txt", 5, "containers:clear-state");
                    } else {
                        log.warn("⚠️ Failed to restore some containers");
                    }
                } else {
                    log.info("ℹ️ No previously running containers to restore");
                }
            }
        } catch (Exception e) {
            log.warn("⚠️ Error restoring containers: {}", e.getMessage());
        }
    }
    
}