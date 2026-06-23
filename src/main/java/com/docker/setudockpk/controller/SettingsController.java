package com.docker.setudockpk.controller;

import com.docker.setudockpk.model.*;
import com.docker.setudockpk.service.SettingsService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/settings")
@CrossOrigin(origins = "*")
public class SettingsController {

    private static final Logger log = LoggerFactory.getLogger(SettingsController.class);

    @Autowired
    private SettingsService settingsService;

    // AI Settings endpoints
    @GetMapping("/ai")
    public ResponseEntity<AiSettingsDto> getAiSettings() {
        try {
            AiSettingsDto settings = settingsService.getAiSettings();
            return ResponseEntity.ok(settings);
        } catch (Exception e) {
            log.error("Error getting AI settings", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/ai")
    public ResponseEntity<ApiResponse> saveAiSettings(@RequestBody AiSettingsDto settings) {
        try {
            settingsService.saveAiSettings(settings);
            log.info("AI settings saved successfully");
            return ResponseEntity.ok(new ApiResponse(true, "AI settings saved successfully"));
        } catch (Exception e) {
            log.error("Error saving AI settings", e);
            return ResponseEntity.internalServerError()
                .body(new ApiResponse(false, "Failed to save AI settings: " + e.getMessage()));
        }
    }

    @PostMapping("/ai/test")
    public ResponseEntity<ApiResponse> testAiConnection(@RequestBody AiSettingsDto settings) {
        try {
            boolean success = settingsService.testAiConnection(settings);
            if (success) {
                return ResponseEntity.ok(new ApiResponse(true, "AI connection test successful"));
            } else {
                return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, "AI connection test failed"));
            }
        } catch (Exception e) {
            log.error("Error testing AI connection", e);
            return ResponseEntity.internalServerError()
                .body(new ApiResponse(false, "AI connection test failed: " + e.getMessage()));
        }
    }

    // IDE Settings endpoints
    @GetMapping("/ide")
    public ResponseEntity<IdeSettingsDto> getIdeSettings() {
        try {
            IdeSettingsDto settings = settingsService.getIdeSettings();
            return ResponseEntity.ok(settings);
        } catch (Exception e) {
            log.error("Error getting IDE settings", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/ide")
    public ResponseEntity<ApiResponse> saveIdeSettings(@RequestBody IdeSettingsDto settings) {
        try {
            settingsService.saveIdeSettings(settings);
            log.info("IDE settings saved successfully");
            return ResponseEntity.ok(new ApiResponse(true, "IDE settings saved successfully"));
        } catch (Exception e) {
            log.error("Error saving IDE settings", e);
            return ResponseEntity.internalServerError()
                .body(new ApiResponse(false, "Failed to save IDE settings: " + e.getMessage()));
        }
    }

    @PostMapping("/ide/test")
    public ResponseEntity<ApiResponse> testIdeIntegration(@RequestBody IdeSettingsDto settings) {
        try {
            boolean success = settingsService.testIdeIntegration(settings);
            if (success) {
                return ResponseEntity.ok(new ApiResponse(true, "IDE integration test successful"));
            } else {
                return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, "IDE integration test failed"));
            }
        } catch (Exception e) {
            log.error("Error testing IDE integration", e);
            return ResponseEntity.internalServerError()
                .body(new ApiResponse(false, "IDE integration test failed: " + e.getMessage()));
        }
    }

    // VM Settings endpoints
    @GetMapping("/vm")
    public ResponseEntity<VmSettingsDto> getVmSettings() {
        try {
            VmSettingsDto settings = settingsService.getVmSettings();
            return ResponseEntity.ok(settings);
        } catch (Exception e) {
            log.error("Error getting VM settings", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/vm")
    public ResponseEntity<ApiResponse> saveVmSettings(@RequestBody VmSettingsDto settings) {
        try {
            settingsService.saveVmSettings(settings);
            log.info("VM settings saved successfully");
            return ResponseEntity.ok(new ApiResponse(true, "VM settings saved successfully"));
        } catch (Exception e) {
            log.error("Error saving VM settings", e);
            return ResponseEntity.internalServerError()
                .body(new ApiResponse(false, "Failed to save VM settings: " + e.getMessage()));
        }
    }

    @PostMapping("/vm/apply")
    public ResponseEntity<ApiResponse> applyVmSettings(@RequestBody VmSettingsDto settings) {
        try {
            boolean success = settingsService.applyVmSettings(settings);
            if (success) {
                return ResponseEntity.ok(new ApiResponse(true, "VM settings applied successfully"));
            } else {
                return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, "Failed to apply VM settings"));
            }
        } catch (Exception e) {
            log.error("Error applying VM settings", e);
            return ResponseEntity.internalServerError()
                .body(new ApiResponse(false, "Failed to apply VM settings: " + e.getMessage()));
        }
    }

    @PostMapping("/vm/reset")
    public ResponseEntity<ApiResponse> resetVmSettings() {
        try {
            settingsService.resetVmSettings();
            log.info("VM settings reset to defaults");
            return ResponseEntity.ok(new ApiResponse(true, "VM settings reset to defaults"));
        } catch (Exception e) {
            log.error("Error resetting VM settings", e);
            return ResponseEntity.internalServerError()
                .body(new ApiResponse(false, "Failed to reset VM settings: " + e.getMessage()));
        }
    }

    // IDE Command execution endpoint
    @PostMapping("/ide/execute")
    public ResponseEntity<ApiResponse> executeIdeCommand(@RequestBody Map<String, String> request) {
        try {
            String command = request.get("command");
            if (command == null || command.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, "Command is required"));
            }

            boolean success = settingsService.executeIdeCommand(command);
            if (success) {
                return ResponseEntity.ok(new ApiResponse(true, "IDE command executed successfully"));
            } else {
                return ResponseEntity.badRequest()
                    .body(new ApiResponse(false, "Failed to execute IDE command"));
            }
        } catch (Exception e) {
            log.error("Error executing IDE command", e);
            return ResponseEntity.internalServerError()
                .body(new ApiResponse(false, "Failed to execute IDE command: " + e.getMessage()));
        }
    }

    // Get all settings
    @GetMapping("/all")
    public ResponseEntity<AllSettingsDto> getAllSettings() {
        try {
            AllSettingsDto allSettings = settingsService.getAllSettings();
            return ResponseEntity.ok(allSettings);
        } catch (Exception e) {
            log.error("Error getting all settings", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    // Save all settings
    @PostMapping("/all")
    public ResponseEntity<ApiResponse> saveAllSettings(@RequestBody AllSettingsDto settings) {
        try {
            settingsService.saveAllSettings(settings);
            log.info("All settings saved successfully");
            return ResponseEntity.ok(new ApiResponse(true, "All settings saved successfully"));
        } catch (Exception e) {
            log.error("Error saving all settings", e);
            return ResponseEntity.internalServerError()
                .body(new ApiResponse(false, "Failed to save settings: " + e.getMessage()));
        }
    }
}
