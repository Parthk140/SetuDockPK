package com.docker.setudockpk.service;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.command.ExecCreateCmdResponse;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.Image;
import com.github.dockerjava.api.model.Info;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Slf4j
@Service
public class DockerApiService {

    @Autowired
    private MobyManager mobyManager;
    
    @Autowired
    private DockerClientFactory dockerClientFactory;

    private DockerClient dockerClient;
    private boolean isInitialized = false;

    public void initializeDockerClient() {
        try {
            log.info(" Initializing Docker API client...");
            
            // Use the factory to create Docker client with Apache HTTP client transport
            dockerClient = dockerClientFactory.createDockerClient();
            
            // Test connection
            try {
                dockerClient.pingCmd().exec();
                isInitialized = true;
                log.info(" Docker API client initialized successfully");
            } catch (Exception e) {
                log.warn(" Docker API not ready yet: {}", e.getMessage());
                log.info(" Docker API will be available once Docker Engine starts");
                isInitialized = false;
            }
            
        } catch (Exception e) {
            log.error(" Failed to initialize Docker API client: {}", e.getMessage());
            dockerClient = null;
        }
    }

    public boolean isDockerReady() {
        if (!isInitialized || dockerClient == null) {
            // Lazy init on first check
            initializeDockerClient();
            if (!isInitialized || dockerClient == null) {
                return false;
            }
        }
        
        try {
            dockerClient.pingCmd().exec();
            return true;
        } catch (Exception e) {
            log.warn(" Docker client not ready: {}", e.getMessage());
            return false;
        }
    }

    // Container Management Methods

    public List<Container> listContainers() {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot list containers");
            return List.of();
        }
        
