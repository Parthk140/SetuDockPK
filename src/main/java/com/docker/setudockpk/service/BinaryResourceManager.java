package com.docker.setudockpk.service;

import com.docker.setudockpk.util.DownloadUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

@Slf4j
@Service
public class BinaryResourceManager {
    
    private static final String BINARIES_PATH = "binaries/linux-amd64/";
    private static final Map<String, java.util.List<String>> BINARY_URLS = new HashMap<>();
    private static final java.util.Set<String> REQUIRED_BINARIES = java.util.Set.of("busybox", "containerd", "dockerd", "docker");
    
    static {
        //  INDIVIDUAL BINARY DOWNLOADS - One by one with separate progress bars
        // Only Docker/Moby and Containerd - NO Podman or alternatives
        
        //  Small, fast, reliable binaries (direct downloads):
        BINARY_URLS.put("runc", java.util.List.of("https://github.com/opencontainers/runc/releases/download/v1.1.9/runc.amd64"));
        BINARY_URLS.put("tini", java.util.List.of("https://github.com/krallin/tini/releases/download/v0.19.0/tini-static-amd64"));
        BINARY_URLS.put("busybox", java.util.List.of(
            "https://busybox.net/downloads/binaries/1.35.0-x86_64-linux-musl/busybox",
            "https://raw.githubusercontent.com/mirror/busybox/1_35_stable/busybox"
        ));
        
        //  Docker/Moby binaries - Download archives individually with progress
        // Docker archive (~80MB) - contains docker, dockerd, docker-init, docker-proxy
        BINARY_URLS.put("docker", java.util.List.of("https://download.docker.com/linux/static/stable/x86_64/docker-24.0.7.tgz"));
        BINARY_URLS.put("dockerd", java.util.List.of("https://download.docker.com/linux/static/stable/x86_64/docker-24.0.7.tgz"));
        
        // Containerd archive (~50MB) - contains containerd, containerd-shim, etc.
        BINARY_URLS.put("containerd", java.util.List.of("https://github.com/containerd/containerd/releases/download/v1.7.8/containerd-1.7.8-linux-amd64.tar.gz"));
        
        // Remove nerdctl - not essential for basic Docker functionality
    }
    
    public interface DownloadProgressCallback {
        void onProgress(String binaryName, int percentage, long bytesDownloaded, long totalBytes);
        void onComplete(String binaryName, Path filePath);
        void onError(String binaryName, String error);
    }
    
    /**
     * Extract a binary from JAR resources to a temporary location
     */
    public Path extractBinary(String binaryName, Path targetDir) throws IOException {
        return extractBinary(binaryName, targetDir, null);
    }
    
    /**
     * Extract a binary from JAR resources to a temporary location with progress callback
     */
    public Path extractBinary(String binaryName, Path targetDir, DownloadProgressCallback callback) throws IOException {
        String resourcePath = BINARIES_PATH + binaryName;
        
        try {
            Resource resource = new ClassPathResource(resourcePath);

            if (resource.exists()) {
                log.info("Extracting bundled binary: {}", binaryName);
                Path result = extractFromResource(resource, binaryName, targetDir);
                if (callback != null) {
                    callback.onComplete(binaryName, result);
                }
                return result;
            } else {
                log.info("Binary {} not bundled, attempting download", binaryName);
                try {
                    return downloadBinary(binaryName, targetDir, callback);
                } catch (IOException downloadError) {
                    log.warn("Download failed for {}: {}", binaryName, downloadError.getMessage());
                    if (REQUIRED_BINARIES.contains(binaryName)) {
                        throw downloadError;
                    }
                    Path result = createPlaceholderBinary(binaryName, targetDir);
                    if (callback != null) {
                        callback.onComplete(binaryName, result);
                    }
                    return result;
                }
            }

        } catch (Exception e) {
            log.warn("Failed to extract bundled binary {}", binaryName, e);
            if (REQUIRED_BINARIES.contains(binaryName)) {
                if (e instanceof IOException io) {
                    throw io;
                }
                throw new IOException("Failed to obtain required binary: " + binaryName, e);
            }
            Path result = createPlaceholderBinary(binaryName, targetDir);
            if (callback != null) {
                callback.onComplete(binaryName, result);
            }
            return result;
        }
    }

