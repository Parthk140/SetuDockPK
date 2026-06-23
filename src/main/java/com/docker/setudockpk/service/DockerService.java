package com.docker.setudockpk.service;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.command.ExecCreateCmdResponse;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.Info;
import com.github.dockerjava.core.DefaultDockerClientConfig;
import com.github.dockerjava.core.DockerClientBuilder;
import com.github.dockerjava.core.DockerClientConfig;
import com.github.dockerjava.core.command.ExecStartResultCallback;
import com.github.dockerjava.httpclient5.ApacheDockerHttpClient;
import com.github.dockerjava.transport.DockerHttpClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
public class DockerService {

    
    @Autowired
    private MobyManager mobyManager;

    private DockerClient dockerClient;
    private boolean isInitialized = false;

    public void initializeDockerAfterSetup() {
        try {
            log.info(" Initializing Docker service with Moby runtime...");
            
            // Start Moby runtime if not running
            if (!mobyManager.isRunning()) {
                log.info(" Starting Moby runtime...");
                if (!mobyManager.startMobyEngine()) {
                    log.warn(" Failed to start Moby runtime, cannot initialize service");
                    return;
                }
            }

            // Initialize Docker client
            initializeDockerClient();
            
            if (dockerClient != null) {
                isInitialized = true;
                log.info(" Docker service initialized successfully with Moby runtime");
            }
            
        } catch (Exception e) {
            log.error(" Failed to initialize Docker service with Moby runtime", e);
        }
    }

    private void initializeDockerClient() {
        try {
            log.info(" Initializing Docker client...");
            
            // Create Docker client configuration
            DockerClientConfig config = DefaultDockerClientConfig.createDefaultConfigBuilder()
                    .withDockerHost("tcp://localhost:2375")
                    .build();

            // Create HTTP client with timeout
            DockerHttpClient httpClient = new ApacheDockerHttpClient.Builder()
                    .dockerHost(config.getDockerHost())
                    .maxConnections(100)
                    .connectionTimeout(Duration.ofSeconds(30))
                    .responseTimeout(Duration.ofSeconds(45))
                    .build();

            // Build Docker client
            dockerClient = DockerClientBuilder.getInstance(config)
                    .withDockerHttpClient(httpClient)
                    .build();

            // Test connection
            Info info = dockerClient.infoCmd().exec();
            log.info(" Docker client connected successfully. Docker version: {}", info.getServerVersion());
            
        } catch (Exception e) {
            log.error(" Failed to initialize Docker client", e);
            dockerClient = null;
        }
    }

    public boolean isDockerReady() {
        if (!isInitialized || dockerClient == null) {
            return false;
        }
        
        try {
            dockerClient.pingCmd().exec();
            return true;
        } catch (Exception e) {
            log.warn(" Docker client not ready: {}", e.getMessage());
            return false;
        }
    }

    public List<Container> listContainers() {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot list containers");
            return List.of();
        }
        
        try {
            return dockerClient.listContainersCmd().withShowAll(true).exec();
        } catch (Exception e) {
            log.error(" Failed to list containers", e);
            return List.of();
        }
    }

    public CreateContainerResponse createContainer(String imageName, String containerName) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot create container");
            return null;
        }
        
        try {
            log.info(" Creating container: {} from image: {}", containerName, imageName);
            
            return dockerClient.createContainerCmd(imageName)
                    .withName(containerName)
                    .exec();
                    
        } catch (Exception e) {
            log.error(" Failed to create container: {}", e.getMessage());
            return null;
        }
    }

    public boolean startContainer(String containerId) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot start container");
            return false;
        }
        
        try {
            log.info(" Starting container: {}", containerId);
            dockerClient.startContainerCmd(containerId).exec();
            log.info(" Container started: {}", containerId);
            return true;
        } catch (Exception e) {
            log.error(" Failed to start container: {}", e.getMessage());
            return false;
        }
    }

    public boolean stopContainer(String containerId) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot stop container");
            return false;
        }
        
        try {
            log.info(" Stopping container: {}", containerId);
            dockerClient.stopContainerCmd(containerId).exec();
            log.info(" Container stopped: {}", containerId);
            return true;
        } catch (Exception e) {
            log.error(" Failed to stop container: {}", e.getMessage());
            return false;
        }
    }

    public boolean removeContainer(String containerId) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot remove container");
            return false;
        }
        
        try {
            log.info(" Removing container: {}", containerId);
            dockerClient.removeContainerCmd(containerId).exec();
            log.info(" Container removed: {}", containerId);
            return true;
        } catch (Exception e) {
            log.error(" Failed to remove container: {}", e.getMessage());
            return false;
        }
    }

    public String executeCommand(String containerId, String command) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot execute command");
            return "Error: Docker not ready";
        }
        
        try {
            log.info(" Executing command in container {}: {}", containerId, command);
            
            // Create exec command
            ExecCreateCmdResponse execCreateCmdResponse = dockerClient.execCreateCmd(containerId)
                    .withCmd("sh", "-c", command)
                    .withAttachStdout(true)
                    .withAttachStderr(true)
                    .exec();

            // Execute command and capture output
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            ByteArrayOutputStream errorStream = new ByteArrayOutputStream();

            dockerClient.execStartCmd(execCreateCmdResponse.getId())
                    .exec(new ExecStartResultCallback(outputStream, errorStream))
                    .awaitCompletion();

            String output = outputStream.toString();
            String error = errorStream.toString();

            if (!error.isEmpty()) {
                log.warn(" Command execution produced errors: {}", error);
            }

            log.info(" Command executed successfully");
            return output.isEmpty() ? "Command executed successfully" : output;
            
        } catch (Exception e) {
            log.error(" Failed to execute command: {}", e.getMessage());
            return "Error: " + e.getMessage();
        }
    }

    public CompletableFuture<String> executeCommandAsync(String containerId, String command) {
        return CompletableFuture.supplyAsync(() -> executeCommand(containerId, command));
    }

    public Info getDockerInfo() {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot get info");
            return null;
        }
        
        try {
            return dockerClient.infoCmd().exec();
        } catch (Exception e) {
            log.error(" Failed to get Docker info: {}", e.getMessage());
            return null;
        }
    }

    public String getDockerVersion() {
        if (!isDockerReady()) {
            return "Docker not ready";
        }
        
        try {
            Info info = dockerClient.infoCmd().exec();
            return info.getServerVersion();
        } catch (Exception e) {
            log.error(" Failed to get Docker version: {}", e.getMessage());
            return "Unknown";
        }
    }

    public boolean pullImage(String imageName) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot pull image");
            return false;
        }
        
        try {
            log.info(" Pulling image: {}", imageName);
            dockerClient.pullImageCmd(imageName).start().awaitCompletion();
            log.info(" Image pulled successfully: {}", imageName);
            return true;
        } catch (Exception e) {
            log.error(" Failed to pull image: {}", e.getMessage());
            return false;
        }
    }

    public CompletableFuture<Boolean> pullImageAsync(String imageName) {
        return CompletableFuture.supplyAsync(() -> pullImage(imageName));
    }

    public void cleanup() {
        if (dockerClient != null) {
            try {
                dockerClient.close();
                log.info(" Docker client closed");
            } catch (Exception e) {
                log.error(" Error closing Docker client: {}", e.getMessage());
            }
            dockerClient = null;
        }
        isInitialized = false;
    }
}