        try {
            return dockerClient.listContainersCmd().withShowAll(true).exec();
        } catch (Exception e) {
            log.error(" Failed to list containers: {}", e.getMessage());
            return List.of();
        }
    }

    public List<Container> listRunningContainers() {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot list running containers");
            return List.of();
        }
        
        try {
            return dockerClient.listContainersCmd().withShowAll(false).exec();
        } catch (Exception e) {
            log.error(" Failed to list running containers: {}", e.getMessage());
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

    public CreateContainerResponse createContainer(String imageName, String containerName, String[] cmd, String[] env) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot create container");
            return null;
        }
        
        try {
            log.info(" Creating container: {} from image: {} with custom config", containerName, imageName);
            
            return dockerClient.createContainerCmd(imageName)
                    .withName(containerName)
                    .withCmd(cmd)
                    .withEnv(env)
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
            log.info(" Container started successfully: {}", containerId);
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
            log.info(" Container stopped successfully: {}", containerId);
            return true;
        } catch (Exception e) {
            log.error(" Failed to stop container: {}", e.getMessage());
            return false;
        }
    }

    public boolean restartContainer(String containerId) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot restart container");
            return false;
        }
        
        try {
            log.info(" Restarting container: {}", containerId);
            dockerClient.restartContainerCmd(containerId).exec();
            log.info(" Container restarted successfully: {}", containerId);
            return true;
        } catch (Exception e) {
            log.error(" Failed to restart container: {}", e.getMessage());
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
            log.info(" Container removed successfully: {}", containerId);
            return true;
        } catch (Exception e) {
            log.error(" Failed to remove container: {}", e.getMessage());
            return false;
        }
    }

    public boolean removeContainer(String containerId, boolean force) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot remove container");
            return false;
        }
        
        try {
            log.info(" Removing container: {} (force: {})", containerId, force);
            dockerClient.removeContainerCmd(containerId).withForce(force).exec();
            log.info(" Container removed successfully: {}", containerId);
            return true;
        } catch (Exception e) {
            log.error(" Failed to remove container: {}", e.getMessage());
            return false;
        }
    }

    // Image Management Methods

    public List<Image> listImages() {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot list images");
            return List.of();
        }
        
        try {
            return dockerClient.listImagesCmd().exec();
        } catch (Exception e) {
            log.error(" Failed to list images: {}", e.getMessage());
            return List.of();
        }
    }

    public boolean pullImage(String imageName) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot pull image");
            return false;
        }
        
        try {
            log.info(" Pulling image: {}", imageName);
            dockerClient.pullImageCmd(imageName).exec(new com.github.dockerjava.core.command.PullImageResultCallback()).awaitCompletion();
            log.info(" Image pulled successfully: {}", imageName);
            return true;
        } catch (Exception e) {
            log.error(" Failed to pull image: {}", e.getMessage());
            return false;
        }
    }

    public boolean removeImage(String imageId) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot remove image");
            return false;
        }
        
        try {
            log.info(" Removing image: {}", imageId);
            dockerClient.removeImageCmd(imageId).exec();
            log.info(" Image removed successfully: {}", imageId);
            return true;
        } catch (Exception e) {
            log.error(" Failed to remove image: {}", e.getMessage());
            return false;
        }
    }

    // Utility Methods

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
                    .exec(new com.github.dockerjava.core.command.ExecStartResultCallback(outputStream, errorStream))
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
        log.info("🔍 DockerApiService: Getting Docker info...");
        
        if (!isDockerReady()) {
            log.warn("❌ DockerApiService: Docker not ready, cannot get info");
            return null;
        }
        
        try {
            log.info("🐳 DockerApiService: Executing dockerClient.infoCmd().exec()...");
            Info info = dockerClient.infoCmd().exec();
            log.info("✅ DockerApiService: Docker info retrieved successfully");
            log.info("📋 DockerApiService: Docker Info object: {}", info);
            log.info("📊 DockerApiService: Docker Info class: {}", info.getClass().getName());
            
            // Try to log some basic info if available
            try {
                log.info("📊 DockerApiService: Docker Info toString: {}", info.toString());
            } catch (Exception ex) {
                log.info("⚠️ DockerApiService: Could not get toString of Docker Info");
            }
            
            return info;
        } catch (Exception e) {
            log.error("❌ DockerApiService: Failed to get Docker info: {}", e.getMessage(), e);
            return null;
        }
    }

    public String getDockerVersion() {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot get version");
            return "Unknown";
        }
        
        try {
            return dockerClient.versionCmd().exec().getVersion();
        } catch (Exception e) {
            log.error(" Failed to get Docker version: {}", e.getMessage());
            return "Unknown";
        }
    }

    public String getContainerLogs(String containerId) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot get container logs");
            return "Error: Docker not ready";
        }
        
        try {
            log.info(" Getting logs for container: {}", containerId);
            
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            dockerClient.logContainerCmd(containerId)
                    .withStdOut(true)
                    .withStdErr(true)
                    .exec(new com.github.dockerjava.core.command.LogContainerResultCallback())
                    .awaitCompletion();
            
            String logs = outputStream.toString();
            log.info(" Retrieved logs for container: {}", containerId);
            return logs;
            
        } catch (Exception e) {
            log.error(" Failed to get container logs: {}", e.getMessage());
            return "Error: " + e.getMessage();
        }
    }

    public String getContainerStats(String containerId) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot get container stats");
            return "Error: Docker not ready";
        }
        
        try {
            log.info(" Getting stats for container: {}", containerId);
            
            // This would require implementing a custom callback for stats
            // For now, return a placeholder
            return "Container stats not yet implemented";
            
        } catch (Exception e) {
            log.error(" Failed to get container stats: {}", e.getMessage());
            return "Error: " + e.getMessage();
        }
    }

    public com.docker.setudockpk.model.ContainerStatsDto getContainerStatsDto(String containerId) {
        if (!isDockerReady()) {
            log.warn(" Docker not ready, cannot get container stats");
            return new com.docker.setudockpk.model.ContainerStatsDto();
        }
        
        try {
            log.debug(" Getting stats for container: {}", containerId);
            
            // For now, return mock data since Docker stats API is complex to implement
            // In a real implementation, you would use dockerClient.statsCmd(containerId)
            // and parse the JSON response to extract CPU, memory, and network stats
            
            // Mock realistic data for demo purposes
            double cpuUsage = Math.random() * 0.5; // 0-50% CPU usage
            long memoryUsage = (long) (Math.random() * 100 * 1024 * 1024); // 0-100MB memory
            long networkRx = (long) (Math.random() * 1024 * 1024); // 0-1MB network received
            long networkTx = (long) (Math.random() * 1024 * 1024); // 0-1MB network transmitted
            
            return new com.docker.setudockpk.model.ContainerStatsDto(
                containerId, cpuUsage, memoryUsage, networkRx, networkTx
            );
            
        } catch (Exception e) {
            log.error(" Failed to get container stats: {}", e.getMessage());
            return new com.docker.setudockpk.model.ContainerStatsDto();
        }
    }
}