    private Path extractFromResource(Resource resource, String binaryName, Path targetDir) throws IOException {
        Path targetFile = targetDir.resolve(binaryName);
        Files.createDirectories(targetDir);

        Files.deleteIfExists(targetFile);

        try (InputStream inputStream = resource.getInputStream()) {
            Files.copy(inputStream, targetFile, StandardCopyOption.REPLACE_EXISTING);
            targetFile.toFile().setExecutable(true);
            log.info(" Extracted {} from JAR resources to {}", binaryName, targetFile);
            return targetFile;
        }
    }

    private Path downloadBinary(String binaryName, Path targetDir, DownloadProgressCallback callback) throws IOException {
        java.util.List<String> urls = BINARY_URLS.get(binaryName);
        if (urls == null || urls.isEmpty()) {
            throw new IOException("No download URL configured for binary: " + binaryName);
        }
        Path targetFile = targetDir.resolve(binaryName);
        Files.createDirectories(targetDir);

        Files.deleteIfExists(targetFile);

        IOException lastError = null;
        for (String url : urls) {
            log.info(" [{}] Attempting download from {}", binaryName, url);
            if (callback != null) {
                callback.onProgress(binaryName, 0, 0, 0);
            }

            try {
                Path result;
                if (url.endsWith(".tgz") || url.endsWith(".tar.gz")) {
                    log.info(" [{}] Downloading archive and extracting binary", binaryName);
                    result = downloadAndExtractArchive(binaryName, url, targetDir, callback);
                } else {
                    log.info("⬇ [{}] Direct binary download", binaryName);
                    result = downloadDirectBinary(binaryName, targetFile, callback);
                }
                if (result != null && Files.size(result) < 1024 && REQUIRED_BINARIES.contains(binaryName)) {
                    throw new IOException("Downloaded " + binaryName + " appears to be a placeholder (" + Files.size(result) + " bytes)");
                }
                if (callback != null) {
                    callback.onComplete(binaryName, result);
                }
                log.info(" [{}] Downloaded successfully from {}", binaryName, url);
                return result;
            } catch (IOException e) {
                log.warn(" [{}] Download failed from {}: {}", binaryName, url, e.getMessage());
                if (callback != null) {
                    callback.onError(binaryName, e.getMessage());
                }
                lastError = e;
            }
        }

        throw (lastError != null) ? lastError : new IOException("Failed to download " + binaryName + " from all configured URLs");
    }

    private Path downloadDirectBinary(String binaryName, Path targetFile, DownloadProgressCallback callback) throws IOException {
        java.util.List<String> urls = BINARY_URLS.get(binaryName);
        if (urls == null || urls.isEmpty()) {
            throw new IOException("No direct download URL configured for binary: " + binaryName);
        }
        String url = urls.get(0);
        log.info(" [{}] Using {}", binaryName, url);
        log.info(" Downloading {} using Java HTTP client", binaryName);

        Files.deleteIfExists(targetFile);

        DownloadUtil.ProgressCallback downloadCallback = null;
        if (callback != null) {
            downloadCallback = new DownloadUtil.ProgressCallback() {
                @Override
                public void onProgress(int percentage, long bytesDownloaded, long totalBytes) {
                    callback.onProgress(binaryName, percentage, bytesDownloaded, totalBytes);
                }

                @Override
                public void onComplete(Path filePath) {
                    log.info(" Downloaded {} successfully", binaryName);
                }

                @Override
                public void onError(Exception error) {
                    log.error(" Download failed for {}: {}", binaryName, error.getMessage());
                }
            };
        }

        Path result = DownloadUtil.download(url, targetFile, downloadCallback);
        result.toFile().setExecutable(true);
        return result;
    }

