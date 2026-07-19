package com.docker.setudockpk.service;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.CreateContainerResponse;
import com.github.dockerjava.api.command.ExecCreateCmdResponse;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.Image;
import com.github.dockerjava.api.model.Info;
import com.github.dockerjava.api.model.PruneType;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.async.ResultCallbackTemplate;
import com.github.dockerjava.api.model.Statistics;
import com.github.dockerjava.api.model.CpuStatsConfig;
import com.github.dockerjava.api.model.MemoryStatsConfig;
import com.github.dockerjava.api.model.StatisticNetworksConfig;


import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.Map;
import java.util.HashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import  com.docker.setudockpk.model.ContainerStatsDto ;

@Slf4j
@Service
public class DockerApiService {

    @Autowired
    private MobyManager mobyManager;
    
    @Autowired
    private DockerClientFactory dockerClientFactory;

    @Autowired
    private WSLDistroSetupService wslDistroSetupService;

    private DockerClient dockerClient;
    private boolean isInitialized = false;
    private static String IMAGES_DELETED="ImagesDeleted";
    private static String CONTAINERS_DELETED="ContainersDeleted";
    private static String VOLUMES_DELETED="VolumesDeleted";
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

    public ContainerStatsDto getContainerStatsDto(String containerId) {
        // Get real stats from Docker API
        Statistics stats = null;
        try {
            Statistics[] statsHolder = new Statistics[1];
            CountDownLatch latch = new CountDownLatch(1);

            dockerClient.statsCmd(containerId)
                    .withNoStream(true)
                    .exec(new ResultCallback.Adapter<Statistics>() {
                        @Override
                        public void onNext(Statistics stats) {
                            statsHolder[0] = stats;
                            latch.countDown();
                        }
                        @Override
                        public void onError(Throwable throwable) {
                            log.error("Stats error: {}", throwable.getMessage());
                            latch.countDown();
                        }
                    });

            latch.await(10, TimeUnit.SECONDS);
            stats = statsHolder[0];
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }

        if (stats == null) {
            log.warn("No stats returned for container {}", containerId);
            return new com.docker.setudockpk.model.ContainerStatsDto();
        }

// Calculate real CPU usage
        double cpuUsage = 0.0;
        CpuStatsConfig cpuStats = stats.getCpuStats();
        CpuStatsConfig preCpuStats = stats.getPreCpuStats();
        if (cpuStats != null && preCpuStats != null
                && cpuStats.getCpuUsage() != null
                && preCpuStats.getCpuUsage() != null) {
            long cpuDelta = cpuStats.getCpuUsage().getTotalUsage()
                    - preCpuStats.getCpuUsage().getTotalUsage();
            long systemDelta = cpuStats.getSystemCpuUsage() != null
                    && preCpuStats.getSystemCpuUsage() != null
                    ? cpuStats.getSystemCpuUsage() - preCpuStats.getSystemCpuUsage() : 0;
            long numCpus = cpuStats.getOnlineCpus() != null
                    ? cpuStats.getOnlineCpus() : 1;
            if (systemDelta > 0) {
                cpuUsage = ((double) cpuDelta / systemDelta) * numCpus;
            }
        }

// Get real memory usage
        long memoryUsage = 0;
        MemoryStatsConfig memStats = stats.getMemoryStats();
        if (memStats != null && memStats.getUsage() != null) {
            long cache = memStats.getStats() != null && memStats.getStats().getCache() != null
                    ? memStats.getStats().getCache() : 0;
            memoryUsage = memStats.getUsage() - cache;
        }

// Get real network usage
        long networkRx = 0;
        long networkTx = 0;
        Map<String, StatisticNetworksConfig> networks = stats.getNetworks();
        if (networks != null) {
            for (StatisticNetworksConfig net : networks.values()) {
                networkRx += net.getRxBytes() != null ? net.getRxBytes() : 0;
                networkTx += net.getTxBytes() != null ? net.getTxBytes() : 0;
            }
        }

        return new com.docker.setudockpk.model.ContainerStatsDto(
                containerId, cpuUsage, memoryUsage, networkRx, networkTx
        );
    }
    public Map<String, Object> pruneImages(boolean forceAll) {
        Map<String, Object> result = new HashMap<>();
        try {
            var cmd = dockerClient.pruneCmd(PruneType.IMAGES);
            if(forceAll)
            {
                cmd.withDangling(false);
            }
            var response= cmd.exec();
            Object deleted = response.getRawValues() != null ? response.getRawValues().get(IMAGES_DELETED) : null;
            result.put("success", true);
            result.put("spaceSaved", formatBytes(response.getSpaceReclaimed() != null ? response.getSpaceReclaimed() : 0));
            result.put("imagesDeleted", deleted instanceof List ? ((List<?>) deleted).size() : 0);
        } catch (Exception e) {
            result.put("success", false);
            result.put("error", e.getMessage());
        }
        return result;
    }
    
    public Map<String, Object> pruneContainers() {
        Map<String, Object> result = new HashMap<>();
        try {
            var response = dockerClient.pruneCmd(PruneType.CONTAINERS).exec();
            result.put("success", true);
            result.put("spaceSaved", formatBytes(response.getSpaceReclaimed() != null ? response.getSpaceReclaimed() : 0));
            result.put("containersDeleted", response.getRawValues() != null ? response.getRawValues().get(CONTAINERS_DELETED) : 0);
        } catch (Exception e) {
            result.put("success", false);
            result.put("error", e.getMessage());
        }
        return result;
    }
    
    public Map<String, Object> pruneVolumes() {
        Map<String, Object> result = new HashMap<>();
        try {
            var response = dockerClient.pruneCmd(PruneType.VOLUMES).exec();
            result.put("success", true);
            result.put("spaceSaved", formatBytes(response.getSpaceReclaimed() != null ? response.getSpaceReclaimed() : 0));
            result.put("volumesDeleted",  response.getRawValues() != null ? response.getRawValues().get(VOLUMES_DELETED) : 0);
        } catch (Exception e) {
            result.put("success", false);
            result.put("error", e.getMessage());
        }
        return result;
    }
    public Map<String, Object> pruneNetworks() {
        Map<String, Object> result = new HashMap<>();
        try {
            var response = dockerClient.pruneCmd(PruneType.NETWORKS).exec();
            result.put("success", true);
            Object deleted = response.getRawValues() != null
                    ? response.getRawValues().get("NetworksDeleted") : null;
            result.put("networksDeleted", deleted instanceof List
                    ? ((List<?>) deleted).size() : 0);
        } catch (Exception e) {
            result.put("success", false);
            result.put("error", e.getMessage());
        }
        return result;
    }

    public void stopAllContainers() {
        try {
            dockerClient.listContainersCmd()
                    .withStatusFilter(List.of("running"))
                    .exec()
                    .forEach(container -> {
                        try {
                            dockerClient.stopContainerCmd(container.getId()).exec();
                            log.info("Stopped container: {}", container.getId());
                        } catch (Exception e) {
                            log.warn("Could not stop container {}: {}", container.getId(), e.getMessage());
                        }
                    });
        } catch (Exception e) {
            log.error("Failed to stop all containers: {}", e.getMessage());
        }
    }
    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
        return String.format("%.1f GB", bytes / (1024.0 * 1024 * 1024));
    }
}
