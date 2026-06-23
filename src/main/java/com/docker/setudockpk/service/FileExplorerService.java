package com.docker.setudockpk.service;

import com.docker.setudockpk.model.FileEntry;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.ExecCreateCmdResponse;
import com.github.dockerjava.api.command.InspectExecResponse;
import com.github.dockerjava.core.command.ExecStartResultCallback;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;

@Service
@Slf4j
public class FileExplorerService {

    @Autowired
    private DockerClientFactory dockerClientFactory;

    private DockerClient dockerClient;
    private boolean dockerAvailable = false;

    public FileExplorerService() {
        // Initialize Docker client lazily - don't fail if Docker is not available
        try {
            initializeDockerClient();
        } catch (Exception e) {
            log.warn("Docker client initialization failed - will be initialized later: " + e.getMessage());
        }
    }
    
    private void initializeDockerClient() {
        try {
            // Temporarily disable Docker client initialization to avoid startup issues
            log.info("Docker client initialization temporarily disabled for file explorer service");
            this.dockerAvailable = false;
        } catch (Exception e) {
            log.warn("Failed to initialize Docker client for file explorer service: " + e.getMessage());
            this.dockerAvailable = false;
        }
    }
    
    public void initializeDockerAfterSetup() {
        log.info("Initializing Docker client after setup for file explorer service");
        try {
            // Use the factory to create Docker client with Apache HTTP client transport
            this.dockerClient = dockerClientFactory.createDockerClient();
            this.dockerAvailable = dockerClientFactory.testConnection(this.dockerClient);
            
            if (this.dockerAvailable) {
                log.info("Docker client initialized successfully for file explorer service");
            } else {
                log.warn("Docker client created but connection test failed");
            }
        } catch (Exception e) {
            log.warn("Failed to initialize Docker client for file explorer service: " + e.getMessage());
            this.dockerAvailable = false;
        }
    }

    // Predefined safe extensions for editing/upload
    private final Set<String> editableExtensions = Set.of(
            "txt", "java", "js", "json", "conf", "xml", "yaml", "yml", "properties",
            "md", "sh", "py", "html", "css", "log"
    );

    // Cache for directory listings (containerId:path -> FileEntry list)
    private final Map<String, List<FileEntry>> cache = new ConcurrentHashMap<>();

    // Multiple regex patterns for different ls formats
        // Pattern for ls -la with detailed timestamps (e.g., "Dec 25 10:30" or "Dec 25  2019")
        // Updated to handle symlinks like "bin -> usr/bin"
        private static final Pattern LS_LINE_PATTERN_DETAILED = Pattern.compile(
                "^([d-])([rwx-]{9})\\s+(\\d+)\\s+(\\w+)\\s+(\\w+)\\s+(\\d+)\\s+(\\w{3}\\s+\\d{1,2}\\s+(?:\\d{1,2}:\\d{2}|\\d{4}))\\s+(.+?)(?:\\s+->\\s+(.+))?$"
        );
    
    // Pattern for ls -la with ISO timestamps (e.g., "2025-01-04 16:05")
    private static final Pattern LS_LINE_PATTERN_ISO = Pattern.compile(
            "^([d-])([rwx-]{9})\\s+(\\d+)\\s+(\\w+)\\s+(\\w+)\\s+(\\d+)\\s+(\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2})\\s+(.+)$"
    );
    
    // Pattern for simple ls format
    private static final Pattern LS_LINE_PATTERN_SIMPLE = Pattern.compile(
            "^([d-])([rwx-]{9})\\s+(\\d+)\\s+(\\w+)\\s+(\\w+)\\s+(\\d+)\\s+(.+)$"
    );