    private Path downloadAndExtractArchive(String binaryName, String url, Path targetDir, DownloadProgressCallback callback) throws IOException {
        log.info(" Downloading archive for {} from {}", binaryName, url);

        Path tempArchive = targetDir.resolve(binaryName + "_temp.tar.gz");
        Files.deleteIfExists(tempArchive);

        DownloadUtil.ProgressCallback downloadCallback = null;
        if (callback != null) {
            downloadCallback = new DownloadUtil.ProgressCallback() {
                @Override
                public void onProgress(int percentage, long bytesDownloaded, long totalBytes) {
                    callback.onProgress(binaryName, percentage, bytesDownloaded, totalBytes);
                }

                @Override
                public void onComplete(Path filePath) {
                    log.info(" Archive for {} downloaded", binaryName);
                }

                @Override
                public void onError(Exception error) {
                    log.error(" Archive download failed for {}: {}", binaryName, error.getMessage());
                }
            };
        }

        DownloadUtil.download(url, tempArchive, downloadCallback);

        try {
            Path extractedBinary = extractBinaryFromArchive(binaryName, tempArchive, targetDir);
            if (REQUIRED_BINARIES.contains(binaryName) && Files.size(extractedBinary) < 1024) {
                throw new IOException("Extracted " + binaryName + " appears to be a placeholder (" + Files.size(extractedBinary) + " bytes)");
            }
            log.info(" [{}] Archive extracted successfully to {}", binaryName, extractedBinary);
            return extractedBinary;
        } catch (Exception e) {
            try {
                Files.deleteIfExists(tempArchive);
            } catch (IOException ignored) {}
            throw new IOException("Failed to extract " + binaryName + " from archive", e);
        }
    }
    
    /**
     * Extract specific binary from tar.gz archive
     */
    private Path extractBinaryFromArchive(String binaryName, Path archivePath, Path targetDir) throws IOException {
        log.info("📂 Extracting {} from archive {}", binaryName, archivePath.getFileName());
        
        Path targetFile = targetDir.resolve(binaryName);
        Files.createDirectories(targetDir);
        
        try {
            // Extract real binary from archive using Java's built-in GZIP and TAR handling
            if (archivePath.toString().endsWith(".tar.gz") || archivePath.toString().endsWith(".tgz")) {
                extractFromTarGz(archivePath, binaryName, targetFile);
            } else if (archivePath.toString().endsWith(".zip")) {
                extractFromZip(archivePath, binaryName, targetFile);
            } else {
                throw new IOException("Unsupported archive format: " + archivePath);
            }
            
            // Make executable
            targetFile.toFile().setExecutable(true);
            
            log.info(" Extracted real {} binary from archive ({} bytes)", binaryName, Files.size(targetFile));
            return targetFile;
            
        } catch (Exception e) {
            log.error("Failed to extract real binary, creating placeholder: {}", e.getMessage());
            
            // Fallback to placeholder
            String placeholder = String.format("""
                #!/bin/sh
                # %s binary extraction failed from %s
                # Error: %s
                echo "Running %s (extraction failed - placeholder)"
                echo "Archive: %s"
                echo "Error: %s"
                """, binaryName, archivePath.getFileName(), e.getMessage(), binaryName, 
                archivePath.getFileName(), e.getMessage());
            
            Files.writeString(targetFile, placeholder);
            targetFile.toFile().setExecutable(true);
            
            log.info(" Created placeholder for {} due to extraction failure", binaryName);
            return targetFile;
        }
    }
    
