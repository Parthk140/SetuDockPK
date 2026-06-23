package com.docker.setudockpk.service;

import com.docker.setudockpk.model.LogLine;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.ExecCreateCmdResponse;
import com.github.dockerjava.api.command.InspectExecResponse;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.api.model.StreamType;
import com.github.dockerjava.core.command.ExecStartResultCallback;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.function.Consumer;

@Service
@Slf4j
public class DockerLogService {

    @Autowired
    private DockerClientFactory dockerClientFactory;

    private DockerClient dockerClient;
    private boolean dockerAvailable = false;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public DockerLogService() {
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
            log.info("Docker client initialization temporarily disabled for log service");
            this.dockerAvailable = false;
        } catch (Exception e) {
            log.warn("Failed to initialize Docker client for log service: " + e.getMessage());
            this.dockerAvailable = false;
        }
    }
    
    public void initializeDockerAfterSetup() {
        log.info("Initializing Docker client after setup for log service");
        try {
            // Use the factory to create Docker client with Apache HTTP client transport
            this.dockerClient = dockerClientFactory.createDockerClient();
            this.dockerAvailable = dockerClientFactory.testConnection(this.dockerClient);
            
            if (this.dockerAvailable) {
                log.info("Docker client initialized successfully for log service");
            } else {
                log.warn("Docker client created but connection test failed");
            }
        } catch (Exception e) {
            log.warn("Failed to initialize Docker client for log service: " + e.getMessage());
            this.dockerAvailable = false;
        }
    }

    public void streamLogs(
            String containerId,
            Long since,
            Long until,
            boolean follow,
            Integer tail,
            Consumer<LogLine> lineConsumer
    ) throws IOException {
        if (!dockerAvailable || dockerClient == null) {
            throw new IllegalStateException("Docker is not available. Please complete the first-time setup to configure Docker.");
        }
        
        dockerClient.logContainerCmd(containerId)
                .withStdOut(true)
                .withStdErr(true)
                .withSince(Math.toIntExact(since))
                .withUntil(Math.toIntExact(until))
                .withFollowStream(follow)
                .withTail(tail)
                .exec(new ResultCallback.Adapter<Frame>() {
                    @Override
                    public void onNext(Frame frame) {
                        try {
                            String line = new String(frame.getPayload());
                            LogLine logLine = new LogLine();
                            logLine.setContainerId(containerId);
                            logLine.setRaw(line);
                            logLine.setTimestamp(Instant.now().toEpochMilli());

                            if (frame.getStreamType() == StreamType.STDOUT) {
                                logLine.setStdout(line);
                                logLine.setIsStdout(true);
                            } else if (frame.getStreamType() == StreamType.STDERR) {
                                logLine.setStderr(line);
                                logLine.setIsStdout(false);
                            }

                            // Try to parse as JSON
                            try {
                                Object json = objectMapper.readValue(line, Object.class);
                                logLine.setJson(json);
                            } catch (Exception e) {
                                // Not JSON, leave as null
                            }

                            lineConsumer.accept(logLine);
                        } catch (Exception e) {
                            log.error("Error processing log frame", e);
                        }
                    }

                    @Override
                    public void onError(Throwable throwable) {
                        log.error("Log stream error", throwable);
                    }

                    @Override
                    public void onComplete() {
                        log.info("Log stream completed for container {}", containerId);
                    }
                    // Add to DockerLogService.java

                });
    }
    private String execInContainer(String containerId, String command) throws IOException {
        if (!dockerAvailable || dockerClient == null) {
            throw new IllegalStateException("Docker is not available. Please complete the first-time setup to configure Docker.");
        }
        
        ExecCreateCmdResponse execCreateCmdResponse = dockerClient.execCreateCmd(containerId)
                .withCmd("sh", "-c", command)
                .withAttachStdout(true)
                .withAttachStderr(true)
                .exec();

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ByteArrayOutputStream errorStream = new ByteArrayOutputStream();

        try {
            dockerClient.execStartCmd(execCreateCmdResponse.getId())
                    .exec(new ExecStartResultCallback(outputStream, errorStream))
                    .awaitCompletion();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Command interrupted", e);
        }

        InspectExecResponse inspectResponse = dockerClient.inspectExecCmd(execCreateCmdResponse.getId()).exec();
        if (inspectResponse.getExitCode() != null && inspectResponse.getExitCode() != 0) {
            throw new IOException("Command failed: exit code " + inspectResponse.getExitCode() +
                    "\nstderr: " + errorStream.toString(StandardCharsets.UTF_8));
        }
        return outputStream.toString(StandardCharsets.UTF_8).trim();
    }
    public String readRecentLogs(String containerId, int lines) throws IOException {
        if (!dockerAvailable || dockerClient == null) {
            throw new IllegalStateException("Docker is not available. Please complete the first-time setup to configure Docker.");
        }
        
        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            final boolean[] completed = {false};
            final String[] errorMessage = {null};
            
            // Use Docker Java API with callback
            ResultCallback<Frame> callback = new ResultCallback.Adapter<Frame>() {
                @Override
                public void onNext(Frame frame) {
                    try {
                        String line = new String(frame.getPayload(), StandardCharsets.UTF_8);
                        outputStream.write(line.getBytes(StandardCharsets.UTF_8));
                        outputStream.write('\n');
                    } catch (IOException e) {
                        log.error("Error writing log frame", e);
                    }
                }
                
                @Override
                public void onError(Throwable throwable) {
                    log.error("Log stream error", throwable);
                    errorMessage[0] = throwable.getMessage();
                    completed[0] = true;
                }
                
                @Override
                public void onComplete() {
                    log.debug("Log stream completed for container {}", containerId);
                    completed[0] = true;
                }
            };
            
            // Execute the log command
            dockerClient.logContainerCmd(containerId)
                    .withStdOut(true)
                    .withStdErr(true)
                    .withTail(lines)
                    .exec(callback);
            
            // Wait for completion with timeout
            long timeout = 5000; // 5 seconds
            long startTime = System.currentTimeMillis();
            while (!completed[0] && (System.currentTimeMillis() - startTime) < timeout) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            
            if (errorMessage[0] != null) {
                throw new IOException("Log stream error: " + errorMessage[0]);
            }
            
            return outputStream.toString(StandardCharsets.UTF_8).trim();
            
        } catch (Exception e) {
            log.error("Failed to read logs for container {}: {}", containerId, e.getMessage());
            return "Error reading logs: " + e.getMessage();
        }
    }
    private String escapeShellArg(String arg) {
        // Safely escape any single quote for POSIX shells
        return arg.replace("'", "'\\''");
    }

}
