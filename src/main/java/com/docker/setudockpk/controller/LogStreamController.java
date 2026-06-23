package com.docker.setudockpk.controller;

import com.docker.setudockpk.model.LogLine;
import com.docker.setudockpk.service.DockerLogService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;

@RestController
@RequestMapping("/api/containers/{id}/logs")
public class LogStreamController {

    @Autowired
    private DockerLogService dockerLogService;

    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamLogs(
            @PathVariable String id,
            @RequestParam(required = false) Long since,
            @RequestParam(required = false) Long until,
            @RequestParam(required = false, defaultValue = "false") boolean follow,
            @RequestParam(required = false) Integer tail
    ) throws IOException {
        SseEmitter emitter = new SseEmitter(Long.MAX_VALUE);
        dockerLogService.streamLogs(id, since, until, follow, tail, logLine -> {
            try {
                emitter.send(SseEmitter.event().data(logLine));
            } catch (IOException e) {
                emitter.completeWithError(e);
            }
        });
        emitter.onCompletion(() -> emitter.complete());
        emitter.onTimeout(() -> emitter.complete());
        return emitter;
    }
}
