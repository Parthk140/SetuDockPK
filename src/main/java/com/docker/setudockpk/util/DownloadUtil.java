package com.docker.setudockpk.util;

import lombok.extern.slf4j.Slf4j;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

/**
 * Utility class for downloading files with Java instead of batch scripts
 * Provides better error handling, progress tracking, and cross-platform compatibility
 */
@Slf4j
public class DownloadUtil {
    
    /**
     * Download a file asynchronously with progress tracking
     */
    public static CompletableFuture<Path> downloadAsync(String url, Path targetFile, ProgressCallback callback) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return download(url, targetFile, callback);
            } catch (IOException e) {
                throw new RuntimeException("Download failed", e);
            }
        });
    }
    
    /**
     * Download a file synchronously with progress tracking
     */
    public static Path download(String url, Path targetFile, ProgressCallback callback) throws IOException {
        log.info(" Starting download from: {}", url);
        log.info("Target file: {}", targetFile);
        
        // Create parent directories
        Files.createDirectories(targetFile.getParent());
        
        try {
            URL downloadUrl = new URL(url);
            HttpURLConnection connection = (HttpURLConnection) downloadUrl.openConnection();
            
            // Set proper headers
            connection.setRequestProperty("User-Agent", "SetuDockPK/1.0.0");
            connection.setRequestProperty("Accept", "*/*");
            connection.setConnectTimeout(60000); // 1 minute connect timeout
            connection.setReadTimeout(300000);  // 5 minutes read timeout for large files
            
            // Follow redirects
            connection.setInstanceFollowRedirects(true);
            
            // Check response
            int responseCode = connection.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + responseCode + ": " + connection.getResponseMessage());
            }
            
            // Get file size for progress
            long fileSize = connection.getContentLengthLong();
            log.info(" File size: {} bytes ({})", fileSize, formatBytes(fileSize));
            
            // Download with progress tracking
            try (InputStream inputStream = new BufferedInputStream(connection.getInputStream());
                 OutputStream outputStream = new BufferedOutputStream(Files.newOutputStream(targetFile))) {
                
                byte[] buffer = new byte[16384]; // 16KB buffer
                long totalBytesRead = 0;
                int bytesRead;
                long lastProgressUpdate = 0;
                
                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    outputStream.write(buffer, 0, bytesRead);
                    totalBytesRead += bytesRead;
                    
                    // Update progress callback (throttle to avoid spam)
                    long now = System.currentTimeMillis();
                    if (callback != null && (now - lastProgressUpdate) > 500) { // Update every 500ms
                        int progress = fileSize > 0 ? (int) ((totalBytesRead * 100) / fileSize) : 0;
                        callback.onProgress(progress, totalBytesRead, fileSize);
                        lastProgressUpdate = now;
                    }
                }
                
                // Final progress update
                if (callback != null) {
                    int finalProgress = fileSize > 0 ? 100 : 0;
                    callback.onProgress(finalProgress, totalBytesRead, fileSize);
                }
            }
            
            // Verify download
            long actualSize = Files.size(targetFile);
            if (fileSize > 0 && actualSize != fileSize) {
                Files.deleteIfExists(targetFile);
                throw new IOException("Download incomplete: expected " + fileSize + " bytes, got " + actualSize);
            }
            
            log.info("Download completed: {} ({} bytes)", targetFile.getFileName(), actualSize);
            
            if (callback != null) {
                callback.onComplete(targetFile);
            }
            
            return targetFile;
            
        } catch (Exception e) {
            // Clean up partial download
            try {
                Files.deleteIfExists(targetFile);
            } catch (IOException ignored) {}
            
            log.error("Download failed: {}", e.getMessage());
            
            if (callback != null) {
                callback.onError(e);
            }
            
            throw new IOException("Failed to download from " + url, e);
        }
    }
    
    /**
     * Simple download without progress tracking
     */
    public static Path download(String url, Path targetFile) throws IOException {
        return download(url, targetFile, null);
    }
    
    /**
     * Format bytes in human-readable format
     */
    public static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }
    
    /**
     * Progress callback interface
     */
    public interface ProgressCallback {
        void onProgress(int percentage, long bytesDownloaded, long totalBytes);
        void onComplete(Path filePath);
        void onError(Exception error);
    }
}
