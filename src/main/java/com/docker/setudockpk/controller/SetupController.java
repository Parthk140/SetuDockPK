package com.docker.setudockpk.controller;

import com.docker.setudockpk.service.WSLDistroSetupService;
import com.docker.setudockpk.service.BinaryResourceManager;
import com.docker.setudockpk.service.DockerApiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/setup")
@RequiredArgsConstructor
public class SetupController {
    
    private final WSLDistroSetupService setupService;
    private final DockerApiService dockerApiService;
    private final BinaryResourceManager binaryResourceManager;
    private final Map<String, SseEmitter> activeEmitters = new ConcurrentHashMap<>();
    
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getSetupStatus() {
        log.info(" Setup status requested");
        boolean distroExists = setupService.isDistroExists();
        log.info("📊 Distro exists: {}", distroExists);
        
        // Check if setup is currently in progress
        boolean setupInProgress = !activeEmitters.isEmpty();
        log.info("📊 Active setup sessions: {}", activeEmitters.size());
        log.info("📊 Setup in progress: {}", setupInProgress);
        
        boolean ready = false;
        if (distroExists && !setupInProgress) {
            ready = setupService.verifyExistingDistro();
            if (!ready) {
                log.info("⚙ verifyExistingDistro() failed; checking Docker readiness");
                ready = dockerApiService.isDockerReady();
            }
        }
        
        // If setup is in progress, always return setupRequired=true
        boolean setupRequired = setupInProgress || !ready;
        
        Map<String, Object> status = Map.of(
            "distroExists", distroExists,
            "setupRequired", setupRequired,
            "setupInProgress", setupInProgress,
            "timestamp", System.currentTimeMillis()
        );
        log.info("📤 Returning status: {}", status);
        return ResponseEntity.ok(status);
    }
    
    @PostMapping("/start")
    public ResponseEntity<Map<String, String>> startSetup() {
        log.info(" Setup start requested");
        String sessionId = "setup-" + System.currentTimeMillis();
        log.info(" Created session ID: {}", sessionId);
        
        // Start setup asynchronously
        CompletableFuture.runAsync(() -> {
            log.info(" Starting WSL distro setup asynchronously");
            try {
                boolean success = setupService.setupWSLDistro(new WSLDistroSetupService.ProgressCallback() {
                    @Override
                    public void onProgress(WSLDistroSetupService.SetupStatus status, int percentage, String details) {
                        log.info("📊 Setup progress: {} - {}% - {}", status, percentage, details);
                        sendProgressUpdate(sessionId, status, percentage, details);
                    }
                });
                
                log.info(" Setup completed with result: {}", success);
            } catch (Exception e) {
                log.error(" Setup failed with exception", e);
                sendProgressUpdate(sessionId, WSLDistroSetupService.SetupStatus.ERROR, 0, 
                    "Setup failed: " + e.getMessage());
            }
        });
        
        log.info("📤 Returning session ID to client");
        return ResponseEntity.ok(Map.of("sessionId", sessionId));
    }
    
    @GetMapping("/progress/{sessionId}")
    public SseEmitter getProgressUpdates(@PathVariable String sessionId) {
        log.info("📡 SSE connection requested for session: {}", sessionId);
        
        SseEmitter emitter = new SseEmitter(1800000L); // 30 minutes timeout for long setup operations
        
        activeEmitters.put(sessionId, emitter);
        log.info("📊 Active SSE connections: {}", activeEmitters.size());
        
        emitter.onCompletion(() -> {
            log.info(" SSE connection completed for session: {}", sessionId);
            activeEmitters.remove(sessionId);
        });
        
        emitter.onTimeout(() -> {
            log.warn("⏰ SSE connection timed out for session: {}", sessionId);
            activeEmitters.remove(sessionId);
        });
        
        emitter.onError((ex) -> {
            log.error(" SSE connection error for session {}: {}", sessionId, ex.getMessage());
            activeEmitters.remove(sessionId);
        });
        
        // Send initial connection confirmation
        try {
            emitter.send(SseEmitter.event()
                .name("connected")
                .data(Map.of("message", "Connected to progress updates", "sessionId", sessionId)));
        } catch (Exception e) {
            log.error("Failed to send initial SSE message", e);
        }
        
        return emitter;
    }
    
    private void sendProgressUpdate(String sessionId, WSLDistroSetupService.SetupStatus status, 
                                  int percentage, String details) {
        SseEmitter emitter = activeEmitters.get(sessionId);
        if (emitter != null) {
            try {
                log.info("📤 Sending progress update: {} - {}% - {}", status, percentage, details);
                
                Map<String, Object> data = Map.of(
                    "status", status.name(),
                    "message", status.getMessage(),
                    "percentage", percentage,
                    "details", details != null ? details : "",
                    "timestamp", System.currentTimeMillis()
                );
                
                emitter.send(SseEmitter.event()
                    .name("progress")
                    .data(data));
                
                // Complete emitter on final status
                if (status == WSLDistroSetupService.SetupStatus.COMPLETED || 
                    status == WSLDistroSetupService.SetupStatus.ERROR) {
                    log.info("🏁 Setup finished with status: {}, completing SSE", status);
                    emitter.complete();
                    activeEmitters.remove(sessionId);
                }
                
            } catch (IOException e) {
                log.error(" Failed to send progress update for session {}: {}", sessionId, e.getMessage());
                try {
                    emitter.completeWithError(e);
                } catch (Exception ignored) {}
                activeEmitters.remove(sessionId);
            } catch (Exception e) {
                log.error(" Unexpected error sending progress update for session {}: {}", sessionId, e.getMessage());
                try {
                    emitter.completeWithError(e);
                } catch (Exception ignored) {}
                activeEmitters.remove(sessionId);
            }
        } else {
            log.warn(" No SSE emitter found for session: {}", sessionId);
        }
    }
    
    @GetMapping("/test-urls")
    public ResponseEntity<String> testUrls() {
        log.info("🧪 Testing binary URLs endpoint called");
        binaryResourceManager.testUrls();
        return ResponseEntity.ok("URL test completed - check logs for results");
    }
}
