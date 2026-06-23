package com.docker.setudockpk.service;

import com.docker.setudockpk.model.IDELink;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class IDEIntegrationService {
    
    private final Map<String, String> idePaths = new ConcurrentHashMap<>();
    private final Map<String, List<String>> recentFiles = new ConcurrentHashMap<>();
    private String defaultIDE = "vscode";

    public IDEIntegrationService() {
        // Initialize default IDE paths
        initializeDefaultPaths();
    }

    private void initializeDefaultPaths() {
        String os = System.getProperty("os.name").toLowerCase();
        
        if (os.contains("win")) {
            // Windows paths
            idePaths.put("vscode", "C:\\Users\\%USERNAME%\\AppData\\Local\\Programs\\Microsoft VS Code\\Code.exe");
            idePaths.put("intellij", "C:\\Program Files\\JetBrains\\IntelliJ IDEA\\bin\\idea64.exe");
            idePaths.put("cursor", "C:\\Users\\%USERNAME%\\AppData\\Local\\Programs\\Cursor\\Cursor.exe");
            idePaths.put("sublime", "C:\\Program Files\\Sublime Text\\sublime_text.exe");
        } else if (os.contains("mac")) {
            // macOS paths
            idePaths.put("vscode", "/Applications/Visual Studio Code.app/Contents/Resources/app/bin/code");
            idePaths.put("intellij", "/Applications/IntelliJ IDEA.app/Contents/MacOS/idea");
            idePaths.put("cursor", "/Applications/Cursor.app/Contents/MacOS/Cursor");
            idePaths.put("sublime", "/Applications/Sublime Text.app/Contents/SharedSupport/bin/subl");
        } else {
            // Linux paths
            idePaths.put("vscode", "/usr/bin/code");
            idePaths.put("intellij", "/opt/intellij-idea/bin/idea.sh");
            idePaths.put("cursor", "/usr/bin/cursor");
            idePaths.put("sublime", "/usr/bin/subl");
        }
    }

    public void openInIDE(IDELink ideLink) throws IOException {
        String ide = ideLink.getIde();
        String filePath = ideLink.getFilePath();
        int lineNumber = ideLink.getLineNumber();
        Integer column = ideLink.getColumn();

        switch (ide.toLowerCase()) {
            case "vscode":
                openInVSCode(filePath, lineNumber, column);
                break;
            case "intellij":
                openInIntelliJ(filePath, lineNumber, column);
                break;
            case "cursor":
                openInCursor(filePath, lineNumber, column);
                break;
            case "sublime":
                openInSublime(filePath, lineNumber, column);
                break;
            default:
                throw new IOException("Unsupported IDE: " + ide);
        }

        // Add to recent files
        addToRecentFiles(ide, filePath);
    }

    private void openInVSCode(String filePath, int lineNumber, Integer column) throws IOException {
        String command = String.format("code --goto %s:%d", filePath, lineNumber);
        if (column != null) {
            command += ":" + column;
        }
        executeCommand(command);
    }

    private void openInIntelliJ(String filePath, int lineNumber, Integer column) throws IOException {
        String command = String.format("idea --line %d %s", lineNumber, filePath);
        executeCommand(command);
    }

    private void openInCursor(String filePath, int lineNumber, Integer column) throws IOException {
        String command = String.format("cursor --goto %s:%d", filePath, lineNumber);
        if (column != null) {
            command += ":" + column;
        }
        executeCommand(command);
    }

    private void openInSublime(String filePath, int lineNumber, Integer column) throws IOException {
        String command = String.format("subl %s:%d", filePath, lineNumber);
        executeCommand(command);
    }

    private void executeCommand(String command) throws IOException {
        ProcessBuilder processBuilder = new ProcessBuilder();
        
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            processBuilder.command("cmd", "/c", command);
        } else {
            processBuilder.command("bash", "-c", command);
        }
        
        Process process = processBuilder.start();
        
        try {
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                // Non-zero usually means CLI not available in PATH; allow app to continue
                throw new IOException("Command failed with exit code: " + exitCode);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Command execution interrupted", e);
        }
    }

    public void configureIDE(String ide, String path) {
        idePaths.put(ide, path);
    }

    public Map<String, String> getIDEConfig() {
        return new HashMap<>(idePaths);
    }

    public boolean testIDEConnection(String ide) {
        try {
            String path = idePaths.get(ide);
            if (path == null) {
                return false;
            }
            
            Path idePath = Paths.get(path);
            return Files.exists(idePath);
        } catch (Exception e) {
            return false;
        }
    }

    public void openInDefaultIDE(String filePath, int lineNumber) throws IOException {
        openInIDE(new IDELink(defaultIDE, filePath, lineNumber, null));
    }

    public void registerProtocolHandler(String ide, String protocol) {
        System.out.println("Registering protocol handler for " + ide + ": " + protocol);
    }

    public void openMultipleFiles(String ide, List<Map<String, Object>> files) throws IOException {
        for (Map<String, Object> file : files) {
            String filePath = (String) file.get("path");
            Integer line = (Integer) file.get("line");
            int lineNumber = line != null ? line : 1;
            
            openInIDE(new IDELink(ide, filePath, lineNumber, null));
        }
    }

    public List<String> getRecentFiles(String ide) {
        return recentFiles.getOrDefault(ide, new ArrayList<>());
    }

    public void clearRecentFiles(String ide) {
        recentFiles.remove(ide);
    }

    public Map<String, Object> getWorkspaceInfo(String ide) {
        Map<String, Object> info = new HashMap<>();
        info.put("ide", ide);
        info.put("path", idePaths.get(ide));
        info.put("available", testIDEConnection(ide));
        info.put("recentFiles", getRecentFiles(ide));
        return info;
    }

    public void openTerminal(String ide, String workingDirectory) throws IOException {
        String command = "";
        switch (ide.toLowerCase()) {
            case "vscode":
                command = "code --new-window";
                if (workingDirectory != null) {
                    command += " " + workingDirectory;
                }
                break;
            case "intellij":
                command = "idea";
                if (workingDirectory != null) {
                    command += " " + workingDirectory;
                }
                break;
            default:
                throw new IOException("Terminal opening not supported for IDE: " + ide);
        }
        executeCommand(command);
    }

    public void executeCommand(String ide, String command, List<String> args) throws IOException {
        System.out.println("Executing command in " + ide + ": " + command + " " + args);
    }

    public Map<String, Object> getIDEStatus(String ide) {
        Map<String, Object> status = new HashMap<>();
        status.put("ide", ide);
        status.put("available", testIDEConnection(ide));
        status.put("path", idePaths.get(ide));
        status.put("isDefault", ide.equals(defaultIDE));
        return status;
    }

    public void restartIDE(String ide) throws IOException {
        System.out.println("Restarting IDE: " + ide);
    }

    public String getIDELogs(String ide) {
        return "Logs for " + ide + " would be available here";
    }

    public void setDefaultIDE(String ide) {
        this.defaultIDE = ide;
    }

    public String getDefaultIDE() {
        return defaultIDE;
    }

    private void addToRecentFiles(String ide, String filePath) {
        List<String> recent = recentFiles.computeIfAbsent(ide, k -> new ArrayList<>());
        
        recent.remove(filePath);
        recent.add(0, filePath);
        
        if (recent.size() > 10) {
            recent = recent.subList(0, 10);
        }
        
        recentFiles.put(ide, recent);
    }
}
