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
    /** Latest progress per session, so late listeners and pollers see the current state. */
    private final Map<String, Map<String, Object>> lastProgress = new ConcurrentHashMap<>();
    /** The setup/start job currently running, if any (one at a time). */
    private volatile String runningSession;

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getSetupStatus() {
        log.info(" Setup status requested");
        boolean distroExists = setupService.isDistroExists();
        log.info("📊 Distro exists: {}", distroExists);

        // In progress = a setup job is actually running (not "a progress stream is open",
        // which stayed true forever when the stream was never completed)
        boolean setupInProgress = runningSession != null;
        log.info("📊 Running setup session: {}", runningSession);
        log.info("📊 Setup in progress: {}", setupInProgress);
        
        // Ready means Docker actually answers - not just that the distro's files exist
        boolean ready = distroExists && !setupInProgress && dockerApiService.isDockerReady();
        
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
    public synchronized ResponseEntity<Map<String, String>> startSetup() {
        log.info(" Setup start requested");
        if (runningSession != null) {
            // Refresh/retry while a start is already running: join it instead of starting another
            log.info(" Setup already running - reusing session {}", runningSession);
            return ResponseEntity.ok(Map.of("sessionId", runningSession));
        }
        String sessionId = "setup-" + System.currentTimeMillis();
        runningSession = sessionId;
        log.info(" Created session ID: {}", sessionId);
        sendProgressUpdate(sessionId, WSLDistroSetupService.SetupStatus.CHECKING_DISTRO, 2, "Starting...");

        // Start setup asynchronously
        CompletableFuture.runAsync(() -> {
            log.info(" Starting WSL distro setup asynchronously");
            try {
                boolean success = setupService.setupWSLDistro((status, percentage, details) -> {
                    log.info("📊 Setup progress: {} - {}% - {}", status, percentage, details);
                    sendProgressUpdate(sessionId, status, percentage, details);
                });
                log.info(" Setup completed with result: {}", success);
                // Always finish the session. When the distro already existed, setupWSLDistro
                // returned straight after "Docker daemon ready" (95%) without a COMPLETED
                // event, so the UI stayed at 95% forever.
                if (success) {
                    sendProgressUpdate(sessionId, WSLDistroSetupService.SetupStatus.COMPLETED, 100,
                        "Docker is running");
                } else {
                    sendProgressUpdate(sessionId, WSLDistroSetupService.SetupStatus.ERROR, 0,
                        "Docker could not be started. Check the logs, then use Retry.");
                }
            } catch (Exception e) {
                log.error(" Setup failed with exception", e);
                sendProgressUpdate(sessionId, WSLDistroSetupService.SetupStatus.ERROR, 0,
                    "Setup failed: " + e.getMessage());
            } finally {
                runningSession = null;
            }
        });

        log.info("📤 Returning session ID to client");
        return ResponseEntity.ok(Map.of("sessionId", sessionId));
    }

    /** Latest progress of a session as plain JSON (polling fallback for the progress stream). */
    @GetMapping("/session/{sessionId}")
    public ResponseEntity<Map<String, Object>> getSessionProgress(@PathVariable String sessionId) {
        Map<String, Object> last = lastProgress.get(sessionId);
        if (last == null) {
            return ResponseEntity.ok(Map.of("status", "UNKNOWN", "percentage", 0, "details", ""));
        }
        return ResponseEntity.ok(last);
    }

    private static boolean isFinal(Object status) {
        return WSLDistroSetupService.SetupStatus.COMPLETED.name().equals(status)
            || WSLDistroSetupService.SetupStatus.ERROR.name().equals(status);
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
        
        // Send initial connection confirmation, then replay the current state: events sent
        // before the browser connected used to be dropped ("No SSE emitter found").
        try {
            emitter.send(SseEmitter.event()
                .name("connected")
                .data(Map.of("message", "Connected to progress updates", "sessionId", sessionId)));
            Map<String, Object> last = lastProgress.get(sessionId);
            if (last != null) {
                emitter.send(SseEmitter.event().name("progress").data(last));
                if (isFinal(last.get("status"))) {
                    emitter.complete();
                    activeEmitters.remove(sessionId);
                }
            }
        } catch (Exception e) {
            log.error("Failed to send initial SSE message", e);
        }

        return emitter;
    }
    
    private void sendProgressUpdate(String sessionId, WSLDistroSetupService.SetupStatus status,
                                  int percentage, String details) {
        Map<String, Object> data = Map.of(
            "status", status.name(),
            "message", status.getMessage(),
            "percentage", percentage,
            "details", details != null ? details : "",
            "timestamp", System.currentTimeMillis()
        );
        lastProgress.put(sessionId, data);

        SseEmitter emitter = activeEmitters.get(sessionId);
        if (emitter != null) {
            try {
                log.info("📤 Sending progress update: {} - {}% - {}", status, percentage, details);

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
            log.debug("No SSE listener yet for session {} (state kept for replay)", sessionId);
        }
    }
    
    @GetMapping("/test-urls")
    public ResponseEntity<String> testUrls() {
        log.info("🧪 Testing binary URLs endpoint called");
        binaryResourceManager.testUrls();
        return ResponseEntity.ok("URL test completed - check logs for results");
    }
}