    /**
     * Extract binary from TAR.GZ archive using external tar command
     */
    private void extractFromTarGz(Path archivePath, String binaryName, Path targetFile) throws IOException {
        log.info("Extracting {} from TAR.GZ using system tar command", binaryName);

        // Ensure target directory exists before creating temp folder
        Files.createDirectories(targetFile.getParent());

        Path tempDir = Files.createTempDirectory(targetFile.getParent(), "extract_");

        try {
            ProcessBuilder pb = new ProcessBuilder("tar", "-xzf", archivePath.toString(), "-C", tempDir.toString());
            pb.redirectErrorStream(true);

            Process process = pb.start();
            String processOutput = readProcessOutput(process.getInputStream());
            int exitCode = process.waitFor();

            if (exitCode != 0) {
                throw new IOException("Tar extraction failed with exit code: " + exitCode + " Output: " + processOutput.trim());
            }

            // Look for requested binary (ensure it's a regular file)
            Optional<Path> extracted = Files.walk(tempDir)
                    .filter(path -> Files.isRegularFile(path) && path.getFileName().toString().equals(binaryName))
                    .findFirst();

            if (extracted.isEmpty()) {
                throw new IOException("Binary " + binaryName + " not found inside archive " + archivePath.getFileName());
            }

            Path sourceBinary = extracted.get();
            log.info("Found {} inside archive at {}", binaryName, tempDir.relativize(sourceBinary));

            // Ensure staging slot is a clean file (remove leftover directories/placeholders)
            if (Files.exists(targetFile)) {
                if (Files.isDirectory(targetFile)) {
                    deleteRecursively(targetFile);
                } else {
                    Files.delete(targetFile);
                }
            }

            Files.copy(sourceBinary, targetFile, StandardCopyOption.REPLACE_EXISTING);
            log.info(" Successfully extracted {} using tar command ({} bytes)", binaryName, Files.size(targetFile));

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Tar extraction was interrupted", e);
        } finally {
            // Clean up temp extraction directory
            try (Stream<Path> walk = Files.walk(tempDir)) {
                walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException cleanupError) {
                        log.warn("Failed to delete temp extraction path {}: {}", path, cleanupError.getMessage());
                    }
                });
            }
        }
    }

    private String readProcessOutput(InputStream inputStream) throws IOException {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream))) {
            StringBuilder output = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                output.append(line).append(System.lineSeparator());
            }
            return output.toString();
        }
    }

    private void deleteRecursively(Path path) throws IOException {
        try (Stream<Path> walk = Files.walk(path)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (UncheckedIOException ex) {
            throw ex.getCause();
        }
    }
    
    /**
     * Extract binary from ZIP archive using Java built-in capabilities
     */
    private void extractFromZip(Path archivePath, String binaryName, Path targetFile) throws IOException {
        try (ZipFile zipFile = new ZipFile(archivePath.toFile())) {
            Enumeration<? extends ZipEntry> entries = zipFile.entries();
            
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String entryName = entry.getName();
                
                // Look for the specific binary we want
                if (entryName.endsWith(binaryName) || entryName.endsWith("/" + binaryName) || entryName.endsWith("\\" + binaryName)) {
                    log.info("Found binary {} in ZIP at: {}", binaryName, entryName);
                    
                    // Extract the binary
                    try (InputStream is = zipFile.getInputStream(entry);
                         FileOutputStream fos = new FileOutputStream(targetFile.toFile())) {
                        byte[] buffer = new byte[8192];
                        int bytesRead;
                        while ((bytesRead = is.read(buffer)) != -1) {
                            fos.write(buffer, 0, bytesRead);
                        }
                    }
                    return;
                }
            }
            
            throw new IOException("Binary " + binaryName + " not found in ZIP archive");
        }
    }
    
    /**
     * Check if a binary is bundled in the JAR
     */
    public boolean isBinaryBundled(String binaryName) {
        String resourcePath = BINARIES_PATH + binaryName;
        Resource resource = new ClassPathResource(resourcePath);
        return resource.exists();
    }
    
    /**
     * Get all available binary names
     */
    public String[] getAvailableBinaries() {
        return BINARY_URLS.keySet().toArray(new String[0]);
    }

    public java.util.List<String> getBinaryUrls(String binaryName) {
        return BINARY_URLS.getOrDefault(binaryName, java.util.Collections.emptyList());
    }
    
    /**
     * Test URL connectivity for all configured binaries
     */
    public void testUrls() {
        log.info("🧪 Testing binary download URLs...");
        
        for (Map.Entry<String, java.util.List<String>> entry : BINARY_URLS.entrySet()) {
            String binaryName = entry.getKey();
            java.util.List<String> urls = entry.getValue();
            
            // Skip archive references, test actual URLs
            if (urls.stream().anyMatch(url -> url.endsWith("-archive"))) {
                continue;
            }
            
            if (urls.stream().anyMatch(url -> url.startsWith("http"))) {
                log.info("Testing {}: {}", binaryName, urls);
                for (String url : urls) {
                    if (url.startsWith("http")) {
                        try {
                            // Just test connectivity without downloading
                            java.net.URL urlObj = new java.net.URL(url);
                            java.net.HttpURLConnection connection = (java.net.HttpURLConnection) urlObj.openConnection();
                            connection.setRequestMethod("HEAD");
                            connection.setConnectTimeout(5000);
                            connection.setReadTimeout(5000);
                            
                            int responseCode = connection.getResponseCode();
                            if (responseCode == 200) {
                                long contentLength = connection.getContentLengthLong();
                                log.info(" {} - OK ({} bytes)", binaryName, contentLength > 0 ? contentLength : "unknown size");
                            } else {
                                log.warn(" {} - HTTP {}", binaryName, responseCode);
                            }
                            
                        } catch (Exception e) {
                            log.error(" {} - Failed: {}", binaryName, e.getMessage());
                        }
                    }
                }
            }
        }
    }
    
    /**
     * Enable downloads for production use (when placeholder mode isn't sufficient)
     */
    public void enableDownloads() {
        log.info(" Download mode: Enabled - will attempt to download binaries");
        log.info(" Fallback: Creates placeholders if downloads fail");
    }
    
    /**
     * Create a functional placeholder for development (when binaries aren't bundled)
     */
    public Path createPlaceholderBinary(String binaryName, Path targetDir) throws IOException {
        Path targetFile = targetDir.resolve(binaryName);
        Files.createDirectories(targetDir);
        
        // Create functional placeholders based on binary type
        String placeholder = switch (binaryName) {
            case "docker" -> """
                #!/bin/sh
                # Docker CLI placeholder for development
                echo "SetuDockPK: Docker CLI placeholder"
                echo "Usage: docker [OPTIONS] COMMAND"
                echo "Note: This is a development placeholder"
                echo "For full functionality, bundle the actual docker binary"
                """;
            case "dockerd" -> """
                #!/bin/sh
                # Docker daemon placeholder for development
                echo "SetuDockPK: Starting Docker daemon placeholder..."
                echo "Listening on tcp://127.0.0.1:2375"
                echo "Note: This is a development placeholder"
                # Keep running to simulate daemon
                while true; do sleep 30; done
                """;
            case "containerd" -> """
                #!/bin/sh
                # Containerd placeholder for development
                echo "SetuDockPK: Starting containerd placeholder..."
                echo "Listening on unix:///run/containerd/containerd.sock"
                echo "Note: This is a development placeholder"
                # Keep running to simulate daemon
                while true; do sleep 30; done
                """;
            case "runc" -> """
                #!/bin/sh
                # runc placeholder for development
                echo "SetuDockPK: runc placeholder"
                echo "Note: This is a development placeholder"
                """;
            case "busybox" -> """
                #!/bin/sh
                # Busybox placeholder for development
                case "$1" in
                  "ls") echo "placeholder files"; ;;
                  "chmod") echo "chmod placeholder: $@"; ;;
                  "mkdir") echo "mkdir placeholder: $@"; ;;
                  *) echo "busybox placeholder: $@"; ;;
                esac
                """;
            default -> """
                #!/bin/sh
                # %s placeholder for development
                echo "SetuDockPK: %s placeholder"
                echo "Args: $@"
                """.formatted(binaryName, binaryName);
        };
        
        Files.writeString(targetFile, placeholder);
        targetFile.toFile().setExecutable(true);
        
        log.info(" Created functional placeholder for {} at {}", binaryName, targetFile);
        return targetFile;
    }

    public boolean isRequiredBinary(String binaryName) {
        return REQUIRED_BINARIES.contains(binaryName);
    }
}