    // List directory (with cache)
    public List<FileEntry> listDirectory(String containerId, String path) throws IOException {
        // Normalize path
        path = normalizePath(path);
        String key = containerId + ":" + path;
        
        log.info("Listing directory '{}' in container '{}'", path, containerId);
        
        if (cache.containsKey(key)) {
            log.debug("Using cached result for {}:{}", containerId, path);
            return cache.get(key);
        }
        
        List<FileEntry> entries = new ArrayList<>();
        
        try {
            // Try detailed ls command first, with multiple fallbacks
            String output = "";
            String[] commands = {
                String.format("ls -la --time-style=long-iso '%s'", escapeShellArg(path)),
                String.format("ls -la --time-style=iso '%s'", escapeShellArg(path)),
                String.format("ls -la '%s'", escapeShellArg(path)),
                String.format("ls -l '%s'", escapeShellArg(path)),
                String.format("ls -a '%s'", escapeShellArg(path)),
                String.format("ls '%s'", escapeShellArg(path))
            };
            
            for (String command : commands) {
                try {
                    output = execInContainer(containerId, command);
                    if (!output.trim().isEmpty()) {
                        log.debug("Using command '{}' for directory {} in container {}", command, path, containerId);
                        break;
                    }
                } catch (Exception e) {
                    log.debug("Command '{}' failed, trying next: {}", command, e.getMessage());
                    continue;
                }
            }
            
            if (output.trim().isEmpty()) {
                log.warn("All ls commands failed for directory {} in container {}", path, containerId);
                return new ArrayList<>();
            }
            
            log.debug("Listing directory {} in container {}: {}", path, containerId, output);

            for (String line : output.split("\n")) {
                if (line.startsWith("total") || line.isEmpty() || line.trim().isEmpty()) continue;
                
                log.debug("Parsing line: {}", line);
                
                // Try ISO timestamp pattern first (most specific)
                Matcher m = LS_LINE_PATTERN_ISO.matcher(line);
                if (m.find()) {
                    FileEntry entry = createFileEntryFromISO(m, path);
                    if (entry != null) {
                        entries.add(entry);
                    }
                    continue;
                }
                
                // Try detailed pattern (traditional format)
                m = LS_LINE_PATTERN_DETAILED.matcher(line);
                if (m.find()) {
                    FileEntry entry = createFileEntryFromDetailed(m, path);
                    if (entry != null) {
                        entries.add(entry);
                    }
                    continue;
                }
                
                // Try simple pattern
                m = LS_LINE_PATTERN_SIMPLE.matcher(line);
                if (m.find()) {
                    FileEntry entry = createFileEntryFromSimple(m, path);
                    if (entry != null) {
                        entries.add(entry);
                    }
                    continue;
                }
                
                // If no pattern matches, try to parse as simple filename
                log.warn("No pattern matched for line: {}", line);
                String[] parts = line.trim().split("\\s+");
                if (parts.length > 0) {
                    String filename = parts[parts.length - 1];
                    // Remove any timestamp prefix that might be in the filename
                    filename = removeTimestampPrefix(filename);
                    
                    if (!filename.equals(".") && !filename.equals("..") && !filename.isEmpty()) {
                        FileEntry entry = new FileEntry();
                        entry.setName(filename);
                        entry.setPath(buildFullPath(path, filename));
                        entry.setDirectory(line.startsWith("d"));
                        entry.setPermissions(""); // No permission info available
                        entry.setModified(""); // No date info available
                        entry.setSize(null); // No size info available
                        entries.add(entry);
                        log.debug("Added fallback file entry: {}", filename);
                    }
                }
            }
            
            log.info("Found {} entries in directory {} for container {}", entries.size(), path, containerId);
            
        } catch (Exception e) {
            log.error("Failed to list directory {} in container {}: {}", path, containerId, e.getMessage());
            // Return empty list instead of throwing exception
            return new ArrayList<>();
        }
        
        cache.put(key, entries);
        return entries;
    }
    
    private FileEntry createFileEntryFromISO(Matcher m, String path) {
        try {
            FileEntry entry = new FileEntry();
            entry.setDirectory(m.group(1).equals("d"));
            entry.setPermissions(m.group(2));
            entry.setSize(entry.isDirectory() ? null : Long.parseLong(m.group(6)));
            entry.setModified(m.group(7)); // ISO timestamp like "2025-01-04 16:05"
            entry.setName(m.group(8)); // Filename
            
            entry.setPath(buildFullPath(path, entry.getName()));
            
            // Skip special entries
            if (entry.getName().equals(".") || entry.getName().equals("..")) {
                return null;
            }
            
            log.debug("Created ISO file entry: {} -> {}", entry.getName(), entry.getPath());
            return entry;
        } catch (Exception e) {
            log.warn("Failed to parse ISO file entry: {}", e.getMessage());
            return null;
        }
    }
    
