package com.docker.setudockpk.controller;

import com.docker.setudockpk.model.FileEntry;
import com.docker.setudockpk.service.DockerApiService;
import com.docker.setudockpk.service.FileExplorerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
public class FileExplorerController {

    private final DockerApiService dockerApiService;
    private final FileExplorerService fileExplorerService;

    @GetMapping("/list")
    public ResponseEntity<List<FileEntry>> list(
            @RequestParam String containerId,
            @RequestParam String path) {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.ok(List.of());
            }
            fileExplorerService.initializeDockerAfterSetup();
            return ResponseEntity.ok(fileExplorerService.listDirectory(containerId, path));
        } catch (Exception e) {
            log.warn("list files failed: {}", e.getMessage());
            return ResponseEntity.ok(List.of());
        }
    }

    @GetMapping("/read")
    public ResponseEntity<Map<String, Object>> read(
            @RequestParam String containerId,
            @RequestParam String path) {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.ok(Map.of("path", path, "content", ""));
            }
            fileExplorerService.initializeDockerAfterSetup();
            String content = fileExplorerService.readFile(containerId, path);
            return ResponseEntity.ok(Map.of("path", path, "content", content));
        } catch (Exception e) {
            log.warn("read file failed: {}", e.getMessage());
            return ResponseEntity.ok(Map.of("path", path, "content", ""));
        }
    }

    @PostMapping("/write")
    public ResponseEntity<Map<String, Object>> write(@RequestBody Map<String, String> body) {
        String containerId = body.getOrDefault("containerId", "");
        String path = body.getOrDefault("path", "");
        String content = body.getOrDefault("content", "");
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Docker not ready"));
            }
            fileExplorerService.initializeDockerAfterSetup();
            fileExplorerService.writeFile(containerId, path, content);
            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            log.warn("write file failed: {}", e.getMessage());
            return ResponseEntity.ok(Map.of("success", false, "message", e.getMessage()));
        }
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> upload(
            @RequestParam String containerId,
            @RequestParam String directory,
            @RequestParam("file") MultipartFile file) {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Docker not ready"));
            }
            fileExplorerService.initializeDockerAfterSetup();
            fileExplorerService.uploadFile(containerId, directory, file);
            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            log.warn("upload failed: {}", e.getMessage());
            return ResponseEntity.ok(Map.of("success", false, "message", e.getMessage()));
        }
    }

    @GetMapping("/download")
    public ResponseEntity<Resource> download(
            @RequestParam String containerId,
            @RequestParam String path) {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.noContent().build();
            }
            fileExplorerService.initializeDockerAfterSetup();
            Resource res = fileExplorerService.downloadFile(containerId, path);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .body(res);
        } catch (Exception e) {
            log.warn("download failed: {}", e.getMessage());
            return ResponseEntity.noContent().build();
        }
    }

    @PostMapping("/mkdir")
    public ResponseEntity<Map<String, Object>> createDirectory(@RequestBody Map<String, String> body) {
        String containerId = body.getOrDefault("containerId", "");
        String path = body.getOrDefault("path", "");
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Docker not ready"));
            }
            fileExplorerService.initializeDockerAfterSetup();
            // Simple mkdir command
            fileExplorerService.execInContainer(containerId, "mkdir -p '" + path + "'");
            fileExplorerService.invalidateCache(containerId, path.substring(0, path.lastIndexOf('/')));
            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            log.warn("mkdir failed: {}", e.getMessage());
            return ResponseEntity.ok(Map.of("success", false, "message", e.getMessage()));
        }
    }

    @DeleteMapping("/delete")
    public ResponseEntity<Map<String, Object>> deleteFile(
            @RequestParam String containerId,
            @RequestParam String path) {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Docker not ready"));
            }
            fileExplorerService.initializeDockerAfterSetup();
            fileExplorerService.execInContainer(containerId, "rm -rf '" + path + "'");
            fileExplorerService.invalidateCache(containerId, path.substring(0, path.lastIndexOf('/')));
            return ResponseEntity.ok(Map.of("success", true));
        } catch (Exception e) {
            log.warn("delete failed: {}", e.getMessage());
            return ResponseEntity.ok(Map.of("success", false, "message", e.getMessage()));
        }
    }
}
