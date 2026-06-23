package com.docker.setudockpk.controller;

import com.docker.setudockpk.model.IDELink;
import com.docker.setudockpk.service.IDEIntegrationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ide")
@CrossOrigin(origins = "*")
public class IDEIntegrationController {
    
    @Autowired
    private IDEIntegrationService ideIntegrationService;

    @PostMapping("/open")
    public ResponseEntity<?> openInIDE(@RequestBody IDELink ideLink) {
        try {
            ideIntegrationService.openInIDE(ideLink);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/available")
    public List<String> getAvailableIDEs() {
        return Arrays.asList("vscode", "intellij", "cursor", "sublime", "atom", "vim");
    }

    @PostMapping("/configure")
    public ResponseEntity<?> configureIDE(@RequestBody Map<String, String> config) {
        try {
            ideIntegrationService.configureIDE(config.get("ide"), config.get("path"));
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/config")
    public Map<String, String> getIDEConfig() {
        return ideIntegrationService.getIDEConfig();
    }

    @GetMapping("/test/{ide}")
    public ResponseEntity<?> testIDEConnection(@PathVariable String ide) {
        try {
            boolean isAvailable = ideIntegrationService.testIDEConnection(ide);
            return ResponseEntity.ok(Map.of("available", isAvailable));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/open-default")
    public ResponseEntity<?> openInDefaultIDE(@RequestBody Map<String, Object> request) {
        try {
            String filePath = (String) request.get("filePath");
            Integer lineNumber = (Integer) request.get("lineNumber");
            ideIntegrationService.openInDefaultIDE(filePath, lineNumber != null ? lineNumber : 1);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/protocols")
    public Map<String, String> getIDEProtocols() {
        Map<String, String> protocols = new HashMap<>();
        protocols.put("vscode", "vscode://file/{file}:{line}");
        protocols.put("intellij", "idea://open?file={file}&line={line}");
        protocols.put("cursor", "cursor://file/{file}:{line}");
        protocols.put("sublime", "subl://{file}:{line}");
        return protocols;
    }

    @PostMapping("/register-protocol")
    public ResponseEntity<?> registerProtocolHandler(@RequestBody Map<String, String> request) {
        try {
            ideIntegrationService.registerProtocolHandler(request.get("ide"), request.get("protocol"));
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/open-multiple")
    public ResponseEntity<?> openMultipleFiles(@RequestBody Map<String, Object> request) {
        try {
            String ide = (String) request.get("ide");
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> files = (List<Map<String, Object>>) request.get("files");
            ideIntegrationService.openMultipleFiles(ide, files);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/recent/{ide}")
    public List<String> getRecentFiles(@PathVariable String ide) {
        return ideIntegrationService.getRecentFiles(ide);
    }

    @DeleteMapping("/recent/{ide}")
    public ResponseEntity<?> clearRecentFiles(@PathVariable String ide) {
        try {
            ideIntegrationService.clearRecentFiles(ide);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/workspace/{ide}")
    public ResponseEntity<?> getWorkspaceInfo(@PathVariable String ide) {
        try {
            Map<String, Object> workspaceInfo = ideIntegrationService.getWorkspaceInfo(ide);
            return ResponseEntity.ok(workspaceInfo);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/terminal")
    public ResponseEntity<?> openTerminal(@RequestBody Map<String, String> request) {
        try {
            ideIntegrationService.openTerminal(request.get("ide"), request.get("workingDirectory"));
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/execute")
    public ResponseEntity<?> executeCommand(@RequestBody Map<String, Object> request) {
        try {
            String ide = (String) request.get("ide");
            String command = (String) request.get("command");
            @SuppressWarnings("unchecked")
            List<String> args = (List<String>) request.get("args");
            ideIntegrationService.executeCommand(ide, command, args);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/status/{ide}")
    public ResponseEntity<?> getIDEStatus(@PathVariable String ide) {
        try {
            Map<String, Object> status = ideIntegrationService.getIDEStatus(ide);
            return ResponseEntity.ok(status);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/restart/{ide}")
    public ResponseEntity<?> restartIDE(@PathVariable String ide) {
        try {
            ideIntegrationService.restartIDE(ide);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/logs/{ide}")
    public ResponseEntity<?> getIDELogs(@PathVariable String ide) {
        try {
            String logs = ideIntegrationService.getIDELogs(ide);
            return ResponseEntity.ok(Map.of("logs", logs));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/default")
    public ResponseEntity<?> setDefaultIDE(@RequestBody Map<String, String> request) {
        try {
            ideIntegrationService.setDefaultIDE(request.get("ide"));
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/default")
    public ResponseEntity<String> getDefaultIDE() {
        try {
            String defaultIDE = ideIntegrationService.getDefaultIDE();
            return ResponseEntity.ok(defaultIDE);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("No default IDE configured");
        }
    }
}