    private FileEntry createFileEntryFromDetailed(Matcher m, String path) {
        try {
            FileEntry entry = new FileEntry();
            entry.setDirectory(m.group(1).equals("d"));
            entry.setPermissions(m.group(2));
            entry.setSize(entry.isDirectory() ? null : Long.parseLong(m.group(6)));
            entry.setModified(m.group(7)); // Traditional timestamp like "Dec 25 10:30"
            entry.setName(m.group(8)); // Filename
            
            entry.setPath(buildFullPath(path, entry.getName()));
            
            // Skip special entries
            if (entry.getName().equals(".") || entry.getName().equals("..")) {
                return null;
            }
            
            log.debug("Created detailed file entry: {} -> {}", entry.getName(), entry.getPath());
            return entry;
        } catch (Exception e) {
            log.warn("Failed to parse detailed file entry: {}", e.getMessage());
            return null;
        }
    }
    
    private FileEntry createFileEntryFromSimple(Matcher m, String path) {
        try {
            FileEntry entry = new FileEntry();
            entry.setDirectory(m.group(1).equals("d"));
            entry.setPermissions(m.group(2));
            entry.setSize(entry.isDirectory() ? null : Long.parseLong(m.group(6)));
            entry.setModified(""); // No date available in simple format
            entry.setName(m.group(7)); // Filename
            
            entry.setPath(buildFullPath(path, entry.getName()));
            
            // Skip special entries
            if (entry.getName().equals(".") || entry.getName().equals("..")) {
                return null;
            }
            
            log.debug("Created simple file entry: {} -> {}", entry.getName(), entry.getPath());
            return entry;
        } catch (Exception e) {
            log.warn("Failed to parse simple file entry: {}", e.getMessage());
            return null;
        }
    }

    // Read file (only for editable types)
    public String readFile(String containerId, String path) throws IOException {
        if (!isEditable(path)) throw new IOException("Cannot read non-editable file type");
        String command = String.format("cat '%s'", escapeShellArg(path));
        return execInContainer(containerId, command);
    }

