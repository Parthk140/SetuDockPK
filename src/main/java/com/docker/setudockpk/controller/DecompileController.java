package com.docker.setudockpk.controller;

import com.docker.setudockpk.service.DecompileService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/decompile")
@RequiredArgsConstructor
public class DecompileController {

    private final DecompileService decompileService;

    @PostMapping
    public ResponseEntity<Map<String, Object>> decompile(@RequestBody Map<String, String> body) {
        String containerId = body.getOrDefault("containerId", "");
        String path = body.getOrDefault("path", "");

        DecompileService.DecompileResult result = decompileService.decompile(containerId, path);
        if (!result.success()) {
            return ResponseEntity.ok(Map.of(
                    "success", false,
                    "path", result.path(),
                    "content", "",
                    "mode", result.mode(),
                    "message", result.message()
            ));
        }

        return ResponseEntity.ok(Map.of(
                "success", true,
                "path", result.path(),
                "content", result.content(),
                "mode", result.mode(),
                "message", ""
        ));
    }
}