    public long getFileSize(String containerId, String path) throws IOException {
        String escaped = escapeShellArg(path);
        String command = String.format("stat -c %%s '%s' 2>/dev/null || wc -c < '%s'", escaped, escaped);
        String output = execInContainer(containerId, command).trim();
        if (output.isBlank()) {
            return -1;
        }
        try {
            return Long.parseLong(output.split("\\s+")[0]);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    public String readBinaryFileBase64(String containerId, String path) throws IOException {
        String command = String.format("base64 '%s'", escapeShellArg(path));
        String output = execInContainer(containerId, command);
        return output == null ? "" : output.replaceAll("\\s+", "");
    }

    // Write (overwrite) file (only for editable types)
    public void writeFile(String containerId, String path, String content) throws IOException {
        if (!isEditable(path)) throw new IOException("Cannot write non-editable file type");
        // Encode content as base64 to safely pass shell special characters
        String base64Content = Base64.getEncoder().encodeToString(content.getBytes(StandardCharsets.UTF_8));
        String command = String.format("mkdir -p $(dirname '%s') && echo '%s' | base64 -d > '%s'",
                escapeShellArg(path), base64Content, escapeShellArg(path));
        execInContainer(containerId, command);
        invalidateCacheForParent(containerId, path);
    }

    // Upload file (only for editable types)
    public void uploadFile(String containerId, String directory, MultipartFile file) throws IOException {
        String filename = file.getOriginalFilename();
        if (filename == null || filename.contains("..")) {
            throw new IllegalArgumentException("Invalid filename");
        }
        String dest = directory + (directory.endsWith("/") ? "" : "/") + filename;
        if (!isEditable(dest)) throw new IOException("Cannot upload non-editable file type");
        writeFile(containerId, dest, new String(file.getBytes(), StandardCharsets.UTF_8));
        invalidateCache(containerId, directory);
    }

    // Download file
    public Resource downloadFile(String containerId, String path) throws IOException {
        if (!isEditable(path)) throw new IOException("Cannot download non-editable file type");
        String content = readFile(containerId, path);
        return new ByteArrayResource(content.getBytes(StandardCharsets.UTF_8));
    }

    // Export files
    public Resource exportFiles(String containerId, List<String> files, String format) throws IOException {
        // Implementation would create a zip/tar archive
        // For now, return a simple text file with file list
        StringBuilder content = new StringBuilder();
        content.append("Exported files:\n");
        for (String file : files) {
            content.append(file).append("\n");
        }
        return new ByteArrayResource(content.toString().getBytes(StandardCharsets.UTF_8));
    }

    // Import files
    public void importFiles(String containerId, String directory, MultipartFile archive) throws IOException {
        // Implementation would extract zip/tar archive
        // For now, just log the request
        System.out.println("Importing archive to container " + containerId + " in directory " + directory);
    }

    // Get all files recursively
    public List<String> getAllFilesRecursively(String containerId, String path) throws IOException {
        List<String> allFiles = new ArrayList<>();
        List<FileEntry> entries = listDirectory(containerId, path);
        
        for (FileEntry entry : entries) {
            String fullPath = entry.getPath();
            if (entry.isDirectory()) {
                allFiles.addAll(getAllFilesRecursively(containerId, fullPath));
            } else {
                allFiles.add(fullPath);
            }
        }
        
        return allFiles;
    }

    // Is file editable?
    public boolean isEditable(String path) {
        String ext = FilenameUtils.getExtension(path).toLowerCase();
        return editableExtensions.contains(ext);
    }

    // Search files by name pattern
    public List<FileEntry> searchByName(String containerId, String path, String pattern) throws IOException {
        String command = String.format("find '%s' -name '%s'", escapeShellArg(path), escapeShellArg(pattern));
        String output = execInContainer(containerId, command);
        List<FileEntry> matches = new ArrayList<>();
        for (String match : output.split("\n")) {
            if (!match.isBlank()) {
                FileEntry fe = new FileEntry();
                fe.setName(match.substring(match.lastIndexOf('/') + 1));
                fe.setPath(match);
                fe.setDirectory(false);
                matches.add(fe);
            }
        }
        return matches;
    }

    // Search files by content
    public List<FileEntry> searchByContent(String containerId, String path, String text) throws IOException {
        String command = String.format("grep -ril '%s' '%s'", escapeShellArg(text), escapeShellArg(path));
        String output = execInContainer(containerId, command);
        List<FileEntry> matches = new ArrayList<>();
        for (String match : output.split("\n")) {
            if (!match.isBlank()) {
                FileEntry fe = new FileEntry();
                fe.setName(match.substring(match.lastIndexOf('/') + 1));
                fe.setPath(match);
                fe.setDirectory(false);
                matches.add(fe);
            }
        }
        return matches;
    }

    // Batch operations: delete, copy, move
    public List<Map<String, String>> batchOp(String containerId, List<Map<String, Object>> ops) throws IOException {
        List<Map<String, String>> results = new ArrayList<>();
        for (Map<String, Object> op : ops) {
            String type = (String) op.get("op");
            String path = (String) op.get("path");
            Map<String, String> result = new HashMap<>();
            result.put("op", type);
            result.put("path", path);
            try {
                switch (type) {
                    case "delete":
                        execInContainer(containerId, String.format("rm -rf '%s'", escapeShellArg(path)));
                        break;
                    case "copy":
                        String target = (String) op.get("target");
                        execInContainer(containerId, String.format("cp -r '%s' '%s'", escapeShellArg(path), escapeShellArg(target)));
                        break;
                    case "move":
                        target = (String) op.get("target");
                        execInContainer(containerId, String.format("mv '%s' '%s'", escapeShellArg(path), escapeShellArg(target)));
                        break;
                    default:
                        throw new IllegalArgumentException("Unsupported batch op: " + type);
                }
                result.put("status", "success");
                invalidateCacheForParent(containerId, path);
                if (op.containsKey("target")) {
                    invalidateCacheForParent(containerId, (String) op.get("target"));
                }
            } catch (Exception e) {
                result.put("status", "error");
                result.put("message", e.getMessage());
            }
            results.add(result);
        }
        return results;
    }

    // Cache management
    public void invalidateCache(String containerId, String path) {
        cache.remove(containerId + ":" + path);
    }
    private void invalidateCacheForParent(String containerId, String path) {
        String parent = path.substring(0, path.lastIndexOf('/'));
        invalidateCache(containerId, parent.isEmpty() ? "/" : parent);
    }

    // Execute command in container, return stdout
    public String execInContainer(String containerId, String command) throws IOException {
        if (!dockerAvailable || dockerClient == null) {
            throw new IllegalStateException("Docker is not available. Please complete the first-time setup to configure Docker.");
        }
        
        log.debug("Executing command in container {}: {}", containerId, command);
        
        try {
            ExecCreateCmdResponse exec = dockerClient.execCreateCmd(containerId)
                    .withCmd("sh", "-c", command)
                    .withAttachStdout(true)
                    .withAttachStderr(true)
                    .exec();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            
            dockerClient.execStartCmd(exec.getId())
                    .exec(new ExecStartResultCallback(out, err))
                    .awaitCompletion();

            InspectExecResponse inspect = dockerClient.inspectExecCmd(exec.getId()).exec();
            
            String stdout = out.toString(StandardCharsets.UTF_8);
            String stderr = err.toString(StandardCharsets.UTF_8);
            
            if (inspect.getExitCode() != null && inspect.getExitCode() != 0) {
                log.warn("Command failed with exit code {}: {}", inspect.getExitCode(), stderr);
                // For directory listing, don't throw exception for non-zero exit codes
                // Some containers might not support certain ls options
                if (command.contains("ls") && stderr.contains("invalid option")) {
                    log.info("Container doesn't support advanced ls options, trying basic ls");
                    return ""; // Return empty to trigger fallback
                }
                throw new IOException("Command failed with exit code " + inspect.getExitCode() + ": " + stderr);
            }
            
            log.debug("Command executed successfully, output length: {}", stdout.length());
            return stdout.trim();
            
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Command interrupted", e);
        } catch (Exception e) {
            log.error("Failed to execute command in container {}: {}", containerId, e.getMessage());
            throw new IOException("Failed to execute command: " + e.getMessage(), e);
        }
    }

    // Normalize path to ensure consistent format
    private String normalizePath(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        
        // Remove trailing slashes except for root
        if (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        
        // Ensure starts with /
        if (!path.startsWith("/")) {
            path = "/" + path;
        }
        
        // Handle double slashes
        path = path.replaceAll("/+", "/");
        
        return path;
    }
    
    // Build full path for file entries
    private String buildFullPath(String basePath, String fileName) {
        basePath = normalizePath(basePath);
        if (basePath.equals("/")) {
            return "/" + fileName;
        } else {
            return basePath + "/" + fileName;
        }
    }

    // Remove timestamp prefix from filename (e.g., "2025-08-24 16:05 boot" -> "boot")
    private String removeTimestampPrefix(String filename) {
        // Pattern for ISO timestamp prefix: "YYYY-MM-DD HH:MM filename"
        if (filename.matches("^\\d{4}-\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}\\s+.+")) {
            String[] parts = filename.split("\\s+", 3);
            if (parts.length >= 3) {
                return parts[2]; // Return the actual filename
            }
        }
        // Pattern for traditional timestamp prefix: "MMM DD HH:MM filename"
        if (filename.matches("^\\w{3}\\s+\\d{1,2}\\s+\\d{1,2}:\\d{2}\\s+.+")) {
            String[] parts = filename.split("\\s+", 4);
            if (parts.length >= 4) {
                return parts[3]; // Return the actual filename
            }
        }
        return filename; // Return as-is if no timestamp pattern found
    }

    // Shell argument escaping
    private String escapeShellArg(String arg) {
        return arg.replace("'", "'\\''");
    }
}
